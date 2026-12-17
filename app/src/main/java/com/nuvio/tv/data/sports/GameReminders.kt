package com.nuvio.tv.data.sports

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.SportsLibraryStore
import com.nuvio.tv.data.local.SportsPreferencesDataStore
import com.nuvio.tv.data.remote.espn.EspnSportsClient
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.domain.model.hasTeam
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV (owner: "cuando faltan 10 minutos para un juego, 5 minutos y 2 minutos… juegos que está en la
 * librería de la persona… y ahí tú le das y te lleva el juego"): the games of the profile's Library
 * (its teams, in every competition, and the games kept there) reminded at the top 10, 5 and 2
 * minutes before they start; the 2 minutes one offers Watch. Their times come from each team's ESPN
 * schedule, read every hour and once more 20 minutes before each game (a time can move). Not for
 * a game being watched already; one reminder at a time (the soonest game first).
 */
@Singleton
class GameReminders @Inject constructor(
    private val espn: EspnSportsClient,
    private val sportsLibraryStore: SportsLibraryStore,
    private val sportsPreferences: SportsPreferencesDataStore,
    private val profileManager: ProfileManager,
    // RCTV (owner, 17 Dec): a DVR show's bell: its next new episode reminded too.
    private val cloudDvr: com.nuvio.tv.data.dvr.CloudDvr,
    private val showBells: com.nuvio.tv.data.dvr.DvrShowBells
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = java.util.concurrent.atomic.AtomicBoolean(false)
    private val lock = Mutex()

    private val _reminder = MutableStateFlow<GameReminder?>(null)
    /** The reminder to show now (null: none). */
    val reminder: StateFlow<GameReminder?> = _reminder.asStateFlow()

    /** The profile's teams and the games they play soon (by ESPN's number). */
    @Volatile private var teams: List<SportsTeam> = emptyList()
    @Volatile private var keptGames: List<SportsEvent> = emptyList()
    private val games = ConcurrentHashMap<String, SportsEvent>()
    private val verified = ConcurrentHashMap.newKeySet<String>()
    /** The reminders shown (or closed) this session. */
    private val shown = ConcurrentHashMap.newKeySet<String>()

    /** Starts watching the Library's games (once; the app's screens call it). */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        // The profile's teams: My Teams (as the Library shows them) and the games kept in the Library.
        scope.launch {
            combine(
                profileManager.activeProfileId,
                sportsLibraryStore.teams,
                sportsPreferences.favoriteTeamIds,
                sportsLibraryStore.eventDetails
            ) { _, saved, ids, events ->
                saved.map { it.team }.filter { ids.hasTeam(it) } to events.values.toList()
            }.distinctUntilChanged().collectLatest { (followed, kept) ->
                teams = followed
                keptGames = kept
                games.clear()
                verified.clear()
                _reminder.value = null
                // Every hour, each team's schedule again.
                while (true) {
                    runCatching { readSchedules() }
                    delay(SCHEDULES_EVERY_MS)
                }
            }
        }
        // The clock: which reminder is due.
        scope.launch {
            while (true) {
                runCatching { tick() }
                delay(TICK_MS)
            }
        }
    }

    /** The reminder closed (the X, Back, or gone by itself): the next stage still comes. */
    fun dismiss(reminder: GameReminder) {
        shown += reminder.key
        if (_reminder.value?.key == reminder.key) _reminder.value = null
    }

    /** Watch chosen: nothing more for that game. */
    fun watched(reminder: GameReminder) {
        ReminderStage.entries.forEach { shown += "${GameReminderRules.gameNumber(reminder.game.id)}:${it.name}" }
        if (_reminder.value?.key == reminder.key) _reminder.value = null
    }

    private suspend fun readSchedules(): Unit = lock.withLock<Unit> {
        val now = System.currentTimeMillis()
        val found = HashMap<String, SportsEvent>()
        teams.forEach { team -> scheduleOf(team).forEach { game -> found[GameReminderRules.gameNumber(game.id)] = game } }
        // A game kept in the Library whose teams aren't followed: its saved time.
        keptGames.forEach { game -> found.putIfAbsent(GameReminderRules.gameNumber(game.id), game) }
        val soon = found.filterValues { GameReminderRules.remindable(it, now) }
        games.keys.retainAll(soon.keys)
        games.putAll(soon)
    }

    /** A team's games starting soon, from its ESPN schedule (every competition it plays). */
    private suspend fun scheduleOf(team: SportsTeam): List<SportsEvent> {
        val feed = team.leagueId?.let { EspnSportsClient.feedForLeagueId(it) } ?: return emptyList()
        val now = System.currentTimeMillis()
        return runCatching { espn.fetchTeamSchedule(feed, team.id, team.leagueName.orEmpty()) }
            .getOrDefault(emptyList())
            .map { it.event }
            .filter { GameReminderRules.remindable(it, now) }
    }

    /** The shows' next new episodes reminded now (by their recording). */
    private val showKeys = ConcurrentHashMap.newKeySet<String>()

    /**
     * RCTV (owner, 17 Dec): the next recording of each show whose bell is on, reminded like a game
     * (its channel's logo, the show's name, its channel; Watch opens its channel).
     */
    private fun syncShows(now: Long) {
        val bells = showBells.rules()
        val wanted = if (bells.isEmpty()) {
            emptyMap()
        } else {
            cloudDvr.recordings.value
                .filter { rec ->
                    rec.status == com.nuvio.tv.data.dvr.DvrStatus.SCHEDULED && rec.ruleId in bells &&
                        rec.startMs - now in 0..GameReminderRules.HORIZON_MS
                }
                .associate { rec -> rec.id to showEvent(rec) }
        }
        showKeys.filterNot { it in wanted.keys }.forEach { key ->
            games.remove(key)
            showKeys.remove(key)
        }
        wanted.forEach { (key, event) ->
            games[key] = event
            showKeys += key
        }
    }

    private fun showEvent(rec: com.nuvio.tv.data.dvr.DvrRecording): SportsEvent {
        val title = rec.ruleTitle.takeIf { it.isNotBlank() && rec.ruleId != null } ?: rec.title
        return SportsEvent(
            id = SHOW_PREFIX + rec.id,
            name = title,
            sportName = null,
            leagueId = null,
            leagueName = rec.channelName,
            homeTeamId = null,
            homeTeamName = title,
            homeTeamBadgeUrl = rec.channelLogo,
            awayTeamId = null,
            awayTeamName = "",
            awayTeamBadgeUrl = null,
            homeScore = null,
            awayScore = null,
            startTimeMs = rec.startMs,
            venue = null,
            status = SportsEventStatus.UPCOMING,
            broadcast = rec.channelName
        )
    }

    private suspend fun tick() {
        val now = System.currentTimeMillis()
        syncShows(now)
        // 20 minutes before: its time checked again (once). Not a show: its time is the recording's.
        games.values.filter { game ->
            if (game.id.startsWith(SHOW_PREFIX)) return@filter false
            val start = game.startTimeMs ?: return@filter false
            start - now in 0..GameReminderRules.VERIFY_BEFORE_MS && GameReminderRules.gameNumber(game.id) !in verified
        }.forEach { game ->
            verified += GameReminderRules.gameNumber(game.id)
            verify(game)
        }
        val current = _reminder.value
        // The one showing: gone at its time (the 10 and 5 minutes ones after a moment), or its game watched.
        if (current != null) {
            val start = current.game.startTimeMs ?: 0L
            val over = if (current.canWatch) now > start + GameReminderRules.WATCH_AFTER_START_MS else false
            if (over || WatchingGame.isWatching(current.game.id)) dismiss(current)
            else {
                // Its minutes as they go ("begins in 1 minute").
                val minutes = GameReminderRules.minutesLeft(start - now)
                if (minutes != current.minutesLeft) _reminder.value = current.copy(minutesLeft = minutes)
                return
            }
        }
        val next = games.values
            .filterNot { WatchingGame.isWatching(it.id) }
            .mapNotNull { GameReminderRules.due(it, now, shown) }
            .minByOrNull { it.game.startTimeMs ?: Long.MAX_VALUE }
            ?: return
        // An earlier stage missed (the app was closed): only the latest one shows.
        ReminderStage.entries.filter { it.minutes > next.stage.minutes }
            .forEach { shown += "${GameReminderRules.gameNumber(next.game.id)}:${it.name}" }
        _reminder.value = next
    }

    /** The game's time read again: moved, started, postponed or over, it's kept as ESPN says now. */
    private suspend fun verify(game: SportsEvent): Unit = lock.withLock<Unit> {
        val number = GameReminderRules.gameNumber(game.id)
        val team = teams.firstOrNull { team ->
            team.id == game.homeTeamId || team.id == game.awayTeamId
        } ?: return@withLock
        val now = System.currentTimeMillis()
        val schedule = runCatching {
            val feed = team.leagueId?.let { EspnSportsClient.feedForLeagueId(it) } ?: return@withLock
            espn.fetchTeamSchedule(feed, team.id, team.leagueName.orEmpty())
        }.getOrNull() ?: return@withLock
        val fresh = schedule.map { it.event }.firstOrNull { GameReminderRules.gameNumber(it.id) == number }
        if (fresh == null || !GameReminderRules.remindable(fresh, now)) {
            games.remove(number)
        } else {
            games[number] = fresh
        }
    }

    companion object {
        /** RCTV: a DVR show's reminder (its recording's id after it). */
        const val SHOW_PREFIX = "dvrshow:"

        const val TICK_MS = 15_000L
        const val SCHEDULES_EVERY_MS = 60L * 60 * 1000
    }
}

/**
 * RCTV (owner: "toda la aplicación va a saber que estoy viendo este juego"): the game the player is
 * showing now, so a reminder of it doesn't come while it's being watched.
 */
object WatchingGame {
    @Volatile var eventId: String? = null

    fun isWatching(gameId: String): Boolean = GameReminderRules.sameGame(eventId, gameId)
}
