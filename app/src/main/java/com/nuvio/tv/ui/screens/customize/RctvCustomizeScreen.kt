@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.customize

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.domain.model.SportsTeamKey
import com.nuvio.tv.ui.theme.RctvBackground
import com.nuvio.tv.ui.theme.RctvCornerLogo
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.RctvPrimaryButton
import com.nuvio.tv.ui.theme.RctvStepDots
import com.nuvio.tv.ui.theme.RctvTopButton
import com.nuvio.tv.ui.theme.rctvGlow
import kotlinx.coroutines.delay

/** The list on the left of a page: its first entry is where the page starts. */
private const val ALL_KEY = "all"
private const val SOCCER_KEY = "soccer-group"
private const val SOCCER = "Soccer"
private const val FOCUS_DELAY_MS = 120L

/** A picked tile's color (a little lighter than the glass). */
private val PickedFill = Color(0xFF1E3260)

/**
 * RCTV (owner's design), "Customize your experience": the first time a profile opens on the TV
 * (Full plan). RCTV redesign (owner, 25 Dec 2026, his designs): "Welcome to RCTV" first, then his
 * picking pages: the channels ("Your RCTV, your way"), the leagues, the teams and the series, each
 * with its dots, its title and, at the top right, how many are picked and Skip (Next once something
 * is picked; Done on the last page). Skip only leaves that page. Back goes to the page before (from
 * the first, to Welcome). Finish: [onDone] ("Creating Your Experience" comes next).
 */
@Composable
fun RctvCustomizeScreen(
    profileId: Int,
    onDone: () -> Unit,
    viewModel: RctvCustomizeViewModel = hiltViewModel()
) {
    LaunchedEffect(profileId) { viewModel.start(profileId) }
    val state by viewModel.uiState.collectAsState()
    var welcome by remember(profileId) { mutableStateOf(true) }

    BackHandler {
        when {
            welcome -> Unit
            state.isFirstStep -> welcome = true
            else -> viewModel.back()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RctvBackground()
        RctvCornerLogo(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 50.dp, end = 60.dp)
        )
        if (welcome) {
            WelcomePage(onChoose = { welcome = false })
        } else {
            PickingPages(state = state, viewModel = viewModel, onDone = onDone)
        }
    }
}

// ---------------------------------------------------------------------- Welcome

/** "Welcome to RCTV — Tell us more about yourself", his picture on the right. */
@Composable
private fun WelcomePage(onChoose: () -> Unit) {
    val buttonFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_DELAY_MS)
        runCatching { buttonFocus.requestFocus() }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.rctv_welcome_art),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 92.dp, end = 34.dp)
                .width(410.dp)
        )
        Column(
            modifier = Modifier
                .padding(start = 81.dp, top = 132.dp)
                .width(400.dp)
        ) {
            Text(
                text = stringResource(R.string.rctv_welcome_kicker),
                color = RctvDesign.Sky,
                fontFamily = RctvDesign.TitleFont,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.rctv_welcome_title),
                color = Color.White,
                fontFamily = RctvDesign.TitleFont,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                lineHeight = 42.sp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.rctv_welcome_body),
                color = RctvDesign.TextSoft,
                fontFamily = RctvDesign.BodyFont,
                fontSize = 17.sp,
                lineHeight = 24.sp
            )
            Spacer(modifier = Modifier.height(40.dp))
            RctvPrimaryButton(
                text = stringResource(R.string.rctv_welcome_button),
                onClick = onChoose,
                fontSize = 15,
                horizontalPadding = 20.dp,
                modifier = Modifier
                    .height(38.dp)
                    .focusRequester(buttonFocus)
            )
        }
    }
}

// ---------------------------------------------------------------------- Picking pages

