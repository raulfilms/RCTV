package com.nuvio.tv.core.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.nuvio.tv.R
import com.nuvio.tv.data.dvr.DvrRules
import com.nuvio.tv.data.livetv.LiveProgramLibrary
import com.nuvio.tv.data.local.LiveTvDataStore
import com.nuvio.tv.data.local.SportsLibraryStore
import com.nuvio.tv.data.local.SportsPreferencesDataStore
import com.nuvio.tv.data.remote.espn.EspnSportsClient
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.domain.model.SportsTeamKey
import com.nuvio.tv.domain.model.hasTeam
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.ui.screens.livetv.LiveEventLibrary
import com.nuvio.tv.ui.screens.livetv.LiveEventResult
import com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot
import com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
import com.nuvio.tv.ui.screens.sports.isLiveAt
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

/** What the voice asks the screens to do (MainActivity's [VoiceHost] does it). */
sealed interface VoiceAction {
    data class OpenRoute(val route: String) : VoiceAction
    data class PlayChannel(val channel: LiveTvChannel) : VoiceAction
    /** A live game: played as Sports plays it (its channel, "Start from beginning" when recorded). */
    data class PlayGame(val event: SportsEvent) : VoiceAction
    data object AskMicPermission : VoiceAction
}

/** The small bubble at the bottom: listening, what was heard, and what happened. */
sealed interface VoiceBubble {
    data object Listening : VoiceBubble
    data class Heard(val text: String, val message: String? = null) : VoiceBubble
}

/** "Record this": the live player playing takes it (it records what's on, as its ⊕). */
object VoiceRecordThis {
    val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}

/**
 * RCTV (owner, 23 Dec 2026): the remote's microphone inside RCTV. Listens (Google turns the voice
 * into text, as Search's microphone), reads what was said ([VoiceCommands]) and does it: a channel,
 * a team's game or page, a show on now, a movie (plays at once) or a series (its page); "record" a
 * team (all its games), a game, a show (new episodes only) or what's on. Off ([VoiceControl.ENABLED])
 * until the new version. Main thread for the recognizer.
 */
