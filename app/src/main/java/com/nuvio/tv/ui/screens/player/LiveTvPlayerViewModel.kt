package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.ui.screens.sports.isLiveAt
import com.nuvio.tv.ui.screens.sports.teamOf
import com.nuvio.tv.domain.model.hasTeam
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.data.livetv.LiveEpisode
import com.nuvio.tv.data.livetv.LiveLibraryResult
import com.nuvio.tv.data.livetv.LiveSeason
import com.nuvio.tv.data.livetv.LiveProgramLibrary
import com.nuvio.tv.data.livetv.LiveProgramMatch
import com.nuvio.tv.data.livetv.LiveTvPlayerSession
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The program on now in the Live TV player, on TMDB, and whether it's in the library. */
data class LivePlayerProgramState(
    val program: EpgProgram? = null,
    /** TMDB is being asked. */
    val isLoading: Boolean = false,
    /** Its movie or series (null: TMDB doesn't have it, once [isLoading] is over). */
    val match: LiveProgramMatch? = null,
    val inLibrary: Boolean = false,
    val isAdding: Boolean = false,
    /**
     * RCTV: TMDB couldn't be asked (the network, TMDB busy), even after asking again: nothing is
     * said about it (never "Not on TMDB" for a show that is).
     */
    val lookupFailed: Boolean = false,
    /**
     * RCTV (owner, 23 Dec 2026: "estoy viendo un juego, y le doy a tu library… se graba
     * automáticamente"): it's a game: added as the game (as from the Guide) and recorded from its channel.
     */
    val isGame: Boolean = false,
    /**
     * RCTV (owner, 28 Dec 2026): a series (TMDB) whose new episodes this profile records ("Add to
     * Library + Record new episodes").
     */
    val seriesRecording: Boolean = false
) {
    /**
     * RCTV (owner, 23 Dec 2026): "Add to Library" is offered: a game, TMDB's movie or series, or the
     * program itself when TMDB doesn't have it (as the Guide adds it: news, a special).
     */
    val canAdd: Boolean
        get() = program != null && (isGame || match != null || (!isLoading && !lookupFailed))
}

/** The Episodes tab: the series airing now, its seasons and the chosen season's episodes. */
data class LivePlayerEpisodesState(
    /** The series (TMDB id) these are for; null until the tab is first shown. */
    val tvId: Int? = null,
    /** Its seasons are being looked up. */
    val isLoading: Boolean = false,
    val seasons: List<LiveSeason> = emptyList(),
    val selectedSeason: Int? = null,
    val episodes: List<LiveEpisode> = emptyList(),
    val isLoadingEpisodes: Boolean = false,
    /** The episode airing now, once TMDB tells (by its name in the guide, or its air date). */
    val airing: LiveEpisode? = null
)

/** RCTV (owner): the "More to Watch" tab: titles picked from what's on and what was watched. */
/** RCTV (owner): the Catch Up tab: what the IPTV provider recorded on the channel, newest first. */
data class LivePlayerCatchUpState(
    val channelId: String? = null,
    val isLoading: Boolean = false,
    val programs: List<com.nuvio.tv.domain.model.LiveCatchUpProgram> = emptyList()
)

/**
 * RCTV (owner, the DVR as YouTube TV's): what the player shows of a channel the provider records:
 * live, or its recording from [segmentStartMs] (the real time at the recording's start) to
 * [segmentEndMs].
 */
data class LiveDvrState(
    val channelId: String? = null,
    val recording: Boolean = false,
    val segmentStartMs: Long = 0L,
    val segmentEndMs: Long = 0L,
    /** RCTV Cloud DVR: the recording playing is the account's own (not the provider's catch-up). */
    val cloud: Boolean = false,
    /**
     * RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): the channel plays through
     * the account's VPS: live, with its last 2 hours ([segmentStartMs] is where they start now).
     */
    val timeShift: Boolean = false
)

/**
 * RCTV (owner, the DVR): a recording to play: its address and where in it to start. [cloud]: the
 * account's Cloud DVR recording ([segmentEndMs] is [Long.MAX_VALUE] while it's still recording).
 */
data class LiveDvrStart(
    val url: String,
    val startPositionMs: Long,
    val segmentStartMs: Long,
    val segmentEndMs: Long,
    val cloud: Boolean = false,
    /** RCTV Skip Ads: the account's recording (its ad breaks), when [cloud]. */
    val recordingId: String? = null,
    /** RCTV Key Plays (owner, 23 Dec 2026): it opens at a key play, to go on through them. */
    val keyPlays: Boolean = false,
    /** RCTV time-shift: the channel through the account's VPS (live, with its last 2 hours). */
    val timeShift: Boolean = false
)

data class LivePlayerMoreState(
    /** What they were picked for (what's on now). */
    val key: String? = null,
    val isLoading: Boolean = false,
    val items: List<com.nuvio.tv.domain.model.MetaPreview> = emptyList(),
    /** RCTV (owner): on sports, the channels with games and sports on now (shown before the titles). */
    val channels: List<LiveTvChannel> = emptyList()
)

/**
 * The Live TV player's own side (beside the player's controls): the Guide's channels and programs
 * (what's on, the Networks row), the program on now on TMDB ("Add to library", "More info"), and
 * the clock that moves the programs' progress along.
 */
