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
    private val sportsLibraryStore: SportsLibraryStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))

    /** The account records (Full or Master, with recordings at once set on the website). */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _recordings = MutableStateFlow<List<DvrRecording>>(emptyList())

    /** The account's recordings (scheduled, recording, recorded or failed), newest first. */
    val recordings: StateFlow<List<DvrRecording>> = _recordings.asStateFlow()

    /** What the Guide knew about an event it's adding (its channel, its end), by Library id. */
    private val guideDetails = ConcurrentHashMap<String, DvrEventInfo>()

    private val refreshing = Mutex()
    private var lastRefreshMs = 0L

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

    /** The Guide program's recording, when it's being recorded or recorded (it can be watched). */
    fun playableRecordingFor(channel: LiveTvChannel, program: EpgProgram): DvrRecording? =
        DvrRules.recordingForProgram(_recordings.value.filter { it.playable }, channel.id, channel.name, program.startMs)

    /**
     * The Guide program's recording when it's being recorded (or about to be: the recorder starts
     * 5 minutes early, and this TV may not have heard yet), or recorded. Choosing what's on now
     * then asks Watch Live or Start from beginning first.
     */
    fun liveRecordingFor(channel: LiveTvChannel, program: EpgProgram): DvrRecording? =
        DvrRules.recordingForProgram(
            _recordings.value.filter { it.playable || it.status == DvrStatus.SCHEDULED },
            channel.id,
            channel.name,
            program.startMs
        )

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

    /** An event left a profile's Library: that profile no longer asks for its recording. */
    fun onLibraryEventRemoved(eventKey: String, profileId: Int) {
        guideDetails.remove(eventKey)
        if (!access.isEnabled) return
        scope.launch {
            val slot = profileId.coerceIn(1, ProfileManager.MAX_PROFILES)
            access.dvr(JSONObject().put("action", "remove").put("slot", slot).put("event_key", eventKey))
            refresh(force = true)
        }
    }

    private suspend fun request(info: DvrEventInfo, profileId: Int) {
        if (!access.isEnabled) return
        if (!DvrRules.recordable(info, System.currentTimeMillis())) return
        val body = JSONObject()
            .put("action", "add")
            .put("slot", profileId.coerceIn(1, ProfileManager.MAX_PROFILES))
            .put("recording", DvrRules.requestJson(info))
        val (status, _) = access.dvr(body) ?: return
        when (status) {
            200 -> refresh(force = true)
            403 -> setEnabled(false) // this account doesn't record
        }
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
        private const val KEY_ENABLED = "enabled"
        private const val MIN_REFRESH_MS = 15_000L
    }
}