@Composable
private fun PickingPages(
    state: CustomizeUiState,
    viewModel: RctvCustomizeViewModel,
    onDone: () -> Unit
) {
    val topFocus = remember { FocusRequester() }
    val firstFocus = remember(state.step) { FocusRequester() }
    val menuFocus = remember(state.step) { FocusRequester() }
    // His designs start on the first tile (the menu's first entry, or the button, until there are tiles).
    val hasTiles = when (state.step) {
        CustomizeStep.NETWORKS -> state.networks.isNotEmpty()
        CustomizeStep.LEAGUES -> state.leagues.isNotEmpty()
        CustomizeStep.TEAMS -> state.teams.isNotEmpty()
        CustomizeStep.SERIES -> state.series.isNotEmpty()
    }
    LaunchedEffect(state.step, hasTiles) {
        delay(FOCUS_DELAY_MS)
        if (runCatching { firstFocus.requestFocus() }.isFailure &&
            runCatching { menuFocus.requestFocus() }.isFailure
        ) runCatching { topFocus.requestFocus() }
    }
    val picked = when (state.step) {
        CustomizeStep.NETWORKS -> state.selectedNetworkIds.isNotEmpty()
        CustomizeStep.LEAGUES -> state.selectedLeagueIds.isNotEmpty()
        CustomizeStep.TEAMS -> state.selectedTeamKeys.isNotEmpty()
        CustomizeStep.SERIES -> state.selectedSeries.isNotEmpty()
    }
    val buttonRes = when {
        !picked -> R.string.rctv_customize_skip_page
        state.isLastStep -> R.string.rctv_customize_done
        else -> R.string.rctv_customize_next
    }
    // Teams: how many of the league shown are picked, of how many ("0/32 selected").
    val teamsSelected = remember(state.selectedTeamKeys) { state.selectedTeamKeys.toSet() }
    val countText = when (state.step) {
        CustomizeStep.NETWORKS -> stringResource(R.string.rctv_customize_count, state.selectedNetworkIds.size)
        CustomizeStep.LEAGUES -> stringResource(R.string.rctv_customize_count, state.selectedLeagueIds.size)
        CustomizeStep.TEAMS -> stringResource(
            R.string.rctv_customize_count_of,
            state.teams.count { SportsTeamKey.of(it) in teamsSelected },
            state.teams.size
        )
        CustomizeStep.SERIES -> stringResource(R.string.rctv_customize_count, state.selectedSeries.size)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 61.dp, end = 60.dp, top = 80.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                RctvStepDots(count = state.steps.size, current = state.steps.indexOf(state.step).coerceAtLeast(0))
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(titleOf(state.step)),
                    color = Color.White,
                    fontFamily = RctvDesign.TitleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(subtitleOf(state.step)),
                    color = RctvDesign.TextMuted,
                    fontFamily = RctvDesign.BodyFont,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(24.dp))
            Text(
                text = countText,
                color = RctvDesign.TextMuted,
                fontFamily = RctvDesign.BodyFont,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.width(22.dp))
            RctvTopButton(
                text = stringResource(buttonRes),
                onClick = { if (state.isLastStep) viewModel.finish(onDone) else viewModel.next() },
                modifier = Modifier.focusRequester(topFocus)
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (state.step) {
                CustomizeStep.NETWORKS -> NetworksPage(state, viewModel, firstFocus, menuFocus, topFocus)
                CustomizeStep.LEAGUES -> LeaguesPage(state, viewModel, firstFocus, topFocus)
                CustomizeStep.TEAMS -> TeamsPage(state, viewModel, firstFocus, menuFocus, topFocus)
                CustomizeStep.SERIES -> SeriesPage(state, viewModel, firstFocus, menuFocus, topFocus)
            }
        }
    }
}

@StringRes
private fun titleOf(step: CustomizeStep): Int = when (step) {
    CustomizeStep.NETWORKS -> R.string.rctv_customize_title_channels
    CustomizeStep.LEAGUES -> R.string.rctv_customize_title_leagues_new
    CustomizeStep.TEAMS -> R.string.rctv_customize_title_teams_new
    CustomizeStep.SERIES -> R.string.rctv_customize_title_series
}

@StringRes
private fun subtitleOf(step: CustomizeStep): Int = when (step) {
    CustomizeStep.NETWORKS -> R.string.rctv_customize_subtitle_channels
    CustomizeStep.LEAGUES -> R.string.rctv_customize_subtitle_leagues_new
    CustomizeStep.TEAMS -> R.string.rctv_customize_subtitle_teams_new
    CustomizeStep.SERIES -> R.string.rctv_customize_subtitle_series
}

// ---------------------------------------------------------------------- Channels

private const val NETWORK_COLUMNS = 5

