@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.tv.material3.ExperimentalTvMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class
)

package com.nuvio.tv.ui.screens.channelprofile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.channelprofile.CHANNEL_ROW_VISIBLE
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.components.AppleFilterMenuButton
import com.nuvio.tv.ui.components.AppleFilterOption
import com.nuvio.tv.ui.components.AppleFilterSection
import com.nuvio.tv.ui.components.AppleGlassButton
import com.nuvio.tv.ui.components.AppleGlassIconButton
import com.nuvio.tv.ui.components.AppleLandscapeCard
import com.nuvio.tv.ui.components.AppleLandscapeCardHeight
import com.nuvio.tv.ui.components.AppleLandscapeCardWidth
import com.nuvio.tv.ui.components.AppleTvCardSpacing
import com.nuvio.tv.ui.components.AppleTvColors
import com.nuvio.tv.ui.components.AppleTvContentStart
import com.nuvio.tv.ui.components.AppleTvFocusGlow
import com.nuvio.tv.ui.components.AppleTvFocusScale
import com.nuvio.tv.ui.components.AppleTvPosterHeight
import com.nuvio.tv.ui.components.AppleTvPosterWidth
import com.nuvio.tv.ui.components.AppleTvRadius
import com.nuvio.tv.ui.components.AppleTvSpacing
import com.nuvio.tv.ui.components.AppleTvType
import com.nuvio.tv.ui.components.CatalogRowSection
import com.nuvio.tv.ui.components.TitlesSeeAllPage
import com.nuvio.tv.ui.components.ContinueWatchingSection
import com.nuvio.tv.ui.components.LoadingIndicator
import com.nuvio.tv.ui.components.PosterCardDefaults
import com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost
import com.nuvio.tv.ui.components.posteroptions.PosterOptionsViewModel
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.livetv.ChannelLogoLibrary
import com.nuvio.tv.ui.screens.livetv.LiveTvProgramDetailsOverlay
import com.nuvio.tv.ui.screens.livetv.LiveTvViewModel
import com.nuvio.tv.ui.screens.livetv.cleanProgramTitle
import com.nuvio.tv.ui.util.buildMetaGenreYearFilter
import com.nuvio.tv.ui.util.localizedGenreLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale
import com.nuvio.tv.ui.components.tileCardBorder

// Sizes in dp (the 960 x 540 TV layout): the design's 1408 px page scaled to fit.
private val HeaderHeight = 84.dp
private val HeaderLogoHeight = 52.dp
private val HeroHeight = 290.dp
private val HeroInfoWidth = 400.dp
private val HeroShape = RoundedCornerShape(AppleTvRadius.Panel)
private val LiveCardWidth = AppleTvSpacing.Col4
private val LiveCardArtHeight = AppleTvSpacing.Col4 * 9f / 16f
private val LiveCardShape = RoundedCornerShape(10.dp)
// RCTV: like Home's Continue Watching (Prime Video's): the whole card a 16:9 picture.
private val CwCardHeight = AppleTvSpacing.Col4 * (9f / 16f)
private val RowGap = 22.dp
/** Where a focused row's cards sit from the top of the screen (its name shows above them). */
private val RowFocusTop = 120.dp
private val FavoriteButtonSize = 30.dp
private val FavoriteButtonGap = 14.dp
private val FavoriteStarColor = Color(0xFFFFD60A)
private val BadgeRed = Color(0xFFD42A20)
private const val HERO_AUTO_ADVANCE_MS = 9_000L

/**
 * A channel's profile page, opened from its logo in the Guide. Top to bottom: the channel's
 * logo, a featured show, its live channels (ESPN: ESPN, ESPN2, ESPNU, SEC Network, ACC
 * Network...), its local stations (ABC, CBS, NBC, FOX), the person's Continue Watching for
 * this channel, then its TV shows and movies (each row only when it has titles).
 */