@HiltViewModel
class LiveTvPlayerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val session: LiveTvPlayerSession,
    private val liveProgramLibrary: LiveProgramLibrary,
    private val liveVodFinder: com.nuvio.tv.data.livetv.LiveVodFinder,
    private val liveTvDataStore: com.nuvio.tv.data.local.LiveTvDataStore,
    private val moreToWatchPicks: com.nuvio.tv.data.livetv.LiveMoreToWatch,
    /** RCTV (owner): the IPTV provider's catch-up (its recordings of a channel's programs). */
    private val xtreamClient: com.nuvio.tv.data.remote.xtream.XtreamClient,
    /** RCTV (More to Watch): the league's other games on now, and the channels showing them. */
    private val espn: com.nuvio.tv.data.remote.espn.EspnSportsClient,
    private val guideLoader: com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader,
    /** RCTV Cloud DVR: the account's recordings (going back on a channel whose show is being recorded). */
    private val cloudDvr: com.nuvio.tv.data.dvr.CloudDvr,
    /** RCTV Cloud DVR (owner): a TV show added to the Library is recorded (the Library's Events). */
    private val liveEventLibrary: com.nuvio.tv.ui.screens.livetv.LiveEventLibrary,
    /** RCTV Cloud DVR (owner: "el thumbnail como el Seekr"): the recordings' timeline pictures. */
    private val dvrPictures: com.nuvio.tv.core.player.DvrPictureLoader,
    /** RCTV Key Plays (owner, 23 Dec 2026): the recorded games' key plays. */
    private val dvrKeyPlays: com.nuvio.tv.core.player.DvrKeyPlaysLoader,
    /** RCTV (owner, 28 Dec 2026, the new player's record button): a series' new episodes recorded. */
    private val dvrLibraryShows: com.nuvio.tv.data.dvr.DvrLibraryShows,
    /** ... a team's games recorded (My Teams), and the Library's events. */
    private val sportsLibraryStore: com.nuvio.tv.data.local.SportsLibraryStore,
    private val sportsPreferences: com.nuvio.tv.data.local.SportsPreferencesDataStore,
    private val libraryPreferences: com.nuvio.tv.data.local.LibraryPreferences
) : ViewModel() {

    val guide: StateFlow<LiveTvPlayerSession.Guide> = session.guide

    /** RCTV (Networks): the last channels watched on this profile, newest first. */
    val recentChannelIds: StateFlow<List<String>> = liveTvDataStore.recentChannelIds

    /** The channel switched to inside the player (its name alone can be on several channels). */
    private var playingChannelId: String? = null

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())

    /** The time, a few times a minute (programs' progress and what's on). */
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _program = MutableStateFlow(LivePlayerProgramState())
    val program: StateFlow<LivePlayerProgramState> = _program.asStateFlow()
    private var programJob: Job? = null

    private val _episodes = MutableStateFlow(LivePlayerEpisodesState())

    /** The Episodes tab (a series on TMDB only). */
    val episodes: StateFlow<LivePlayerEpisodesState> = _episodes.asStateFlow()
    private var episodesJob: Job? = null
    private var seasonJob: Job? = null
    /** A season was picked by hand: the airing episode's season doesn't take over. */
    private var seasonChosen = false

    init {
        viewModelScope.launch {
            while (true) {
                delay(TICK_MS)
                _nowMs.value = System.currentTimeMillis()
            }
        }
        // RCTV (owner, 23 Dec: "no hay nada en Networks… como en Live TV"): a recording opened from the
        // Library, Home's Continue Watching or Sports found the player without the Guide's channels
        // (only Live TV, a channel played from Home, News and Sports give them): the player takes them
        // from the Guide itself (loaded at start; if it isn't, now: an old one isn't read again while
        // a video plays). Never over channels already given.
        viewModelScope.launch {
            // Only with the account's sources read (with none, the loader would show its sample guide).
            val sources = liveTvDataStore.sources.value.filter { it.enabled }
            if (sources.isNotEmpty()) guideLoader.ensureLoaded(sources)
        }
        viewModelScope.launch {
            guideLoader.guide.collect { loaded ->
                val ready = loaded?.takeIf { !it.isPreview && it.channels.isNotEmpty() } ?: return@collect
                val shown = session.guide.value
                if (shown.channels.isEmpty() || shown.isPreview) {
                    session.publish(
                        LiveTvPlayerSession.Guide(
                            channels = ready.channels,
                            epgByChannel = ready.epgByChannel,
                            customChannelIds = liveTvDataStore.customChannelIds.value
                        )
                    )
                }
            }
        }
    }

    /** The channel playing: the player's title is its name, its logo the channel's. */
    fun channelFor(name: String, logo: String?, guide: LiveTvPlayerSession.Guide): LiveTvChannel? {
        // RCTV (owner, 22 Dec): the recording opened here keeps its channel while it plays (one the
        // Guide doesn't have, or the Guide loading after it): never swapped for another under it.
        val opened = LiveDvrHandoff.openedChannel?.takeIf { it.name == name }
        val state = dvr.value
        if (opened != null && state.cloud && state.recording && state.channelId == opened.id) return opened
        return playingChannelId?.let { id -> guide.channels.firstOrNull { it.id == id && it.name == name } }
            ?: guide.channels.firstOrNull { it.name == name && it.logoUrl == logo }
            ?: guide.channels.firstOrNull { it.name == name }
            ?: recordedChannelNamed(name)
            ?: opened
    }

    /**
     * RCTV Cloud DVR (owner): a game's channel kept out of the Guide (a team's, a game's own) playing a
     * recording chosen to start from the beginning: the player treats it as a channel too (back and
     * forward through the recording, forward to live). Only then: other such channels play as before.
     */
    private fun recordedChannelNamed(name: String): LiveTvChannel? {
        val hidden = guideLoader.guide.value?.takeUnless { it.isPreview }?.hiddenChannels ?: return null
        return hidden.firstOrNull { it.versionOf == null && it.name == name && LiveDvrHandoff.pinnedRecording(it.id) != null }
    }

    /**
     * RCTV: the player is being left on this channel: the Guide keeps it playing behind, showing
     * [frame] (its last picture) until it plays there.
     */
    fun noteLeaving(name: String, logo: String?, frame: android.graphics.Bitmap? = null) {
        if (session.guide.value.isPreview) return
        // A recording's own channel (not in the Guide, no address) has nothing to keep playing.
        channelFor(name, logo, session.guide.value)?.takeIf { it.streamUrl.isNotBlank() && !isGameOnly(it) }?.let { session.noteLeft(it, frame) }
        // Left with Back: the app doesn't open on it again.
        viewModelScope.launch { runCatching { liveTvDataStore.setResumeChannel(null) } }
    }

    /**
     * RCTV time-shift (owner, 1 Jan 2027: "quiero que lo que yo esté viendo sea del VPS"): the channel a game
     * was opened on when the Guide doesn't have it (a team's, a game's own): by the address opened ([url]).
     */
    fun gameChannelFor(url: String): LiveTvChannel? {
        LiveGameChannels.pendingFor(url)?.channels?.firstOrNull()?.let { return it }
        if (url.isBlank()) return null
        val hidden = guideLoader.guide.value?.takeUnless { it.isPreview }?.hiddenChannels ?: return null
        val key = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.channelKey(url)
        return hidden.firstOrNull { it.versionOf == null && (it.streamUrl == url || LiveGameChannels.keyOf(it) == key) }
    }

    /** A game's own channel (not in the Guide) playing through the VPS: nothing of the Guide's is kept for it. */
    private fun isGameOnly(channel: LiveTvChannel): Boolean =
        dvr.value.timeShift && session.guide.value.channels.none { it.id == channel.id }

    /** RCTV (Networks): a channel is being switched to inside the player. */
    fun choosingChannel(channel: LiveTvChannel) {
        playingChannelId = channel.id
    }

    /** RCTV (Networks): a channel played; it goes first in the recent channels. */
    fun noteWatched(channel: LiveTvChannel) {
        if (session.guide.value.isPreview || isGameOnly(channel)) return
        viewModelScope.launch {
            runCatching { liveTvDataStore.noteRecentChannel(channel.id) }
            // RCTV: the app left on it (Home, the TV off) opens on it again.
            runCatching { liveTvDataStore.setResumeChannel(channel.id) }
        }
    }

    /**
     * RCTV (long-press OK): the channel watched before [current], from the recent channels; a
     * channel the lineup no longer has is skipped.
     */
    fun previousChannel(current: LiveTvChannel?): LiveTvChannel? {
        return previousLiveChannel(session.guide.value.channels, current?.id, recentChannelIds.value)
    }

    /** Looks the program on now up on TMDB (once per program). */
    fun bindProgram(program: EpgProgram?) {
        if (_program.value.program == program) return
        programJob?.cancel()
        // A new program: its episodes are looked up again when the tab shows.
        episodesJob?.cancel()
        seasonJob?.cancel()
        _episodes.value = LivePlayerEpisodesState()
        if (program == null) {
            _program.value = LivePlayerProgramState()
            return
        }
        val isGame = !looksLikeMovie(program) && com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.looksLikeGame(program)
        _program.value = LivePlayerProgramState(program = program, isLoading = true, isGame = isGame)
        programJob = viewModelScope.launch {
            // RCTV (owner: "Chicago Med" said "Not on TMDB"): TMDB not answering isn't "not on
            // TMDB": asked again a few times (a moment, then a little longer), still "Looking up".
            var match: LiveProgramMatch? = null
            var failed = false
            for (attempt in 0..TITLE_RETRY_DELAYS_MS.size) {
                if (attempt > 0) kotlinx.coroutines.delay(TITLE_RETRY_DELAYS_MS[attempt - 1])
                failed = try {
                    match = liveProgramLibrary.findTitle(program, retryNow = attempt > 0)
                    false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    true
                }
                if (!failed) break
            }
            _program.update { it.copy(isLoading = false, match = match, lookupFailed = failed) }
            // A game is added as the game: TMDB's title it may be taken for isn't what's added.
            if (match != null && !isGame) {
                // RCTV (owner, 28 Dec 2026): a series: whether its new episodes are recorded too.
                val recording = if (match.isMovie) kotlinx.coroutines.flow.flowOf(false)
                else dvrLibraryShows.isDvr(liveProgramLibrary.seriesId(match))
                kotlinx.coroutines.flow.combine(liveProgramLibrary.isInLibrary(match), recording) { inLibrary, records ->
                    inLibrary to records
                }.collect { (inLibrary, records) ->
                    _program.update { it.copy(inLibrary = inLibrary, seriesRecording = records) }
                }
            }
        }
    }

    /**
     * The Episodes tab showed: the series' seasons, then the latest season's episodes (or the
     * airing episode's season, once TMDB tells which episode is on).
     */
    fun ensureEpisodes() {
        val state = _program.value
        val match = state.match ?: return
        val program = state.program ?: return
        if (match.isMovie || _episodes.value.tvId == match.tmdbId) return
        episodesJob?.cancel()
        seasonJob?.cancel()
        seasonChosen = false
        _episodes.value = LivePlayerEpisodesState(tvId = match.tmdbId, isLoading = true)
        episodesJob = viewModelScope.launch {
            val airingLookup = async {
                try {
                    liveProgramLibrary.match(program)?.episode
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            val seasons = try {
                liveProgramLibrary.seasons(match.tmdbId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            // RCTV (owner's rule): it opens on the episode airing now, in its season (as YouTube TV):
            // TMDB is given a few seconds to tell which; the latest season only when it can't.
            val airingSoon = kotlinx.coroutines.withTimeoutOrNull(AIRING_WAIT_MS) { airingLookup.await() }
            _episodes.update { it.copy(isLoading = false, seasons = seasons, airing = airingSoon ?: it.airing) }
            val latest = seasons.lastOrNull { it.number > 0 }?.number ?: seasons.firstOrNull()?.number
            val first = airingSoon?.season?.takeIf { season -> seasons.any { it.number == season } } ?: latest
            if (first != null) loadSeason(first)
            val airing = airingSoon ?: airingLookup.await() ?: return@launch
            _episodes.update { it.copy(airing = airing) }
            if (!seasonChosen && airing.season != _episodes.value.selectedSeason && seasons.any { it.number == airing.season }) {
                loadSeason(airing.season)
            }
        }
    }

    /** A season chosen in the Episodes tab. */
    fun selectSeason(number: Int) {
        if (_episodes.value.selectedSeason == number) return
        seasonChosen = true
        loadSeason(number)
    }

    private fun loadSeason(number: Int) {
        val tvId = _episodes.value.tvId ?: return
        seasonJob?.cancel()
        _episodes.update { it.copy(selectedSeason = number, episodes = emptyList(), isLoadingEpisodes = true) }
        seasonJob = viewModelScope.launch {
            val list = try {
                liveProgramLibrary.episodes(tvId, number)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _episodes.update { if (it.selectedSeason == number) it.copy(episodes = list, isLoadingEpisodes = false) else it }
        }
    }

    private val _moreToWatch = MutableStateFlow(LivePlayerMoreState())

    /** RCTV: the More to Watch tab's titles. */
    val moreToWatch: StateFlow<LivePlayerMoreState> = _moreToWatch.asStateFlow()
    private var moreToWatchJob: Job? = null

    private val _catchUp = MutableStateFlow(LivePlayerCatchUpState())

    /** RCTV (owner): the Catch Up tab (only for a channel the provider records). */
    val catchUp: StateFlow<LivePlayerCatchUpState> = _catchUp.asStateFlow()
    private var catchUpJob: Job? = null
    private var catchUpLoadedAtMs = 0L

    /** RCTV (owner): the Catch Up tab showed: the channel's recordings (asked again every few minutes). */
    fun ensureCatchUp(channel: LiveTvChannel?) {
        if (channel == null || channel.archiveDays <= 0 || session.guide.value.isPreview) {
            catchUpJob?.cancel()
            _catchUp.value = LivePlayerCatchUpState(channelId = channel?.id)
            return
        }
        val now = System.currentTimeMillis()
        val current = _catchUp.value
        if (current.channelId == channel.id && (current.isLoading || now - catchUpLoadedAtMs < CATCH_UP_REFRESH_MS)) return
        catchUpJob?.cancel()
        _catchUp.value = LivePlayerCatchUpState(
            channelId = channel.id,
            isLoading = true,
            programs = current.programs.takeIf { current.channelId == channel.id }.orEmpty()
        )
        catchUpJob = viewModelScope.launch {
            val programs = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { xtreamClient.fetchCatchUp(channel) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never the address (it carries the account's login): only what kind of failure.
                android.util.Log.w("LiveTvPlayerVM", "Catch-up list failed: ${e.javaClass.simpleName}")
                null
            }
            catchUpLoadedAtMs = if (programs != null) System.currentTimeMillis() else 0L
            _catchUp.update {
                if (it.channelId == channel.id) it.copy(isLoading = false, programs = programs ?: it.programs) else it
            }
        }
    }

    private val _dvr = MutableStateFlow(LiveDvrState())

    /** RCTV (owner, the DVR): live, or the channel's recording (and which part of it). */
    val dvr: StateFlow<LiveDvrState> = _dvr.asStateFlow()

    /**
     * RCTV (owner, the DVR): the recording that plays [channel] from [targetMs] on: from that minute,
     * up to now (at most [DVR_SEGMENT_MINUTES]; the next part follows when it ends). Null when the
     * provider's time can't be told or the address can't be made.
     */
    suspend fun dvrStart(channel: LiveTvChannel, targetMs: Long): LiveDvrStart? {
        // RCTV Cloud DVR: the account's own recording of that moment comes first (the provider's
        // catch-up stays for everything else).
        cloudDvrStart(channel, targetMs)?.let { return it }
        if (channel.archiveDays <= 0) return null
        val zone = try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { xtreamClient.serverZone(channel) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("LiveTvPlayerVM", "Catch-up time zone failed: ${e.javaClass.simpleName}")
            null
        } ?: return null
        val now = System.currentTimeMillis()
        val oldest = now - channel.archiveDays * DAY_MS
        val target = targetMs.coerceIn(oldest + MINUTE_MS, now)
        val segmentStart = (target / MINUTE_MS) * MINUTE_MS
        val minutes = ((now - segmentStart + MINUTE_MS - 1) / MINUTE_MS).toInt().coerceIn(1, DVR_SEGMENT_MINUTES)
        val url = xtreamClient.timeshiftUrl(channel, segmentStart, minutes, zone) ?: return null
        return LiveDvrStart(
            url = url,
            startPositionMs = target - segmentStart,
            segmentStartMs = segmentStart,
            segmentEndMs = segmentStart + minutes * MINUTE_MS
        )
    }

    /** RCTV (owner, the DVR): the channel's recording now plays ([start]). */
    fun dvrPlayingRecording(channel: LiveTvChannel, start: LiveDvrStart) {
        // A game's own channel through the VPS: kept by the player (the Guide doesn't have it).
        if (start.timeShift && session.guide.value.channels.none { it.id == channel.id }) LiveDvrHandoff.keepChannel(channel)
        _dvr.value = LiveDvrState(
            channelId = channel.id,
            recording = true,
            segmentStartMs = start.segmentStartMs,
            segmentEndMs = start.segmentEndMs,
            cloud = start.cloud,
            timeShift = start.timeShift
        )
    }

    /**
     * RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS", only the account with the
     * VPS): the account watches its channels through its VPS.
     */
    fun timeShiftOn(): Boolean = cloudDvr.enabled.value && !session.guide.value.isPreview

    /**
     * RCTV time-shift: [channel] through the account's VPS, live (back up to 2 hours, forward, Go Live);
     * null when it can't be (the channel plays by itself, as always).
     */
    suspend fun timeShiftStart(channel: LiveTvChannel): LiveDvrStart? {
        if (!timeShiftOn() || channel.streamUrl.isBlank()) return null
        return try {
            LiveTimeShift.open(
                appContext,
                channel,
                com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(channel.streamUrl)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("LiveTvPlayerVM", "Time-shift failed: ${e.javaClass.simpleName}")
            null
        }
    }

    /** RCTV time-shift: [channel] failed through the VPS: it plays by itself for a while. */
    fun timeShiftFailed(channel: LiveTvChannel) {
        LiveTimeShift.failed(channel, com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(channel.streamUrl))
    }

    /**
     * RCTV time-shift: the channel's last 2 hours start at [startMs] now (the playlist's real time;
     * it moves on as it plays): the timeline's times follow it.
     */
    fun dvrTimeShiftWindow(startMs: Long) {
        val state = _dvr.value
        if (!state.timeShift || !state.recording || kotlin.math.abs(state.segmentStartMs - startMs) < 1_000L) return
        _dvr.value = state.copy(segmentStartMs = startMs)
    }

    /** RCTV Cloud DVR: the account's recordings (the player looks again when they change). */
    val cloudRecordings: StateFlow<List<com.nuvio.tv.data.dvr.DvrRecording>> = cloudDvr.recordings

    /**
     * RCTV Cloud DVR: the account's recording that has [atMs] on [channel] (being recorded, or
     * recorded), whichever screen or profile asked for it. A moment in the recorder's 5 early
     * minutes belongs to the show after it.
     */
    fun cloudRecordingAt(channel: LiveTvChannel, atMs: Long): com.nuvio.tv.data.dvr.DvrRecording? {
        if (!cloudDvr.enabled.value || session.guide.value.isPreview) return null
        val now = System.currentTimeMillis()
        // The recording chosen for this channel ("Start from beginning" anywhere): it, whatever the guide says.
        LiveDvrHandoff.pinnedRecording(channel.id)?.let { id ->
            cloudDvr.recordings.value.firstOrNull { it.id == id && it.playable }
                ?.takeIf { atMs >= it.recordedFromMs && atMs <= cloudRecordedUntil(it, now) }
                ?.let { return it }
        }
        val guide = session.guide.value
        return listOf(atMs, atMs + com.nuvio.tv.data.dvr.DvrRules.PRE_ROLL_MS)
            .mapNotNull { guide.programAt(channel, it) }
            .distinctBy { it.startMs }
            .mapNotNull { cloudDvr.playableRecordingFor(channel, it) }
            .firstOrNull { atMs >= it.recordedFromMs && atMs <= cloudRecordedUntil(it, now) }
    }

    /**
     * RCTV (owner: "Resume from last watch"): the real time where this profile left the account's
     * recording of the program that started at [programStartMs] on [channel], when it watched it.
     */
    fun cloudResumeAt(channel: LiveTvChannel, programStartMs: Long): Long? {
        val recording = cloudRecordingAt(channel, programStartMs) ?: return null
        return cloudDvr.resumeMs(recording)?.let { recording.recordedFromMs + it }
    }

    // RCTV (owner: "Resume from last watch"): the account's recording being watched in the player,
    // and for how long (a moment passing by on it doesn't count).
    private var cloudWatchedId: String? = null
    private var cloudWatchedMs = 0L

    /**
     * RCTV (owner: "Resume from last watch"): [channel] plays the real time [atMs] (now when live),
     * every few seconds ([playedMs]: how long it played since the last time). Once this profile has
     * watched the account's recording of that moment for a minute, where it is in it is kept (live
     * or going back), so "Resume from last watch" comes back there.
     */
    fun cloudWatched(channel: LiveTvChannel?, atMs: Long, playedMs: Long) {
        val recording = channel?.let { cloudRecordingAt(it, atMs) }
        if (recording == null) {
            cloudWatchedId = null
            cloudWatchedMs = 0L
            return
        }
        if (recording.id != cloudWatchedId) {
            cloudWatchedId = recording.id
            cloudWatchedMs = 0L
        }
        cloudWatchedMs += playedMs
        if (cloudWatchedMs < com.nuvio.tv.data.dvr.DvrResume.MIN_WATCHED_MS) return
        val length = if (recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING) 0L
        else com.nuvio.tv.data.dvr.DvrResume.lengthOf(recording)
        cloudDvr.saveProgress(recording, recording.positionAt(atMs), length)
    }

    /** The real time a recording has up to: now while it's still recording. */
    private fun cloudRecordedUntil(recording: com.nuvio.tv.data.dvr.DvrRecording, nowMs: Long): Long = when {
        recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING -> nowMs
        recording.durationSeconds > 0L -> recording.recordedFromMs + recording.durationSeconds * 1000L
        else -> recording.endedAtMs ?: recording.endMs
    }

    // The recordings' playlists asked for (a few hours' permission each): kept an hour.
    private val cloudPlayUrls = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    /** The recording's playlist address (kept an hour), or null when it couldn't be had. */
    private suspend fun cloudPlayUrl(recording: com.nuvio.tv.data.dvr.DvrRecording, now: Long): String? {
        val cached = cloudPlayUrls[recording.id]?.takeIf { now - it.second < CLOUD_PLAY_URL_KEEP_MS }?.first
        return cached ?: try {
            cloudDvr.playUrl(recording)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("LiveTvPlayerVM", "Cloud DVR playlist failed: ${e.javaClass.simpleName}")
            null
        }?.also { cloudPlayUrls[recording.id] = it to now }
    }

    /**
     * RCTV Cloud DVR (owner: "si hay un programa que está grabado, me vas a poner el thumbnail como el
     * Seekr que tenemos en las películas"): the timeline moved to the real time [atMs] on [channel]:
     * the picture the recorder made of that moment of the account's recording (being recorded or
     * recorded), or null (no recording there, or no picture of it yet).
     */
    suspend fun cloudPictureAt(channel: LiveTvChannel, atMs: Long): androidx.compose.ui.graphics.ImageBitmap? {
        val now = System.currentTimeMillis()
        val recording = cloudRecordingAt(channel, atMs.coerceAtMost(now)) ?: return null
        if (dvrPictures.isNone(recording.id)) return null
        val url = cloudPlayUrl(recording, now) ?: return null
        return dvrPictures.pictureAt(recording.id, url, recording.positionAt(atMs)).image
    }

    /**
     * RCTV Key Plays (owner, 23 Dec 2026): the key plays of the game the account recorded on [channel]
     * at [atMs], as moments of the channel's timeline (the same recording: no other connection). Null
     * when that isn't a recorded game, or it has none yet. While it records they're asked again every
     * half minute; [force] asks now (a new catch-up).
     */
    suspend fun cloudKeyPlays(channel: LiveTvChannel, atMs: Long, force: Boolean = false): LiveGameKeyPlays? {
        val now = System.currentTimeMillis()
        val recording = cloudRecordingAt(channel, atMs.coerceAtMost(now)) ?: return null
        if (recording.espnEventId.isNullOrBlank() || !com.nuvio.tv.data.dvr.DvrKeyPlays.isSportWithKeyPlays(recording.espnLeague)) return null
        val url = cloudPlayUrl(recording, now) ?: return null
        val keyPlays = dvrKeyPlays.keyPlays(recording.id, url, force) ?: return null
        if (keyPlays.plays.isEmpty()) return null
        return LiveGameKeyPlays(
            recordingId = recording.id,
            recording = recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING,
            keyPlays = keyPlays,
            moments = KeyPlaysRun.moments(keyPlays, recording.recordedFromMs)
        )
    }

    private suspend fun cloudDvrStart(channel: LiveTvChannel, targetMs: Long): LiveDvrStart? {
        val now = System.currentTimeMillis()
        val recording = cloudRecordingAt(channel, targetMs.coerceAtMost(now)) ?: return null
        val url = cloudPlayUrl(recording, now) ?: return null
        val stillRecording = recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING
        return LiveDvrStart(
            url = url,
            startPositionMs = recording.positionAt(targetMs),
            segmentStartMs = recording.recordedFromMs,
            segmentEndMs = if (stillRecording) Long.MAX_VALUE else cloudRecordedUntil(recording, now),
            cloud = true,
            recordingId = recording.id
        )
    }

    /**
     * RCTV (owner, 17 Dec: the Episodes of a show, as YouTube TV): [recording] from where this profile
     * left it (else its start), to play in this player; null when its playlist couldn't be had.
     */
    suspend fun cloudRecordingStart(recording: com.nuvio.tv.data.dvr.DvrRecording): LiveDvrStart? {
        val now = System.currentTimeMillis()
        val url = cloudPlayUrl(recording, now) ?: return null
        val stillRecording = recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING
        return LiveDvrStart(
            url = url,
            startPositionMs = cloudDvr.resumeMs(recording) ?: 0L,
            segmentStartMs = recording.recordedFromMs,
            segmentEndMs = if (stillRecording) Long.MAX_VALUE else cloudRecordedUntil(recording, now),
            cloud = true,
            recordingId = recording.id
        )
    }

    /** RCTV Cloud DVR: the account records (its Cloud DVR is on). */
    fun cloudDvrOn(): Boolean = cloudDvr.enabled.value

    /**
     * RCTV (owner, 28 Dec 2026: "lo de Watch Live... la punta de grabación y de ahí para adelante...
     * Está perfecto"): the account is recording what's on [channel] now: that recording from its end
     * (live, as YouTube TV), so live, back, forward and Go Live are all one video. Null: it isn't (or
     * it can't be told yet: the channel plays as always).
     */
    suspend fun cloudLiveStart(channel: LiveTvChannel): CloudLive? {
        if (!cloudDvr.enabled.value || session.guide.value.isPreview) return null
        val now = System.currentTimeMillis()
        val recording = cloudRecordingAt(channel, now)
            ?.takeIf { it.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING } ?: return null
        val url = cloudPlayUrl(recording, now) ?: return null
        return CloudLive(
            channel = channel,
            recording = recording,
            // 0: the player's own start of a playlist still growing, its end.
            start = LiveDvrStart(
                url = url,
                startPositionMs = 0L,
                segmentStartMs = recording.recordedFromMs,
                segmentEndMs = Long.MAX_VALUE,
                cloud = true,
                recordingId = recording.id
            )
        )
    }

    /** RCTV (owner, the DVR): the channel plays live again. */
    fun dvrPlayingLive(channel: LiveTvChannel?) {
        _dvr.value = LiveDvrState(channelId = channel?.id)
    }

    /**
     * RCTV (owner, the DVR): what was on [channel] at [atMs]: from the guide, else from the
     * provider's recordings (the guide keeps only a little of the past).
     */
    fun programAt(channel: LiveTvChannel, atMs: Long): EpgProgram? {
        session.guide.value.programAt(channel, atMs)?.let { return it }
        // RCTV (owner, 16 Dec): a finished recording from days ago: its own name and times.
        cloudRecordingAt(channel, atMs)?.let { recording ->
            return EpgProgram(
                channelId = channel.epgChannelId ?: channel.id,
                title = recording.title,
                startMs = recording.startMs,
                endMs = recording.endMs,
                subtitle = recording.subtitle.takeIf { it.isNotBlank() },
                imageUrl = recording.imageUrl
            )
        }
        val recorded = _catchUp.value.takeIf { it.channelId == channel.id }?.programs
            ?.firstOrNull { atMs >= it.startMs && atMs < it.endMs }
            ?: return null
        return EpgProgram(
            channelId = channel.epgChannelId ?: channel.id,
            title = recorded.title,
            description = recorded.description,
            startMs = recorded.startMs,
            endMs = recorded.endMs
        )
    }

    /** RCTV (owner): the address that plays a recorded program (null when it can't be made). */
    fun catchUpUrl(channel: LiveTvChannel, program: com.nuvio.tv.domain.model.LiveCatchUpProgram): String? =
        xtreamClient.catchUpUrl(channel, program)

    /**
     * RCTV: the More to Watch tab showed: its titles, picked again when what's on changes (once TMDB
     * has told what it is). The last ones stay shown while the new ones come.
     */
    fun ensureMoreToWatch(channel: LiveTvChannel? = null) {
        val state = _program.value
        if (state.isLoading) return
        val key = "${channel?.id}|${state.match?.itemId}|${state.program?.title}"
        if (_moreToWatch.value.key == key) return
        moreToWatchJob?.cancel()
        _moreToWatch.update { it.copy(key = key, isLoading = true) }
        moreToWatchJob = viewModelScope.launch {
            // RCTV (owner): sports on now: the channels with games and sports on, then the sport's
            // movies and series, then the rest.
            val sports = com.nuvio.tv.data.livetv.LiveMoreToWatch.isSports(channel, state.program)
            val feeds = if (sports) com.nuvio.tv.data.livetv.LiveMoreToWatch.sportFeedsOf(channel, state.program) else emptyList()
            val channels = if (!sports) emptyList() else try {
                val guide = session.guide.value
                val now = System.currentTimeMillis()
                // RCTV (owner: "things related to the game I'm watching"): the league's other games
                // on now first (the Champions League's other matches), then the sports channels.
                val otherGames = otherLiveGameChannels(channel, state.program)
                val onNow = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    com.nuvio.tv.data.livetv.LiveMoreToWatch.sportsChannels(
                        channels = guide.channels,
                        programAt = { guide.programAt(it, now) },
                        current = channel,
                        feeds = feeds
                    )
                }
                (otherGames + onNow).distinctBy { it.id }.take(com.nuvio.tv.data.livetv.LiveMoreToWatch.MAX_SPORT_CHANNELS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _moreToWatch.update { if (it.key == key) it.copy(channels = channels) else it }
            val items = try {
                moreToWatchPicks.picks(state.match, state.program, feeds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _moreToWatch.update { if (it.key == key) it.copy(isLoading = false, items = items, channels = channels) else it }
        }
    }

    /**
     * RCTV (owner): the channels showing the league's other games on now (the game playing found by
     * the program's or channel's words, its league's games from ESPN, each one's channel as Sports
     * finds it); empty when the game isn't known.
     */
    private suspend fun otherLiveGameChannels(current: LiveTvChannel?, program: EpgProgram?): List<LiveTvChannel> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val text = listOfNotNull(program?.title, program?.subtitle, current?.name).joinToString(" ")
            val playing = runCatching { espn.findLiveGameForProgram(text) }
                .onFailure { if (it is CancellationException) throw it }.getOrNull()
                ?: return@withContext emptyList()
            val games = runCatching { espn.fetchLeagueGamesOf(playing.id) }
                .onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
            val guide = guideLoader.guide.value?.takeIf { !it.isPreview } ?: return@withContext emptyList()
            val now = System.currentTimeMillis()
            games.asSequence()
                .filter { it.id != playing.id && it.isLiveAt(now) }
                .mapNotNull { game ->
                    com.nuvio.tv.ui.screens.sports.SportsGameChannels
                        .find(guide.allChannels, guide.epgByChannel, game, now).firstOrNull()?.channel
                }
                .filter { it.id != current?.id && !it.name.equals(current?.name, ignoreCase = true) }
                .distinctBy { it.id }
                .toList()
        }

    /**
     * RCTV (owner): a movie chosen in More to Watch, to play straight away (as any movie): its IMDb id
     * from TMDB; null when TMDB can't tell it (its page opens instead).
     */
    suspend fun moreToWatchMovie(meta: com.nuvio.tv.domain.model.MetaPreview): com.nuvio.tv.data.livetv.LiveVodTarget? {
        if (!meta.rawType.equals("movie", ignoreCase = true)) return null
        val tmdbId = meta.id.removePrefix("tmdb:").substringBefore(':').toIntOrNull() ?: return null
        val match = LiveProgramMatch(
            isMovie = true,
            tmdbId = tmdbId,
            name = meta.name,
            year = meta.releaseInfo?.take(4)?.toIntOrNull(),
            poster = meta.poster,
            backdrop = meta.background,
            overview = meta.description,
            rating = meta.imdbRating,
            genres = meta.genres
        )
        val imdb = try {
            liveProgramLibrary.imdbId(match)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        return com.nuvio.tv.data.livetv.LiveVodTarget(match, imdb, logo = meta.logo)
    }

    /**
     * RCTV (owner): an episode chosen in the live player's Episodes: what plays it straight away from
     * its sources (as any episode), or null when its series has no IMDb id (then its page opens).
     */
    suspend fun episodeToPlay(
        match: LiveProgramMatch,
        episode: com.nuvio.tv.data.livetv.LiveEpisode
    ): com.nuvio.tv.data.livetv.LiveVodTarget? {
        if (match.isMovie) return null
        val onEpisode = match.copy(episode = episode)
        val imdb = try {
            liveProgramLibrary.imdbId(onEpisode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        return com.nuvio.tv.data.livetv.LiveVodTarget(onEpisode, imdb)
    }

    /**
     * "Add to Library": the program's movie, or its whole series. RCTV (owner: "Jimmy Fallon es un
     * TV show… NCIS es una serie"): a TV show (news, a talk or game show) on [channel] is recorded
     * every time it airs for the first time instead, as from the Guide. RCTV (owner, 23 Dec 2026: "le
     * doy a tu library el juego, rápidamente se graba"): a game is added as the game and recorded from
     * [channel]; a program TMDB doesn't have, as the program itself (as from the Guide). What's on now
     * starts recording at once, and this same player goes back in it as soon as it can (CloudDvr).
     * Movies and series: added, not recorded, as always.
     */
    fun addToLibrary(channel: LiveTvChannel? = null) {
        val state = _program.value
        if (state.isAdding || state.inLibrary) return
        val program = state.program
        val match = state.match
        if (channel != null && program != null && state.isGame) {
            _program.update { it.copy(isAdding = true) }
            viewModelScope.launch {
                val game = try {
                    liveEventLibrary.findGame(program, channel.name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                when {
                    game != null -> {
                        val name = LiveGameTitle.of(game)
                        sayEvent(liveEventLibrary.addGame(game, channel, program), name)
                    }
                    // ESPN doesn't have it: the program, recorded as the game it is (as from the Guide).
                    cloudDvr.enabled.value || match == null -> addProgramEvent(channel, program)
                    else -> match?.let { sayTitle(it) }
                }
                _program.update { it.copy(isAdding = false) }
            }
            return
        }
        // Not on TMDB (news, a special): the program itself. A TV show (news, a talk or game show): recorded.
        val notOnTmdb = match == null && state.canAdd
        val tvShow = program != null && match != null && !match.isMovie && cloudDvr.enabled.value &&
            com.nuvio.tv.data.dvr.DvrRules.isTvShow(program.title, program.categories + listOfNotNull(program.category), match.genres)
        if (channel != null && program != null && (notOnTmdb || tvShow)) {
            _program.update { it.copy(isAdding = true) }
            viewModelScope.launch {
                addProgramEvent(channel, program)
                _program.update { it.copy(isAdding = false) }
            }
            return
        }
        if (match == null) return
        _program.update { it.copy(isAdding = true) }
        viewModelScope.launch {
            sayTitle(match)
            _program.update { it.copy(isAdding = false) }
        }
    }

    // ------------------------------------------------------------------ the record button
    // RCTV (owner, 28 Dec 2026, the new player: "Un toque hace todo, como YouTube TV").

    /** The account records (Cloud DVR): the button is the dot; else always the +. */
    val cloudDvrEnabled: StateFlow<Boolean> = cloudDvr.enabled

    /** The account's recording of what's on (to record, or recording), whichever profile asked for it. */
    fun activeRecording(
        channel: LiveTvChannel?,
        program: EpgProgram?,
        game: com.nuvio.tv.domain.model.SportsEvent?
    ): com.nuvio.tv.data.dvr.DvrRecording? {
        if (!cloudDvr.enabled.value) return null
        val key = game?.id ?: if (channel != null && program != null) {
            com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.programEventId(channel, program)
        } else {
            return null
        }
        return cloudDvr.activeRecordingFor(key, game, channel, program)
    }

    /** The game or program itself is in this profile's Library (the Library's Events). */
    fun eventInLibrary(
        channel: LiveTvChannel?,
        program: EpgProgram?,
        game: com.nuvio.tv.domain.model.SportsEvent?
    ): kotlinx.coroutines.flow.Flow<Boolean> = when {
        game != null -> liveEventLibrary.isGameInLibrary(game)
        channel != null && program != null -> liveEventLibrary.isProgramInLibrary(channel, program)
        else -> kotlinx.coroutines.flow.flowOf(false)
    }

    /** The game on now, as ESPN has it (its two teams), for "Only this game / All of a team's games". */
    suspend fun gameOnNow(channel: LiveTvChannel, program: EpgProgram): com.nuvio.tv.domain.model.SportsEvent? = try {
        liveEventLibrary.findGame(program, channel.name)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /**
     * A game: this game recorded now, and with [teamId] every game of that team too (the team goes
     * into My Teams, which records all its games).
     */
    fun recordGame(channel: LiveTvChannel, game: com.nuvio.tv.domain.model.SportsEvent, program: EpgProgram?, teamId: String?) {
        _program.update { it.copy(isAdding = true) }
        viewModelScope.launch {
            val name = LiveGameTitle.of(game)
            val added = liveEventLibrary.addGame(game, channel, program)
            val team = teamId?.let { id -> game.teamOf(id) }
            if (team != null) {
                try {
                    val key = com.nuvio.tv.domain.model.SportsTeamKey.of(team)
                    val saved = sportsPreferences.favoriteTeamIds.value
                    if (!saved.hasTeam(team)) {
                        sportsLibraryStore.rememberTeams(listOf(team))
                        sportsPreferences.toggleFavoriteTeam(key)
                    }
                    com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                        appContext, appContext.getString(R.string.voice_recording_team, team.name), Toast.LENGTH_SHORT
                    ).show()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    sayEvent(com.nuvio.tv.ui.screens.livetv.LiveEventResult.FAILED, name)
                }
            } else {
                sayEvent(added, name)
            }
            _program.update { it.copy(isAdding = false) }
        }
    }

    /** A series: added to the Library, and with [recordNew] its new episodes recorded too. */
    fun addSeries(recordNew: Boolean) {
        val state = _program.value
        val match = state.match ?: return
        if (state.isAdding) return
        _program.update { it.copy(isAdding = true) }
        viewModelScope.launch {
            sayTitle(match)
            if (recordNew && cloudDvr.enabled.value) {
                try {
                    val id = liveProgramLibrary.seriesId(match)
                    if (!dvrLibraryShows.isDvr(id).first()) dvrLibraryShows.toggleDvr(id, match.name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.w("LiveTvPlayer", "Series DVR: ${e.javaClass.simpleName}")
                }
            }
            _program.update { it.copy(isAdding = false) }
        }
    }

    /**
     * A TV show (news, a talk or game show) or a program TMDB doesn't have: the program itself into
     * the Library's Events, recorded now and its new airings (as from the Guide).
     */
    fun recordProgram(channel: LiveTvChannel) {
        val state = _program.value
        val program = state.program ?: return
        if (state.isAdding) return
        _program.update { it.copy(isAdding = true) }
        viewModelScope.launch {
            addProgramEvent(channel, program)
            _program.update { it.copy(isAdding = false) }
        }
    }

    /** "Stop Recording": it stops now, what was recorded is kept. */
    fun stopRecording(recording: com.nuvio.tv.data.dvr.DvrRecording) {
        viewModelScope.launch {
            val message = when (cloudDvr.stopNow(recording)) {
                com.nuvio.tv.data.dvr.DvrStopResult.STOPPED -> R.string.rctv_player_stop_done
                com.nuvio.tv.data.dvr.DvrStopResult.NOT_YOURS -> R.string.rctv_player_stop_not_yours
                com.nuvio.tv.data.dvr.DvrStopResult.SHARED -> R.string.rctv_player_stop_shared
                com.nuvio.tv.data.dvr.DvrStopResult.NOT_RECORDING -> R.string.rctv_player_stop_not_recording
                com.nuvio.tv.data.dvr.DvrStopResult.FAILED -> R.string.rctv_player_stop_failed
            }
            com.nuvio.tv.core.diagnostics.RctvToast.makeText(appContext, appContext.getString(message), Toast.LENGTH_LONG).show()
        }
    }

    /**
     * "Stop and Remove from Library": this profile stops asking for it (its show, series or game:
     * nothing new is recorded); what's recording stops and is kept, and what's recorded stays its
     * days for the whole account.
     */
    fun stopAndRemove(
        recording: com.nuvio.tv.data.dvr.DvrRecording,
        channel: LiveTvChannel?,
        program: EpgProgram?,
        game: com.nuvio.tv.domain.model.SportsEvent?
    ) {
        val state = _program.value
        viewModelScope.launch {
            var removedAny = false
            try {
                // A series recorded by its DVR button: the button off, and the series out of the Library.
                val match = state.match?.takeIf { !it.isMovie && !state.isGame }
                if (match != null) {
                    val seriesId = liveProgramLibrary.seriesId(match)
                    if (dvrLibraryShows.isDvr(seriesId).first()) {
                        dvrLibraryShows.toggleDvr(seriesId, match.name, keepRecorded = true)
                        removedAny = true
                    }
                    if (state.inLibrary) liveProgramLibrary.removeTitle(match)
                }
                // The show or game this profile added (its Library event).
                val candidates = listOfNotNull(
                    recording.ruleOrigin,
                    game?.id,
                    if (channel != null && program != null) {
                        com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.programEventId(channel, program)
                    } else {
                        null
                    },
                    recording.eventKey
                ).distinct()
                for (id in candidates) {
                    if (!libraryPreferences.isInLibrary(id, com.nuvio.tv.data.dvr.CloudDvr.LIBRARY_EVENT_TYPE).first()) continue
                    cloudDvr.keepRecordedWhenRemoved(id)
                    libraryPreferences.removeItem(itemId = id, itemType = com.nuvio.tv.data.dvr.CloudDvr.LIBRARY_EVENT_TYPE)
                    runCatching { sportsLibraryStore.forgetEvent(id) }
                    removedAny = true
                }
                // Nothing of this profile's Library asked for it by itself (a game of My Teams): only it stops.
                if (!removedAny) removedAny = cloudDvr.stopAndForget(recording)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                removedAny = false
            }
            val message = if (removedAny) R.string.rctv_player_stop_removed else R.string.rctv_player_stop_failed
            com.nuvio.tv.core.diagnostics.RctvToast.makeText(appContext, appContext.getString(message), Toast.LENGTH_LONG).show()
        }
    }

    /**
     * RCTV (owner, 23 Dec 2026, voice: "record this" / "graba esto"): what's on [channel] now, as its
     * ⊕ does (TMDB asked first when it isn't a game, as the ⊕ tab does when it shows).
     */
    fun recordWhatsOn(channel: LiveTvChannel?) {
        val playing = channel ?: return
        val program = session.guide.value.programAt(playing, System.currentTimeMillis()) ?: return
        viewModelScope.launch {
            bindProgram(program)
            kotlinx.coroutines.withTimeoutOrNull(RECORD_LOOKUP_WAIT_MS) {
                _program.first { it.program == program && (it.isGame || !it.isLoading) }
            }
            addToLibrary(playing)
        }
    }

    /** The guide program itself saved to the Library's Events (recorded when the account records). */
    private suspend fun addProgramEvent(channel: LiveTvChannel, program: EpgProgram) {
        val name = com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(program.title).ifBlank { program.title }
        sayEvent(liveEventLibrary.addProgram(channel, program), name)
    }

    private fun sayEvent(result: com.nuvio.tv.ui.screens.livetv.LiveEventResult, name: String) {
        val message = when (result) {
            com.nuvio.tv.ui.screens.livetv.LiveEventResult.ADDED -> appContext.getString(R.string.livetv_library_added, name)
            com.nuvio.tv.ui.screens.livetv.LiveEventResult.ALREADY_IN_LIBRARY -> appContext.getString(R.string.livetv_library_already, name)
            com.nuvio.tv.ui.screens.livetv.LiveEventResult.FAILED -> appContext.getString(R.string.livetv_library_failed)
        }
        com.nuvio.tv.core.diagnostics.RctvToast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
    }

    /** TMDB's movie or series saved to the library (not recorded). */
    private suspend fun sayTitle(match: LiveProgramMatch) {
        val message = when (liveProgramLibrary.addTitle(match)) {
            LiveLibraryResult.ADDED, LiveLibraryResult.ADDED_SERIES_INSTEAD ->
                appContext.getString(R.string.livetv_library_added, match.name)
            LiveLibraryResult.ALREADY_IN_LIBRARY -> appContext.getString(R.string.livetv_library_already, match.name)
            LiveLibraryResult.NOT_FOUND -> appContext.getString(R.string.livetv_library_not_found, match.name)
            LiveLibraryResult.FAILED -> appContext.getString(R.string.livetv_library_failed)
        }
        com.nuvio.tv.core.diagnostics.RctvToast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
    }

    /** The guide calls it a movie or film (never taken for a game). */
    private fun looksLikeMovie(program: EpgProgram): Boolean =
        (program.categories + listOfNotNull(program.category))
            .any { val word = it.lowercase(java.util.Locale.ROOT); "movie" in word || "film" in word }

    /** RCTV (owner, 23 Dec 2026): recordings asked for from this TV that just became watchable. */
    val cloudStartedNow: StateFlow<Set<String>> = cloudDvr.startedNow

    /** RCTV (owner, 23 Dec 2026): true once when [recordingId] was asked for here and can be gone back in now. */
    fun takeRecordingStarted(recordingId: String): Boolean = cloudDvr.takeStartedNotice(recordingId)

    private val _vod = MutableStateFlow<com.nuvio.tv.data.livetv.LiveVodState?>(null)

    /**
     * RCTV: what's on now from its sources ("Watch From Beginning" when Left is pressed): its movie
     * or episode, and whether a source has it. Null: it can't be (not on TMDB, the episode unknown).
     */
    val vod: StateFlow<com.nuvio.tv.data.livetv.LiveVodState?> = _vod.asStateFlow()
    private var vodProgram: EpgProgram? = null
    private var vodJob: Job? = null

    /** RCTV: what's on now changed (or the channel did): it's looked up on TMDB and in the sources. */
    fun prepareVod(program: EpgProgram?) {
        if (program == vodProgram) return
        vodProgram = program
        vodJob?.cancel()
        _vod.value = null
        if (program == null || session.guide.value.isPreview) return
        vodJob = viewModelScope.launch {
            val target = liveVodFinder.target(program, VOD_TMDB_WAIT_MS) ?: return@launch
            liveVodFinder.status(target).collect { status ->
                _vod.value = com.nuvio.tv.data.livetv.LiveVodState(target, status)
            }
        }
    }

    /** The address to play a channel at (the sample guide's channels open the player's design view). */
    suspend fun playableUrl(channel: LiveTvChannel): String =
        if (session.guide.value.isPreview) PlayerDesignPreview.URL else session.playableUrl(channel)

    override fun onCleared() {
        // RCTV Cloud DVR: the recordings' timeline pictures read here are let go with the player.
        dvrPictures.trim()
        super.onCleared()
    }

    private companion object {
        /** How long the player waits before asking TMDB again for what's on (it didn't answer). */
        private val TITLE_RETRY_DELAYS_MS = longArrayOf(2_000L, 6_000L, 15_000L, 40_000L)

        const val TICK_MS = 20_000L
        /** RCTV (voice "record this"): how long TMDB is waited for before what's on is added. */
        const val RECORD_LOOKUP_WAIT_MS = 15_000L
        /** How often the Catch Up tab asks the provider again (new programs get recorded). */
        const val CATCH_UP_REFRESH_MS = 5 * 60_000L
        const val MINUTE_MS = 60_000L
        const val DAY_MS = 24L * 60 * MINUTE_MS
        /** The longest piece of a recording asked for at once (the next piece follows). */
        const val DVR_SEGMENT_MINUTES = 240
        private const val CLOUD_PLAY_URL_KEEP_MS = 60L * 60 * 1000
        /** How long TMDB is waited for what's on now's movie or episode. */
        const val VOD_TMDB_WAIT_MS = 30_000L
    }
}

/** RCTV: how long the Episodes tab waits to learn the airing episode before showing the latest season. */
private const val AIRING_WAIT_MS = 4_000L

/** RCTV (owner, 28 Dec 2026): what the account is recording on a channel now, to play from its end. */
class CloudLive(
    val channel: LiveTvChannel,
    val recording: com.nuvio.tv.data.dvr.DvrRecording,
    val start: LiveDvrStart
)