@Composable
private fun NetworksPage(
    state: CustomizeUiState,
    viewModel: RctvCustomizeViewModel,
    firstFocus: FocusRequester,
    menuFocus: FocusRequester,
    topFocus: FocusRequester
) {
    val selected = remember(state.selectedNetworkIds) { state.selectedNetworkIds.toSet() }
    val entries = listOf(MenuEntry(key = ALL_KEY, label = stringResource(R.string.rctv_customize_all_channels))) +
        state.networkCategories.map { MenuEntry(key = it.name, label = stringResource(it.labelRes)) }
    PageWithMenu(
        entries = entries,
        selectedKey = state.networkCategory?.name ?: ALL_KEY,
        onSelect = { key -> viewModel.selectNetworkCategory(state.networkCategories.firstOrNull { it.name == key }) },
        firstFocus = menuFocus
    ) {
        if (state.networks.isEmpty()) {
            Message(stringResource(if (state.networksLoading) R.string.rctv_customize_loading_channels else R.string.rctv_customize_nothing))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(NETWORK_COLUMNS),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(state.networks, key = { _, network -> network.id }) { index, network ->
                    ChannelTile(
                        network = network,
                        selected = network.id in selected,
                        onClick = { viewModel.toggleNetwork(network) },
                        focusModifier = Modifier
                            .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                            .rightToTop(index, NETWORK_COLUMNS, state.networks.size, topFocus)
                    )
                }
            }
        }
    }
}