@Composable
fun ChannelProfileScreen(
    channelId: String,
    liveTvViewModel: LiveTvViewModel,
    onPlayChannel: (LiveTvChannel) -> Unit,
    onNavigateToDetail: (itemId: String, itemType: String, addonBaseUrl: String) -> Unit,
    onPlayTitle: (MetaPreview) -> Unit,
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit,
    /** RCTV (owner: "Resume from last watch"): a title in progress from its beginning. */
    onContinueWatchingFromBeginning: ((ContinueWatchingItem) -> Unit)? = null,
    /** RCTV: a live program's page, on the episode airing when it could be told. */
    onOpenLiveTitle: (itemId: String, itemType: String, season: Int?, episode: Int?) -> Unit =
        { itemId, itemType, _, _ -> onNavigateToDetail(itemId, itemType, "") },
    /** RCTV Cloud DVR: opens a route (a recording in the player: "Start from beginning"). */
    onOpenRoute: (String) -> Unit = {},
    viewModel: ChannelProfileViewModel = hiltViewModel(),
    posterOptionsViewModel: PosterOptionsViewModel = hiltViewModel()
) {
    val liveState by liveTvViewModel.uiState.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val posterOptionsController = posterOptionsViewModel.controller

    val selected = remember(liveState.channels, channelId) { liveState.channels.firstOrNull { it.id == channelId } }
    val brand = remember(selected?.id, selected?.name) { selected?.let(ChannelBrands::brandOf) }
    val epg = liveState.epgByChannel
    // The family's channels (every channel of the playlist is looked at) and what it airs: worked
    // out off the main thread, so opening a channel's page (or the guide refreshing) never holds up
    // the remote. The page shows its loading state for that moment the first time.
    val family by androidx.compose.runtime.produceState<ChannelFamily?>(
        null, brand, liveState.channels, liveState.localStations, epg, selected?.id
    ) {
        val found = brand ?: run {
            value = null
            return@produceState
        }
        // RCTV (owner): a network's locals are kept inside the guide (not in it): its page lists them.
        val channels = if (found.hasLocals && liveState.localStations.isNotEmpty()) {
            liveState.channels + liveState.localStations
        } else {
            liveState.channels
        }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val members = ChannelBrands.members(found, channels, selected) { channel ->
                channel.epgChannelId?.let { epg[it] }?.isNotEmpty() == true
            }
            ChannelFamily(
                members = members,
                // What the family airs: helps find its shows and movies on TMDB.
                epgSeries = ChannelGuideTitles.series(members.live, epg),
                epgMovies = ChannelGuideTitles.movies(members.all, epg, System.currentTimeMillis())
            )
        }
    }
    val members: ChannelBrandMembers? = family?.members
    val epgSeries: List<String> = family?.epgSeries ?: emptyList()
    val epgMovies: List<com.nuvio.tv.data.channelprofile.EpgMovieTitle> = family?.epgMovies ?: emptyList()
    LaunchedEffect(brand, epgSeries, epgMovies) {
        val found = brand ?: return@LaunchedEffect
        val channels = members?.all.orEmpty()
        viewModel.bind(
            brand = found,
            epgSeries = epgSeries,
            epgMovies = epgMovies,
            // The channel list matched to TMDB knows these channels by guide id and by name.
            channelGuideIds = channels.mapNotNull { it.epgChannelId }.distinct(),
            channelNames = (channels.map { it.name } + found.name).distinct()
        )
    }

    // The channel page keeps its place while a "See All" page is open.
    val pageListState = rememberLazyListState()
    val tvShowsEntry = remember { FocusRequester() }
    val moviesEntry = remember { FocusRequester() }
    val seeAll = uiState.seeAll
    // Back from "See All": focus returns to the row it came from.
    var returnFocusTo by remember { mutableStateOf<ChannelTitlesKind?>(null) }
    BackHandler(enabled = seeAll != null) {
        returnFocusTo = seeAll?.kind
        viewModel.closeSeeAll()
    }
    // Set once the page has put focus somewhere, so coming back from "See All" doesn't redo it.
    val initialFocusDone = rememberSaveable { mutableStateOf(false) }
    // Back from a title's page (the page is drawn anew, past its first focus): focus goes back to
    // that title. Forgotten once anything has focus again, or after a moment if it can't be found.
    var titleReturnFocus by remember {
        mutableStateOf<ChannelTitleFocus?>(if (initialFocusDone.value) viewModel.titleFocus else null)
    }
    LaunchedEffect(titleReturnFocus) {
        if (titleReturnFocus == null) return@LaunchedEffect
        delay(RETURN_FOCUS_WINDOW_MS)
        titleReturnFocus = null
    }
    LaunchedEffect(seeAll == null, returnFocusTo) {
        val kind = returnFocusTo ?: return@LaunchedEffect
        if (seeAll != null) return@LaunchedEffect
        val requester = if (kind == ChannelTitlesKind.TV_SHOWS) tvShowsEntry else moviesEntry
        repeat(12) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) {
                returnFocusTo = null
                return@LaunchedEffect
            }
        }
        returnFocusTo = null
    }

    val logoUrl = remember(brand, selected) {
        brand?.logoName?.let { name -> runCatching { ChannelLogoLibrary.logoUriFor(name, null) }.getOrNull() }
            ?: selected?.logoUrl
    }

    /** The channel live, as always (Watch Live). */
    fun playLive(channel: LiveTvChannel) {
        scope.launch {
            val url = liveTvViewModel.resolvePlaybackUrl(channel)
            onPlayChannel(channel.copy(streamUrl = url))
        }
    }

    fun openChannel(channel: LiveTvChannel, program: EpgProgram?) {
        if (liveState.isPreviewGuide) {
            // Sample guide channels have no stream: what's on now opens the player's screen with no
            // video (to design it); a later show opens its details.
            val airingNow = program == null || program.isAiringAt(System.currentTimeMillis())
            if (airingNow) {
                onPlayChannel(channel.copy(streamUrl = com.nuvio.tv.ui.screens.player.PlayerDesignPreview.URL))
            } else {
                liveTvViewModel.openProgramDetails(channel, program!!)
            }
        } else if (program != null && program.isAiringAt(System.currentTimeMillis()) &&
            liveTvViewModel.isBeingRecorded(channel, program)
        ) {
            // RCTV Cloud DVR (owner): what's on now is being recorded: "Watch Live" or "Start from
            // beginning" first, as in the Guide.
            liveTvViewModel.openRecordedProgramDetails(channel, program)
        } else {
            playLive(channel)
        }
    }

    // The star next to the logo: the chosen channel in (or out of) the Guide's Custom list.
    val context = LocalContext.current
    val isFavorite = selected != null && selected.id in liveState.customChannelIds
    fun toggleFavorite() {
        val channel = selected ?: return
        val added = channel.id !in liveState.customChannelIds
        liveTvViewModel.toggleCustomChannel(channel)
        com.nuvio.tv.core.diagnostics.RctvToast.makeText(
            context,
            context.getString(
                if (added) R.string.livetv_guide_custom_added else R.string.livetv_guide_custom_removed,
                ChannelBrands.displayName(channel.name)
            ),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    // A program opened here closes with Back, and never stays open on the Guide.
    val detailsOpen = liveState.selectedProgram != null && liveState.selectedProgramChannel != null
    BackHandler(enabled = detailsOpen) { liveTvViewModel.dismissProgramDetails() }
    DisposableEffect(Unit) { onDispose { liveTvViewModel.dismissProgramDetails() } }

    // The horizontal title cards (rows and See All) find their title art as they appear.
    CompositionLocalProvider(
        com.nuvio.tv.ui.components.LocalTitleArtResolver provides viewModel.titleArt,
        // The website's layout for channel profiles ("channel" page: rows "tv_shows" and "movies").
        com.nuvio.tv.ui.components.LocalRowLayoutPage provides com.nuvio.tv.ui.components.RowLayoutPages.CHANNEL
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleTvColors.Background)
    ) {
        if (selected == null || brand == null || members == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        } else if (seeAll != null) {
            ChannelSeeAllPage(
                state = seeAll,
                brandName = brand.name,
                logoUrl = logoUrl,
                onItemClick = { item -> onNavigateToDetail(item.id, item.apiType, "") },
                onItemLongPress = { item -> posterOptionsController.show(item, "") },
                onLoadMore = viewModel::loadMoreSeeAll,
                onFilterChange = viewModel::setSeeAllFilter,
                onFilterMenuOpen = viewModel::loadSeeAllCounts
            )
        } else {
            ChannelProfileContent(
                brand = brand,
                logoUrl = logoUrl,
                members = members,
                epg = epg,
                nowMs = liveState.nowMs,
                uiState = uiState,
                onOpenChannel = ::openChannel,
                onPlayTitle = onPlayTitle,
                onNavigateToDetail = onNavigateToDetail,
                onToggleLibrary = viewModel::toggleLibrary,
                onContinueWatchingClick = onContinueWatchingClick,
                onContinueWatchingFromBeginning = onContinueWatchingFromBeginning,
                onRemoveContinueWatching = viewModel::removeContinueWatching,
                onItemLongPress = { item, addonBaseUrl -> posterOptionsController.show(item, addonBaseUrl) },
                onSeeAll = viewModel::openSeeAll,
                listState = pageListState,
                initialFocusDoneState = initialFocusDone,
                tvShowsEntry = tvShowsEntry,
                moviesEntry = moviesEntry,
                isFavorite = isFavorite,
                onToggleFavorite = ::toggleFavorite,
                titleReturnFocus = titleReturnFocus,
                onTitleFocused = { kind, index ->
                    viewModel.titleFocus = ChannelTitleFocus(kind, index)
                    titleReturnFocus = null
                }
            )
        }

        val program = liveState.selectedProgram
        val programChannel = liveState.selectedProgramChannel
        if (program != null && programChannel != null) {
            val programTmdb by liveTvViewModel.programDetailsTmdb.collectAsState()
            // RCTV Cloud DVR: its recording (being recorded or recorded), kept current.
            val dvrRecordings by liveTvViewModel.dvrRecordings.collectAsState()
            val programRecording = remember(dvrRecordings, programChannel, program) {
                liveTvViewModel.playableRecordingFor(programChannel, program)
            }
            LiveTvProgramDetailsOverlay(
                channel = programChannel,
                program = program,
                nowMs = liveState.nowMs,
                tmdb = programTmdb,
                onAddToLibrary = liveTvViewModel::addProgramDetailsToLibrary,
                // Its page, like any title; Back comes back to these details.
                onOpenTitle = { match -> onOpenLiveTitle(match.itemId, match.itemType, match.episode?.season, match.episode?.episode) },
                onWatch = if (liveState.isPreviewGuide) {
                    {
                        liveTvViewModel.dismissProgramDetails()
                        onPlayChannel(programChannel.copy(streamUrl = com.nuvio.tv.ui.screens.player.PlayerDesignPreview.URL))
                    }
                } else {
                    {
                        liveTvViewModel.dismissProgramDetails()
                        playLive(programChannel)
                    }
                },
                onDismiss = liveTvViewModel::dismissProgramDetails,
                // RCTV Cloud DVR (owner): what's on now (opened when it's being recorded): only
                // "Watch Live" and "Start from beginning", as in the Guide.
                liveChoice = program.isAiringAt(liveState.nowMs),
                recording = programRecording,
                onPlayRecording = programRecording?.let { rec -> { liveTvViewModel.playRecordingFromBeginning(rec, onOpenRoute) } },
                // RCTV (owner: "Resume from last watch"): this profile watched its recording.
                onResumeRecording = remember(programRecording?.id, programRecording?.status) {
                    programRecording?.let { rec -> liveTvViewModel.recordingResumeMs(rec)?.let { ms -> { liveTvViewModel.playRecording(rec, ms, onOpenRoute) } } }
                }
            )
        }

        val posterOptionsState by posterOptionsController.state.collectAsState()
        PosterOptionsHost(
            state = posterOptionsState,
            controller = posterOptionsController,
            onNavigateToDetail = { id, type, addonBaseUrl -> onNavigateToDetail(id, type, addonBaseUrl) }
        )
    }
    }
}

