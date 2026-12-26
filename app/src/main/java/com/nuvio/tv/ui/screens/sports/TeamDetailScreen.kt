@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.sports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import com.nuvio.tv.data.dvr.DvrRecording
import com.nuvio.tv.data.dvr.DvrStatus
import com.nuvio.tv.domain.model.SportsAthlete
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.ui.theme.RctvBackground
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

internal val PageStart = 60.dp
private val Yellow = Color(0xFFF5C542)
private val Cyan = Color(0xFF38BDF8)
private val Amber = Color(0xFFF59E0B)
private val CardWidth = 200.dp
private val CardHeight = 86.dp
private const val UPCOMING_MAX = 20

/**
 * A team's page. RCTV redesign (owner, 25 Dec 2026, his designs, "igualito" but on the app's
 * background): the team's name, its next game (yellow) and when (cyan), where it's played; Record Team,
 * In My Teams and Notify Me; on the right the team's logo on its color, the league's logo above. Then
 * Live & Upcoming (a live game plays, a coming one opens its page), My Recordings (its recorded games
 * play), Roster (Active Roster, Injured List, Coaching Staff) and Stats (by sport: Batting / Pitching,
 * Passing / Rushing..., Team Leaders, Season Stats).
 */
@Composable
fun TeamDetailScreen(
    onOpenGame: (SportsEvent) -> Unit,
    onOpenTeam: (SportsTeam) -> Unit,
    onOpenRoute: (String) -> Unit = {},
    viewModel: TeamDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    // While the page shows: a game goes live on time.
    LaunchedEffect(viewModel) { viewModel.keepCurrent() }
    val profile = uiState.profile
    val teamColor = vivid(sportsTeamColor(profile?.color ?: viewModel.initialColor, viewModel.teamId))
    val teamName = profile?.displayName ?: viewModel.initialName
    val logoUrl = profile?.logoUrl ?: viewModel.initialBadgeUrl
    val sportPath = viewModel.leagueId.substringBefore(':')
    val leagueLogo = leagueLogoOf(viewModel.leagueId) ?: uiState.games.firstNotNullOfOrNull { it.competitionLogoUrl }
    val context = LocalContext.current

    var tabName by rememberSaveable { mutableStateOf(TeamPageTab.UPCOMING.name) }
    val tab = TeamPageTab.entries.firstOrNull { it.name == tabName } ?: TeamPageTab.UPCOMING
    LaunchedEffect(tab) { viewModel.onTabShown(tab) }
    val firstButton = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusSoon(firstButton) }

    val tabs: @Composable () -> Unit = {
        TabsRow(selected = tab, onSelect = { tabName = it.name })
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RctvBackground()
        TeamPanel(color = teamColor, logoUrl = logoUrl, showLogo = tab == TeamPageTab.UPCOMING || tab == TeamPageTab.RECORDINGS)
        if (!leagueLogo.isNullOrBlank()) {
            AsyncImage(
                model = leagueLogo,
                contentDescription = viewModel.leagueLabel,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 34.dp, end = 56.dp)
                    .height(26.dp)
                    .widthIn(max = 60.dp)
            )
        }
        when (tab) {
            TeamPageTab.UPCOMING, TeamPageTab.RECORDINGS -> {
                val scroll = rememberScrollState()
                var headerFocused by remember { mutableStateOf(false) }
                var cardsFocused by remember { mutableStateOf(false) }
                LaunchedEffect(headerFocused) { if (headerFocused) scroll.animateScrollTo(0) }
                LaunchedEffect(cardsFocused) { if (cardsFocused) scroll.animateScrollTo(scroll.maxValue) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                ) {
                    Column(modifier = Modifier.onFocusChanged { headerFocused = it.hasFocus }) {
                        TeamHeader(
                            teamName = teamName,
                            teamId = viewModel.teamId,
                            state = uiState,
                            venueCity = profile?.venueCity,
                            homeVenue = profile?.venueName,
                            firstButton = firstButton,
                            onRecord = viewModel::toggleLibrary,
                            onMyTeams = viewModel::toggleLibrary,
                            onNotify = viewModel::toggleNotify
                        )
                    }
                    Spacer(modifier = Modifier.height(54.dp))
                    tabs()
                    Spacer(modifier = Modifier.height(26.dp))
                    Box(modifier = Modifier.onFocusChanged { cardsFocused = it.hasFocus }) {
                        if (tab == TeamPageTab.UPCOMING) {
                            UpcomingRow(uiState, viewModel.teamId, leagueLogo, onOpenGame)
                        } else {
                            RecordingsRow(
                                recordings = uiState.recordings,
                                leagueTeams = uiState.leagueTeams,
                                leagueLogo = leagueLogo,
                                onPlay = { recording ->
                                    viewModel.playRecording(recording, onOpenRoute) {
                                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                                            context, R.string.dvr_play_failed, android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(36.dp))
                }
            }
            TeamPageTab.ROSTER -> Column(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.height(30.dp))
                tabs()
                RosterPage(
                    state = uiState,
                    teamName = teamName,
                    logoUrl = logoUrl,
                    sportPath = sportPath
                )
            }
            TeamPageTab.STATS -> Column(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.height(30.dp))
                tabs()
                StatsPage(
                    state = uiState,
                    teamName = teamName,
                    logoUrl = logoUrl,
                    sportPath = sportPath
                )
            }
        }
    }
}