/** A channel: its logo on midnight glass, its name under it; blue and glowing with "+" while on it. */
@Composable
private fun ChannelTile(
    network: CustomizeNetwork,
    selected: Boolean,
    onClick: () -> Unit,
    focusModifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onClick,
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (selected) PickedFill else RctvDesign.Glass,
                    focusedContainerColor = if (selected) PickedFill else RctvDesign.GlassFocused,
                    pressedContainerColor = RctvDesign.GlassFocused,
                    contentColor = Color.White,
                    focusedContentColor = Color.White,
                    pressedContentColor = Color.White
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border(
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) RctvDesign.Royal else RctvDesign.GlassBorder),
                        shape = shape
                    ),
                    focusedBorder = Border(border = BorderStroke(2.dp, RctvDesign.Royal), shape = shape)
                ),
                shape = ClickableSurfaceDefaults.shape(shape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                modifier = focusModifier
                    .fillMaxWidth()
                    .aspectRatio(118f / 81f)
                    .onFocusChanged { focused = it.isFocused || it.hasFocus }
                    .rctvGlow(focused, 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (!network.logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = network.logoUrl,
                            contentDescription = network.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = network.name,
                            fontFamily = RctvDesign.TitleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            PickBadge(
                focused = focused,
                selected = selected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = (-8).dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = network.name,
            color = if (focused) Color.White else RctvDesign.TextSoft,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------- Leagues

private const val LEAGUE_COLUMNS = 6

@Composable
private fun LeaguesPage(
    state: CustomizeUiState,
    viewModel: RctvCustomizeViewModel,
    firstFocus: FocusRequester,
    topFocus: FocusRequester
) {
    val selected = remember(state.selectedLeagueIds) { state.selectedLeagueIds.toSet() }
    LazyVerticalGrid(
        columns = GridCells.Fixed(LEAGUE_COLUMNS),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 24.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(state.leagues, key = { _, league -> league.id }) { index, league ->
            CircleTile(
                name = league.name,
                imageUrl = league.badgeUrl,
                fallback = league.emoji,
                fill = RctvDesign.Glass,
                selected = league.id in selected,
                onClick = { viewModel.toggleLeague(league.id) },
                diameter = 96.dp,
                focusModifier = Modifier
                    .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                    .rightToTop(index, LEAGUE_COLUMNS, state.leagues.size, topFocus)
            )
        }
    }
}

// ---------------------------------------------------------------------- Teams

private const val TEAM_COLUMNS = 5

@Composable
private fun TeamsPage(
    state: CustomizeUiState,
    viewModel: RctvCustomizeViewModel,
    firstFocus: FocusRequester,
    menuFocus: FocusRequester,
    topFocus: FocusRequester
) {
    val leagues = state.teamLeagues
    val current = leagues.firstOrNull { it.id == state.teamLeagueId } ?: leagues.firstOrNull()
    val selected = remember(state.selectedTeamKeys) { state.selectedTeamKeys.toSet() }
    // RCTV (owner): "Soccer ▸" opens its leagues (Premier League, La Liga, MLS...) when there are several.
    val soccer = leagues.filter { it.sportName == SOCCER }
    val grouped = soccer.size > 1
    var soccerOpen by remember { mutableStateOf(current?.sportName == SOCCER && grouped) }
    val soccerLabel = stringResource(R.string.rctv_customize_soccer)
    val entries = buildList {
        var soccerAdded = false
        leagues.forEach { league ->
            if (grouped && league.sportName == SOCCER) {
                if (!soccerAdded) {
                    soccerAdded = true
                    add(MenuEntry(key = SOCCER_KEY, label = soccerLabel, arrow = if (soccerOpen) Arrow.OPEN else Arrow.CLOSED))
                    if (soccerOpen) soccer.forEach { add(MenuEntry(key = it.id, label = it.name, indent = 14.dp)) }
                }
            } else {
                add(MenuEntry(key = league.id, label = league.name))
            }
        }
    }
    PageWithMenu(
        entries = entries,
        selectedKey = current?.id?.takeIf { !(grouped && current.sportName == SOCCER && !soccerOpen) } ?: SOCCER_KEY,
        onSelect = { key ->
            if (key == SOCCER_KEY) soccerOpen = !soccerOpen else viewModel.selectTeamLeague(key)
        },
        firstFocus = menuFocus
    ) {
        if (state.teams.isEmpty()) {
            Message(stringResource(if (state.teamsLoading) R.string.rctv_customize_loading else R.string.rctv_customize_nothing))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(TEAM_COLUMNS),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(state.teams, key = { _, team -> SportsTeamKey.of(team) }) { index, team ->
                    CircleTile(
                        name = team.name,
                        imageUrl = team.badgeUrl,
                        fallback = team.name.take(1),
                        fill = teamColor(team),
                        selected = SportsTeamKey.of(team) in selected,
                        onClick = { viewModel.toggleTeam(team) },
                        diameter = 104.dp,
                        focusModifier = Modifier
                            .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                            .rightToTop(index, TEAM_COLUMNS, state.teams.size, topFocus)
                    )
                }
            }
        }
    }
}

/** The team's own color for its circle ("002244"); midnight glass when it has none. */
private fun teamColor(team: SportsTeam): Color {
    val hex = team.color?.trim()?.removePrefix("#")?.takeIf { it.length == 6 } ?: return RctvDesign.Glass
    return runCatching { Color(0xFF000000 or hex.toLong(16)) }.getOrDefault(RctvDesign.Glass)
}

/**
 * A team or a league: its logo in a circle (the team's color), its name under it; a blue ring with a
 * glow and "+" while on it, as in his design.
 */
@Composable
private fun CircleTile(
    name: String,
    imageUrl: String?,
    fallback: String,
    fill: Color,
    selected: Boolean,
    onClick: () -> Unit,
    diameter: Dp,
    focusModifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val ring = diameter + 12.dp
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(ring), contentAlignment = Alignment.Center) {
            if (focused || selected) {
                Box(
                    modifier = Modifier
                        .size(ring)
                        .rctvGlow(focused, ring / 2, color = RctvDesign.Cyan, spread = 8.dp)
                        .border(2.5.dp, if (focused) RctvDesign.Cyan else RctvDesign.Royal, CircleShape)
                )
            }
            Surface(
                onClick = onClick,
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = fill,
                    focusedContainerColor = fill,
                    pressedContainerColor = fill,
                    contentColor = Color.White,
                    focusedContentColor = Color.White,
                    pressedContentColor = Color.White
                ),
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                modifier = focusModifier
                    .size(diameter)
                    .onFocusChanged { focused = it.isFocused || it.hasFocus }
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (!imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(diameter * 0.54f)
                        )
                    } else {
                        Text(
                            text = fallback,
                            fontFamily = RctvDesign.TitleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp
                        )
                    }
                }
            }
            PickBadge(
                focused = focused,
                selected = selected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-4).dp, y = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = name,
            color = if (focused) Color.White else RctvDesign.TextSoft,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.heightIn(min = 32.dp)
        )
    }
}

// ---------------------------------------------------------------------- Series

private const val SERIES_COLUMNS = 6