@Composable
private fun ChannelProfileContent(
    brand: ChannelBrand,
    logoUrl: String?,
    members: ChannelBrandMembers,
    epg: Map<String, List<EpgProgram>>,
    nowMs: Long,
    uiState: ChannelProfileUiState,
    onOpenChannel: (LiveTvChannel, EpgProgram?) -> Unit,
    onPlayTitle: (MetaPreview) -> Unit,
    onNavigateToDetail: (String, String, String) -> Unit,
    onToggleLibrary: (MetaPreview) -> Unit,
    onContinueWatchingClick: (ContinueWatchingItem) -> Unit,
    onContinueWatchingFromBeginning: ((ContinueWatchingItem) -> Unit)?,
    onRemoveContinueWatching: (ContinueWatchingItem) -> Unit,
    onItemLongPress: (MetaPreview, String) -> Unit,
    onSeeAll: (ChannelTitlesKind) -> Unit,
    listState: LazyListState,
    initialFocusDoneState: androidx.compose.runtime.MutableState<Boolean>,
    tvShowsEntry: FocusRequester,
    moviesEntry: FocusRequester,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    titleReturnFocus: ChannelTitleFocus?,
    onTitleFocused: (ChannelTitlesKind, Int) -> Unit
) {
    val context = LocalContext.current
    val timeFormat = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    fun timeRange(program: EpgProgram): String =
        timeFormat.format(Date(program.startMs)) + " – " + timeFormat.format(Date(program.endMs))

    val heroPlayRequester = remember { FocusRequester() }
    val firstLiveRequester = remember { FocusRequester() }
    var pageHasFocus by remember { mutableStateOf(false) }
    var initialFocusDone by initialFocusDoneState
    /** The person pressed a key on the page: from then on focus and scrolling are theirs. */
    var userMoved by remember { mutableStateOf(false) }

    suspend fun focusFirst(requester: FocusRequester): Boolean {
        repeat(10) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) return true
        }
        return false
    }

    // Opening the page: it stays at its very top (nothing scrolls it until then), and focus goes
    // to the featured show's Play button once it's there (or the first live channel when there's
    // no featured show), unless the person already moved. So the page never opens lower down and
    // slides back up.
    LaunchedEffect(uiState.isHeroLoading, uiState.heroItems.isNotEmpty()) {
        if (initialFocusDone || uiState.isHeroLoading) return@LaunchedEffect
        if (userMoved) {
            initialFocusDone = true
            return@LaunchedEffect
        }
        runCatching { listState.scrollToItem(0) }
        val target = if (uiState.heroItems.isNotEmpty()) heroPlayRequester else firstLiveRequester
        if (!focusFirst(target)) focusFirst(firstLiveRequester)
        runCatching { listState.scrollToItem(0) }
        initialFocusDone = true
    }
    LaunchedEffect(Unit) {
        delay(2_500)
        if (!initialFocusDone) {
            if (!userMoved && !pageHasFocus) focusFirst(firstLiveRequester)
            initialFocusDone = true
        }
    }

    val posterStyle = remember {
        PosterCardDefaults.Style.copy(
            width = AppleTvPosterWidth,
            height = AppleTvPosterHeight,
            cornerRadius = AppleTvRadius.Poster,
            focusedBorderWidth = 0.dp,
            focusedScale = AppleTvFocusScale
        )
    }

    // Scrolling: while the logo or the featured show has focus the page stays at the very top
    // (the logo always shows); a focused row sits a little below the top, its name above it.
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val defaultSpec = LocalBringIntoViewSpec.current
    // [0]: the logo's row (the star), [1]: the featured show.
    val topFocus = remember { booleanArrayOf(false, false) }
    val verticalSpec = remember(density, defaultSpec, listState) {
        val rowTopPx = with(density) { RowFocusTop.toPx() }
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : BringIntoViewSpec {
            override val scrollAnimationSpec = defaultSpec.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                // The top of the page scrolls itself back (see onTopFocus).
                if (topFocus[0] || topFocus[1]) return 0f
                // Still opening: the page stays at its top.
                if (!initialFocusDone && !userMoved) return 0f
                val distance = offset - rowTopPx
                if (kotlin.math.abs(distance) < 1f) return 0f
                if (distance < 0f && !listState.canScrollBackward) return 0f
                return distance
            }
        }
    }
    fun onTopFocus(part: Int, hasFocus: Boolean) {
        topFocus[part] = hasFocus
        if (hasFocus && (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)) {
            scope.launch { listState.animateScrollToItem(0) }
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides verticalSpec) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { pageHasFocus = it.hasFocus }
                .onPreviewKeyEvent { event ->
                    if (event.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) userMoved = true
                    false
                },
            contentPadding = PaddingValues(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(RowGap)
        ) {
            item(key = "header") {
                ProfileHeader(
                    brand = brand,
                    logoUrl = logoUrl,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    modifier = Modifier.onFocusChanged { onTopFocus(0, it.hasFocus) }
                )
            }

            if (uiState.heroItems.isNotEmpty()) {
                item(key = "hero") {
                    ChannelHero(
                        items = uiState.heroItems,
                        inLibrary = uiState.heroInLibrary,
                        playRequester = heroPlayRequester,
                        onPlay = onPlayTitle,
                        onDetails = { item -> onNavigateToDetail(item.id, item.apiType, "") },
                        onToggleLibrary = onToggleLibrary,
                        modifier = Modifier.onFocusChanged { onTopFocus(1, it.hasFocus) }
                    )
                }
            } else if (uiState.isHeroLoading) {
                item(key = "hero_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppleTvSpacing.SafeX)
                            .height(HeroHeight)
                            .clip(HeroShape)
                            .background(AppleTvColors.ContrastDim),
                        contentAlignment = Alignment.Center
                    ) { LoadingIndicator() }
                }
            }

            if (members.live.isNotEmpty()) {
                item(key = "live") {
                    LiveChannelsRow(
                        title = stringResource(R.string.channel_profile_live_broadcasts),
                        showLiveDot = true,
                        channels = members.live,
                        epg = epg,
                        nowMs = nowMs,
                        timeRange = ::timeRange,
                        firstRequester = firstLiveRequester,
                        onOpen = onOpenChannel
                    )
                }
            }

            if (brand.hasLocals && members.locals.isNotEmpty()) {
                item(key = "locals") {
                    LiveChannelsRow(
                        title = stringResource(R.string.channel_profile_local_channels),
                        showLiveDot = false,
                        channels = members.locals,
                        epg = epg,
                        nowMs = nowMs,
                        timeRange = ::timeRange,
                        // With no main channels here, the first local takes the page's first focus.
                        firstRequester = if (members.live.isEmpty()) firstLiveRequester else null,
                        onOpen = onOpenChannel
                    )
                }
            }

            if (uiState.continueWatching.isNotEmpty()) {
                item(key = "continue_watching") {
                    ContinueWatchingSection(
                        items = uiState.continueWatching,
                        title = stringResource(R.string.channel_profile_continue_watching),
                        onItemClick = onContinueWatchingClick,
                        onStartFromBeginning = onContinueWatchingFromBeginning,
                        onDetailsClick = { item ->
                            when (item) {
                                is ContinueWatchingItem.InProgress -> onNavigateToDetail(
                                    item.progress.contentId,
                                    item.progress.contentType,
                                    item.progress.addonBaseUrl.orEmpty()
                                )
                                is ContinueWatchingItem.NextUp -> onNavigateToDetail(item.info.contentId, item.info.contentType, "")
                            }
                        },
                        onRemoveItem = onRemoveContinueWatching,
                        cardWidth = AppleTvSpacing.Col4,
                        imageHeight = CwCardHeight,
                        cornerRadius = AppleTvRadius.Poster,
                        appleStyle = true,
                        // RCTV: no circle of where it's from: it's this channel's page.
                        showBrandBadge = false
                    )
                }
            }

            uiState.tvShows?.let { row ->
                item(key = "tv_shows") {
                    CatalogRowSection(
                        catalogRow = row,
                        onItemClick = { id, type, addonBaseUrl -> onNavigateToDetail(id, type, addonBaseUrl) },
                        showSeeAll = false,
                        posterCardStyle = posterStyle,
                        showPosterLabels = false,
                        showAddonName = false,
                        showCatalogTypeSuffix = false,
                        onItemLongPress = onItemLongPress,
                        appleStyle = true,
                        // Ten horizontal cards, then "See All" with every show of the channel.
                        appleMaxItems = CHANNEL_ROW_VISIBLE,
                        appleLandscape = true,
                        layoutRowId = "tv_shows",
                        onSeeAll = { onSeeAll(ChannelTitlesKind.TV_SHOWS) },
                        entryFocusRequester = tvShowsEntry,
                        focusedItemIndex = titleReturnFocus?.takeIf { it.kind == ChannelTitlesKind.TV_SHOWS }?.index ?: -1,
                        onItemFocused = { index -> onTitleFocused(ChannelTitlesKind.TV_SHOWS, index) }
                    )
                }
            }

            uiState.movies?.let { row ->
                item(key = "movies") {
                    CatalogRowSection(
                        catalogRow = row,
                        onItemClick = { id, type, addonBaseUrl -> onNavigateToDetail(id, type, addonBaseUrl) },
                        showSeeAll = false,
                        posterCardStyle = posterStyle,
                        showPosterLabels = false,
                        showAddonName = false,
                        showCatalogTypeSuffix = false,
                        onItemLongPress = onItemLongPress,
                        appleStyle = true,
                        // Ten horizontal cards, then "See All" with every movie of the channel.
                        appleMaxItems = CHANNEL_ROW_VISIBLE,
                        appleLandscape = true,
                        layoutRowId = "movies",
                        onSeeAll = { onSeeAll(ChannelTitlesKind.MOVIES) },
                        entryFocusRequester = moviesEntry,
                        focusedItemIndex = titleReturnFocus?.takeIf { it.kind == ChannelTitlesKind.MOVIES }?.index ?: -1,
                        onItemFocused = { index -> onTitleFocused(ChannelTitlesKind.MOVIES, index) }
                    )
                }
            }

            if (uiState.isRowsLoading) {
                item(key = "rows_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        contentAlignment = Alignment.Center
                    ) { LoadingIndicator() }
                }
            }
        }
    }
}

