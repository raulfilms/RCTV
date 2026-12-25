package com.nuvio.tv.ui.screens.sports

import com.nuvio.tv.domain.model.hasTeam
import com.nuvio.tv.domain.model.SportsTeamKey
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.data.local.LibraryPreferences
import com.nuvio.tv.data.local.SportsLibraryStore
import com.nuvio.tv.data.local.SportsPreferencesDataStore
import com.nuvio.tv.data.remote.espn.EspnSportsClient
import com.nuvio.tv.domain.model.SportsAthlete
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.domain.model.SportsNewsArticle
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.domain.model.SportsTeamGame
import com.nuvio.tv.domain.model.SportsTeamHistory
import com.nuvio.tv.domain.model.SportsTeamProfile
import com.nuvio.tv.domain.model.SportsTeamStatCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLDecoder
import java.util.Locale
import javax.inject.Inject

/**
 * The tabs under a team page's header. RCTV redesign (owner, 25 Dec 2026, his team page): Live &
 * Upcoming, My Recordings, Roster and Stats (News, Videos and History out: "Quítalas").
 */
enum class TeamPageTab { UPCOMING, RECORDINGS, ROSTER, STATS }

/** Loading, loaded (maybe empty) or failed: one tab's data. */
data class TeamTabData<T>(val items: List<T> = emptyList(), val isLoading: Boolean = false, val loaded: Boolean = false)

data class TeamDetailUiState(
    val profile: SportsTeamProfile? = null,
    val isLoadingProfile: Boolean = true,
    val games: List<SportsTeamGame> = emptyList(),
    val isLoadingSchedule: Boolean = true,
    val scheduleFailed: Boolean = false,
    /** The game on now, else the next one, else the last one played: where the schedule opens. */
    val currentGameIndex: Int = 0,
    val roster: TeamTabData<SportsAthlete> = TeamTabData(),
    val stats: TeamTabData<SportsTeamStatCategory> = TeamTabData(),
    val news: TeamTabData<SportsNewsArticle> = TeamTabData(),
    val history: SportsTeamHistory? = null,
    val isLoadingHistory: Boolean = false,
    val historyLoaded: Boolean = false,
    /** Every team of the league ("All NFL Teams"), with their colors. */
    val leagueTeams: List<SportsTeam> = emptyList(),
    /** Which season the stats are for ("2025-26 Regular Season", "2026-27 English Premier League"). */
    val statsSeason: String? = null,
    /** Each game's players, by event id, then by team id (loaded as the games show). */
    val gamePlayers: Map<String, Map<String, List<SportsAthlete>>> = emptyMap(),
    val isInLibrary: Boolean = false,
    val favoriteTeamIds: Set<String> = emptySet(),
    val favoriteSportNames: Set<String> = emptySet(),
    val libraryEventIds: Set<String> = emptySet(),
    // RCTV redesign (owner's team page).
    /** "Notify Me" is on for this team (this profile). */
    val isNotifying: Boolean = false,
    /** The account records (Cloud DVR on): Record Team shows. */
    val dvrOn: Boolean = false,
    /** This team's recorded games (and the one recording now), newest first. */
    val recordings: List<com.nuvio.tv.data.dvr.DvrRecording> = emptyList(),
    /** The head coach (the manager in baseball). */
    val coaches: List<com.nuvio.tv.domain.model.SportsCoach> = emptyList(),
    /** Each player's season numbers, by ESPN's id (they come in as they're read). */
    val playerSeasons: Map<String, com.nuvio.tv.domain.model.SportsPlayerSeason> = emptyMap(),
    /** The team's leaders in each stat. */
    val leaders: List<com.nuvio.tv.domain.model.SportsLeaderCategory> = emptyList(),
    val isLoadingPlayers: Boolean = false,
    /** The season the players' numbers are for (2026). */
    val playersSeasonYear: Int? = null
)

/** How long the roster's photos wait for the team's name from its profile (it's asked for at the same time). */
private const val PROFILE_WAIT_MS = 8_000L

/** RCTV redesign: the players' season numbers read at once (one request each), and at most how many players. */
private const val PLAYER_READS_AT_ONCE = 4
private const val MAX_PLAYERS_READ = 90