// ------------------------------------------------------------------ The team's color and logo

/** His team pages' right side: the team's color, cut on a slant, its logo big on it. */
@Composable
internal fun TeamPanel(color: Color, logoUrl: String?, showLogo: Boolean) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val panel = Path().apply {
                moveTo(w * 0.645f, 0f)
                lineTo(w, 0f)
                lineTo(w, h)
                lineTo(w * 0.515f, h)
                close()
            }
            drawPath(
                path = panel,
                brush = Brush.linearGradient(
                    colors = listOf(lighter(color, 0.10f), color, darker(color, 0.30f)),
                    start = Offset(w, 0f),
                    end = Offset(w * 0.55f, h)
                )
            )
            // A soft light across it, as in his design.
            drawPath(
                path = panel,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.07f), Color.Transparent, Color.White.copy(alpha = 0.05f), Color.Transparent),
                    start = Offset(w * 0.6f, 0f),
                    end = Offset(w, h * 0.8f)
                )
            )
            if (showLogo) {
                // The logo's shadow on the "floor".
                scale(scaleX = 1f, scaleY = 0.22f, pivot = Offset(w * 0.79f, h * 0.64f)) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(w * 0.79f, h * 0.64f),
                            radius = w * 0.1f
                        ),
                        radius = w * 0.1f,
                        center = Offset(w * 0.79f, h * 0.64f)
                    )
                }
            }
        }
        if (showLogo && !logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(maxWidth * 0.22f)
                    .offset(x = maxWidth * 0.68f, y = maxHeight * 0.13f)
            )
        }
    }
}

// ------------------------------------------------------------------ Header

@Composable
private fun TeamHeader(
    teamName: String,
    teamId: String,
    state: TeamDetailUiState,
    venueCity: String?,
    homeVenue: String?,
    firstButton: FocusRequester,
    onRecord: () -> Unit,
    onMyTeams: () -> Unit,
    onNotify: () -> Unit
) {
    val context = LocalContext.current
    val next = state.games.firstOrNull { it.event.status == SportsEventStatus.LIVE }
        ?: state.games.firstOrNull { it.event.status == SportsEventStatus.UPCOMING }
    Column(
        modifier = Modifier
            .padding(start = PageStart, top = 54.dp)
            .widthIn(max = 520.dp)
    ) {
        Text(
            text = teamName,
            color = Color.White,
            fontFamily = RctvDesign.TitleFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 38.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(22.dp))
        if (next != null) {
            val event = next.event
            val opponent = if (event.homeTeamId == teamId) event.awayTeamName else event.homeTeamName
            val live = event.status == SportsEventStatus.LIVE
            val first = stringResource(if (live) R.string.rctv_team_live_vs else R.string.rctv_team_next_vs, opponent)
                .uppercase(Locale.getDefault())
            val second = if (live) stringResource(R.string.rctv_team_watch_now).uppercase(Locale.getDefault())
            else event.startTimeMs?.let { whenLabel(context, it) }.orEmpty()
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Yellow)) { append(first) }
                    if (second.isNotBlank()) {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.7f))) { append("  |  ") }
                        withStyle(SpanStyle(color = Cyan)) { append(second) }
                    }
                },
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val venue = event.venue?.takeIf { it.isNotBlank() }
            if (venue != null) {
                val city = venueCity?.takeIf { it.isNotBlank() && homeVenue.equals(venue, ignoreCase = true) }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (city != null) stringResource(R.string.rctv_team_from_in, venue, city)
                    else stringResource(R.string.rctv_team_from, venue),
                    color = RctvDesign.TextSoft,
                    fontFamily = RctvDesign.BodyFont,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            // No game coming: the team's record and standing.
            val record = listOfNotNull(state.profile?.recordSummary, state.profile?.standingSummary).joinToString("  |  ")
            if (record.isNotBlank()) {
                Text(
                    text = record.uppercase(Locale.getDefault()),
                    color = Yellow,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(50.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(256.dp)) {
            if (state.dvrOn) {
                ActionButton(
                    icon = if (state.isInLibrary) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                    text = stringResource(R.string.rctv_team_record),
                    onClick = onRecord,
                    modifier = Modifier.focusRequester(firstButton)
                )
            }
            ActionButton(
                icon = if (state.isInLibrary) Icons.Default.Check else Icons.Default.Add,
                text = stringResource(if (state.isInLibrary) R.string.rctv_team_in_my_teams else R.string.rctv_team_add_my_teams),
                onClick = onMyTeams,
                modifier = if (state.dvrOn) Modifier else Modifier.focusRequester(firstButton)
            )
            ActionButton(
                icon = if (state.isNotifying) Icons.Default.NotificationsOff else Icons.Default.NotificationsNone,
                text = stringResource(if (state.isNotifying) R.string.rctv_team_stop_notify else R.string.rctv_team_notify),
                onClick = onNotify
            )
        }
    }
}

/** One of his three: white text, a royal-blue bar with a glow when the remote is on it. */
@Composable
internal fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(5.dp)
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = RctvDesign.Royal,
            pressedContainerColor = RctvDesign.Royal,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .rctvGlow(focused, 5.dp, spread = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (focused) Brush.horizontalGradient(listOf(RctvDesign.Royal, Color(0xFF5B6CF0))) else Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Transparent)
                    )
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(text = text, fontFamily = RctvDesign.BodyFont, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ Tabs

@Composable
private fun TabsRow(selected: TeamPageTab, onSelect: (TeamPageTab) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = PageStart - 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TeamPageTab.entries.forEach { tab ->
                UnderlineTab(
                    text = stringResource(tabLabelOf(tab)),
                    selected = tab == selected,
                    onFocused = { onSelect(tab) },
                    fontSize = 16
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(start = PageStart, end = PageStart)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.14f))
        )
    }
}