/**
 * The channel's logo, centered at the top (its name when there's no logo), with a small star
 * beside it that adds the channel to the favorites (the Guide's Custom list) or takes it out.
 */
@Composable
private fun ProfileHeader(
    brand: ChannelBrand,
    logoUrl: String?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HeaderHeight)
            .padding(top = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // As wide as the star and its gap, so the logo stays in the middle of the screen.
        Spacer(modifier = Modifier.width(FavoriteButtonSize + FavoriteButtonGap))
        if (logoUrl != null && !logoFailed) {
            AsyncImage(
                model = logoUrl,
                contentDescription = brand.name,
                contentScale = ContentScale.Fit,
                onError = { logoFailed = true },
                modifier = Modifier
                    .height(HeaderLogoHeight)
                    .widthIn(max = 260.dp)
            )
        } else {
            Text(
                text = brand.name,
                style = AppleTvType.Title2,
                color = AppleTvColors.Label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(FavoriteButtonGap))
        FavoriteStarButton(isFavorite = isFavorite, onClick = onToggleFavorite)
    }
}

/** Small round star: outline when not a favorite, filled yellow when it is; white when focused. */
@Composable
private fun FavoriteStarButton(isFavorite: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val tint = when {
        focused -> AppleTvColors.FocusLabel
        isFavorite -> FavoriteStarColor
        else -> AppleTvColors.Label
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(FavoriteButtonSize)
            .onFocusChanged { focused = it.isFocused || it.hasFocus },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppleTvColors.Contrast,
            focusedContainerColor = AppleTvColors.FocusFill
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = AppleTvFocusScale)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = stringResource(
                    if (isFavorite) R.string.channel_profile_favorite_remove else R.string.channel_profile_favorite_add
                ),
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Row name; the live row has a red dot before it, like the design. */
@Composable
private fun ProfileRowHeader(text: String, showLiveDot: Boolean) {
    Row(
        modifier = Modifier.padding(start = AppleTvContentStart, end = AppleTvContentStart, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showLiveDot) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(AppleTvColors.Destructive)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = AppleTvType.Headline,
            color = AppleTvColors.Label,
            maxLines = 1
        )
    }
}

