package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.ui.components.LocalPlaybackAvailability
import android.widget.Toast

import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.NuvioMotion

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.nuvio.tv.ui.util.localizedGenreLabel
import com.nuvio.tv.ui.util.recompositionHighlighter
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clip
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.DetailImdbRatingsVisibility
import com.nuvio.tv.domain.model.EpisodeOptionsOverlayStyle
import com.nuvio.tv.domain.model.HomeImdbRatingsVisibility
import com.nuvio.tv.domain.model.LibraryListTab
import com.nuvio.tv.domain.model.localizedMembershipTitle
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.MetaTrailer
import com.nuvio.tv.core.smartscraper.AutoStreamEdition
import com.nuvio.tv.core.smartscraper.ReleaseEdition
import com.nuvio.tv.domain.model.resolveContentLanguage
import com.nuvio.tv.domain.model.MDBListRatings
import com.nuvio.tv.domain.model.NextToWatch
import com.nuvio.tv.domain.model.TraktCommentReview
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.components.ErrorState
import com.nuvio.tv.ui.components.MetaDetailsSkeleton
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.components.PlayManualOverrideDialog
import com.nuvio.tv.ui.components.SynopsisOverlay
import com.nuvio.tv.ui.components.TrailerPlayer
import com.nuvio.tv.ui.components.posteroptions.TrackingRemovalConfirmationDialog
import com.nuvio.tv.core.tracking.LOCAL_LIBRARY_LIST_KEY
import com.nuvio.tv.core.tracking.supportsMembershipFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

private enum class RestoreTarget {
    HERO,
    EPISODE,
    CAST_MEMBER,
    MORE_LIKE_THIS,
    TRAILER,
    COLLECTION,
    COMPANY_OR_NETWORK
}

/**
 * The tabs under the hero, as on Disney+: Episodes (a series' seasons and episodes), Suggested
 * (titles like this one), Extras (its YouTube videos, then its collection), Details (creators and
 * cast, then the production companies and networks). Series can also have Ratings (episode ratings).
 */
private enum class PeopleSectionTab {
    EPISODES,
    SUGGESTED,
    /** RCTV redesign (owner, 26 Dec 2026): Cast & Crew, its own tab (creators and cast, as before). */
    CAST,
    EXTRAS,
    DETAILS,
    RATINGS
}

/** The tab that holds what focus goes back to after returning from another page. */
private fun restoreTabFor(target: RestoreTarget?): PeopleSectionTab? = when (target) {
    RestoreTarget.EPISODE -> PeopleSectionTab.EPISODES
    RestoreTarget.MORE_LIKE_THIS -> PeopleSectionTab.SUGGESTED
    RestoreTarget.COLLECTION, RestoreTarget.TRAILER -> PeopleSectionTab.EXTRAS
    RestoreTarget.CAST_MEMBER -> PeopleSectionTab.CAST
    RestoreTarget.COMPANY_OR_NETWORK -> PeopleSectionTab.DETAILS
    else -> null
}

private data class PeopleTabItem(
    val tab: PeopleSectionTab,
    val label: String,
    val focusRequester: FocusRequester
)

private data class DetailReturnEpisodeFocusRequest(
    val season: Int?,
    val episode: Int?,
    /** Open on this very episode (one from the library), not on the next one to watch. */
    val exact: Boolean = false
)

private fun resolveDetailReturnEpisodeFocusTarget(
    meta: Meta,
    request: DetailReturnEpisodeFocusRequest?
): Video? {
    val requestedSeason = request?.season ?: return null
    val requestedEpisode = request.episode ?: return null

    val orderedEpisodes = meta.videos
        .filter { it.season != null && it.episode != null }
        .sortedWith(compareBy({ it.season }, { it.episode }))
    if (orderedEpisodes.isEmpty()) return null

    val matchedIndex = orderedEpisodes.indexOfFirst {
        it.season == requestedSeason && it.episode == requestedEpisode
    }
    if (matchedIndex < 0) return null

    return orderedEpisodes[matchedIndex]
}

internal fun resolveVisibleEpisodeRestoreId(
    requestedId: String?,
    episodesForSeason: List<Video>,
    nextVideoId: String?
): String? {
    requestedId?.let { id ->
        if (episodesForSeason.any { it.id == id }) return id
    }
    nextVideoId?.let { id ->
        if (episodesForSeason.any { it.id == id }) return id
    }
    return episodesForSeason.firstOrNull()?.id
}

internal fun resolveReturnFocusSeason(
    playedSeason: Int?,
    selectedSeason: Int,
    nextSeason: Int?,
    availableSeasons: Collection<Int>
): Int? {
    val next = nextSeason?.takeIf { it in availableSeasons }
    val played = playedSeason?.takeIf { it in availableSeasons }
    val selected = selectedSeason.takeIf { it in availableSeasons }
    return when {
        next != null && played != null && next > played -> next
        selected != null && played != null && selected > played -> selected
        next != null -> next
        else -> played ?: selected
    }
}

internal fun isLastEpisodeOfSeason(
    allVideos: List<Video>,
    season: Int?,
    episode: Int?
): Boolean {
    if (season == null || episode == null) return false
    val lastEpisode = allVideos
        .filter { it.season == season }
        .mapNotNull { it.episode }
        .maxOrNull() ?: return false
    return episode >= lastEpisode
}

internal fun hasLaterAvailableSeason(
    playedSeason: Int?,
    availableSeasons: Collection<Int>
): Boolean = playedSeason != null && availableSeasons.any { it > playedSeason }

internal fun shouldWaitForReturnFocusSeasonAdvance(
    playedSeason: Int?,
    playedEpisode: Int?,
    nextSeason: Int?,
    allVideos: List<Video>,
    availableSeasons: Collection<Int>
): Boolean {
    if (!isLastEpisodeOfSeason(allVideos, playedSeason, playedEpisode)) return false
    if (!hasLaterAvailableSeason(playedSeason, availableSeasons)) return false
    return nextSeason == null || (playedSeason != null && nextSeason <= playedSeason)
}

internal sealed class ReturnFocusStep {
    data object WaitForSeasonAdvance : ReturnFocusStep()
    data class SelectSeason(val season: Int) : ReturnFocusStep()
    data class RestoreEpisode(val episodeId: String, val consumeRequest: Boolean) : ReturnFocusStep()
    data object Idle : ReturnFocusStep()
}

internal fun resolveReturnFocusStep(
    playedSeason: Int?,
    playedEpisode: Int?,
    selectedSeason: Int,
    nextSeason: Int?,
    availableSeasons: Collection<Int>,
    allVideos: List<Video>,
    requestedEpisodeId: String?,
    episodesForSeason: List<Video>,
    nextVideoId: String?,
    alreadyRestoredId: String?,
    hasWaitedForSeasonAdvance: Boolean
): ReturnFocusStep {
    val waitingForAdvance = shouldWaitForReturnFocusSeasonAdvance(
        playedSeason = playedSeason,
        playedEpisode = playedEpisode,
        nextSeason = nextSeason,
        allVideos = allVideos,
        availableSeasons = availableSeasons
    )
    if (waitingForAdvance && !hasWaitedForSeasonAdvance) {
        return ReturnFocusStep.WaitForSeasonAdvance
    }

    val seasonToShow = resolveReturnFocusSeason(
        playedSeason = playedSeason,
        selectedSeason = selectedSeason,
        nextSeason = nextSeason,
        availableSeasons = availableSeasons
    )
    if (seasonToShow != null && seasonToShow != selectedSeason) {
        return ReturnFocusStep.SelectSeason(seasonToShow)
    }

    val restoreEpisodeId = resolveVisibleEpisodeRestoreId(
        requestedId = requestedEpisodeId,
        episodesForSeason = episodesForSeason,
        nextVideoId = nextVideoId
    ) ?: return ReturnFocusStep.Idle

    if (restoreEpisodeId == alreadyRestoredId) {
        return ReturnFocusStep.Idle
    }

    return ReturnFocusStep.RestoreEpisode(
        episodeId = restoreEpisodeId,
        consumeRequest = !waitingForAdvance
    )
}

private const val RETURN_FOCUS_SEASON_ADVANCE_WAIT_MS = 400L

private fun resolveHeroPlaybackVideo(
    meta: Meta,
    nextToWatch: NextToWatch?,
    episodesForSeason: List<Video>
): Video? {
    if (meta.type != ContentType.SERIES && meta.videos.isEmpty()) return null

    val byId = nextToWatch?.nextVideoId?.let { id ->
        meta.videos.firstOrNull { it.id == id }
    }
    val bySeasonEpisode = if (
        byId == null &&
        nextToWatch?.nextSeason != null &&
        nextToWatch.nextEpisode != null
    ) {
        meta.videos.firstOrNull {
            it.season == nextToWatch.nextSeason && it.episode == nextToWatch.nextEpisode
        }
    } else {
        null
    }
    val defaultVideoId = meta.behaviorHints?.defaultVideoId
    val defaultVideo = meta.videos.firstOrNull {
        it.id == defaultVideoId && it.available != false
    }

    return byId ?: bySeasonEpisode ?: defaultVideo ?: episodesForSeason.firstOrNull()
}

private const val USER_INTERACTION_DISPATCH_DEBOUNCE_MS = 120L


private fun formatDetailYearRange(releaseInfo: String?): String? {
    if (releaseInfo.isNullOrBlank()) return null
    return releaseInfo.trim()
}