/** A tab: white with a line under it when it's the one shown; it's shown as the remote reaches it. */
@Composable
private fun UnderlineTab(
    text: String,
    selected: Boolean,
    onFocused: () -> Unit,
    fontSize: Int,
    lineColor: Color = Color.White
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onFocused,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.10f),
            pressedContainerColor = Color.White.copy(alpha = 0.10f),
            contentColor = if (selected) Color.White else RctvDesign.TextMuted,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.onFocusChanged {
            focused = it.isFocused
            if (it.isFocused) onFocused()
        }
    ) {
        Column(
            modifier = Modifier
                .padding(start = 10.dp, end = 10.dp, top = 6.dp)
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = fontSize.sp,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(if (selected) lineColor else Color.Transparent, RoundedCornerShape(2.dp))
            )
        }
    }
}

private fun tabLabelOf(tab: TeamPageTab): Int = when (tab) {
    TeamPageTab.UPCOMING -> R.string.rctv_team_tab_upcoming
    TeamPageTab.RECORDINGS -> R.string.rctv_team_tab_recordings
    TeamPageTab.ROSTER -> R.string.rctv_team_tab_roster
    TeamPageTab.STATS -> R.string.rctv_team_tab_stats
}

// ------------------------------------------------------------------ Live & Upcoming, My Recordings

@Composable
private fun UpcomingRow(state: TeamDetailUiState, teamId: String, leagueLogo: String?, onOpenGame: (SportsEvent) -> Unit) {
    val context = LocalContext.current
    val games = state.games.filter { it.event.status != SportsEventStatus.FINISHED }.take(UPCOMING_MAX)
    when {
        state.isLoadingSchedule -> RowMessage(stringResource(R.string.rctv_team_loading))
        games.isEmpty() -> RowMessage(stringResource(R.string.rctv_team_no_upcoming))
        else -> LazyRow(
            contentPadding = PaddingValues(horizontal = PageStart),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(games, key = { it.event.id }) { game ->
                val event = game.event
                val logos = TeamSide(event.awayTeamBadgeUrl, event.awayTeamColor) to TeamSide(event.homeTeamBadgeUrl, event.homeTeamColor)
                MatchCard(
                    away = logos.first,
                    home = logos.second,
                    badgeUrl = game.competitionLogoUrl ?: leagueLogo,
                    live = event.status == SportsEventStatus.LIVE,
                    recorded = false,
                    line1 = event.startTimeMs?.let { dayAndTime(context, it) }.orEmpty(),
                    line2 = stringResource(R.string.rctv_team_card_matchup, shortTeamName(event.awayTeamName), shortTeamName(event.homeTeamName)),
                    onClick = { onOpenGame(event) }
                )
            }
        }
    }
}