/**
 * RCTV redesign (owner, "My Recordings"): the account's recordings of [teamName]'s games (recorded,
 * or recording now), newest first.
 */
internal fun teamRecordingsOf(recordings: List<com.nuvio.tv.data.dvr.DvrRecording>, teamName: String): List<com.nuvio.tv.data.dvr.DvrRecording> {
    val name = teamName.trim()
    if (name.isBlank()) return emptyList()
    return recordings.filter { rec ->
        (rec.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDED || rec.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING) &&
            (rec.teams.any { it.equals(name, ignoreCase = true) } || rec.title.contains(name, ignoreCase = true))
    }.sortedByDescending { it.startMs }
}

/**
 * Backs a team's page: its header (city, name, record, standing), its schedule (the whole season,
 * opening on the game or week on now), roster, stats, news and history, all from ESPN (history from
 * Wikipedia). "Add to Library" puts the team in My Teams (the Library's teams).
 */
@HiltViewModel
class TeamDetailViewModel @Inject constructor(
    private val client: EspnSportsClient,
    private val preferences: SportsPreferencesDataStore,
    private val libraryPreferences: LibraryPreferences,
    private val sportsLibraryStore: SportsLibraryStore,
    private val playerPhotos: com.nuvio.tv.data.remote.sportsdb.PlayerPhotoFinder,
    private val bananaBallLive: BananaBallLive,
    private val cloudDvr: com.nuvio.tv.data.dvr.CloudDvr,
    private val guideLoader: com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private fun arg(name: String): String? = savedStateHandle.get<String>(name)
        ?.let { value -> runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value) }
        ?.takeIf { it.isNotBlank() }

    val leagueId: String = arg("leagueId").orEmpty()
    val teamId: String = arg("teamId").orEmpty()
    private val feed: EspnSportsClient.Feed? = EspnSportsClient.feedForLeagueId(leagueId)

    /** What the page knows before ESPN answers (from the tile that opened it). */
    val initialName: String = arg("name").orEmpty()
    val initialBadgeUrl: String? = arg("badgeUrl")
    val initialColor: String? = arg("color")

    val isSoccer: Boolean = feed?.sportPath == "soccer" || leagueId.startsWith("soccer")

    /** "NFL", "La Liga". */
    val leagueLabel: String = EspnSportsClient.TEAMS_FILTERS.firstOrNull { it.id == leagueId }?.label
        ?: leagueId.substringAfter(':').uppercase(Locale.US)

    private val _uiState = MutableStateFlow(TeamDetailUiState())
    val uiState: StateFlow<TeamDetailUiState> = _uiState.asStateFlow()

    private val loadingPlayers = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            preferences.favoriteTeamIds.collect { ids ->
                _uiState.update { it.copy(favoriteTeamIds = ids, isInLibrary = ids.hasTeam(leagueId, teamId)) }
            }
        }
        viewModelScope.launch {
            preferences.favoriteSports.collect { sports -> _uiState.update { it.copy(favoriteSportNames = sports) } }
        }
        viewModelScope.launch {
            preferences.notifyTeamKeys.collect { keys ->
                _uiState.update { it.copy(isNotifying = TeamGameAlerts.keyOf(leagueId, teamId) in keys) }
            }
        }
        viewModelScope.launch { cloudDvr.enabled.collect { on -> _uiState.update { it.copy(dvrOn = on) } } }
        // RCTV redesign (owner, "My Recordings"): this team's games the account recorded.
        viewModelScope.launch {
            val names = _uiState.map { it.profile?.displayName ?: initialName }.distinctUntilChanged()
            kotlinx.coroutines.flow.combine(cloudDvr.recordings, names) { recordings, name ->
                teamRecordingsOf(recordings, name)
            }.collect { list -> _uiState.update { if (it.recordings == list) it else it.copy(recordings = list) } }
        }
        viewModelScope.launch {
            libraryPreferences.libraryItems.collect { items ->
                val ids = items.filter { it.type.equals(SPORTS_EVENT_LIBRARY_TYPE, ignoreCase = true) }.map { it.id }.toSet()
                _uiState.update { it.copy(libraryEventIds = ids) }
            }
        }
        load()
    }

    private fun load() {
        val feed = feed
        if (feed == null || teamId.isBlank()) {
            _uiState.update { it.copy(isLoadingProfile = false, isLoadingSchedule = false, scheduleFailed = true) }
            return
        }
        viewModelScope.launch {
            val profile = withContext(Dispatchers.IO) { runCatching { client.fetchTeamProfile(feed, teamId) }.getOrNull() }
            _uiState.update { it.copy(profile = profile, isLoadingProfile = false) }
        }
        viewModelScope.launch {
            val leagueTeams = async(Dispatchers.IO) { runCatching { client.fetchTeams(feed) }.getOrDefault(emptyList()) }
            val games = withContext(Dispatchers.IO) {
                runCatching { client.fetchTeamSchedule(feed, teamId, leagueLabel) }
            }
            val teams = leagueTeams.await()
            val colors = teams.associate { it.id to it.color }
            // The schedule has no colors for the other teams: the league's teams do.
            val now = System.currentTimeMillis()
            val list = games.getOrDefault(emptyList()).map { game ->
                // As the clock has it: a game whose start time has come is live.
                val event = game.event.withClock(now)
                game.copy(
                    event = event.copy(
                        homeTeamColor = event.homeTeamColor ?: colors[event.homeTeamId],
                        awayTeamColor = event.awayTeamColor ?: colors[event.awayTeamId]
                    )
                )
            }
            _uiState.update {
                it.copy(
                    games = list,
                    currentGameIndex = currentIndexOf(list),
                    isLoadingSchedule = false,
                    scheduleFailed = games.isFailure,
                    leagueTeams = teams.sortedBy { team -> team.name }
                )
            }
        }
    }

    /** While the page shows (call it from the page): a game whose start time has come goes live. */
    suspend fun keepCurrent() {
        while (true) {
            kotlinx.coroutines.delay(SPORTS_CLOCK_TICK_MS)
            // Banana Ball's games on now (on TV, or streaming on YouTube).
            runCatching { bananaBallLive.refresh(_uiState.value.games.map { it.event }) }
            val now = System.currentTimeMillis()
            _uiState.update { state ->
                val started = state.games.any { it.event.status == SportsEventStatus.UPCOMING && it.event.isLiveAt(now) }
                if (!started) return@update state
                state.copy(games = state.games.map { game -> game.copy(event = game.event.withClock(now)) })
            }
        }
    }

    /** The game on now, else the next one, else the last one. */
    private fun currentIndexOf(games: List<SportsTeamGame>): Int {
        if (games.isEmpty()) return 0
        games.indexOfFirst { it.event.status == SportsEventStatus.LIVE }.takeIf { it >= 0 }?.let { return it }
        games.indexOfFirst { it.event.status == SportsEventStatus.UPCOMING }.takeIf { it >= 0 }?.let { return it }
        return games.lastIndex
    }

    fun onTabShown(tab: TeamPageTab) {
        when (tab) {
            TeamPageTab.ROSTER -> loadRoster()
            TeamPageTab.STATS -> {
                loadRoster()
                loadStats()
            }
            TeamPageTab.UPCOMING, TeamPageTab.RECORDINGS -> Unit
        }
    }

    private fun loadRoster() {
        val feed = feed ?: return
        val state = _uiState.value.roster
        if (state.isLoading || state.loaded) return
        _uiState.update { it.copy(roster = it.roster.copy(isLoading = true)) }
        viewModelScope.launch {
            val page = withContext(Dispatchers.IO) {
                runCatching { client.fetchTeamRosterPage(feed, teamId) }.getOrDefault(com.nuvio.tv.domain.model.SportsTeamRoster(emptyList()))
            }
            val roster = page.athletes
            _uiState.update {
                it.copy(roster = TeamTabData(items = roster, isLoading = false, loaded = true), coaches = page.coaches)
            }
            launch { loadPlayerSeasons(feed, roster, page.seasonYear) }
            fillRosterPhotos(roster)
        }
    }

    /**
     * RCTV redesign (owner: the stat on each roster card, the Stats tables): the team's leaders and
     * every player's season numbers, a few at a time, shown as they come. The season the roster is for;
     * the one before when that one has nothing yet (it hasn't started).
     */
    private suspend fun loadPlayerSeasons(feed: EspnSportsClient.Feed, roster: List<SportsAthlete>, rosterYear: Int?) {
        val profile = TeamStatsProfiles.of(feed.sportPath) ?: return
        if (roster.isEmpty()) return
        _uiState.update { it.copy(isLoadingPlayers = true) }
        val type = profile.seasonType
        val firstYear = rosterYear ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        var year = firstYear
        var leaders = withContext(Dispatchers.IO) { runCatching { client.fetchTeamLeaders(feed, teamId, year, type) }.getOrDefault(emptyList()) }
        if (leaders.isEmpty()) {
            val before = withContext(Dispatchers.IO) {
                runCatching { client.fetchTeamLeaders(feed, teamId, firstYear - 1, type) }.getOrDefault(emptyList())
            }
            if (before.isNotEmpty()) {
                year = firstYear - 1
                leaders = before
            }
        }
        _uiState.update { it.copy(leaders = leaders, playersSeasonYear = year) }
        val gate = kotlinx.coroutines.sync.Semaphore(PLAYER_READS_AT_ONCE)
        kotlinx.coroutines.coroutineScope {
            roster.take(MAX_PLAYERS_READ).forEach { athlete ->
                launch {
                    gate.acquire()
                    try {
                        val season = withContext(Dispatchers.IO) {
                            runCatching { client.fetchPlayerSeason(feed, athlete.id, year, type) }.getOrNull()
                        } ?: return@launch
                        _uiState.update { it.copy(playerSeasons = it.playerSeasons + (athlete.id to season)) }
                    } finally {
                        gate.release()
                    }
                }
            }
        }
        _uiState.update { it.copy(isLoadingPlayers = false) }
    }

    /** "Notify Me" / "Stop Notifying Me": this team's games tell this profile when they start. */
    fun toggleNotify() {
        viewModelScope.launch { preferences.toggleNotifyTeam(TeamGameAlerts.keyOf(leagueId, teamId)) }
    }

    /**
     * A recorded game of this team plays (RCTV, owner: on its channel in the live TV player, where
     * this profile left it). [onRoute] opens it; false when it can't play.
     */
    fun playRecording(recording: com.nuvio.tv.data.dvr.DvrRecording, onRoute: (String) -> Unit, onFailed: () -> Unit) {
        viewModelScope.launch {
            val route = com.nuvio.tv.ui.screens.player.dvrPlayRoute(recording, cloudDvr.resumeMs(recording), guideLoader.guide.value) {
                cloudDvr.playUrl(it)
            }
            if (route == null) onFailed() else onRoute(route)
        }
    }

    /**
     * The players ESPN has no photo of (soccer players, mostly): their photos from TheSportsDB, in
     * the roster's order, shown as they come. College players aren't on TheSportsDB: not looked for.
     */
    private suspend fun fillRosterPhotos(roster: List<SportsAthlete>) {
        val feed = feed ?: return
        if (feed.leaguePath.contains("college")) return
        val missing = roster.filter { it.headshotUrl.isNullOrBlank() }
        if (missing.isEmpty()) return
        // The team's name as ESPN has it ("Real Madrid"), once its profile is in (it's asked for at the same time).
        val team = withTimeoutOrNull(PROFILE_WAIT_MS) {
            _uiState.first { !it.isLoadingProfile }.profile?.displayName
        } ?: _uiState.value.profile?.displayName ?: initialName
        playerPhotos.findPhotos(
            players = missing.map { com.nuvio.tv.data.remote.sportsdb.PlayerPhotoFinder.PlayerQuery(it.id, it.name) },
            team = team,
            sportPath = feed.sportPath
        ) { playerId, photo ->
            _uiState.update { state ->
                val items = state.roster.items.map { if (it.id == playerId) it.copy(headshotUrl = photo) else it }
                state.copy(roster = state.roster.copy(items = items))
            }
        }
    }

    private fun loadStats() {
        val feed = feed ?: return
        val state = _uiState.value.stats
        if (state.isLoading || state.loaded) return
        _uiState.update { it.copy(stats = it.stats.copy(isLoading = true)) }
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { runCatching { client.fetchTeamStats(feed, teamId) }.getOrNull() }
            _uiState.update {
                it.copy(
                    stats = TeamTabData(items = stats?.categories.orEmpty(), isLoading = false, loaded = true),
                    statsSeason = stats?.seasonLabel
                )
            }
        }
    }

    /** A game's players (its leaders' photos), the first time its card shows. */
    fun loadGamePlayers(game: SportsTeamGame) {
        val feed = feed ?: return
        val eventId = game.event.id
        if (eventId in _uiState.value.gamePlayers || !loadingPlayers.add(eventId)) return
        val parsed = EspnSportsClient.parseEventId(eventId) ?: return
        val rawId = parsed.rawEventId
        // The game's own competition (a club's Champions League game, say).
        val gameFeed = if (parsed.leaguePath != feed.leaguePath) feed.copy(leaguePath = parsed.leaguePath) else feed
        viewModelScope.launch {
            val players = withContext(Dispatchers.IO) {
                runCatching { client.fetchGamePlayers(gameFeed, rawId) }.getOrDefault(emptyMap())
            }
            // The schedule's own leaders fill in a team the summary has none for.
            val merged = LinkedHashMap(game.leaders.mapValues { (_, list) -> list.filter { it.headshotUrl != null } })
            players.forEach { (team, list) -> if (list.isNotEmpty()) merged[team] = list }
            _uiState.update { it.copy(gamePlayers = it.gamePlayers + (eventId to merged)) }
        }
    }

    /** Add to Library: the team into My Teams (and the Library's teams), or back out. */
    fun toggleLibrary() {
        viewModelScope.launch {
            if (!preferences.favoriteTeamIds.value.hasTeam(leagueId, teamId)) {
                runCatching { sportsLibraryStore.rememberTeams(listOf(teamForLibrary())) }
            }
            preferences.toggleFavoriteTeam(SportsTeamKey.of(leagueId, teamId))
        }
    }

    /** "My Teams" by team and league ([SportsTeamKey]): [teamKey] is the team with its league. */
    fun toggleFavoriteTeam(teamKey: String) {
        viewModelScope.launch {
            val saved = preferences.favoriteTeamIds.value
            val isFavorite = teamKey in saved || SportsTeamKey.teamIdOf(teamKey) in saved
            if (teamKey == SportsTeamKey.of(leagueId, teamId) && !isFavorite) {
                runCatching { sportsLibraryStore.rememberTeams(listOf(teamForLibrary())) }
            } else if (!isFavorite) {
                _uiState.value.leagueTeams.firstOrNull { SportsTeamKey.of(it) == teamKey }?.let { team ->
                    runCatching { sportsLibraryStore.rememberTeams(listOf(team)) }
                }
            }
            preferences.toggleFavoriteTeam(teamKey)
        }
    }

    fun toggleFavoriteSport(sportName: String) {
        viewModelScope.launch { preferences.toggleFavoriteSport(sportName) }
    }

    /** A game in or out of the Library. */
    fun toggleLibraryEvent(event: SportsEvent) {
        viewModelScope.launch {
            if (event.id in _uiState.value.libraryEventIds) {
                libraryPreferences.removeItem(itemId = event.id, itemType = SPORTS_EVENT_LIBRARY_TYPE)
            } else {
                runCatching { sportsLibraryStore.rememberEvent(event) }
                libraryPreferences.addItem(item = event.toSavedLibraryItem())
            }
        }
    }

    /** The team as My Teams keeps it. */
    fun teamForLibrary(): SportsTeam {
        val profile = _uiState.value.profile
        return SportsTeam(
            id = teamId,
            name = profile?.displayName ?: initialName,
            shortName = profile?.abbreviation,
            sportName = feed?.sportLabel,
            leagueId = leagueId,
            leagueName = leagueLabel,
            badgeUrl = profile?.logoUrl ?: initialBadgeUrl,
            color = profile?.color ?: initialColor
        )
    }
}