@Composable
private fun LiveChannelsRow(
    title: String,
    showLiveDot: Boolean,
    channels: List<LiveTvChannel>,
    epg: Map<String, List<EpgProgram>>,
    nowMs: Long,
    timeRange: (EpgProgram) -> String,
    firstRequester: FocusRequester?,
    onOpen: (LiveTvChannel, EpgProgram?) -> Unit
) {
    // Sideways, the focused card stays at the row's left edge (like the other rows).
    val density = LocalDensity.current
    val parentSpec = LocalBringIntoViewSpec.current
    val startPx = with(density) { AppleTvContentStart.toPx() }
    val horizontalSpec = remember(parentSpec, startPx) {
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : BringIntoViewSpec {
            override val scrollAnimationSpec = parentSpec.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val childSize = kotlin.math.abs(size)
                val space = containerSize - startPx
                val leading = if (childSize <= containerSize && space < childSize) containerSize - childSize else startPx
                return offset - leading
            }
        }
    }
    Column {
        ProfileRowHeader(text = title, showLiveDot = showLiveDot)
        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalSpec) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = AppleTvContentStart, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(AppleTvCardSpacing)
            ) {
                itemsIndexed(channels.distinctBy { it.id }, key = { _, channel -> channel.id }) { index, channel ->
                    val program = channel.epgChannelId?.let { epg[it] }?.firstOrNull { it.isAiringAt(nowMs) }
                    LiveBroadcastCard(
                        channel = channel,
                        program = program,
                        nowMs = nowMs,
                        timeText = program?.let(timeRange),
                        onClick = { onOpen(channel, program) },
                        modifier = if (index == 0 && firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier
                    )
                }
            }
        }
    }
}