@Composable
internal fun RecordingsRow(
    recordings: List<DvrRecording>,
    leagueTeams: List<SportsTeam>,
    leagueLogo: String?,
    onPlay: (DvrRecording) -> Unit,
    @androidx.annotation.StringRes emptyText: Int = R.string.rctv_team_no_recordings
) {
    if (recordings.isEmpty()) {
        RowMessage(stringResource(emptyText))
        return
    }
    val context = LocalContext.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = PageStart),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(recordings, key = { it.id }) { recording ->
            // ESPN's teams: home first.
            val home = recording.teams.getOrNull(0)?.let { name -> leagueTeams.firstOrNull { it.name.equals(name, ignoreCase = true) } }
            val away = recording.teams.getOrNull(1)?.let { name -> leagueTeams.firstOrNull { it.name.equals(name, ignoreCase = true) } }
            val awayName = away?.nickname ?: recording.teams.getOrNull(1)?.let(::shortTeamName)
            val homeName = home?.nickname ?: recording.teams.getOrNull(0)?.let(::shortTeamName)
            val title = if (awayName != null && homeName != null) {
                stringResource(R.string.rctv_team_card_matchup, awayName, homeName)
            } else {
                recording.title
            }
            val length = durationLabel(recording.durationSeconds)
            MatchCard(
                away = TeamSide(away?.badgeUrl, away?.color),
                home = TeamSide(home?.badgeUrl, home?.color),
                badgeUrl = leagueLogo,
                live = false,
                recorded = true,
                pictureUrl = recording.imageUrl.takeIf { home == null && away == null },
                line1 = if (recording.status == DvrStatus.RECORDING) stringResource(R.string.rctv_team_recording_now)
                else stringResource(R.string.rctv_team_recorded_on, shortDay(context, recording.startMs)),
                line2 = if (length.isNotBlank()) "$title • $length" else title,
                onClick = { onPlay(recording) }
            )
        }
    }
}

internal data class TeamSide(val logoUrl: String?, val color: String?)

