package com.nuvio.tv.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.data.remote.espn.EspnSportsClient
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.GameCenter
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** RCTV (game center): what the panel beside the player shows. */
data class GameCenterUiState(
    /** The game playing (null: no game is known for what's playing). */
    val eventId: String? = null,
    /** RCTV (owner): the game itself (its name is the player's title, on every channel showing it). */
    val event: SportsEvent? = null,
    val center: GameCenter? = null,
    /** The league's games today: live first, then the next ones, then the finished. */
    val games: List<SportsEvent> = emptyList(),
    val isLoading: Boolean = false,
    /** ESPN gives nothing for this game (its stats and key plays can't be shown). */
    val unavailable: Boolean = false
)

/**
 * RCTV (game center, as YouTube TV): the live game's stats and the league's other games, beside
 * the player. The game is the one it was opened for (Sports, Home, the Library, Scores), or else the
 * one the channel playing shows, found as Sports finds a game's channels ([LiveGameFinder]). While the panel is open it's read again every [LIVE_REFRESH_MS] (a game being
 * played) or [IDLE_REFRESH_MS]; closed, nothing is read.
 */
@HiltViewModel
class LiveGameCenterViewModel @Inject constructor(
    private val espn: EspnSportsClient,
    /** RCTV (owner: VPN): ESPN's summary through the website when ESPN refuses this TV. */
    private val access: com.nuvio.tv.core.rctvcontrol.RctvAccessManager
) : ViewModel() {

    private val _state = MutableStateFlow(GameCenterUiState())
    val state: StateFlow<GameCenterUiState> = _state.asStateFlow()

    private var sportsEvent: SportsEvent? = null
    private var channel: LiveTvChannel? = null
    /** The channel playing and its program on now ("<channel id>|<program start>"). */
    private var channelKey: String? = null
    private var channelText: String? = null
    private var epgByChannel: Map<String, List<EpgProgram>> = emptyMap()
    /** The game found on the channel playing (null: none, or not looked for yet). */
    private var channelEvent: SportsEvent? = null
    private var searchedKey: String? = null
    private var open = false
    private var pollJob: Job? = null
    private var findJob: Job? = null
    private var soonJob: Job? = null

    /** The game the player was opened for (Sports, Home, the Library, Scores); null: none, or another channel now. */
    fun bindSportsGame(event: SportsEvent?) {
        if (sportsEvent?.id == event?.id) return
        // Another channel chosen: the game stays if that channel shows it too ([bindChannel]).
        if (event == null) sportsEvent?.let { channelEvent = it }
        sportsEvent = event
        changed()
    }

    /**
     * RCTV (owner: "no importa dónde lo cojas… me va a salir todo lo del juego"): the channel playing
     * and its program on now, when no game was said (the Guide, Home's channels, the channel's page,
     * a recording). Its game is looked for the way Sports finds a game's channels: in a moment when
     * the channel or its program says a sport; otherwise when the controls or the panel show.
     */
    fun bindChannel(channel: LiveTvChannel?, program: EpgProgram?, epg: Map<String, List<EpgProgram>>) {
        epgByChannel = epg
        val key = channel?.let { "${it.id}|${program?.startMs ?: 0L}" }
        if (key == channelKey) return
        channelKey = key
        this.channel = channel
        val text = channel?.let { textOf(it, program) }
        channelText = text
        searchedKey = null
        findJob?.cancel()
        soonJob?.cancel()
        // Another channel of the same game (a team's own channel, another version): the game stays
        // while it's looked for, so the title doesn't change meanwhile.
        channelEvent = channelEvent?.takeIf { text != null && LiveGameFinder.namesTeamOf(text, it) }
        changed()
        if (channel != null && text != null && sportsEvent == null && saysSport(channel, text)) {
            soonJob = viewModelScope.launch {
                delay(LOOK_SOON_MS)
                searchChannelGame()
            }
        }
    }

    private fun searchChannelGame() {
        val channel = channel ?: return
        val text = channelText ?: return
        val key = channelKey
        if (sportsEvent != null || searchedKey == key || findJob?.isActive == true) return
        if (_state.value.eventId == null) _state.update { it.copy(isLoading = true) }
        val epg = epgByChannel
        findJob = viewModelScope.launch {
            val games = withContext(Dispatchers.IO) { quietly { espn.gamesForProgram(text) } }.orEmpty()
            val found = withContext(Dispatchers.Default) {
                quietly { LiveGameFinder.gameOn(channel, epg, games, System.currentTimeMillis(), text) }
            }
            if (channelKey != key) return@launch
            searchedKey = key
            channelEvent = found
            changed()
            if (found == null) _state.update { it.copy(isLoading = false, unavailable = true) }
        }
    }

    /**
     * The live controls showed: when no game was said, the channel's game is looked for (once per
     * program), so the stats button shows only for a game.
     */
    fun lookForGame() {
        if (currentEvent() == null) searchChannelGame()
    }

        /** The panel opened or closed: it's kept up to date only while it's open. */
    fun setOpen(value: Boolean) {
        if (open == value) return
        open = value
        restartPolling()
    }

    private fun currentEvent(): SportsEvent? = sportsEvent ?: channelEvent

    private fun currentEventId(): String? = currentEvent()?.id

    private fun changed() {
        val event = currentEvent()
        if (_state.value.eventId != event?.id) {
            _state.value = GameCenterUiState(eventId = event?.id, event = event)
        } else if (event != null && _state.value.event == null) {
            _state.update { it.copy(event = event) }
        }
        restartPolling()
    }

    private fun restartPolling() {
        pollJob?.cancel()
        pollJob = null
        if (!open) return
        val id = currentEventId()
        if (id == null) {
            searchChannelGame()
            return
        }
        pollJob = viewModelScope.launch {
            while (isActive) {
                refresh(id)
                val live = _state.value.center?.status == SportsEventStatus.LIVE ||
                    _state.value.games.any { it.status == SportsEventStatus.LIVE }
                delay(if (live) LIVE_REFRESH_MS else IDLE_REFRESH_MS)
            }
        }
    }

    private suspend fun refresh(id: String) {
        if (_state.value.center == null) _state.update { it.copy(isLoading = true) }
        val (center, games) = withContext(Dispatchers.IO) {
            coroutineScope {
                val center = async { quietly { espn.fetchGameCenter(id, access::espnGameSummary) } }
                val games = async { quietly { espn.fetchLeagueGamesOf(id) } }
                center.await() to games.await()
            }
        }
        _state.update { state ->
            if (state.eventId != id) {
                state
            } else {
                state.copy(
                    center = center ?: state.center,
                    games = games?.let(::ordered) ?: state.games,
                    isLoading = false,
                    unavailable = center == null && state.center == null
                )
            }
        }
    }

    /** Live games first (as ESPN lists them), then the next ones by time, then the finished. */
    private fun ordered(games: List<SportsEvent>): List<SportsEvent> {
        val live = games.filter { it.status == SportsEventStatus.LIVE }
        val next = games.filter { it.status == SportsEventStatus.UPCOMING }.sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
        val done = games.filter { it.status == SportsEventStatus.FINISHED }
        return (live + next + done).take(MAX_GAMES)
    }

    /** The channel's program and name, as the guide has them. */
    private fun textOf(channel: LiveTvChannel, program: EpgProgram?): String = listOfNotNull(
        program?.title, program?.subtitle, program?.description?.take(PROGRAM_TEXT_CHARS),
        channel.name, channel.groupTitle, channel.guideCategory
    ).joinToString(" ")

    /** The channel or its program says a sport: its game is looked for as it plays. */
    private fun saysSport(channel: LiveTvChannel, text: String): Boolean {
        if (espn.namesSport(text)) return true
        val labels = LiveGameFinder.plainWords(listOfNotNull(channel.name, channel.groupTitle, channel.guideCategory).joinToString(" "))
        return SPORTS_WORDS.any { " $labels ".contains(" $it") }
    }

    /** A read that can fail (no connection, ESPN down): null then; leaving still stops it. */
    private inline fun <T> quietly(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val LIVE_REFRESH_MS = 20_000L
        /** RCTV: a channel that says a sport: its game is looked for this long after it plays (not while zapping). */
        const val LOOK_SOON_MS = 3_000L
        const val PROGRAM_TEXT_CHARS = 300
        /** Words of a sports channel or its group ("ESPN", "FOX Sports 1", "Deportes", "NFL | Saints"). */
        val SPORTS_WORDS = listOf("sport", "espn", "deporte", "nfl", "nba", "mlb", "nhl", "ncaa", "mls", "tudn", "bein", "dazn")
        const val IDLE_REFRESH_MS = 60_000L
        const val MAX_GAMES = 30
    }
}