/**
 * One live channel: what's on now (its art, or the channel's logo), a red progress line, then
 * the show and "ESPN2 · 2:00 – 3:00 PM". Grows with a soft shadow when focused.
 */
@Composable
private fun LiveBroadcastCard(
    channel: LiveTvChannel,
    program: EpgProgram?,
    nowMs: Long,
    timeText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val channelName = remember(channel.name) { ChannelBrands.displayName(channel.name) }
    val logo = channel.logoUrl?.takeIf { it.isNotBlank() }
    val art = program?.imageUrl?.takeIf { it.isNotBlank() }
    var artFailed by remember(art) { mutableStateOf(false) }
    val liveLabel = stringResource(R.string.livetv_guide_live_badge)
    val noInfo = stringResource(R.string.livetv_guide_no_info)
    // RCTV Cloud DVR (owner: "salga en todos lados que se está grabando"): "● REC" on what's being recorded.
    val dvrRecording = com.nuvio.tv.ui.components.rememberProgramRecording(channel, program)

    Card(
        onClick = onClick,
        modifier = modifier.width(LiveCardWidth),
        shape = CardDefaults.shape(shape = LiveCardShape),
        colors = CardDefaults.colors(
            containerColor = AppleTvColors.Contrast,
            focusedContainerColor = AppleTvColors.ContrastHigh
        ),
        // RCTV: the white outline every tile has while focused (see TileFocus.kt).
        border = tileCardBorder(LiveCardShape),
        scale = CardDefaults.scale(focusedScale = AppleTvFocusScale),
        glow = CardDefaults.glow(focusedGlow = AppleTvFocusGlow)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LiveCardArtHeight)
                    .background(AppleTvColors.ContrastDim)
            ) {
                if (art != null && !artFailed) {
                    AsyncImage(
                        model = art,
                        contentDescription = program?.title,
                        contentScale = ContentScale.Crop,
                        onError = { artFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (logo != null) {
                        // Which channel it is, on the art.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            AsyncImage(
                                model = logo,
                                contentDescription = channelName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(19.dp)
                                    .widthIn(max = 66.dp)
                            )
                        }
                    }
                } else if (logo != null) {
                    AsyncImage(
                        model = logo,
                        contentDescription = channelName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.62f)
                            .fillMaxHeight(0.5f)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.LiveTv,
                        contentDescription = channelName,
                        tint = AppleTvColors.LabelOnContrast.copy(alpha = 0.5f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(30.dp)
                    )
                }
                if (dvrRecording != null) {
                    com.nuvio.tv.ui.components.DvrMark(
                        dvrRecording,
                        fontSize = 10.sp,
                        horizontalPadding = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    )
                }
                if (program?.isLive == true) {
                    Text(
                        text = liveLabel.uppercase(Locale.getDefault()),
                        style = AppleTvType.Caption2,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(BadgeRed)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            // How far into the show it is.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                if (program != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(program.progressAt(nowMs))
                            .fillMaxHeight()
                            .background(AppleTvColors.Destructive)
                    )
                }
            }
            val game = com.nuvio.tv.ui.screens.sports.rememberGameName(program, channel)
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                Text(
                    // RCTV (owner, 1 Jan 2027): a game by its two teams.
                    text = game ?: program?.title?.let(::cleanProgramTitle) ?: channelName,
                    style = AppleTvType.Caption1,
                    color = AppleTvColors.Label,
                    maxLines = if (game != null) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (program != null) listOfNotNull(channelName, timeText).joinToString(" · ") else noInfo,
                    style = AppleTvType.Caption2,
                    color = AppleTvColors.LabelOnContrast,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * The featured banner under the logo: a show's (or movie's) backdrop with its title logo,
 * a line about it, and Play / My List / More Info. It changes every few seconds while the
 * buttons aren't focused, and "›" shows the next one.
 */