private fun applyDither(bmp: android.graphics.Bitmap) {
    val pixels = IntArray(bmp.width * bmp.height)
    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    val rng = java.util.Random(0)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = (p ushr 24) and 0xFF
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        val noise = rng.nextInt(3) - 1
        pixels[i] = ((a shl 24) or
            ((r + noise).coerceIn(0, 255) shl 16) or
            ((g + noise).coerceIn(0, 255) shl 8) or
            (b + noise).coerceIn(0, 255))
    }
    bmp.setPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MetaDetailsScreen(
    viewModel: MetaDetailsViewModel = hiltViewModel(),
    returnFocusSeason: Int? = null,
    returnFocusEpisode: Int? = null,
    /** [returnFocusSeason]/[returnFocusEpisode] is an episode to open on exactly (from the library). */
    returnFocusExact: Boolean = false,
    heroRestoreToken: Int = 0,
    heroBackdropUrl: String? = null,
    playOnLoad: Boolean = false,
    playOnLoadManually: Boolean = false,
    onBackPress: () -> Unit,
    onReturnFocusConsumed: () -> Unit = {},
    onNavigateToCastDetail: (personId: Int, personName: String, preferCrew: Boolean) -> Unit = { _, _, _ -> },
    onNavigateToTmdbEntityBrowse: (entityKind: String, entityId: Int, entityName: String, sourceType: String) -> Unit = { _, _, _, _ -> },
    onNavigateToDetail: (itemId: String, itemType: String, addonBaseUrl: String?) -> Unit = { _, _, _ -> },
    onPlayClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        season: Int?,
        episode: Int?,
        episodeName: String?,
        genres: String?,
        year: String?,
        runtime: Int?,
        contentLanguage: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onPlayManuallyClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        season: Int?,
        episode: Int?,
        episodeName: String?,
        genres: String?,
        year: String?,
        runtime: Int?,
        contentLanguage: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onPlayStartFromBeginningClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        season: Int?,
        episode: Int?,
        episodeName: String?,
        genres: String?,
        year: String?,
        runtime: Int?,
        contentLanguage: String?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    // RCTV: a movie's other version (Extended, Director's Cut) from its Extras; [edition] is its key.
    onPlayEditionClick: (
        videoId: String,
        contentType: String,
        contentId: String,
        title: String,
        poster: String?,
        backdrop: String?,
        logo: String?,
        genres: String?,
        year: String?,
        contentLanguage: String?,
        edition: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val playbackAvailability = LocalPlaybackAvailability.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val posterCardCornerRadiusDp by viewModel.posterCardCornerRadiusDp.collectAsStateWithLifecycle()
    val effectiveAutoplayEnabled by viewModel.effectiveAutoplayEnabled.collectAsStateWithLifecycle(
        initialValue = false
    )
    val selectedComment = uiState.selectedComment
    var commentOverlayDirection by remember { mutableIntStateOf(0) }
    var restorePlayFocusAfterTrailerBackToken by rememberSaveable { mutableIntStateOf(0) }
    var restoreSharedTrailerFocusToken by rememberSaveable { mutableIntStateOf(0) }
    var isTrailerPaused by remember { mutableStateOf(false) }
    val playOnLoadConsumed = rememberSaveable { mutableStateOf(false) }
    val playOnLoadHandoffDispatched = rememberSaveable { mutableStateOf(false) }
    val playOnLoadReturnObserved = rememberSaveable { mutableStateOf(false) }
    val suppressInitialPlayOnLoadContent = playOnLoad && !playOnLoadReturnObserved.value
    val playOnLoadReturnContentReady = !uiState.isLoading && uiState.meta != null
    var playOnLoadReturnRevealRequested by remember(playOnLoad) { mutableStateOf(!playOnLoad) }
    var playOnLoadReturnContentRevealed by remember(playOnLoad) { mutableStateOf(!playOnLoad) }

    LaunchedEffect(playOnLoad, playOnLoadReturnObserved.value, playOnLoadReturnContentReady) {
        if (!playOnLoad || (playOnLoadReturnObserved.value && playOnLoadReturnContentReady)) {
            playOnLoadReturnRevealRequested = true
        }
    }
    val playOnLoadReturnContentAlpha by animateFloatAsState(
        targetValue = if (playOnLoadReturnRevealRequested) 1f else 0f,
        animationSpec = NuvioMotion.mediumTween(),
        label = "playOnLoadReturnContentAlpha",
        finishedListener = { playOnLoadReturnContentRevealed = it == 1f }
    )

    BackHandler {
        if (selectedComment != null) {
            commentOverlayDirection = 0
            viewModel.onEvent(MetaDetailsEvent.OnDismissCommentOverlay)
        } else if (uiState.isSharedTrailerOverlayVisible) {
            restoreSharedTrailerFocusToken += 1
            viewModel.onEvent(MetaDetailsEvent.OnDismissSharedTrailer)
        } else if (uiState.isTrailerPlaying) {
            restorePlayFocusAfterTrailerBackToken += 1
            isTrailerPaused = false
            viewModel.onEvent(MetaDetailsEvent.OnTrailerEnded)
        } else {
            onBackPress()
        }
    }

    val currentIsTrailerPlaying by rememberUpdatedState(uiState.isTrailerPlaying)
    val currentShowTrailerControls by rememberUpdatedState(uiState.showTrailerControls)
    var trailerSeekOverlayVisible by remember { mutableStateOf(false) }
    val trailerSeekOverlayState = remember { TrailerSeekOverlayState() }
    var trailerSeekToken by remember { mutableIntStateOf(0) }
    var trailerSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var lastUserInteractionDispatchMs by remember { mutableLongStateOf(0L) }
    val onTrailerProgressChanged = remember(trailerSeekOverlayState) {
        { position: Long, duration: Long ->
            trailerSeekOverlayState.positionMs = position
            trailerSeekOverlayState.durationMs = duration
        }
    }

    LaunchedEffect(uiState.userMessage) {
        if (uiState.userMessage != null) {
            delay(2500)
            viewModel.onEvent(MetaDetailsEvent.OnClearMessage)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        if (
            playOnLoad &&
            playOnLoadHandoffDispatched.value &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            playOnLoadReturnObserved.value = true
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onEvent(MetaDetailsEvent.OnLifecyclePause)
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (playOnLoad && playOnLoadHandoffDispatched.value) {
                        playOnLoadReturnObserved.value = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (currentIsTrailerPlaying) {
                    if (currentShowTrailerControls) {
                        if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) {
                            return@onPreviewKeyEvent false
                        }
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                isTrailerPaused = !isTrailerPaused
                                trailerSeekOverlayVisible = true
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                isTrailerPaused = !isTrailerPaused
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                isTrailerPaused = true
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                isTrailerPaused = false
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                trailerSeekOverlayVisible = true
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                trailerSeekOverlayVisible = false
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                val repeatCount = keyEvent.nativeKeyEvent.repeatCount
                                val delta = when {
                                    repeatCount >= 12 -> -12_000L
                                    repeatCount >= 6 -> -8_000L
                                    repeatCount >= 2 -> -5_000L
                                    else -> -3_000L
                                }
                                trailerSeekDeltaMs = delta
                                trailerSeekToken += 1
                                trailerSeekOverlayVisible = true
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                val repeatCount = keyEvent.nativeKeyEvent.repeatCount
                                val delta = when {
                                    repeatCount >= 12 -> 12_000L
                                    repeatCount >= 6 -> 8_000L
                                    repeatCount >= 2 -> 5_000L
                                    else -> 3_000L
                                }
                                trailerSeekDeltaMs = delta
                                trailerSeekToken += 1
                                trailerSeekOverlayVisible = true
                                true
                            }
                            else -> false
                        }
                    }
                    // During auto trailer preview, consume all keys except back/ESC so content doesn't scroll.
                    val keyCode = keyEvent.nativeKeyEvent.keyCode
                    return@onPreviewKeyEvent keyCode != KeyEvent.KEYCODE_BACK &&
                            keyCode != KeyEvent.KEYCODE_ESCAPE
                }
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    val nativeEvent = keyEvent.nativeKeyEvent
                    val shouldDispatch =
                        nativeEvent.repeatCount == 0 &&
                            (nativeEvent.eventTime - lastUserInteractionDispatchMs) >=
                            USER_INTERACTION_DISPATCH_DEBOUNCE_MS
                    if (shouldDispatch) {
                        lastUserInteractionDispatchMs = nativeEvent.eventTime
                        viewModel.onEvent(MetaDetailsEvent.OnUserInteraction)
                    }
                }
                false
            }
    ) {
        when {
            uiState.isLoading -> {
                if (playOnLoad && !playOnLoadReturnContentRevealed) {
                    PlaybackHandoffBackdrop(backdropUrl = heroBackdropUrl)
                } else {
                    if (!heroBackdropUrl.isNullOrBlank()) {
                        val localContext = LocalContext.current
                        val localDensity = LocalDensity.current
                        val configuration = LocalConfiguration.current
                        val loadingBackdropWidthPx = remember(configuration, localDensity) {
                            with(localDensity) { configuration.screenWidthDp.dp.roundToPx() }
                        }
                        val loadingBackdropHeightPx = remember(configuration, localDensity) {
                            with(localDensity) { configuration.screenHeightDp.dp.roundToPx() }
                        }
                        val loadingBackdropRequest = remember(localContext, heroBackdropUrl, loadingBackdropWidthPx, loadingBackdropHeightPx) {
                            ImageRequest.Builder(localContext)
                                .data(heroBackdropUrl)
                                .crossfade(false)
                                .size(width = loadingBackdropWidthPx, height = loadingBackdropHeightPx)
                                .build()
                        }
                        AsyncImage(
                            model = loadingBackdropRequest,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopEnd
                        )
                    }
                    MetaDetailsSkeleton(backdropAware = !heroBackdropUrl.isNullOrBlank())
                }
            }
            // RCTV, Kids profile: a title that isn't for children up to 13 can't be watched here.
            uiState.kidsBlocked -> {
                ErrorState(
                    message = stringResource(R.string.kids_title_blocked),
                    onRetry = onBackPress,
                    actionLabel = stringResource(R.string.action_back)
                )
            }
            uiState.error != null -> {
                ErrorState(
                    message = uiState.error ?: stringResource(R.string.error_generic),
                    onRetry = { viewModel.onEvent(MetaDetailsEvent.OnRetry) }
                )
            }
            // RCTV, Kids profile: still checking the title's age rating (nothing plays yet).
            uiState.kidsPending && uiState.meta != null -> {
                MetaDetailsSkeleton(backdropAware = false)
            }
            uiState.meta != null -> {
                val meta = uiState.meta!!
                val context = LocalContext.current
                val genresString = remember(meta.genres) {
                    meta.genres.takeIf { it.isNotEmpty() }
                        ?.joinToString(" • ") { localizedGenreLabel(context, it) }
                }
                val yearString = remember(meta.releaseInfo) {
                    formatDetailYearRange(meta.releaseInfo)
                }
                val playEpisode: (Video) -> Unit = playEpisode@{ video ->
                    if (!playbackAvailability.canStream(meta.apiType, video.id, meta.id, video)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playEpisode
                    }
                    onPlayClick(
                        video.id,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        video.thumbnail ?: meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        video.season,
                        video.episode,
                        video.title,
                        null,
                        null,
                        video.runtime,
                        meta.resolveContentLanguage()
                    )
                }
                val playEpisodeManually: (Video) -> Unit = playEpisodeManually@{ video ->
                    if (!playbackAvailability.canStream(meta.apiType, video.id, meta.id, video)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playEpisodeManually
                    }
                    onPlayManuallyClick(
                        video.id,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        video.thumbnail ?: meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        video.season,
                        video.episode,
                        video.title,
                        null,
                        null,
                        video.runtime,
                        meta.resolveContentLanguage()
                    )
                }
                val playTitle: (String) -> Unit = playTitle@{ videoId ->
                    if (!playbackAvailability.canStream(meta.apiType, videoId, meta.id)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playTitle
                    }
                    onPlayClick(
                        videoId,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        null,
                        null,
                        null,
                        genresString,
                        yearString,
                        null,
                        meta.resolveContentLanguage()
                    )
                }
                val playEdition: (ReleaseEdition) -> Unit = playEdition@{ edition ->
                    if (!playbackAvailability.canStream(meta.apiType, meta.id, meta.id)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playEdition
                    }
                    onPlayEditionClick(
                        meta.id,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        genresString,
                        yearString,
                        meta.resolveContentLanguage(),
                        edition.key
                    )
                }
                val playTitleManually: (String) -> Unit = playTitleManually@{ videoId ->
                    if (!playbackAvailability.canStream(meta.apiType, videoId, meta.id)) {
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@playTitleManually
                    }
                    onPlayManuallyClick(
                        videoId,
                        meta.apiType,
                        meta.id,
                        meta.name,
                        meta.poster,
                        meta.backdropUrl,
                        meta.logo,
                        null,
                        null,
                        null,
                        genresString,
                        yearString,
                        null,
                        meta.resolveContentLanguage()
                    )
                }
                val isSeries = remember(meta.type, meta.videos) {
                    meta.type == ContentType.SERIES || meta.videos.isNotEmpty()
                }
                val playOnLoadVideo = remember(meta, uiState.nextToWatch, uiState.episodesForSeason) {
                    resolveHeroPlaybackVideo(
                        meta = meta,
                        nextToWatch = uiState.nextToWatch,
                        episodesForSeason = uiState.episodesForSeason
                    )
                }

                LaunchedEffect(
                    playOnLoad,
                    playOnLoadManually,
                    playOnLoadConsumed.value,
                    isSeries,
                    uiState.nextToWatch,
                    playOnLoadVideo?.id,
                    playbackAvailability
                ) {
                    if (!playOnLoad || playOnLoadConsumed.value || (isSeries && uiState.nextToWatch == null)) {
                        return@LaunchedEffect
                    }
                    if (!playbackAvailability.isLoaded) return@LaunchedEffect
                    playOnLoadConsumed.value = true
                    if (!playbackAvailability.canStream(meta.apiType, playOnLoadVideo?.id ?: meta.id, meta.id, playOnLoadVideo)) {
                        playOnLoadReturnObserved.value = true
                        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                        return@LaunchedEffect
                    }
                    playOnLoadHandoffDispatched.value = true
                    if (playOnLoadVideo != null) {
                        if (playOnLoadManually) {
                            playEpisodeManually(playOnLoadVideo)
                        } else {
                            playEpisode(playOnLoadVideo)
                        }
                    } else if (playOnLoadManually) {
                        playTitleManually(meta.id)
                    } else {
                        playTitle(meta.id)
                    }
                }

                if (suppressInitialPlayOnLoadContent) {
                    PlaybackHandoffBackdrop(backdropUrl = heroBackdropUrl ?: meta.backdropUrl)
                    return@Box
                }
                if (playOnLoad && !playOnLoadReturnContentRevealed) {
                    PlaybackHandoffBackdrop(backdropUrl = heroBackdropUrl ?: meta.backdropUrl)
                }
                MetaDetailsContent(
                    modifier = Modifier.graphicsLayer {
                        alpha = playOnLoadReturnContentAlpha
                    },
                    heroBackdropUrl = heroBackdropUrl,
                    meta = meta,
                    detailReturnEpisodeFocusRequest = DetailReturnEpisodeFocusRequest(
                        season = returnFocusSeason,
                        episode = returnFocusEpisode,
                        exact = returnFocusExact
                    ),
                    onDetailReturnEpisodeFocusConsumed = onReturnFocusConsumed,
                    lastFocusedEpisodeIdBySeason = viewModel.lastFocusedEpisodeIdBySeason,
                    heroRestoreToken = heroRestoreToken,
                    seasons = uiState.seasons,
                    selectedSeason = uiState.selectedSeason,
                    episodesForSeason = uiState.episodesForSeason,
                    isInLibrary = uiState.isInLibrary,
                    librarySourceMode = uiState.librarySourceMode,
                    nextToWatch = uiState.nextToWatch,
                    episodeProgressMap = uiState.episodeProgressMap,
                    watchedEpisodes = uiState.watchedEpisodes,
                    episodeWatchedPendingKeys = uiState.episodeWatchedPendingKeys,
                    blurUnwatchedEpisodes = uiState.blurUnwatchedEpisodes,
                    episodeOptionsOverlayStyle = uiState.episodeOptionsOverlayStyle,
                    showFullReleaseDate = uiState.showFullReleaseDate,
                    overallRatingsVisibility = uiState.overallRatingsVisibility,
                    detailImdbRatingsVisibility = uiState.detailImdbRatingsVisibility,
                    isMovieWatched = uiState.isMovieWatched,
                    isMovieWatchedPending = uiState.isMovieWatchedPending,
                    moreLikeThis = uiState.moreLikeThis,
                    moreLikeThisSource = uiState.moreLikeThisSource,
                    posterCardCornerRadiusDp = posterCardCornerRadiusDp,
                    collection = uiState.collection,
                    collectionName = uiState.collectionName,
                    editions = uiState.editions,
                    onEditionClick = playEdition,
                    relatedWatchedStatus = uiState.relatedWatchedStatus,
                    episodeImdbRatings = uiState.episodeImdbRatings,
                    isEpisodeRatingsLoading = uiState.isEpisodeRatingsLoading,
                    episodeRatingsError = uiState.episodeRatingsError,
                    mdbListRatings = uiState.mdbListRatings,
                    isMdbListRatingsActive = uiState.isMdbListRatingsActive,
                    tmdbRating = uiState.tmdbRating,
                    comments = uiState.comments,
                    commentsCurrentPage = uiState.commentsCurrentPage,
                    commentsPageCount = uiState.commentsPageCount,
                    isCommentsLoading = uiState.isCommentsLoading,
                    isCommentsLoadingMore = uiState.isCommentsLoadingMore,
                    commentsError = uiState.commentsError,
                    shouldShowCommentsSection = uiState.shouldShowCommentsSection,
                    commentsMode = uiState.commentsMode,
                    commentsEpisodeTarget = uiState.commentsEpisodeTarget,
                    selectedComment = uiState.selectedComment,
                    onSeasonSelected = { viewModel.onEvent(MetaDetailsEvent.OnSeasonSelected(it)) },
                    onEpisodeClick = playEpisode,
                    onEpisodeManualPlayClick = playEpisodeManually,
                    onPlayClick = playTitle,
                    onPlayManuallyClick = playTitleManually,
                    onEpisodeStartFromBeginningClick = onEpisodeStartFromBeginningClick@{ video ->
                        if (!playbackAvailability.canStream(meta.apiType, video.id, meta.id, video)) {
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                            return@onEpisodeStartFromBeginningClick
                        }
                        onPlayStartFromBeginningClick(
                            video.id,
                            meta.apiType,
                            meta.id,
                            meta.name,
                            video.thumbnail ?: meta.poster,
                            meta.backdropUrl,
                            meta.logo,
                            video.season,
                            video.episode,
                            video.title,
                            null,
                            null,
                            video.runtime,
                            meta.resolveContentLanguage()
                        )
                    },
                    onPlayStartFromBeginningClick = onPlayStartFromBeginningClick@{ videoId ->
                        if (!playbackAvailability.canStream(meta.apiType, videoId, meta.id)) {
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.playback_unavailable_message, Toast.LENGTH_SHORT).show()
                            return@onPlayStartFromBeginningClick
                        }
                        onPlayStartFromBeginningClick(
                            videoId,
                            meta.apiType,
                            meta.id,
                            meta.name,
                            meta.poster,
                            meta.backdropUrl,
                            meta.logo,
                            null,
                            null,
                            null,
                            genresString,
                            yearString,
                            null,
                            meta.resolveContentLanguage()
                        )
                    },
                    showManualPlayOption = effectiveAutoplayEnabled,
                    onPlayButtonFocused = { viewModel.onEvent(MetaDetailsEvent.OnPlayButtonFocused) },
                    onToggleLibrary = { viewModel.onEvent(MetaDetailsEvent.OnToggleLibrary) },
                    onLibraryLongPress = { viewModel.onEvent(MetaDetailsEvent.OnLibraryLongPress) },
                    onToggleMovieWatched = { viewModel.onEvent(MetaDetailsEvent.OnToggleMovieWatched) },
                    onToggleEpisodeWatched = { video ->
                        viewModel.onEvent(MetaDetailsEvent.OnToggleEpisodeWatched(video))
                    },
                    onMarkSeasonWatched = { season ->
                        viewModel.onEvent(MetaDetailsEvent.OnMarkSeasonWatched(season))
                    },
                    onMarkSeasonUnwatched = { season ->
                        viewModel.onEvent(MetaDetailsEvent.OnMarkSeasonUnwatched(season))
                    },
                    onMarkPreviousEpisodesWatched = { video ->
                        viewModel.onEvent(MetaDetailsEvent.OnMarkPreviousEpisodesWatched(video))
                    },
                    onMarkPreviousSeasonsWatched = { season ->
                        viewModel.onEvent(MetaDetailsEvent.OnMarkPreviousSeasonsWatched(season))
                    },
                    isSeasonFullyWatched = { season ->
                        viewModel.isSeasonFullyWatched(season)
                    },
                    trailerUrl = uiState.trailerUrl,
                    trailerAudioUrl = uiState.trailerAudioUrl,
                    isTrailerPlaying = uiState.isTrailerPlaying,
                    isTrailerPaused = isTrailerPaused,
                    showTrailerControls = uiState.showTrailerControls,
                    hideLogoDuringTrailer = uiState.hideLogoDuringTrailer,
                    trailerButtonEnabled = uiState.trailerButtonEnabled,
                    isSharedTrailerOverlayVisible = uiState.isSharedTrailerOverlayVisible,
                    isSharedTrailerLoading = uiState.isSharedTrailerLoading,
                    sharedTrailerUrl = uiState.sharedTrailerUrl,
                    sharedTrailerAudioUrl = uiState.sharedTrailerAudioUrl,
                    sharedTrailerErrorMessage = uiState.sharedTrailerErrorMessage,
                    selectedSharedTrailer = uiState.selectedSharedTrailer,
                    trailerSeekToken = trailerSeekToken,
                    trailerSeekDeltaMs = trailerSeekDeltaMs,
                    onTrailerControlKey = { keyCode, action, repeatCount ->
                        if (!uiState.showTrailerControls || !uiState.isTrailerPlaying) {
                            false
                        } else if (action != KeyEvent.ACTION_DOWN) {
                            false
                        } else {
                            val seekStepMs = when {
                                repeatCount >= 12 -> 12_000L
                                repeatCount >= 6 -> 8_000L
                                repeatCount >= 2 -> 5_000L
                                else -> 3_000L
                            }
                            when (keyCode) {
                                KeyEvent.KEYCODE_DPAD_CENTER,
                                KeyEvent.KEYCODE_ENTER,
                                KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                    isTrailerPaused = !isTrailerPaused
                                    trailerSeekOverlayVisible = true
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                    isTrailerPaused = !isTrailerPaused
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                    isTrailerPaused = true
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                    isTrailerPaused = false
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_UP -> {
                                    trailerSeekOverlayVisible = true
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    trailerSeekOverlayVisible = false
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_LEFT -> {
                                    trailerSeekDeltaMs = -seekStepMs
                                    trailerSeekToken += 1
                                    trailerSeekOverlayVisible = true
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    trailerSeekDeltaMs = seekStepMs
                                    trailerSeekToken += 1
                                    trailerSeekOverlayVisible = true
                                    true
                                }
                                else -> false
                            }
                        }
                    },
                    onTrailerProgressChanged = onTrailerProgressChanged,
                    onTrailerEnded = { viewModel.onEvent(MetaDetailsEvent.OnTrailerEnded) },
                    onTrailerButtonClick = { viewModel.onEvent(MetaDetailsEvent.OnTrailerButtonClick) },
                    onSharedTrailerSelected = { viewModel.onEvent(MetaDetailsEvent.OnSharedTrailerSelected(it)) },
                    onDismissSharedTrailer = { viewModel.onEvent(MetaDetailsEvent.OnDismissSharedTrailer) },
                    onRetrySharedTrailer = { viewModel.onEvent(MetaDetailsEvent.OnRetrySharedTrailer) },
                    onRetryComments = { viewModel.onEvent(MetaDetailsEvent.OnRetryComments) },
                    onLoadMoreComments = { viewModel.onEvent(MetaDetailsEvent.OnLoadMoreComments) },
                    onCommentsModeSelected = { viewModel.onEvent(MetaDetailsEvent.OnCommentsModeSelected(it)) },
                    onCommentsEpisodeSelected = { viewModel.onEvent(MetaDetailsEvent.OnCommentsEpisodeSelected(it)) },
                    onCommentClick = {
                        commentOverlayDirection = 0
                        viewModel.onEvent(MetaDetailsEvent.OnCommentSelected(it))
                    },
                    onShowPreviousComment = {
                        commentOverlayDirection = -1
                        viewModel.onEvent(MetaDetailsEvent.OnAdvanceCommentOverlay(direction = -1))
                    },
                    onShowNextComment = {
                        commentOverlayDirection = 1
                        viewModel.onEvent(MetaDetailsEvent.OnAdvanceCommentOverlay(direction = 1))
                    },
                    onDismissCommentOverlay = {
                        commentOverlayDirection = 0
                        viewModel.onEvent(MetaDetailsEvent.OnDismissCommentOverlay)
                    },
                    commentOverlayDirection = commentOverlayDirection,
                    restorePlayFocusAfterTrailerBackToken = restorePlayFocusAfterTrailerBackToken,
                    restoreSharedTrailerFocusToken = restoreSharedTrailerFocusToken,
                    onSharedTrailerFocusRestored = { restoreSharedTrailerFocusToken = 0 },
                    onNavigateToCastDetail = onNavigateToCastDetail,
                    onNavigateToTmdbEntityBrowse = onNavigateToTmdbEntityBrowse,
                    onNavigateToDetail = onNavigateToDetail,
                    onPosterLongPress = { item -> viewModel.posterOptions.show(item, null) }
                )
            }
        }

        if (uiState.showListPicker) {
            val nuvioListTab = LibraryListTab(
                key = LOCAL_LIBRARY_LIST_KEY,
                title = stringResource(R.string.trakt_library_source_nuvio),
                type = LibraryListTab.Type.WATCHLIST
            )
            val contentType = uiState.meta?.apiType?.lowercase().orEmpty()
            val providerTabs = uiState.libraryListTabs.filter { tab ->
                tab.supportsMembershipFor(contentType)
            }
            val combinedTabs = listOf(nuvioListTab) + providerTabs
            LibraryListPickerDialog(
                title = uiState.meta?.name ?: stringResource(R.string.detail_lists_fallback),
                tabs = combinedTabs,
                membership = uiState.pickerMembership,
                isPending = uiState.pickerPending,
                error = uiState.pickerError,
                onToggle = { key ->
                    viewModel.onEvent(MetaDetailsEvent.OnPickerMembershipToggled(key))
                },
                onSave = { viewModel.onEvent(MetaDetailsEvent.OnPickerSave) },
                onDismiss = { viewModel.onEvent(MetaDetailsEvent.OnPickerDismiss) }
            )
        }

        if (uiState.removalConfirmations.isNotEmpty()) {
            TrackingRemovalConfirmationDialog(
                itemTitle = uiState.meta?.name.orEmpty(),
                confirmations = uiState.removalConfirmations,
                isPending = uiState.pickerPending || uiState.defaultLibraryTogglePending,
                onConfirm = { viewModel.onEvent(MetaDetailsEvent.OnRemovalConfirmed) },
                onDismiss = { viewModel.onEvent(MetaDetailsEvent.OnRemovalCancelled) }
            )
        }

        val message = uiState.userMessage
        if (!message.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = NuvioTheme.spacing.xl)
                    .background(
                        color = if (uiState.userMessageIsError) {
                            Color(0xFF5A1C1C)
                        } else {
                            NuvioTheme.colors.BackgroundElevated
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextPrimary
                )
            }
        }

        TrailerSeekOverlayHost(
            visible = uiState.isTrailerPlaying && uiState.showTrailerControls && trailerSeekOverlayVisible,
            overlayState = trailerSeekOverlayState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    LaunchedEffect(trailerSeekOverlayVisible, uiState.isTrailerPlaying, uiState.showTrailerControls, trailerSeekToken) {
        if (trailerSeekOverlayVisible && uiState.isTrailerPlaying && uiState.showTrailerControls) {
            delay(3000)
            trailerSeekOverlayVisible = false
        }
    }

    LaunchedEffect(uiState.isTrailerPlaying, uiState.showTrailerControls) {
        if (!uiState.isTrailerPlaying || !uiState.showTrailerControls) {
            trailerSeekOverlayVisible = false
        }
    }

    val posterOptionsState by viewModel.posterOptions.state.collectAsStateWithLifecycle()
    com.nuvio.tv.ui.components.posteroptions.PosterOptionsHost(
        state = posterOptionsState,
        controller = viewModel.posterOptions,
        onNavigateToDetail = { id, type, addonBaseUrl ->
            onNavigateToDetail(id, type, addonBaseUrl.takeIf { it.isNotBlank() })
        }
    )
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MetaDetailsContent(
    modifier: Modifier = Modifier,
    heroBackdropUrl: String? = null,
    meta: Meta,
    detailReturnEpisodeFocusRequest: DetailReturnEpisodeFocusRequest? = null,
    onDetailReturnEpisodeFocusConsumed: () -> Unit,
    lastFocusedEpisodeIdBySeason: MutableMap<Int, String>,
    heroRestoreToken: Int = 0,
    seasons: List<Int>,
    selectedSeason: Int,
    episodesForSeason: List<Video>,
    isInLibrary: Boolean,
    librarySourceMode: LibrarySourceMode,
    nextToWatch: NextToWatch?,
    episodeProgressMap: Map<Pair<Int, Int>, WatchProgress>,
    watchedEpisodes: Set<Pair<Int, Int>>,
    episodeWatchedPendingKeys: Set<String>,
    blurUnwatchedEpisodes: Boolean,
    episodeOptionsOverlayStyle: EpisodeOptionsOverlayStyle,
    showFullReleaseDate: Boolean,
    overallRatingsVisibility: HomeImdbRatingsVisibility,
    detailImdbRatingsVisibility: DetailImdbRatingsVisibility,
    isMovieWatched: Boolean,
    isMovieWatchedPending: Boolean,
    moreLikeThis: List<MetaPreview>,
    moreLikeThisSource: MoreLikeThisSource?,
    posterCardCornerRadiusDp: Int = 12,
    collection: List<MetaPreview>,
    collectionName: String?,
    // RCTV: the movie's other versions (Extended, Director's Cut), first in Extras.
    editions: List<AutoStreamEdition> = emptyList(),
    onEditionClick: (ReleaseEdition) -> Unit = {},
    relatedWatchedStatus: Map<String, Boolean> = emptyMap(),
    episodeImdbRatings: Map<Pair<Int, Int>, Double>,
    isEpisodeRatingsLoading: Boolean,
    episodeRatingsError: String?,
    mdbListRatings: MDBListRatings?,
    isMdbListRatingsActive: Boolean,
    tmdbRating: Float?,
    comments: List<TraktCommentReview>,
    commentsCurrentPage: Int,
    commentsPageCount: Int,
    isCommentsLoading: Boolean,
    isCommentsLoadingMore: Boolean,
    commentsError: String?,
    shouldShowCommentsSection: Boolean,
    commentsMode: CommentsMode,
    commentsEpisodeTarget: Video?,
    selectedComment: TraktCommentReview?,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeClick: (Video) -> Unit,
    onEpisodeManualPlayClick: (Video) -> Unit,
    onEpisodeStartFromBeginningClick: (Video) -> Unit = {},
    onPlayClick: (String) -> Unit,
    onPlayManuallyClick: (String) -> Unit,
    onPlayStartFromBeginningClick: (String) -> Unit = {},
    showManualPlayOption: Boolean,
    onPlayButtonFocused: () -> Unit,
    onToggleLibrary: () -> Unit,
    onLibraryLongPress: () -> Unit,
    onToggleMovieWatched: () -> Unit,
    onToggleEpisodeWatched: (Video) -> Unit,
    onMarkSeasonWatched: (Int) -> Unit,
    onMarkSeasonUnwatched: (Int) -> Unit,
    onMarkPreviousEpisodesWatched: (Video) -> Unit,
    onMarkPreviousSeasonsWatched: (Int) -> Unit,
    isSeasonFullyWatched: (Int) -> Boolean,
    trailerUrl: String?,
    trailerAudioUrl: String?,
    isTrailerPlaying: Boolean,
    isTrailerPaused: Boolean = false,
    showTrailerControls: Boolean,
    hideLogoDuringTrailer: Boolean,
    trailerButtonEnabled: Boolean,
    isSharedTrailerOverlayVisible: Boolean,
    isSharedTrailerLoading: Boolean,
    sharedTrailerUrl: String?,
    sharedTrailerAudioUrl: String?,
    sharedTrailerErrorMessage: String?,
    selectedSharedTrailer: MetaTrailer?,
    trailerSeekToken: Int,
    trailerSeekDeltaMs: Long,
    onTrailerControlKey: (keyCode: Int, action: Int, repeatCount: Int) -> Boolean,
    onTrailerProgressChanged: (Long, Long) -> Unit,
    onTrailerEnded: () -> Unit,
    onTrailerButtonClick: () -> Unit,
    onSharedTrailerSelected: (MetaTrailer) -> Unit,
    onDismissSharedTrailer: () -> Unit,
    onRetrySharedTrailer: () -> Unit,
    onRetryComments: () -> Unit,
    onLoadMoreComments: () -> Unit,
    onCommentsModeSelected: (CommentsMode) -> Unit,
    onCommentsEpisodeSelected: (Video) -> Unit,
    onCommentClick: (TraktCommentReview) -> Unit,
    onShowPreviousComment: () -> Unit,
    onShowNextComment: () -> Unit,
    onDismissCommentOverlay: () -> Unit,
    commentOverlayDirection: Int,
    restorePlayFocusAfterTrailerBackToken: Int,
    restoreSharedTrailerFocusToken: Int,
    onSharedTrailerFocusRestored: () -> Unit,
    onNavigateToCastDetail: (personId: Int, personName: String, preferCrew: Boolean) -> Unit = { _, _, _ -> },
    onNavigateToTmdbEntityBrowse: (entityKind: String, entityId: Int, entityName: String, sourceType: String) -> Unit = { _, _, _, _ -> },
    onNavigateToDetail: (itemId: String, itemType: String, addonBaseUrl: String?) -> Unit = { _, _, _ -> },
    onPosterLongPress: (MetaPreview) -> Unit = {}
) {
    val playbackAvailability = LocalPlaybackAvailability.current
    val canLoadMoreComments = commentsCurrentPage in 1 until commentsPageCount
    val selectedCommentIndex = remember(comments, selectedComment?.id) {
        selectedComment?.let { review -> comments.indexOfFirst { it.id == review.id } } ?: -1
    }
    val isSeries = remember(meta.type, meta.videos) {
        meta.type == ContentType.SERIES || meta.videos.isNotEmpty()
    }
    val defaultSeriesVideo = remember(meta.behaviorHints?.defaultVideoId, meta.videos) {
        val defaultVideoId = meta.behaviorHints?.defaultVideoId
        meta.videos.firstOrNull { it.id == defaultVideoId && it.available != false }
    }
    val nextEpisode = remember(episodesForSeason) { episodesForSeason.firstOrNull() }
    val heroVideo = remember(meta, nextToWatch, episodesForSeason) {
        resolveHeroPlaybackVideo(
            meta = meta,
            nextToWatch = nextToWatch,
            episodesForSeason = episodesForSeason
        )
    }
    val isPlayEnabled = playbackAvailability.canStream(meta.apiType, heroVideo?.id ?: meta.id, meta.id, heroVideo)
    val canPlayEpisode = remember(playbackAvailability, meta.apiType, meta.id) {
        { video: Video -> playbackAvailability.canStream(meta.apiType, video.id, meta.id, video) }
    }
    val nestedPrefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 2) }
    val listState = rememberLazyListState(prefetchStrategy = nestedPrefetchStrategy)
    val castRowListState = rememberLazyListState(prefetchStrategy = nestedPrefetchStrategy)
    val moreLikeThisListState = rememberLazyListState(prefetchStrategy = nestedPrefetchStrategy)
    val collectionListState = rememberLazyListState(prefetchStrategy = nestedPrefetchStrategy)
    var lastFocusedCastKey by rememberSaveable(meta.id) { mutableStateOf<String?>(null) }
    var lastFocusedMoreLikeItemId by rememberSaveable(meta.id) { mutableStateOf<String?>(null) }
    var lastFocusedCollectionItemId by rememberSaveable(meta.id) { mutableStateOf<String?>(null) }
    var savedRestoreScrollIndex by rememberSaveable(meta.id) { mutableIntStateOf(-1) }
    var savedRestoreScrollOffset by rememberSaveable(meta.id) { mutableIntStateOf(0) }
    var pinnedPageIndex by remember { mutableIntStateOf(-1) }
    var pinnedPageOffset by remember { mutableIntStateOf(0) }
    // Suppress auto-scroll when hero buttons get focus
    // A sports talk show's page: "On Now & Upcoming" (its showings in the Live TV guide) right
    // under the hero, before the episodes.
    val showAiringsActions = LocalShowAiringsActions.current
    val airingsRowCount = if (showAiringsActions != null) 1 else 0
    val airingsRowFocusRequester = remember { FocusRequester() }
    var airingsHaveCards by remember { mutableStateOf(false) }
    val heroNoScrollResponder = remember {
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect = Rect.Zero
            override suspend fun bringChildIntoView(localRect: () -> Rect?) { }
        }
    }
    val selectedSeasonFocusRequester = remember { FocusRequester() }
    val heroPlayFocusRequester = remember { FocusRequester() }
    val castTabFocusRequester = remember { FocusRequester() }
    // RCTV redesign: Details (who produced it) is its own tab beside Cast & Crew.
    val detailsTabFocusRequester = remember { FocusRequester() }
    val episodesTabFocusRequester = remember { FocusRequester() }
    val moreLikeTabFocusRequester = remember { FocusRequester() }
    val trailerTabFocusRequester = remember { FocusRequester() }
    val ratingsTabFocusRequester = remember { FocusRequester() }
    val ratingsContentFocusRequester = remember { FocusRequester() }
    val ratingsGridFocusRequester = remember { FocusRequester() }
    val castSectionFocusRequester = remember { FocusRequester() }
    val moreLikeSectionFocusRequester = remember { FocusRequester() }
    val trailerSectionFocusRequester = remember { FocusRequester() }
    val collectionSectionFocusRequester = remember { FocusRequester() }
    val editionsSectionFocusRequester = remember { FocusRequester() }
    val commentsTitleModeFocusRequester = remember { FocusRequester() }
    val commentsEpisodeModeFocusRequester = remember { FocusRequester() }
    var pendingRestoreType by rememberSaveable { mutableStateOf<RestoreTarget?>(null) }
    var pendingRestoreEpisodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRestoreCastPersonId by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingRestoreMoreLikeItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRestoreCollectionItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRestoreCompanyId by rememberSaveable { mutableStateOf<Int?>(null) }
    var restoreFocusToken by rememberSaveable { mutableIntStateOf(0) }
    var commentsEntryFocusToken by rememberSaveable { mutableIntStateOf(0) }
    var companyRestoreToken by rememberSaveable { mutableIntStateOf(0) }
    var restoreOnNextResume by rememberSaveable { mutableStateOf(false) }
    var consumeReturnEpisodeFocusOnClear by rememberSaveable(meta.id) { mutableStateOf(false) }
    var initialHeroFocusRequested by rememberSaveable(meta.id) { mutableStateOf(false) }
    var showHeroPlayOptionsDialog by rememberSaveable(meta.id) { mutableStateOf(false) }
    var showSynopsisOverlay by rememberSaveable(meta.id) { mutableStateOf(false) }
    var lastReturnFocusRestoreId by rememberSaveable(
        meta.id,
        detailReturnEpisodeFocusRequest?.season,
        detailReturnEpisodeFocusRequest?.episode
    ) {
        mutableStateOf<String?>(null)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val suppressDetailRowRelocation = pendingRestoreType == RestoreTarget.EPISODE
    val suppressRestoreBringIntoView =
        pendingRestoreType == RestoreTarget.COMPANY_OR_NETWORK ||
            pendingRestoreType == RestoreTarget.CAST_MEMBER ||
            pendingRestoreType == RestoreTarget.MORE_LIKE_THIS ||
            pendingRestoreType == RestoreTarget.COLLECTION
    val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
    val restoreNoScrollBringIntoViewSpec = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float
            ): Float = 0f
        }
    }
    val detailRowBringIntoViewResponder = remember(suppressDetailRowRelocation) {
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect {
                return if (suppressDetailRowRelocation) Rect.Zero else localRect
            }

            override suspend fun bringChildIntoView(localRect: () -> Rect?) { }
        }
    }
    var lastDetailDpadKey by rememberSaveable(meta.id) { mutableIntStateOf(0) }
    // RCTV: while an episode has focus the page only moves as little as needed to show the whole
    // card with its name and story under it (it used to jump the row down and cut the story off).
    val episodeRowFocus = remember { EpisodeRowFocus() }
    val episodeRowStayVerticalResponder = remember(lastDetailDpadKey, pendingRestoreType) {
        object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect {
                val stayVertical = pendingRestoreType == RestoreTarget.EPISODE ||
                    lastDetailDpadKey == KeyEvent.KEYCODE_DPAD_LEFT ||
                    lastDetailDpadKey == KeyEvent.KEYCODE_DPAD_RIGHT
                return when {
                    stayVertical -> Rect(localRect.left, 0f, localRect.right, 0f)
                    episodeRowFocus.heightPx > 0 ->
                        Rect(localRect.left, 0f, localRect.right, episodeRowFocus.heightPx.toFloat())
                    else -> localRect
                }
            }

            override suspend fun bringChildIntoView(localRect: () -> Rect?) { }
        }
    }

    fun capturePageScroll() {
        savedRestoreScrollIndex = listState.firstVisibleItemIndex
        savedRestoreScrollOffset = listState.firstVisibleItemScrollOffset
    }

    fun pinDetailPageScroll() {
        if (pinnedPageIndex >= 0) return
        pinnedPageIndex = listState.firstVisibleItemIndex
        pinnedPageOffset = listState.firstVisibleItemScrollOffset
    }

    suspend fun animateDetailScrollTo(index: Int, offset: Int) {
        if (index < 0) return
        val currentIndex = listState.firstVisibleItemIndex
        val currentOffset = listState.firstVisibleItemScrollOffset
        if (currentIndex == index) {
            val delta = (offset - currentOffset).toFloat()
            if (kotlin.math.abs(delta) > 1f) {
                listState.animateScrollBy(delta, NuvioMotion.slowTween())
            }
            return
        }
        listState.animateScrollToItem(index, offset)
    }

    fun remainingDetailScrollPx(): Int {
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return 0
        val tail = (lastVisible.offset + lastVisible.size - info.viewportEndOffset).coerceAtLeast(0)
        return if (lastVisible.index < info.totalItemsCount - 1) Int.MAX_VALUE else tail
    }

    fun onCompanyRowFocused(revealOverflowPx: Float) {
        pinDetailPageScroll()
        if (pendingRestoreType == RestoreTarget.COMPANY_OR_NETWORK) return
        val remaining = remainingDetailScrollPx()
        val distance = when {
            revealOverflowPx > 1f -> {
                if (remaining == Int.MAX_VALUE) revealOverflowPx else minOf(revealOverflowPx, remaining.toFloat())
            }
            remaining in 1..200 -> remaining.toFloat()
            else -> 0f
        }
        if (distance <= 1f) return
        coroutineScope.launch {
            listState.animateScrollBy(distance, NuvioMotion.slowTween())
        }
    }

    fun restorePinnedDetailPageIfNudge() {
        val index = pinnedPageIndex
        val offset = pinnedPageOffset
        if (index < 0) return
        pinnedPageIndex = -1
        val currentIndex = listState.firstVisibleItemIndex
        val currentOffset = listState.firstVisibleItemScrollOffset
        val offsetDelta = kotlin.math.abs(currentOffset - offset)
        if (currentIndex != index || offsetDelta !in 1..200) return
        coroutineScope.launch {
            animateDetailScrollTo(index, offset)
        }
    }

    fun clearPendingRestore() {
        savedRestoreScrollIndex = -1
        savedRestoreScrollOffset = 0
        val shouldConsumeReturnFocus = consumeReturnEpisodeFocusOnClear
        pendingRestoreType = null
        pendingRestoreEpisodeId = null
        pendingRestoreCastPersonId = null
        pendingRestoreMoreLikeItemId = null
        pendingRestoreCollectionItemId = null
        pendingRestoreCompanyId = null
        restoreFocusToken = 0
        companyRestoreToken = 0
        restoreOnNextResume = false
        consumeReturnEpisodeFocusOnClear = false
        if (shouldConsumeReturnFocus) {
            onDetailReturnEpisodeFocusConsumed()
        }
    }

    fun markHeroRestore() {
        restoreOnNextResume = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        pendingRestoreType = RestoreTarget.HERO
        pendingRestoreEpisodeId = null
        pendingRestoreCastPersonId = null
        pendingRestoreMoreLikeItemId = null
        pendingRestoreCollectionItemId = null
        pendingRestoreCompanyId = null
    }

    fun markEpisodeRestore(episodeId: String, restoreOnResume: Boolean = true) {
        restoreOnNextResume = restoreOnResume &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        restoreFocusToken = 0
        pendingRestoreType = RestoreTarget.EPISODE
        pendingRestoreEpisodeId = episodeId
        pendingRestoreCastPersonId = null
        pendingRestoreMoreLikeItemId = null
        pendingRestoreCollectionItemId = null
        pendingRestoreCompanyId = null
    }

    fun markCastMemberRestore(personId: Int) {
        capturePageScroll()
        restoreOnNextResume = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        restoreFocusToken = 0
        pendingRestoreType = RestoreTarget.CAST_MEMBER
        pendingRestoreEpisodeId = null
        pendingRestoreCastPersonId = personId
        pendingRestoreMoreLikeItemId = null
        pendingRestoreCollectionItemId = null
        pendingRestoreCompanyId = null
    }

    fun markMoreLikeThisRestore(itemId: String) {
        capturePageScroll()
        restoreOnNextResume = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        restoreFocusToken = 0
        pendingRestoreType = RestoreTarget.MORE_LIKE_THIS
        pendingRestoreEpisodeId = null
        pendingRestoreCastPersonId = null
        pendingRestoreMoreLikeItemId = itemId
        pendingRestoreCollectionItemId = null
        pendingRestoreCompanyId = null
    }

    fun markCollectionRestore(itemId: String) {
        capturePageScroll()
        restoreOnNextResume = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        restoreFocusToken = 0
        pendingRestoreType = RestoreTarget.COLLECTION
        pendingRestoreEpisodeId = null
        pendingRestoreCastPersonId = null
        pendingRestoreMoreLikeItemId = null
        pendingRestoreCollectionItemId = itemId
        pendingRestoreCompanyId = null
    }

    fun markCompanyRestore(companyId: Int) {
        capturePageScroll()
        restoreOnNextResume = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        pendingRestoreType = RestoreTarget.COMPANY_OR_NETWORK
        pendingRestoreEpisodeId = null
        pendingRestoreCastPersonId = null
        pendingRestoreMoreLikeItemId = null
        pendingRestoreCollectionItemId = null
        pendingRestoreCompanyId = companyId
    }

    LaunchedEffect(heroRestoreToken) {
        if (heroRestoreToken > 0) {
            markHeroRestore()
            restoreFocusToken += 1
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (
                event == Lifecycle.Event.ON_RESUME &&
                restoreOnNextResume &&
                pendingRestoreType != null
            ) {
                restoreOnNextResume = false
                val index = savedRestoreScrollIndex
                val offset = savedRestoreScrollOffset
                val bumpCompany = pendingRestoreType == RestoreTarget.COMPANY_OR_NETWORK
                coroutineScope.launch {
                    if (index >= 0) {
                        animateDetailScrollTo(index, offset)
                    }
                    if (bumpCompany) {
                        companyRestoreToken += 1
                    }
                    restoreFocusToken += 1
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var lastCastRowMetaId by remember { mutableStateOf(meta.id) }
    LaunchedEffect(meta.id) {
        if (lastCastRowMetaId == meta.id) return@LaunchedEffect
        lastCastRowMetaId = meta.id
        if (castRowListState.firstVisibleItemIndex != 0 ||
            castRowListState.firstVisibleItemScrollOffset != 0
        ) {
            castRowListState.scrollToItem(0)
        }
        if (moreLikeThisListState.firstVisibleItemIndex != 0 ||
            moreLikeThisListState.firstVisibleItemScrollOffset != 0
        ) {
            moreLikeThisListState.scrollToItem(0)
        }
        if (collectionListState.firstVisibleItemIndex != 0 ||
            collectionListState.firstVisibleItemScrollOffset != 0
        ) {
            collectionListState.scrollToItem(0)
        }
    }

    LaunchedEffect(
        meta.id,
        detailReturnEpisodeFocusRequest?.season,
        detailReturnEpisodeFocusRequest?.episode,
        selectedSeason,
        nextToWatch?.nextSeason,
        nextToWatch?.nextVideoId,
        episodesForSeason.size,
        episodesForSeason.firstOrNull()?.id
    ) {
        if (!isSeries) {
            return@LaunchedEffect
        }
        val request = detailReturnEpisodeFocusRequest
        if (request?.season == null || request.episode == null) {
            return@LaunchedEffect
        }
        val targetEpisode = resolveDetailReturnEpisodeFocusTarget(
            meta = meta,
            request = request
        )
        if (targetEpisode == null) {
            onDetailReturnEpisodeFocusConsumed()
            return@LaunchedEffect
        }
        // Back from playing: on the next episode to watch. An episode from the library: on it.
        val nextSeasonForReturn = if (request.exact) null else nextToWatch?.nextSeason
        val nextVideoIdForReturn = if (request.exact) null else nextToWatch?.nextVideoId
        // An exact episode: its season first, whichever one the page opened on.
        val targetSeason = targetEpisode.season
        if (request.exact && targetSeason != null && targetSeason != selectedSeason && targetSeason in seasons) {
            onSeasonSelected(targetSeason)
            return@LaunchedEffect
        }

        suspend fun applyReturnFocusStep(step: ReturnFocusStep) {
            when (step) {
                ReturnFocusStep.WaitForSeasonAdvance -> {
                    delay(RETURN_FOCUS_SEASON_ADVANCE_WAIT_MS)
                    // If nextToWatch advanced, this effect is cancelled and restarted.
                    // Otherwise fall through with the same snapshot as a fallback restore.
                    applyReturnFocusStep(
                        resolveReturnFocusStep(
                            playedSeason = targetEpisode.season,
                            playedEpisode = targetEpisode.episode,
                            selectedSeason = selectedSeason,
                            nextSeason = nextSeasonForReturn,
                            availableSeasons = seasons,
                            allVideos = meta.videos,
                            requestedEpisodeId = targetEpisode.id,
                            episodesForSeason = episodesForSeason,
                            nextVideoId = nextVideoIdForReturn,
                            alreadyRestoredId = lastReturnFocusRestoreId,
                            hasWaitedForSeasonAdvance = true
                        )
                    )
                }
                is ReturnFocusStep.SelectSeason -> {
                    onSeasonSelected(step.season)
                }
                is ReturnFocusStep.RestoreEpisode -> {
                    lastReturnFocusRestoreId = step.episodeId
                    // Prevent the default hero autofocus from stealing focus after the episode restore completes.
                    initialHeroFocusRequested = true
                    consumeReturnEpisodeFocusOnClear = step.consumeRequest
                    markEpisodeRestore(step.episodeId, restoreOnResume = false)
                    restoreFocusToken += 1
                    if (seasons.isNotEmpty()) {
                        // Ensure the episodes row is composed before requesting focus on a card
                        // (index 1: the tab bar, with the Episodes tab's rows right below it).
                        listState.scrollToItem(1 + airingsRowCount)
                    }
                }
                ReturnFocusStep.Idle -> Unit
            }
        }

        applyReturnFocusStep(
            resolveReturnFocusStep(
                playedSeason = targetEpisode.season,
                playedEpisode = targetEpisode.episode,
                selectedSeason = selectedSeason,
                nextSeason = nextSeasonForReturn,
                availableSeasons = seasons,
                allVideos = meta.videos,
                requestedEpisodeId = targetEpisode.id,
                episodesForSeason = episodesForSeason,
                nextVideoId = nextVideoIdForReturn,
                alreadyRestoredId = lastReturnFocusRestoreId,
                // An exact episode doesn't wait for the next one to watch to move on.
                hasWaitedForSeasonAdvance = request.exact
            )
        )
    }

    // Track if scrolled past hero (first item)
    val isScrolledPastHero by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
            (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset > 200)
        }
    }

    // Pre-compute cast members to avoid recomputation in lazy scope
    val castMembersToShow = remember(meta.castMembers, meta.cast) {
        if (meta.castMembers.isNotEmpty()) {
            meta.castMembers
        } else {
            meta.cast.map { name -> MetaCastMember(name = name) }
        }
    }

    fun isLeadCreditRole(role: String?): Boolean {
        val r = role?.trim().orEmpty()
        return r.equals("Creator", ignoreCase = true) ||
            r.equals("Director", ignoreCase = true) ||
            r.equals("Writer", ignoreCase = true)
    }

    val directorWriterMembers = remember(castMembersToShow) {
        val creators = castMembersToShow.filter { it.character.equals("Creator", ignoreCase = true) }
        val directors = castMembersToShow.filter { it.character.equals("Director", ignoreCase = true) }
        val writers = castMembersToShow.filter { it.character.equals("Writer", ignoreCase = true) }
        when {
            creators.isNotEmpty() -> creators
            directors.isNotEmpty() -> directors
            else -> writers
        }
    }

    val normalCastMembers = remember(castMembersToShow, directorWriterMembers) {
        val leadingKeys = directorWriterMembers.map {
            listOf(
                it.tmdbId?.toString().orEmpty(),
                it.name.trim().lowercase(),
                it.character.orEmpty().trim().lowercase()
            ).joinToString("|")
        }.toSet()
        castMembersToShow.filterNot {
            isLeadCreditRole(it.character) && listOf(
                it.tmdbId?.toString().orEmpty(),
                it.name.trim().lowercase(),
                it.character.orEmpty().trim().lowercase()
            ).joinToString("|") in leadingKeys
        }
    }
    val isTvShow = remember(meta.type, meta.apiType) {
        meta.type == ContentType.SERIES ||
            meta.type == ContentType.TV ||
            meta.apiType in listOf("series", "tv")
    }
    val hasCastSection = directorWriterMembers.isNotEmpty() || normalCastMembers.isNotEmpty()
    val hasMoreLikeThisSection = moreLikeThis.isNotEmpty()
    val hasTrailerSection = remember(meta.trailers) { meta.trailers.any { !it.ytId.isNullOrBlank() } }
    val showEpisodeImdbRatings = detailImdbRatingsVisibility.showEpisodeRatings
    val visibleEpisodeImdbRatings = remember(
        episodeImdbRatings,
        detailImdbRatingsVisibility,
        episodeProgressMap,
        watchedEpisodes
    ) {
        episodeImdbRatings.filterKeys { episodeKey ->
            val isWatched = episodeProgressMap[episodeKey]?.isCompleted() == true ||
                watchedEpisodes.contains(episodeKey)
            detailImdbRatingsVisibility.showEpisodeRating(isWatched)
        }
    }
    val showStandardOverallRatings = overallRatingsVisibility
        .showStandardDetailRatings(isMdbListRatingsActive)
    val visibleMdbListRatings = mdbListRatings.takeIf { isMdbListRatingsActive }
    val hasRatingsSection = isTvShow && showEpisodeImdbRatings
    val strTabCast = stringResource(R.string.detail_tab_cast)
    val strTabEpisodes = stringResource(R.string.detail_tab_episodes)
    // A series' seasons and episodes: the first tab (Episodes), as on Disney+.
    val hasEpisodesSection = isSeries && seasons.isNotEmpty()
    val showSeasonTabs = hasEpisodesSection &&
        !(seasons.size == 1 && meta.apiType.equals("other", ignoreCase = true))
    val strTabRatings = stringResource(R.string.detail_tab_ratings)
    val strTabSuggested = stringResource(R.string.detail_tab_suggested)
    val strTabExtras = stringResource(R.string.detail_tab_extras)
    val strTabDetails = stringResource(R.string.detail_tab_details)
    val strTabCastCrew = stringResource(R.string.rctv_detail_tab_cast_crew)
    val strTabCollection = stringResource(R.string.tmdb_collections_title)
    val hasCompaniesSection = meta.productionCompanies.isNotEmpty() || meta.networks.isNotEmpty()
    val hasEditionsSection = editions.isNotEmpty()
    val hasExtrasSection = hasEditionsSection || hasTrailerSection || collection.isNotEmpty()
    // RCTV redesign: Details holds the companies and networks; the cast has its own tab.
    val hasDetailsSection = hasCompaniesSection
    val moreLikeThisSourceLabel = when (moreLikeThisSource) {
        MoreLikeThisSource.TMDB -> stringResource(R.string.detail_more_like_this_powered_by_tmdb)
        MoreLikeThisSource.TRAKT -> stringResource(R.string.detail_more_like_this_powered_by_trakt)
        null -> null
    }
    val peopleTabItems = remember(
        hasEpisodesSection,
        episodesTabFocusRequester,
        hasMoreLikeThisSection,
        hasExtrasSection,
        hasDetailsSection,
        hasCastSection,
        hasRatingsSection,
        castTabFocusRequester,
        detailsTabFocusRequester,
        ratingsTabFocusRequester,
        moreLikeTabFocusRequester,
        trailerTabFocusRequester
    ) {
        buildList {
            if (hasEpisodesSection) {
                add(
                    PeopleTabItem(
                        tab = PeopleSectionTab.EPISODES,
                        label = strTabEpisodes,
                        focusRequester = episodesTabFocusRequester
                    )
                )
            }
            if (hasMoreLikeThisSection) {
                add(
                    PeopleTabItem(
                        tab = PeopleSectionTab.SUGGESTED,
                        label = strTabSuggested,
                        focusRequester = moreLikeTabFocusRequester
                    )
                )
            }
            if (hasCastSection) {
                add(
                    PeopleTabItem(
                        tab = PeopleSectionTab.CAST,
                        label = strTabCastCrew,
                        focusRequester = castTabFocusRequester
                    )
                )
            }
            if (hasExtrasSection) {
                add(
                    PeopleTabItem(
                        tab = PeopleSectionTab.EXTRAS,
                        label = strTabExtras,
                        focusRequester = trailerTabFocusRequester
                    )
                )
            }
            if (hasDetailsSection) {
                add(
                    PeopleTabItem(
                        tab = PeopleSectionTab.DETAILS,
                        label = strTabDetails,
                        focusRequester = detailsTabFocusRequester
                    )
                )
            }
            if (hasRatingsSection) {
                add(
                    PeopleTabItem(
                        tab = PeopleSectionTab.RATINGS,
                        label = strTabRatings,
                        focusRequester = ratingsTabFocusRequester
                    )
                )
            }
        }
    }
    val availablePeopleTabs = remember(peopleTabItems) { peopleTabItems.map { it.tab } }
    val visiblePeopleTabItems = peopleTabItems
    val hasVisiblePeopleSection = visiblePeopleTabItems.isNotEmpty()
    // The tab bar always shows (even with a single tab), as on Disney+.
    val hasVisiblePeopleTabs = hasVisiblePeopleSection
    val initialPeopleTab = availablePeopleTabs.firstOrNull() ?: PeopleSectionTab.RATINGS
    var activePeopleTab by rememberSaveable(meta.id) { mutableStateOf(initialPeopleTab) }
    // The list: the hero, the tab bar, then the open tab (Episodes: season tabs and episodes).
    val isEpisodesTabOpen = hasEpisodesSection && activePeopleTab == PeopleSectionTab.EPISODES
    /** Where the episodes row is in the page's list. */
    val episodesItemIndex = 1 + airingsRowCount + (if (hasVisiblePeopleTabs) 1 else 0) + (if (showSeasonTabs) 1 else 0)
    val commentsItemIndex = 1 + airingsRowCount + (if (hasVisiblePeopleTabs) 1 else 0) + when {
        !hasVisiblePeopleSection -> 0
        isEpisodesTabOpen -> (if (showSeasonTabs) 1 else 0) + 1
        else -> 1
    }
    var seasonOptionsDialogSeason by remember { mutableStateOf<Int?>(null) }
    // Tracks whether the initial auto-scroll to the "next to play" episode has fired.
    // Once it fires, no more auto-scrolls happen for the lifetime of this detail screen.
    var initialEpisodeScrollDone by remember(meta.id) { mutableStateOf(false) }
    val episodeFocusRequestersBySeason = remember(meta.id) { mutableMapOf<Int, MutableMap<String, FocusRequester>>() }
    val seasonEpisodeFocusRequesters = remember(selectedSeason, episodesForSeason) {
        val byEpisodeId = episodeFocusRequestersBySeason.getOrPut(selectedSeason) { mutableMapOf() }
        episodesForSeason.forEach { episode ->
            if (!byEpisodeId.containsKey(episode.id)) {
                byEpisodeId[episode.id] = FocusRequester()
            }
        }
        byEpisodeId.keys.retainAll(episodesForSeason.map { it.id }.toSet())
        byEpisodeId
    }
    val seasonDownFocusRequester = remember(selectedSeason, episodesForSeason, seasonEpisodeFocusRequesters, lastFocusedEpisodeIdBySeason[selectedSeason], nextToWatch, defaultSeriesVideo, pendingRestoreType, pendingRestoreEpisodeId) {
        val nextEpisodeId = if (pendingRestoreType == RestoreTarget.EPISODE) {
            null
        } else {
            nextToWatch?.nextVideoId
                ?: nextToWatch?.let { ntw -> episodesForSeason.firstOrNull { it.season == ntw.nextSeason && it.episode == ntw.nextEpisode }?.id }
                ?: defaultSeriesVideo?.id?.takeIf { defaultId -> episodesForSeason.any { it.id == defaultId } }
        }
        val preferredEpisodeId = lastFocusedEpisodeIdBySeason[selectedSeason]
            ?: nextEpisodeId?.takeIf { episodesForSeason.any { ep -> ep.id == it } }
        (preferredEpisodeId?.let { seasonEpisodeFocusRequesters[it] })
            ?: episodesForSeason.firstOrNull()?.id?.let { seasonEpisodeFocusRequesters[it] }
    }

    val commentsUpFocusRequester: FocusRequester? = when {
        hasVisiblePeopleSection -> when (activePeopleTab) {
            PeopleSectionTab.EPISODES -> seasonDownFocusRequester ?: heroPlayFocusRequester
            PeopleSectionTab.SUGGESTED -> moreLikeSectionFocusRequester
            // The tab's last row: its collection, else its videos, else its versions.
            PeopleSectionTab.EXTRAS -> when {
                collection.isNotEmpty() -> collectionSectionFocusRequester
                hasTrailerSection -> trailerSectionFocusRequester
                else -> editionsSectionFocusRequester
            }
            PeopleSectionTab.CAST -> castSectionFocusRequester
            // The company rows have no section requester: up from the comments finds them on its own.
            PeopleSectionTab.DETAILS -> null
            PeopleSectionTab.RATINGS -> ratingsGridFocusRequester
        }
        isSeries -> seasonDownFocusRequester ?: heroPlayFocusRequester
        else -> heroPlayFocusRequester
    }
    val canToggleEpisodeComments = isSeries && episodesForSeason.isNotEmpty()
    val commentsSelectedModeFocusRequester =
        if (commentsMode == CommentsMode.EPISODE) commentsEpisodeModeFocusRequester else commentsTitleModeFocusRequester
    // Down from the episodes: the comments, when they show.
    val episodesDownFocusRequester = if (shouldShowCommentsSection && canToggleEpisodeComments) commentsSelectedModeFocusRequester else null

    val visiblePeopleTabsList = visiblePeopleTabItems.map { it.tab }
    LaunchedEffect(visiblePeopleTabsList, pendingRestoreType) {
        if (visiblePeopleTabsList.isEmpty() || activePeopleTab in visiblePeopleTabsList) return@LaunchedEffect
        if (pendingRestoreType == RestoreTarget.MORE_LIKE_THIS ||
            pendingRestoreType == RestoreTarget.EPISODE ||
            pendingRestoreType == RestoreTarget.COLLECTION ||
            pendingRestoreType == RestoreTarget.CAST_MEMBER ||
            pendingRestoreType == RestoreTarget.COMPANY_OR_NETWORK
        ) {
            return@LaunchedEffect
        }
        activePeopleTab = visiblePeopleTabsList.first()
    }

    // Switch to the correct tab when restoring focus after navigation
    LaunchedEffect(restoreFocusToken, pendingRestoreType) {
        if (restoreFocusToken <= 0 || pendingRestoreType == null) return@LaunchedEffect
        restoreTabFor(pendingRestoreType)
            ?.takeIf { it in visiblePeopleTabsList }
            ?.let { activePeopleTab = it }
    }

    // Backdrop alpha for crossfade
    val backgroundColor = NuvioTheme.colors.Background

    // Pre-compute gradient brushes once

    // Stable hero play callback
    val heroPlayClick = remember(heroVideo, meta.id, onEpisodeClick, onPlayClick, isPlayEnabled) {
        {
            if (isPlayEnabled) markHeroRestore()
            if (heroVideo != null) {
                onEpisodeClick(heroVideo)
            } else {
                onPlayClick(meta.id)
            }
        }
    }
    val heroPlayManualClick = remember(heroVideo, meta.id, onEpisodeManualPlayClick, onPlayManuallyClick, isPlayEnabled) {
        {
            if (isPlayEnabled) markHeroRestore()
            if (heroVideo != null) {
                onEpisodeManualPlayClick(heroVideo)
            } else {
                onPlayManuallyClick(meta.id)
            }
        }
    }
    val heroPlayStartFromBeginningClick = remember(heroVideo, meta.id, onEpisodeStartFromBeginningClick, onPlayStartFromBeginningClick, isPlayEnabled) {
        {
            if (isPlayEnabled) markHeroRestore()
            if (heroVideo != null) {
                onEpisodeStartFromBeginningClick(heroVideo)
            } else {
                onPlayStartFromBeginningClick(meta.id)
            }
        }
    }
    val episodeClick = remember(onEpisodeClick, canPlayEpisode) {
        { video: Video ->
            if (canPlayEpisode(video)) markEpisodeRestore(video.id)
            onEpisodeClick(video)
        }
    }
    val episodeManualClick = remember(onEpisodeManualPlayClick, canPlayEpisode) {
        { video: Video ->
            if (canPlayEpisode(video)) markEpisodeRestore(video.id)
            onEpisodeManualPlayClick(video)
        }
    }
    val episodeCommentsClick = remember(
        onCommentsEpisodeSelected,
        shouldShowCommentsSection
    ) {
        { video: Video ->
            if (shouldShowCommentsSection) {
                onCommentsEpisodeSelected(video)
                commentsEntryFocusToken += 1
            }
            Unit
        }
    }

    LaunchedEffect(commentsEntryFocusToken, shouldShowCommentsSection, commentsItemIndex) {
        if (commentsEntryFocusToken <= 0 || !shouldShowCommentsSection) return@LaunchedEffect
        listState.animateScrollToItem(commentsItemIndex)
    }

    LaunchedEffect(
        pendingRestoreType,
        pendingRestoreEpisodeId,
        initialHeroFocusRequested,
        isTrailerPlaying
    ) {
        if (
            !initialHeroFocusRequested &&
            pendingRestoreType == null &&
            pendingRestoreEpisodeId == null &&
            !isTrailerPlaying
        ) {
            repeat(3) {
                if (initialHeroFocusRequested) return@repeat
                heroPlayFocusRequester.requestFocusAfterFrames()
                delay(80)
            }
        }
    }

    // Pre-compute screen dimensions to avoid BoxWithConstraints subcomposition overhead
    val configuration = LocalConfiguration.current
    val localContext = LocalContext.current
    val localDensity = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val screenWidthDp = remember(configuration) { configuration.screenWidthDp.dp }
    val screenHeightDp = remember(configuration) { configuration.screenHeightDp.dp }
    val backdropWidthPx = remember(screenWidthDp, localDensity) {
        with(localDensity) { screenWidthDp.roundToPx() }
    }
    val backdropHeightPx = remember(screenHeightDp, localDensity) {
        with(localDensity) { screenHeightDp.roundToPx() }
    }
    val hasHeroBackdrop = !heroBackdropUrl.isNullOrBlank()
    val seedBackdropUrl = heroBackdropUrl?.takeIf { it.isNotBlank() }
    val backdropDataUrl = meta.backdropUrl ?: meta.poster
    val shouldReuseSeedBackdrop = seedBackdropUrl != null && seedBackdropUrl == backdropDataUrl
    val shouldShowSeedBackdropUnderlay = seedBackdropUrl != null && !shouldReuseSeedBackdrop
    val heroBackdropRequest = remember(
        localContext,
        seedBackdropUrl,
        backdropWidthPx,
        backdropHeightPx
    ) {
        seedBackdropUrl?.let {
            ImageRequest.Builder(localContext)
                .data(it)
                .crossfade(false)
                .size(width = backdropWidthPx, height = backdropHeightPx)
                .build()
        }
    }
    val backdropRequest = remember(
        localContext,
        backdropDataUrl,
        shouldReuseSeedBackdrop,
        hasHeroBackdrop,
        heroBackdropRequest,
        backdropWidthPx,
        backdropHeightPx
    ) {
        if (shouldReuseSeedBackdrop && heroBackdropRequest != null) {
            heroBackdropRequest
        } else {
            ImageRequest.Builder(localContext)
                .data(backdropDataUrl)
                .apply { if (shouldShowSeedBackdropUnderlay) crossfade(400) else if (hasHeroBackdrop) crossfade(false) else crossfade(400) }
                .size(width = backdropWidthPx, height = backdropHeightPx)
                .build()
        }
    }

    val leftGradientBitmap = remember(backgroundColor, backdropWidthPx, backdropHeightPx, isRtl) {
        val w = backdropWidthPx.coerceAtLeast(1)
        val h = backdropHeightPx.coerceAtLeast(1)
        val transparent = backgroundColor.copy(alpha = 0f).toArgb()
        val bmp = android.graphics.Bitmap.createBitmap(w, 2, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val fadeWidth = w * 0.78f
        val shader = if (isRtl) {
            android.graphics.LinearGradient(
                w.toFloat(), 0f, w - fadeWidth, 0f,
                intArrayOf(
                    backgroundColor.copy(alpha = 1f).toArgb(),
                    backgroundColor.copy(alpha = 0.95f).toArgb(),
                    backgroundColor.copy(alpha = 0.84f).toArgb(),
                    backgroundColor.copy(alpha = 0.70f).toArgb(),
                    backgroundColor.copy(alpha = 0.52f).toArgb(),
                    backgroundColor.copy(alpha = 0.34f).toArgb(),
                    backgroundColor.copy(alpha = 0.18f).toArgb(),
                    backgroundColor.copy(alpha = 0.07f).toArgb(),
                    transparent
                ),
                floatArrayOf(0f, 0.10f, 0.22f, 0.36f, 0.52f, 0.66f, 0.78f, 0.90f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
        } else {
            android.graphics.LinearGradient(
                0f, 0f, fadeWidth, 0f,
                intArrayOf(
                    backgroundColor.copy(alpha = 1f).toArgb(),
                    backgroundColor.copy(alpha = 0.95f).toArgb(),
                    backgroundColor.copy(alpha = 0.84f).toArgb(),
                    backgroundColor.copy(alpha = 0.70f).toArgb(),
                    backgroundColor.copy(alpha = 0.52f).toArgb(),
                    backgroundColor.copy(alpha = 0.34f).toArgb(),
                    backgroundColor.copy(alpha = 0.18f).toArgb(),
                    backgroundColor.copy(alpha = 0.07f).toArgb(),
                    transparent
                ),
                floatArrayOf(0f, 0.10f, 0.22f, 0.36f, 0.52f, 0.66f, 0.78f, 0.90f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), 2f, android.graphics.Paint().apply {
            this.shader = shader
        })
        bmp.asImageBitmap()
    }
    val bottomGradientBitmap = remember(backgroundColor, backdropWidthPx, backdropHeightPx) {
        val w = backdropWidthPx.coerceAtLeast(1)
        val h = backdropHeightPx.coerceAtLeast(1)
        val transparent = backgroundColor.copy(alpha = 0f).toArgb()
        val bmp = android.graphics.Bitmap.createBitmap(2, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val startY = h * 0.38f
        val shader = android.graphics.LinearGradient(
            0f, startY, 0f, h.toFloat(),
            intArrayOf(
                transparent,
                backgroundColor.copy(alpha = 0.05f).toArgb(),
                backgroundColor.copy(alpha = 0.18f).toArgb(),
                backgroundColor.copy(alpha = 0.38f).toArgb(),
                backgroundColor.copy(alpha = 0.60f).toArgb(),
                backgroundColor.copy(alpha = 0.78f).toArgb(),
                backgroundColor.copy(alpha = 0.91f).toArgb(),
                backgroundColor.copy(alpha = 0.97f).toArgb(),
                backgroundColor.copy(alpha = 1f).toArgb()
            ),
            floatArrayOf(0f, 0.10f, 0.22f, 0.36f, 0.52f, 0.66f, 0.78f, 0.90f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, 2f, h.toFloat(), android.graphics.Paint().apply {
            this.shader = shader
        })
        bmp.asImageBitmap()
    }

    // Animated gradient alpha (moved outside subcomposition scope)

    // Always-composed bottom gradient alpha (avoids add/remove during scroll)

    // While the trailer plays, everything under the hero (the tabs, the rows) fades away.
    val belowHeroAlpha by animateFloatAsState(
        targetValue = if (isTrailerPlaying) 0f else 1f,
        animationSpec = tween(if (isTrailerPlaying) 300 else 600),
        label = "belowHeroAlpha"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Sticky background — backdrop or trailer
        BackdropLayer(
            backdropRequest = backdropRequest,
            heroBackdropRequest = if (shouldShowSeedBackdropUnderlay) heroBackdropRequest else null,
            trailerUrl = trailerUrl,
            trailerAudioUrl = trailerAudioUrl,
            isTrailerPlaying = isTrailerPlaying,
            isTrailerPaused = isTrailerPaused,
            showTrailerControls = showTrailerControls,
            trailerSeekToken = trailerSeekToken,
            trailerSeekDeltaMs = trailerSeekDeltaMs,
            onTrailerControlKey = onTrailerControlKey,
            onTrailerProgressChanged = onTrailerProgressChanged,
            onTrailerEnded = onTrailerEnded,
            isScrolledPastHero = isScrolledPastHero,
            leftGradient = leftGradientBitmap,
            bottomGradient = bottomGradientBitmap,
        )

        // Single scrollable column with hero + content
        val detailPageBringIntoViewSpec = remember(defaultBringIntoViewSpec, episodeRowFocus) {
            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            object : BringIntoViewSpec {
                override val scrollAnimationSpec: AnimationSpec<Float> =
                    defaultBringIntoViewSpec.scrollAnimationSpec

                override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                    if (episodeRowFocus.focused) {
                        keepFullyInView(offset, size, containerSize)
                    } else {
                        defaultBringIntoViewSpec.calculateScrollDistance(offset, size, containerSize)
                    }
            }
        }
        CompositionLocalProvider(
            LocalBringIntoViewSpec provides if (suppressRestoreBringIntoView) {
                restoreNoScrollBringIntoViewSpec
            } else {
                detailPageBringIntoViewSpec
            }
        ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .recompositionHighlighter()
                .onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    if (native.action == KeyEvent.ACTION_DOWN) {
                        when (native.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP,
                            KeyEvent.KEYCODE_DPAD_DOWN,
                            KeyEvent.KEYCODE_DPAD_LEFT,
                            KeyEvent.KEYCODE_DPAD_RIGHT -> lastDetailDpadKey = native.keyCode
                        }
                    }
                    false
                },
            state = listState
        ) {
            // Hero as first item in the lazy column
            item(key = "hero", contentType = "hero") {
                Box(modifier = Modifier.bringIntoViewResponder(heroNoScrollResponder)) {
                    HeroContentSection(
                        meta = meta,
                        nextEpisode = nextEpisode,
                        nextToWatch = nextToWatch,
                        onPlayClick = heroPlayClick,
                        isPlayEnabled = isPlayEnabled,
                        onPlayLongPress = if (isPlayEnabled && (showManualPlayOption || nextToWatch?.isResume == true)) {
                            { showHeroPlayOptionsDialog = true }
                        } else {
                            null
                        },
                        isInLibrary = isInLibrary,
                        onToggleLibrary = onToggleLibrary,
                        onLibraryLongPress = onLibraryLongPress,
                        isMovieWatched = isMovieWatched,
                        isMovieWatchedPending = isMovieWatchedPending,
                        onToggleMovieWatched = onToggleMovieWatched,
                        seriesDvr = rememberSeriesDvr(meta),
                        mdbListRatings = visibleMdbListRatings,
                        hideMetaInfoImdb = !showStandardOverallRatings,
                        tmdbRating = tmdbRating.takeIf { showStandardOverallRatings },
                        showFullReleaseDate = showFullReleaseDate,
                        trailerAvailable = trailerButtonEnabled && !trailerUrl.isNullOrBlank(),
                        onTrailerClick = onTrailerButtonClick,
                        hideLogoDuringTrailer = hideLogoDuringTrailer,
                        isTrailerPlaying = isTrailerPlaying,
                        playButtonFocusRequester = heroPlayFocusRequester,
                        onHeroActionFocused = {
                            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            }
                            initialHeroFocusRequested = true
                            if (pendingRestoreType != RestoreTarget.HERO) {
                                clearPendingRestore()
                            }
                        },
                        restorePlayFocusToken = (if (pendingRestoreType == RestoreTarget.HERO) restoreFocusToken else 0) +
                                restorePlayFocusAfterTrailerBackToken,
                        onPlayFocusRestored = {
                            onPlayButtonFocused()
                            initialHeroFocusRequested = true
                            clearPendingRestore()
                        },
                        onShowFullDescription = { showSynopsisOverlay = true }
                    )
                }
            }

            // A sports talk show: where it's on now and next in the Live TV guide.
            if (showAiringsActions != null) {
                item(key = "on_now_upcoming", contentType = "horizontal_row") {
                    // Hidden while the trailer plays, so only the video shows.
                    Box(modifier = Modifier.graphicsLayer { alpha = belowHeroAlpha }) {
                        ShowAiringsRow(
                            showName = meta.name,
                            fallbackImageUrl = meta.background ?: heroBackdropUrl ?: meta.poster,
                            actions = showAiringsActions,
                            rowFocusRequester = airingsRowFocusRequester,
                            upFocusRequester = heroPlayFocusRequester,
                            onHasCards = { airingsHaveCards = it }
                        )
                    }
                }
            }

            // The tab bar, right under the hero (Disney+): EPISODES  SUGGESTED  EXTRAS  DETAILS
            if (hasVisiblePeopleTabs) {
                item(key = "cast_more_like_tabs", contentType = "horizontal_row") {
                    // Hidden while the trailer plays, so only the video shows.
                    Box(modifier = Modifier.graphicsLayer { alpha = belowHeroAlpha }) {
                    PeopleSectionTabs(
                        activeTab = activePeopleTab,
                        tabs = visiblePeopleTabItems,
                        upFocusRequester = if (airingsHaveCards) airingsRowFocusRequester else heroPlayFocusRequester,
                        ratingsDownFocusRequester = ratingsContentFocusRequester,
                        episodesDownFocusRequester = if (showSeasonTabs) selectedSeasonFocusRequester else seasonDownFocusRequester,
                        onTabFocused = { tab ->
                            val lockedTab = restoreTabFor(pendingRestoreType)
                            if (lockedTab == null || tab == lockedTab) {
                                activePeopleTab = tab
                            }
                        }
                    )
                    }
                }
            }

            // Episodes tab: the season tabs, then the season's episodes
            val showEpisodesRow = isEpisodesTabOpen
            if (showSeasonTabs && isEpisodesTabOpen) {
                item(key = "season_tabs", contentType = "season_tabs") {
                    // Hidden while the trailer plays, so only the video shows.
                    Box(modifier = Modifier.graphicsLayer { alpha = belowHeroAlpha }) {
                    Box(modifier = Modifier.bringIntoViewResponder(detailRowBringIntoViewResponder)) {
                        SeasonTabs(
                            seasons = seasons,
                            selectedSeason = selectedSeason,
                            // RCTV (owner): the person picks the season: the page stops bringing
                            // back the one just played (it pulled every other pick back to it).
                            onSeasonSelected = { season ->
                                if (detailReturnEpisodeFocusRequest?.season != null) onDetailReturnEpisodeFocusConsumed()
                                onSeasonSelected(season)
                            },
                            onSeasonLongPress = { seasonOptionsDialogSeason = it },
                            selectedTabFocusRequester = selectedSeasonFocusRequester,
                            upFocusRequester = episodesTabFocusRequester,
                            downFocusRequester = seasonDownFocusRequester,
                            isFocusEnabled = pendingRestoreType != RestoreTarget.EPISODE
                        )
                    }
                    }
                }
            }
            if (showEpisodesRow) {
                item(key = "episodes_$selectedSeason", contentType = "episodes") {
                    // Hidden while the trailer plays, so only the video shows.
                    Box(modifier = Modifier.graphicsLayer { alpha = belowHeroAlpha }) {
                    val visibleEpisodeRestoreId = if (pendingRestoreType == RestoreTarget.EPISODE) {
                        resolveVisibleEpisodeRestoreId(
                            requestedId = pendingRestoreEpisodeId,
                            episodesForSeason = episodesForSeason,
                            nextVideoId = nextToWatch?.nextVideoId
                        )
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .onSizeChanged { episodeRowFocus.heightPx = it.height }
                            .onFocusChanged { episodeRowFocus.focused = it.hasFocus }
                            .bringIntoViewResponder(episodeRowStayVerticalResponder)
                    ) {
                        EpisodesRow(
                            episodes = episodesForSeason,
                            episodeProgressMap = episodeProgressMap,
                            episodeRatings = visibleEpisodeImdbRatings,
                            watchedEpisodes = watchedEpisodes,
                            episodeWatchedPendingKeys = episodeWatchedPendingKeys,
                            blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                            episodeOptionsOverlayStyle = episodeOptionsOverlayStyle,
                            posterCardCornerRadiusDp = posterCardCornerRadiusDp,
                            onEpisodeClick = episodeClick,
                            canPlayEpisode = canPlayEpisode,
                            onEpisodeManualPlayClick = episodeManualClick,
                            onEpisodeStartFromBeginningClick = { video ->
                                if (canPlayEpisode(video)) markEpisodeRestore(video.id)
                                onEpisodeStartFromBeginningClick(video)
                            },
                            showManualPlayOption = showManualPlayOption,
                            onToggleEpisodeWatched = onToggleEpisodeWatched,
                            onMarkSeasonWatched = onMarkSeasonWatched,
                            onMarkSeasonUnwatched = onMarkSeasonUnwatched,
                            isSeasonFullyWatched = isSeasonFullyWatched(selectedSeason),
                            selectedSeason = selectedSeason,
                            onOpenEpisodeComments = episodeCommentsClick,
                            showOpenEpisodeComments = shouldShowCommentsSection,
                            onMarkPreviousEpisodesWatched = onMarkPreviousEpisodesWatched,
                            upFocusRequester = if (showSeasonTabs) selectedSeasonFocusRequester else episodesTabFocusRequester,
                            downFocusRequester = episodesDownFocusRequester,
                            episodeFocusRequesters = seasonEpisodeFocusRequesters,
                            restoreEpisodeId = visibleEpisodeRestoreId,
                            restoreFocusToken = if (pendingRestoreType == RestoreTarget.EPISODE) restoreFocusToken else 0,
                            onRestoreFocusHandled = {
                                val isStaleEpisodeRestore =
                                    pendingRestoreType == RestoreTarget.EPISODE &&
                                        pendingRestoreEpisodeId != null &&
                                        visibleEpisodeRestoreId != null &&
                                        pendingRestoreEpisodeId != visibleEpisodeRestoreId
                                if (!isStaleEpisodeRestore) {
                                    clearPendingRestore()
                                }
                            },
                            onEpisodeFocused = { episodeId ->
                                lastFocusedEpisodeIdBySeason[selectedSeason] = episodeId
                                if (lastDetailDpadKey == KeyEvent.KEYCODE_DPAD_UP) {
                                    val episodeListItemIndex = episodesItemIndex
                                    val episodeItem = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == episodeListItemIndex }
                                    if (episodeItem == null || episodeItem.offset < 0) {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(episodeListItemIndex)
                                        }
                                    }
                                }
                            },
                            scrollToEpisodeId = if (lastFocusedEpisodeIdBySeason[selectedSeason] != null) {
                                null
                            } else if (!initialEpisodeScrollDone && pendingRestoreType != RestoreTarget.EPISODE) {
                                val ntwId = nextToWatch?.nextVideoId
                                    ?: nextToWatch?.let { ntw -> episodesForSeason.firstOrNull { it.season == ntw.nextSeason && it.episode == ntw.nextEpisode }?.id }
                                if (ntwId != null) {
                                    ntwId
                                } else if (nextToWatch != null) {
                                    // nextToWatch resolved but target is in a different season — mark done and fall through.
                                    initialEpisodeScrollDone = true
                                    defaultSeriesVideo?.id?.takeIf { defaultId -> episodesForSeason.any { it.id == defaultId } }
                                } else {
                                    // nextToWatch not yet calculated — emit null so LaunchedEffect waits.
                                    null
                                }
                            } else if (lastFocusedEpisodeIdBySeason[selectedSeason] == null && !initialEpisodeScrollDone && pendingRestoreType != RestoreTarget.EPISODE) {
                                // Initial scroll not yet done; fall back to default only if user hasn't focused anything yet.
                                defaultSeriesVideo?.id?.takeIf { defaultId -> episodesForSeason.any { it.id == defaultId } }
                            } else null,
                            onScrollToEpisodeHandled = {
                                initialEpisodeScrollDone = true
                            }
                        )
                    }
                    }
                }
        }

        // The open tab (Suggested, Extras, Details, Ratings); Episodes' rows are above.
        if (hasVisiblePeopleSection && !isEpisodesTabOpen) {
                item(key = "cast_or_more_like", contentType = "horizontal_row") {
                    // Hidden while the trailer plays, so only the video shows.
                    Box(modifier = Modifier.graphicsLayer { alpha = belowHeroAlpha }) {
                    val visiblePeopleTabsList = visiblePeopleTabItems.map { it.tab }
                    val visiblePeopleSection = if (hasVisiblePeopleTabs) {
                        activePeopleTab
                    } else {
                        visiblePeopleTabsList.first()
                    }
                    var castSectionHeightPx by remember { mutableIntStateOf(0) }
                    val castSectionHeight = with(LocalDensity.current) { castSectionHeightPx.toDp() }
                    val commentsDownFocusRequester = if (shouldShowCommentsSection && canToggleEpisodeComments) commentsSelectedModeFocusRequester else null

                    Crossfade(
                        targetState = visiblePeopleSection,
                        animationSpec = tween(durationMillis = 160),
                        label = "peopleSectionSwitch"
                    ) { section ->
                        when (section) {
                            // Suggested: titles like this one (TMDB / Trakt recommendations)
                            PeopleSectionTab.SUGGESTED -> {
                                MoreLikeThisSection(
                                    items = moreLikeThis,
                                    listState = moreLikeThisListState,
                                    sourceLabel = moreLikeThisSourceLabel,
                                    posterCardCornerRadius = posterCardCornerRadiusDp.dp,
                                    upFocusRequester = moreLikeTabFocusRequester,
                                    downFocusRequester = commentsDownFocusRequester,
                                    sectionFocusRequester = moreLikeSectionFocusRequester,
                                    restoreItemId = if (pendingRestoreType == RestoreTarget.MORE_LIKE_THIS) pendingRestoreMoreLikeItemId else null,
                                    restoreFocusToken = if (pendingRestoreType == RestoreTarget.MORE_LIKE_THIS) restoreFocusToken else 0,
                                    lastFocusedItemId = lastFocusedMoreLikeItemId,
                                    onLastFocusedItemIdChange = { lastFocusedMoreLikeItemId = it },
                                    onRestoreFocusHandled = {
                                        clearPendingRestore()
                                    },
                                    isItemWatched = { item -> relatedWatchedStatus["${item.id}|${item.apiType}"] == true },
                                    onItemFocused = {
                                        restorePinnedDetailPageIfNudge()
                                    },
                                    onItemClick = { item ->
                                        markMoreLikeThisRestore(item.id)
                                        onNavigateToDetail(item.id, item.apiType, null)
                                    },
                                    onItemLongPress = { item ->
                                        onPosterLongPress(item)
                                    }
                                )
                            }

                            // Extras: RCTV, the movie's other versions (Extended, Director's Cut); then
                            // every YouTube video of the title (trailers, teasers, clips, featurettes,
                            // behind the scenes...), then its collection.
                            PeopleSectionTab.EXTRAS -> {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (hasEditionsSection) {
                                        EditionsSection(
                                            editions = editions,
                                            image = meta.backdropUrl ?: meta.poster,
                                            posterCardCornerRadius = posterCardCornerRadiusDp.dp,
                                            upFocusRequester = trailerTabFocusRequester,
                                            sectionFocusRequester = editionsSectionFocusRequester,
                                            onEditionClick = onEditionClick
                                        )
                                    }
                                    if (hasTrailerSection) {
                                        TrailerSection(
                                            trailers = meta.trailers,
                                            posterCardCornerRadius = posterCardCornerRadiusDp.dp,
                                            upFocusRequester = if (hasEditionsSection) editionsSectionFocusRequester else trailerTabFocusRequester,
                                            sectionFocusRequester = trailerSectionFocusRequester,
                                            restoreTrailerId = if (restoreSharedTrailerFocusToken > 0) selectedSharedTrailer?.ytId else null,
                                            restoreFocusToken = restoreSharedTrailerFocusToken,
                                            onRestoreFocusHandled = onSharedTrailerFocusRestored,
                                            onTrailerClick = { trailer ->
                                                onSharedTrailerSelected(trailer)
                                            }
                                        )
                                    }
                                    if (collection.isNotEmpty()) {
                                        CollectionSection(
                                            items = collection,
                                            listState = collectionListState,
                                            title = collectionName ?: strTabCollection,
                                            posterCardCornerRadius = posterCardCornerRadiusDp.dp,
                                            upFocusRequester = when {
                                                hasTrailerSection -> trailerSectionFocusRequester
                                                hasEditionsSection -> editionsSectionFocusRequester
                                                else -> trailerTabFocusRequester
                                            },
                                            downFocusRequester = commentsDownFocusRequester,
                                            sectionFocusRequester = collectionSectionFocusRequester,
                                            restoreItemId = if (pendingRestoreType == RestoreTarget.COLLECTION) pendingRestoreCollectionItemId else null,
                                            restoreFocusToken = if (pendingRestoreType == RestoreTarget.COLLECTION) restoreFocusToken else 0,
                                            lastFocusedItemId = lastFocusedCollectionItemId,
                                            onLastFocusedItemIdChange = { lastFocusedCollectionItemId = it },
                                            onRestoreFocusHandled = {
                                                clearPendingRestore()
                                            },
                                            isItemWatched = { item -> relatedWatchedStatus["${item.id}|${item.apiType}"] == true },
                                            onItemFocused = {
                                                restorePinnedDetailPageIfNudge()
                                            },
                                            onItemClick = { item ->
                                                markCollectionRestore(item.id)
                                                onNavigateToDetail(item.id, item.apiType, null)
                                            },
                                            onItemLongPress = { item ->
                                                onPosterLongPress(item)
                                            }
                                        )
                                    }
                                }
                            }

                            // Cast & Crew (RCTV redesign: its own tab): the creators and the whole cast.
                            PeopleSectionTab.CAST -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onSizeChanged { castSectionHeightPx = it.height }
                                ) {
                                    if (hasCastSection) {
                                        CastSection(
                                            cast = normalCastMembers,
                                            listState = castRowListState,
                                            title = "",
                                            leadingCast = directorWriterMembers,
                                            upFocusRequester = castTabFocusRequester,
                                            downFocusRequester = commentsDownFocusRequester,
                                            sectionFocusRequester = castSectionFocusRequester,
                                            restorePersonId = if (pendingRestoreType == RestoreTarget.CAST_MEMBER) pendingRestoreCastPersonId else null,
                                            restoreFocusToken = if (pendingRestoreType == RestoreTarget.CAST_MEMBER) restoreFocusToken else 0,
                                            lastFocusedPersonKey = lastFocusedCastKey,
                                            onLastFocusedPersonKeyChange = { lastFocusedCastKey = it },
                                            onRestoreFocusHandled = {
                                                clearPendingRestore()
                                            },
                                            onCastMemberFocused = {
                                                restorePinnedDetailPageIfNudge()
                                            },
                                            onCastMemberClick = { member ->
                                                member.tmdbId?.let { id ->
                                                    markCastMemberRestore(id)
                                                    val preferCrew = member.character.equals("Creator", ignoreCase = true) ||
                                                        member.character.equals("Director", ignoreCase = true) ||
                                                        member.character.equals("Writer", ignoreCase = true)
                                                    onNavigateToCastDetail(id, member.name, preferCrew)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            // Details: who produced it (production companies, and a series' networks).
                            PeopleSectionTab.DETAILS -> {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // A series' networks first, then its production companies; a
                                    // movie's production companies first.
                                    val companyRows = if (isTvShow) {
                                        listOf("network" to meta.networks, "company" to meta.productionCompanies)
                                    } else {
                                        listOf("company" to meta.productionCompanies, "network" to meta.networks)
                                    }
                                    companyRows.forEach { (kind, companies) ->
                                        if (companies.isNotEmpty()) {
                                            CompanyLogosSection(
                                                title = stringResource(
                                                    if (kind == "network") R.string.detail_section_network else R.string.detail_section_production
                                                ),
                                                companies = companies,
                                                restoreCompanyId = if (companyRestoreToken > 0 && pendingRestoreType == RestoreTarget.COMPANY_OR_NETWORK) pendingRestoreCompanyId else null,
                                                restoreFocusToken = if (pendingRestoreType == RestoreTarget.COMPANY_OR_NETWORK) restoreFocusToken else 0,
                                                onRestoreFocusHandled = { clearPendingRestore() },
                                                onCompanyFocused = { overflow -> onCompanyRowFocused(overflow) },
                                                onCompanyClick = { company ->
                                                    company.tmdbId?.let { entityId ->
                                                        markCompanyRestore(entityId)
                                                        onNavigateToTmdbEntityBrowse(kind, entityId, company.name, meta.apiType)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Shown above as the season tabs and episodes rows.
                            PeopleSectionTab.EPISODES -> Unit

                            PeopleSectionTab.RATINGS -> {
                                EpisodeRatingsSection(
                                    episodes = meta.videos,
                                    ratings = visibleEpisodeImdbRatings,
                                    isLoading = isEpisodeRatingsLoading,
                                    error = episodeRatingsError,
                                    title = "",
                                    upFocusRequester = ratingsTabFocusRequester,
                                    downFocusRequester = commentsDownFocusRequester,
                                    firstItemFocusRequester = ratingsContentFocusRequester,
                                    ratingsGridFocusRequester = ratingsGridFocusRequester,
                                    modifier = Modifier.heightIn(min = castSectionHeight)
                                )
                            }
                        }
                    }
                    }
                }
            }

            if (shouldShowCommentsSection) {
                item(key = "trakt_comments", contentType = "horizontal_row") {
                    // Hidden while the trailer plays, so only the video shows.
                    Box(modifier = Modifier.graphicsLayer { alpha = belowHeroAlpha }) {
                    CommentsSection(
                        comments = comments,
                        commentsMode = commentsMode,
                        canToggleEpisodeComments = canToggleEpisodeComments,
                        titleModeFocusRequester = commentsTitleModeFocusRequester,
                        episodeModeFocusRequester = commentsEpisodeModeFocusRequester,
                        selectedEpisode = commentsEpisodeTarget,
                        allEpisodes = meta.videos.filter { it.season != null && it.episode != null },
                        selectedSeason = selectedSeason,
                        availableSeasons = seasons,
                        isLoading = isCommentsLoading,
                        isLoadingMore = isCommentsLoadingMore,
                        canLoadMore = canLoadMoreComments,
                        error = commentsError,
                        upFocusRequester = commentsUpFocusRequester,
                        entryFocusToken = commentsEntryFocusToken,
                        onEntryFocusHandled = {
                            commentsEntryFocusToken = 0
                        },
                        onRetry = onRetryComments,
                        onLoadMore = onLoadMoreComments,
                        onCommentsModeSelected = onCommentsModeSelected,
                        onEpisodeSelected = onCommentsEpisodeSelected,
                        onCommentClick = onCommentClick,
                        modifier = Modifier
                    )
                    }
                }
            }

        }
        }

        seasonOptionsDialogSeason?.let { season ->
            val hasPreviousSeasons = remember(season, seasons) {
                seasons.any { it != 0 && it < season }
            }
            SeasonOptionsDialog(
                season = season,
                isFullyWatched = isSeasonFullyWatched(season),
                hasPreviousSeasons = hasPreviousSeasons,
                onDismiss = { seasonOptionsDialogSeason = null },
                onMarkSeasonWatched = {
                    onMarkSeasonWatched(season)
                    seasonOptionsDialogSeason = null
                },
                onMarkSeasonUnwatched = {
                    onMarkSeasonUnwatched(season)
                    seasonOptionsDialogSeason = null
                },
                onMarkPreviousSeasonsWatched = {
                    onMarkPreviousSeasonsWatched(season)
                    seasonOptionsDialogSeason = null
                }
            )
        }

        if (showHeroPlayOptionsDialog && isPlayEnabled) {
            PlayManualOverrideDialog(
                title = meta.name,
                subtitle = nextToWatch?.displayText ?: stringResource(R.string.hero_play),
                onDismiss = { showHeroPlayOptionsDialog = false },
                showPlayManually = showManualPlayOption,
                onPlayManually = {
                    showHeroPlayOptionsDialog = false
                    heroPlayManualClick()
                },
                showStartFromBeginning = nextToWatch?.isResume == true,
                onStartFromBeginning = {
                    showHeroPlayOptionsDialog = false
                    heroPlayStartFromBeginningClick()
                }
            )
        }

        selectedComment?.let { review ->
            CommentOverlay(
                review = review,
                episode = if (commentsMode == CommentsMode.EPISODE) commentsEpisodeTarget else null,
                canNavigatePrevious = selectedCommentIndex > 0,
                canNavigateNext = selectedCommentIndex >= 0 && (
                    selectedCommentIndex < comments.lastIndex || canLoadMoreComments || isCommentsLoadingMore
                ),
                isLoadingNext = isCommentsLoadingMore,
                transitionDirection = commentOverlayDirection,
                onPrevious = onShowPreviousComment,
                onNext = onShowNextComment,
                onDismiss = onDismissCommentOverlay
            )
        }

        if (isSharedTrailerOverlayVisible) {
            SharedTrailerOverlay(
                title = selectedSharedTrailer?.name?.takeIf { it.isNotBlank() }
                    ?: selectedSharedTrailer?.type?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.detail_tab_trailer),
                trailerUrl = sharedTrailerUrl,
                trailerAudioUrl = sharedTrailerAudioUrl,
                isLoading = isSharedTrailerLoading,
                errorMessage = sharedTrailerErrorMessage,
                onDismiss = onDismissSharedTrailer,
                onRetry = onRetrySharedTrailer
            )
        }

        meta.description?.takeIf { showSynopsisOverlay && it.isNotBlank() }?.let { synopsis ->
            SynopsisOverlay(
                title = meta.name,
                description = synopsis,
                onDismiss = { showSynopsisOverlay = false }
            )
        }
    }
}

@Composable
private fun PlaybackHandoffBackdrop(backdropUrl: String?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!backdropUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val density = LocalDensity.current
            val configuration = LocalConfiguration.current
            val widthPx = remember(configuration, density) {
                with(density) { configuration.screenWidthDp.dp.roundToPx() }
            }
            val heightPx = remember(configuration, density) {
                with(density) { configuration.screenHeightDp.dp.roundToPx() }
            }
            val request = remember(context, backdropUrl, widthPx, heightPx) {
                ImageRequest.Builder(context)
                    .data(backdropUrl)
                    .crossfade(false)
                    .size(width = widthPx, height = heightPx)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd
            )
        }
    }
}

@Composable
private fun BackdropLayer(
    backdropRequest: ImageRequest,
    heroBackdropRequest: ImageRequest? = null,
    trailerUrl: String?,
    trailerAudioUrl: String?,
    isTrailerPlaying: Boolean,
    isTrailerPaused: Boolean = false,
    showTrailerControls: Boolean,
    trailerSeekToken: Int,
    trailerSeekDeltaMs: Long,
    onTrailerControlKey: (keyCode: Int, action: Int, repeatCount: Int) -> Boolean,
    onTrailerProgressChanged: (Long, Long) -> Unit,
    onTrailerEnded: () -> Unit,
    isScrolledPastHero: Boolean,
    leftGradient: ImageBitmap,
    bottomGradient: ImageBitmap,
) {
    var showHeroBackdropUnderlay by remember(heroBackdropRequest, backdropRequest) {
        mutableStateOf(heroBackdropRequest != null)
    }
    val backdropAlphaState = animateFloatAsState(
        targetValue = if (isTrailerPlaying) 0f else if (isScrolledPastHero) 0.15f else 1f,
        animationSpec = tween(durationMillis = if (isScrolledPastHero) 300 else 800),
        label = "backdropFade"
    )
    val gradientAlphaState = animateFloatAsState(
        targetValue = if (isTrailerPlaying || isScrolledPastHero) 0f else 1f,
        animationSpec = tween(durationMillis = if (isScrolledPastHero) 300 else 800),
        label = "gradientFade"
    )
    Box(modifier = Modifier.fillMaxSize()) {
        // Show hero backdrop from previous screen as persistent underlay
        // to prevent flash/re-render during navigation transition
        if (showHeroBackdropUnderlay && heroBackdropRequest != null) {
            AsyncImage(
                model = heroBackdropRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                alpha = backdropAlphaState.value,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopEnd
            )
        }
        AsyncImage(
            model = backdropRequest,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            alpha = backdropAlphaState.value,
            onSuccess = { showHeroBackdropUnderlay = false },
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopEnd
        )
        TrailerPlayer(
            trailerUrl = trailerUrl,
            trailerAudioUrl = trailerAudioUrl,
            isPlaying = isTrailerPlaying,
            isPaused = isTrailerPaused,
            seekRequestToken = if (showTrailerControls) trailerSeekToken else 0,
            seekDeltaMs = if (showTrailerControls) trailerSeekDeltaMs else 0L,
            onRemoteKey = onTrailerControlKey,
            onProgressChanged = onTrailerProgressChanged,
            onEnded = onTrailerEnded,
            modifier = Modifier.fillMaxSize(),
            // RCTV Smart Player: the page's menus fade while the trailer plays, so YouTube's
            // official player has nothing over it. A video its owner keeps off other sites just
            // ends (the owner's rule: never out to the YouTube app).
            youTubeAllowed = true,
            // RCTV (owner, 16 Dec): on a TV that can't draw video in a page, only the Trailer
            // button plays here (it fills the screen), so it goes straight to the screen.
            fullScreen = !com.nuvio.tv.core.device.DeviceClass.drawsVideoInPages()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    onDrawBehind {
                        if (gradientAlphaState.value > 0f) {
                            drawImage(
                                leftGradient,
                                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                                alpha = gradientAlphaState.value,
                                filterQuality = androidx.compose.ui.graphics.FilterQuality.Low
                            )
                        }
                    }
                }
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun PeopleSectionTabs(
    activeTab: PeopleSectionTab,
    tabs: List<PeopleTabItem>,
    upFocusRequester: FocusRequester? = null,
    ratingsDownFocusRequester: FocusRequester? = null,
    episodesDownFocusRequester: FocusRequester? = null,
    onTabFocused: (PeopleSectionTab) -> Unit
) {
    val defaultRequester = tabs.first().focusRequester
    val restorerRequester = tabs.firstOrNull { it.tab == activeTab }?.focusRequester ?: defaultRequester

    // RCTV redesign (owner's movie page): Suggested  Cast & Crew  Extras  Details, the open one
    // white with a royal blue line under it, the rest gray.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { item ->
            PeopleSectionTabButton(
                label = item.label,
                selected = activeTab == item.tab,
                focusRequester = item.focusRequester,
                activeFocusRequester = if (activeTab != item.tab) restorerRequester else null,
                upFocusRequester = upFocusRequester,
                downFocusRequester = when (item.tab) {
                    PeopleSectionTab.RATINGS -> ratingsDownFocusRequester
                    PeopleSectionTab.EPISODES -> episodesDownFocusRequester
                    else -> null
                },
                onFocused = { onTabFocused(item.tab) }
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PeopleSectionTabButton(
    label: String,
    selected: Boolean,
    focusRequester: FocusRequester,
    activeFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onFocused: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isFocused, selected) {
        if (isFocused && !selected && activeFocusRequester != null) {
            runCatching { activeFocusRequester.requestFocus() }
        }
    }

    Card(
        onClick = onFocused,
        modifier = Modifier
            .focusRequester(focusRequester)
            .focusProperties {
                if (upFocusRequester != null) {
                    up = upFocusRequester
                }
                if (downFocusRequester != null) {
                    down = downFocusRequester
                }
            }
            .onFocusChanged { state ->
                val focusedNow = state.isFocused
                isFocused = focusedNow
                if (focusedNow) {
                    onFocused()
                }
            },
        colors = CardDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent
        ),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(NuvioTheme.spacing.none, Color.Transparent),
                shape = RoundedCornerShape(NuvioTheme.radii.xl)
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.05f)
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .padding(horizontal = NuvioTheme.spacing.xxs, vertical = NuvioTheme.spacing.xxs),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                fontFamily = com.nuvio.tv.ui.theme.RctvDesign.BodyFont,
                fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.5.sp,
                maxLines = 1,
                color = when {
                    isFocused || selected -> Color.White
                    else -> com.nuvio.tv.ui.theme.RctvDesign.TextMuted
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            // The open tab's royal blue line (brighter while focused)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        color = when {
                            selected && isFocused -> com.nuvio.tv.ui.theme.RctvDesign.RoyalLight
                            selected -> com.nuvio.tv.ui.theme.RctvDesign.Royal
                            else -> Color.Transparent
                        },
                        shape = RoundedCornerShape(2.dp)
                    )
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibraryListPickerDialog(
    title: String,
    tabs: List<LibraryListTab>,
    membership: Map<String, Boolean>,
    isPending: Boolean,
    error: String?,
    onToggle: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val primaryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        primaryFocusRequester.requestFocus()
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = title,
        subtitle = stringResource(R.string.detail_lists_subtitle),
        width = 500.dp
    ) {
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFB6B6)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tabs, key = { it.key }) { tab ->
                val selected = membership[tab.key] == true
                val titleText = if (selected) "\u2713 ${tab.localizedMembershipTitle()}" else tab.localizedMembershipTitle()
                Button(
                    onClick = { onToggle(tab.key) },
                    enabled = !isPending,
                    modifier = if (tab.key == tabs.firstOrNull()?.key) {
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(primaryFocusRequester)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    colors = ButtonDefaults.colors(
                        containerColor = if (selected) NuvioTheme.colors.FocusBackground else NuvioTheme.colors.BackgroundCard,
                        contentColor = NuvioTheme.colors.TextPrimary
                    )
                ) {
                    Text(
                        text = titleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        HorizontalDivider(color = NuvioTheme.colors.Border, thickness = NuvioTheme.spacing.hairline)

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Button(
                onClick = onSave,
                enabled = !isPending,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) {
                Text(if (isPending) stringResource(R.string.action_saving) else stringResource(R.string.action_save))
            }
        }
    }
}

/** RCTV: whether an episode in the season's row has focus, and how tall the row is (card, name and story). */
private class EpisodeRowFocus {
    var focused: Boolean = false
    var heightPx: Int = 0
}

/** RCTV: moves the page only as much as needed to show all of it (nothing when it already shows). */
private fun keepFullyInView(offset: Float, size: Float, containerSize: Float): Float {
    val end = offset + size
    return when {
        offset >= 0f && end <= containerSize -> 0f
        offset < 0f || size > containerSize -> offset
        else -> end - containerSize
    }
}
