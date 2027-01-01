package com.nuvio.tv.ui.screens.mainhome

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.core.rctvcontrol.RctvBanner
import com.nuvio.tv.core.rctvcontrol.RctvBannerAction
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.RctvHomeBanner
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import com.nuvio.tv.core.poster.withCustomPosterUrls
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.ui.components.AppleHeroCarousel
import com.nuvio.tv.ui.components.AppleLandscapeCard
import com.nuvio.tv.ui.components.AppleLandscapeCardHeight
import com.nuvio.tv.ui.components.AppleLandscapeCardWidth
import com.nuvio.tv.ui.components.AppleRowTitle
import com.nuvio.tv.ui.components.AppleTvCardSpacing
import com.nuvio.tv.ui.components.AppleTvColors
import com.nuvio.tv.ui.components.AppleTvContentStart
import com.nuvio.tv.ui.components.AppleTvFocusGlow
import com.nuvio.tv.ui.components.AppleTvFocusScale
import com.nuvio.tv.ui.components.AppleTvRadius
import com.nuvio.tv.ui.components.AppleTvSpacing
import com.nuvio.tv.ui.components.AppleTvType
import com.nuvio.tv.ui.components.ContinueWatchingSection
import com.nuvio.tv.ui.components.isRecording
import com.nuvio.tv.ui.components.recordingId
import com.nuvio.tv.ui.components.LocalTitleArtResolver
import com.nuvio.tv.ui.components.tileSurfaceBorder
import com.nuvio.tv.ui.screens.home.HomeUiState
import com.nuvio.tv.ui.screens.home.homeItemStatusKey
import com.nuvio.tv.ui.util.asStable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** "Browse by Category": where each tile goes. */
enum class MainHomeCategory(@StringRes val label: Int, val icon: ImageVector, val color: Color) {
    LIVE_TV(R.string.main_home_cat_live_tv, Icons.Default.Tv, Color(0xFF1E4FA8)),
    SHOWS(R.string.main_home_cat_shows, Icons.Default.PlayArrow, Color(0xFF5B2A9E)),
    NEWS(R.string.main_home_cat_news, Icons.Default.Newspaper, Color(0xFFB3202A)),
    SPORTS(R.string.main_home_cat_sports, Icons.Default.SportsSoccer, Color(0xFF16713F)),
    MOVIES(R.string.main_home_cat_movies, Icons.Default.Movie, Color(0xFF8A6418)),
    DOCUMENTARIES(R.string.main_home_cat_documentaries, Icons.Default.Videocam, Color(0xFF3B2D9A)),
    KIDS(R.string.main_home_cat_kids, Icons.Default.ChildCare, Color(0xFF1659B8))
}

private val LiveRed = Color(0xFFE5232B)
private val Dim = Color(0xB3FFFFFF)

/** How far the page scrolls before the banner's picture has faded away (as on Movies & TV). */
private val HERO_FADE_DISTANCE = 200.dp

/** Keys of the banner's slides that aren't titles (live channels, the website's banners). */
private const val HERO_SLIDE_PREFIX = "rctv_home_slide:"

/**
 * RCTV (owner): the whole app's Home, as Movies & TV looks (its big banner with the picture behind
 * the page, its rows and cards): the banner (what's on now, featured titles and the website's
 * banners, in turn), then Live Now, Continue Watching, Recommended for You, Browse by Category,
 * Trending on RCTV, Recently Added, a row per Guide category live now (Entertainment, Movies &
 * Events, News & Information, Family & Kids, Latino, Sports, Premium), Favorite Networks, Popular
 * on RCTV and a Featured Collection; the website's banners go after the row each one names. Every
 * card of a movie or series shows its TMDB title art (its name on the picture), as on Movies & TV;
 * live channels show their own picture and logo.
 */