@Composable
private fun ChannelHero(
    items: List<MetaPreview>,
    inLibrary: Map<String, Boolean>,
    playRequester: FocusRequester,
    onPlay: (MetaPreview) -> Unit,
    onDetails: (MetaPreview) -> Unit,
    onToggleLibrary: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier
) {
    // The same slide stays when the titles are only updated.
    var activeIndex by remember(items.map { it.id }) { mutableIntStateOf(0) }
    val safeIndex = activeIndex.coerceIn(0, items.size - 1)
    val active = items[safeIndex]

    fun showNext() {
        if (items.size > 1) activeIndex = (safeIndex + 1) % items.size
    }

    // RCTV: a slideshow. It moves on to the next title on its own every few seconds, also while
    // focus is on its buttons; each press of the remote on it (or a change of slide) starts the
    // wait over, so it never changes under the viewer while they're choosing.
    var lastInteraction by remember { mutableIntStateOf(0) }
    LaunchedEffect(safeIndex, lastInteraction, items.size) {
        if (items.size <= 1) return@LaunchedEffect
        delay(HERO_AUTO_ADVANCE_MS)
        activeIndex = (safeIndex + 1) % items.size
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppleTvSpacing.SafeX)
            .height(HeroHeight)
            .clip(HeroShape)
            .background(AppleTvColors.ContrastDim)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) lastInteraction++
                false
            }
    ) {
        Crossfade(targetState = safeIndex, animationSpec = tween(durationMillis = 450), label = "channelHeroArt") { index ->
            AsyncImage(
                model = items.getOrNull(index)?.background,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.fillMaxSize()
            )
        }
        // The left side darkens into the page color so the text reads, like the design.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to AppleTvColors.Background.copy(alpha = 0.95f),
                        0.4f to AppleTvColors.Background.copy(alpha = 0.82f),
                        0.7f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to AppleTvColors.Background.copy(alpha = 0.55f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 28.dp, end = 28.dp)
                .width(HeroInfoWidth)
        ) {
            Crossfade(targetState = safeIndex, animationSpec = tween(durationMillis = 350), label = "channelHeroInfo") { index ->
                items.getOrNull(index)?.let { HeroInfo(item = it) }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // The buttons stay put while the slides change, so focus never jumps.
            Row(
                modifier = Modifier
                    .focusRestorer { playRequester }
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(AppleTvSpacing.Space3),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleGlassButton(
                    onClick = { onPlay(active) },
                    shape = AppleTvRadius.Pill,
                    minWidth = 116.dp,
                    modifier = Modifier
                        .focusRequester(playRequester)
                        .height(38.dp)
                ) { color ->
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(AppleTvSpacing.Space1))
                        Text(
                            text = stringResource(R.string.hero_play),
                            color = color,
                            style = AppleTvType.Callout,
                            maxLines = 1
                        )
                    }
                }
                AppleGlassIconButton(
                    icon = if (inLibrary[active.id] == true) Icons.Filled.Check else Icons.Filled.Add,
                    onClick = { onToggleLibrary(active) }
                )
                AppleGlassIconButton(
                    icon = Icons.Outlined.Info,
                    onClick = { onDetails(active) }
                )
                if (items.size > 1) {
                    AppleGlassIconButton(
                        icon = Icons.Filled.ChevronRight,
                        onClick = { showNext() },
                        bare = true,
                        modifier = Modifier.onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                showNext()
                                true
                            } else {
                                false
                            }
                        }
                    )
                }
            }
        }

        if (items.size > 1) {
            HeroDots(
                count = items.size,
                activeIndex = safeIndex,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 14.dp)
            )
        }
    }
}