/** A game's card: each team's color, split on a slant, its logo on it, the league's badge on top. */
@Composable
internal fun MatchCard(
    away: TeamSide,
    home: TeamSide,
    badgeUrl: String?,
    live: Boolean,
    recorded: Boolean,
    line1: String,
    line2: String,
    onClick: () -> Unit,
    pictureUrl: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(7.dp)
    val awayColor = vivid(sportsTeamColor(away.color, away.logoUrl))
    val homeColor = vivid(sportsTeamColor(home.color, home.logoUrl))
    Column(modifier = Modifier.width(CardWidth), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            colors = ClickableSurfaceDefaults.colors(
                containerColor = RctvDesign.Glass,
                focusedContainerColor = RctvDesign.Glass,
                pressedContainerColor = RctvDesign.Glass
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)), shape = shape),
                focusedBorder = Border(border = BorderStroke(2.5.dp, Color.White), shape = shape)
            ),
            shape = ClickableSurfaceDefaults.shape(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
            modifier = Modifier
                .width(CardWidth)
                .height(CardHeight)
                .onFocusChanged { focused = it.isFocused || it.hasFocus }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (pictureUrl != null) {
                    AsyncImage(model = pictureUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        drawRect(Brush.verticalGradient(listOf(lighter(awayColor, 0.06f), darker(awayColor, 0.18f))))
                        drawPath(
                            Path().apply {
                                moveTo(w * 0.56f, 0f)
                                lineTo(w, 0f)
                                lineTo(w, h)
                                lineTo(w * 0.44f, h)
                                close()
                            },
                            Brush.verticalGradient(listOf(lighter(homeColor, 0.06f), darker(homeColor, 0.18f)))
                        )
                    }
                    TeamLogo(away.logoUrl, Modifier.align(Alignment.CenterStart).padding(start = 30.dp, top = 12.dp))
                    TeamLogo(home.logoUrl, Modifier.align(Alignment.CenterEnd).padding(end = 30.dp, top = 12.dp))
                }
                if (!badgeUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 7.dp)
                            .background(Color.White, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        AsyncImage(model = badgeUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.height(14.dp).widthIn(max = 30.dp))
                    }
                }
                if (live) {
                    Text(
                        text = stringResource(R.string.rctv_team_live),
                        color = Color.White,
                        fontFamily = RctvDesign.BodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .background(Color(0xFFE5484D), RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                if (recorded) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = line1,
            color = Color.White,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = line2,
            color = RctvDesign.TextSoft,
            fontFamily = RctvDesign.BodyFont,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TeamLogo(url: String?, modifier: Modifier) {
    if (url.isNullOrBlank()) return
    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier.size(42.dp))
}

@Composable
private fun RowMessage(text: String) {
    Text(
        text = text,
        color = RctvDesign.TextMuted,
        fontFamily = RctvDesign.BodyFont,
        fontSize = 15.sp,
        modifier = Modifier.padding(start = PageStart, top = 18.dp, bottom = 40.dp)
    )
}

// ------------------------------------------------------------------ Roster

private enum class RosterPart { ACTIVE, INJURED, COACHES }

@Composable
private fun RosterPage(state: TeamDetailUiState, teamName: String, logoUrl: String?, sportPath: String) {
    var part by rememberSaveable { mutableStateOf(RosterPart.ACTIVE) }
    val roster = state.roster.items
    SectionHeading(
        logoUrl = logoUrl,
        title = stringResource(R.string.rctv_team_roster_title, teamName).uppercase(Locale.getDefault()),
        parts = listOf(
            stringResource(R.string.rctv_team_roster_active),
            stringResource(R.string.rctv_team_roster_injured),
            stringResource(R.string.rctv_team_roster_coaches)
        ),
        selected = part.ordinal,
        onSelect = { part = RosterPart.entries[it] }
    )
    val profile = TeamStatsProfiles.of(sportPath)
    when {
        state.roster.isLoading || !state.roster.loaded -> PageMessage(stringResource(R.string.rctv_team_loading))
        part == RosterPart.COACHES -> {
            if (state.coaches.isEmpty()) {
                PageMessage(stringResource(R.string.rctv_team_nothing))
            } else {
                CardGrid {
                    items(state.coaches, key = { it.name }) { coach ->
                        CoachCard(
                            name = coach.name,
                            title = stringResource(profile?.coachTitle ?: R.string.rctv_team_coach_head),
                            years = coach.experienceYears
                        )
                    }
                }
            }
        }
        else -> {
            val shown = if (part == RosterPart.INJURED) roster.filter { !it.injuryStatus.isNullOrBlank() } else roster
            if (shown.isEmpty()) {
                PageMessage(
                    stringResource(if (part == RosterPart.INJURED) R.string.rctv_team_no_injured else R.string.rctv_team_nothing)
                )
            } else {
                val groups = shown.groupBy { it.group?.takeIf { g -> g.isNotBlank() } ?: "" }
                CardGrid {
                    groups.forEach { (group, players) ->
                        if (group.isNotBlank()) {
                            item(key = "group_$group", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = group.uppercase(Locale.getDefault()),
                                    color = Color.White,
                                    fontFamily = RctvDesign.BodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    letterSpacing = 0.4.sp,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                        }
                        items(players, key = { "p_${group}_${it.id}" }) { athlete ->
                            PlayerCard(
                                athlete = athlete,
                                sportPath = sportPath,
                                injured = part == RosterPart.INJURED,
                                season = state.playerSeasons[athlete.id]
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardGrid(content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
        contentPadding = PaddingValues(start = PageStart, end = PageStart, top = 4.dp, bottom = 32.dp),
        modifier = Modifier.fillMaxSize(),
        content = content
    )
}

/** His roster card: the photo on the left; first name, LAST • POS, #number and two of his numbers. */
@Composable
private fun PlayerCard(athlete: SportsAthlete, sportPath: String, injured: Boolean, season: com.nuvio.tv.domain.model.SportsPlayerSeason?) {
    val shape = RoundedCornerShape(8.dp)
    val first = athlete.firstName ?: athlete.name.substringBefore(' ', "")
    val last = athlete.lastName ?: athlete.name.substringAfter(' ', athlete.name)
    val position = TeamStatsProfiles.positionLabel(sportPath, athlete)
    Surface(
        onClick = {},
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.82f),
            focusedContainerColor = RctvDesign.GlassFocused,
            pressedContainerColor = RctvDesign.GlassFocused,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(2.5.dp, Color.White), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)),
                contentAlignment = Alignment.BottomCenter
            ) {
                if (!athlete.headshotUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = athlete.headshotUrl,
                        contentDescription = athlete.name,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp)
            ) {
                if (first.isNotBlank()) {
                    Text(text = first, fontFamily = RctvDesign.BodyFont, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    text = listOfNotNull(last, position).joinToString(" • "),
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                athlete.jersey?.takeIf { it.isNotBlank() }?.let { number ->
                    Text(text = "#$number", color = RctvDesign.TextSoft, fontFamily = RctvDesign.BodyFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                }
                if (injured) {
                    Text(
                        text = athlete.injuryStatus.orEmpty(),
                        color = Amber,
                        fontFamily = RctvDesign.BodyFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                } else {
                    val line = TeamStatsProfiles.cardLine(sportPath, athlete, season)
                    if (line.isNotEmpty()) {
                        Text(
                            text = line.joinToString("    ") { (label, value) -> "$label: $value" },
                            color = RctvDesign.TextMuted,
                            fontFamily = RctvDesign.BodyFont,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachCard(name: String, title: String, years: Int?) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = {},
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.82f),
            focusedContainerColor = RctvDesign.GlassFocused,
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(2.5.dp, Color.White), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(RctvDesign.Royal.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) },
                    fontFamily = RctvDesign.TitleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
            Column {
                Text(text = name, fontFamily = RctvDesign.BodyFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = title, color = RctvDesign.TextSoft, fontFamily = RctvDesign.BodyFont, fontSize = 12.5.sp, maxLines = 1)
                if (years != null) {
                    Text(
                        text = stringResource(R.string.rctv_team_coach_years, years),
                        color = RctvDesign.TextMuted,
                        fontFamily = RctvDesign.BodyFont,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Stats

@Composable
private fun StatsPage(state: TeamDetailUiState, teamName: String, logoUrl: String?, sportPath: String) {
    val profile = TeamStatsProfiles.of(sportPath)
    val tables = profile?.tables.orEmpty()
    val parts = tables.map { stringResource(it.title) } +
        listOf(stringResource(R.string.rctv_team_stats_leaders), stringResource(R.string.rctv_team_stats_season))
    var part by rememberSaveable { mutableStateOf(0) }
    val current = part.coerceIn(0, parts.lastIndex)
    SectionHeading(
        logoUrl = logoUrl,
        title = stringResource(R.string.rctv_team_stats_title, teamName).uppercase(Locale.getDefault()),
        parts = parts,
        selected = current,
        onSelect = { part = it }
    )
    when {
        current < tables.size -> {
            if (!state.roster.loaded || (state.isLoadingPlayers && state.playerSeasons.isEmpty())) {
                PageMessage(stringResource(R.string.rctv_team_loading))
            } else {
                PlayerTables(
                    table = tables[current],
                    beside = tables.getOrNull(if (current + 1 < tables.size) current + 1 else 0)?.takeIf { tables.size > 1 },
                    state = state,
                    sportPath = sportPath
                )
            }
        }
        current == tables.size -> LeadersGrid(state)
        else -> SeasonStatsGrid(state)
    }
}

/** His Stats tab: a table of the players on the left; on the right the one picked, and the other table's leaders. */
@Composable
private fun PlayerTables(
    table: TeamStatsProfiles.Table,
    beside: TeamStatsProfiles.Table?,
    state: TeamDetailUiState,
    sportPath: String
) {
    val roster = state.roster.items
    val rows = remember(table, roster, state.playerSeasons) { TeamStatsProfiles.rows(table, roster, state.playerSeasons) }
    var picked by remember(table) { mutableStateOf<String?>(null) }
    val pickedPlayer = rows.firstOrNull { it.id == picked } ?: rows.firstOrNull()
    if (rows.isEmpty()) {
        PageMessage(stringResource(if (state.isLoadingPlayers) R.string.rctv_team_loading else R.string.rctv_team_no_stats))
        return
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = PageStart, end = PageStart, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Column(modifier = Modifier.weight(0.5f)) {
            SmallTitle(stringResource(R.string.rctv_team_leaders_of, stringResource(table.title)).uppercase(Locale.getDefault()))
            TableHeader(table.columns.map { it.label }, withPosition = true)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp, start = 2.dp, end = 2.dp)
            ) {
                items(rows, key = { it.id }) { athlete ->
                    TableRow(
                        athlete = athlete,
                        position = TeamStatsProfiles.positionLabel(sportPath, athlete),
                        values = table.columns.map { TeamStatsProfiles.valueOf(state.playerSeasons[athlete.id], it) },
                        focusable = true,
                        onFocused = { picked = athlete.id }
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(0.5f)) {
            SmallTitle(stringResource(R.string.rctv_team_player_stats).uppercase(Locale.getDefault()))
            TableHeader(table.detail.map { it.label }, withPosition = false)
            Spacer(modifier = Modifier.height(6.dp))
            if (pickedPlayer != null) {
                TableRow(
                    athlete = pickedPlayer,
                    position = TeamStatsProfiles.positionLabel(sportPath, pickedPlayer),
                    values = table.detail.map { TeamStatsProfiles.valueOf(state.playerSeasons[pickedPlayer.id], it) },
                    focusable = false,
                    positionInName = true
                )
            }
            if (beside != null) {
                val sideRows = remember(beside, roster, state.playerSeasons) { TeamStatsProfiles.rows(beside, roster, state.playerSeasons).take(5) }
                if (sideRows.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    SmallTitle(stringResource(R.string.rctv_team_leaders_of, stringResource(beside.title)).uppercase(Locale.getDefault()))
                    TableHeader(beside.sideColumns.map { it.label }, withPosition = false, plain = true)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        sideRows.forEach { athlete ->
                            TableRow(
                                athlete = athlete,
                                position = TeamStatsProfiles.positionLabel(sportPath, athlete),
                                values = beside.sideColumns.map { TeamStatsProfiles.valueOf(state.playerSeasons[athlete.id], it) },
                                focusable = false,
                                positionInName = true
                            )
                        }
                    }
                }
            }
        }
    }
}

private val StatCellWidth = 46.dp

@Composable
private fun TableHeader(labels: List<String>, withPosition: Boolean, plain: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (plain) Color.Transparent else Color(0xFF1E2A40), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.rctv_team_player).uppercase(Locale.getDefault()),
            color = RctvDesign.TextSoft,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            modifier = Modifier.weight(1f)
        )
        if (withPosition) HeaderCell(stringResource(R.string.rctv_team_pos))
        labels.forEach { HeaderCell(it) }
    }
}

@Composable
private fun HeaderCell(text: String) {
    Text(
        text = text,
        color = RctvDesign.TextSoft,
        fontFamily = RctvDesign.BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(StatCellWidth)
    )
}

@Composable
private fun TableRow(
    athlete: SportsAthlete,
    position: String?,
    values: List<String>,
    focusable: Boolean,
    onFocused: () -> Unit = {},
    positionInName: Boolean = false
) {
    val shape = RoundedCornerShape(6.dp)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.BottomCenter
            ) {
                if (!athlete.headshotUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = athlete.headshotUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                // The main table has its own POS column; the others say it after the name.
                text = if (positionInName) listOfNotNull(athlete.name, position).joinToString(" • ") else athlete.name,
                color = Color.White,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (focusable) {
                Text(
                    text = position.orEmpty(),
                    color = Color.White,
                    fontFamily = RctvDesign.BodyFont,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.width(StatCellWidth)
                )
            }
            values.forEach { value ->
                Text(
                    text = value,
                    color = Color.White,
                    fontFamily = RctvDesign.BodyFont,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.width(StatCellWidth)
                )
            }
        }
    }
    if (focusable) {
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
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocused() }
        ) { content() }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(RctvDesign.Glass.copy(alpha = 0.72f), shape)
        ) { content() }
    }
}

/** Team Leaders: each stat's best three players. */
@Composable
private fun LeadersGrid(state: TeamDetailUiState) {
    val byId = remember(state.roster.items) { state.roster.items.associateBy { it.id } }
    if (state.leaders.isEmpty()) {
        PageMessage(stringResource(if (state.isLoadingPlayers || !state.roster.loaded) R.string.rctv_team_loading else R.string.rctv_team_no_stats))
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = PageStart, end = PageStart, top = 4.dp, bottom = 32.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(state.leaders, key = { it.name }) { category ->
            val shape = RoundedCornerShape(8.dp)
            Surface(
                onClick = {},
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = RctvDesign.Glass.copy(alpha = 0.82f),
                    focusedContainerColor = RctvDesign.GlassFocused,
                    contentColor = Color.White,
                    focusedContentColor = Color.White
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
                    focusedBorder = Border(border = BorderStroke(2.dp, Color.White), shape = shape)
                ),
                shape = ClickableSurfaceDefaults.shape(shape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = category.displayName.uppercase(Locale.getDefault()),
                        color = RctvDesign.TextSoft,
                        fontFamily = RctvDesign.BodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    category.leaders.take(3).forEach { leader ->
                        val athlete = byId[leader.athleteId]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(28.dp).clip(RoundedCornerShape(4.dp))) {
                                if (!athlete?.headshotUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = athlete?.headshotUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = athlete?.name ?: "—",
                                fontFamily = RctvDesign.BodyFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = leader.displayValue,
                                fontFamily = RctvDesign.BodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 120.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Season Stats: the team's own numbers, by group. */
@Composable
private fun SeasonStatsGrid(state: TeamDetailUiState) {
    val categories = state.stats.items
    when {
        state.stats.isLoading || !state.stats.loaded -> PageMessage(stringResource(R.string.rctv_team_loading))
        categories.isEmpty() -> PageMessage(stringResource(R.string.rctv_team_no_stats))
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(start = PageStart, end = PageStart, top = 4.dp, bottom = 32.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            state.statsSeason?.takeIf { it.isNotBlank() }?.let { season ->
                item(key = "season", span = { GridItemSpan(maxLineSpan) }) {
                    Text(text = season, color = RctvDesign.TextMuted, fontFamily = RctvDesign.BodyFont, fontSize = 13.sp)
                }
            }
            categories.forEach { category ->
                item(key = "c_${category.name}", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = category.name.uppercase(Locale.getDefault()),
                        color = Color.White,
                        fontFamily = RctvDesign.BodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(category.stats, key = { "s_${category.name}_${it.label}" }) { stat ->
                    val shape = RoundedCornerShape(8.dp)
                    Surface(
                        onClick = {},
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = RctvDesign.Glass.copy(alpha = 0.82f),
                            focusedContainerColor = RctvDesign.GlassFocused,
                            contentColor = Color.White,
                            focusedContentColor = Color.White
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(border = BorderStroke(2.dp, Color.White), shape = shape)
                        ),
                        shape = ClickableSurfaceDefaults.shape(shape),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 62.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(text = stat.value, fontFamily = RctvDesign.TitleFont, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
                            Text(
                                text = stat.label,
                                color = RctvDesign.TextMuted,
                                fontFamily = RctvDesign.BodyFont,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Pieces

/** "NEW YORK METS ROSTER" with the team's logo, and its parts under it (Active Roster, Injured List...). */
@Composable
private fun SectionHeading(logoUrl: String?, title: String, parts: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.padding(start = PageStart, top = 26.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!logoUrl.isNullOrBlank()) {
            AsyncImage(model = logoUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.width(20.dp))
        }
        Column {
            Text(
                text = title,
                color = Color.White,
                fontFamily = RctvDesign.TitleFont,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.offset(x = (-10).dp)) {
                parts.forEachIndexed { index, part ->
                    UnderlineTab(
                        text = part,
                        selected = index == selected,
                        onFocused = { onSelect(index) },
                        fontSize = 14,
                        lineColor = RctvDesign.Royal
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallTitle(text: String) {
    Text(
        text = text,
        color = Color.White,
        fontFamily = RctvDesign.BodyFont,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        letterSpacing = 0.3.sp,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun PageMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PageStart, top = 30.dp)
    ) {
        Text(text = text, color = RctvDesign.TextMuted, fontFamily = RctvDesign.BodyFont, fontSize = 15.sp)
    }
}

/** RCTV: the league's own logo, for the leagues ESPN keeps one at a known place. */
internal fun leagueLogoOf(leagueId: String?): String? {
    val league = leagueId?.substringAfter(':')?.takeIf { it.isNotBlank() } ?: return null
    return if (league in setOf("nba", "nfl", "mlb", "nhl", "wnba", "mls")) {
        "https://a.espncdn.com/i/teamlogos/leagues/500/$league.png"
    } else {
        null
    }
}

/** A team's color as bright as his designs show it (a gray or black one stays as it is). */
internal fun vivid(color: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    if (hsv[1] < 0.25f) return color
    hsv[2] = max(hsv[2], 0.62f)
    hsv[1] = min(1f, hsv[1] * 1.05f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

internal fun lighter(color: Color, amount: Float): Color = Color(
    red = color.red + (1f - color.red) * amount,
    green = color.green + (1f - color.green) * amount,
    blue = color.blue + (1f - color.blue) * amount,
    alpha = color.alpha
)

internal fun darker(color: Color, amount: Float): Color = Color(
    red = color.red * (1f - amount),
    green = color.green * (1f - amount),
    blue = color.blue * (1f - amount),
    alpha = color.alpha
)

/** "Monday, Apr 14 • 7:10 PM". */
internal fun dayAndTime(context: android.content.Context, ms: Long): String {
    val locale = Locale.getDefault()
    val day = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEMMMd"), locale).format(Date(ms))
    val time = android.text.format.DateFormat.getTimeFormat(context).format(Date(ms))
    return "$day • $time"
}

/** "Wed, Apr 9". */
private fun shortDay(context: android.content.Context, ms: Long): String {
    val locale = Locale.getDefault()
    return SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale).format(Date(ms))
}

/** "TOMORROW AT 1:00 PM", "TODAY AT 7:10 PM", "SAT, APR 18 AT 1:00 PM". */
private fun whenLabel(context: android.content.Context, ms: Long): String {
    val time = android.text.format.DateFormat.getTimeFormat(context).format(Date(ms))
    val today = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ms }
    val sameDay = today.get(Calendar.YEAR) == then.get(Calendar.YEAR) && today.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val isTomorrow = tomorrow.get(Calendar.YEAR) == then.get(Calendar.YEAR) && tomorrow.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val text = when {
        sameDay -> context.getString(R.string.rctv_team_when_today, time)
        isTomorrow -> context.getString(R.string.rctv_team_when_tomorrow, time)
        else -> context.getString(R.string.rctv_team_when_day, shortDay(context, ms), time)
    }
    return text.uppercase(Locale.getDefault())
}

/** "3h 12m". */
private fun durationLabel(seconds: Long): String {
    if (seconds <= 0L) return ""
    val minutes = seconds / 60
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m.toString().padStart(2, '0')}m" else "${m}m"
}
