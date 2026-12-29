package com.nuvio.tv.data.dvr

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.rctvcontrol.RctvAccessManager
import com.nuvio.tv.data.local.SportsLibraryStore
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV Cloud DVR on the TV. "Add to Library" on a game, a news program or an event asks the
 * account's recording server (on the VPS, through the website) to record it: from 5 minutes before
 * it starts until it's really over. Recordings belong to the account (every profile sees them);
 * each profile's "Add to Library" is its own request, and taking it out of its Library withdraws
 * it. Watching a recording plays it from Cloudflare R2: it never takes an IPTV connection.
 *
 * Movies and series never come here: they go to the Library through TMDB, as before.
 */
@Singleton
class CloudDvr @Inject constructor(
    @ApplicationContext context: Context,
    private val access: RctvAccessManager,
    private val profileManager: ProfileManager,
    private val sportsLibraryStore: SportsLibraryStore,
    private val sportsPreferences: com.nuvio.tv.data.local.SportsPreferencesDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /**
     * RCTV (owner: "que todo esté linkeado"): a profile's Library item asked for a recording already
     * there under another id (the same game added from another screen or profile): "p<slot>:<item>"
     * → that recording's id, to take it out again with the item.
     */
    private val linkPrefs = context.getSharedPreferences(LINK_PREFS, Context.MODE_PRIVATE)
    /** Where each profile stopped watching each recording (this TV, and the account's: [syncProgress]). */
    private val progress = DvrProgressStore(context)
    /** Sends this TV's changes to where each recording was left a little after they happen. */
    @Volatile private var progressPush: kotlinx.coroutines.Job? = null
    private val progressSync = Mutex()

    /**
     * RCTV (owner, 22 Dec 2026): bumps when where a recording was left changes (this TV's or the
     * account's), for Home's Continue Watching.
     */
    val progressChanges: StateFlow<Int> = DvrProgressStore.changes

    /** The app's own game finder: how surely a Guide program is a game. */
    val gameScore: DvrLinks.GameScore = DvrLinks.GameScore { program, game ->
        runCatching { com.nuvio.tv.ui.screens.sports.SportsGameChannels.scoreFor(program, game) }.getOrDefault(0)
    }

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))

    /** The account records (Full or Master, with recordings at once set on the website). */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _recordings = MutableStateFlow<List<DvrRecording>>(emptyList())

    /** The account's recordings (scheduled, recording, recorded or failed), newest first. */
    val recordings: StateFlow<List<DvrRecording>> = _recordings.asStateFlow()

    /** What the Guide knew about an event it's adding (its channel, its end), by Library id. */
    private val guideDetails = ConcurrentHashMap<String, DvrEventInfo>()

    private val refreshing = Mutex()
    @Volatile private var lastRefreshMs = 0L

    init {
        scope.launch {
            combine(
                access.state.map { !it.needsActivation }.distinctUntilChanged(),
                profileManager.activeProfileId
            ) { activated, profile -> activated to profile }
                .collect { (activated, _) ->
                    if (activated) refresh(force = true) else forgetAll()
                }
        }
        // RCTV (owner: "salga en todos lados que se está grabando"): kept current for every screen
        // (the Guide, Sports, Home...): every 3 minutes while one is coming up or being recorded, else
        // every 5 minutes; only for an account that records.
        scope.launch {
            while (true) {
                val busy = _recordings.value.any { it.status == DvrStatus.SCHEDULED || it.status == DvrStatus.RECORDING }
                delay(if (busy) KEEP_CURRENT_BUSY_MS else KEEP_CURRENT_IDLE_MS)
                if (_enabled.value && !access.state.value.needsActivation) runCatching { refresh() }
            }
        }
        // RCTV (owner: "como seleccionar un equipo en YouTube TV"): the profile's My Teams go to the
        // account's recording server, which records each team's next games (supabase-dvr-engine.sql).
        // Sent when they change (a few seconds after, all of them), when the profile changes and when
        // the account starts recording; read from the profile's own store, never from a list still
        // loading (an empty list would stop its teams' recordings).
        scope.launch {
            combine(
                _enabled,
                access.state.map { !it.needsActivation }.distinctUntilChanged(),
                profileManager.activeProfileId,
                sportsPreferences.favoriteTeamIds,
                sportsLibraryStore.teams
            ) { on, activated, profile, _, _ -> Triple(on, activated, profile) }
                .collectLatest { (on, activated, profile) ->
                    if (!on || !activated) return@collectLatest
                    delay(TEAMS_SETTLE_MS)
                    runCatching { sendTeams(profile) }
                }
        }
    }

    /** The profile's My Teams to the website (all of them: the ones it no longer has stop there). */
    private suspend fun sendTeams(profile: Int) {
        if (!access.isEnabled || profile != profileManager.activeProfileId.value) return
        val keys = sportsPreferences.favoriteTeamIdsOf(profile) ?: return
        val known = knownTeams()
        val teams = DvrRules.teamsToFollow(keys, sportsLibraryStore.teams.value.map { it.team }, known)
        // Sent again when they change, and once a day anyway (the website keeps them; this only repairs).
        val day = System.currentTimeMillis() / DAY_MS
        val digest = "$day;" + teams.entries.joinToString("|") { (key, t) -> "$key=${t.league}:${t.teamId}:${t.name}" }
        if (prefs.getString(KEY_TEAMS_SENT + profile, null) == digest) return
        val list = org.json.JSONArray()
        teams.values.forEach { t ->
            list.put(JSONObject().put("league", t.league).put("team_id", t.teamId).put("name", t.name).put("logo", t.logo))
        }
        val (status, text) = access.dvr(JSONObject().put("action", "teams").put("slot", profile).put("teams", list)) ?: return
        if (status != 200 || runCatching { JSONObject(text.orEmpty()).optBoolean("ok") }.getOrDefault(false) != true) return
        prefs.edit().putString(KEY_TEAMS_SENT + profile, digest).apply()
        rememberTeams(teams)
        android.util.Log.i(TAG, "DVR_TEAMS: ${teams.size} team(s) followed for profile $profile")
    }

    /** What each team was sent as (so a team whose details aren't loaded yet isn't dropped). */
    private fun knownTeams(): Map<String, DvrRules.DvrTeam> = runCatching {
        val json = JSONObject(prefs.getString(KEY_TEAMS_KNOWN, null) ?: return emptyMap())
        json.keys().asSequence().mapNotNull { key ->
            val t = json.optJSONObject(key) ?: return@mapNotNull null
            key to DvrRules.DvrTeam(t.optString("league"), t.optString("team_id"), t.optString("name"), t.optString("logo"))
        }.toMap()
    }.getOrDefault(emptyMap())

    private fun rememberTeams(teams: Map<String, DvrRules.DvrTeam>) {
        val all = knownTeams() + teams
        val json = JSONObject()
        all.entries.take(MAX_KNOWN_TEAMS).forEach { (key, t) ->
            json.put(key, JSONObject().put("league", t.league).put("team_id", t.teamId).put("name", t.name).put("logo", t.logo))
        }
        prefs.edit().putString(KEY_TEAMS_KNOWN, json.toString()).apply()
    }

    private fun slot(): Int = profileManager.activeProfileId.value.coerceIn(1, ProfileManager.MAX_PROFILES)

    /** The account's recordings again (at most every 15 seconds unless [force]). */
    suspend fun refresh(force: Boolean = false) {
        if (!access.isEnabled) return
        refreshing.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastRefreshMs < MIN_REFRESH_MS) return
            val asked = slot()
            val (status, text) = access.dvr(JSONObject().put("action", "list").put("slot", asked)) ?: return
            if (status != 200) return
            val (limit, list) = DvrRules.parseList(text) ?: return
            if (asked != slot()) return // the profile changed meanwhile: its own list comes next
            lastRefreshMs = now
            setEnabled(limit > 0)
            _recordings.value = list
            DvrAdBreaks.update(list)
            // RCTV (owner: recordings in Continue Watching on every TV; 22 Dec 2026, fewer calls):
            // where this profile left each recording comes with the list (every TV's), and this TV's
            // changes not sent yet go out only when there are some.
            DvrRules.parseProgress(text)?.let { progress.mergeFromAccount(asked, it) }
        }
        if (_enabled.value) runCatching { progressSync.withLock { pushProgress(slot()) } }
    }

    /** This profile's changes not sent yet, to the account (50 at a time). */
    private suspend fun pushProgress(profile: Int) {
        val pending = progress.pending(profile)
        if (pending.isEmpty()) return
        pending.chunked(PROGRESS_BATCH).forEach { batch ->
            val items = org.json.JSONArray()
            batch.forEach { p ->
                val entry = p.entry
                items.put(
                    if (entry == null) JSONObject().put("id", p.recordingId).put("clear", true)
                    else JSONObject().put("id", p.recordingId)
                        .put("position_ms", entry.positionMs.coerceIn(0L, PROGRESS_MAX_MS))
                        .put("duration_ms", entry.durationMs.coerceIn(0L, PROGRESS_MAX_MS))
                )
            }
            val (status, _) = access.dvr(
                JSONObject().put("action", "progress_save").put("slot", profile).put("items", items)
            ) ?: return
            if (status != 200) return
            progress.sent(profile, batch)
        }
    }

    /** A change to where a recording was left goes to the account a little later (or now). */
    private fun schedulePush(now: Boolean = false) {
        if (!access.isEnabled) return
        if (!now && progressPush?.isActive == true) return
        progressPush?.takeIf { now }?.cancel()
        progressPush = scope.launch {
            if (!now) delay(PROGRESS_PUSH_DELAY_MS)
            runCatching { progressSync.withLock { pushProgress(slot()) } }
        }
    }

    private fun setEnabled(on: Boolean) {
        if (_enabled.value != on) {
            _enabled.value = on
            prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        }
    }

    private fun forgetAll() {
        _recordings.value = emptyList()
        DvrAdBreaks.clear()
        setEnabled(false)
        guideDetails.clear()
    }

    /** The recording of a Library item ("espn:…" or "guide:…"), when there is one. */
    fun recordingFor(eventKey: String): DvrRecording? =
        _recordings.value.firstOrNull { it.eventKey == eventKey }

    // ------------------------------------------------------------------ "Add to Library"

    /** A game from the Guide: recorded from its channel, as long as the guide (or ESPN) says. */
    fun noteGuideGame(game: SportsEvent, channel: LiveTvChannel, program: EpgProgram) {
        val espn = DvrRules.espnParts(game.id)
        guideDetails[game.id] = DvrEventInfo(
            eventKey = game.id,
            kind = DvrRules.KIND_SPORTS,
            title = game.name.ifBlank { "${game.awayTeamName} at ${game.homeTeamName}" },
            subtitle = channel.name,
            imageUrl = game.imageUrl ?: program.imageUrl ?: game.homeTeamBadgeUrl,
            channelName = channel.name,
            channelNames = DvrRules.networks(game.broadcast),
            channelLogo = channel.logoUrl,
            epgChannelId = channel.epgChannelId,
            startMs = program.startMs,
            endMs = program.endMs,
            espnEventId = espn?.second,
            espnLeague = espn?.first,
            teams = listOf(game.homeTeamName, game.awayTeamName).filter { it.isNotBlank() },
            channelKey = channel.id
        )
    }

    /**
     * A guide program kept as an event (a game ESPN doesn't have, news, or an event). News and
     * shows are recorded as a series (their next first airings too); a game is only that game.
     */
    fun noteGuideProgram(eventKey: String, title: String, channel: LiveTvChannel, program: EpgProgram, isGame: Boolean) {
        val categories = program.categories + listOfNotNull(program.category)
        guideDetails[eventKey] = DvrEventInfo(
            eventKey = eventKey,
            kind = DvrRules.kindOf(isGame, DvrRules.isNews(program.title, categories)),
            title = title,
            subtitle = program.subtitle.orEmpty(),
            imageUrl = program.imageUrl ?: channel.logoUrl,
            channelName = channel.name,
            channelLogo = channel.logoUrl,
            epgChannelId = channel.epgChannelId,
            startMs = program.startMs,
            endMs = program.endMs,
            series = !isGame,
            channelKey = channel.id,
            airing = DvrAiring(
                episodeTitle = program.subtitle,
                season = program.seasonNumber,
                episode = program.episodeNumber,
                originalAirDay = DvrRules.airDay(program.originalAirDay),
                description = program.description,
                isNew = program.isNew,
                isLive = program.isLive
            )
        )
    }

    /**
     * The Guide program's recording, when it's being recorded or recorded (it can be watched),
     * whichever screen it was added from ([DvrLinks]).
     */
    fun playableRecordingFor(channel: LiveTvChannel, program: EpgProgram): DvrRecording? =
        DvrLinks.forProgram(_recordings.value.filter { it.playable }, channel, program, gameScore)

    /**
     * The Guide program's recording when it's being recorded (or about to be: the recorder starts
     * 5 minutes early, and this TV may not have heard yet), or recorded. Choosing what's on now
     * then asks Watch Live or Start from beginning first.
     */
    fun liveRecordingFor(channel: LiveTvChannel, program: EpgProgram): DvrRecording? =
        DvrLinks.forProgram(
            _recordings.value.filter { it.playable || it.status == DvrStatus.SCHEDULED },
            channel,
            program,
            gameScore
        )

    /**
     * A game's recording (Sports, a team, a league, Home, its page), when it's being recorded or
     * recorded, whichever screen or profile added it ([DvrLinks]).
     */
    fun playableRecordingForGame(game: SportsEvent): DvrRecording? =
        DvrLinks.forGame(_recordings.value.filter { it.playable }, game, gameScore)

    /**
     * RCTV (owner: "Resume from last watch"): where this profile left [recording] (ms from its first
     * second), when it watched it (more than a minute, and not to its last 2 minutes or, while it's
     * still recording, up to live); null otherwise ([DvrResume]).
     */
    fun resumeMs(recording: DvrRecording, nowMs: Long = System.currentTimeMillis()): Long? =
        DvrResume.resumeMs(progress.load(profileManager.activeProfileId.value, recording.id), recording, nowMs)

    /** RCTV (owner, 17 Dec): how much of [recording] this profile watched (0..1); null: not watched. */
    fun watchedFraction(recording: DvrRecording): Float? {
        val saved = progress.load(profileManager.activeProfileId.value, recording.id) ?: return null
        if (saved.first < DvrResume.MIN_WATCHED_MS) return null
        val length = DvrResume.lengthOf(recording, saved.second).takeIf { it > 0L } ?: return null
        return (saved.first.toFloat() / length).coerceIn(0f, 1f)
    }

    /**
     * RCTV (owner: "Resume from last watch"): this profile watched [recording] up to [positionMs]
     * (live or going back in the live TV player). [lengthMs]: 0 while it's still recording.
     */
    fun saveProgress(recording: DvrRecording, positionMs: Long, lengthMs: Long) {
        progress.save(profileManager.activeProfileId.value, recording.id, positionMs, lengthMs)
        schedulePush()
    }

    /**
     * RCTV (owner, 22 Dec 2026: "en el continue watching del home… también shows y deportes que están
     * grabados, que se están viendo"; "si yo no he visto un show, no lo ponga"): the recordings this
     * profile started and didn't finish ([resumeMs]), on any TV of the account, last watched first.
     */
    fun continueWatching(nowMs: Long = System.currentTimeMillis()): List<DvrContinue> {
        val profile = profileManager.activeProfileId.value
        val byId = _recordings.value.filter { it.playable }.associateBy { it.id.lowercase() }
        return progress.entries(profile).mapNotNull { entry ->
            val recording = byId[entry.recordingId.lowercase()] ?: return@mapNotNull null
            val resume = DvrResume.resumeMs(entry.positionMs to entry.durationMs, recording, nowMs) ?: return@mapNotNull null
            val length = if (recording.status == DvrStatus.RECORDING) {
                (nowMs - recording.recordedFromMs).coerceAtLeast(resume)
            } else {
                DvrResume.lengthOf(recording, entry.durationMs)
            }
            DvrContinue(recording, resume, length, entry.savedAtMs)
        }.sortedByDescending { it.watchedAtMs }
    }

    /** RCTV: taken off Continue Watching (this profile, every TV): as if it wasn't watched. */
    fun removeFromContinueWatching(recording: DvrRecording) {
        progress.clear(profileManager.activeProfileId.value, recording.id)
        schedulePush(now = true)
    }

    /** The recording a profile's Library item asked for under another id, when it did. */
    fun linkedKeyOf(profileId: Int, itemKey: String): String? =
        linkPrefs.getString(linkKey(profileId, itemKey), null)?.substringBefore('|')?.takeIf { it.isNotBlank() }

    private fun linkKey(profileId: Int, itemKey: String) =
        "p${profileId.coerceIn(1, ProfileManager.MAX_PROFILES)}:$itemKey"

    private fun saveLink(profileId: Int, itemKey: String, recordingKey: String) {
        val editor = linkPrefs.edit().putString(linkKey(profileId, itemKey), "$recordingKey|${System.currentTimeMillis()}")
        // Old ones (their recordings are gone after 4 days) don't pile up.
        val cutoff = System.currentTimeMillis() - LINK_KEEP_MS
        linkPrefs.all.forEach { (k, v) ->
            val savedAt = (v as? String)?.substringAfterLast('|')?.toLongOrNull() ?: return@forEach
            if (savedAt < cutoff) editor.remove(k)
        }
        editor.apply()
    }

    /** The Guide's event was already in the Library: asked for again (it may not be recorded yet). */
    fun requestAgain(eventKey: String) {
        val info = guideDetails.remove(eventKey) ?: return
        val slot = slot()
        scope.launch { request(info, slot) }
    }

    /** An event went into a profile's Library (from the Guide, a game's page, Sports...). */
    fun onLibraryEventAdded(eventKey: String, profileId: Int) {
        scope.launch {
            val info = guideDetails.remove(eventKey) ?: gameDetails(eventKey) ?: return@launch
            request(info, profileId)
        }
    }

    /**
     * An event left a profile's Library: that profile no longer asks for its recording (RCTV: nor
     * for the one it was linked to: the same game added from another screen or profile).
     */
    fun onLibraryEventRemoved(eventKey: String, profileId: Int) {
        // RCTV (owner, 28 Dec 2026): the player's "Stop and Remove from Library": nothing recorded is
        // deleted (it stays its days for the whole account); any other removal is as always.
        val action = if (keepOnRemove.remove(eventKey)) "stop_remove" else "remove"
        guideDetails.remove(eventKey)
        val linked = linkedKeyOf(profileId, eventKey)
        linkPrefs.edit().remove(linkKey(profileId, eventKey)).apply()
        if (!access.isEnabled) return
        scope.launch {
            val askSlot = profileId.coerceIn(1, ProfileManager.MAX_PROFILES)
            // The same ESPN game this profile asked for under another id (linked on another TV);
            // "mine" is the profile on now's.
            val espnId = DvrRules.espnParts(eventKey)?.second
            val sameGame = if (espnId != null && askSlot == slot()) {
                _recordings.value.filter { rec -> rec.mine && rec.eventKey != eventKey && rec.espnEventId == espnId }.map { it.eventKey }
            } else {
                emptyList()
            }
            (listOf(eventKey) + listOfNotNull(linked) + sameGame).distinct().forEach { key ->
                access.dvr(JSONObject().put("action", action).put("slot", askSlot).put("event_key", key))
            }
            refresh(force = true)
        }
    }

    /** Library items whose removal keeps what was recorded ([keepRecordedWhenRemoved]). */
    private val keepOnRemove: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * RCTV (owner, 28 Dec 2026: "Stop and Remove from Library"): the next removal of [eventKey] from
     * the Library stops asking for its recordings without deleting anything recorded: what's
     * recording stops and is kept, what's recorded stays its days for the whole account.
     */
    fun keepRecordedWhenRemoved(eventKey: String) {
        keepOnRemove += eventKey
    }

    /**
     * RCTV (owner, 28 Dec 2026): "Stop and Remove from Library" for a recording no Library item of
     * this profile asked for by itself (a game of My Teams): this profile stops asking for it; it
     * stops now and what's recorded is kept.
     */
    suspend fun stopAndForget(recording: DvrRecording): Boolean {
        if (!access.isEnabled || !_enabled.value) return false
        val body = JSONObject().put("action", "stop_remove").put("slot", slot()).put("event_key", recording.eventKey)
        val (status, _) = access.dvr(body) ?: return false
        if (status == 403) setEnabled(false)
        if (status != 200) return false
        refresh(force = true)
        return true
    }

    /**
     * RCTV (owner, 28 Dec 2026: the player's "Stop Recording"): what's being recorded stops now and
     * what was recorded is kept (only by the profile that asked for it, and only when no other
     * profile asked for it too).
     */
    suspend fun stopNow(recording: DvrRecording): DvrStopResult {
        if (!access.isEnabled || !_enabled.value) return DvrStopResult.FAILED
        val body = JSONObject().put("action", "stop").put("slot", slot()).put("id", recording.id)
        val (status, text) = access.dvr(body) ?: return DvrStopResult.FAILED
        if (status == 403) {
            setEnabled(false)
            return DvrStopResult.FAILED
        }
        if (status != 200) return DvrStopResult.FAILED
        val answer = runCatching { JSONObject(text.orEmpty()) }.getOrNull() ?: return DvrStopResult.FAILED
        return when (answer.optString("status")) {
            "OK" -> {
                refresh(force = true)
                DvrStopResult.STOPPED
            }
            "NOT_YOURS" -> DvrStopResult.NOT_YOURS
            "SHARED" -> DvrStopResult.SHARED
            "NOT_RECORDING", "NOT_FOUND" -> DvrStopResult.NOT_RECORDING
            else -> DvrStopResult.FAILED
        }
    }

    private suspend fun request(info: DvrEventInfo, profileId: Int) {
        if (!access.isEnabled) return
        if (!DvrRules.recordable(info, System.currentTimeMillis())) return
        // RCTV (owner: "que todo esté linkeado"): the same game, news or show already recorded (or set
        // to record) for the account, added from another screen or profile: this profile asks for that
        // one, never a second recording of the same thing (two IPTV connections for one game).
        refresh()
        val existing = DvrLinks.sameEvent(_recordings.value, info, gameScore)
        val asked = if (existing != null && existing.eventKey != info.eventKey) {
            saveLink(profileId, info.eventKey, existing.eventKey)
            // The recording already there keeps its channel; this one's names go along as others,
            // and it covers both of their times.
            info.copy(
                eventKey = existing.eventKey,
                title = existing.title.ifBlank { info.title },
                channelName = existing.channelName.ifBlank { info.channelName },
                channelNames = (existing.channelNames + info.channelName + info.channelNames)
                    .filter { it.isNotBlank() && it != existing.channelName }
                    .distinct()
                    .take(10),
                epgChannelId = existing.epgChannelId ?: info.epgChannelId,
                startMs = minOf(existing.startMs, info.startMs),
                endMs = maxOf(existing.endMs, info.endMs)
            )
        } else {
            info
        }
        val body = JSONObject()
            .put("action", "add")
            .put("slot", profileId.coerceIn(1, ProfileManager.MAX_PROFILES))
            .put("recording", DvrRules.requestJson(asked))
        val askedAt = System.currentTimeMillis()
        val (status, _) = access.dvr(body) ?: return
        when (status) {
            200 -> {
                refresh(force = true)
                // RCTV (owner, 23 Dec 2026): on now: watched for until it can be gone back in.
                if (DvrRules.onNow(asked, System.currentTimeMillis())) waitUntilPlayable(asked.eventKey, askedAt)
            }
            403 -> setEnabled(false) // this account doesn't record
        }
    }

    // ------------------------------------------------------------------ Recording right away

    // RCTV (owner, 23 Dec 2026: "le doy a tu library… se graba inmediatamente… y automáticamente en el
    // player donde yo estoy viendo el juego, ¡boom! Ya, puedo ir para atrás", as YouTube TV): what this
    // TV asked to record while it was on is asked about every [FAST_CHECK_EVERY_MS] (not every 3
    // minutes) until it can be watched, for at most [FAST_CHECK_FOR_MS]. The live player then goes back
    // and forward in it by itself (it follows [recordings]) and says so once ([startedHere]).

    /** Library id → when it was asked for (a show not recorded, a repeat, is let go once the list says so). */
    private val waiting = ConcurrentHashMap<String, Long>()
    private val waitLock = Any()
    private var waitJob: kotlinx.coroutines.Job? = null

    /** Recordings this TV asked for while on that can be watched now, not said on screen yet: id → its end. */
    private val startedHere = ConcurrentHashMap<String, Long>()
    private val _startedNow = MutableStateFlow<Set<String>>(emptySet())

    /** RCTV (owner, 23 Dec 2026): the recordings (ids) asked for from this TV that just became watchable. */
    val startedNow: StateFlow<Set<String>> = _startedNow.asStateFlow()

    /**
     * RCTV (owner, 23 Dec 2026: "que salga un aviso pequeño, recording, you can go back now"): true
     * once for [recordingId] when this TV asked for it while it was on and it can now be watched.
     */
    fun takeStartedNotice(recordingId: String): Boolean {
        val now = System.currentTimeMillis()
        startedHere.entries.removeIf { it.value < now }
        val taken = startedHere.remove(recordingId) != null
        _startedNow.value = startedHere.keys.toSet()
        return taken
    }

    private fun waitUntilPlayable(eventKey: String, askedAtMs: Long) {
        synchronized(waitLock) {
            waiting[eventKey] = askedAtMs
            if (waitJob != null) return
            waitJob = scope.launch {
                var first = true
                while (true) {
                    if (!first) {
                        delay(FAST_CHECK_EVERY_MS)
                        runCatching { refresh(force = true) }
                    }
                    first = false
                    checkWaiting(System.currentTimeMillis())
                    synchronized(waitLock) {
                        if (waiting.isEmpty()) {
                            waitJob = null
                            return@launch
                        }
                    }
                }
            }
        }
    }

    private fun checkWaiting(nowMs: Long) {
        val list = _recordings.value
        val listedSince = lastRefreshMs
        var started = false
        waiting.entries.removeIf { entry ->
            val askedAt = entry.value
            val recording = list.firstOrNull { it.eventKey == entry.key }
            when {
                // Not in the list since it was asked for: it isn't recorded (a repeat), or it failed.
                recording == null -> listedSince >= askedAt || nowMs - askedAt > FAST_CHECK_FOR_MS
                recording.status == DvrStatus.FAILED -> true
                recording.playable -> {
                    startedHere[recording.id] = maxOf(recording.endMs, nowMs + FAST_CHECK_FOR_MS)
                    started = true
                    android.util.Log.i(TAG, "DVR_STARTED: can be gone back in ${(nowMs - askedAt) / 1000}s after asking")
                    true
                }
                else -> nowMs - askedAt > FAST_CHECK_FOR_MS
            }
        }
        if (started) _startedNow.value = startedHere.keys.toSet()
    }

    /** A game added from its page or Sports: its details (kept by the screen that added it). */
    private suspend fun gameDetails(eventKey: String): DvrEventInfo? {
        val (league, espnId) = DvrRules.espnParts(eventKey) ?: return null
        val sport = league.substringBefore('/')
        if (sport == "golf") return null // a tournament of days: only from the Guide, by its program
        var game: SportsEvent? = null
        repeat(10) {
            if (game == null) {
                game = sportsLibraryStore.eventDetails.value[eventKey]
                if (game == null) delay(300)
            }
        }
        val event = game ?: return null
        val start = event.startTimeMs ?: return null
        val networks = DvrRules.networks(event.broadcast)
        return DvrEventInfo(
            eventKey = eventKey,
            kind = DvrRules.KIND_SPORTS,
            title = event.name.ifBlank { "${event.awayTeamName} at ${event.homeTeamName}" },
            subtitle = networks.firstOrNull().orEmpty(),
            imageUrl = event.imageUrl ?: event.homeTeamBadgeUrl,
            channelName = networks.firstOrNull().orEmpty(),
            channelNames = networks.drop(1),
            startMs = start,
            endMs = start + DvrRules.usualGameLengthMs(sport),
            espnEventId = espnId,
            espnLeague = league,
            teams = listOf(event.homeTeamName, event.awayTeamName).filter { it.isNotBlank() }
        )
    }

    // ------------------------------------------------------------------ ★ PRIORITY

    /**
     * The account's recording of an event that's still to record or recording (the one ★ PRIORITY
     * goes on): by its Library id, the one this profile's id was linked to, or the same game or
     * program added from another screen or profile.
     */
    fun activeRecordingFor(
        eventKey: String,
        game: SportsEvent? = null,
        channel: LiveTvChannel? = null,
        program: EpgProgram? = null
    ): DvrRecording? {
        val active = _recordings.value.filter { it.status == DvrStatus.SCHEDULED || it.status == DvrStatus.RECORDING }
        if (active.isEmpty()) return null
        active.firstOrNull { it.eventKey == eventKey }?.let { return it }
        linkedKeyOf(slot(), eventKey)?.let { key -> active.firstOrNull { it.eventKey == key } }?.let { return it }
        if (game != null) DvrLinks.forGame(active, game, gameScore)?.let { return it }
        if (channel != null && program != null) DvrLinks.forProgram(active, channel, program, gameScore)?.let { return it }
        return null
    }

    /**
     * ★ PRIORITY on or off for an event's recording. Just added to the Library, its recording may not
     * be there yet: asked again for a few seconds. [replaceId]: the recording that gives its priority
     * to this one (one of the two a [DvrPriorityResult.Conflict] named).
     */
    suspend fun setPriority(
        eventKey: String,
        on: Boolean,
        replaceId: String? = null,
        game: SportsEvent? = null,
        channel: LiveTvChannel? = null,
        program: EpgProgram? = null
    ): DvrPriorityResult {
        if (!access.isEnabled || !_enabled.value) return DvrPriorityResult.Failed
        repeat(PRIORITY_TRIES) { attempt ->
            if (attempt > 0) delay(PRIORITY_RETRY_MS)
            if (attempt > 0 || activeRecordingFor(eventKey, game, channel, program) == null) refresh(force = true)
            val key = activeRecordingFor(eventKey, game, channel, program)?.eventKey ?: eventKey
            val body = JSONObject()
                .put("action", "priority")
                .put("slot", slot())
                .put("event_key", key)
                .put("on", on)
            if (replaceId != null) body.put("replace", replaceId)
            val (status, text) = access.dvr(body) ?: return DvrPriorityResult.Failed
            if (status == 403) {
                setEnabled(false)
                return DvrPriorityResult.Failed
            }
            if (status != 200) return DvrPriorityResult.Failed
            val answer = runCatching { JSONObject(text.orEmpty()) }.getOrNull() ?: return DvrPriorityResult.Failed
            when (answer.optString("status")) {
                "OK" -> {
                    refresh(force = true)
                    return DvrPriorityResult.Done(answer.optBoolean("priority", on))
                }
                "CONFLICT" -> {
                    val list = answer.optJSONArray("recordings")
                    val holders = (0 until (list?.length() ?: 0)).mapNotNull { i ->
                        val o = list?.optJSONObject(i) ?: return@mapNotNull null
                        val id = o.optString("id")
                        if (id.isBlank()) null else DvrPriorityHolder(
                            id = id,
                            title = o.optString("title").ifBlank { o.optString("event_key") },
                            channelName = o.optString("channel_name")
                        )
                    }
                    return DvrPriorityResult.Conflict(holders)
                }
                "NOT_FOUND" -> Unit // just added: its recording comes in a moment
                else -> return DvrPriorityResult.Failed
            }
        }
        return DvrPriorityResult.NotRecording
    }

    // ------------------------------------------------------------------ watching

    /** The recording's playlist for the player (a few hours' permission), or null. */
    suspend fun playUrl(recording: DvrRecording): String? {
        val base = access.functionsAddress ?: return null
        val body = JSONObject().put("action", "play").put("slot", slot()).put("id", recording.id)
        val (status, text) = access.dvr(body) ?: return null
        if (status != 200) return null
        return DvrRules.parsePlayUrl(text, base)
    }

    companion object {
        /** The Library's type for games and events (the same as the Sports screens'). */
        const val LIBRARY_EVENT_TYPE = "sports_event"
        /** The player's content type for a recording (no IPTV connection, its own progress). */
        const val PLAYER_CONTENT_TYPE = "dvr"
        private const val PREFS = "rctv_cloud_dvr"
        private const val LINK_PREFS = "rctv_cloud_dvr_links"
        // RCTV (owner, 22 Dec 2026: the website's free calls): every 3 minutes while one is coming up or
        // being recorded (and whenever Home comes back on screen).
        private const val KEEP_CURRENT_BUSY_MS = 180_000L
        private const val KEEP_CURRENT_IDLE_MS = 5L * 60 * 1000
        private const val LINK_KEEP_MS = 14L * 24 * 60 * 60 * 1000
        private const val KEY_ENABLED = "enabled"
        private const val KEY_TEAMS_SENT = "teams_sent_p"
        private const val KEY_TEAMS_KNOWN = "teams_known"
        private const val TEAMS_SETTLE_MS = 5_000L
        private const val MAX_KNOWN_TEAMS = 200
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private const val TAG = "CloudDvr"
        private const val MIN_REFRESH_MS = 15_000L
        /** RCTV (owner, 23 Dec 2026): what was just asked for while on: asked about this often… */
        private const val FAST_CHECK_EVERY_MS = 15_000L
        /** …for at most this long (the recorder starts within a minute). */
        private const val FAST_CHECK_FOR_MS = 4L * 60 * 1000
        private const val PRIORITY_TRIES = 8
        private const val PRIORITY_RETRY_MS = 1_500L
        /** Where recordings were left: sent this long after a change (the player saves often). */
        private const val PROGRESS_PUSH_DELAY_MS = 30_000L
        private const val PROGRESS_BATCH = 50
        private const val PROGRESS_MAX_MS = 172_800_000L
    }
}

/**
 * RCTV: a recording in Home's Continue Watching: where this profile left it ([resumeMs], ms from its
 * first second), its length so far and when it was last watched.
 */
data class DvrContinue(
    val recording: DvrRecording,
    val resumeMs: Long,
    val lengthMs: Long,
    val watchedAtMs: Long
)

/** RCTV Cloud DVR ★ PRIORITY: a recording that already has it (named when a third one asks). */
data class DvrPriorityHolder(val id: String, val title: String, val channelName: String)

/** RCTV Cloud DVR ★ PRIORITY: what the website answered. */
/** RCTV (owner, 28 Dec 2026): what the player's Stop Recording did. */
enum class DvrStopResult { STOPPED, NOT_YOURS, SHARED, NOT_RECORDING, FAILED }

sealed class DvrPriorityResult {
    /** Done: [on] is how it is now. */
    data class Done(val on: Boolean) : DvrPriorityResult()
    /** 2 recordings at that time already have it: one has to give it up (or "No thanks"). */
    data class Conflict(val holders: List<DvrPriorityHolder>) : DvrPriorityResult()
    /** The event isn't being recorded (nor set to record). */
    object NotRecording : DvrPriorityResult()
    object Failed : DvrPriorityResult()
}