@Composable
private fun HeroInfo(item: MetaPreview) {
    val isMovie = item.type == ContentType.MOVIE
    var logoFailed by remember(item.logo) { mutableStateOf(false) }
    Column {
        Text(
            text = stringResource(if (isMovie) R.string.channel_profile_featured_movie else R.string.channel_profile_featured_show),
            style = AppleTvType.Caption2.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
            color = Color.White,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(AppleTvColors.Contrast)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        val logo = item.logo?.takeIf { it.isNotBlank() }
        if (logo != null && !logoFailed) {
            AsyncImage(
                model = logo,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                onError = { logoFailed = true },
                modifier = Modifier
                    .height(64.dp)
                    .widthIn(max = 300.dp)
            )
        } else {
            Text(
                text = item.name,
                style = AppleTvType.Title2,
                color = AppleTvColors.Label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        val meta = listOfNotNull(
            item.releaseInfo?.takeIf { it.isNotBlank() },
            stringResource(if (isMovie) R.string.channel_profile_movie else R.string.channel_profile_series),
            item.imdbRating?.let { String.format(Locale.US, "★ %.1f", it) }
        ).joinToString("  ·  ")
        Text(
            text = meta,
            style = AppleTvType.Caption1,
            color = AppleTvColors.LabelSecondary,
            maxLines = 1
        )
        item.description?.takeIf { it.isNotBlank() }?.let { description ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = AppleTvType.Body,
                color = AppleTvColors.LabelSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroDots(count: Int, activeIndex: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val active = index == activeIndex
            val width by animateDpAsState(
                targetValue = if (active) 16.dp else 5.dp,
                animationSpec = tween(durationMillis = 250),
                label = "channelHeroDot"
            )
            Box(
                modifier = Modifier
                    .size(width = width, height = 5.dp)
                    .clip(CircleShape)
                    .background(if (active) Color.White else Color.White.copy(alpha = 0.45f))
            )
        }
    }
}

/**
 * "See All" for the channel's TV Shows or Movies: the channel's logo and the row's name on top,
 * the Genre / Year filter at the top right (like Home's See All), then every title as horizontal
 * cards, four across. More load from TMDB while scrolling down; the filter is applied by TMDB to
 * the channel's whole network (or studio), with TMDB's totals in the menu.
 * Coming back from a title puts focus back on it.
 */
@Composable
private fun ChannelSeeAllPage(
    state: ChannelSeeAllState,
    brandName: String,
    logoUrl: String?,
    onItemClick: (MetaPreview) -> Unit,
    onItemLongPress: (MetaPreview) -> Unit,
    onLoadMore: () -> Unit,
    onFilterChange: (type: String?, genre: String?, year: String?) -> Unit,
    onFilterMenuOpen: () -> Unit
) {
    val title = stringResource(
        if (state.kind == ChannelTitlesKind.TV_SHOWS) R.string.channel_profile_tv_shows
        else R.string.channel_profile_movies
    )
    TitlesSeeAllPage(
        title = title,
        stateKey = "channel_${state.kind.name}",
        items = state.items,
        isLoadingMore = state.isLoadingMore,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onLoadMore = onLoadMore,
        logoUrl = logoUrl,
        logoDescription = brandName,
        // Vertical when the website set that row to vertical.
        vertical = com.nuvio.tv.ui.components.isRowVertical(
            if (state.kind == ChannelTitlesKind.TV_SHOWS) "tv_shows" else "movies",
            title
        ),
        remoteFilter = remember(state.filter, state.genres, state.years, state.genreCounts) {
            com.nuvio.tv.ui.components.SeeAllRemoteFilter(
                // One kind of title per page: no Type menu.
                types = emptyList(),
                genres = state.genres.map { genre ->
                    com.nuvio.tv.ui.components.SeeAllFilterChoice(genre.label, genre.label, state.genreCounts[genre.label])
                },
                years = state.years.map { year ->
                    com.nuvio.tv.ui.components.SeeAllFilterChoice(year.toString(), year.toString())
                },
                selectedType = null,
                selectedGenre = state.filter.genre?.label,
                selectedYear = state.filter.year?.toString()
            )
        },
        onRemoteFilterChange = onFilterChange,
        onFilterMenuOpen = onFilterMenuOpen
    )
}

/** A channel family on the page: its channels, and the shows and movies its guide lists. */
private class ChannelFamily(
    val members: ChannelBrandMembers,
    val epgSeries: List<String>,
    val epgMovies: List<com.nuvio.tv.data.channelprofile.EpgMovieTitle>
)

/** How long, after coming back to a page, focus may still be put back on the title it was on. */
internal const val RETURN_FOCUS_WINDOW_MS = 3_000L
