@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.sports

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.domain.model.SportsLeague
import com.nuvio.tv.domain.model.SportsStandingEntry
import com.nuvio.tv.domain.model.SportsStandingsGroup
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.domain.model.hasTeam
import com.nuvio.tv.ui.theme.RctvBackground
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val LiveRed = Color(0xFFE5202E)
private val StarGold = Color(0xFFF5C542)
private val TableHead = Color(0xFF1E2A40)
private val TileWidth = 196.dp
private val TileHeight = 106.dp
private val TileGap = 18.dp
private const val TEAMS_PER_ROW = 4
private const val TABS_ITEM = 1

/**
 * A league's own page. RCTV redesign (owner, 26 Dec 2026, his NFL page): the league's name ("NFL
 * Football") and Add to library (My Sports) on the app's background, the league's logo big on its
 * color on the right, then Schedule (the whole season from today, by day: a live game plays, a coming
 * one opens its page), My Recordings (his team pages' cards), Teams (his Sports cards, My Teams first
 * with their star; one opens its page) and Standings (his Mets stats tables). Home, News and
 * Highlights are out ("Quítalas").
 */
@Composable
fun LeagueDetailScreen(
    modifier: Modifier = Modifier,
    onPlayEvent: (SportsEvent) -> Unit = {},
    /** A team's page. */
    onOpenTeam: (SportsTeam) -> Unit = {},
    /** A recorded game's player. */
    onOpenRoute: (String) -> Unit = {},
    viewModel: LeagueDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    // While the page shows: games go live on time.
    LaunchedEffect(viewModel) { viewModel.keepCurrent() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val leagueId = viewModel.leagueId
    val league = uiState.league
    val shortName = league?.let(::sportsLeagueShortName).orEmpty()
    val title = league?.let { leagueTitleOf(shortName, it) }.orEmpty()
    val logoUrl = leagueLogoOf(leagueId) ?: league?.badgeUrl
    val panelColor = leaguePanelColor(leagueId, league?.name.orEmpty())
    val tab = uiState.selectedTab

    val listState = rememberLazyListState()
    // Down in the page, his second picture: the tabs on top, the league's name and a faint logo on the right.
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val panelAlpha by animateFloatAsState(if (scrolled) 0f else 1f, label = "panel")
    val firstButton = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusSoon(firstButton) }
    var contentFocused by remember { mutableStateOf(false) }
    LaunchedEffect(contentFocused) {
        if (contentFocused && listState.firstVisibleItemIndex == 0) listState.animateScrollToItem(TABS_ITEM)
    }

    // The season's next weeks as the list nears its end.
    val latest by rememberUpdatedState(uiState)
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            latest.selectedTab == LeagueDetailTab.SCHEDULE && !latest.isLoadingSeason && !latest.seasonDone &&
                last >= info.totalItemsCount - 8
        }.collect { nearEnd -> if (nearEnd) viewModel.loadMoreSchedule() }
    }

    val contentModifier = Modifier.onFocusChanged { if (it.hasFocus) contentFocused = true }
    Box(modifier = modifier.fillMaxSize()) {
        RctvBackground()
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = panelAlpha }) {
            TeamPanel(color = panelColor, logoUrl = logoUrl, showLogo = true)
        }
        if (panelAlpha < 1f) {
            Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - panelAlpha }) {
                if (!logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        alpha = 0.10f,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 70.dp, bottom = 60.dp)
                            .size(200.dp)
                    )
                }
                Text(
                    text = shortName,
                    color = Color.White,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 34.dp, end = 60.dp)
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp)
        ) {
            item(key = "header") {
                LeagueHeader(
                    title = title,
                    inMySports = uiState.inMySports,
                    firstButton = firstButton,
                    onToggle = viewModel::toggleMySports,
                    modifier = Modifier.onFocusChanged {
                        if (it.hasFocus) {
                            contentFocused = false
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    }
                )
            }
            item(key = "tabs") {
                PillTabs(
                    selected = tab,
                    onSelect = viewModel::selectTab,
                    modifier = Modifier
                        .padding(top = 18.dp, bottom = 22.dp)
                        .onFocusChanged { if (it.hasFocus) contentFocused = false }
                )
            }
            when (tab) {
                LeagueDetailTab.SCHEDULE -> scheduleItems(
                    events = uiState.seasonEvents,
                    loading = uiState.isLoadingSeason || (!uiState.seasonDone && uiState.seasonEvents.isEmpty()),
                    context = context,
                    itemModifier = contentModifier,
                    onOpen = onPlayEvent
                )
                LeagueDetailTab.RECORDINGS -> {
                    item(key = "rec-head") {
                        Column(modifier = Modifier.padding(start = PageStart, bottom = 12.dp)) {
                            Text(
                                text = stringResource(R.string.rctv_league_recorded_games),
                                color = Color.White,
                                fontFamily = RctvDesign.BodyFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp
                            )
                            if (uiState.recordings.isNotEmpty()) {
                                Text(
                                    text = pluralStringResource(R.plurals.rctv_league_recordings, uiState.recordings.size, uiState.recordings.size),
                                    color = RctvDesign.TextMuted,
                                    fontFamily = RctvDesign.BodyFont,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    item(key = "rec-row") {
                        Box(modifier = contentModifier) {
                            RecordingsRow(
                                recordings = uiState.recordings,
                                leagueTeams = uiState.teams,
                                leagueLogo = null,
                                onPlay = { recording ->
                                    viewModel.playRecording(recording, onOpenRoute) {
                                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                                            context, R.string.dvr_play_failed, android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                },
                                emptyText = R.string.rctv_league_no_recordings
                            )
                        }
                    }
                }
                LeagueDetailTab.TEAMS -> teamsItems(
                    teams = uiState.teams,
                    favoriteTeamIds = uiState.favoriteTeamIds,
                    loading = uiState.isLoadingTeams || !uiState.teamsLoaded,
                    itemModifier = contentModifier,
                    onOpenTeam = onOpenTeam
                )
                LeagueDetailTab.STANDINGS -> standingsItems(
                    groups = uiState.standings,
                    loading = uiState.isLoadingStandings || !uiState.standingsLoaded,
                    itemModifier = contentModifier
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Header

/** "NFL" to "NFL Football"; a league's long name stays as it is. */
private fun leagueTitleOf(shortName: String, league: SportsLeague): String {
    val sport = league.sportName.trim()
    val withSport = sport in TITLE_SPORTS && shortName.length <= 5 &&
        shortName.none { it.isLowerCase() } && !shortName.contains(sport, ignoreCase = true)
    return if (withSport) "$shortName $sport" else shortName
}

private val TITLE_SPORTS = setOf("Football", "Basketball", "Baseball", "Hockey", "Soccer")

/** The league's color on the right (the NFL's red, as in his design). */
private fun leaguePanelColor(leagueId: String, name: String): Color = when (leagueId.substringAfter(':')) {
    "nfl" -> Color(0xFFD6391F)
    else -> vivid(sportsLeagueColor(leagueId, name))
}

@Composable
private fun LeagueHeader(
    title: String,
    inMySports: Boolean,
    firstButton: FocusRequester,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(start = PageStart, top = 126.dp)
            .widthIn(max = 440.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 36.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(58.dp))
        ActionButton(
            icon = if (inMySports) Icons.Filled.CheckCircle else Icons.Filled.AddCircleOutline,
            text = stringResource(if (inMySports) R.string.rctv_league_added_library else R.string.rctv_league_add_library),
            onClick = onToggle,
            modifier = Modifier
                .width(230.dp)
                .focusRequester(firstButton)
        )
        Spacer(modifier = Modifier.height(124.dp))
    }
}

// ------------------------------------------------------------------ Tabs

@Composable
private fun PillTabs(selected: LeagueDetailTab, onSelect: (LeagueDetailTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = PageStart),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LeagueDetailTab.entries.forEach { tab ->
            PillTab(
                text = stringResource(
                    when (tab) {
                        LeagueDetailTab.SCHEDULE -> R.string.rctv_league_tab_schedule
                        LeagueDetailTab.RECORDINGS -> R.string.rctv_league_tab_recordings
                        LeagueDetailTab.TEAMS -> R.string.rctv_league_tab_teams
                        LeagueDetailTab.STANDINGS -> R.string.rctv_league_tab_standings
                    }
                ),
                selected = tab == selected,
                onFocused = { if (tab != selected) onSelect(tab) }
            )
        }
    }
}

/** His pills: white when the remote is on one, royal blue for the one shown, glass for the rest. */
@Composable
private fun PillTab(text: String, selected: Boolean, onFocused: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Surface(
        onClick = onFocused,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) RctvDesign.MenuSelected else RctvDesign.Glass.copy(alpha = 0.85f),
            focusedContainerColor = Color.White,
            pressedContainerColor = Color.White,
            contentColor = if (selected) Color.White else RctvDesign.TextSoft,
            focusedContentColor = RctvDesign.Midnight,
            pressedContentColor = RctvDesign.Midnight
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, if (selected) RctvDesign.RoyalLight.copy(alpha = 0.55f) else Color.Transparent),
                shape = shape
            )
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier
            .height(34.dp)
            .onFocusChanged { if (it.isFocused) onFocused() }
    ) {
        Box(modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text = text, fontFamily = RctvDesign.BodyFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ Schedule

/** The season by day: "Today", then "Thursday, Sep 14"..., each game a row. */
private fun androidx.compose.foundation.lazy.LazyListScope.scheduleItems(
    events: List<SportsEvent>,
    loading: Boolean,
    context: android.content.Context,
    itemModifier: Modifier,
    onOpen: (SportsEvent) -> Unit
) {
    val days = events.groupBy { dayStartOf(it.startTimeMs ?: 0L) }.toSortedMap()
    if (days.isEmpty()) {
        item(key = "schedule-empty") {
            LeagueMessage(stringResource(if (loading) R.string.rctv_team_loading else R.string.rctv_league_no_games))
        }
        return
    }
    days.forEach { (day, games) ->
        item(key = "day-$day") { DayHeading(dayLabelOf(context, day)) }
        items(games, key = { "game-${it.id}" }) { event ->
            ScheduleRow(event = event, modifier = itemModifier, onClick = { onOpen(event) })
        }
    }
    if (loading) {
        item(key = "schedule-more") { LeagueMessage(stringResource(R.string.rctv_team_loading)) }
    }
}

@Composable
private fun DayHeading(text: String) {
    Text(
        text = text,
        color = Color.White,
        fontFamily = RctvDesign.BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        modifier = Modifier.padding(start = PageStart, top = 14.dp, bottom = 10.dp)
    )
}

@Composable
private fun ScheduleRow(event: SportsEvent, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(7.dp)
    val context = LocalContext.current
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.55f),
            focusedContainerColor = RctvDesign.GlassFocused,
            pressedContainerColor = RctvDesign.GlassFocused,
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, Color.White), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier
            .padding(start = PageStart, end = PageStart, bottom = 6.dp)
            .fillMaxWidth()
            .height(52.dp)
            .onFocusChanged { focused = it.isFocused }
            .rctvGlow(focused, 7.dp, spread = 6.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(88.dp), contentAlignment = Alignment.Center) {
                when (event.status) {
                    SportsEventStatus.LIVE -> Text(
                        text = stringResource(R.string.rctv_team_live),
                        color = LiveRed,
                        fontFamily = RctvDesign.BodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    SportsEventStatus.FINISHED -> Text(
                        text = stringResource(R.string.rctv_league_final),
                        color = RctvDesign.TextMuted,
                        fontFamily = RctvDesign.BodyFont,
                        fontSize = 13.sp
                    )
                    SportsEventStatus.UPCOMING -> Text(
                        text = event.startTimeMs?.let { timeOf(context, it) }.orEmpty(),
                        color = RctvDesign.TextSoft,
                        fontFamily = RctvDesign.BodyFont,
                        fontSize = 13.sp
                    )
                }
            }
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(RctvDesign.GlassBorder))
            Spacer(modifier = Modifier.width(26.dp))
            val solo = event.isSoloEvent()
            if (!solo) {
                RowLogo(event.awayTeamBadgeUrl)
                Spacer(modifier = Modifier.width(8.dp))
                RowLogo(event.homeTeamBadgeUrl)
                Spacer(modifier = Modifier.width(14.dp))
            }
            Text(
                text = if (solo) event.name else stringResource(R.string.rctv_league_matchup, event.awayTeamName, event.homeTeamName),
                color = Color.White,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val score = if (!solo && event.status != SportsEventStatus.UPCOMING && event.awayScore != null && event.homeScore != null) {
                "${event.awayScore} - ${event.homeScore}"
            } else null
            if (score != null) {
                Text(
                    text = score,
                    color = Color.White,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
            Text(
                text = event.broadcast.orEmpty(),
                color = RctvDesign.TextSoft,
                fontFamily = RctvDesign.BodyFont,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 150.dp).padding(start = 10.dp, end = 20.dp)
            )
        }
    }
}

@Composable
private fun RowLogo(url: String?) {
    Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun dayStartOf(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabelOf(context: android.content.Context, dayStart: Long): String {
    val today = dayStartOf(System.currentTimeMillis())
    val tomorrow = dayStartOf(today + 36L * 60 * 60 * 1000)
    return when (dayStart) {
        today -> context.getString(R.string.rctv_league_today)
        tomorrow -> context.getString(R.string.rctv_league_tomorrow)
        else -> {
            val locale = Locale.getDefault()
            val pattern = if (locale.language == "es") "EEEE, d 'de' MMM" else "EEEE, MMM d"
            SimpleDateFormat(pattern, locale).format(Date(dayStart)).replaceFirstChar { it.titlecase(locale) }
        }
    }
}

/** "5:15pm" as in his design (24-hour where the TV is set that way). */
private fun timeOf(context: android.content.Context, ms: Long): String {
    val locale = Locale.getDefault()
    return if (android.text.format.DateFormat.is24HourFormat(context)) {
        SimpleDateFormat("H:mm", locale).format(Date(ms))
    } else {
        SimpleDateFormat("h:mma", Locale.US).format(Date(ms)).lowercase(Locale.US)
    }
}

// ------------------------------------------------------------------ Teams

/** His Sports cards: the team's color, its logo in the middle, a star when it's in My Teams (those first). */
private fun androidx.compose.foundation.lazy.LazyListScope.teamsItems(
    teams: List<SportsTeam>,
    favoriteTeamIds: Set<String>,
    loading: Boolean,
    itemModifier: Modifier,
    onOpenTeam: (SportsTeam) -> Unit
) {
    if (teams.isEmpty()) {
        item(key = "teams-empty") {
            LeagueMessage(stringResource(if (loading) R.string.rctv_team_loading else R.string.league_no_teams))
        }
        return
    }
    val sorted = teams.sortedWith(compareBy<SportsTeam> { !favoriteTeamIds.hasTeam(it) }.thenBy { it.name.lowercase(Locale.ROOT) })
    sorted.chunked(TEAMS_PER_ROW).forEachIndexed { index, row ->
        item(key = "teams-$index") {
            Row(
                modifier = itemModifier.padding(start = PageStart, end = PageStart, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(TileGap)
            ) {
                row.forEach { team ->
                    TeamTile(team = team, favorite = favoriteTeamIds.hasTeam(team), onClick = { onOpenTeam(team) })
                }
            }
        }
    }
}

@Composable
private fun TeamTile(team: SportsTeam, favorite: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    val color = vivid(sportsTeamColor(team.color, team.id))
    Column(modifier = Modifier.width(TileWidth)) {
        Surface(
            onClick = onClick,
            colors = ClickableSurfaceDefaults.colors(
                containerColor = color,
                focusedContainerColor = color,
                pressedContainerColor = color
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(border = BorderStroke(2.5.dp, RctvDesign.Royal), shape = shape)
            ),
            shape = ClickableSurfaceDefaults.shape(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
            modifier = Modifier
                .width(TileWidth)
                .height(TileHeight)
                .onFocusChanged { focused = it.isFocused }
                .rctvGlow(focused, 9.dp, spread = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(lighter(color, 0.14f), color, darker(color, 0.22f))))
            ) {
                if (!team.badgeUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = team.badgeUrl,
                        contentDescription = team.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.align(Alignment.Center).size(56.dp)
                    )
                }
                if (favorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(20.dp)
                            .background(Color.Black.copy(alpha = 0.38f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Filled.Star, contentDescription = null, tint = StarGold, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
        Text(
            text = team.name,
            color = Color.White,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

// ------------------------------------------------------------------ Standings

/** His Mets stats tables: a dark header row, then a glass row per team (two groups side by side). */
private fun androidx.compose.foundation.lazy.LazyListScope.standingsItems(
    groups: List<SportsStandingsGroup>,
    loading: Boolean,
    itemModifier: Modifier
) {
    if (groups.isEmpty()) {
        item(key = "standings-empty") {
            LeagueMessage(stringResource(if (loading) R.string.rctv_team_loading else R.string.league_no_standings))
        }
        return
    }
    val single = groups.size == 1
    groups.chunked(2).forEachIndexed { index, pair ->
        item(key = "standings-$index") {
            Row(
                modifier = Modifier.padding(start = PageStart, end = PageStart, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                pair.forEach { group ->
                    Box(modifier = Modifier.weight(1f)) {
                        StandingsTable(group = group, fullNames = single, itemModifier = itemModifier)
                    }
                }
                if (pair.size == 1 && !single) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StandingsTable(group: SportsStandingsGroup, fullNames: Boolean, itemModifier: Modifier) {
    val labels = group.entries.firstOrNull()?.stats?.map { it.label }.orEmpty()
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = group.name.uppercase(Locale.getDefault()),
            color = Color.White,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TableHead, RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.rctv_league_team).uppercase(Locale.getDefault()),
                color = RctvDesign.TextSoft,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                modifier = Modifier.weight(1f)
            )
            labels.forEach { label -> StandingCell(label.uppercase(Locale.getDefault()), header = true) }
        }
        Spacer(modifier = Modifier.height(6.dp))
        group.entries.forEach { entry ->
            StandingRow(entry = entry, fullNames = fullNames, modifier = itemModifier)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun StandingRow(entry: SportsStandingEntry, fullNames: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Surface(
        onClick = {},
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.72f),
            focusedContainerColor = RctvDesign.GlassFocused,
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(1.5.dp, Color.White), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${entry.rank}",
                color = RctvDesign.TextMuted,
                fontFamily = RctvDesign.BodyFont,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(22.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                if (!entry.team.badgeUrl.isNullOrBlank()) {
                    AsyncImage(model = entry.team.badgeUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (fullNames) entry.team.name else entry.team.shortName ?: entry.team.nickname ?: entry.team.name,
                color = Color.White,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            entry.stats.forEach { stat -> StandingCell(stat.value, header = false) }
        }
    }
}

@Composable
private fun StandingCell(text: String, header: Boolean) {
    Text(
        text = text,
        color = if (header) RctvDesign.TextSoft else Color.White,
        fontFamily = RctvDesign.BodyFont,
        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
        fontSize = if (header) 11.5.sp else 13.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(44.dp)
    )
}

// ------------------------------------------------------------------ Shared

@Composable
private fun LeagueMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PageStart, top = 8.dp, bottom = 12.dp)
    ) {
        Text(text = text, color = RctvDesign.TextMuted, fontFamily = RctvDesign.BodyFont, fontSize = 15.sp)
    }
}