@Singleton
class VoiceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val guideLoader: LiveTvGuideLoader,
    private val liveTvDataStore: LiveTvDataStore,
    private val espn: EspnSportsClient,
    private val titles: LiveProgramLibrary,
    private val events: LiveEventLibrary,
    private val sportsPreferences: SportsPreferencesDataStore,
    private val sportsLibraryStore: SportsLibraryStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _bubble = MutableStateFlow<VoiceBubble?>(null)
    val bubble: StateFlow<VoiceBubble?> = _bubble.asStateFlow()

    private val _actions = MutableSharedFlow<VoiceAction>(extraBufferCapacity = 4)
    val actions: SharedFlow<VoiceAction> = _actions.asSharedFlow()

    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var work: Job? = null
    private var hide: Job? = null
    private var listenStartedAt = 0L
    /** A start that came from Google's window: once more if Google still holds the microphone. */
    private var googleRetries = 0

    /**
     * RCTV (owner, 24 Dec 2026): the remote's Google button while RCTV is open, taken back from
     * Google ([MicButtonWatcher]). A Google window that opened from RCTV's own listening (some TVs
     * show one) isn't a new press.
     */
    fun onMicFromGoogle() {
        if (listening && android.os.SystemClock.elapsedRealtime() - listenStartedAt < OWN_WINDOW_MS) return
        onMicPressed(fromGoogle = true)
    }

    /** The remote's microphone button (or [onMicPressed] again: stop listening). */
    fun onMicPressed(fromGoogle: Boolean = false) {
        if (!VoiceControl.ENABLED) return
        if (listening) {
            stopListening()
            _bubble.value = null
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _actions.tryEmit(VoiceAction.AskMicPermission)
            say(null, context.getString(R.string.voice_mic_permission))
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            say(null, context.getString(R.string.voice_mic_unavailable))
            return
        }
        // The Guide is needed for channels and shows: read now if it wasn't (as the live player does).
        runCatching {
            val sources = liveTvDataStore.sources.value.filter { it.enabled }
            if (sources.isNotEmpty()) guideLoader.ensureLoaded(sources)
        }
        work?.cancel()
        hide?.cancel()
        googleRetries = if (fromGoogle) 1 else 0
        startListening()
    }

    private fun startListening() {
        val speech = recognizer ?: runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (speech == null) {
            say(null, context.getString(R.string.voice_mic_unavailable))
            return
        }
        recognizer = speech
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onError(error: Int) {
                listening = false
                Log.i(TAG, "VOICE_ERROR: $error")
                // Google was just closed and may still hold the microphone: once more, a moment later.
                if (googleRetries > 0 && error in GOOGLE_BUSY_ERRORS) {
                    googleRetries--
                    scope.launch {
                        delay(GOOGLE_RETRY_WAIT_MS)
                        if (listening) return@launch
                        runCatching { recognizer?.destroy() }
                        recognizer = null
                        startListening()
                    }
                    return
                }
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> context.getString(R.string.voice_not_understood)
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> context.getString(R.string.voice_mic_permission)
                    else -> context.getString(R.string.voice_failed)
                }
                say(null, message)
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                if (heard.isNullOrEmpty()) say(null, context.getString(R.string.voice_not_understood)) else handle(heard)
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        listening = true
        listenStartedAt = android.os.SystemClock.elapsedRealtime()
        _bubble.value = VoiceBubble.Listening
        runCatching { speech.startListening(intent) }.onFailure {
            listening = false
            say(null, context.getString(R.string.voice_failed))
        }
    }

    private fun stopListening() {
        listening = false
        runCatching { recognizer?.cancel() }
    }

    /** What was heard: shown, then done. Never logged whole (only what kind of command it was). */
    fun handle(heard: String) {
        val command = VoiceCommands.parse(heard)
        if (command == null) {
            say(heard, context.getString(R.string.voice_not_understood))
            return
        }
        _bubble.value = VoiceBubble.Heard(heard)
        work?.cancel()
        work = scope.launch {
            val message = try {
                withTimeout(ACT_TIMEOUT_MS) { act(command) }
            } catch (e: CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) context.getString(R.string.voice_failed) else throw e
            } catch (e: Exception) {
                Log.w(TAG, "VOICE_FAILED: ${e.javaClass.simpleName}")
                context.getString(R.string.voice_failed)
            }
            Log.i(TAG, "VOICE: ${command.verb} game=${command.isGame} this=${command.isThis} done=${message == null}")
            say(heard, message)
        }
    }

    /** Does [command]; the message to show (null: done, the screen shows it). */
    private suspend fun act(command: VoiceCommand): String? {
        if (command.isThis) {
            if (command.verb != VoiceVerb.RECORD) return context.getString(R.string.voice_not_understood)
            if (VoiceRecordThis.requests.subscriptionCount.value == 0) return context.getString(R.string.voice_put_channel_first)
            VoiceRecordThis.requests.emit(Unit)
            return null
        }
        command.channelNumber?.let { number ->
            val channel = VoiceChannels.byNumber(number, guide()?.channels.orEmpty())
                ?: return context.getString(R.string.voice_no_channel_number, number)
            _actions.emit(VoiceAction.PlayChannel(channel))
            return null
        }
        return if (command.verb == VoiceVerb.RECORD) record(command) else play(command)
    }

    /** "Go to / play / put on / pon": a channel, a team, a show on now, a movie or a series. */
    private suspend fun play(command: VoiceCommand): String? {
        val target = command.target
        val guide = guide()
        val channels = guide?.channels.orEmpty()
        if (!command.isGame) {
            VoiceChannels.find(target, channels)?.let {
                _actions.emit(VoiceAction.PlayChannel(it))
                return null
            }
        }
        findTeam(target)?.let { (team, live) ->
            if (live != null) {
                _actions.emit(VoiceAction.PlayGame(live))
            } else {
                // Owner: not playing now: the team's page.
                _actions.emit(VoiceAction.OpenRoute(teamRoute(team)))
            }
            return null
        }
        if (command.isGame) return context.getString(R.string.voice_not_found, target)
        // Owner: a show on now (news, a talk show): its channel live.
        if (guide != null) showOnNow(target, guide)?.let { (channel, _) ->
            _actions.emit(VoiceAction.PlayChannel(channel))
            return null
        }
        val match = titles.findSpokenTitle(target)
        if (match != null) {
            if (match.isMovie) {
                // Owner: a movie plays at once (from where it was left), never its page.
                val imdb = titles.imdbId(match) ?: return context.getString(R.string.voice_not_found, target)
                _actions.emit(
                    VoiceAction.OpenRoute(
                        Screen.Stream.createRoute(
                            videoId = imdb,
                            contentType = "movie",
                            title = match.name,
                            poster = match.poster,
                            backdrop = match.backdrop,
                            year = match.year?.toString(),
                            contentId = imdb,
                            contentName = match.name
                        )
                    )
                )
            } else {
                // Owner: a series' (or a show's) page, to pick the episode.
                _actions.emit(VoiceAction.OpenRoute(Screen.Detail.createRoute(itemId = match.itemId, itemType = match.itemType)))
            }
            return null
        }
        // A channel by a word of its name, last of all.
        com.nuvio.tv.core.rctvcontrol.RctvChannelMatcher.find(target, channels) { it.name }?.let {
            _actions.emit(VoiceAction.PlayChannel(it))
            return null
        }
        return context.getString(R.string.voice_not_found, target)
    }

    /** "Record / graba": a team (all its games), a game, a show (new episodes only); movies and series aren't recorded. */
    private suspend fun record(command: VoiceCommand): String? {
        val target = command.target
        findTeam(target, liveFirst = false)?.let { (team, _) ->
            if (command.isGame) {
                val game = nextGameOf(team) ?: return context.getString(R.string.voice_no_game, team.name)
                return when (events.addGame(game)) {
                    LiveEventResult.FAILED -> context.getString(R.string.voice_failed)
                    else -> context.getString(R.string.voice_recording_game, game.name.ifBlank { team.name })
                }
            }
            // Owner: "record New Orleans Saints": the team complete (My Teams records its games).
            runCatching { sportsLibraryStore.rememberTeams(listOf(team)) }
            if (!sportsPreferences.favoriteTeamIds.value.hasTeam(team)) sportsPreferences.toggleFavoriteTeam(SportsTeamKey.of(team))
            return context.getString(R.string.voice_recording_team, team.name)
        }
        val guide = guide()
        if (guide != null) showInGuide(target, guide)?.let { (channel, program) ->
            val name = LiveProgramLibrary.cleanTitle(program.title).ifBlank { program.title }
            return when (events.addProgram(channel, program)) {
                LiveEventResult.FAILED -> context.getString(R.string.voice_failed)
                else -> context.getString(R.string.voice_recording_show, name)
            }
        }
        // A movie or a series: added to the Library, not recorded (as the ⊕).
        val match = titles.findSpokenTitle(target) ?: return context.getString(R.string.voice_not_found, target)
        titles.addTitle(match)
        return context.getString(R.string.voice_added_not_recorded, match.name)
    }

    // ------------------------------------------------------------------ Looking things up

    /** The Guide (waited for a moment when it's still loading); null when there's none. */
    private suspend fun guide(): LiveGuideSnapshot? {
        repeat(GUIDE_WAIT_STEPS) {
            val guide = guideLoader.guide.value?.takeIf { !it.isPreview }
            if (guide != null && guide.channels.isNotEmpty()) return guide
            delay(GUIDE_WAIT_STEP_MS)
        }
        return guideLoader.guide.value?.takeIf { !it.isPreview && it.channels.isNotEmpty() }
    }

    private fun programsOf(guide: LiveGuideSnapshot, channel: LiveTvChannel): List<EpgProgram> =
        channel.epgChannelId?.let { guide.epgByChannel[it] }.orEmpty()

    /** A show on now by its name (news, a talk show: never a movie or a series, those go to TMDB). */
    private fun showOnNow(target: String, guide: LiveGuideSnapshot): Pair<LiveTvChannel, EpgProgram>? {
        val now = System.currentTimeMillis()
        return guide.channels.asSequence().mapNotNull { channel ->
            val program = programsOf(guide, channel).firstOrNull { it.startMs <= now && now < it.endMs } ?: return@mapNotNull null
            val title = LiveProgramLibrary.cleanTitle(program.title).ifBlank { program.title }
            if (!VoiceShows.matches(target, title)) return@mapNotNull null
            if (!DvrRules.isTvShow(title, program.categories + listOfNotNull(program.category))) return@mapNotNull null
            channel to program
        }.firstOrNull()
    }

    /** A show to record by its name: on now, else its next airing (a new one first). */
    private fun showInGuide(target: String, guide: LiveGuideSnapshot): Pair<LiveTvChannel, EpgProgram>? {
        val now = System.currentTimeMillis()
        val found = guide.channels.flatMap { channel ->
            programsOf(guide, channel).filter { program ->
                program.endMs > now &&
                    VoiceShows.matches(target, LiveProgramLibrary.cleanTitle(program.title).ifBlank { program.title }) &&
                    DvrRules.isTvShow(program.title, program.categories + listOfNotNull(program.category))
            }.map { channel to it }
        }
        return found.firstOrNull { it.second.startMs <= now }
            ?: found.filter { it.second.isNew }.minByOrNull { it.second.startMs }
            ?: found.minByOrNull { it.second.startMs }
    }

    private val teamsLock = Mutex()
    private var teams: List<SportsTeam> = emptyList()
    private var teamsAtMs = 0L

    /** The big leagues' teams (and the profile's own), read once in a while. */
    private suspend fun allTeams(): List<SportsTeam> = teamsLock.withLock {
        val now = System.currentTimeMillis()
        if (teams.isNotEmpty() && now - teamsAtMs < TEAMS_KEEP_MS) return@withLock teams
        val feeds = TEAM_LEAGUES.mapNotNull { EspnSportsClient.feedForLeagueId(it) }
        val loaded = withContext(Dispatchers.IO) {
            feeds.map { feed -> async { runCatching { espn.fetchTeams(feed) }.getOrDefault(emptyList()) } }.awaitAll().flatten()
        }
        val own = sportsLibraryStore.teams.value.map { it.team }
        val all = (loaded + own).distinctBy { SportsTeamKey.of(it) }
        if (loaded.isNotEmpty()) {
            teams = all
            teamsAtMs = now
        }
        all
    }

    /** The team said and its game on now (null: not playing); with [liveFirst], one playing wins a shared nickname. */
    private suspend fun findTeam(target: String, liveFirst: Boolean = true): Pair<SportsTeam, SportsEvent?>? {
        val ranked = VoiceTeams.ranked(target, allTeams()).take(3)
        if (ranked.isEmpty()) return null
        if (liveFirst) {
            for (team in ranked) liveGameOf(team)?.let { return team to it }
            return ranked.first() to null
        }
        return ranked.first() to null
    }

    private suspend fun gamesOf(team: SportsTeam): List<SportsEvent> {
        val feed = team.leagueId?.let { EspnSportsClient.feedForLeagueId(it) } ?: return emptyList()
        val events = withContext(Dispatchers.IO) { runCatching { espn.fetchFeed(feed).events }.getOrDefault(emptyList()) }
        return events.filter { it.homeTeamId == team.id || it.awayTeamId == team.id }
    }

    private suspend fun liveGameOf(team: SportsTeam): SportsEvent? {
        val now = System.currentTimeMillis()
        return gamesOf(team).firstOrNull { it.isLiveAt(now) }
    }

    /** On now, else the next one coming. */
    private suspend fun nextGameOf(team: SportsTeam): SportsEvent? {
        val now = System.currentTimeMillis()
        val games = gamesOf(team)
        return games.firstOrNull { it.isLiveAt(now) }
            ?: games.filter { (it.startTimeMs ?: 0L) > now }.minByOrNull { it.startTimeMs ?: Long.MAX_VALUE }
    }

    private fun teamRoute(team: SportsTeam): String =
        Screen.SportsTeamDetail.createRoute(team.leagueId.orEmpty(), team.id, team.name, team.badgeUrl, team.color)

    // ------------------------------------------------------------------ The bubble

    /** Shows [heard] and [message] a few seconds, then nothing. */
    private fun say(heard: String?, message: String?) {
        hide?.cancel()
        _bubble.value = if (heard == null && message == null) null else VoiceBubble.Heard(heard.orEmpty(), message)
        hide = scope.launch {
            delay(if (message == null) DONE_SHOWN_MS else MESSAGE_SHOWN_MS)
            _bubble.value = null
        }
    }

    private companion object {
        const val TAG = "RctvVoice"
        const val ACT_TIMEOUT_MS = 25_000L
        const val GUIDE_WAIT_STEPS = 16
        const val GUIDE_WAIT_STEP_MS = 500L
        const val TEAMS_KEEP_MS = 12L * 60 * 60 * 1000
        const val DONE_SHOWN_MS = 2_500L
        const val MESSAGE_SHOWN_MS = 5_000L
        /** Google's window this soon after RCTV began listening came from RCTV's own listening. */
        const val OWN_WINDOW_MS = 4_000L
        const val GOOGLE_RETRY_WAIT_MS = 700L
        /** Google still holding the microphone (or its recognizer) right after its window closed. */
        val GOOGLE_BUSY_ERRORS = setOf(
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED
        )
        /** The leagues whose teams are known by name, the biggest first (a shared nickname goes to the first). */
        val TEAM_LEAGUES = listOf(
            "football:nfl", "basketball:nba", "baseball:mlb", "hockey:nhl", "basketball:wnba", "soccer:usa.1", "baseball:lidom"
        )
    }
}