@Composable
fun MainHomeScreen(
    homeState: HomeUiState,
    onOpenTitle: (MetaPreview) -> Unit,
    /** The banner's Play on a title: its page, playing. */
    onPlayTitle: (MetaPreview) -> Unit,
    onToggleLibrary: (MetaPreview) -> Unit,
    onTitleShown: (MetaPreview) -> Unit,
    onContinueWatching: (ContinueWatchingItem) -> Unit,
    onContinueWatchingDetails: (ContinueWatchingItem) -> Unit,
    onContinueWatchingFromBeginning: (ContinueWatchingItem) -> Unit,
    onRemoveContinueWatching: (ContinueWatchingItem) -> Unit,
    onOpenGame: (SportsEvent) -> Unit,
    onPlayChannel: (LiveTvChannel) -> Unit,
    onOpenChannelProfile: (LiveTvChannel) -> Unit,
    onBannerAction: (RctvBannerAction) -> Unit,
    onOpenCollection: (String) -> Unit,
    onCategory: (MainHomeCategory) -> Unit,
    /** RCTV Cloud DVR: opens a route (a recording's player: "Start from beginning"). */
    onOpenRoute: (String) -> Unit = {},
    viewModel: MainHomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    // RCTV (owner): Home on screen (its page started; not under the player or in the background).
    val homeLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(homeLifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            viewModel.setShown(homeLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
        }
        homeLifecycle.addObserver(observer)
        onDispose {
            homeLifecycle.removeObserver(observer)
            viewModel.setShown(false)
        }
    }
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    val continueWatching = if (homeState.continueWatchingEnabled) homeState.continueWatchingItems else emptyList()
    // RCTV: "Creating Your Experience" waits for this Home (the old Home said when it was in; this
    // one says it once TMDB's rows are in, or after a while), then for the rest it loads.
    val startupLoading = com.nuvio.tv.ui.components.LocalStartupLoadingState.current
    val rowsIn = state.trending.isNotEmpty() || state.popular.isNotEmpty() || state.recentlyAdded.isNotEmpty()
    LaunchedEffect(startupLoading, rowsIn) {
        val loading = startupLoading ?: return@LaunchedEffect
        if (loading.complete) return@LaunchedEffect
        if (!rowsIn) delay(HOME_READY_MAX_MS)
        loading.complete = true
    }
    // RCTV (owner): the app left on a channel opens on it again, once "Creating Your Experience" is gone.
    val splashOn = com.nuvio.tv.ui.components.LocalStartupSplashEnabled.current
    LaunchedEffect(Unit) {
        startupLoading?.let { loading ->
            androidx.compose.runtime.snapshotFlow { loading.complete && (loading.experienceReady || !splashOn) }.first { it }
        }
        when (val resume = viewModel.resumeTarget()) {
            is HomeResume.Live -> onPlayChannel(resume.channel)
            is HomeResume.Recording -> onOpenRoute(resume.route)
            null -> Unit
        }
    }

    // Recommended for You: like what's being watched.
    val last = continueWatching.firstOrNull()
    LaunchedEffect(last?.let(::contentIdOf)) {
        viewModel.recommendFor(last?.let(::contentIdOf), last?.let(::isSeriesOf) ?: false)
    }

    // RCTV Cloud DVR (owner: "si se está grabando… con todas las opciones"; and, with a photo of YouTube
    // TV: "necesito que haga esto en los canales y programas grabados o en vivo del home"): a channel
    // whose show can be watched from its start (it's being recorded, or the provider keeps it: catch-up)
    // asks first, in a panel on the right: Join live, or Start from beginning (a game asks it as it opens).
    val dvr = com.nuvio.tv.ui.components.rememberCloudDvr()
    val toastContext = androidx.compose.ui.platform.LocalContext.current
    // RCTV Cloud DVR (owner: "a cualquier perfil le van a salir sugerencias en su home, porque eso está
    // grabado en la cuenta"): the account's newest recordings, one per show, whoever added them (not
    // on a Kids profile).
    val dvrRecordings by dvr.recordings.collectAsState()
    val dvrOn by dvr.enabled.collectAsState()
    val kidsProfile by viewModel.kidsProfile.collectAsState()
    val recentlyRecorded = remember(dvrRecordings, dvrOn, kidsProfile) {
        if (!dvrOn || kidsProfile) emptyList() else com.nuvio.tv.data.dvr.DvrShows.latest(dvrRecordings, RECENTLY_RECORDED_MAX)
    }
    var beginChoice by remember { mutableStateOf<BeginChoice?>(null) }
    // RCTV (owner: "Resume from last watch"): a recording from where this profile left it, or from its start.
    fun playRecording(recording: com.nuvio.tv.data.dvr.DvrRecording, resumeMs: Long?) {
        scope.launch {
            val route = viewModel.dvrPlayRoute(recording, resumeMs)
            if (route == null) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(toastContext, R.string.dvr_play_failed, android.widget.Toast.LENGTH_LONG).show()
            } else {
                onOpenRoute(route)
            }
        }
    }
    // RCTV (owner, 22 Dec 2026: "en el continue watching del home… también shows y deportes que están
    // grabados, que se están viendo… si yo no he visto un show, no lo ponga"): the recordings this
    // profile started and didn't finish, on any TV of the account, in Continue Watching with series and
    // movies by when each was last watched (not on a Kids profile, nor with Continue Watching off).
    val dvrProgress by dvr.progressChanges.collectAsState()
    val dvrContinue = remember(dvrRecordings, dvrProgress, dvrOn, kidsProfile, homeState.continueWatchingEnabled) {
        if (!dvrOn || kidsProfile || !homeState.continueWatchingEnabled) emptyList() else dvr.continueWatching()
    }
    val dvrContinueCards = dvrContinue.map { item ->
        androidx.compose.runtime.key(item.recording.id) {
            val picture = com.nuvio.tv.ui.screens.library.rememberDvrPicture(item.recording)
            remember(item, picture) { dvrContinueItem(item, picture) }
        }
    }
    val continueWatchingRow = remember(continueWatching, dvrContinueCards, homeState.customPosterUrlPattern) {
        mergeContinueWatching(continueWatching.withCustomPosterUrls(homeState.customPosterUrlPattern), dvrContinueCards)
    }
    fun recordingOfCard(item: ContinueWatchingItem): com.nuvio.tv.data.dvr.DvrRecording? =
        item.recordingId()?.let { id -> dvrContinue.firstOrNull { it.recording.id == id }?.recording }
    // A recording's card (owner: "pregunta primero"): Watch Live while it's still on (its channel in
    // the Guide), Resume from last watch, Start from beginning.
    fun askRecording(recording: com.nuvio.tv.data.dvr.DvrRecording) {
        val resumeMs = dvr.resumeMs(recording)
        val channel = if (recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING) viewModel.liveChannelOf(recording) else null
        val options = com.nuvio.tv.data.dvr.DvrResume.options(live = channel != null, resume = resumeMs != null, startOver = true)
        // RCTV Key Plays (owner, 23 Dec 2026): a recorded game always asks ("Watch Key Plays").
        if (com.nuvio.tv.data.dvr.DvrResume.only(options) == com.nuvio.tv.data.dvr.BeginOption.START_OVER &&
            !com.nuvio.tv.ui.screens.player.asksForKeyPlays(recording)
        ) {
            playRecording(recording, null)
        } else {
            beginChoice = BeginChoice(channel, recording.startMs, recording, options, resumeMs, program = recordingProgram(recording))
        }
    }
    val onContinueCard: (ContinueWatchingItem) -> Unit = { item ->
        if (item.isRecording()) recordingOfCard(item)?.let(::askRecording) else onContinueWatching(item)
    }
    val onContinueCardDetails: (ContinueWatchingItem) -> Unit = { item ->
        if (item.isRecording()) recordingOfCard(item)?.let(::askRecording) else onContinueWatchingDetails(item)
    }
    val onContinueCardFromBeginning: (ContinueWatchingItem) -> Unit = { item ->
        if (item.isRecording()) recordingOfCard(item)?.let { playRecording(it, null) } else onContinueWatchingFromBeginning(item)
    }
    val onRemoveContinueCard: (ContinueWatchingItem) -> Unit = { item ->
        if (item.isRecording()) recordingOfCard(item)?.let { dvr.removeFromContinueWatching(it) } else onRemoveContinueWatching(item)
    }
    beginChoice?.let { choice ->
        // RCTV (owner, 17 Dec): in the Guide's details panel, its picture on top (the old panel
        // only when the show isn't known).
        // RCTV Key Plays (owner, 23 Dec 2026): a recorded game's key plays, once they're known.
        val choiceKeyPlays = com.nuvio.tv.ui.components.rememberDvrKeyPlays(choice.recording)
        val choiceLive = com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE in choice.options
        val keyPlaysAt = remember(choice, choiceKeyPlays) {
            choice.recording?.let { rec ->
                com.nuvio.tv.ui.screens.player.keyPlaysBeginAt(rec, choiceKeyPlays, live = choiceLive, resumeMs = choice.resumeMs)
            }
        }
        val gameRecording = choice.recording?.takeIf { com.nuvio.tv.ui.screens.livetv.RecordedGameInfo.isGame(it) }
        val options = if (gameRecording != null) {
            com.nuvio.tv.data.dvr.DvrResume.gameOptions(
                live = choiceLive,
                resume = com.nuvio.tv.data.dvr.BeginOption.RESUME in choice.options,
                keyPlays = keyPlaysAt != null
            )
        } else {
            choice.options
        }
        val onChoose: (com.nuvio.tv.data.dvr.BeginOption) -> Unit = { option ->
                beginChoice = null
                val recording = choice.recording
                when (option) {
                    com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE -> choice.channel?.let { channel ->
                        scope.launch { onPlayChannel(viewModel.playable(channel)) }
                    }
                    com.nuvio.tv.data.dvr.BeginOption.RESUME -> recording?.let { playRecording(it, choice.resumeMs) }
                    com.nuvio.tv.data.dvr.BeginOption.KEY_PLAYS -> recording?.let { rec ->
                        keyPlaysAt?.let { com.nuvio.tv.ui.screens.player.LiveKeyPlaysHandoff.request(rec.id, it) }
                        playRecording(rec, null)
                    }
                    com.nuvio.tv.data.dvr.BeginOption.START_OVER -> when {
                        // The account's recording: in the live TV player, from its start (RCTV, owner,
                        // 22 Dec: always that player, never the movies').
                        recording != null -> playRecording(recording, null)
                        // The provider's catch-up: its channel, from the program's start (back and forth to live).
                        choice.channel != null -> scope.launch {
                            com.nuvio.tv.ui.screens.player.LiveDvrHandoff.set(choice.channel.id, choice.startMs)
                            onPlayChannel(viewModel.playable(choice.channel))
                        }
                        else -> Unit
                    }
                }
            }
        // RCTV (owner, 22 Dec 2026: never the plain panel, always the Guide's): a choice with no
        // program known shows its channel's (or recording's) name.
        val program = choice.program ?: com.nuvio.tv.domain.model.EpgProgram(
            channelId = choice.channel?.id.orEmpty(),
            title = choice.recording?.title ?: choice.channel?.name.orEmpty(),
            startMs = choice.startMs,
            endMs = choice.startMs
        )
        if (gameRecording != null) {
            // RCTV Key Plays (owner, 23 Dec 2026): the app's side panel with the game's card on top.
            val game = remember(gameRecording.id, choiceKeyPlays) {
                com.nuvio.tv.ui.screens.livetv.RecordedGameInfo.of(gameRecording, null, choiceKeyPlays)
            }
            com.nuvio.tv.ui.screens.livetv.RecordedGameChoicePanel(
                game = game,
                options = options,
                live = choiceLive,
                onChoose = onChoose,
                onDismiss = { beginChoice = null }
            )
        } else {
            com.nuvio.tv.ui.screens.livetv.ShowChoicePanel(
                channelName = choice.channel?.name ?: choice.recording?.channelName.orEmpty(),
                channelLogo = choice.channel?.logoUrl ?: choice.recording?.channelLogo,
                program = program,
                options = options,
                onChoose = onChoose,
                onDismiss = { beginChoice = null }
            )
        }
    }

    /**
     * A channel live, or (its show can be watched from its start: being recorded, or the provider's
     * catch-up keeps it) "Join live" / "Start from beginning" first.
     */
    fun playChannel(channel: LiveTvChannel, program: com.nuvio.tv.domain.model.EpgProgram?) {
        val now = System.currentTimeMillis()
        val airing = program != null && program.isAiringAt(now)
        val recording = if (airing) {
            dvr.playableRecordingFor(channel, program!!)?.takeIf { it.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING }
        } else {
            null
        }
        val catchUp = airing && channel.archiveDays > 0 && now - program!!.startMs >= BEGIN_CHOICE_MIN_MS
        // RCTV (owner: "Resume from last watch"): Watch Live, Resume from last watch (this profile
        // watched its recording), Start from beginning.
        val resumeMs = recording?.let { dvr.resumeMs(it) }
        when {
            recording != null -> beginChoice = BeginChoice(
                channel, program!!.startMs, recording,
                com.nuvio.tv.data.dvr.DvrResume.options(live = true, resume = resumeMs != null, startOver = true),
                resumeMs,
                program = program
            )
            catchUp -> beginChoice = BeginChoice(channel, program!!.startMs, null, LIVE_OR_START_OVER, program = program)
            else -> scope.launch { onPlayChannel(viewModel.playable(channel)) }
        }
    }

    fun playLive(card: LiveNowCard) {
        when (card) {
            is LiveNowCard.Game -> onOpenGame(card.event)
            is LiveNowCard.Channel -> playChannel(card.channel, card.program)
        }
    }

    // The banner, as Movies & TV's: each slide a picture with its name (a title's logo) and buttons.
    val liveLabel = stringResource(R.string.main_home_live)
    val heroSlides = remember(state.hero) { state.hero.filter { it.heroPicture() != null } }
    val heroItems = remember(heroSlides, liveLabel) { heroSlides.map { it.asHeroItem(liveLabel) } }
    fun slideOf(item: MetaPreview): HeroSlide? =
        if (item.id.startsWith(HERO_SLIDE_PREFIX)) heroSlides.firstOrNull { it.key == item.id.removePrefix(HERO_SLIDE_PREFIX) } else null
    val heroVisible = heroItems.isNotEmpty()

    val listState = rememberLazyListState()
    // RCTV (owner): Home opens at its top, on the banner, also when the banner comes in after the rows
    // (entering a profile: the page used to stay on the row it showed then, Continue Watching). Not
    // once a button was pressed on the page.
    val pressedOnPage = remember { mutableStateOf(false) }
    LaunchedEffect(heroVisible) {
        if (!heroVisible) return@LaunchedEffect
        repeat(12) {
            delay(150)
            if (pressedOnPage.value) return@LaunchedEffect
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                runCatching { listState.scrollToItem(0, 0) }
            }
            if (runCatching { firstFocus.requestFocus(); true }.getOrDefault(false)) {
                runCatching { listState.scrollToItem(0, 0) }
                return@LaunchedEffect
            }
        }
    }
    val density = LocalDensity.current
    val fadePx = remember(density) { with(density) { HERO_FADE_DISTANCE.toPx() } }
    val heroScrollFraction: () -> Float = remember(listState, fadePx) {
        {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / fadePx).coerceIn(0f, 1f)
        }
    }
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    // Like Movies & TV: the banner fills most of the screen and the first row peeks in at the bottom.
    val heroHeight = remember(screenHeight) { (screenHeight - 140.dp).coerceAtLeast(300.dp) }
    val titleArt = viewModel.titleArt

    // RCTV (owner): Back anywhere down the page goes all the way back up, onto the banner (the top
    // row when there's none); the next Back opens the menu (as Movies & TV does). Only while Home
    // has the focus: with the menu open, Back is the menu's.
    val contentHasFocus = remember { mutableStateOf(false) }
    val heroHasFocus = remember { mutableStateOf(false) }
    val columnFocus = remember { FocusRequester() }
    val pageScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    // RCTV (owner, as YouTube TV): moving down off the banner the Now Playing bar goes away; back up
    // on the banner, it's there again with the page whole under it.
    com.nuvio.tv.ui.components.NowPlayingBarFollowsBanner(
        listState = listState,
        bannerShown = heroVisible,
        pageHasFocus = contentHasFocus.value,
        bannerHasFocus = heroHasFocus.value
    )
    BackHandler(enabled = contentHasFocus.value && (if (heroVisible) !heroHasFocus.value else pageScrolled)) {
        scope.launch {
            runCatching { listState.scrollToItem(0, 0) }
            repeat(8) {
                withFrameNanos { }
                val target = if (heroVisible) firstFocus else columnFocus
                if (runCatching { target.requestFocus(); true }.getOrDefault(false)) {
                    runCatching { listState.scrollToItem(0, 0) }
                    return@launch
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(AppleTvColors.Background)) {
        CompositionLocalProvider(LocalTitleArtResolver provides titleArt) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(columnFocus)
                    .onFocusChanged { contentHasFocus.value = it.hasFocus }
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) pressedOnPage.value = true
                        false
                    },
                contentPadding = PaddingValues(top = if (heroVisible) 0.dp else AppleTvSpacing.SafeY, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                if (heroVisible) {
                    item(key = "hero") {
                        AppleHeroCarousel(
                            modifier = Modifier.onFocusChanged { heroHasFocus.value = it.hasFocus },
                            items = heroItems.asStable(),
                            heroHeight = heroHeight,
                            imageHeight = screenHeight,
                            scrollFraction = heroScrollFraction,
                            playFocusRequester = firstFocus,
                            onPlay = { item ->
                                when (val slide = slideOf(item)) {
                                    is HeroSlide.Live -> playLive(slide.card)
                                    is HeroSlide.Banner -> onBannerAction(slide.banner.action)
                                    else -> onPlayTitle(item)
                                }
                            },
                            onDetails = { item ->
                                when (val slide = slideOf(item)) {
                                    is HeroSlide.Live -> when (val card = slide.card) {
                                        is LiveNowCard.Game -> onOpenGame(card.event)
                                        is LiveNowCard.Channel -> onOpenChannelProfile(card.channel)
                                    }
                                    is HeroSlide.Banner -> onBannerAction(slide.banner.action)
                                    else -> onOpenTitle(item)
                                }
                            },
                            onToggleLibrary = { item -> if (slideOf(item) == null) onToggleLibrary(item) },
                            isInLibrary = { item ->
                                homeState.posterLibraryMembership[homeItemStatusKey(item.id, item.apiType)] == true
                            },
                            showLibraryButton = { item -> slideOf(item) == null },
                            onActiveItemChanged = { item -> if (slideOf(item) == null) onTitleShown(item) }
                        )
                    }
                }
                rowWithBanners(MainHomeRows.LIVE_NOW, state.banners, onBannerAction) {
                    if (state.liveNow.isNotEmpty()) {
                        item(key = "live_now") {
                            HomeRow(stringResource(R.string.main_home_live_now), state.liveNow, { it.key }) { card, modifier ->
                                LiveCard(card, modifier, onClick = { playLive(card) })
                            }
                        }
                    }
                }
                rowWithBanners(MainHomeRows.CONTINUE_WATCHING, state.banners, onBannerAction) {
                    if (continueWatchingRow.isNotEmpty()) {
                        item(key = "continue_watching") {
                            // Movies & TV's own row: the title's logo on its picture and the progress on it
                            // (RCTV: and the recordings this profile started).
                            ContinueWatchingSection(
                                items = continueWatchingRow,
                                title = stringResource(R.string.main_home_continue_watching),
                                onItemClick = onContinueCard,
                                onDetailsClick = onContinueCardDetails,
                                onStartFromBeginning = onContinueCardFromBeginning,
                                onRemoveItem = onRemoveContinueCard,
                                blurUnwatchedEpisodes = homeState.blurUnwatchedEpisodes,
                                useEpisodeThumbnails = homeState.useEpisodeThumbnailsInCw,
                                cardWidth = AppleLandscapeCardWidth,
                                imageHeight = AppleLandscapeCardHeight,
                                cardStyle = homeState.continueWatchingCardStyle,
                                cornerRadius = AppleTvRadius.Poster,
                                appleStyle = true
                            )
                        }
                    }
                }
                // RCTV Cloud DVR (owner): Recently Recorded: a show's newest recording plays at once, from
                // where this profile left it (the whole show is in the Library's DVR).
                rowWithBanners(MainHomeRows.RECENTLY_RECORDED, state.banners, onBannerAction) {
                    if (recentlyRecorded.isNotEmpty()) {
                        item(key = "recently_recorded") {
                            HomeRow(stringResource(R.string.main_home_recently_recorded), recentlyRecorded, { it.id }) { recording, modifier ->
                                RecordedTile(
                                    recording,
                                    modifier,
                                    onClick = {
                                        // RCTV (owner: "Resume from last watch"): watched, Resume from last
                                        // watch or Start from beginning; not watched, it plays from its start.
                                        val resumeMs = dvr.resumeMs(recording)
                                        if (resumeMs == null) {
                                            playRecording(recording, null)
                                        } else {
                                            beginChoice = BeginChoice(null, recording.startMs, recording, RESUME_OR_START_OVER, resumeMs, program = recordingProgram(recording))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                // RCTV (owner, the DVR as YouTube TV's): shows the IPTV provider recorded on the profile's
                // channels; one plays from its start on its channel (the timeline goes back and forth).
                rowWithBanners(MainHomeRows.CATCH_UP, state.banners, onBannerAction) {
                    if (state.catchUp.isNotEmpty()) {
                        item(key = "catch_up") {
                            HomeRow(stringResource(R.string.main_home_catch_up), state.catchUp, { it.key }) { card, modifier ->
                                CatchUpTile(
                                    card,
                                    modifier,
                                    onClick = {
                                        // Still on: Join live or Start from beginning (as YouTube TV); over: from its start.
                                        if (card.program.isAiringAt(System.currentTimeMillis())) {
                                            beginChoice = BeginChoice(
                                                card.channel, card.program.startMs, null, LIVE_OR_START_OVER,
                                                // The provider's catch-up program as a show for the panel.
                                                program = com.nuvio.tv.domain.model.EpgProgram(
                                                    channelId = card.channel.epgChannelId ?: card.channel.id,
                                                    title = card.program.title,
                                                    description = card.program.description,
                                                    startMs = card.program.startMs,
                                                    endMs = card.program.endMs
                                                )
                                            )
                                        } else {
                                            scope.launch {
                                                com.nuvio.tv.ui.screens.player.LiveDvrHandoff.set(card.channel.id, card.program.startMs)
                                                onPlayChannel(viewModel.playable(card.channel))
                                            }
                                        }
                                    },
                                    onLongClick = { onOpenChannelProfile(card.channel) }
                                )
                            }
                        }
                    }
                }
                titlesRow(MainHomeRows.RECOMMENDED, R.string.main_home_recommended, state.recommended, state.banners, onOpenTitle, onBannerAction)
                rowWithBanners(MainHomeRows.CATEGORIES, state.banners, onBannerAction) {
                    item(key = "categories") {
                        val categories = MainHomeCategory.entries.filter { state.withLiveTv || (it != MainHomeCategory.LIVE_TV && it != MainHomeCategory.NEWS) }
                        HomeRow(stringResource(R.string.main_home_categories), categories, { it.name }) { category, modifier ->
                            CategoryTile(category, modifier, onClick = { onCategory(category) })
                        }
                    }
                }
                titlesRow(MainHomeRows.TRENDING, R.string.main_home_trending, state.trending, state.banners, onOpenTitle, onBannerAction)
                titlesRow(MainHomeRows.RECENTLY_ADDED, R.string.main_home_recently_added, state.recentlyAdded, state.banners, onOpenTitle, onBannerAction)
                // RCTV (owner, like YouTube TV's Home): a row per Guide category with its channels live now,
                // in the Guide's order (Entertainment, Movies & Events, News & Information, Family & Kids,
                // Latino, Sports, Premium).
                state.liveCategories.forEach { row ->
                    item(key = "live_${row.category.name}") {
                        HomeRow(
                            stringResource(R.string.main_home_live_category, stringResource(row.category.labelRes)),
                            row.cards,
                            { "live_${row.category.name}_${it.channel.id}" }
                        ) { card, modifier ->
                            LiveCard(
                                card,
                                modifier,
                                onClick = { playChannel(card.channel, card.program) },
                                onLongClick = { onOpenChannelProfile(card.channel) },
                                channelLogo = true
                            )
                        }
                    }
                }
                rowWithBanners(MainHomeRows.FAVORITE_NETWORKS, state.banners, onBannerAction) {
                    if (state.favoriteNetworks.isNotEmpty()) {
                        item(key = "favorite_networks") {
                            HomeRow(stringResource(R.string.main_home_favorite_networks), state.favoriteNetworks, { "fav_${it.channel.id}" }) { card, modifier ->
                                NetworkTile(
                                    card,
                                    modifier,
                                    onClick = { playChannel(card.channel, card.program) },
                                    onLongClick = { onOpenChannelProfile(card.channel) }
                                )
                            }
                        }
                    }
                }
                titlesRow(MainHomeRows.POPULAR, R.string.main_home_popular, state.popular, state.banners, onOpenTitle, onBannerAction)
                state.featuredCollection?.let { collection ->
                    rowWithBanners(MainHomeRows.FEATURED_COLLECTION, state.banners, onBannerAction) {
                        item(key = "featured_collection") {
                            val items = remember(collection) { collection.items.take(ROW_SIZE).map { it.asTitle() } }
                            HomeRow(collection.name.ifBlank { stringResource(R.string.main_home_featured) }, items, { "fc_${it.id}" }) { item, modifier ->
                                AppleLandscapeCard(item = item, onClick = { onOpenCollection(collection.id) }, modifier = modifier)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The banner slide's picture (a game without one isn't a slide: the banner is its picture). */
private fun HeroSlide.heroPicture(): String? = when (this) {
    is HeroSlide.Title -> item.background ?: item.landscapePoster
    is HeroSlide.Live -> (card as? LiveNowCard.Channel)?.program?.imageUrl
    is HeroSlide.Banner -> banner.imageUrl
}?.takeIf { it.isNotBlank() }

/** A slide as the banner shows it: a title as it is; a live channel or a website banner as one. */
private fun HeroSlide.asHeroItem(liveLabel: String): MetaPreview = when (this) {
    is HeroSlide.Title -> item
    is HeroSlide.Live -> {
        val channel = (card as LiveNowCard.Channel)
        val program = channel.program
        MetaPreview(
            id = HERO_SLIDE_PREFIX + key,
            type = ContentType.TV,
            // RCTV (owner, 1 Jan 2027): a game by its two teams.
            name = com.nuvio.tv.ui.screens.sports.GuideGameNames.known(program) ?: program?.title ?: channel.channel.name,
            poster = null,
            posterShape = PosterShape.LANDSCAPE,
            background = heroPicture(),
            logo = null,
            description = program?.description?.takeIf { it.isNotBlank() } ?: timeRange(program?.startMs, program?.endMs),
            releaseInfo = null,
            imdbRating = null,
            genres = listOf(channel.channel.name),
            ageRating = liveLabel
        )
    }
    is HeroSlide.Banner -> MetaPreview(
        id = HERO_SLIDE_PREFIX + key,
        type = ContentType.UNKNOWN,
        rawType = "",
        name = banner.title,
        poster = null,
        posterShape = PosterShape.LANDSCAPE,
        background = heroPicture(),
        logo = null,
        description = banner.subtitle,
        releaseInfo = null,
        imdbRating = null,
        genres = emptyList()
    )
}

/** A Featured Collection title as a card finds its title art (TMDB's id). */
private fun com.nuvio.tv.core.rctvcontrol.RctvCollectionItem.asTitle(): MetaPreview = MetaPreview(
    id = "tmdb:$tmdbId",
    type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
    name = title,
    poster = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
    posterShape = PosterShape.LANDSCAPE,
    background = backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" },
    logo = null,
    description = null,
    releaseInfo = year?.toString(),
    imdbRating = null,
    genres = emptyList()
)

// ------------------------------------------------------------------------------- Rows

/** A row's items, then the website's banners that go after it. */
private fun LazyListScope.rowWithBanners(
    rowId: String,
    banners: Map<String, List<RctvBanner>>,
    onBannerAction: (RctvBannerAction) -> Unit,
    row: LazyListScope.() -> Unit
) {
    row()
    banners[rowId].orEmpty().forEach { banner ->
        item(key = "banner_${banner.id}") {
            val requester = remember { FocusRequester() }
            RctvHomeBanner(
                banner = banner,
                focusRequester = requester,
                requestFocus = false,
                onClick = { onBannerAction(banner.action) },
                onFocused = {}
            )
        }
    }
}

private fun LazyListScope.titlesRow(
    rowId: String,
    @StringRes title: Int,
    items: List<MetaPreview>,
    banners: Map<String, List<RctvBanner>>,
    onOpenTitle: (MetaPreview) -> Unit,
    onBannerAction: (RctvBannerAction) -> Unit
) = rowWithBanners(rowId, banners, onBannerAction) {
    if (items.isNotEmpty()) {
        item(key = rowId) {
            HomeRow(stringResource(title), items, { "${rowId}_${it.id}" }) { meta, modifier ->
                // Movies & TV's card: the title's name on its picture (TMDB's title art).
                AppleLandscapeCard(item = meta, onClick = { onOpenTitle(meta) }, modifier = modifier)
            }
        }
    }
}

/** A row as Movies & TV's: its name, then its cards from the page's edge. */
@Composable
private fun <T> HomeRow(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    content: @Composable (T, Modifier) -> Unit
) {
    Column {
        AppleRowTitle(text = title, bottomGap = 0.dp)
        LazyRow(
            // Room above and below for a card growing on focus.
            contentPadding = PaddingValues(horizontal = AppleTvContentStart, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(AppleTvCardSpacing)
        ) {
            items(items, key = key) { item -> content(item, Modifier) }
        }
    }
}

// ------------------------------------------------------------------------------- Cards

/** A card as Movies & TV's: no outline at rest; it grows, lifts and gets the white ring on focus. */
@Composable
private fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(AppleTvRadius.Poster)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppleTvColors.Surface2,
            focusedContainerColor = AppleTvColors.Surface2,
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = tileSurfaceBorder(shape),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = AppleTvFocusScale),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = AppleTvFocusGlow),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(shape), content = content)
    }
}

/** A live card: the size of Movies & TV's wide cards. */
private val LiveWidth: Dp = AppleLandscapeCardWidth
private val LiveHeight: Dp = AppleLandscapeCardHeight

/** RCTV redesign: also Search's Popular Searches row (the same card as Home's). */
@Composable
internal fun LiveCard(
    card: LiveNowCard,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    /** RCTV: the channel's logo in the corner when the card shows the program's picture. */
    channelLogo: Boolean = false
) {
    // RCTV: the Master's Schedules Direct picture; any other account's, TMDB's (else the guide's).
    val picture = com.nuvio.tv.ui.components.rememberProgramPicture((card as? LiveNowCard.Channel)?.program)
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier.width(LiveWidth).height(LiveHeight)) {
        when (card) {
            is LiveNowCard.Game -> GameArt(card.event, Modifier.fillMaxSize())
            is LiveNowCard.Channel -> {
                val art = picture
                if (art != null) {
                    AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    AsyncImage(
                        model = card.channel.logoUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.5f).height(48.dp).padding(bottom = 18.dp)
                    )
                }
            }
        }
        BottomShade()
        // RCTV Cloud DVR (owner: "salga en todos lados que se está grabando"): "● REC" by LIVE.
        val dvrRecording = when (card) {
            is LiveNowCard.Game -> com.nuvio.tv.ui.components.rememberGameRecording(card.event)
            is LiveNowCard.Channel -> com.nuvio.tv.ui.components.rememberProgramRecording(card.channel, card.program)
        }
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dvrRecording != null) com.nuvio.tv.ui.components.DvrMark(dvrRecording, fontSize = 11.sp, horizontalPadding = 6.dp)
            LiveBadge(false)
        }
        if (channelLogo && card is LiveNowCard.Channel && picture != null) {
            AsyncImage(
                model = card.channel.logoUrl,
                contentDescription = card.channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).width(48.dp).height(24.dp)
            )
        }
        // RCTV (owner, 1 Jan 2027): a game by its two teams, whatever its channel's guide calls it.
        val channelGame = (card as? LiveNowCard.Channel)?.let { com.nuvio.tv.ui.screens.sports.rememberGameName(it.program, it.channel) }
        val (title, line) = when (card) {
            is LiveNowCard.Game -> com.nuvio.tv.domain.model.GameTitle.of(card.event) to (card.event.leagueName ?: "")
            is LiveNowCard.Channel -> (channelGame ?: card.program?.title ?: card.channel.name) to timeRange(card.program?.startMs, card.program?.endMs)
        }
        val isGame = card is LiveNowCard.Game || channelGame != null
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
            Text(title, color = Color.White, style = AppleTvType.Caption1, fontWeight = FontWeight.SemiBold, maxLines = if (isGame) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotBlank()) Text(line, color = Dim, style = AppleTvType.Caption2, maxLines = 1)
            val program = (card as? LiveNowCard.Channel)?.program
            if (program != null) {
                Spacer(Modifier.height(4.dp))
                val now = System.currentTimeMillis()
                val fraction = ((now - program.startMs).toFloat() / (program.endMs - program.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                ProgressLine(fraction)
            }
        }
    }
}

/**
 * RCTV (owner, the DVR): a recorded show: its picture (else its channel's logo), the catch-up mark
 * and its length where LIVE goes on a live card, its name, its channel and when it aired.
 */
@Composable
private fun CatchUpTile(card: CatchUpCard, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    // RCTV: the Master's Schedules Direct picture (its guide's); any other account's, TMDB's (else the guide's).
    val picture = com.nuvio.tv.ui.components.rememberProgramPicture(
        com.nuvio.tv.domain.model.EpgProgram(
            channelId = card.channel.id,
            title = card.program.title,
            startMs = card.program.startMs,
            endMs = card.program.endMs,
            imageUrl = card.art
        )
    )
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier.width(LiveWidth).height(LiveHeight)) {
        if (picture != null) {
            AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            AsyncImage(
                model = card.channel.logoUrl,
                contentDescription = card.channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).width(48.dp).height(24.dp)
            )
        } else {
            AsyncImage(
                model = card.channel.logoUrl,
                contentDescription = card.channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.5f).height(48.dp).padding(bottom = 18.dp)
            )
        }
        BottomShade()
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(Color(0xCC000000), RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.History, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text("${card.program.durationMinutes} min", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        // RCTV (owner, 1 Jan 2027): a game by its two teams.
        val game = com.nuvio.tv.ui.screens.sports.rememberGameName(card.program, card.channel)
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
            Text(
                game ?: com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(card.program.title),
                color = Color.White,
                style = AppleTvType.Caption1,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (game != null) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${card.channel.name} · ${airedLabel(card.program.startMs)}",
                color = Dim,
                style = AppleTvType.Caption2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** RCTV Cloud DVR: how many recordings Recently Recorded shows (one per show). */
private const val RECENTLY_RECORDED_MAX = 20

/** RCTV Cloud DVR: a recording on Home: its picture (else its channel's logo), "Recorded", its name and when it aired. */
@Composable
private fun RecordedTile(recording: com.nuvio.tv.data.dvr.DvrRecording, modifier: Modifier, onClick: () -> Unit) {
    // RCTV (owner, 17 Dec: "coje los backdrops de Schedules Direct"): as the DVR, the recording's own
    // picture first (on the Master: Schedules Direct's, with the show's title), else TMDB's.
    val picture = com.nuvio.tv.ui.screens.library.rememberDvrPicture(recording)
    FocusCard(onClick = onClick, onLongClick = onClick, modifier = modifier.width(LiveWidth).height(LiveHeight)) {
        val art = picture
        if (art != null) {
            AsyncImage(
                model = art,
                onError = { com.nuvio.tv.ui.screens.library.DvrPictureFailures.failed(art) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (recording.channelLogo != null) {
                AsyncImage(
                    model = recording.channelLogo,
                    contentDescription = recording.channelName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp).width(48.dp).height(24.dp)
                )
            }
        } else if (recording.channelLogo != null) {
            AsyncImage(
                model = recording.channelLogo,
                contentDescription = recording.channelName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.5f).height(48.dp).padding(bottom = 18.dp)
            )
        }
        BottomShade()
        Text(
            stringResource(R.string.dvr_badge_recorded),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(Color(0xCC000000), RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
        val game = com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recording)
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
            Text(
                game ?: recording.ruleTitle.takeIf { it.isNotBlank() && recording.ruleId != null } ?: recording.title,
                color = Color.White,
                style = AppleTvType.Caption1,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (game != null) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOf(recording.channelName, airedLabel(recording.startMs)).filter { it.isNotBlank() }.joinToString(" · "),
                color = Dim,
                style = AppleTvType.Caption2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** "Today, 9:00 PM", "Yesterday, 9:00 PM" or "Nov 15, 9:00 PM". */
@Composable
private fun airedLabel(startMs: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(startMs))
    return when (day) {
        today -> stringResource(R.string.livetv_details_today, time)
        today.minusDays(1) -> stringResource(R.string.player_live_catch_up_yesterday, time)
        else -> java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(Date(startMs)) + ", " + time
    }
}

/** RCTV (owner): Browse by Category's tiles, small (a five-column card) with a small icon. */
@Composable
private fun CategoryTile(category: MainHomeCategory, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = modifier.width(CategoryWidth).height(CategoryHeight)) {
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(category.color, category.color.copy(alpha = 0.75f)))))
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(category.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(category.label), color = Color.White, style = AppleTvType.Caption1, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

private val CategoryWidth: Dp = AppleTvSpacing.Col5
private val CategoryHeight: Dp = AppleTvSpacing.Col5 * (9f / 16f)

@Composable
private fun NetworkTile(card: LiveNowCard.Channel, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    // RCTV Cloud DVR (owner): "● REC" when its show is being recorded.
    val dvrRecording = com.nuvio.tv.ui.components.rememberProgramRecording(card.channel, card.program)
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier.width(LiveWidth).height(LiveHeight)) {
        if (dvrRecording != null) {
            com.nuvio.tv.ui.components.DvrMark(
                dvrRecording,
                fontSize = 11.sp,
                horizontalPadding = 6.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
        }
        AsyncImage(
            model = card.channel.logoUrl,
            contentDescription = card.channel.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).fillMaxWidth(0.55f).height(44.dp)
        )
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
            val game = com.nuvio.tv.ui.screens.sports.rememberGameName(card.program, card.channel)
            Text(game ?: card.program?.title ?: card.channel.name, color = Color.White, style = AppleTvType.Caption1, fontWeight = FontWeight.SemiBold, maxLines = if (game != null) 2 else 1, overflow = TextOverflow.Ellipsis)
            card.program?.let { program ->
                val now = System.currentTimeMillis()
                Spacer(Modifier.height(4.dp))
                ProgressLine(((now - program.startMs).toFloat() / (program.endMs - program.startMs).coerceAtLeast(1)).coerceIn(0f, 1f))
            }
        }
    }
}

/** A game with no picture: its two teams' logos on the league's dark. */
@Composable
private fun GameArt(event: SportsEvent, modifier: Modifier) {
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(Color(0xFF0E2A5C), Color(0xFF0A1530), Color(0xFF3A0E1E)))),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 22.dp)) {
            AsyncImage(model = event.awayTeamBadgeUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(42.dp))
            Text("vs", color = Dim, fontSize = 13.sp)
            AsyncImage(model = event.homeTeamBadgeUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(42.dp))
        }
    }
}

@Composable
private fun BoxScope.BottomShade() {
    Box(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.65f)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
    )
}

@Composable
private fun LiveBadge(big: Boolean) {
    Row(
        modifier = Modifier.background(LiveRed, RoundedCornerShape(6.dp)).padding(horizontal = if (big) 10.dp else 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (big) {
            Icon(Icons.Default.LiveTv, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(stringResource(R.string.main_home_live), color = Color.White, fontSize = if (big) 15.sp else 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProgressLine(fraction: Float) {
    Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(Color(0x55FFFFFF), RoundedCornerShape(2.dp))) {
        Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().background(LiveRed, RoundedCornerShape(2.dp)))
    }
}

private fun timeRange(start: Long?, end: Long?): String {
    if (start == null || end == null) return ""
    val format = DateFormat.getTimeInstance(DateFormat.SHORT)
    return "${format.format(Date(start))} – ${format.format(Date(end))}"
}

internal fun contentIdOf(item: ContinueWatchingItem): String = when (item) {
    is ContinueWatchingItem.InProgress -> item.progress.contentId
    is ContinueWatchingItem.NextUp -> item.info.contentId
}

private fun isSeriesOf(item: ContinueWatchingItem): Boolean = when (item) {
    is ContinueWatchingItem.InProgress -> item.progress.contentType.equals("series", ignoreCase = true)
    is ContinueWatchingItem.NextUp -> true
}

/** The longest "Creating Your Experience" waits for this Home's rows. */
private const val HOME_READY_MAX_MS = 20_000L

/** At most this many cards in a row (as the other rows). */
private const val ROW_SIZE = 20

/** RCTV (owner, 17 Dec): a recording as a show for the Guide's details panel (its name, times and picture). */
private fun recordingProgram(recording: com.nuvio.tv.data.dvr.DvrRecording): com.nuvio.tv.domain.model.EpgProgram =
    com.nuvio.tv.domain.model.EpgProgram(
        channelId = recording.channelName,
        title = com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recording)
            ?: recording.ruleTitle.takeIf { it.isNotBlank() && recording.ruleId != null } ?: recording.title,
        startMs = recording.startMs,
        endMs = recording.endMs,
        subtitle = recording.subtitle.takeIf { it.isNotBlank() },
        imageUrl = recording.imageUrl ?: recording.ruleImage
    )

/** RCTV: what Home's "How would you like to begin watching?" panel is for. */
private data class BeginChoice(
    /** Its channel (Watch Live); none for a recording that's over. */
    val channel: LiveTvChannel?,
    /** The program's start (its catch-up from there, when there's no recording). */
    val startMs: Long,
    /** The account's recording of it (else the provider's catch-up). */
    val recording: com.nuvio.tv.data.dvr.DvrRecording?,
    /** RCTV (owner: "Resume from last watch"): the choices, in order. */
    val options: List<com.nuvio.tv.data.dvr.BeginOption>,
    /** Where this profile left the recording (ms into it), when it watched it. */
    val resumeMs: Long? = null,
    /** RCTV (owner, 17 Dec): the show, for the Guide's details panel (its picture, name and times). */
    val program: com.nuvio.tv.domain.model.EpgProgram? = null
)

private val LIVE_OR_START_OVER = listOf(
    com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE,
    com.nuvio.tv.data.dvr.BeginOption.START_OVER
)

private val RESUME_OR_START_OVER = listOf(
    com.nuvio.tv.data.dvr.BeginOption.RESUME,
    com.nuvio.tv.data.dvr.BeginOption.START_OVER
)

/** A program that started less than this ago just plays live (nothing to go back to yet). */
private const val BEGIN_CHOICE_MIN_MS = 60_000L