/** RCTV redesign: the series page keeps its posters until the owner sends its design. */
@Composable
private fun SeriesPage(
    state: CustomizeUiState,
    viewModel: RctvCustomizeViewModel,
    firstFocus: FocusRequester,
    menuFocus: FocusRequester,
    topFocus: FocusRequester
) {
    val selected = remember(state.selectedSeries) { state.selectedSeries.map { it.id }.toSet() }
    val genres = RctvCustomizeViewModel.SERIES_GENRES
    val entries = genres.map { MenuEntry(key = it.genre ?: ALL_KEY, label = stringResource(it.labelRes)) }
    PageWithMenu(
        entries = entries,
        selectedKey = state.seriesGenre ?: ALL_KEY,
        onSelect = { key -> viewModel.selectSeriesGenre(key.takeIf { it != ALL_KEY }) },
        firstFocus = menuFocus
    ) {
        if (state.series.isEmpty()) {
            Message(stringResource(if (state.seriesLoading) R.string.rctv_customize_loading else R.string.rctv_customize_nothing))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(SERIES_COLUMNS),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(state.series, key = { _, meta -> meta.id }) { index, meta ->
                    var focused by remember { mutableStateOf(false) }
                    val isPicked = meta.id in selected
                    val shape = RoundedCornerShape(8.dp)
                    Box {
                        Surface(
                            onClick = { viewModel.toggleSeries(meta) },
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = RctvDesign.Glass,
                                focusedContainerColor = RctvDesign.GlassFocused,
                                contentColor = Color.White,
                                focusedContentColor = Color.White
                            ),
                            border = ClickableSurfaceDefaults.border(
                                border = Border(
                                    border = BorderStroke(if (isPicked) 1.5.dp else 1.dp, if (isPicked) RctvDesign.Royal else RctvDesign.GlassBorder),
                                    shape = shape
                                ),
                                focusedBorder = Border(border = BorderStroke(2.dp, RctvDesign.Royal), shape = shape)
                            ),
                            shape = ClickableSurfaceDefaults.shape(shape),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                            modifier = Modifier
                                .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                .rightToTop(index, SERIES_COLUMNS, state.series.size, topFocus)
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .onFocusChanged { focused = it.isFocused || it.hasFocus }
                                .rctvGlow(focused, 8.dp)
                        ) {
                            // The name shows until (or unless) the poster does.
                            Text(
                                text = meta.name,
                                fontFamily = RctvDesign.BodyFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(6.dp)
                            )
                            if (!meta.poster.isNullOrBlank()) {
                                AsyncImage(
                                    model = meta.poster,
                                    contentDescription = meta.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        PickBadge(
                            focused = focused,
                            selected = isPicked,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 8.dp, y = (-8).dp)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- Pieces

private enum class Arrow { CLOSED, OPEN }

/** An entry of the menu on the left (a category, a league, a genre). */
private data class MenuEntry(val key: String, val label: String, val arrow: Arrow? = null, val indent: Dp = 0.dp)

/** His menu on the left (the one picked in blue), the page's grid on the right. */
@Composable
private fun PageWithMenu(
    entries: List<MenuEntry>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    firstFocus: FocusRequester,
    content: @Composable BoxScope.() -> Unit
) {
    Row(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp, end = 4.dp),
            modifier = Modifier
                .width(144.dp)
                .fillMaxHeight()
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                MenuItem(
                    entry = entry,
                    selected = entry.key == selectedKey,
                    onClick = { onSelect(entry.key) },
                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                )
            }
        }
        Spacer(modifier = Modifier.width(36.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            content = content
        )
    }
}

@Composable
private fun MenuItem(entry: MenuEntry, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) RctvDesign.MenuSelected else Color.Transparent,
            focusedContainerColor = if (selected) RctvDesign.Royal else RctvDesign.GlassFocused,
            pressedContainerColor = RctvDesign.Royal,
            contentColor = if (selected) Color.White else RctvDesign.TextMuted,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .rctvGlow(focused, 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp + entry.indent, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.label,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            entry.arrow?.let { arrow ->
                Icon(
                    imageVector = if (arrow == Arrow.OPEN) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** "+" (cyan) on the tile the remote is on; a blue check on a picked one. */
@Composable
private fun PickBadge(focused: Boolean, selected: Boolean, modifier: Modifier = Modifier) {
    if (!focused && !selected) return
    Box(
        modifier = modifier
            .size(22.dp)
            .background(if (selected) RctvDesign.Royal else RctvDesign.Cyan, CircleShape)
            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) Icons.Default.Check else Icons.Default.Add,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp)
        )
    }
}

/**
 * RCTV (owner): Right on the last tile of a row goes to the page's button (now Skip / Next at the top
 * right), instead of down to the next row.
 */
private fun Modifier.rightToTop(index: Int, columns: Int, count: Int, topFocus: FocusRequester): Modifier =
    if (index % columns == columns - 1 || index == count - 1) focusProperties { right = topFocus } else this

@Composable
private fun Message(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = RctvDesign.TextMuted,
            fontFamily = RctvDesign.BodyFont,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
    }
}
