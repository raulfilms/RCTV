@file:OptIn(
    ExperimentalTvMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class
)

package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.ui.theme.NuvioMotion

import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import com.nuvio.tv.ui.theme.accentBrush

import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RawRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onPlaced
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.Tracks
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.core.player.LetterboxRenderPolicy
import com.nuvio.tv.core.player.PlayerWindowBackdrop
import com.nuvio.tv.ui.util.localizeEpisodeTitle
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.LibassRenderType
import com.nuvio.tv.data.local.SubtitleStyleSettings
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.components.LoadingIndicator
import android.text.format.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.media3.exoplayer.ExoPlayer
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import kotlin.math.abs

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel = hiltViewModel(),
    onBackPress: (currentVideoId: String?, currentSeason: Int?, currentEpisode: Int?, autoPlayEnabled: Boolean, playbackCompleted: Boolean) -> Unit,
    onPlaybackErrorBack: () -> Unit = { onBackPress(null, null, null, false, false) },
    onPlaybackEnded: ((nextVideoId: String?, nextSeason: Int?, nextEpisode: Int?, exitReason: PlayerExitReason?) -> Unit)? = null,
    onPlayRecommendation: (PostPlayRecommendation, manualSelection: Boolean) -> Unit = { _, _ -> },
    onOpenRecommendationDetails: (PostPlayRecommendation) -> Unit = {},
    /** Live TV: another channel chosen in the Networks row (its address already resolved). */
    onPlayLiveChannel: (com.nuvio.tv.domain.model.LiveTvChannel) -> Unit = {},
    /** Live TV: "More info" on what's on, or an episode from Episodes: its movie's or series' page. */
    onOpenLiveTitle: (itemId: String, itemType: String, season: Int?, episode: Int?) -> Unit = { _, _, _, _ -> },
    /** RCTV Live TV: "Watch From Beginning": what's on, from its sources. */
    onWatchLiveVod: (com.nuvio.tv.data.livetv.LiveVodTarget) -> Unit = {},
    /** RCTV Live TV: a movie chosen in More to Watch: it plays (as any movie, where it was left). */
    onPlayMoreToWatch: (com.nuvio.tv.data.livetv.LiveVodTarget) -> Unit = onWatchLiveVod,
    /**
     * RCTV (owner): a recorded program chosen in the live player's Catch Up: its recording's address,
     * the program's name and its channel.
     */
    onPlayCatchUp: (url: String, title: String, channel: com.nuvio.tv.domain.model.LiveTvChannel) -> Unit = { _, _, _ -> },
    liveTvViewModel: LiveTvPlayerViewModel = hiltViewModel(),
    gameCenterViewModel: LiveGameCenterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val postPlayRecommendationState by viewModel.postPlayRecommendationUiState.collectAsState()
    // RCTV (owner): the live picture kept on screen while the channel turns to its other version.
    val liveSwitchFrame by viewModel.controller.liveSwitchFrame.collectAsState()
    // RCTV (owner, smoothness): only whether it's live, never the position (it moves twice a
    // second): reading the position here redrew the whole player each time.
    val timelineIsLive by remember(viewModel) {
        viewModel.playbackTimeline.map { it.isLive }.distinctUntilChanged()
    }.collectAsState(initial = viewModel.playbackTimeline.value.isLive)
    val effectiveAutoplayEnabled by viewModel.effectiveAutoplayEnabled.collectAsState(initial = false)
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val containerFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val progressBarFocusRequester = remember { FocusRequester() }
    val episodesFocusRequester = remember { FocusRequester() }
    val streamsFocusRequester = remember { FocusRequester() }
    val sourceStreamsFocusRequester = remember { FocusRequester() }
    val skipIntroFocusRequester = remember { FocusRequester() }
    val streamInfoFocusRequester = remember { FocusRequester() }
    val postPlayRecommendationFocusRequester = remember { FocusRequester() }
    val postPlayRecommendationPlayerWindowFocusRequester = remember { FocusRequester() }
    var skipButtonActuallyVisible by remember { mutableStateOf(false) }
    var restoreStreamInfoFocus by remember { mutableStateOf(false) }
    var focusPlayAfterMoreBack by remember { mutableStateOf(false) }
    val nextEpisodeFocusRequester = remember { FocusRequester() }
    var subtitleDelayFocusTarget by remember { mutableStateOf(SubtitleDelayFocusTarget.SLIDER) }
    val subtitleDelayResetFocusRequester = remember { FocusRequester() }
    val subtitleDelaySyncLineFocusRequester = remember { FocusRequester() }
    var subtitleTimingConsumeNextConfirmKeyUp by remember { mutableStateOf(false) }
    var reportCodeVisible by remember { mutableStateOf(false) }
    var exitDispatched by remember { mutableStateOf(false) }
    // RCTV (owner, as YouTube TV): left with Back to go on playing behind the app (the Now Playing
    // banner): leaving the screen doesn't pause it (only the app going to the background does).
    val minimizedOnExit = remember { booleanArrayOf(false) }
    // RCTV (owner, 25 Dec 2026): a whole recording plays ([finishedRecording]): Back closes the
    // player, and back from the background it stays on the recording, never live.
    val playingFinishedRecording = remember { booleanArrayOf(false) }
    var externalHandoffInProgress by remember { mutableStateOf(false) }
    // RCTV movie controls: their Settings dialog; the movie is in the watchlist.
    var showMovieSettings by remember { mutableStateOf(false) }
    // The full audio screen (timing, boost) was opened from Settings, not the page.
    var audioSettingsOpen by remember { mutableStateOf(false) }
    val movieInWatchlist by viewModel.isInWatchlist.collectAsState()
    // RCTV Live TV: Left (a channel can't go back) offers "Watch From Beginning" in the middle of
    // the screen, when what's on is a movie or an episode the sources have.
    val isLiveTvChannel = uiState.contentType.equals("live", ignoreCase = true)
    // RCTV: opened for a game from Sports: its loading shows the two teams (taken once).
    // A channel switched to from Networks shows its own loading, not the game's.
    var gameMatchup by remember { mutableStateOf(LiveGameMatchup.take()) }
    // RCTV: the teams shown while the game's channel was found give way to the player's own, once
    // the page under them has faded out (the same picture: nothing seen changes).
    LaunchedEffect(Unit) {
        delay(GAME_TEAMS_HANDOFF_MS)
        GameOpening.hide()
    }
    // RCTV (Julio's TV: a game's channel opened and was gone in under a second): told in Sentry
    // when a game's player closes within seconds, with what closed it (never an address).
    val gameOpenedFor = remember { gameMatchup?.event }
    val stateAtClose by rememberUpdatedState(uiState)
    val exitedItself by rememberUpdatedState(exitDispatched)
    DisposableEffect(Unit) {
        val openedAt = android.os.SystemClock.elapsedRealtime()
        onDispose {
            val game = gameOpenedFor ?: return@onDispose
            val openMs = android.os.SystemClock.elapsedRealtime() - openedAt
            if (openMs >= GAME_CLOSED_RIGHT_AWAY_MS) return@onDispose
            com.nuvio.tv.core.diagnostics.GameLookupNotes.closedRightAway(
                game,
                mapOf(
                    "open_ms" to openMs.toString(),
                    "closed_by" to if (exitedItself) "the player (Back or its own exit)" else "another screen or the app",
                    "left_playing" to minimizedOnExit[0].toString(),
                    "error" to (stateAtClose.error != null).toString(),
                    "ended" to stateAtClose.playbackEnded.toString(),
                    "buffering" to stateAtClose.isBuffering.toString()
                )
            )
        }
    }
    // RCTV (owner): a La Liga or Champions League game can be watched in English or Spanish.
    var languageGame by remember {
        mutableStateOf(gameMatchup?.event?.takeIf { com.nuvio.tv.ui.screens.sports.SportsGameChannels.hasSpanish(it) })
    }
    var gameSpanish by remember { mutableStateOf(false) }
    val liveVod by liveTvViewModel.vod.collectAsState()
    // RCTV (owner): offered whenever TMDB has what's on (its movie or episode); the sources' page searches them all.
    // RCTV (owner, the DVR): a channel the provider records goes back through its own recording
    // instead (the real broadcast), so the sources' "Watch From Beginning" isn't offered on it.
    val earlyLiveGuide by liveTvViewModel.guide.collectAsState()
    val earlyRecordedDays = remember(earlyLiveGuide, uiState.title, uiState.logo) {
        liveTvViewModel.channelFor(uiState.title, uiState.logo, earlyLiveGuide)?.archiveDays ?: 0
    }
    val liveChannelRecorded = isLiveTvChannel && !earlyLiveGuide.isPreview && earlyRecordedDays > 0
    val liveVodOffered = isLiveTvChannel && liveVod != null && !liveChannelRecorded
    var liveVodPromptVisible by remember { mutableStateOf(false) }
    // RCTV (owner, the DVR): "Watch From Beginning / Watch Live" when a recorded channel opens mid-program.
    var dvrPromptVisible by remember { mutableStateOf(false) }

    val exitScope = androidx.compose.runtime.rememberCoroutineScope()
    val sessionContext = LocalContext.current
    val finishExit: () -> Unit = {
        val timeline = viewModel.playbackTimeline.value
        viewModel.stopAndRelease()
        val completed = postPlayRecommendationState.isVisible || uiState.playbackEnded ||
            (!timeline.isLive &&
                timeline.duration > 0L &&
                (timeline.currentPosition.toFloat() / timeline.duration.toFloat()) >= WatchProgress.COMPLETED_THRESHOLD)
        onBackPress(uiState.currentVideoId, uiState.currentSeason, uiState.currentEpisode, uiState.streamAutoPlayMode != StreamAutoPlayMode.MANUAL, completed)
    }
    val exitPlayer: () -> Unit = exitPlayer@{
        if (exitDispatched) return@exitPlayer
        exitDispatched = true
        // RCTV (owner, 25 Dec 2026: "Cierra el player"): a whole recording closes, back where it was
        // opened (no Now Playing bar, never its channel live); it resumes there the next time.
        if (playingFinishedRecording[0]) {
            finishExit()
            return@exitPlayer
        }
        // RCTV (owner, as YouTube TV): Back leaves it playing while the app is browsed, with the Now
        // Playing banner on top (choosing it comes back here, nothing restarted). Not when it can't
        // go on by itself: ended, an error, nothing playing yet, or the MPV engine (its picture
        // lives in its own view).
        if (canMinimizePlayback(viewModel, uiState, postPlayRecommendationState.isVisible)) {
            // RCTV (owner): a game shows as the game ("Saints at Panthers"), as in the player.
            val playingGameTitle = gameCenterViewModel.state.value.event
                ?.takeIf { uiState.contentType.equals("live", ignoreCase = true) }?.let(LiveGameTitle::of)
            val nowPlaying = nowPlayingOf(uiState, playingGameTitle ?: liveTvViewModel.program.value.program?.title, sessionContext)
            if (com.nuvio.tv.core.playback.PlaybackSession.minimize(store = null, nowPlaying = nowPlaying)) {
                minimizedOnExit[0] = true
                onBackPress(
                    uiState.currentVideoId,
                    uiState.currentSeason,
                    uiState.currentEpisode,
                    uiState.streamAutoPlayMode != StreamAutoPlayMode.MANUAL,
                    false
                )
                return@exitPlayer
            }
        }
        if (!isLiveTvChannel) {
            finishExit()
            return@exitPlayer
        }
        // RCTV (owner): back to the Guide, the channel goes on playing behind it, and its picture
        // never goes away: the last one stays there (a moment to read it) until it plays again.
        exitScope.launch {
            val frame = try {
                LiveFrameGrab.grab(viewModel.controller.exoPlayerView)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            runCatching { liveTvViewModel.noteLeaving(uiState.title, uiState.logo, frame) }
            finishExit()
        }
    }
    // Live TV: switching channels from the Networks row, and "More info" on what's on.
    val liveScope = androidx.compose.runtime.rememberCoroutineScope()
    val liveContext = LocalContext.current
    // RCTV (Networks): the channel switch being resolved; a newer choice cancels it.
    val liveSwitchJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    // RCTV (owner, 28 Dec 2026): the channel opened (or was switched to) at the end of the account's
    // recording of its show (live there): "Watch From Beginning" is still offered.
    val dvrLiveOnRecording = remember { booleanArrayOf(false) }
    // RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): the channel through the
    // account's VPS, opened ahead (as its show's recording ends) for the channel [timeShiftAheadFor].
    val timeShiftAhead = remember { arrayOfNulls<kotlinx.coroutines.Deferred<LiveDvrStart?>>(1) }
    val timeShiftAheadFor = remember { arrayOfNulls<String>(1) }
    // The channel through the VPS queued after the recording (its start, once it's joined).
    val timeShiftQueued = remember { arrayOfNulls<LiveDvrStart>(1) }
    /** [channel] through the account's VPS (the one opened ahead for it, else now); null: by itself. */
    val timeShiftFor: suspend (com.nuvio.tv.domain.model.LiveTvChannel) -> LiveDvrStart? = { channel ->
        val ahead = timeShiftAhead[0]?.takeIf { timeShiftAheadFor[0] == channel.id && !it.isCancelled }
        timeShiftAhead[0] = null
        timeShiftAheadFor[0] = null
        val opened = ahead?.let {
            try {
                it.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
        opened ?: liveTvViewModel.timeShiftStart(channel)
    }
    // ([inGame]: the game's next channel, or a version of it picked: the game goes on.)
    val openLiveChannel: (com.nuvio.tv.domain.model.LiveTvChannel, Boolean) -> Unit = switchLiveChannel@{ channel, inGame ->
        if (exitDispatched) return@switchLiveChannel
        liveSwitchJob[0]?.cancel()
        liveSwitchJob[0] = liveScope.launch {
            if (liveTvViewModel.guide.value.isPreview) {
                // The sample guide's channels open the player's design view, as before.
                val url = liveTvViewModel.playableUrl(channel)
                if (!exitDispatched) {
                    exitDispatched = true
                    viewModel.stopAndRelease()
                    onPlayLiveChannel(channel.copy(streamUrl = url))
                }
                return@launch
            }
            // RCTV: the channel plays in this same player (no new screen); a channel whose address
            // can't be had says so and the one playing goes on.
            val url = try {
                liveTvViewModel.playableUrl(channel).takeIf { it.isNotBlank() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (exitDispatched) return@launch
            if (url == null) {
                // RCTV redesign (owner): the player goes to that channel and says it isn't working
                // ("There's a problem with this channel."); Back leaves, as on any channel's error.
                gameMatchup = null
                languageGame = null
                liveTvViewModel.choosingChannel(channel)
                viewModel.showLiveChannelUnavailable(channel.name, channel.logoUrl)
                return@launch
            }
            if (!inGame) {
                gameMatchup = null
                languageGame = null
            }
            liveTvViewModel.choosingChannel(channel)
            // RCTV (owner, 28 Dec 2026): a channel whose show the account is recording plays from that
            // recording's end (live there), as when it's opened from the Guide.
            val cloudLive = try {
                liveTvViewModel.cloudLiveStart(channel)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (exitDispatched) return@launch
            if (cloudLive != null) {
                LiveDvrHandoff.pin(channel.id, cloudLive.recording.id, cloudLive.recording)
                liveTvViewModel.dvrPlayingRecording(channel, cloudLive.start)
                dvrLiveOnRecording[0] = true
                viewModel.playLiveRecording(
                    url = cloudLive.start.url,
                    name = channel.name,
                    logo = channel.logoUrl,
                    recording = true,
                    startPositionMs = 0L,
                    cloud = true,
                    recordingId = cloudLive.recording.id
                )
                return@launch
            }
            // RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): the channel through
            // the account's VPS, live (back up to 2 hours, forward, Go Live). What plays stops first
            // (never two connections); when the VPS can't, the channel plays by itself, as always.
            if (liveTvViewModel.timeShiftOn()) {
                viewModel.stopForLiveSwitch(channel.name, channel.logoUrl)
                val timeShift = timeShiftFor(channel)
                if (exitDispatched) return@launch
                if (timeShift != null) {
                    liveTvViewModel.dvrPlayingRecording(channel, timeShift)
                    viewModel.playLiveRecording(
                        url = timeShift.url,
                        name = channel.name,
                        logo = channel.logoUrl,
                        recording = true,
                        startPositionMs = 0L,
                        cloud = true
                    )
                    viewModel.followGameThroughVps(null, channel)
                    return@launch
                }
            }
            viewModel.switchLiveChannel(url, channel.name, channel.logoUrl)
        }
    }
    val switchLiveChannel: (com.nuvio.tv.domain.model.LiveTvChannel) -> Unit = { openLiveChannel(it, false) }
    // RCTV time-shift (owner, 1 Jan 2027): a game's next channel opens through the VPS too.
    val openGameChannel by rememberUpdatedState(openLiveChannel)
    DisposableEffect(viewModel) {
        viewModel.openGameChannelsWith { channel ->
            if (exitDispatched || !isLiveTvChannel || !liveTvViewModel.timeShiftOn()) {
                false
            } else {
                openGameChannel(channel, true)
                true
            }
        }
        onDispose { viewModel.openGameChannelsWith(null) }
    }
    // RCTV (owner): the game's audio: the same game on a channel in English or in Spanish.
    val sportsWatch: com.nuvio.tv.ui.screens.sports.SportsWatchViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    // RCTV (owner: he chose Spanish and nothing changed; the provider may not have it in Spanish):
    // the Spanish broadcast is looked for first, and the choice is offered only when there is one.
    var spanishBroadcast by remember { mutableStateOf<com.nuvio.tv.domain.model.LiveTvChannel?>(null) }
    LaunchedEffect(languageGame?.id) {
        spanishBroadcast = null
        val event = languageGame ?: return@LaunchedEffect
        // Once the game has started playing, so the look doesn't compete with its start.
        kotlinx.coroutines.delay(5_000L)
        val found = try {
            sportsWatch.liveChannelFor(event, spanish = true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        // Not the channel already playing (one of its versions).
        val playing = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(viewModel.uiState.value.currentStreamUrl.orEmpty())
        spanishBroadcast = found?.takeIf { it.streamUrl.isNotBlank() && it.streamUrl !in playing }
    }
    val chooseGameLanguage: (Boolean) -> Unit = { spanish ->
        languageGame?.let { event ->
            liveSwitchJob[0]?.cancel()
            liveSwitchJob[0] = liveScope.launch {
                val found = if (spanish && spanishBroadcast != null) spanishBroadcast else try {
                    sportsWatch.liveChannelFor(event, spanish)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (exitDispatched) return@launch
                if (found == null || found.streamUrl.isBlank()) {
                    com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                        liveContext,
                        liveContext.getString(if (spanish) R.string.player_live_no_spanish else R.string.player_live_no_english),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                gameSpanish = spanish
                liveTvViewModel.choosingChannel(found)
                viewModel.switchLiveChannel(found.streamUrl, found.name, found.logoUrl)
            }
        }
    }
    // RCTV (Networks): the channel on now; once it plays it goes first in the recent channels.
    val liveGuide by liveTvViewModel.guide.collectAsState()
    val dvrState by liveTvViewModel.dvr.collectAsState()
    val playingLiveChannel = remember(
        isLiveTvChannel, liveGuide, uiState.title, uiState.logo, dvrState.channelId, dvrState.recording, dvrState.cloud
    ) {
        if (isLiveTvChannel) liveTvViewModel.channelFor(uiState.title, uiState.logo, liveGuide) else null
    }
    LaunchedEffect(playingLiveChannel?.id, uiState.isPlaying) {
        val playing = playingLiveChannel ?: return@LaunchedEffect
        // A recording's own channel (not in the Guide) isn't one of the recent channels.
        if (uiState.isPlaying && playing.streamUrl.isNotBlank()) liveTvViewModel.noteWatched(playing)
    }
    // RCTV: long-press OK goes back to the channel watched before (and again, back here).
    // The OK press being timed: when it went down (0: none) and whether it was already held long.
    val liveOkPress = remember { longArrayOf(0L, 0L) }
    val switchToPreviousChannel: () -> Unit = {
        liveTvViewModel.previousChannel(playingLiveChannel)?.let(switchLiveChannel)
    }
    // RCTV (game center, as YouTube TV): the live game's stats and the league's other games beside
    // the video. The game: the one opened from Sports, or else the one the channel's program is.
    var showGameCenter by remember { mutableStateOf(false) }
    val gameCenterState by gameCenterViewModel.state.collectAsState()
    // RCTV (owner): with the game center open, Left from Scores (or a card) goes to the video, which
    // shows a frame; OK on it, the game full screen again; Right, back to the panel's tab.
    val gameCenterVideoFocus = remember { FocusRequester() }
    var gameCenterVideoFocused by remember { mutableStateOf(false) }
    var gameCenterTabSignal by remember { mutableStateOf(0) }
    // RCTV (owner): the minute only (what's on changes by the minute): the whole player isn't
    // redrawn each time the clock ticks.
    val liveMinute by remember(liveTvViewModel) {
        liveTvViewModel.nowMs
            .map { it / 60_000L }
            .distinctUntilChanged()
    }.collectAsState(initial = System.currentTimeMillis() / 60_000L)

    // RCTV (owner, the DVR as YouTube TV's): a channel the IPTV provider records (catch-up) plays
    // like a recording: it goes back and forward, pauses, starts a program over, and goes back live.
    // RCTV Cloud DVR: so does a channel whose show on now the account is recording: going back goes
    // into that recording, and forward (or Go Live) comes back to the channel live.
    val cloudRecordings by liveTvViewModel.cloudRecordings.collectAsState()
    val dvrCloudNow = remember(playingLiveChannel?.id, liveGuide, liveMinute, cloudRecordings) {
        playingLiveChannel?.let { liveTvViewModel.cloudRecordingAt(it, System.currentTimeMillis()) }
    }
    // RCTV (owner, 23 Dec 2026: "le doy a tu library… y automáticamente en el player donde yo estoy
    // viendo el juego… puedo ir para atrás… que salga un aviso pequeño, recording, you can go back now"):
    // what was added to the Library from this TV (here or anywhere) is recording and this channel can
    // go back in it: said once, bottom right, full screen only (it waits while the controls are open).
    // RCTV (owner, 23 Dec 2026, voice: "record this" / "graba esto"): what's on this channel, as its ⊕.
    if (com.nuvio.tv.core.voice.VoiceControl.ENABLED && isLiveTvChannel) {
        val channelForVoice by rememberUpdatedState(playingLiveChannel)
        LaunchedEffect(liveTvViewModel) {
            com.nuvio.tv.core.voice.VoiceRecordThis.requests.collect { liveTvViewModel.recordWhatsOn(channelForVoice) }
        }
    }
    val cloudStartedNow by liveTvViewModel.cloudStartedNow.collectAsState()
    var recordingNoticeFor by remember { mutableStateOf<String?>(null) }
    var recordingNoticeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(dvrCloudNow?.id, cloudStartedNow) {
        val id = dvrCloudNow?.id ?: return@LaunchedEffect
        if (liveTvViewModel.takeRecordingStarted(id)) recordingNoticeFor = playingLiveChannel?.id
    }
    LaunchedEffect(recordingNoticeFor, playingLiveChannel?.id, uiState.showControls) {
        val forChannel = recordingNoticeFor
        val onChannel = playingLiveChannel?.id
        if (forChannel == null || uiState.showControls || onChannel == null) {
            recordingNoticeVisible = false
            return@LaunchedEffect
        }
        if (forChannel != onChannel) {
            // Another channel now: not said there.
            recordingNoticeVisible = false
            recordingNoticeFor = null
            return@LaunchedEffect
        }
        recordingNoticeVisible = true
        kotlinx.coroutines.delay(RECORDING_NOTICE_MS)
        recordingNoticeVisible = false
        recordingNoticeFor = null
    }
    val dvrChannel = playingLiveChannel?.takeIf {
        // RCTV (owner, 22 Dec): the account's recording playing has its whole control (back, forward,
        // pause, start over) also while the Guide loads: it doesn't need the Guide.
        val ownRecording = dvrState.cloud && dvrState.recording && dvrState.channelId == it.id
        (!liveGuide.isPreview || ownRecording) && (it.archiveDays > 0 || dvrCloudNow != null || ownRecording ||
            // RCTV (owner, 17 Dec): a finished recording chosen anywhere: its channel plays it.
            LiveDvrHandoff.hasPendingRecording(it.id))
    }
    val dvrRecording = dvrChannel != null && dvrState.recording && dvrState.channelId == dvrChannel.id
    // RCTV (owner, 18 Dec: "tiene que ponerlo inmediatamente… yo no quiero el nombre [del canal]"):
    // the recorded show playing (or about to): its name, episode and picture from the first moment,
    // without waiting for the Guide, never the channel's name. Only while that same recording plays
    // (live, or another recording on the timeline, is the Guide's again).
    val recordedShow = LiveDvrHandoff.showing?.takeIf { show ->
        isLiveTvChannel && if (dvrState.recording) {
            dvrState.cloud && !dvrState.timeShift && dvrState.segmentStartMs == show.recordedFromMs
        } else {
            LiveDvrHandoff.isOpening(viewModel.initialStreamUrl)
        }
    }
    // RCTV (owner, 25 Dec 2026: "Si está grabado completo, ya tú no vas a ver el canal... vas a ver lo
    // que está grabado. Y se acabó"): the recording opened plays and is whole (not on anymore): only
    // it shows: no Go Live or LIVE, its channel not "Playing" in Networks (the channels stay), its
    // name and its own time (watched / total); Back closes the player. One still recording keeps live.
    val finishedRecording = recordedShow?.takeIf {
        dvrState.recording && dvrState.cloud && dvrState.segmentEndMs != Long.MAX_VALUE &&
            dvrState.segmentEndMs in 1..System.currentTimeMillis()
    }
    playingFinishedRecording[0] = finishedRecording != null
    val recordedShowProgram = remember(recordedShow?.id) {
        recordedShow?.let { show ->
            com.nuvio.tv.domain.model.EpgProgram(
                channelId = "",
                title = show.title,
                subtitle = show.subtitle.takeIf { it.isNotBlank() },
                startMs = show.startMs,
                endMs = show.endMs,
                imageUrl = show.imageUrl
            )
        }
    }
    val recordedShowContext = LocalContext.current
    val recordedShowArt by androidx.compose.runtime.produceState<com.nuvio.tv.ui.screens.livetv.GuideProgramArt?>(null, recordedShowProgram) {
        value = recordedShowProgram?.let { program ->
            runCatching {
                dagger.hilt.android.EntryPointAccessors
                    .fromApplication(recordedShowContext.applicationContext, com.nuvio.tv.ui.components.ProgramArtEntryPoint::class.java)
                    .programArt()
                    .programArt(program)
            }.getOrNull()
        }
    }
    // Where the timeline was moved to (it plays there a moment after letting go).
    var dvrPreviewMs by remember { mutableStateOf<Long?>(null) }
    // [0]: the wait before a moved timeline plays; [1]: the recording (or live) being opened.
    val dvrJobs = remember { arrayOfNulls<kotlinx.coroutines.Job>(2) }
    // The live stream was paused at this real time (0: it wasn't).
    val dvrPausedLiveAt = remember { longArrayOf(0L) }
    // The program "Watch From Beginning / Watch Live" was last offered for.
    var dvrOfferedFor by remember { mutableStateOf<String?>(null) }
    // RCTV (owner: "Resume from last watch"): where this profile left that program's recording.
    var dvrResumeAtMs by remember { mutableStateOf<Long?>(null) }
    // RCTV time-shift: the next Go Live plays the channel by itself (it failed through the VPS).
    val dvrTimeShiftGaveUp = remember { booleanArrayOf(false) }
    // RCTV time-shift (owner, 1 Jan 2027): a channel through the VPS plays some seconds behind now and is
    // live all the same, until the person pauses it or moves it back (LivePoint).
    val livePoint = remember(dvrState.channelId, dvrState.timeShift) { LivePoint() }
    /** The real time playing now (now when live); read when needed, never watched. */
    val dvrPositionNow: () -> Long = {
        val state = liveTvViewModel.dvr.value
        if (state.recording) state.segmentStartMs + viewModel.playbackTimeline.value.currentPosition
        else System.currentTimeMillis()
    }
    val dvrGoLive: () -> Unit = dvrGoLive@{
        // RCTV (owner, 28 Dec 2026: "que siga el rolo", as YouTube TV): the account's recording of the
        // show still being recorded: live is its end. Nothing loads, nothing jumps, no connection is
        // used, and the show keeps its name; the channel comes once the show is over (its recording
        // ends: the live queued behind it, or the switch below).
        val recordingState = liveTvViewModel.dvr.value
        // (A channel through the VPS that failed is opened again below, not just moved to its end.)
        if (recordingState.cloud && recordingState.recording && viewModel.recordingStillGrowing() &&
            !(recordingState.timeShift && viewModel.uiState.value.error != null)
        ) {
            val length = viewModel.playbackTimeline.value.duration
            if (length > 0L) {
                dvrJobs[0]?.cancel()
                dvrPreviewMs = null
                if (recordingState.timeShift) {
                    // RCTV (owner, 1 Jan 2027): live keeps its seconds of reserve.
                    val target = livePoint.goLive(
                        atMs = android.os.SystemClock.elapsedRealtime(),
                        positionMs = viewModel.playbackTimeline.value.currentPosition,
                        lengthMs = length,
                        behindMs = System.currentTimeMillis() - dvrPositionNow()
                    )
                    viewModel.onEvent(PlayerEvent.OnSeekTo(target))
                    return@dvrGoLive
                }
                viewModel.onEvent(PlayerEvent.OnSeekTo((length - DVR_CLOUD_EDGE_MS).coerceAtLeast(0L)))
                return@dvrGoLive
            }
        }
        // RCTV (owner, 22 Dec: "pasa sola al canal en vivo, no se cambia de reproductor… seamless"):
        // live is the Guide's channel; a recording's own channel (not in the Guide) has no live.
        val channel = dvrChannel?.let { recordingOn ->
            if (recordingOn.streamUrl.isNotBlank()) recordingOn
            else liveGuide.channels.firstOrNull { it.id == recordingOn.id }
                ?: liveGuide.channels.firstOrNull { it.name == recordingOn.name }
        } ?: run {
            // No live to go to: the last of what's recorded so far (it goes on as more comes in).
            val length = viewModel.playbackTimeline.value.duration
            if (dvrState.cloud && dvrState.recording && length > 0L) {
                viewModel.onEvent(PlayerEvent.OnSeekTo((length - DVR_CLOUD_EDGE_MS).coerceAtLeast(0L)))
            }
            return@dvrGoLive
        }
        dvrJobs[0]?.cancel()
        dvrPreviewMs = null
        dvrJobs[1]?.cancel()
        dvrJobs[1] = liveScope.launch {
            // RCTV time-shift (owner, 29 Dec 2026): live is the channel through the account's VPS (what
            // plays stops first: never two connections); when the VPS can't, by itself, as always.
            if (liveTvViewModel.timeShiftOn() && !dvrTimeShiftGaveUp[0]) {
                viewModel.stopForLiveSwitch(channel.name, channel.logoUrl)
                val timeShift = timeShiftFor(channel)
                if (exitDispatched) return@launch
                if (timeShift != null) {
                    liveTvViewModel.dvrPlayingRecording(channel, timeShift)
                    viewModel.playLiveRecording(
                        url = timeShift.url,
                        name = channel.name,
                        logo = channel.logoUrl,
                        recording = true,
                        startPositionMs = 0L,
                        cloud = true
                    )
                    viewModel.followGameThroughVps(null, channel)
                    return@launch
                }
            }
            dvrTimeShiftGaveUp[0] = false
            val url = try {
                liveTvViewModel.playableUrl(channel).takeIf { it.isNotBlank() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: return@launch
            if (exitDispatched) return@launch
            liveTvViewModel.dvrPlayingLive(channel)
            viewModel.playLiveRecording(url, channel.name, channel.logoUrl, recording = false)
        }
    }
    // [orLive]: when nothing has that moment, live (the end of the account's recording).
    val dvrPlayAtOrLive: (Long, Boolean) -> Unit = dvrPlayAt@{ targetMs, orLive ->
        val channel = dvrChannel ?: return@dvrPlayAt
        dvrJobs[0]?.cancel()
        dvrPreviewMs = null
        dvrPausedLiveAt[0] = 0L
        val state = liveTvViewModel.dvr.value
        val recordingNow = state.recording && state.channelId == channel.id
        val isLive = if (recordingNow && state.timeShift) {
            livePoint.isLiveAt(targetMs, System.currentTimeMillis())
        } else {
            targetMs >= System.currentTimeMillis() - DVR_LIVE_EDGE_MS
        }
        if (isLive) {
            if (recordingNow) dvrGoLive()
            return@dvrPlayAt
        }
        val playedLengthMs = viewModel.playbackTimeline.value.duration
        // The account's recording is a little behind live: up to its end is live.
        if (recordingNow && state.cloud && state.segmentEndMs == Long.MAX_VALUE && playedLengthMs > 0L &&
            targetMs >= state.segmentStartMs + playedLengthMs - DVR_CLOUD_EDGE_MS
        ) {
            dvrGoLive()
            return@dvrPlayAt
        }
        // Inside the part of the recording already playing: just there.
        if (recordingNow && playedLengthMs > 0L && targetMs >= state.segmentStartMs &&
            targetMs < state.segmentStartMs + playedLengthMs - 3_000L
        ) {
            viewModel.onEvent(PlayerEvent.OnSeekTo(targetMs - state.segmentStartMs))
            return@dvrPlayAt
        }
        dvrJobs[1]?.cancel()
        dvrJobs[1] = liveScope.launch {
            val start = liveTvViewModel.dvrStart(channel, targetMs)
            if (exitDispatched) return@launch
            if (start == null && orLive) {
                dvrGoLive()
                return@launch
            }
            if (start == null) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                    liveContext,
                    liveContext.getString(R.string.player_live_dvr_unavailable),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            liveTvViewModel.dvrPlayingRecording(channel, start)
            viewModel.playLiveRecording(
                url = start.url,
                name = channel.name,
                logo = channel.logoUrl,
                recording = true,
                startPositionMs = start.startPositionMs,
                cloud = start.cloud,
                recordingId = start.recordingId
            )
        }
    }
    val dvrPlayAt: (Long) -> Unit = { targetMs -> dvrPlayAtOrLive(targetMs, false) }
    // RCTV Key Plays (owner, 23 Dec 2026: "Catch up with key plays… key play 1, key play 2, key play
    // 3… hasta que el juego esté en vivo, bam, live"): catching up through the recorded game's key
    // plays, each whole, one after another; right is the next, left the one before.
    var keyPlaysRun by remember { mutableStateOf<KeyPlaysRun?>(null) }
    var keyPlaysGame by remember { mutableStateOf<LiveGameKeyPlays?>(null) }
    // The channel it's catching up on, and when the player was last sent to a play (elapsed time).
    var keyPlaysChannelId by remember { mutableStateOf<String?>(null) }
    val keyPlaysSentAt = remember { longArrayOf(0L) }
    val keyPlaysGoTo: (KeyPlaysRun) -> Unit = { run ->
        keyPlaysRun = run
        keyPlaysSentAt[0] = android.os.SystemClock.elapsedRealtime()
        run.current?.let { dvrPlayAt(it.startAtMs) }
    }
    // RCTV Key Plays tab (owner, 23 Dec 2026): one play chosen there plays, then back to where it was
    // (Long.MAX_VALUE: live).
    var keyPlaysReturnTo by remember { mutableStateOf<Long?>(null) }
    val keyPlaysStop: () -> Unit = {
        keyPlaysRun = null
        keyPlaysGame = null
        keyPlaysChannelId = null
        keyPlaysReturnTo = null
    }
    // No play after: live (the game was on), else (owner: "para y vuelve a la página del juego") the
    // player closes, back to where the game was opened.
    val keyPlaysFinish: () -> Unit = finish@{
        val back = keyPlaysReturnTo
        if (back != null) {
            keyPlaysStop()
            if (back == Long.MAX_VALUE) dvrGoLive() else dvrPlayAt(back)
            return@finish
        }
        val wasOn = keyPlaysGame?.recording == true
        keyPlaysStop()
        if (wasOn) {
            dvrGoLive()
        } else if (!exitDispatched) {
            exitDispatched = true
            finishExit()
        }
    }
    // From the real time [fromMs] on [channel]; [there]: the player is already at its first play.
    val keyPlaysStart: (com.nuvio.tv.domain.model.LiveTvChannel, Long, Boolean) -> Unit = { channel, fromMs, there ->
        liveScope.launch {
            val game = liveTvViewModel.cloudKeyPlays(channel, fromMs, force = true) ?: return@launch
            val run = KeyPlaysRun.from(game.recordingId, game.moments, fromMs) ?: return@launch
            if (exitDispatched) return@launch
            keyPlaysGame = game
            keyPlaysChannelId = channel.id
            if (there) {
                keyPlaysRun = run
                keyPlaysSentAt[0] = android.os.SystemClock.elapsedRealtime()
            } else {
                keyPlaysGoTo(run)
            }
        }
    }
    val keyPlaysChannel by rememberUpdatedState(dvrChannel)
    val keyPlaysGoToNow by rememberUpdatedState(keyPlaysGoTo)
    val keyPlaysFinishNow by rememberUpdatedState(keyPlaysFinish)
    LaunchedEffect(keyPlaysRun?.recordingId) {
        if (keyPlaysRun == null) return@LaunchedEffect
        var refreshedAt = android.os.SystemClock.elapsedRealtime()
        while (true) {
            kotlinx.coroutines.delay(KEYPLAYS_TICK_MS)
            val run = keyPlaysRun ?: break
            val moment = run.current ?: break
            // The timeline moved by hand: it plays from there first.
            if (dvrPreviewMs != null) continue
            val position = dvrPositionNow()
            val now = android.os.SystemClock.elapsedRealtime()
            // Sent to a play: it's still getting there.
            if (now - keyPlaysSentAt[0] < KEYPLAYS_ARRIVE_WAIT_MS && !KeyPlaysRun.reached(moment, position)) continue
            // The game still on: the plays the recorder found since ("que se vaya siempre updating").
            val game = keyPlaysGame
            if (game != null && game.recording && keyPlaysReturnTo == null &&
                now - refreshedAt >= com.nuvio.tv.data.dvr.DvrKeyPlays.REFRESH_MS
            ) {
                refreshedAt = now
                val fresh = keyPlaysChannel?.let { liveTvViewModel.cloudKeyPlays(it, moment.startAtMs) }
                val current = keyPlaysRun
                if (fresh != null && current != null && fresh.recordingId == current.recordingId) {
                    // Caught up as a game on: done is live, also when it ended meanwhile.
                    keyPlaysGame = fresh.copy(recording = true)
                    keyPlaysRun = current.withMoments(fresh.moments)
                    continue
                }
            }
            when (val step = run.step(position)) {
                KeyPlaysRun.Step.Keep -> Unit
                is KeyPlaysRun.Step.Play -> keyPlaysGoToNow(step.run)
                KeyPlaysRun.Step.Done -> {
                    keyPlaysFinishNow()
                    break
                }
            }
        }
    }
    // Another channel: catching up stops.
    LaunchedEffect(playingLiveChannel?.id) {
        val on = keyPlaysChannelId ?: return@LaunchedEffect
        val playing = playingLiveChannel?.id ?: return@LaunchedEffect
        if (playing != on) keyPlaysStop()
    }
    // RCTV Key Plays tab (owner, 23 Dec 2026, YouTube TV; only recorded games): the game the account
    // records on this channel, and the plays that have played here (hidden until then).
    var keyPlaysTabGame by remember { mutableStateOf<LiveGameKeyPlays?>(null) }
    var keyPlaysSeenVersion by remember { mutableStateOf(0) }
    LaunchedEffect(dvrChannel?.id) {
        keyPlaysTabGame = null
        val channel = dvrChannel ?: return@LaunchedEffect
        if (!com.nuvio.tv.data.dvr.KeyPlaysFeature.ENABLED) return@LaunchedEffect
        var askedAt = 0L
        while (true) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (askedAt == 0L || now - askedAt >= com.nuvio.tv.data.dvr.DvrKeyPlays.REFRESH_MS) {
                askedAt = now
                keyPlaysTabGame = try {
                    liveTvViewModel.cloudKeyPlays(channel, dvrPositionNow())
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    keyPlaysTabGame
                }
            }
            keyPlaysTabGame?.let { game ->
                if (KeyPlaysSeen.mark(game.recordingId, KeyPlaysTabState.playingAt(game.moments, dvrPositionNow()))) {
                    keyPlaysSeenVersion++
                }
            }
            kotlinx.coroutines.delay(KEYPLAYS_SEEN_TICK_MS)
        }
    }
    // Right is the next play, left the one before (the last one's next: done).
    val keyPlaysJump: (Boolean) -> Unit = { forward ->
        keyPlaysRun?.let { run ->
            val next = if (forward) run.next() else run.previous()
            if (next == null) keyPlaysFinish() else keyPlaysGoTo(next)
        }
    }
    val dvrScrub: (Long) -> Unit = dvrScrub@{ deltaMs ->
        val channel = dvrChannel ?: return@dvrScrub
        // RCTV (owner, 24 Dec 2026: no "Exit Key Plays" button): the timeline moved by hand leaves the
        // key plays; it plays on from there, as any recording.
        if (keyPlaysRun != null) keyPlaysStop()
        // (Through the VPS, live is its reserve behind now.)
        val now = liveTvViewModel.dvr.value.let { state ->
            val behind = if (state.timeShift && state.recording && state.channelId == channel.id) livePoint.delayMs else 0L
            System.currentTimeMillis() - behind
        }
        val oldest = if (channel.archiveDays > 0) {
            now - channel.archiveDays * 24L * 60 * 60 * 1000 + 60_000L
        } else {
            // Only the account's recording: back to its first second.
            val state = liveTvViewModel.dvr.value
            if (state.timeShift && state.recording && state.channelId == channel.id) {
                // RCTV time-shift: back to the first of the VPS's last 2 hours (or the account's
                // recording on now, when it started before them).
                minOf(state.segmentStartMs, dvrCloudNow?.recordedFromMs ?: Long.MAX_VALUE)
            } else {
                dvrCloudNow?.recordedFromMs
                    ?: state.segmentStartMs.takeIf { state.cloud && state.recording && state.channelId == channel.id }
                    ?: now
            }
        }
        // RCTV (owner, 29 Dec 2026: his mother forwarded The Five to its end and it was gone): the
        // account's finished recording goes forward up to 10 seconds before its end (its last seconds
        // play; at its end it goes on as always).
        val recordingState = liveTvViewModel.dvr.value
        val newest = recordingState.segmentEndMs
            .takeIf {
                recordingState.cloud && recordingState.recording && recordingState.channelId == channel.id &&
                    it != Long.MAX_VALUE && it < now
            }
            ?.let { (it - DVR_FINISHED_END_MARGIN_MS).coerceAtLeast(oldest) }
            ?: now
        val target = ((dvrPreviewMs ?: dvrPositionNow()) + deltaMs).coerceIn(oldest, newest)
        dvrPreviewMs = target
        dvrJobs[0]?.cancel()
        dvrJobs[0] = liveScope.launch {
            kotlinx.coroutines.delay(DVR_SCRUB_COMMIT_MS)
            dvrPlayAt(target)
        }
    }
    // RCTV (owner: "Resume from last watch"): where this profile is in the account's recording it's
    // watching (live, or gone back), every few seconds, once it has watched a minute of it.
    val dvrIsPlaying by rememberUpdatedState(uiState.isPlaying)
    LaunchedEffect(playingLiveChannel?.id) {
        val channel = playingLiveChannel ?: return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(DVR_WATCHED_TICK_MS)
            if (dvrPreviewMs != null) continue
            liveTvViewModel.cloudWatched(channel, dvrPositionNow(), if (dvrIsPlaying) DVR_WATCHED_TICK_MS else 0L)
        }
    }
    // Another channel: it starts live, with nothing moved.
    LaunchedEffect(playingLiveChannel?.id) {
        dvrJobs[0]?.cancel()
        dvrPreviewMs = null
        dvrPausedLiveAt[0] = 0L
        // RCTV (owner, 18 Dec): a recording playing stays a recording while its channel is looked up
        // again (the Guide reloading): only another channel starts live.
        if (playingLiveChannel == null && liveTvViewModel.dvr.value.recording) return@LaunchedEffect
        if (liveTvViewModel.dvr.value.channelId != playingLiveChannel?.id) liveTvViewModel.dvrPlayingLive(playingLiveChannel)
    }
    // A recorded show chosen on Home's Catch Up: the channel opens on it, from its start.
    val dvrHandoffMs = remember(dvrChannel?.id) { dvrChannel?.let { LiveDvrHandoff.take(it.id) } }
    LaunchedEffect(dvrChannel?.id) { dvrHandoffMs?.let { dvrPlayAt(it) } }
    // RCTV (owner, 24 Dec 2026): how many times the account's recording playing now was opened
    // again by itself (ended before its end, or an error): twice at most.
    val dvrRecoveries = remember(dvrState.segmentStartMs, dvrState.cloud) { intArrayOf(0) }
    // RCTV (owner, 24 Dec 2026): the account's recording opened again from [atMs] (real time).
    val dvrReopenAt: (com.nuvio.tv.domain.model.LiveTvChannel, Long) -> Unit = { channel, atMs ->
        dvrJobs[1]?.cancel()
        dvrJobs[1] = liveScope.launch {
            kotlinx.coroutines.delay(DVR_RECOVER_WAIT_MS)
            val start = liveTvViewModel.dvrStart(channel, atMs)
            if (exitDispatched || start == null) return@launch
            liveTvViewModel.dvrPlayingRecording(channel, start)
            viewModel.playLiveRecording(
                url = start.url,
                name = channel.name,
                logo = channel.logoUrl,
                recording = true,
                startPositionMs = start.startPositionMs,
                cloud = start.cloud,
                recordingId = start.recordingId
            )
        }
    }
    // RCTV (owner, 28 Dec 2026: "abra el live... Y lo una ahí para que no se vea que cargue... no quiero
    // que brinque"): the account's recording of the show is over: the channel's live is queued right
    // after it in the same player as soon as its end is within what the player holds ahead
    // (DVR_QUEUE_LIVE_BEFORE_END_MS), so it's joined from about where the recording stopped and plays
    // on from there by itself. Not possible here: the switch at its end, as before.
    LaunchedEffect(dvrRecording, dvrState.cloud, dvrState.timeShift, dvrState.segmentStartMs, dvrChannel?.id) {
        // (A channel through the VPS is live already: nothing goes after it.)
        if (!dvrRecording || !dvrState.cloud || dvrState.timeShift) return@LaunchedEffect
        val channel = dvrChannel ?: return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1_000L)
            val state = liveTvViewModel.dvr.value
            if (!state.recording || !state.cloud || state.timeShift || state.channelId != channel.id) return@LaunchedEffect
            // Only a show that was being recorded (its end is now): a finished one stays at its end.
            if (state.segmentEndMs < System.currentTimeMillis() - 90_000L) return@LaunchedEffect
            val timeline = viewModel.playbackTimeline.value
            val growing = viewModel.recordingStillGrowing()
            val left = timeline.duration - timeline.currentPosition
            val live = if (channel.streamUrl.isNotBlank()) channel
            else liveGuide.channels.firstOrNull { it.id == channel.id }
                ?: liveGuide.channels.firstOrNull { it.name == channel.name }
                ?: return@LaunchedEffect
            // RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): what comes after the
            // show goes on through the account's VPS. It's opened ahead (the show's last minute, watched
            // near its end, or once its recording stopped) so it's ready when the recording ends.
            if (timeShiftAhead[0] == null && timeline.duration > 0L && liveTvViewModel.timeShiftOn()) {
                val endsAt = liveTvViewModel.cloudRecordingAt(channel, state.segmentStartMs + timeline.duration)?.endMs
                    ?: Long.MAX_VALUE
                val nearEnd = if (growing) {
                    System.currentTimeMillis() >= endsAt - DVR_TIMESHIFT_AHEAD_MS && left < DVR_TIMESHIFT_AHEAD_MS
                } else {
                    left <= DVR_QUEUE_LIVE_BEFORE_END_MS + DVR_TIMESHIFT_AHEAD_MS
                }
                if (nearEnd) {
                    timeShiftAheadFor[0] = live.id
                    timeShiftAhead[0] = liveScope.async { liveTvViewModel.timeShiftStart(live) }
                }
            }
            if (growing || timeline.duration <= 0L) continue
            if (left > DVR_QUEUE_LIVE_BEFORE_END_MS) continue
            val ahead = timeShiftAhead[0]?.takeIf { timeShiftAheadFor[0] == live.id && !it.isCancelled }
            if (ahead != null) {
                // Not ready yet: waited for (at the recording's end, Go Live takes it).
                if (!ahead.isCompleted) continue
                val timeShift = try {
                    ahead.await()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    if (!ahead.isCancelled) throw e
                    null
                } catch (e: Exception) {
                    null
                }
                if (timeShift != null) {
                    if (exitDispatched) return@LaunchedEffect
                    if (viewModel.queueLiveAfterRecording(timeShift.url, live.name, live.logoUrl, timeShift = true)) {
                        timeShiftAhead[0] = null
                        timeShiftAheadFor[0] = null
                        timeShiftQueued[0] = timeShift
                    }
                    // (Not possible here: at the recording's end, Go Live takes the one opened ahead.)
                    return@LaunchedEffect
                }
                // The VPS couldn't: the channel by itself, as always.
                timeShiftAhead[0] = null
                timeShiftAheadFor[0] = null
            }
            val url = try {
                liveTvViewModel.playableUrl(live).takeIf { it.isNotBlank() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: return@LaunchedEffect
            if (exitDispatched) return@LaunchedEffect
            viewModel.queueLiveAfterRecording(url, live.name, live.logoUrl)
            return@LaunchedEffect
        }
    }
    // ...and when it went on from the recording's end, the live player knows it's live now.
    LaunchedEffect(uiState.liveJoinedFromRecording) {
        if (uiState.liveJoinedFromRecording == 0) return@LaunchedEffect
        val channel = dvrChannel ?: return@LaunchedEffect
        val live = if (channel.streamUrl.isNotBlank()) channel
        else liveGuide.channels.firstOrNull { it.id == channel.id }
            ?: liveGuide.channels.firstOrNull { it.name == channel.name }
            ?: channel
        // RCTV time-shift: it went on through the account's VPS (live, with back and forward).
        val timeShift = timeShiftQueued[0]
        timeShiftQueued[0] = null
        if (timeShift != null) liveTvViewModel.dvrPlayingRecording(live, timeShift)
        else liveTvViewModel.dvrPlayingLive(live)
    }
    // RCTV time-shift: the timeline's times follow the VPS's last 2 hours as they move on (the
    // playlist's real times; else its length back from now).
    LaunchedEffect(dvrState.timeShift, dvrState.recording, dvrState.channelId) {
        if (!dvrState.timeShift || !dvrState.recording) return@LaunchedEffect
        var ticks = 0
        while (true) {
            kotlinx.coroutines.delay(if (ticks++ < 20) 1_000L else 5_000L)
            val startMs = viewModel.liveWindowStartMs() ?: viewModel.playbackTimeline.value.duration
                .takeIf { it > 0L }?.let { System.currentTimeMillis() - it }
                ?: continue
            liveTvViewModel.dvrTimeShiftWindow(startMs)
        }
    }
    // RCTV time-shift: how many times the channel was opened again through the VPS after it failed there.
    val timeShiftRecoveries = remember(dvrChannel?.id) { intArrayOf(0) }
    // RCTV time-shift (owner, 1 Jan 2027): what's live (LivePoint), each second; a stop of its own is noted in
    // Sentry as any channel's ("se está parando mucho y no entiendo por qué"): how long, its reserve before
    // it, and how much the VPS had ready that hadn't reached the TV (much: the internet; little: the channel).
    val liveUiState by rememberUpdatedState(uiState)
    LaunchedEffect(livePoint, timeShiftRecoveries, dvrState.timeShift, dvrState.recording) {
        if (!dvrState.timeShift || !dvrState.recording) return@LaunchedEffect
        val stops = LiveStopWatch()
        var started = false
        while (true) {
            kotlinx.coroutines.delay(1_000L)
            // From its first picture on.
            if (!started && !liveUiState.isPlaying) continue
            started = true
            val windowStartMs = viewModel.liveWindowStartMs() ?: continue
            val timeline = viewModel.playbackTimeline.value
            if (timeline.duration <= 0L) continue
            val atMs = android.os.SystemClock.elapsedRealtime()
            val paused = viewModel.isPausedByPerson()
            livePoint.tick(atMs, System.currentTimeMillis() - (windowStartMs + timeline.currentPosition), paused)
            val stop = stops.tick(
                atMs = atMs,
                playing = liveUiState.isPlaying,
                buffering = liveUiState.isBuffering && liveUiState.error == null,
                // Loading after it was moved, or paused, isn't a stop.
                expected = paused || atMs - livePoint.movedAtMs < LiveStopWatch.AFTER_MOVE_MS,
                aheadMs = timeline.bufferedPosition - timeline.currentPosition,
                readyMs = timeline.duration - timeline.bufferedPosition
            )
            // Well for a while: a failure of hours ago no longer counts (the channel stays on the VPS).
            if (stops.playingWellMs(atMs) >= DVR_TIMESHIFT_HEALTHY_MS) timeShiftRecoveries[0] = 0
            if (stop != null) {
                com.nuvio.tv.core.diagnostics.LiveStopNotes.note(
                    outcome = com.nuvio.tv.core.diagnostics.LiveStopNotes.VPS,
                    channel = dvrChannel?.name,
                    details = mapOf(
                        "stopped_seconds" to "%.0f".format(java.util.Locale.US, stop.lengthMs / 1000.0),
                        "reserve_before_seconds" to "%.0f".format(java.util.Locale.US, stop.aheadBeforeMs / 1000.0),
                        "ready_on_vps_seconds" to "%.0f".format(java.util.Locale.US, stop.readyMs / 1000.0),
                        "behind_live_seconds" to "%.0f".format(java.util.Locale.US, livePoint.delayMs / 1000.0),
                        "live" to livePoint.live.toString()
                    )
                )
            }
        }
    }
    // The end of the recording: live again, or (far behind) the next part of it.
    LaunchedEffect(uiState.liveRecordingEnded) {
        if (!uiState.liveRecordingEnded) return@LaunchedEffect
        val state = liveTvViewModel.dvr.value
        val channel = dvrChannel
        if (!state.recording || channel == null) return@LaunchedEffect
        if (state.segmentEndMs >= System.currentTimeMillis() - 90_000L) dvrGoLive()
        else if (state.cloud) {
            // RCTV (owner, 24 Dec 2026: Bulls–Heat opened from Home went to the live channel by itself,
            // its name and its timeline gone: "Cuando hay un recording, se queda con el nombre de
            // recording"; at the end "se queda al final"): the account's finished recording never goes
            // live by itself. Ended before its end (a glitch): it goes on from where it was. At its
            // end: the next part of it (another recording) when there is one, else it stays there.
            val timeline = viewModel.playbackTimeline.value
            val atMs = timeline.currentPosition
            if (timeline.duration > 0L && atMs < timeline.duration - DVR_RECORDING_END_SLACK_MS) {
                if (dvrRecoveries[0] >= DVR_RECOVER_MAX) return@LaunchedEffect
                dvrRecoveries[0]++
                android.util.Log.w("PlayerScreen", "DVR: the recording ended at ${atMs / 1000} s of ${timeline.duration / 1000} s: on from there")
                viewModel.recordingEndHandled()
                viewModel.onEvent(PlayerEvent.OnSeekTo(atMs))
                return@LaunchedEffect
            }
            dvrJobs[1]?.cancel()
            dvrJobs[1] = liveScope.launch {
                val next = liveTvViewModel.dvrStart(channel, state.segmentEndMs + 1_000L)
                // Nothing after it: it stays at its end, with its name and its timeline.
                if (exitDispatched || next == null) return@launch
                liveTvViewModel.dvrPlayingRecording(channel, next)
                viewModel.playLiveRecording(
                    url = next.url,
                    name = channel.name,
                    logo = channel.logoUrl,
                    recording = true,
                    startPositionMs = next.startPositionMs,
                    cloud = next.cloud,
                    recordingId = next.recordingId
                )
            }
        }
        else dvrPlayAt(state.segmentEndMs)
    }
    // Live paused and played again: it goes on from where it was paused (as a recording).
    // RCTV (owner: "se está cambiando como una locura, versión 1, 2, 3"): only when the person paused
    // it. A channel that stalls or reconnects isn't paused: it was going back into the recording (or
    // the provider's catch-up) after each reconnect, then live again on another version, over and over.
    LaunchedEffect(uiState.isPlaying, uiState.isBuffering, dvrChannel?.id) {
        if (dvrChannel == null || liveTvViewModel.dvr.value.recording) {
            dvrPausedLiveAt[0] = 0L
            return@LaunchedEffect
        }
        if (!uiState.isPlaying && !uiState.isBuffering && uiState.error == null && viewModel.isPausedByPerson()) {
            if (dvrPausedLiveAt[0] == 0L) dvrPausedLiveAt[0] = System.currentTimeMillis()
        } else if (uiState.isPlaying && dvrPausedLiveAt[0] != 0L) {
            val pausedAt = dvrPausedLiveAt[0]
            dvrPausedLiveAt[0] = 0L
            if (System.currentTimeMillis() - pausedAt > DVR_RESUME_FROM_PAUSE_MS) dvrPlayAt(pausedAt)
        }
    }
    // RCTV (owner): a recording that can't be played (nothing recorded there): back to live once,
    // saying so, instead of an error screen or trying it again and again.
    LaunchedEffect(uiState.error, dvrRecording) {
        if (uiState.error == null || !dvrRecording) return@LaunchedEffect
        val state = liveTvViewModel.dvr.value
        val channel = dvrChannel
        if (state.timeShift && channel != null) {
            // RCTV time-shift: the VPS let the channel go (a recording needed its connection) or it
            // failed there: once more through the VPS, then the channel by itself (as always).
            if (timeShiftRecoveries[0] >= DVR_TIMESHIFT_RECOVER_MAX) {
                android.util.Log.w("PlayerScreen", "Time-shift: failed again: the channel by itself")
                liveTvViewModel.timeShiftFailed(channel)
                dvrTimeShiftGaveUp[0] = true
            } else {
                timeShiftRecoveries[0]++
                android.util.Log.w("PlayerScreen", "Time-shift: failed: opened again through the VPS")
            }
            dvrGoLive()
            return@LaunchedEffect
        }
        if (state.cloud && channel != null) {
            // RCTV (owner, 24 Dec 2026: "Cuando hay un recording, se queda con el nombre de
            // recording"): the account's recording never goes live by itself: it's opened again where
            // it was (twice at most); then its error stays on screen (try again, or Back).
            if (dvrRecoveries[0] >= DVR_RECOVER_MAX) return@LaunchedEffect
            dvrRecoveries[0]++
            android.util.Log.w("PlayerScreen", "DVR: the recording failed: opened again where it was")
            dvrReopenAt(channel, dvrPositionNow())
            return@LaunchedEffect
        }
        com.nuvio.tv.core.diagnostics.RctvToast.makeText(liveContext, liveContext.getString(R.string.player_live_dvr_unavailable), android.widget.Toast.LENGTH_SHORT).show()
        dvrGoLive()
    }
    // "Watch From Beginning / Watch Live": once per program, when it has been on for a while.
    val dvrNowProgram = remember(dvrChannel?.id, liveGuide, liveMinute) {
        dvrChannel?.let { liveGuide.programAt(it, System.currentTimeMillis()) }
    }
    LaunchedEffect(dvrChannel?.id, dvrNowProgram?.startMs) {
        val channel = dvrChannel ?: return@LaunchedEffect
        val program = dvrNowProgram ?: return@LaunchedEffect
        // (Opened at the end of the account's recording of the show, live there: still offered.)
        val liveOnRecording = liveTvViewModel.dvr.value.let {
            // RCTV time-shift: a channel through the VPS is live too.
            it.timeShift || (dvrLiveOnRecording[0] && it.cloud && it.segmentEndMs == Long.MAX_VALUE)
        }
        if (dvrHandoffMs != null || (liveTvViewModel.dvr.value.recording && !liveOnRecording)) return@LaunchedEffect
        val key = "${channel.id}|${program.startMs}"
        if (dvrOfferedFor == key) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (now - program.startMs < DVR_OFFER_FROM_BEGINNING_MS) return@LaunchedEffect
        // The provider's catch-up has its start, or (RCTV Cloud DVR, owner: "si se está grabando me
        // tiene que dejar verlo desde el principio") the account is recording it: on a channel with
        // no catch-up too.
        val catchUpHasIt = channel.archiveDays > 0 && program.startMs >= now - channel.archiveDays * 24L * 60 * 60 * 1000
        // RCTV time-shift: or the VPS's last 2 hours have it.
        val timeShiftHasIt = liveTvViewModel.dvr.value.let { it.timeShift && it.recording && program.startMs >= it.segmentStartMs }
        if (!catchUpHasIt && !timeShiftHasIt && liveTvViewModel.cloudRecordingAt(channel, program.startMs) == null) return@LaunchedEffect
        dvrOfferedFor = key
        dvrResumeAtMs = liveTvViewModel.cloudResumeAt(channel, program.startMs)
        dvrPromptVisible = true
    }
    LaunchedEffect(uiState.showControls, dvrChannel?.id) {
        if (uiState.showControls || dvrChannel == null) dvrPromptVisible = false
    }
    val liveProgramText = remember(isLiveTvChannel, playingLiveChannel, liveGuide, liveMinute) {
        val channel = playingLiveChannel
        if (!isLiveTvChannel || channel == null) null else {
            liveGuide.programAt(channel, System.currentTimeMillis())
                ?.let { listOfNotNull(it.title, it.description).joinToString(" ") }
        }
    }
    // RCTV (owner: "no importa dónde lo cojas… toda la aplicación va a saber que estoy viendo este
    // juego"): the game it was opened for, else the one the channel shows, wherever it was opened.
    val liveNowProgram = remember(isLiveTvChannel, playingLiveChannel, liveGuide, liveMinute) {
        playingLiveChannel?.takeIf { isLiveTvChannel }?.let { liveGuide.programAt(it, System.currentTimeMillis()) }
    }
    // RCTV (owner, 24 Dec 2026, his photo of a recorded game without it: "todo el tiempo que está
    // recording o que tenga live o lo que sea en un juego, tiene que tener este simbolito de los
    // scores, stats y key plays"): the account's recording playing is a game ESPN knows: that game,
    // not what the channel shows now.
    val recordingGame = remember(recordedShow?.id, dvrRecording, dvrState.cloud, dvrState.segmentStartMs, playingLiveChannel?.id, cloudRecordings) {
        val recording = recordedShow ?: playingLiveChannel?.takeIf { dvrRecording && dvrState.cloud && !dvrState.timeShift }
            ?.let { liveTvViewModel.cloudRecordingAt(it, dvrState.segmentStartMs + 1_000L) }
        recording?.let { com.nuvio.tv.data.dvr.DvrLinks.espnGameOf(it) }
    }
    LaunchedEffect(isLiveTvChannel, gameMatchup?.eventId, recordingGame?.id, playingLiveChannel?.id, liveNowProgram?.startMs) {
        val opened = gameMatchup?.event ?: recordingGame
        gameCenterViewModel.bindSportsGame(opened.takeIf { isLiveTvChannel })
        gameCenterViewModel.bindChannel(
            playingLiveChannel.takeIf { isLiveTvChannel && opened == null },
            liveNowProgram,
            liveGuide.epgByChannel
        )
    }
    // RCTV (owner: "como el título del juego… como YouTube TV"): the game playing, the same on
    // every channel and version showing it.
    val watchingGame = gameCenterState.event.takeIf { isLiveTvChannel }
    // RCTV (owner): the game being watched gets no reminder of itself (GameReminders).
    LaunchedEffect(watchingGame?.id) { com.nuvio.tv.data.sports.WatchingGame.eventId = watchingGame?.id }
    DisposableEffect(Unit) { onDispose { com.nuvio.tv.data.sports.WatchingGame.eventId = null } }
    LaunchedEffect(showGameCenter) {
        gameCenterViewModel.setOpen(showGameCenter)
        if (showGameCenter && uiState.showControls) viewModel.hideControls()
    }
    LaunchedEffect(isLiveTvChannel) { if (!isLiveTvChannel) showGameCenter = false }
    // RCTV: opens the game center (the stats button at the right above the live timeline).
    val openGameCenter: () -> Unit = { if (isLiveTvChannel) showGameCenter = true }
    // RCTV (owner, as YouTube TV): a live game chosen in the game center plays on the channel
    // showing it, full screen (as from Sports); one no channel shows says so.
    val openOtherGame = com.nuvio.tv.ui.screens.sports.rememberSportsGameOpener(
        onOpenGamePage = {},
        // The player keeps its own picture while the game's channel is found.
        showTeams = false,
        onPlayChannel = { channel ->
            showGameCenter = false
            runCatching { containerFocusRequester.requestFocus() }
            switchLiveChannel(channel)
        }
    )
    // The button shows only for a game the panel knows; the controls showing look for it.
    val gameCenterAvailable = isLiveTvChannel && gameCenterState.eventId != null
    LaunchedEffect(uiState.showControls, liveProgramText) {
        if (uiState.showControls && isLiveTvChannel) gameCenterViewModel.lookForGame()
    }
    val openLiveTitle: (com.nuvio.tv.data.livetv.LiveProgramMatch) -> Unit = openLiveTitle@{ match ->
        if (exitDispatched) return@openLiveTitle
        exitDispatched = true
        viewModel.stopAndRelease()
        // RCTV: on the episode airing, when it could be told.
        onOpenLiveTitle(match.itemId, match.itemType, match.episode?.season, match.episode?.episode)
    }
    // RCTV (owner): a title chosen in the live player's More to Watch: a movie plays straight away
    // (as any movie); a series' page opens (its page too for a movie TMDB can't place).
    var moreToWatchOpening by remember { mutableStateOf(false) }
    // RCTV (owner): an episode chosen in the live player's Episodes plays straight away (Auto Stream,
    // as any episode), without going to its page; its page opens only when it can't be placed.
    val openLiveEpisode: (com.nuvio.tv.data.livetv.LiveProgramMatch, com.nuvio.tv.data.livetv.LiveEpisode) -> Unit =
        openLiveEpisode@{ match, episode ->
            if (exitDispatched || moreToWatchOpening) return@openLiveEpisode
            moreToWatchOpening = true
            liveScope.launch {
                val target = try {
                    liveTvViewModel.episodeToPlay(match, episode)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                moreToWatchOpening = false
                if (exitDispatched) return@launch
                exitDispatched = true
                viewModel.stopAndRelease()
                if (target != null) {
                    onPlayMoreToWatch(target)
                } else {
                    onOpenLiveTitle(match.itemId, match.itemType, episode.season, episode.episode)
                }
            }
        }
    val openMoreToWatch: (com.nuvio.tv.domain.model.MetaPreview) -> Unit = openMoreToWatch@{ meta ->
        if (exitDispatched || moreToWatchOpening) return@openMoreToWatch
        moreToWatchOpening = true
        liveScope.launch {
            val movie = try {
                liveTvViewModel.moreToWatchMovie(meta)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            moreToWatchOpening = false
            if (exitDispatched) return@launch
            exitDispatched = true
            viewModel.stopAndRelease()
            if (movie != null) onPlayMoreToWatch(movie) else onOpenLiveTitle(meta.id, meta.rawType, null, null)
        }
    }
    // RCTV (owner): a recorded program from Catch Up plays from the provider's recording.
    val playCatchUp: (com.nuvio.tv.domain.model.LiveTvChannel, com.nuvio.tv.domain.model.LiveCatchUpProgram) -> Unit =
        playCatchUp@{ channel, program ->
            if (exitDispatched) return@playCatchUp
            val url = liveTvViewModel.catchUpUrl(channel, program) ?: return@playCatchUp
            exitDispatched = true
            viewModel.stopAndRelease()
            onPlayCatchUp(url, com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(program.title), channel)
        }
    val watchLiveVod: (com.nuvio.tv.data.livetv.LiveVodTarget) -> Unit = watchLiveVod@{ target ->
        if (exitDispatched) return@watchLiveVod
        exitDispatched = true
        liveVodPromptVisible = false
        viewModel.stopAndRelease()
        onWatchLiveVod(target)
    }
    val exitPlayerFromError: () -> Unit = exitPlayerFromError@{
        if (exitDispatched) return@exitPlayerFromError
        exitDispatched = true
        viewModel.stopAndRelease()
        onPlaybackErrorBack()
    }
    val dismissStreamInfoOverlay = {
        viewModel.onEvent(PlayerEvent.OnDismissStreamInfo)
    }
    val returnToPlayerFromPostPlay = {
        viewModel.returnToPlayerFromPostPlay()
    }

    val currentOnPlaybackEnded by rememberUpdatedState(onPlaybackEnded)
    val currentOnBackPress by rememberUpdatedState(onBackPress)
    val currentOnPlayRecommendation by rememberUpdatedState(onPlayRecommendation)
    val currentOnOpenRecommendationDetails by rememberUpdatedState(onOpenRecommendationDetails)
    val nextEpisodeForEndPrompt = uiState.nextEpisode?.takeIf { it.hasAired }
    val shouldConfirmNextEpisodeOnEnd =
        uiState.playbackEnded &&
            uiState.error == null &&
            (uiState.streamAutoPlayMode != StreamAutoPlayMode.MANUAL ||
                uiState.streamAutoPlayPreferBingeGroupForNextEpisode) &&
            !uiState.streamAutoPlayNextEpisodeEnabled &&
            nextEpisodeForEndPrompt != null
    val returnToDetailsFromEndPrompt = {
        viewModel.stopAndRelease()
        currentOnBackPress(
            uiState.currentVideoId,
            uiState.currentSeason,
            uiState.currentEpisode,
            true,
            true
        )
    }
    val continueToNextEpisodeFromEndPrompt = {
        val next = nextEpisodeForEndPrompt
        if (next != null) {
            viewModel.stopAndRelease()
            val cb = currentOnPlaybackEnded
            if (cb != null) {
                cb(next.videoId, next.season, next.episode, null)
            } else {
                currentOnBackPress(
                    uiState.currentVideoId,
                    uiState.currentSeason,
                    uiState.currentEpisode,
                    false,
                    true
                )
            }
        }
    }

    LaunchedEffect(uiState.playbackIssueReportStatus, uiState.playbackIssueReportId) {
        if (uiState.playbackIssueReportStatus == PlaybackIssueReportStatus.Sent &&
            !uiState.playbackIssueReportId.isNullOrBlank()
        ) {
            reportCodeVisible = true
            viewModel.scheduleHideControls()
            viewModel.onUserInteraction()
            delay(5000)
            reportCodeVisible = false
        } else if (uiState.playbackIssueReportStatus != PlaybackIssueReportStatus.Sent) {
            reportCodeVisible = false
        }
    }

    // RCTV (owner, 28 Dec 2026): the new Live TV player's open row, closed by Back first.
    val livePanelBack = remember { mutableStateOf<(() -> Boolean)?>(null) }
    val handleBackPress = handleBackPress@{
        if (externalHandoffInProgress) return@handleBackPress
        // RCTV (owner, 28 Dec 2026, the new Live TV player): Back with an option's row open closes the row.
        if (uiState.showControls && livePanelBack.value?.invoke() == true) return@handleBackPress
        // RCTV: Back on the game center closes it; the game goes on full screen.
        if (showGameCenter) {
            showGameCenter = false
            runCatching { containerFocusRequester.requestFocus() }
            return@handleBackPress
        }
        // RCTV: Back on "Watch From Beginning" goes back to the channel.
        if (liveVodPromptVisible) {
            liveVodPromptVisible = false
            runCatching { containerFocusRequester.requestFocus() }
            return@handleBackPress
        }
        // RCTV (owner, the DVR): Back on "Watch From Beginning / Watch Live": live goes on.
        if (dvrPromptVisible) {
            dvrPromptVisible = false
            runCatching { containerFocusRequester.requestFocus() }
            return@handleBackPress
        }
        if (postPlayRecommendationState.canReturnToPlayer && !uiState.playbackEnded) {
            returnToPlayerFromPostPlay()
            viewModel.hideControls()
        } else if (postPlayRecommendationState.isVisible || postPlayRecommendationState.isLoadingRecommendation) {
            exitPlayer()
        } else if (shouldConfirmNextEpisodeOnEnd) {
            returnToDetailsFromEndPrompt()
        } else if (uiState.error != null) {
            exitPlayerFromError()
        } else if (uiState.showAudioOverlay || uiState.showSubtitleOverlay) {
            viewModel.onEvent(PlayerEvent.OnDismissTransientOverlay)
        } else if (uiState.showStreamInfoOverlay) {
            dismissStreamInfoOverlay()
        } else if (uiState.showPauseOverlay) {
            viewModel.onEvent(PlayerEvent.OnDismissPauseOverlay)
        } else if (uiState.showMoreDialog) {
            focusPlayAfterMoreBack = true
            viewModel.onEvent(PlayerEvent.OnDismissMoreDialog)
        } else if (uiState.showSubtitleTimingDialog) {
            viewModel.onEvent(PlayerEvent.OnDismissSubtitleTimingDialog)
        } else if (uiState.showSubtitleDelayOverlay) {
            viewModel.onEvent(PlayerEvent.OnHideSubtitleDelayOverlay)
        } else if (uiState.showSubtitleStylePanel) {
            viewModel.onEvent(PlayerEvent.OnDismissSubtitleStylePanel)
        } else if (uiState.showSourcesPanel) {
            if (uiState.currentStreamUrl.isNullOrBlank()) {
                exitPlayer()
            } else {
                viewModel.onEvent(PlayerEvent.OnDismissSourcesPanel)
            }
        } else if (uiState.showEpisodesPanel) {
            if (uiState.showEpisodeStreams) {
                viewModel.onEvent(PlayerEvent.OnBackFromEpisodeStreams)
            } else {
                viewModel.onEvent(PlayerEvent.OnDismissEpisodesPanel)
            }
        } else if (uiState.postPlayMode is PostPlayMode.AutoPlay &&
            postPlayRecommendationState.recommendation == null
        ) {
            viewModel.onEvent(PlayerEvent.OnDismissNextEpisodeCard)
            // Transfer focus to skip button if it's still visible
            if (skipButtonActuallyVisible) {
                runCatching { skipIntroFocusRequester.requestFocus() }
            }
        } else if (skipButtonActuallyVisible && !uiState.showControls) {
            viewModel.onEvent(PlayerEvent.OnDismissSkipIntro)
        } else if (uiState.postPlayMode is PostPlayMode.StillWatching) {
            viewModel.onEvent(PlayerEvent.OnDismissStillWatchingPrompt)
        } else if (uiState.showControls) {
            viewModel.hideControls()
        } else {
            exitPlayer()
        }
    }

    BackHandler {
        handleBackPress()
    }

    LaunchedEffect(
        uiState.playbackEnded,
        uiState.error,
        uiState.pendingExitReason,
        shouldConfirmNextEpisodeOnEnd,
        postPlayRecommendationState.blocksNaturalCompletion
    ) {
        val explicitReason = uiState.pendingExitReason
        val shouldDispatchNatural = uiState.playbackEnded &&
            uiState.error == null &&
            uiState.postPlayMode?.blocksNaturalCompletion() != true &&
            !postPlayRecommendationState.blocksNaturalCompletion &&
            !shouldConfirmNextEpisodeOnEnd &&
            explicitReason == null
        when {
            explicitReason == PlayerExitReason.StillWatchingPrompt -> {
                viewModel.stopAndRelease()
                val cb = currentOnPlaybackEnded
                if (cb != null) {
                    cb(null, null, null, PlayerExitReason.StillWatchingPrompt)
                } else {
                    currentOnBackPress(
                        uiState.currentVideoId,
                        uiState.currentSeason,
                        uiState.currentEpisode,
                        uiState.streamAutoPlayMode != StreamAutoPlayMode.MANUAL,
                        true
                    )
                }
                viewModel.consumePendingExitReason()
            }
            shouldDispatchNatural -> {
                viewModel.stopAndRelease()
                val next = uiState.nextEpisode?.takeIf { it.hasAired }
                val cb = currentOnPlaybackEnded
                if (cb != null) {
                    cb(next?.videoId, next?.season, next?.episode, null)
                } else {
                    currentOnBackPress(
                        uiState.currentVideoId,
                        uiState.currentSeason,
                        uiState.currentEpisode,
                        uiState.streamAutoPlayMode != StreamAutoPlayMode.MANUAL,
                        true
                    )
                }
            }
        }
    }

    // RCTV (owner): back in the app on a live channel, it plays again (live, not paused).
    val liveChannelNow by rememberUpdatedState(playingLiveChannel)
    val retuneLive by rememberUpdatedState(switchLiveChannel)
    val wentToBackground = remember { booleanArrayOf(false) }
    // Handle lifecycle events
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    // Minimized (Back to browse the app): it goes on playing, sound and all.
                    if (!minimizedOnExit[0]) viewModel.pauseForLifecycle()
                }
                Lifecycle.Event.ON_STOP -> {
                    wentToBackground[0] = true
                    // RCTV (owner: "que no consuma la conexión"): the IPTV stream goes now, not paused.
                    // RCTV (owner, 16 Dec: since 1.16 the Now Playing bar was black on the Mi Box and
                    // the Shield): not when it was left playing with Back. Leaving the player screen
                    // stops it too, and that stopped the channel the bar shows; the app going to the
                    // background still lets it go (MainActivity.onStop stops what plays behind).
                    if (!minimizedOnExit[0]) viewModel.releaseIptvForBackground()
                }
                Lifecycle.Event.ON_RESUME -> {
                    // Re-create the MediaSession so media controls work in foreground.
                    // Don't auto-resume playback — let the user press play.
                    viewModel.resumeForLifecycle()
                    // RCTV (owner, 25 Dec 2026): a whole recording stays on the recording (the player
                    // was rebuilt where it was, paused, above), never its channel live.
                    if (wentToBackground[0] && isLiveTvChannel && !playingFinishedRecording[0]) {
                        liveChannelNow?.let { channel ->
                            viewModel.clearLifecyclePause()
                            retuneLive(channel)
                        }
                    }
                    wentToBackground[0] = false
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Bump UI thread priority to THREAD_PRIORITY_DISPLAY (-4) while the player is active.
    // The Linux scheduler favors the thread under CPU pressure (background addon prefetch,
    // Trakt sync, image decode), reducing dropped frames at scene cuts and during decoder
    // spin-up. Restored on dispose so non-player screens stay at default priority.
    DisposableEffect(Unit) {
        val tid = android.os.Process.myTid()
        val previousPriority = runCatching { android.os.Process.getThreadPriority(tid) }.getOrDefault(0)
        runCatching {
            android.os.Process.setThreadPriority(tid, android.os.Process.THREAD_PRIORITY_DISPLAY)
        }
        onDispose {
            runCatching {
                android.os.Process.setThreadPriority(tid, previousPriority)
            }
        }
    }

    // Frame rate matching lifecycle.
    val activity = LocalContext.current as? android.app.Activity
    LaunchedEffect(activity) {
        viewModel.attachHostActivity(activity)
        // RCTV (owner, 17 Dec: "no me pongas el canal, yo quiero ver lo que está grabado… rápido"): a
        // recording opened from the DVR, Home, Sports or the Guide plays at once, as a recording, on
        // its channel in this live TV player (the Guide isn't waited for).
        val opening = if (isLiveTvChannel) LiveDvrHandoff.takeOpening(viewModel.initialStreamUrl) else null
        if (opening != null) {
            liveTvViewModel.dvrPlayingRecording(opening.channel, opening.start)
            viewModel.startWithCloudRecording(opening.start, opening.channel.name, opening.channel.logoUrl)
            // RCTV Key Plays: "catch up through key plays" chosen: it opened at the first one.
            if (opening.start.keyPlays) {
                keyPlaysStart(opening.channel, opening.start.segmentStartMs + opening.start.startPositionMs, true)
            }
        } else {
            // RCTV (owner, 28 Dec 2026: "la punta de grabación y de ahí para adelante... Está perfecto"):
            // a channel whose show the account is recording opens at that recording's end (live): live,
            // back, forward and Go Live are one video, never a cut. Looked for a moment at most (the
            // Guide still loading: the channel as always).
            // The channel found (to open it through the account's VPS when nothing records it).
            var openedChannel: com.nuvio.tv.domain.model.LiveTvChannel? = null
            val cloudLive = if (isLiveTvChannel) {
                kotlinx.coroutines.withTimeoutOrNull(DVR_CLOUD_LIVE_LOOK_MS) {
                    var found: CloudLive? = null
                    while (liveTvViewModel.cloudDvrOn()) {
                        val guide = liveTvViewModel.guide.value
                        val shown = viewModel.uiState.value
                        // RCTV time-shift (owner, 1 Jan 2027: a game opened from its card on a channel the
                        // Guide doesn't have never went through the VPS): that channel too.
                        val channel = if (guide.isPreview) null else liveTvViewModel.channelFor(shown.title, shown.logo, guide)
                            ?: liveTvViewModel.gameChannelFor(viewModel.initialStreamUrl)
                        if (channel != null) {
                            openedChannel = channel
                            found = try {
                                liveTvViewModel.cloudLiveStart(channel)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            }
                            break
                        }
                        kotlinx.coroutines.delay(150L)
                    }
                    found
                }
            } else {
                null
            }
            if (cloudLive != null && !exitDispatched) {
                LiveDvrHandoff.pin(cloudLive.channel.id, cloudLive.recording.id, cloudLive.recording)
                liveTvViewModel.dvrPlayingRecording(cloudLive.channel, cloudLive.start)
                dvrLiveOnRecording[0] = true
                viewModel.startWithCloudRecording(cloudLive.start, cloudLive.channel.name, cloudLive.channel.logoUrl)
            } else {
                // RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): the channel
                // through the account's VPS, live (back up to 2 hours, forward, Go Live); when the VPS
                // can't, the channel by itself, as always (nothing plays before: never two connections).
                val channel = openedChannel
                val timeShift = if (channel != null && !exitDispatched && liveTvViewModel.timeShiftOn()) {
                    liveTvViewModel.timeShiftStart(channel)
                } else {
                    null
                }
                if (timeShift != null && channel != null && !exitDispatched) {
                    liveTvViewModel.dvrPlayingRecording(channel, timeShift)
                    viewModel.startWithCloudRecording(timeShift, channel.name, channel.logoUrl)
                    viewModel.followGameThroughVps(viewModel.initialStreamUrl, channel)
                } else {
                    // (Leaving the player meanwhile: the VPS lets it go.)
                    if (timeShift != null) LiveTimeShift.leave()
                    viewModel.startInitialPlaybackIfNeeded()
                }
            }
        }
    }
    DisposableEffect(activity) {
        onDispose {
            viewModel.attachHostActivity(null)
        }
    }
    LaunchedEffect(uiState.frameRateMatchingMode) {
        if (activity != null &&
            uiState.frameRateMatchingMode == com.nuvio.tv.data.local.FrameRateMatchingMode.OFF
        ) {
            com.nuvio.tv.core.player.FrameRateUtils.restoreOriginalDisplayMode(activity)
        }
    }
    // Restore original display mode when leaving the player
    val currentFrameRateMatchingMode by rememberUpdatedState(uiState.frameRateMatchingMode)
    DisposableEffect(activity) {
        onDispose {
            if (activity != null) {
                if (currentFrameRateMatchingMode == com.nuvio.tv.data.local.FrameRateMatchingMode.START_STOP) {
                    com.nuvio.tv.core.player.FrameRateUtils.restoreOriginalDisplayMode(activity)
                } else {
                    com.nuvio.tv.core.player.FrameRateUtils.cleanupDisplayListener()
                    com.nuvio.tv.core.player.FrameRateUtils.clearOriginalDisplayMode()
                }
            }
        }
    }

    // RCTV (as YouTube TV): Up on a live channel shows its controls on the timeline.
    var liveUpToTimeline by remember { mutableStateOf(false) }

    // Request focus for key events when controls visibility or panel state changes
    LaunchedEffect(
        uiState.showControls,
        uiState.showEpisodesPanel,
        uiState.showSourcesPanel,
        uiState.showSubtitleStylePanel,
        uiState.showSubtitleDelayOverlay,
        uiState.showSubtitleTimingDialog,
        uiState.showAudioOverlay,
        uiState.showSubtitleOverlay,
        uiState.showSpeedDialog,
        shouldConfirmNextEpisodeOnEnd,
        postPlayRecommendationState.isVisible,
    ) {
        if (shouldConfirmNextEpisodeOnEnd || postPlayRecommendationState.isVisible) return@LaunchedEffect
        if (uiState.error != null) return@LaunchedEffect
        if (uiState.showControls && !uiState.showEpisodesPanel && !uiState.showSourcesPanel &&
            !uiState.showAudioOverlay && !uiState.showSubtitleOverlay &&
            !uiState.showSubtitleStylePanel && !uiState.showSubtitleDelayOverlay &&
            !uiState.showSubtitleTimingDialog &&
            !uiState.showSpeedDialog
        ) {
            // Wait for AnimatedVisibility animation to complete before focusing play/pause button
            kotlinx.coroutines.delay(250)
            try {
                if (liveUpToTimeline && uiState.contentType.equals("live", ignoreCase = true)) {
                    liveUpToTimeline = false
                    progressBarFocusRequester.requestFocus()
                } else {
                    playPauseFocusRequester.requestFocus()
                }
            } catch (e: Exception) {
                // Focus requester may not be ready yet
            }
        } else if (!uiState.showControls) {
            // RCTV (owner): the game center has the focus (it opens on Scores); the player doesn't take it back.
            if (showGameCenter) return@LaunchedEffect
            // When controls are hidden, let skip intro button take focus if visible
            val skipVisible = uiState.activeSkipInterval != null && !uiState.skipIntervalDismissed
            val nextEpisodeVisible = uiState.postPlayMode is PostPlayMode.AutoPlay
            if (!skipVisible && !nextEpisodeVisible) {
                try {
                    containerFocusRequester.requestFocus()
                } catch (e: Exception) {
                    // Focus requester may not be ready yet
                }
            }
            // If skip or next episode card is visible, their own LaunchedEffect will request focus
        }
    }

    // Initial focus on container - the LaunchedEffect above will handle focusing controls
    LaunchedEffect(Unit) {
        if (uiState.error == null) {
            containerFocusRequester.requestFocus()
        }
    }
    LaunchedEffect(uiState.showSubtitleDelayOverlay) {
        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
    }
    LaunchedEffect(uiState.showAudioOverlay) {
        if (!uiState.showAudioOverlay) audioSettingsOpen = false
    }
    LaunchedEffect(uiState.showSubtitleTimingDialog) {
        if (!uiState.showSubtitleTimingDialog) {
            subtitleTimingConsumeNextConfirmKeyUp = false
        }
    }
    LaunchedEffect(uiState.showStreamInfoOverlay, uiState.showControls, uiState.showMoreDialog) {
        if (!uiState.showStreamInfoOverlay && uiState.showControls && uiState.showMoreDialog && restoreStreamInfoFocus) {
            delay(250)
            runCatching { streamInfoFocusRequester.requestFocus() }
            restoreStreamInfoFocus = false
        }
    }
    val moreDialogOpen by rememberUpdatedState(uiState.showMoreDialog)
    val controlsVisibleForMoreBack by rememberUpdatedState(uiState.showControls)
    val playerHasError by rememberUpdatedState(uiState.error != null)
    LaunchedEffect(focusPlayAfterMoreBack) {
        if (!focusPlayAfterMoreBack) return@LaunchedEffect
        runCatching { playPauseFocusRequester.requestFocus() }
        delay(200)
        if (!moreDialogOpen && controlsVisibleForMoreBack && !playerHasError) {
            playPauseFocusRequester.requestFocusAfterFrames(frames = 0)
        }
        focusPlayAfterMoreBack = false
    }

    val transparentLetterbox = LetterboxRenderPolicy.defaultTransparentLetterbox() &&
        uiState.internalPlayerEngine != InternalPlayerEngine.MVP_PLAYER
    // The external-player handoff (the old row and the movie controls' Settings share it).
    val openInExternalPlayer: () -> Unit = {
        if (!externalHandoffInProgress) {
            externalHandoffInProgress = true
            val timeline = viewModel.playbackTimeline.value
            val completed = !timeline.isLive &&
                timeline.duration > 0L &&
                (timeline.currentPosition.toFloat() / timeline.duration.toFloat()) >= WatchProgress.COMPLETED_THRESHOLD
            viewModel.launchInExternalPlayer(context, timeline.currentPosition) { launched ->
                externalHandoffInProgress = false
                if (launched && !exitDispatched) {
                    exitDispatched = true
                    currentOnBackPress(
                        uiState.currentVideoId,
                        uiState.currentSeason,
                        uiState.currentEpisode,
                        uiState.streamAutoPlayMode != StreamAutoPlayMode.MANUAL,
                        completed
                    )
                }
            }
        }
    }
    DisposableEffect(transparentLetterbox) {
        if (!transparentLetterbox) {
            return@DisposableEffect onDispose {}
        }
        PlayerWindowBackdrop.acquireTransparent()
        onDispose { PlayerWindowBackdrop.releaseTransparent() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (transparentLetterbox) Modifier else Modifier.background(Color.Black))
            .focusRequester(containerFocusRequester)
            .focusable(enabled = uiState.error == null)
            .onPreviewKeyEvent { keyEvent ->
                // Consume the confirm KEY_UP that opened the subtitle timing dialog before
                // the newly focused "Sync" button can treat it as a second click. Preview
                // is required: after open, focus moves into the dialog so onKeyEvent on
                // this container no longer receives the release.
                if (subtitleTimingConsumeNextConfirmKeyUp &&
                    keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP &&
                    (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                        keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
                        keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                ) {
                    subtitleTimingConsumeNextConfirmKeyUp = false
                    return@onPreviewKeyEvent true
                }

                val postPlayHandlesBack = postPlayRecommendationState.isVisible ||
                    postPlayRecommendationState.isLoadingRecommendation ||
                    postPlayRecommendationState.isTrailerPlaying
                if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ESCAPE ||
                    (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK && !postPlayHandlesBack)
                ) {
                    return@onPreviewKeyEvent when (keyEvent.nativeKeyEvent.action) {
                        KeyEvent.ACTION_DOWN -> true
                        KeyEvent.ACTION_UP -> {
                            handleBackPress()
                            true
                        }
                        else -> true
                    }
                }

                if (keyEvent.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_CAPTIONS) {
                    return@onPreviewKeyEvent false
                }

                if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_UP) {
                    return@onPreviewKeyEvent true
                }

                if (uiState.showSubtitleDelayOverlay) {
                    viewModel.onEvent(PlayerEvent.OnHideSubtitleDelayOverlay)
                } else if (
                    !uiState.showEpisodesPanel &&
                    !uiState.showSourcesPanel &&
                    !uiState.showAudioOverlay &&
                    !uiState.showSubtitleOverlay &&
                    !uiState.showSubtitleStylePanel &&
                    !uiState.showSubtitleTimingDialog &&
                    !uiState.showSpeedDialog
                ) {
                    viewModel.onEvent(PlayerEvent.OnShowSubtitleOverlay)
                }
                true
            }
            .onKeyEvent { keyEvent ->
                // KEY_UP confirm for Sync Line is consumed in onPreviewKeyEvent so it still
                // runs after focus moves into the timing dialog.
                if (uiState.showSubtitleDelayOverlay) {
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (subtitleDelayFocusTarget) {
                            SubtitleDelayFocusTarget.SLIDER -> {
                                when (keyEvent.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                                        viewModel.onEvent(PlayerEvent.OnAdjustSubtitleDelay(-SUBTITLE_DELAY_STEP_MS))
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        viewModel.onEvent(PlayerEvent.OnAdjustSubtitleDelay(SUBTITLE_DELAY_STEP_MS))
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SYNC_LINE
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                                    KeyEvent.KEYCODE_DPAD_UP -> {
                                        return@onKeyEvent true
                                    }
                                }
                            }
                            SubtitleDelayFocusTarget.RESET -> {
                                val towardSyncLine = if (isRtl) {
                                    KeyEvent.KEYCODE_DPAD_LEFT
                                } else {
                                    KeyEvent.KEYCODE_DPAD_RIGHT
                                }
                                val awayFromSyncLine = if (isRtl) {
                                    KeyEvent.KEYCODE_DPAD_RIGHT
                                } else {
                                    KeyEvent.KEYCODE_DPAD_LEFT
                                }
                                when (keyEvent.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                        viewModel.onEvent(PlayerEvent.OnResetSubtitleDelay())
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_UP -> {
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
                                        return@onKeyEvent true
                                    }
                                    towardSyncLine -> {
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SYNC_LINE
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_DOWN,
                                    awayFromSyncLine -> {
                                        return@onKeyEvent true
                                    }
                                }
                            }
                            SubtitleDelayFocusTarget.SYNC_LINE -> {
                                val towardReset = if (isRtl) {
                                    KeyEvent.KEYCODE_DPAD_RIGHT
                                } else {
                                    KeyEvent.KEYCODE_DPAD_LEFT
                                }
                                val awayFromReset = if (isRtl) {
                                    KeyEvent.KEYCODE_DPAD_LEFT
                                } else {
                                    KeyEvent.KEYCODE_DPAD_RIGHT
                                }
                                when (keyEvent.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
                                        // KEY_DOWN open: swallow the trailing KEY_UP so the
                                        // dialog's Sync control does not treat it as a click.
                                        subtitleTimingConsumeNextConfirmKeyUp = true
                                        viewModel.onEvent(PlayerEvent.OnShowSubtitleTimingDialog)
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_UP -> {
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
                                        return@onKeyEvent true
                                    }
                                    towardReset -> {
                                        subtitleDelayFocusTarget = SubtitleDelayFocusTarget.RESET
                                        return@onKeyEvent true
                                    }
                                    KeyEvent.KEYCODE_DPAD_DOWN,
                                    awayFromReset -> {
                                        return@onKeyEvent true
                                    }
                                }
                            }
                        }
                    }
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP &&
                        (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                            keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                    ) {
                        return@onKeyEvent true
                    }
                    if (keyEvent.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_BACK) {
                        // While open, consume all non-back keys to avoid accidental dismissal.
                        return@onKeyEvent true
                    }
                }

                // When a side panel or dialog is open, let it handle all keys
                val panelOrDialogOpen = uiState.showEpisodesPanel || uiState.showSourcesPanel ||
                        uiState.showAudioOverlay || uiState.showSubtitleOverlay ||
                        uiState.showSubtitleStylePanel || uiState.showSpeedDialog ||
                        uiState.showSubtitleDelayOverlay || uiState.showSubtitleTimingDialog ||
                        uiState.showMoreDialog ||
                        shouldConfirmNextEpisodeOnEnd ||
                        uiState.postPlayMode is PostPlayMode.StillWatching ||
                        postPlayRecommendationState.isVisible ||
                        uiState.error != null ||
                        liveVodPromptVisible ||
                        dvrPromptVisible ||
                        showGameCenter
                if (panelOrDialogOpen) return@onKeyEvent false

                // RCTV Key Plays (owner, 23 Dec 2026): catching up, right is the next play, left the
                // one before, and OK opens the controls (their timeline moved by hand leaves them).
                // Up ends them (owner, 25 Dec 2026: "si yo le doy para arriba... ya se fueron los key
                // plays"): the game goes on from there, and Up does what it always does.
                if (keyPlaysRun != null && isLiveTvChannel && !uiState.showControls && !uiState.showPauseOverlay) {
                    val native = keyEvent.nativeKeyEvent
                    if (native.keyCode == KeyEvent.KEYCODE_DPAD_UP && native.action == KeyEvent.ACTION_DOWN) {
                        keyPlaysStop()
                    }
                    when (native.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (native.action == KeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                                keyPlaysJump(native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                            }
                            return@onKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            if (native.action == KeyEvent.ACTION_UP) viewModel.onEvent(PlayerEvent.OnToggleControls)
                            return@onKeyEvent true
                        }
                    }
                }

                // RCTV (live channel, controls hidden): a short OK does what it always did (on its
                // release); held, it goes back to the channel watched before. Remotes that repeat
                // a held key and ones that only send press and release both work.
                val okKey = keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                if (okKey && isLiveTvChannel && !uiState.showControls && !uiState.showPauseOverlay) {
                    val native = keyEvent.nativeKeyEvent
                    val heldMs = native.eventTime - native.downTime
                    when (native.action) {
                        KeyEvent.ACTION_DOWN -> {
                            if (native.repeatCount == 0) {
                                liveOkPress[0] = native.downTime
                                liveOkPress[1] = 0L
                            } else if (liveOkPress[0] != 0L && liveOkPress[1] == 0L &&
                                (native.isLongPress || heldMs >= LIVE_OK_LONG_PRESS_MS)
                            ) {
                                liveOkPress[1] = 1L
                                switchToPreviousChannel()
                            }
                            return@onKeyEvent true
                        }
                        KeyEvent.ACTION_UP -> {
                            val pressed = liveOkPress[0] != 0L
                            val longHandled = liveOkPress[1] == 1L
                            liveOkPress[0] = 0L
                            liveOkPress[1] = 0L
                            if (pressed && !longHandled) {
                                if (heldMs >= LIVE_OK_LONG_PRESS_MS) {
                                    switchToPreviousChannel()
                                } else {
                                    viewModel.onEvent(PlayerEvent.OnPlayPause)
                                }
                            }
                            return@onKeyEvent pressed
                        }
                    }
                }

                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (!uiState.showControls) {
                                // RCTV: the preview stays; it plays after a short pause (or OK).
                                viewModel.onEvent(PlayerEvent.OnPreviewSeekReleased)
                                return@onKeyEvent true
                            }
                        }
                    }
                    return@onKeyEvent false
                }

                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    if (uiState.showPauseOverlay) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER,
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                // Resume directly from pause overlay in one click.
                                viewModel.onEvent(PlayerEvent.OnPlayPause)
                            }
                            KeyEvent.KEYCODE_MEDIA_PAUSE,
                            KeyEvent.KEYCODE_MEDIA_STOP -> {
                            }
                            else -> {
                                viewModel.onEvent(PlayerEvent.OnDismissPauseOverlay)
                            }
                        }
                        return@onKeyEvent true
                    }
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            if (!uiState.showControls) {
                                // RCTV (seek preview): OK plays the previewed position now.
                                if (uiState.pendingPreviewSeekPosition != null) {
                                    viewModel.onEvent(PlayerEvent.OnCommitPreviewSeek)
                                } else {
                                    viewModel.onEvent(PlayerEvent.OnPlayPause)
                                }
                                true
                            } else {
                                // Let the focused button handle it
                                false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            val overlayButtonsCoexist = skipButtonActuallyVisible &&
                                uiState.postPlayMode is PostPlayMode.AutoPlay
                            if (dvrChannel != null && !uiState.showControls) {
                                // RCTV (owner, the DVR): back or forward through the recording, on the
                                // timeline (the controls open on it).
                                liveUpToTimeline = true
                                viewModel.onEvent(PlayerEvent.OnToggleControls)
                                dvrScrub(
                                    // RCTV (owner, 29 Dec 2026): faster by how long it's held, not too fast.
                                    DvrScrubRates.deltaForKey(
                                        keyEvent.nativeKeyEvent,
                                        forward = keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                                    )
                                )
                                true
                            } else if (liveVodOffered && !uiState.showControls &&
                                keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                            ) {
                                // RCTV: a live channel can't go back: "Watch From Beginning" instead.
                                liveVodPromptVisible = true
                                true
                            } else if (!uiState.showControls && !overlayButtonsCoexist) {
                                val isLeft =
                                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                                val deltaMs = PlayerScrubRates.deltaMsForKeyRepeat(
                                    repeatCount = keyEvent.nativeKeyEvent.repeatCount,
                                    forward = !isLeft
                                )
                                viewModel.onEvent(PlayerEvent.OnPreviewSeekBy(deltaMs))
                                true
                            } else {
                                // Let focus system handle navigation when controls are visible
                                // or both skip and next-episode buttons are on screen
                                false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                                if (!uiState.showControls) {
                                    // RCTV (as YouTube TV): a live channel's controls open on the timeline.
                                    liveUpToTimeline = uiState.contentType.equals("live", ignoreCase = true)
                                    viewModel.onEvent(PlayerEvent.OnToggleControls)
                                } else {
                                    try {
                                        progressBarFocusRequester.requestFocus()
                                    } catch (_: Exception) {
                                        val skipVisible = skipButtonActuallyVisible
                                        if (skipVisible) {
                                            try {
                                                skipIntroFocusRequester.requestFocus()
                                            } catch (_: Exception) {
                                            }
                                        } else if (uiState.postPlayMode is PostPlayMode.AutoPlay) {
                                            try {
                                                nextEpisodeFocusRequester.requestFocus()
                                            } catch (_: Exception) {
                                            }
                                        } else {
                                            viewModel.hideControls()
                                        }
                                    }
                                }
                                true
                            }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (!uiState.showControls) {
                                viewModel.onEvent(PlayerEvent.OnToggleControls)
                                true
                            } else {
                                // Let focus system handle navigation when controls are visible
                                false
                            }
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            viewModel.onEvent(PlayerEvent.OnPlayPause)
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY -> {
                            if (!uiState.isPlaying) {
                                viewModel.onEvent(PlayerEvent.OnPlayPause)
                            }
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            if (uiState.isPlaying) {
                                viewModel.onEvent(PlayerEvent.OnPlayPause)
                            }
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_STOP -> {
                            viewModel.onEvent(PlayerEvent.OnPlayPause)
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            // RCTV (owner, the DVR): forward through the recording.
                            if (dvrChannel != null) {
                                if (!uiState.showControls) {
                                    liveUpToTimeline = true
                                    viewModel.onEvent(PlayerEvent.OnToggleControls)
                                }
                                dvrScrub(DvrScrubRates.deltaForKey(keyEvent.nativeKeyEvent, forward = true))
                                return@onKeyEvent true
                            }
                            viewModel.onEvent(
                                PlayerEvent.OnSeekBy(
                                    PlayerScrubRates.deltaMsForKeyRepeat(
                                        repeatCount = keyEvent.nativeKeyEvent.repeatCount,
                                        forward = true
                                    )
                                )
                            )
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            // RCTV (owner, the DVR): back through the recording.
                            if (dvrChannel != null) {
                                if (!uiState.showControls) {
                                    liveUpToTimeline = true
                                    viewModel.onEvent(PlayerEvent.OnToggleControls)
                                }
                                dvrScrub(DvrScrubRates.deltaForKey(keyEvent.nativeKeyEvent, forward = false))
                                return@onKeyEvent true
                            }
                            // RCTV: rewinding a live channel offers "Watch From Beginning".
                            if (liveVodOffered) {
                                liveVodPromptVisible = true
                                return@onKeyEvent true
                            }
                            viewModel.onEvent(
                                PlayerEvent.OnSeekBy(
                                    PlayerScrubRates.deltaMsForKeyRepeat(
                                        repeatCount = keyEvent.nativeKeyEvent.repeatCount,
                                        forward = false
                                    )
                                )
                            )
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        val postPlayRecommendationPlayerWidth by animateFloatAsState(
            targetValue = if (postPlayRecommendationState.isVisible) 0.32f else 1f,
            animationSpec = tween(durationMillis = POST_PLAY_RECOMMENDATION_TRANSITION_MS),
            label = "postPlayRecommendationPlayerWidth"
        )
        val postPlayRecommendationPlayerPadding by animateDpAsState(
            targetValue = if (postPlayRecommendationState.isVisible) NuvioTheme.spacing.xxl else 0.dp,
            animationSpec = tween(durationMillis = POST_PLAY_RECOMMENDATION_TRANSITION_MS),
            label = "postPlayRecommendationPlayerPadding"
        )
        val postPlayRecommendationPlayerCornerRadius by animateDpAsState(
            targetValue = if (postPlayRecommendationState.isVisible) 12.dp else 0.dp,
            animationSpec = tween(durationMillis = POST_PLAY_RECOMMENDATION_TRANSITION_MS),
            label = "postPlayRecommendationPlayerCornerRadius"
        )
        val postPlayRecommendationPlayerBorderAlpha by animateFloatAsState(
            targetValue = if (postPlayRecommendationState.isVisible) 0.2f else 0f,
            animationSpec = tween(durationMillis = POST_PLAY_RECOMMENDATION_TRANSITION_MS),
            label = "postPlayRecommendationPlayerBorderAlpha"
        )
        // RCTV (game center, as YouTube TV): the video moves to the left, rounded, beside the panel.
        val gameCenterProgress by animateFloatAsState(
            targetValue = if (showGameCenter) 1f else 0f,
            animationSpec = tween(durationMillis = GAME_CENTER_TRANSITION_MS),
            label = "gameCenterProgress"
        )
        val gameCenterActive = gameCenterProgress > 0.001f
        val playerSurfaceShape = RoundedCornerShape(postPlayRecommendationPlayerCornerRadius)
        val playerSurfaceIsFullscreen = !postPlayRecommendationState.isVisible &&
            postPlayRecommendationPlayerWidth >= 0.999f && !gameCenterActive
        val gameCenterSurfaceModifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = GAME_CENTER_VIDEO_START * gameCenterProgress)
            .fillMaxWidth(1f - (1f - GAME_CENTER_VIDEO_WIDTH) * gameCenterProgress)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp * gameCenterProgress))
            .background(Color.Black)
        val fullPlayerSurfaceModifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = postPlayRecommendationPlayerPadding, top = postPlayRecommendationPlayerPadding)
            .fillMaxWidth(postPlayRecommendationPlayerWidth)
            .aspectRatio(16f / 9f)
            .clip(playerSurfaceShape)
            .border(
                BorderStroke(1.dp, Color.White.copy(alpha = postPlayRecommendationPlayerBorderAlpha)),
                playerSurfaceShape
            )
            .then(
                if (transparentLetterbox && playerSurfaceIsFullscreen) Modifier
                else Modifier.background(Color.Black)
            )
            .zIndex(
                if (postPlayRecommendationState.isVisible || postPlayRecommendationPlayerWidth < 0.999f) {
                    2.2f
                } else {
                    0f
                }
            )

        val playerSurfaceModifier = if (gameCenterActive) gameCenterSurfaceModifier else fullPlayerSurfaceModifier

        if (gameCenterActive) {
            // Behind the smaller video: the panel's dark backdrop.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF16161B).copy(alpha = gameCenterProgress),
                                Color(0xFF0A0A0D).copy(alpha = gameCenterProgress)
                            )
                        )
                    )
            )
        }

        if (!exitDispatched &&
            !postPlayRecommendationState.isTrailerPlaying &&
            (!postPlayRecommendationState.isVisible || !postPlayRecommendationState.hasAutoPlayedTrailer)
        ) {
            LaunchedEffect(postPlayRecommendationState.isVisible) {
                val playerView = viewModel.controller.exoPlayerView
                val vis = if (postPlayRecommendationState.isVisible) {
                    android.view.View.GONE
                } else {
                    android.view.View.VISIBLE
                }
                playerView?.subtitleView?.visibility = vis
                playerView?.setAssOverlayVisibility(vis)
            }

            Box(
                modifier = playerSurfaceModifier.then(
                    if (showGameCenter) {
                        Modifier
                            .focusRequester(gameCenterVideoFocus)
                            .onFocusChanged { gameCenterVideoFocused = it.isFocused }
                            .onKeyEvent { event ->
                                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onKeyEvent false
                                when (event.nativeKeyEvent.keyCode) {
                                    // OK: the game full screen again.
                                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                        showGameCenter = false
                                        runCatching { containerFocusRequester.requestFocus() }
                                        true
                                    }
                                    // Right: back to the panel, on its tab.
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        gameCenterTabSignal++
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .focusable()
                            .then(
                                if (gameCenterVideoFocused) {
                                    Modifier.border(BorderStroke(3.dp, Color.White), RoundedCornerShape(16.dp))
                                } else {
                                    Modifier
                                }
                            )
                    } else {
                        Modifier
                    }
                )
            ) {
                if (uiState.internalPlayerEngine == InternalPlayerEngine.MVP_PLAYER) {
                    MpvPlayerSurface(
                        viewModel = viewModel,
                        isPlaying = uiState.isPlaying,
                        isBuffering = uiState.isBuffering,
                        aspectMode = uiState.aspectMode,
                        subtitleStyle = uiState.subtitleStyle,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    viewModel.exoPlayer?.let { player ->
                        ExoPlayerSurface(
                            player = player,
                            controller = viewModel.controller,
                            isPlaying = uiState.isPlaying,
                            isBuffering = uiState.isBuffering,
                            aspectMode = uiState.aspectMode,
                            useLibass = uiState.useLibass,
                            libassRenderType = uiState.libassRenderType,
                            subtitleStyle = uiState.subtitleStyle,
                            onBindSubtitleView = viewModel::bindExoSubtitleView,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // RCTV (owner): the channel turning to its other version by itself: its last picture
                // stays here (same size and zoom) until the other version shows its own.
                liveSwitchFrame?.let { frame ->
                    val picture = remember(frame) { frame.bitmap.asImageBitmap() }
                    androidx.compose.foundation.Image(
                        bitmap = picture,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = frame.scaleX
                                scaleY = frame.scaleY
                            }
                    )
                }

                if (postPlayRecommendationState.canReturnToPlayer) {
                    PostPlayRecommendationPlayerWindow(
                        focusRequester = postPlayRecommendationPlayerWindowFocusRequester,
                        downFocusRequester = postPlayRecommendationFocusRequester,
                        onBack = handleBackPress,
                        onClick = {
                            returnToPlayerFromPostPlay()
                            if (!uiState.showControls) {
                                viewModel.onEvent(PlayerEvent.OnToggleControls)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showGameCenter,
            enter = fadeIn(animationSpec = tween(GAME_CENTER_TRANSITION_MS)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(GAME_CENTER_PANEL_WIDTH)
                .fillMaxHeight()
                .zIndex(3f)
        ) {
            val tabGame = keyPlaysTabGame
            val tabChannel = dvrChannel
            val tabKeyPlays = remember(tabGame, keyPlaysSeenVersion, tabChannel?.id) {
                if (tabGame == null || tabChannel == null) {
                    null
                } else {
                    GameCenterKeyPlays(
                        tab = KeyPlaysTabState.of(tabGame.moments, KeyPlaysSeen.of(tabGame.recordingId)),
                        teams = tabGame.keyPlays.teams,
                        onCatchUp = {
                            showGameCenter = false
                            runCatching { containerFocusRequester.requestFocus() }
                            KeyPlaysTabState.of(tabGame.moments, KeyPlaysSeen.of(tabGame.recordingId)).firstHiddenAtMs
                                ?.let { from -> keyPlaysStart(tabChannel, from, false) }
                        },
                        onPlay = { moment ->
                            showGameCenter = false
                            runCatching { containerFocusRequester.requestFocus() }
                            val state = liveTvViewModel.dvr.value
                            keyPlaysReturnTo = if (state.recording && state.channelId == tabChannel.id) dvrPositionNow() else Long.MAX_VALUE
                            keyPlaysGame = tabGame
                            keyPlaysChannelId = tabChannel.id
                            keyPlaysGoTo(KeyPlaysRun(tabGame.recordingId, listOf(moment), 0))
                        }
                    )
                }
            }
            LiveGameCenterPanel(
                state = gameCenterState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 32.dp, end = 32.dp),
                onChooseGame = openOtherGame,
                focusTabSignal = gameCenterTabSignal,
                keyPlays = tabKeyPlays
            )
        }

        if (!exitDispatched) {
            PostPlayRecommendationOverlay(
                state = postPlayRecommendationState,
                currentTitle = uiState.contentName ?: uiState.title,
                showManualPlayOption = effectiveAutoplayEnabled,
                playFocusRequester = postPlayRecommendationFocusRequester,
                playerWindowFocusRequester = postPlayRecommendationPlayerWindowFocusRequester,
                onBack = handleBackPress,
                onStopTrailer = viewModel::onPostPlayTrailerEnded,
                onPlay = { recommendation ->
                    if (!exitDispatched) {
                        exitDispatched = true
                        viewModel.stopAndRelease()
                        currentOnPlayRecommendation(recommendation, false)
                    }
                },
                onPlayManually = { recommendation ->
                    if (!exitDispatched) {
                        exitDispatched = true
                        viewModel.stopAndRelease()
                        currentOnPlayRecommendation(recommendation, true)
                    }
                },
                onOpenDetails = { recommendation ->
                    if (!exitDispatched) {
                        exitDispatched = true
                        viewModel.stopAndRelease()
                        currentOnOpenRecommendationDetails(recommendation)
                    }
                },
                onPlayTrailer = viewModel::playPostPlayTrailer,
                onTrailerEnded = viewModel::onPostPlayTrailerEnded,
                onPreviousRecommendation = viewModel::showPreviousPostPlayRecommendation,
                onNextRecommendation = viewModel::showNextPostPlayRecommendation,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
            )
        }

        LoadingOverlay(
            visible = uiState.showLoadingOverlay && uiState.error == null && !postPlayRecommendationState.isVisible &&
                liveSwitchFrame == null,
            backdropUrl = uiState.backdrop,
            logoUrl = if (recordedShow != null) recordedShowArt?.logo else uiState.logo,
            title = recordedShow?.let {
                com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(it)
                    ?: com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(it.title).ifBlank { it.title }
            } ?: uiState.title,
            message = uiState.loadingMessage.takeIf { uiState.showPlayerLoadingStatus || uiState.isTorrentStream },
            progress = uiState.loadingProgress,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2f),
            matchup = gameMatchup.takeIf { isLiveTvChannel }
        )

        if (uiState.playbackIssueReportsEnabled &&
            uiState.showLoadingOverlay &&
            liveSwitchFrame == null &&
            uiState.error == null &&
            uiState.loadingIssueReportVisible &&
            !postPlayRecommendationState.isVisible
        ) {
            LoadingIssueReportAction(
                elapsedMs = uiState.loadingIssueElapsedMs,
                reportStatus = uiState.playbackIssueReportStatus,
                reportId = uiState.playbackIssueReportId,
                reportError = uiState.playbackIssueReportError,
                onReport = { viewModel.onEvent(PlayerEvent.OnReportPlaybackIssue) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp)
                    .zIndex(2.4f)
            )
        }

        // RCTV (owner, 17 Dec: "si estoy viendo un programa grabado… quiero que salga el logo del
        // programa", not the channel's): a recording paused shows its show (TMDB's logo, else its
        // name) and what it's about.
        val pausedProgram = remember(uiState.showPauseOverlay, dvrRecording, playingLiveChannel?.id, recordedShowProgram) {
            val channel = playingLiveChannel
            val fromGuide = if (uiState.showPauseOverlay && dvrRecording && channel != null) {
                liveTvViewModel.programAt(channel, dvrPositionNow())
            } else {
                null
            }
            fromGuide ?: recordedShowProgram?.takeIf { uiState.showPauseOverlay }
        }
        val pausedArtContext = LocalContext.current
        val pausedArt by androidx.compose.runtime.produceState<com.nuvio.tv.ui.screens.livetv.GuideProgramArt?>(null, pausedProgram?.title) {
            value = pausedProgram?.let { program ->
                runCatching {
                    dagger.hilt.android.EntryPointAccessors
                        .fromApplication(pausedArtContext.applicationContext, com.nuvio.tv.ui.components.ProgramArtEntryPoint::class.java)
                        .programArt()
                        .programArt(program)
                }.getOrNull()
            }
        }
        PauseOverlay(
            visible = uiState.showPauseOverlay && uiState.error == null &&
                !uiState.showLoadingOverlay && !postPlayRecommendationState.isVisible,
            onClose = { viewModel.onEvent(PlayerEvent.OnDismissPauseOverlay) },
            title = pausedProgram?.let { com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(it.title).ifBlank { it.title } } ?: uiState.title,
            logo = if (pausedProgram != null) pausedArt?.logo else uiState.logo,
            episodeTitle = uiState.currentEpisodeTitle,
            season = uiState.currentSeason,
            episode = uiState.currentEpisode,
            year = uiState.releaseYear,
            type = uiState.contentType,
            description = pausedProgram?.description?.takeIf { it.isNotBlank() } ?: uiState.description,
            brandLogoRes = uiState.brandLogoRes,
            brandLogoUrl = uiState.brandLogoUrl,
            brandName = uiState.brandName,
            ageRating = uiState.ageRating,
            runtime = uiState.runtime,
            showClock = !timelineIsLive,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2.5f)
        )

        StreamInfoOverlay(
            visible = uiState.showStreamInfoOverlay && uiState.error == null &&
                !uiState.showLoadingOverlay && !postPlayRecommendationState.isVisible,
            onClose = dismissStreamInfoOverlay,
            data = uiState.streamInfoData,
            hudEnabled = uiState.playerStatsHudEnabled,
            hudButtonShown = uiState.playerStatsHudButtonAvailable,
            onToggleHud = { viewModel.onEvent(PlayerEvent.OnTogglePlayerStatsHud) },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2.6f)
        )

        if (uiState.playerStatsHudEnabled && uiState.playerStatsHudButtonAvailable && uiState.error == null) {
            PlayerDebugStatsOverlay(
                viewModel = viewModel,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = NuvioTheme.spacing.xl, top = NuvioTheme.spacing.xl)
                    .zIndex(2.75f)
            )
        }

        // Torrent stats overlay (top-right corner)
        TorrentOverlay(
            visible = uiState.isTorrentStream && uiState.showTorrentStats &&
                !uiState.hideTorrentStats && uiState.error == null && !postPlayRecommendationState.isVisible,
            downloadSpeed = uiState.torrentDownloadSpeed,
            uploadSpeed = uiState.torrentUploadSpeed,
            peers = uiState.torrentPeers,
            seeds = uiState.torrentSeeds,
            totalProgress = uiState.torrentTotalProgress,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = NuvioTheme.spacing.lg, end = NuvioTheme.spacing.lg)
                .zIndex(2.7f)
        )

        // Buffering indicator — isolated in its own composable scope so that
        // isBuffering state changes only recompose this small subtree instead
        // of the entire PlayerScreen.
        PlayerBufferingIndicator(
            isBuffering = uiState.isBuffering && !postPlayRecommendationState.isVisible,
            // RCTV (owner): over the frozen picture of a channel turning to its other version, the
            // same small spinner as any pause of the picture (not the loading screen).
            showLoadingOverlay = uiState.showLoadingOverlay && liveSwitchFrame == null,
            isTorrentStream = uiState.isTorrentStream,
            torrentBufferingMessage = uiState.torrentBufferingMessage,
            torrentBufferingProgress = uiState.torrentBufferingProgress
        )

        // Error state
        if (uiState.error != null) {
            // RCTV (owner: every error on screen goes to Sentry and his email): the player's error, with what was playing.
            com.nuvio.tv.ui.components.ReportShownError(
                where = "player",
                text = uiState.error,
                details = buildMap {
                    uiState.title.takeIf { it.isNotBlank() }?.let { put("title", it) }
                    uiState.contentType?.takeIf { it.isNotBlank() }?.let { put("content_type", it) }
                }
            )
            if (uiState.liveChannelProblem) {
                // RCTV redesign (owner): his "There's a problem with this channel." screen (no button:
                // Back leaves).
                LiveChannelProblemScreen()
            } else ErrorOverlay(
                message = uiState.error!!,
                showSwitchToMpvAction = uiState.showSwitchToMpvErrorAction &&
                    uiState.internalPlayerEngine != InternalPlayerEngine.MVP_PLAYER,
                onSwitchToMpv = { viewModel.onEvent(PlayerEvent.OnSwitchToMpvPlayer) },
                showReportAction = uiState.playbackIssueReportsEnabled,
                reportStatus = uiState.playbackIssueReportStatus,
                reportId = uiState.playbackIssueReportId,
                reportError = uiState.playbackIssueReportError,
                onReport = { viewModel.onEvent(PlayerEvent.OnReportPlaybackIssue) },
                onBack = exitPlayerFromError
            )
        }

        val endPromptEpisode = nextEpisodeForEndPrompt.takeIf { shouldConfirmNextEpisodeOnEnd }
        if (endPromptEpisode != null) {
            NextEpisodeEndPromptOverlay(
                nextEpisode = endPromptEpisode,
                onContinue = continueToNextEpisodeFromEndPrompt,
                onReturnToDetails = returnToDetailsFromEndPrompt
            )
        }

        val skipButtonBottomPadding by animateDpAsState(
            targetValue = if (uiState.showControls) 122.dp else 30.dp,
            animationSpec = tween(durationMillis = NuvioMotion.tokens.durations.fast),
            label = "skipButtonBottomPadding"
        )

        // Skip Intro button (bottom-left, lifted when controls are visible)
        val skipIntroCanFocus = isSkipIntroCanFocus(
            subtitleOverlayVisible = uiState.showSubtitleOverlay,
        )
        SkipIntroButton(
            interval = if (uiState.showPauseOverlay || uiState.showLoadingOverlay || postPlayRecommendationState.isVisible ||
                // RCTV Skip Ads (owner, 23 Dec): Skip Ad only full screen, never with the controls.
                SkipAdsRules.hiddenWithControls(uiState.activeSkipInterval, uiState.showControls)
            ) {
                null
            } else {
                uiState.activeSkipInterval
            },
            dismissed = uiState.skipIntervalDismissed,
            targetsPostCredits = uiState.activeSkipTargetsPostCredits,
            controlsVisible = uiState.showControls,
            // Autoplay next-episode card owns focus; subtitle menu must keep D-pad focus (#2874).
            suppressFocus = (uiState.postPlayMode is PostPlayMode.AutoPlay &&
                postPlayRecommendationState.recommendation == null) || !skipIntroCanFocus,
            canFocus = skipIntroCanFocus,
            onSkip = { viewModel.onEvent(PlayerEvent.OnSkipIntro) },
            onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissSkipIntro) },
            onVisibilityChanged = { skipButtonActuallyVisible = it },
            onFocused = { viewModel.scheduleHideControls() },
            focusRequester = skipIntroFocusRequester,
            downFocusRequester = if (uiState.showControls) progressBarFocusRequester else null,
            upFocusRequester = if (uiState.showSubtitleDelayOverlay || uiState.showSubtitleTimingDialog) {
                if (subtitleDelayFocusTarget == SubtitleDelayFocusTarget.RESET) {
                    subtitleDelayResetFocusRequester
                } else {
                    subtitleDelaySyncLineFocusRequester
                }
            } else {
                null
            },
            rightFocusRequester = if (uiState.postPlayMode is PostPlayMode.AutoPlay) nextEpisodeFocusRequester else null,
            onHideControls = {
                if (uiState.showControls) viewModel.hideControls()
                else viewModel.onEvent(PlayerEvent.OnToggleControls)
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = NuvioTheme.spacing.xxl, bottom = skipButtonBottomPadding)
                .zIndex(2.1f)
        )
        PostPlayOverlay(
            mode = uiState.postPlayMode.takeIf {
                uiState.error == null &&
                    !postPlayRecommendationState.isVisible &&
                    postPlayRecommendationState.recommendation == null &&
                    !shouldConfirmNextEpisodeOnEnd &&
                    !uiState.showLoadingOverlay &&
                    !uiState.showPauseOverlay &&
                    !uiState.showStreamInfoOverlay &&
                    !uiState.showEpisodesPanel &&
                    !uiState.showSourcesPanel &&
                    !uiState.showAudioOverlay &&
                    !uiState.showSubtitleOverlay &&
                    !uiState.showSubtitleStylePanel &&
                    !uiState.showSubtitleDelayOverlay &&
                    !uiState.showSubtitleTimingDialog &&
                    !uiState.showSpeedDialog &&
                    !uiState.showMoreDialog
            },
            controlsVisible = uiState.showControls,
            blurUnwatchedEpisodes = uiState.blurUnwatchedEpisodes,
            nextEpisodeFocusRequester = nextEpisodeFocusRequester,
            progressBarFocusRequester = if (uiState.showControls) progressBarFocusRequester else null,
            leftFocusRequester = if (skipButtonActuallyVisible) skipIntroFocusRequester else null,
            onPlayNext = { viewModel.onEvent(PlayerEvent.OnPlayNextEpisode) },
            onContinueStillWatching = { viewModel.onEvent(PlayerEvent.OnStillWatchingContinue) },
            onDismissStillWatching = { viewModel.onEvent(PlayerEvent.OnDismissStillWatchingPrompt) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 26.dp, bottom = if (uiState.showControls) 122.dp else 30.dp)
                .zIndex(2.1f),
        )

        // Parental guide overlay (shows when video first starts playing)
        ParentalGuideOverlay(
            warnings = uiState.parentalWarnings,
            isVisible = uiState.showParentalGuide,
            onAnimationComplete = {
                viewModel.onEvent(PlayerEvent.OnParentalGuideHide)
            },
            modifier = Modifier.align(Alignment.TopStart)
        )

        DisplayModeOverlay(
            info = uiState.displayModeInfo,
            isVisible = uiState.showDisplayModeInfo,
            onAnimationComplete = {
                viewModel.onEvent(PlayerEvent.OnHideDisplayModeInfo)
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(2.2f)
        )

        val showClockOverlay = uiState.showControls &&
            uiState.osdClockEnabled &&
            !uiState.usesTitleControls &&
            uiState.error == null &&
            !uiState.showLoadingOverlay &&
            !uiState.showPauseOverlay &&
            !uiState.showEpisodesPanel &&
            !uiState.showSourcesPanel &&
            !uiState.showAudioOverlay &&
            !uiState.showSubtitleOverlay &&
            !uiState.showSubtitleStylePanel &&
            !uiState.showSpeedDialog &&
            !uiState.showMoreDialog &&
            !uiState.showDisplayModeInfo &&
            !postPlayRecommendationState.isVisible

        AnimatedVisibility(
            visible = showClockOverlay,
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 28.dp, top = NuvioTheme.spacing.xl)
                .zIndex(2.15f)
        ) {
            PlayerClockOverlayHost(
                viewModel = viewModel,
                playbackSpeed = uiState.playbackSpeed
            )
        }

        // Controls overlay
        AnimatedVisibility(
            visible = uiState.showControls && uiState.error == null &&
                !uiState.showLoadingOverlay && !uiState.showPauseOverlay &&
                !uiState.showStreamInfoOverlay &&
                !uiState.showSubtitleStylePanel &&
                !uiState.showSubtitleDelayOverlay &&
                !uiState.showEpisodesPanel &&
                !uiState.showSourcesPanel &&
                !uiState.showAudioOverlay &&
                !uiState.showSubtitleOverlay &&
                !uiState.showSpeedDialog &&
                !postPlayRecommendationState.isVisible &&
                uiState.postPlayMode !is PostPlayMode.StillWatching,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(200))
        ) {
            val context = LocalContext.current
            // A Live TV channel: the live controls (what's on, Networks, quality, captions, library).
            if (uiState.contentType.equals("live", ignoreCase = true)) {
                LiveTvPlayerOverlay(
                    uiState = uiState,
                    liveViewModel = liveTvViewModel,
                    initialFocusRequester = playPauseFocusRequester,
                    progressFocusRequester = progressBarFocusRequester,
                    onEvent = viewModel::onEvent,
                    onResetHideTimer = {
                        viewModel.scheduleHideControls()
                        viewModel.onUserInteraction()
                    },
                    onHideControls = { viewModel.hideControls() },
                    onPlayChannel = switchLiveChannel,
                    onPlayVersion = { viewModel.playLiveVersion(it) },
                    onPlayGameVersion = { viewModel.playGameVersion(it) },
                    onOpenTitle = openLiveTitle,
                    onOpenEpisode = openLiveEpisode,
                    onOpenGameCenter = openGameCenter.takeIf { gameCenterAvailable },
                    game = watchingGame,
                    gameLanguage = languageGame
                        ?.takeIf { gameSpanish || spanishBroadcast != null }
                        ?.let { LiveGameLanguage(spanish = gameSpanish, onChoose = chooseGameLanguage) },
                    onReportProblem = { viewModel.openBugReport() },
                    onOpenMoreToWatch = openMoreToWatch,
                    recordedShow = recordedShow,
                    panelBack = livePanelBack,
                    // RCTV (owner, the DVR): a recorded program of the channel playing: right here,
                    // from its start, on the timeline.
                    // RCTV (owner, 17 Dec): a show's recording chosen in Episodes plays here, from
                    // where this profile left it.
                    onPlayRecording = { recording ->
                        val channel = playingLiveChannel
                        if (channel != null) {
                            dvrJobs[0]?.cancel()
                            dvrPreviewMs = null
                            dvrJobs[1]?.cancel()
                            dvrJobs[1] = liveScope.launch {
                                val start = liveTvViewModel.cloudRecordingStart(recording)
                                if (exitDispatched) return@launch
                                if (start == null) {
                                    com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                                        liveContext,
                                        liveContext.getString(R.string.dvr_play_failed),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    return@launch
                                }
                                LiveDvrHandoff.pin(channel.id, recording.id, recording)
                                liveTvViewModel.dvrPlayingRecording(channel, start)
                                viewModel.playLiveRecording(
                                    url = start.url,
                                    name = channel.name,
                                    logo = channel.logoUrl,
                                    recording = true,
                                    startPositionMs = start.startPositionMs,
                                    cloud = true,
                                    recordingId = start.recordingId
                                )
                            }
                        }
                    },
                    onPlayCatchUp = { channel, program ->
                        if (dvrChannel != null && channel.id == dvrChannel.id) {
                            viewModel.hideControls()
                            dvrPlayAt(program.startMs)
                        } else if (channel.id == playingLiveChannel?.id) {
                            // RCTV (owner, 16 Dec: "todo el mismo player"): the Guide still loading:
                            // it plays here as soon as the channel can go back (LiveDvrHandoff).
                            LiveDvrHandoff.set(channel.id, program.startMs)
                            viewModel.hideControls()
                        } else {
                            playCatchUp(channel, program)
                        }
                    },
                    // RCTV (owner): Left on the timeline: "Watch From Beginning" full screen, as Left
                    // from full screen.
                    onWatchFromBeginning = if (liveVodOffered) {
                        {
                            liveVodPromptVisible = true
                            viewModel.hideControls()
                        }
                    } else {
                        null
                    },
                    dvr = if (dvrChannel != null) {
                        // Watched here only (the controls), so the whole player doesn't redraw each second.
                        val dvrTimeline by viewModel.playbackTimeline.collectAsState()
                        // Each second only behind live or while the timeline moves (live: now and then).
                        val dvrTicking = dvrRecording || dvrPreviewMs != null
                        val dvrClock by androidx.compose.runtime.produceState(System.currentTimeMillis(), dvrTicking) {
                            while (true) {
                                value = System.currentTimeMillis()
                                kotlinx.coroutines.delay(if (dvrTicking) 1_000L else 15_000L)
                            }
                        }
                        // RCTV Cloud DVR (owner: "el thumbnail como el Seekr"): the timeline moved through
                        // the account's recording: the picture of that moment (the last one stays while
                        // the next comes; none where there's no recording).
                        val dvrPictureAt = dvrPreviewMs
                        val dvrPicture by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                            null,
                            dvrPictureAt?.let { it / DVR_PICTURE_STEP_MS },
                            dvrChannel.id
                        ) {
                            value = if (dvrPictureAt == null) null else liveTvViewModel.cloudPictureAt(dvrChannel, dvrPictureAt)
                        }
                        // RCTV (owner, 28 Dec 2026): the account's recording still being recorded: its end
                        // is live (LIVE there, no Go Live), as YouTube TV.
                        val dvrRecordingEdgeMs = if (dvrRecording && dvrState.cloud && dvrTimeline.duration > 0L &&
                            viewModel.recordingStillGrowing()
                        ) {
                            dvrState.segmentStartMs + dvrTimeline.duration
                        } else {
                            Long.MAX_VALUE
                        }
                        val dvrThroughVps = dvrRecording && dvrState.timeShift
                        LiveDvrUi(
                            // RCTV time-shift (owner, 1 Jan 2027): live is its reserve behind now: LIVE there,
                            // and after a pause it's behind by what was paused.
                            positionMs = if (dvrThroughVps && livePoint.live) dvrClock - livePoint.delayMs
                            else if (dvrRecording) dvrState.segmentStartMs + dvrTimeline.currentPosition
                            else dvrClock,
                            previewMs = dvrPreviewMs,
                            nowMs = if (dvrThroughVps) dvrClock - livePoint.delayMs else minOf(dvrClock, dvrRecordingEdgeMs),
                            liveEdgeMs = if (dvrThroughVps) LivePoint.SLACK_MS else DVR_LIVE_EDGE_MS,
                            onScrub = dvrScrub,
                            onCommit = { dvrPreviewMs?.let(dvrPlayAt) },
                            onGoLive = {
                                keyPlaysStop()
                                dvrGoLive()
                            },
                            picture = dvrPicture,
                            // RCTV (owner, 24 Dec 2026: "quita el key plays abajo, quita eso"): no
                            // "Exit Key Plays" button; moving the timeline by hand, or Go Live, leaves them.
                            onExitKeyPlays = null,
                            recordingStartMs = if (finishedRecording != null) dvrState.segmentStartMs else 0L,
                            recordingEndMs = if (finishedRecording != null) dvrState.segmentEndMs else 0L
                        )
                    } else {
                        null
                    }
                )
            } else if (uiState.usesTitleControls) {
                // RCTV: a movie's or an episode's controls, as designed (the rest keep the row below).
                TitlePlayerControlsOverlay(
                    uiState = uiState,
                    viewModel = viewModel,
                    playPauseFocusRequester = playPauseFocusRequester,
                    progressBarFocusRequester = progressBarFocusRequester,
                    progressBarUpFocusRequester = when {
                        skipButtonActuallyVisible -> skipIntroFocusRequester
                        uiState.postPlayMode is PostPlayMode.AutoPlay -> nextEpisodeFocusRequester
                        else -> null
                    },
                    isInWatchlist = movieInWatchlist,
                    videoQuality = remember(uiState.showControls, uiState.isPlaying, uiState.isBuffering) {
                        viewModel.videoQualityLabel()
                    },
                    onPlayPause = { viewModel.onEvent(PlayerEvent.OnPlayPause) },
                    onPlayNextEpisode = { viewModel.onEvent(PlayerEvent.OnPlayNextEpisode) },
                    onShowEpisodesPanel = { viewModel.onEvent(PlayerEvent.OnShowEpisodesPanel) },
                    onSeekBy = { viewModel.onEvent(PlayerEvent.OnSeekBy(it)) },
                    onShowAudioAndSubtitles = {
                        audioSettingsOpen = false
                        viewModel.onEvent(PlayerEvent.OnShowAudioOverlay)
                    },
                    // RCTV (owner): OK held on CC syncs the subtitles on screen again.
                    onResyncSubtitles = { viewModel.resyncSubtitles() },
                    onShowDetails = { viewModel.onEvent(PlayerEvent.OnShowDetails) },
                    onToggleWatchlist = { viewModel.toggleWatchlist() },
                    onShowSourcesPanel = { viewModel.onEvent(PlayerEvent.OnShowSourcesPanel) },
                    onShowSpeedDialog = { viewModel.onEvent(PlayerEvent.OnShowSpeedDialog) },
                    onToggleMoreActions = {
                        if (uiState.showMoreDialog) {
                            viewModel.onEvent(PlayerEvent.OnDismissMoreDialog)
                        } else {
                            viewModel.onEvent(PlayerEvent.OnShowMoreDialog)
                        }
                    },
                    onOpenSettings = { showMovieSettings = true },
                    onReportProblem = { viewModel.openBugReport() },
                    onResetHideTimer = {
                        viewModel.scheduleHideControls()
                        viewModel.onUserInteraction()
                    },
                    onHideControls = { viewModel.hideControls() }
                )
            } else PlayerControlsOverlay(
                uiState = uiState,
                viewModel = viewModel,
                playPauseFocusRequester = playPauseFocusRequester,
                progressBarFocusRequester = progressBarFocusRequester,
                streamInfoFocusRequester = streamInfoFocusRequester,
                reportCodeVisible = reportCodeVisible,
                progressBarUpFocusRequester = when {
                    skipButtonActuallyVisible -> skipIntroFocusRequester
                    uiState.postPlayMode is PostPlayMode.AutoPlay -> nextEpisodeFocusRequester
                    else -> null
                },
                onPlayPause = { viewModel.onEvent(PlayerEvent.OnPlayPause) },
                onPlayNextEpisode = { viewModel.onEvent(PlayerEvent.OnPlayNextEpisode) },
                onSeekForward = { viewModel.onEvent(PlayerEvent.OnSeekForward) },
                onSeekBackward = { viewModel.onEvent(PlayerEvent.OnSeekBackward) },
                onSeekTo = { viewModel.onEvent(PlayerEvent.OnSeekTo(it)) },
                onShowEpisodesPanel = { viewModel.onEvent(PlayerEvent.OnShowEpisodesPanel) },
                onShowSourcesPanel = { viewModel.onEvent(PlayerEvent.OnShowSourcesPanel) },
                onShowAudioDialog = { viewModel.onEvent(PlayerEvent.OnShowAudioOverlay) },
                onShowSubtitleDialog = { viewModel.onEvent(PlayerEvent.OnShowSubtitleOverlay) },
                onShowSpeedDialog = { viewModel.onEvent(PlayerEvent.OnShowSpeedDialog) },
                onToggleAspectRatio = {
                    Log.d("PlayerScreen", "onToggleAspectRatio called - dispatching event")
                    viewModel.onEvent(PlayerEvent.OnToggleAspectRatio)
                },
                onSwitchPlayerEngine = { viewModel.onEvent(PlayerEvent.OnSwitchInternalPlayerEngine) },
                onReportPlaybackIssue = { viewModel.onEvent(PlayerEvent.OnReportPlaybackIssue) },
                onToggleMoreActions = {
                    if (uiState.showMoreDialog) {
                        viewModel.onEvent(PlayerEvent.OnDismissMoreDialog)
                    } else {
                        viewModel.onEvent(PlayerEvent.OnShowMoreDialog)
                    }
                },
                onOpenInExternalPlayer = openInExternalPlayer,
                onShowStreamInfo = {
                    restoreStreamInfoFocus = true
                    viewModel.onEvent(PlayerEvent.OnShowStreamInfo)
                },
                onResetHideTimer = {
                    viewModel.scheduleHideControls()
                    viewModel.onUserInteraction()
                },
                onHideControls = { viewModel.hideControls() },
                onBack = { exitPlayer() },
                skipButtonVisible = skipButtonActuallyVisible
            )
        }

        // RCTV Live TV: what's on is looked up (TMDB, then its sources) while the channel plays, and
        // Left shows "Watch From Beginning" in the middle of the screen.
        if (isLiveTvChannel) {
            LiveVodWatcher(liveViewModel = liveTvViewModel, channelName = uiState.title, channelLogo = uiState.logo)
            LaunchedEffect(liveVodOffered, uiState.showControls) {
                if (!liveVodOffered || uiState.showControls) liveVodPromptVisible = false
            }
            LiveRecordingNotice(
                visible = recordingNoticeVisible,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 26.dp, bottom = 30.dp)
                    .zIndex(2.1f)
            )
            // RCTV Key Plays (owner, 23 Dec 2026): the play catching up is on, top right.
            val badgeRun = keyPlaysRun
            val badgeGame = keyPlaysGame
            if (badgeRun != null && badgeGame != null && !uiState.showControls) {
                KeyPlaysBadge(
                    run = badgeRun,
                    game = badgeGame,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 26.dp, top = 24.dp)
                        .zIndex(2.1f)
                )
            }
            // RCTV (owner, the DVR): a recorded channel opened mid-program.
            val promptProgram = dvrNowProgram
            // RCTV Key Plays (owner, 23 Dec 2026: "todo se cambia a ese panel"): a recorded game, in
            // YouTube TV's panel: Join live, Resume from last watch (watched), Catch up through key
            // plays (once they're known), Start from beginning.
            val promptGame = dvrCloudNow?.takeIf { com.nuvio.tv.ui.screens.livetv.RecordedGameInfo.isGame(it) }
            val promptChannel = dvrChannel
            if (dvrPromptVisible && promptProgram != null && !uiState.showControls && promptGame != null && promptChannel != null) {
                val promptKeyPlays by androidx.compose.runtime.produceState<LiveGameKeyPlays?>(null, promptGame.id) {
                    value = liveTvViewModel.cloudKeyPlays(promptChannel, System.currentTimeMillis())
                }
                val resumeAt = dvrResumeAtMs
                val keyPlaysFrom = resumeAt ?: promptGame.recordedFromMs
                val keyPlaysOffered = promptKeyPlays?.let { KeyPlaysRun.from(it.recordingId, it.moments, keyPlaysFrom) } != null
                val promptOptions = com.nuvio.tv.data.dvr.DvrResume.gameOptions(
                    live = true, resume = resumeAt != null, keyPlays = keyPlaysOffered
                )
                val promptGameInfo = remember(promptGame.id, promptKeyPlays, watchingGame?.id) {
                    com.nuvio.tv.ui.screens.livetv.RecordedGameInfo.of(promptGame, watchingGame, promptKeyPlays?.keyPlays)
                }
                // Nothing pressed for a while: live goes on (as the prompt it replaces); a press waits again.
                var promptPressed by remember(promptGame.id) { mutableStateOf(0) }
                LaunchedEffect(promptGame.id, promptPressed) {
                    kotlinx.coroutines.delay(DVR_GAME_PROMPT_TIMEOUT_MS)
                    dvrPromptVisible = false
                    runCatching { containerFocusRequester.requestFocus() }
                }
                // RCTV Key Plays (owner, 23 Dec 2026, 10:52 PM): the app's side panel, not the whole screen.
                Box(modifier = Modifier.fillMaxSize().zIndex(2.2f)) {
                com.nuvio.tv.ui.screens.livetv.RecordedGameSidePanel(
                    game = promptGameInfo,
                    options = promptOptions,
                    live = true,
                    onDismiss = {
                        dvrPromptVisible = false
                        runCatching { containerFocusRequester.requestFocus() }
                    },
                    onChoose = { option ->
                        dvrPromptVisible = false
                        runCatching { containerFocusRequester.requestFocus() }
                        when (option) {
                            com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE -> Unit
                            com.nuvio.tv.data.dvr.BeginOption.RESUME -> resumeAt?.let(dvrPlayAt)
                            com.nuvio.tv.data.dvr.BeginOption.KEY_PLAYS -> keyPlaysStart(promptChannel, keyPlaysFrom, false)
                            com.nuvio.tv.data.dvr.BeginOption.START_OVER -> dvrPlayAt(promptProgram.startMs)
                        }
                    },
                    onKey = { event ->
                        if (event.action == android.view.KeyEvent.ACTION_DOWN) promptPressed++
                    }
                )
                }
            } else if (dvrPromptVisible && promptProgram != null && !uiState.showControls) {
                LiveDvrStartPrompt(
                    programTitle = watchingGame?.let(LiveGameTitle::of)
                        ?: com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(promptProgram.title),
                    startedMinutesAgo = ((System.currentTimeMillis() - promptProgram.startMs) / 60_000L).toInt().coerceAtLeast(1),
                    onFromBeginning = {
                        dvrPromptVisible = false
                        runCatching { containerFocusRequester.requestFocus() }
                        dvrPlayAt(promptProgram.startMs)
                    },
                    onLive = {
                        dvrPromptVisible = false
                        runCatching { containerFocusRequester.requestFocus() }
                    },
                    modifier = Modifier.align(Alignment.Center),
                    onResume = dvrResumeAtMs?.let { resumeAt ->
                        {
                            dvrPromptVisible = false
                            runCatching { containerFocusRequester.requestFocus() }
                            dvrPlayAt(resumeAt)
                        }
                    }
                )
            }
            val promptVod = liveVod
            if (liveVodPromptVisible && liveVodOffered && promptVod != null) {
                LiveWatchFromBeginningPrompt(
                    state = promptVod,
                    onWatch = { watchLiveVod(promptVod.target) },
                    onDismiss = {
                        liveVodPromptVisible = false
                        runCatching { containerFocusRequester.requestFocus() }
                    },
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        // Aspect ratio indicator (floating pill)
        AnimatedVisibility(
            visible = uiState.showAspectRatioIndicator,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(200)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 80.dp)
        ) {
            AspectRatioIndicator(text = uiState.aspectRatioIndicatorText)
        }

        AnimatedVisibility(
            visible = uiState.showStreamSourceIndicator,
            enter = fadeIn(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
            exit = fadeOut(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 128.dp)
        ) {
            StreamSourceIndicator(text = uiState.streamSourceIndicatorText)
        }

        AnimatedVisibility(
            visible = uiState.showPlayerEngineSwitchInfo && uiState.error == null,
            enter = fadeIn(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
            exit = fadeOut(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
            modifier = Modifier
                .align(Alignment.Center)
                .zIndex(2.35f)
        ) {
            PlayerEngineSwitchIndicator(
                title = stringResource(R.string.player_engine_switching_title),
                message = uiState.playerEngineSwitchInfoText
            )
        }

        // Seek-only overlay (progress bar + time) when controls are hidden
        AnimatedVisibility(
            visible = uiState.showSubtitleDelayOverlay &&
                !uiState.showControls &&
                uiState.error == null &&
                !uiState.showLoadingOverlay &&
                !uiState.showPauseOverlay &&
                !uiState.showSubtitleStylePanel &&
                !uiState.showEpisodesPanel &&
                !uiState.showSourcesPanel &&
                !uiState.showAudioOverlay &&
                !uiState.showSubtitleOverlay &&
                !uiState.showSubtitleTimingDialog &&
                !uiState.showSpeedDialog,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 44.dp)
                .zIndex(2.3f)
        ) {
            SubtitleDelayOverlay(
                subtitleDelayMs = uiState.subtitleDelayMs,
                isResetButtonFocused = subtitleDelayFocusTarget == SubtitleDelayFocusTarget.RESET,
                isSyncLineButtonFocused = subtitleDelayFocusTarget == SubtitleDelayFocusTarget.SYNC_LINE,
                isSliderFocused = subtitleDelayFocusTarget == SubtitleDelayFocusTarget.SLIDER,
                resetFocusRequester = subtitleDelayResetFocusRequester,
                syncLineFocusRequester = subtitleDelaySyncLineFocusRequester,
                onResetFocused = { subtitleDelayFocusTarget = SubtitleDelayFocusTarget.RESET },
                onSyncLineFocused = { subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SYNC_LINE },
                onResetDelay = {
                    viewModel.onEvent(PlayerEvent.OnResetSubtitleDelay())
                    subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
                },
                onOpenSyncByLine = {
                    subtitleDelayFocusTarget = SubtitleDelayFocusTarget.SLIDER
                    // Card onClick already runs on confirm KEY_UP — no trailing release
                    // to swallow. KEY_DOWN open (SYNC_LINE branch above) sets the flag.
                    viewModel.onEvent(PlayerEvent.OnShowSubtitleTimingDialog)
                }
            )
        }

        AnimatedVisibility(
            visible = uiState.showSeekOverlay && !uiState.showControls && uiState.error == null &&
                !uiState.showLoadingOverlay && !uiState.showPauseOverlay &&
                !uiState.showSubtitleDelayOverlay && !uiState.showSubtitleTimingDialog &&
                !uiState.showMoreDialog &&
                !timelineIsLive,
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            SeekOverlayHost(viewModel = viewModel)
        }

        // RCTV (owner, as the live player's Episodes): the series' episodes in a row at the bottom
        // of the picture (the side panel stays only for an episode's sources).
        AnimatedVisibility(
            visible = uiState.showEpisodesPanel && !uiState.showEpisodeStreams && uiState.error == null,
            enter = slideInVertically(animationSpec = tween(220)) { it / 3 } + fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(animationSpec = tween(180)) { it / 3 } + fadeOut(animationSpec = tween(150))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                EpisodesBottomRow(
                    uiState = uiState,
                    onSeasonSelected = { viewModel.onEvent(PlayerEvent.OnEpisodeSeasonSelected(it)) },
                    onEpisodeSelected = { viewModel.onEvent(PlayerEvent.OnEpisodeSelected(it)) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        // Episodes/streams side panel (slides in from right): an episode's sources only.
        AnimatedVisibility(
            visible = uiState.showEpisodesPanel && uiState.showEpisodeStreams && uiState.error == null,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120))
        ) {
            // Scrim (fades in/out, no slide)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            )
        }

        // Panel itself (slides in from right)
        AnimatedVisibility(
            visible = uiState.showEpisodesPanel && uiState.showEpisodeStreams && uiState.error == null,
            enter = slideInHorizontally(
                animationSpec = tween(220),
                initialOffsetX = { it }
            ),
            exit = slideOutHorizontally(
                animationSpec = tween(220),
                targetOffsetX = { it }
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                EpisodesSidePanel(
                    uiState = uiState,
                    episodesFocusRequester = episodesFocusRequester,
                    streamsFocusRequester = streamsFocusRequester,
                    onClose = { viewModel.onEvent(PlayerEvent.OnDismissEpisodesPanel) },
                    onBackToEpisodes = { viewModel.onEvent(PlayerEvent.OnBackFromEpisodeStreams) },
                    onReloadEpisodeStreams = { viewModel.onEvent(PlayerEvent.OnReloadEpisodeStreams) },
                    onSeasonSelected = { viewModel.onEvent(PlayerEvent.OnEpisodeSeasonSelected(it)) },
                    onAddonFilterSelected = { viewModel.onEvent(PlayerEvent.OnEpisodeAddonFilterSelected(it)) },
                    onEpisodeSelected = { viewModel.onEvent(PlayerEvent.OnEpisodeSelected(it)) },
                    onStreamSelected = { viewModel.onEvent(PlayerEvent.OnEpisodeStreamSelected(it)) },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        // Sources panel scrim
        AnimatedVisibility(
            visible = uiState.showSourcesPanel && uiState.error == null,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120))
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            )
        }

        // Sources panel (slides in from right)
        AnimatedVisibility(
            visible = uiState.showSourcesPanel && uiState.error == null,
            enter = slideInHorizontally(
                animationSpec = tween(220),
                initialOffsetX = { it }
            ),
            exit = slideOutHorizontally(
                animationSpec = tween(220),
                targetOffsetX = { it }
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                StreamSourcesSidePanel(
                    uiState = uiState,
                    streamsFocusRequester = sourceStreamsFocusRequester,
                    onClose = {
                        if (uiState.currentStreamUrl.isNullOrBlank()) {
                            exitPlayer()
                        } else {
                            viewModel.onEvent(PlayerEvent.OnDismissSourcesPanel)
                        }
                    },
                    onReload = { viewModel.onEvent(PlayerEvent.OnReloadSourceStreams) },
                    onAddonFilterSelected = { viewModel.onEvent(PlayerEvent.OnSourceAddonFilterSelected(it)) },
                    onStreamSelected = { viewModel.onEvent(PlayerEvent.OnSourceStreamSelected(it)) },
                    onExpandStreams = { viewModel.controller.expandSourceFilteredStreamsIfNeeded() },
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        // Subtitle style panel scrim
        AnimatedVisibility(
            visible = uiState.showSubtitleStylePanel && uiState.error == null,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
            )
        }

        // Subtitle style panel
        AnimatedVisibility(
            visible = uiState.showSubtitleStylePanel && uiState.error == null,
            // RCTV: Subtitle Styling, as on Disney+ (fades in over the picture).
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                val isCurrentSubtitleAss = run {
                    val addon = uiState.selectedAddonSubtitle
                    if (addon != null) {
                        val url = addon.url.lowercase(java.util.Locale.US)
                        return@run url.contains(".ass") || url.contains(".ssa")
                    }
                    val track = uiState.subtitleTracks.getOrNull(uiState.selectedSubtitleTrackIndex)
                    if (track != null) {
                        val codec = track.codec?.lowercase(java.util.Locale.US).orEmpty()
                        return@run codec.contains("ass") || codec.contains("ssa") || track.name.contains("ASS", ignoreCase = true)
                    }
                    false
                }
                val isUsingMpv = uiState.internalPlayerEngine == InternalPlayerEngine.MVP_PLAYER
                // RCTV: mpv puts ASS/SSA in the app's style too; only libass keeps their own look.
                val isAssDisabled = isCurrentSubtitleAss && !isUsingMpv && uiState.useLibass

                SubtitleStylingPanel(
                    subtitleStyle = uiState.subtitleStyle,
                    // Done always works; the rest only on a subtitle that takes the app's style.
                    onEvent = { event ->
                        if (!isAssDisabled || event is PlayerEvent.OnDismissSubtitleStylePanel) viewModel.onEvent(event)
                    },
                    isStyleDisabledByLibass = isAssDisabled,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Audio track dialog (RCTV: a movie's or an episode's only from Settings' "Audio settings")
        AudioSelectionOverlay(
            visible = uiState.showAudioOverlay && (!uiState.usesTitleControls || audioSettingsOpen),
            tracks = uiState.audioTracks,
            selectedIndex = uiState.selectedAudioTrackIndex,
            audioDelayMs = uiState.audioDelayMs,
            audioAmplificationDb = uiState.audioAmplificationDb,
            isAmplificationAvailable = uiState.isAudioAmplificationAvailable,
            persistAmplification = uiState.persistAudioAmplification,
            centerMixLevelDb = uiState.centerMixLevelDb,
            isCenterMixAvailable = uiState.isCenterMixAvailable,
            onTrackSelected = { viewModel.onEvent(PlayerEvent.OnSelectAudioTrack(it)) },
            currentLanguage = uiState.currentAudioLanguage,
            switchingLanguage = uiState.audioLanguageSwitching,
            onLanguageSelected = { viewModel.onEvent(PlayerEvent.OnSelectAudioLanguage(it)) },
            onAudioDelayChange = { viewModel.onEvent(PlayerEvent.OnSetAudioDelayMs(it)) },
            onAmplificationChange = { viewModel.onEvent(PlayerEvent.OnSetAudioAmplificationDb(it)) },
            onPersistAmplificationChange = {
                viewModel.onEvent(PlayerEvent.OnSetPersistAudioAmplification(it))
            },
            onCenterMixLevelChange = {
                viewModel.onEvent(PlayerEvent.OnSetCenterMixLevelDb(it))
            },
            onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissTransientOverlay) },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2.6f)
        )

        // RCTV title controls: the Audio & Subtitles page (choosing a subtitle keeps it open).
        AudioSubtitlesPage(
            visible = uiState.showAudioOverlay && uiState.usesTitleControls && !audioSettingsOpen,
            currentLanguage = uiState.currentAudioLanguage,
            switchingLanguage = uiState.audioLanguageSwitching,
            onLanguageSelected = { viewModel.onEvent(PlayerEvent.OnSelectAudioLanguage(it)) },
            internalTracks = uiState.subtitleTracks,
            selectedInternalIndex = uiState.selectedSubtitleTrackIndex,
            addonSubtitles = uiState.addonSubtitles,
            selectedAddonSubtitle = uiState.selectedAddonSubtitle,
            onInternalSubtitleSelected = {
                viewModel.onEvent(PlayerEvent.OnSelectSubtitleTrack(it))
                viewModel.onEvent(PlayerEvent.OnShowAudioOverlay)
            },
            onAddonSubtitleSelected = {
                viewModel.onEvent(PlayerEvent.OnSelectAddonSubtitle(it))
                viewModel.onEvent(PlayerEvent.OnShowAudioOverlay)
            },
            onDisableSubtitles = {
                viewModel.onEvent(PlayerEvent.OnDisableSubtitles)
                viewModel.onEvent(PlayerEvent.OnShowAudioOverlay)
            },
            // RCTV (owner): the bars open Settings' Audio settings and Subtitle settings.
            onOpenAudioSettings = {
                audioSettingsOpen = true
                viewModel.onEvent(PlayerEvent.OnShowAudioOverlay)
            },
            onOpenSubtitleSettings = { viewModel.onEvent(PlayerEvent.OnShowSubtitleOverlay) },
            onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissTransientOverlay) },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2.6f)
        )

        SubtitleSelectionOverlay(
            visible = uiState.showSubtitleOverlay,
            internalTracks = uiState.subtitleTracks,
            selectedInternalIndex = uiState.selectedSubtitleTrackIndex,
            addonSubtitles = uiState.addonSubtitles,
            selectedAddonSubtitle = uiState.selectedAddonSubtitle,
            subtitleStyle = uiState.subtitleStyle,
            subtitleDelayMs = uiState.subtitleDelayMs,
            installedSubtitleAddonOrder = uiState.installedSubtitleAddonOrder,
            isLoadingAddons = uiState.isLoadingAddonSubtitles,
            useLibass = uiState.useLibass,
            isUsingMpv = uiState.internalPlayerEngine == InternalPlayerEngine.MVP_PLAYER,
            onInternalTrackSelected = { viewModel.onEvent(PlayerEvent.OnSelectSubtitleTrack(it)) },
            onAddonSubtitleSelected = { viewModel.onEvent(PlayerEvent.OnSelectAddonSubtitle(it)) },
            onDisableSubtitles = { viewModel.onEvent(PlayerEvent.OnDisableSubtitles) },
            onEvent = { viewModel.onEvent(it) },
            onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissTransientOverlay) },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2.6f)
        )

        PlayerOverlayScaffold(
            visible = uiState.showSubtitleTimingDialog &&
                uiState.error == null &&
                !uiState.showLoadingOverlay &&
                !uiState.showPauseOverlay &&
                !uiState.showEpisodesPanel &&
                !uiState.showSourcesPanel &&
                !uiState.showAudioOverlay &&
                !uiState.showSubtitleOverlay &&
                !uiState.showSubtitleStylePanel &&
                !uiState.showSubtitleDelayOverlay &&
                !uiState.showSpeedDialog &&
                !uiState.showMoreDialog,
            onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissSubtitleTimingDialog) },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2.35f),
            captureKeys = false,
            contentPadding = PaddingValues(top = 44.dp)
        ) {
            SubtitleTimingDialogHost(
                viewModel = viewModel,
                modifier = Modifier.align(Alignment.TopCenter),
                selectedAddonSubtitle = uiState.selectedAddonSubtitle,
                cues = uiState.subtitleAutoSyncCues,
                capturedVideoMs = uiState.subtitleAutoSyncCapturedVideoMs,
                statusMessage = uiState.subtitleAutoSyncStatus,
                errorMessage = uiState.subtitleAutoSyncError,
                isLoadingCues = uiState.subtitleAutoSyncLoading,
                onCaptureNow = { viewModel.onEvent(PlayerEvent.OnCaptureSubtitleAutoSyncTime) },
                onCueSelected = { cue ->
                    viewModel.onEvent(PlayerEvent.OnApplySubtitleAutoSyncCue(cue.startTimeMs))
                }
            )
        }

        if (showMovieSettings) {
            MoviePlayerSettingsDialog(
                reportEnabled = uiState.playbackIssueReportsEnabled,
                onAudioSettings = {
                    audioSettingsOpen = true
                    viewModel.onEvent(PlayerEvent.OnShowAudioOverlay)
                },
                onSubtitleSettings = { viewModel.onEvent(PlayerEvent.OnShowSubtitleOverlay) },
                onToggleAspectRatio = { viewModel.onEvent(PlayerEvent.OnToggleAspectRatio) },
                onSwitchPlayerEngine = { viewModel.onEvent(PlayerEvent.OnSwitchInternalPlayerEngine) },
                onOpenInExternalPlayer = openInExternalPlayer,
                onShowStreamInfo = { viewModel.onEvent(PlayerEvent.OnShowStreamInfo) },
                onReportPlaybackIssue = { viewModel.onEvent(PlayerEvent.OnReportPlaybackIssue) },
                onDismiss = { showMovieSettings = false }
            )
        }

        if (uiState.showSpeedDialog) {
            SpeedSelectionDialog(
                currentSpeed = uiState.playbackSpeed,
                onSpeedSelected = { viewModel.onEvent(PlayerEvent.OnSetPlaybackSpeed(it)) },
                onDismiss = { viewModel.onEvent(PlayerEvent.OnDismissTransientOverlay) }
            )
        }
    }
}

@Composable
private fun MpvPlayerSurface(
    viewModel: PlayerViewModel,
    isPlaying: Boolean,
    isBuffering: Boolean,
    aspectMode: AspectMode,
    subtitleStyle: SubtitleStyleSettings,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestAspectMode by rememberUpdatedState(aspectMode)
    // Sentry RCTV-TV-3: creating the view loads libmpv; when it can't load (no room left on a 32-bit
    // TV) the app used to close. Now nothing is created and the video goes back to ExoPlayer.
    val mpvView = remember(context) {
        if (com.nuvio.tv.core.player.MpvNative.isAvailable()) {
            NuvioMpvSurfaceView(context).apply {
                isFocusable = false
                isFocusableInTouchMode = false
            }
        } else {
            null
        }
    }
    if (mpvView == null) {
        LaunchedEffect(Unit) { viewModel.onMpvUnavailable() }
        return
    }

    AndroidView(
        factory = { mpvView },
        modifier = modifier.focusProperties { canFocus = false }
    )

    DisposableEffect(viewModel, mpvView) {
        viewModel.attachMpvView(mpvView)
        onDispose {
            viewModel.attachMpvView(null)
        }
    }

    DisposableEffect(mpvView) {
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            mpvView.applyAspectMode(latestAspectMode)
        }
        mpvView.addOnLayoutChangeListener(listener)
        onDispose {
            mpvView.removeOnLayoutChangeListener(listener)
        }
    }

    LaunchedEffect(mpvView, isPlaying, isBuffering) {
        val shouldKeepScreenOn = isPlaying || isBuffering
        if (mpvView.keepScreenOn != shouldKeepScreenOn) {
            mpvView.keepScreenOn = shouldKeepScreenOn
        }
    }

    LaunchedEffect(mpvView, aspectMode) {
        mpvView.applyAspectMode(aspectMode)
    }

    LaunchedEffect(mpvView, subtitleStyle) {
        mpvView.applySubtitleStyle(subtitleStyle)
    }
}

@Composable
private fun ExoPlayerSurface(
    player: ExoPlayer,
    controller: PlayerRuntimeController,
    isPlaying: Boolean,
    isBuffering: Boolean,
    aspectMode: AspectMode,
    useLibass: Boolean,
    libassRenderType: LibassRenderType,
    subtitleStyle: SubtitleStyleSettings,
    onBindSubtitleView: (androidx.media3.ui.SubtitleView?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestAspectMode by rememberUpdatedState(aspectMode)
    val latestBindSubtitleView by rememberUpdatedState(onBindSubtitleView)
    val latestSubtitleStyle by rememberUpdatedState(subtitleStyle)
    val playerView = remember(context, player) {
        PlayerView(context).apply {
            useController = false
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            keepScreenOn = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            enableComposeSurfaceSyncWorkaroundIfAvailable()
            this.player = player
        }
    }

    AndroidView(
        factory = { playerView },
        modifier = modifier.focusProperties { canFocus = false },
        update = {
            it.syncLibassOverlay(
                player = player,
                enabled = useLibass,
                renderType = libassRenderType
            )
            latestBindSubtitleView(it.subtitleView)
        }
    )

    DisposableEffect(playerView, player) {
        if (playerView.player !== player) {
            playerView.player = player
        }
        latestBindSubtitleView(playerView.subtitleView)
        onDispose {
            latestBindSubtitleView(null)
            if (playerView.player === player) {
                playerView.player = null
            }
        }
    }

    DisposableEffect(playerView) {
        controller.exoPlayerView = playerView
        onDispose {
            if (controller.exoPlayerView === playerView) {
                controller.exoPlayerView = null
            }
        }
    }

    DisposableEffect(player, playerView) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                controller.videoAspectRatio = if (videoSize.width > 0 && videoSize.height > 0) {
                    videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio / videoSize.height.toFloat()
                } else {
                    0f
                }
                playerView.post {
                    playerView.applyExoAspectMode(latestAspectMode)
                }
            }

            override fun onRenderedFirstFrame() {
                playerView.post {
                    playerView.applyExoAspectMode(latestAspectMode)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                // Re-apply subtitle style when tracks change so style is applied
                // even when subtitles are enabled after initial player setup.
                playerView.post {
                    playerView.applySubtitleStyleIfNeeded(latestSubtitleStyle, force = true)
                }
            }
        }
        player.addListener(listener)
        playerView.post {
            playerView.applyExoAspectMode(latestAspectMode)
        }
        onDispose {
            player.removeListener(listener)
        }
    }

    DisposableEffect(playerView) {
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            playerView.post {
                playerView.applyExoAspectMode(latestAspectMode)
            }
        }
        val removeListener = addExoAspectLayoutChangeListener(playerView, listener)
        onDispose {
            removeListener()
        }
    }

    LaunchedEffect(playerView, isPlaying, isBuffering) {
        val shouldKeepScreenOn = isPlaying || isBuffering
        if (playerView.keepScreenOn != shouldKeepScreenOn) {
            playerView.keepScreenOn = shouldKeepScreenOn
        }
    }

    LaunchedEffect(playerView, aspectMode) {
        playerView.applyExoAspectMode(aspectMode)
    }

    LaunchedEffect(playerView, player, useLibass, libassRenderType) {
        playerView.syncLibassOverlay(
            player = player,
            enabled = useLibass,
            renderType = libassRenderType
        )
    }

    LaunchedEffect(playerView, subtitleStyle) {
        playerView.applySubtitleStyleIfNeeded(subtitleStyle)
    }
}

private fun PlayerView.enableComposeSurfaceSyncWorkaroundIfAvailable() {
    runCatching {
        javaClass
            .getMethod("setEnableComposeSurfaceSyncWorkaround", java.lang.Boolean.TYPE)
            .invoke(this, false)
    }
}

private fun PlayerView.applyExoAspectMode(mode: AspectMode) {
    setTag(R.id.player_view_aspect_mode_tag, mode)
    applyExoAspectMode(this, mode)
}

private data class SubtitleAppliedConfig(
    val style: SubtitleStyleSettings,
    val isAss: Boolean
)

private fun PlayerView.isAssOrSsaSubtitleSelected(): Boolean {
    val currentTracks = player?.currentTracks
    if (currentTracks != null) {
        for (group in currentTracks.groups) {
            if (group.type != androidx.media3.common.C.TRACK_TYPE_TEXT) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSelected(index)) continue
                val format = group.getTrackFormat(index)
                if (format.sampleMimeType == androidx.media3.common.MimeTypes.TEXT_SSA) return true
                val hasAssCodec = format.codecs
                    ?.split(',')
                    ?.asSequence()
                    ?.map { it.trim().lowercase(java.util.Locale.US) }
                    ?.any { codec ->
                        codec == androidx.media3.common.MimeTypes.TEXT_SSA ||
                            codec == "s_text/ass" ||
                            codec == "s_text/ssa" ||
                            codec.endsWith("/x-ssa")
                    } == true
                if (hasAssCodec) return true
            }
        }
    }
    val sidecarKey = subtitleView?.getTag(R.id.player_view_sidecar_generation_tag) as? String
    if (sidecarKey != null && (sidecarKey.contains(".ass", ignoreCase = true) || sidecarKey.contains(".ssa", ignoreCase = true))) {
        return true
    }
    return false
}

private fun PlayerView.applySubtitleStyleIfNeeded(
    subtitleStyle: SubtitleStyleSettings,
    force: Boolean = false
) {
    val isAss = isAssOrSsaSubtitleSelected()
    val config = SubtitleAppliedConfig(subtitleStyle, isAss)
    if (!force && getTag(R.id.player_view_subtitle_style_tag) == config) {
        return
    }
    val subView = subtitleView
    if (subView == null) {
        // SubtitleView not yet available (no track selected yet). Don't set the
        // tag so that when subtitles become active the style is re-applied.
        return
    }
    setTag(R.id.player_view_subtitle_style_tag, config)
    subView.apply {
        val baseFontSize = 24f
        val scaledFontSize = baseFontSize * (subtitleStyle.size / 100f)
        setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, scaledFontSize)
        setApplyEmbeddedFontSizes(false)

        // RCTV Subtitle Styling: font, edge, each line's box and the box behind all the lines.
        val typeface = subtitleTypeface(subtitleStyle.font, subtitleStyle.bold)
        val edgeType = subtitleStyle.edge.captionEdgeType()

        setStyle(
            androidx.media3.ui.CaptionStyleCompat(
                subtitleStyle.textColor,
                subtitleStyle.backgroundColor,
                subtitleStyle.windowColor,
                edgeType,
                subtitleStyle.outlineColor,
                typeface
            )
        )

        // RCTV: every subtitle in the same style (the black box behind each line), whatever its
        // file or source asks for (colors, fonts, boxes of its own); where lines go is kept.
        setApplyEmbeddedStyles(false)

        val bottomPaddingFraction =
            (0.06f + (subtitleStyle.verticalOffset / 250f)).coerceIn(0f, 0.4f)
        setBottomPaddingFraction(bottomPaddingFraction)

        post {
            val extraPadding = (height * (subtitleStyle.verticalOffset / 400f)).toInt().coerceAtLeast(0)
            setPadding(paddingLeft, paddingTop, paddingRight, extraPadding)
        }
    }
}

private fun PlayerView.syncLibassOverlay(
    player: ExoPlayer,
    enabled: Boolean,
    renderType: LibassRenderType
) {
    val containerId = if (renderType == LibassRenderType.OVERLAY_OPEN_GL) {
        R.id.libass_overlay_container_gl
    } else {
        R.id.libass_overlay_container
    }
    val overlayContainer = findViewById<android.widget.FrameLayout>(containerId) ?: return
    val needsOverlay = enabled && renderType.usesOverlaySubtitleView()
    val boundPlayer = getTag(R.id.libass_overlay_bound_player) as? ExoPlayer
    val hasOverlayChild = overlayContainer.hasAssOverlayChild()

    if (!needsOverlay) {
        if (hasOverlayChild) {
            overlayContainer.removeAssOverlayChildren()
        }
        if (boundPlayer != null) {
            setTag(R.id.libass_overlay_bound_player, null)
        }
        return
    }

    val assHandler = player.getAssHandlerCompat() ?: return
    if (boundPlayer === player && hasOverlayChild) {
        return
    }

    overlayContainer.removeAssOverlayChildren()
    val assSubtitleView = AssSubtitleView(overlayContainer.context, assHandler)
    overlayContainer.addView(
        assSubtitleView,
        android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )
    )
    setTag(R.id.libass_overlay_bound_player, player)
}

private fun LibassRenderType.usesOverlaySubtitleView(): Boolean {
    return this == LibassRenderType.OVERLAY_CANVAS || this == LibassRenderType.OVERLAY_OPEN_GL
}

private fun android.widget.FrameLayout.hasAssOverlayChild(): Boolean {
    for (index in 0 until childCount) {
        if (getChildAt(index) is AssSubtitleView) {
            return true
        }
    }
    return false
}

private fun android.widget.FrameLayout.removeAssOverlayChildren() {
    for (index in childCount - 1 downTo 0) {
        if (getChildAt(index) is AssSubtitleView) {
            removeViewAt(index)
        }
    }
}

/**
 * Remove ASS overlay views when hiding so the libass render thread stops.
 * [syncLibassOverlay] re-creates them on the next Compose update cycle.
 */
private fun PlayerView.setAssOverlayVisibility(visibility: Int) {
    if (visibility == android.view.View.GONE) {
        for (containerId in intArrayOf(R.id.libass_overlay_container, R.id.libass_overlay_container_gl)) {
            val container = findViewById<android.widget.FrameLayout>(containerId) ?: continue
            container.removeAssOverlayChildren()
        }
        setTag(R.id.libass_overlay_bound_player, null)
    }
}

@Composable
private fun PlayerControlsOverlay(
    uiState: PlayerUiState,
    viewModel: PlayerViewModel,
    playPauseFocusRequester: FocusRequester,
    progressBarFocusRequester: FocusRequester,
    streamInfoFocusRequester: FocusRequester,
    progressBarUpFocusRequester: FocusRequester? = null,
    onPlayPause: () -> Unit,
    onPlayNextEpisode: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onShowEpisodesPanel: () -> Unit,
    onShowSourcesPanel: () -> Unit,
    onShowAudioDialog: () -> Unit,
    onShowSubtitleDialog: () -> Unit,
    onShowSpeedDialog: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onSwitchPlayerEngine: () -> Unit,
    onReportPlaybackIssue: () -> Unit,
    onToggleMoreActions: () -> Unit,
    onOpenInExternalPlayer: () -> Unit,
    onShowStreamInfo: () -> Unit,
    onResetHideTimer: () -> Unit,
    onHideControls: () -> Unit,
    onBack: () -> Unit,
    reportCodeVisible: Boolean,
    skipButtonVisible: Boolean = false
) {
    val customPlayPainter = rememberRawSvgPainter(R.raw.ic_player_play)
    val customPausePainter = rememberRawSvgPainter(R.raw.ic_player_pause)
    val customSubtitlePainter = rememberRawSvgPainter(R.raw.ic_player_subtitles)
    val customAudioPainter = rememberRawSvgPainter(R.raw.ic_player_audio_filled)
    val customSourcePainter = rememberRawSvgPainter(R.raw.ic_player_source)
    val customAspectPainter = rememberRawSvgPainter(R.raw.ic_player_aspect_ratio)
    val customEpisodesPainter = rememberRawSvgPainter(R.raw.ic_player_episodes)
    val playbackTimeline by viewModel.playbackTimeline.collectAsState()
    val isLivePlayback = playbackTimeline.isLive
    val progressUpTarget = if (isLivePlayback) {
        progressBarUpFocusRequester ?: playPauseFocusRequester
    } else {
        progressBarFocusRequester
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Top gradient
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.7f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Bottom gradient (RCTV: a soft black from the middle down, so the time reads on any scene)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .align(Alignment.BottomCenter)
                .background(PlayerBottomShade)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = NuvioTheme.spacing.xxl, vertical = NuvioTheme.spacing.xl)
        ) {
            val skipIntroVisible = uiState.activeSkipInterval != null

            AnimatedVisibility(
                visible = !skipIntroVisible,
                enter = fadeIn(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
                exit = fadeOut(animationSpec = tween(NuvioMotion.tokens.durations.fast))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val displayName = if (uiState.currentSeason != null && uiState.currentEpisode != null) {
                        uiState.contentName ?: uiState.title
                    } else {
                        uiState.title
                    }

                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (uiState.currentSeason != null && uiState.currentEpisode != null) {
                        val seasonEpisodeCode = stringResource(
                            R.string.season_episode_format,
                            uiState.currentSeason,
                            uiState.currentEpisode
                        )
                        val appContext = LocalContext.current
                        val localizedEpisodeTitle = uiState.currentEpisodeTitle
                            ?.takeIf { it.isNotBlank() }
                            ?.localizeEpisodeTitle(appContext)
                        val episodeInfo = if (localizedEpisodeTitle != null) {
                            "$seasonEpisodeCode • $localizedEpisodeTitle"
                        } else {
                            seasonEpisodeCode
                        }
                        Text(
                            text = episodeInfo,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val hasYear = !uiState.releaseYear.isNullOrBlank()
                    // RCTV: never "via" the stream's source.
                    val showVia = false
                    val yearText = uiState.releaseYear.orEmpty()

                    if (hasYear || showVia) {
                        Column {
                            if (hasYear) {
                                Text(
                                    text = yearText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }

                            AnimatedVisibility(
                                visible = showVia,
                                enter = fadeIn(animationSpec = tween(durationMillis = 220)),
                                exit = fadeOut(animationSpec = tween(durationMillis = NuvioMotion.tokens.durations.fast))
                            ) {
                                Text(
                                    text = stringResource(R.string.player_via, (uiState.currentStreamName ?: "").replace("\n", " · ")),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))

            if (!isLivePlayback) {
                // Progress bar — always LTR regardless of locale
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    PlayerControlsProgressBarHost(
                        viewModel = viewModel,
                        focusRequester = progressBarFocusRequester,
                        upFocusRequester = progressBarUpFocusRequester,
                        downFocusRequester = playPauseFocusRequester,
                        onUpKey = onHideControls,
                        onFocused = onResetHideTimer
                    )
                }

                Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))
            } else {
                Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))
            }

            // Control buttons row — always LTR regardless of locale
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hasEpisodeContext = uiState.currentSeason != null && uiState.currentEpisode != null
                    val hasSubtitleControl = uiState.subtitleTracks.isNotEmpty() || uiState.addonSubtitles.isNotEmpty()
                    val hasAudioControl = uiState.audioTracks.isNotEmpty()
                    val showNextEpisodeButton = uiState.nextEpisode?.hasAired == true &&
                        (uiState.postPlayMode as? PostPlayMode.AutoPlay)?.let {
                            !it.searching && it.countdownSec == null
                        } != false

                    ControlButton(
                        icon = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        iconPainter = if (uiState.isPlaying) customPausePainter else customPlayPainter,
                        contentDescription = if (uiState.isPlaying) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                        onClick = onPlayPause,
                        focusRequester = playPauseFocusRequester,
                        upFocusRequester = progressUpTarget,
                        onDownKey = onHideControls,
                        onFocused = onResetHideTimer
                    )

                    if (showNextEpisodeButton) {
                        ControlButton(
                            icon = Icons.Default.SkipNext,
                            contentDescription = stringResource(R.string.next_episode_label),
                            onClick = onPlayNextEpisode,
                            upFocusRequester = progressUpTarget,
                            onDownKey = onHideControls,
                            onFocused = onResetHideTimer
                        )
                    }

                    if (hasSubtitleControl) {
                        ControlButton(
                            icon = Icons.Default.ClosedCaption,
                            iconPainter = customSubtitlePainter,
                            contentDescription = stringResource(R.string.cd_subtitles),
                            onClick = onShowSubtitleDialog,
                            upFocusRequester = progressUpTarget,
                            onDownKey = onHideControls,
                            onFocused = onResetHideTimer
                        )
                    }

                    if (hasAudioControl) {
                        ControlButton(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            iconPainter = customAudioPainter,
                            contentDescription = stringResource(R.string.cd_audio_tracks),
                            onClick = onShowAudioDialog,
                            upFocusRequester = progressUpTarget,
                            onDownKey = onHideControls,
                            onFocused = onResetHideTimer
                        )
                    }

                    ControlButton(
                        icon = Icons.Default.SwapHoriz,
                        iconPainter = customSourcePainter,
                        contentDescription = stringResource(R.string.cd_sources),
                        onClick = onShowSourcesPanel,
                        upFocusRequester = progressUpTarget,
                        onDownKey = onHideControls,
                        onFocused = onResetHideTimer
                    )

                    ControlButton(
                        icon = Icons.Default.SwapHoriz,
                        contentDescription = stringResource(R.string.cd_switch_player_engine),
                        onClick = onSwitchPlayerEngine,
                        upFocusRequester = progressUpTarget,
                        onDownKey = onHideControls,
                        onFocused = onResetHideTimer
                    )

                    if (hasEpisodeContext) {
                        ControlButton(
                            icon = Icons.AutoMirrored.Filled.List,
                            iconPainter = customEpisodesPainter,
                            contentDescription = stringResource(R.string.cd_episodes),
                            onClick = onShowEpisodesPanel,
                            upFocusRequester = progressUpTarget,
                            onDownKey = onHideControls,
                            onFocused = onResetHideTimer
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.showMoreDialog,
                        enter = slideInHorizontally(
                            animationSpec = tween(NuvioMotion.tokens.durations.fast),
                            initialOffsetX = { it / 2 }
                        ) + fadeIn(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
                        exit = slideOutHorizontally(
                            animationSpec = tween(160),
                            targetOffsetX = { it / 2 }
                        ) + fadeOut(animationSpec = tween(160))
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlButton(
                                icon = Icons.Default.Speed,
                                contentDescription = stringResource(R.string.cd_playback_speed),
                                onClick = {
                                    onShowSpeedDialog()
                                },
                                upFocusRequester = progressUpTarget,
                                onDownKey = onHideControls,
                                onFocused = onResetHideTimer
                            )
                            ControlButton(
                                icon = Icons.Default.AspectRatio,
                                iconPainter = customAspectPainter,
                                contentDescription = stringResource(R.string.cd_aspect_ratio),
                                onClick = {
                                    onToggleAspectRatio()
                                },
                                upFocusRequester = progressUpTarget,
                                onDownKey = onHideControls,
                                onFocused = onResetHideTimer
                            )
                            ControlButton(
                                icon = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = stringResource(R.string.cd_open_external_player),
                                onClick = {
                                    onOpenInExternalPlayer()
                                },
                                upFocusRequester = progressUpTarget,
                                onDownKey = onHideControls,
                                onFocused = onResetHideTimer
                            )
                            ControlButton(
                                icon = Icons.Default.Info,
                                contentDescription = stringResource(R.string.cd_stream_info),
                                onClick = {
                                    onShowStreamInfo()
                                },
                                focusRequester = streamInfoFocusRequester,
                                upFocusRequester = progressUpTarget,
                                onDownKey = onHideControls,
                                onFocused = onResetHideTimer
                            )
                            if (uiState.playbackIssueReportsEnabled) {
                                ReportControlButton(
                                    reportId = uiState.playbackIssueReportId,
                                    showReportId = reportCodeVisible,
                                    onClick = onReportPlaybackIssue,
                                    enabled = uiState.playbackIssueReportStatus != PlaybackIssueReportStatus.Sending &&
                                        uiState.playbackIssueReportStatus != PlaybackIssueReportStatus.Sent,
                                    upFocusRequester = progressUpTarget,
                                    onDownKey = onHideControls,
                                    onFocused = onResetHideTimer
                                )
                            }
                        }
                    }

                    ControlButton(
                        icon = if (uiState.showMoreDialog) {
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft
                        } else {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        },
                        contentDescription = if (uiState.showMoreDialog) stringResource(R.string.cd_close_more_actions) else stringResource(R.string.cd_more_actions),
                        onClick = onToggleMoreActions,
                        upFocusRequester = progressUpTarget,
                        onDownKey = onHideControls,
                        onFocused = onResetHideTimer
                    )
                }

                // Right side - Time display only
                PlayerControlsTimeTextHost(viewModel = viewModel)
            }
            }
        }
    }
}

@Composable
internal fun PlayerControlsProgressBarHost(
    viewModel: PlayerViewModel,
    focusRequester: FocusRequester,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onUpKey: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    whiteStyle: Boolean = false
) {
    val playbackTimeline by viewModel.playbackTimeline.collectAsState()
    val seekPreview by viewModel.seekPreview.collectAsState()

    ProgressBar(
        whiteStyle = whiteStyle,
        currentPosition = playbackTimeline.currentPosition,
        duration = playbackTimeline.duration,
        onSeekPreview = { delta ->
            viewModel.onEvent(PlayerEvent.OnPreviewSeekBy(delta))
        },
        onSeekCommit = {
            // RCTV: letting go keeps the preview; it plays after a short pause (or OK).
            viewModel.onEvent(PlayerEvent.OnPreviewSeekReleased)
        },
        preview = seekPreview,
        onSeekConfirm = {
            viewModel.onEvent(PlayerEvent.OnCommitPreviewSeek)
        },
        focusRequester = focusRequester,
        upFocusRequester = upFocusRequester,
        downFocusRequester = downFocusRequester,
        onUpKey = onUpKey,
        onFocused = onFocused,
        bufferedPosition = playbackTimeline.bufferedPosition
    )
}

@Composable
internal fun PlayerControlsTimeTextHost(viewModel: PlayerViewModel, color: Color = Color.White.copy(alpha = 0.9f)) {
    val playbackTimeline by viewModel.playbackTimeline.collectAsState()
    val timeText = if (playbackTimeline.isLive) {
        stringResource(R.string.player_live_watched, formatTime(playbackTimeline.watchedDurationMs))
    } else {
        "${formatTime(playbackTimeline.currentPosition)} / ${formatTime(playbackTimeline.duration)}"
    }

    Text(
        text = timeText,
        // RCTV: a soft shadow, so the minutes and seconds read on a bright scene too.
        style = MaterialTheme.typography.bodyMedium.copy(
            shadow = androidx.compose.ui.graphics.Shadow(
                color = Color.Black.copy(alpha = 0.7f),
                offset = androidx.compose.ui.geometry.Offset(0f, 1f),
                blurRadius = 6f
            )
        ),
        color = color
    )
}

/**
 * RCTV: the shade under the player's controls, like Netflix's: nothing at its top, then a black
 * that's plain to see where the timeline and the time are, darkest at the very bottom (the
 * buttons), so they read on the brightest scene.
 */
internal val PlayerBottomShade: Brush = Brush.verticalGradient(
    0f to Color.Transparent,
    0.25f to Color.Black.copy(alpha = 0.35f),
    0.55f to Color.Black.copy(alpha = 0.68f),
    1f to Color.Black.copy(alpha = 0.88f)
)

@Composable
private fun ReportControlButton(
    reportId: String?,
    showReportId: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    upFocusRequester: FocusRequester,
    onDownKey: () -> Unit,
    onFocused: () -> Unit
) {
    Box(contentAlignment = Alignment.Center) {
        ControlButton(
            icon = Icons.Default.BugReport,
            contentDescription = stringResource(R.string.player_report_issue),
            onClick = onClick,
            enabled = enabled,
            upFocusRequester = upFocusRequester,
            onDownKey = onDownKey,
            onFocused = onFocused
        )
        AnimatedVisibility(
            visible = showReportId && !reportId.isNullOrBlank(),
            enter = fadeIn(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
            exit = fadeOut(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-30).dp)
        ) {
            Text(
                text = reportId.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
internal fun ControlButton(
    icon: ImageVector,
    iconPainter: Painter? = null,
    contentDescription: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    onDownKey: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    /** RCTV: OK held on the button (CC: sync the subtitles again). */
    onLongClick: (() -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    IconButton(
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        modifier = Modifier
            .size(NuvioTheme.spacing.xxxl)
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester)
                else Modifier
            )
            .then(
                if (upFocusRequester != null) {
                    Modifier.focusProperties { up = upFocusRequester }
                } else {
                    Modifier
                }
            )
            .onPreviewKeyEvent { keyEvent ->
                if (
                    upFocusRequester != null &&
                    keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP
                ) {
                    try {
                        upFocusRequester.requestFocus()
                    } catch (_: Exception) {}
                    true
                } else if (
                    onDownKey != null &&
                    keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                ) {
                    onDownKey.invoke()
                    true
                } else {
                    false
                }
            }
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            },
        colors = IconButtonDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White,
            contentColor = Color.White,
            focusedContentColor = Color.Black
        ),
        shape = IconButtonDefaults.shape(shape = CircleShape)
    ) {
        if (iconPainter != null) {
            Icon(
                painter = iconPainter,
                contentDescription = contentDescription,
                modifier = Modifier.size(NuvioTheme.spacing.xl)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * The timeline, and over it (RCTV, as YouTube TV) the seek preview window while the remote moves
 * it. The window takes no room: the timeline itself is drawn exactly as before.
 */
@Composable
private fun ProgressBar(
    currentPosition: Long,
    duration: Long,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: () -> Unit,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onUpKey: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    bufferedPosition: Long = 0L,
    whiteStyle: Boolean = false,
    /** RCTV: the seek preview (null: the timeline isn't being moved). */
    preview: SeekPreviewUi? = null,
    /** RCTV: OK while the timeline is moved plays that position now. */
    onSeekConfirm: (() -> Unit)? = null
) {
    Box(modifier = Modifier.fillMaxWidth().zIndex(1f)) {
        ProgressBarTrack(
            currentPosition = currentPosition,
            duration = duration,
            onSeekPreview = onSeekPreview,
            onSeekCommit = onSeekCommit,
            focusRequester = focusRequester,
            upFocusRequester = upFocusRequester,
            downFocusRequester = downFocusRequester,
            onUpKey = onUpKey,
            onFocused = onFocused,
            bufferedPosition = bufferedPosition,
            whiteStyle = whiteStyle,
            onSeekConfirm = onSeekConfirm?.takeIf { preview != null }
        )
        if (preview != null && duration > 0L) {
            SeekPreviewWindow(
                preview = preview,
                fraction = (preview.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
private fun ProgressBarTrack(
    currentPosition: Long,
    duration: Long,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: () -> Unit,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onUpKey: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    onSeekConfirm: (() -> Unit)? = null,
    /** Position (ms) up to which content is buffered. Pass 0 to skip the overlay. */
    bufferedPosition: Long = 0L,
    /**
     * RCTV (movie controls): what's been watched in white, the rest in see-through white, a white
     * dot where it plays; no buffered overlay.
     */
    whiteStyle: Boolean = false
) {
    val accentBrush = NuvioTheme.palette.accentBrush()
    val progress = if (duration > 0) {
        (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val bufferedProgress = if (duration > 0 && bufferedPosition > currentPosition) {
        (bufferedPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(100),
        label = "progress"
    )
    val animatedBufferedProgress by animateFloatAsState(
        targetValue = bufferedProgress,
        animationSpec = tween(200),
        label = "bufferedProgress"
    )
    var isFocused by remember { mutableStateOf(false) }

    val interaction = Modifier
            .fillMaxWidth()
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester)
                else Modifier
            )
            .then(
                if (upFocusRequester != null || downFocusRequester != null) {
                    Modifier.focusProperties {
                        upFocusRequester?.let { up = it }
                        downFocusRequester?.let { down = it }
                    }
                } else {
                    Modifier
                }
            )
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onSeekCommit()
                            return@onPreviewKeyEvent true
                        }
                    }
                    return@onPreviewKeyEvent false
                }

                // testing additional key handling for DPAD_LEFT and DPAD_RIGHT to allow seek in focus (check)
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            // RCTV (seek preview): OK plays the previewed position now.
                            if (onSeekConfirm != null) {
                                onSeekConfirm()
                                true
                            } else {
                                false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (downFocusRequester != null) {
                                try {
                                    downFocusRequester.requestFocus()
                                } catch (_: Exception) {
                                }
                                true
                            } else {
                                false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (upFocusRequester != null) {
                                try {
                                    upFocusRequester.requestFocus()
                                } catch (_: Exception) {
                                }
                                true
                            } else if (onUpKey != null) {
                                onUpKey.invoke()
                                true
                            } else {
                                false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            onSeekPreview(
                                PlayerScrubRates.deltaMsForKeyRepeat(
                                    repeatCount = keyEvent.nativeKeyEvent.repeatCount,
                                    forward = false
                                )
                            )
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onSeekPreview(
                                PlayerScrubRates.deltaMsForKeyRepeat(
                                    repeatCount = keyEvent.nativeKeyEvent.repeatCount,
                                    forward = true
                                )
                            )
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }

    if (whiteStyle) {
        val trackHeight = if (isFocused) 6.dp else 4.dp
        val thumbSize = if (isFocused) 18.dp else 14.dp
        BoxWithConstraints(
            modifier = interaction.height(18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val trackWidth = maxWidth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.45f))
            )
            Box(
                modifier = Modifier
                    .width(trackWidth * animatedProgress)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White)
            )
            val maxThumbX = (trackWidth - thumbSize).coerceAtLeast(0.dp)
            Box(
                modifier = Modifier
                    .offset(x = (trackWidth * animatedProgress - thumbSize / 2).coerceIn(0.dp, maxThumbX))
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = interaction
            .height(if (isFocused) NuvioTheme.spacing.md else NuvioTheme.spacing.sm)
            .clip(RoundedCornerShape(3.dp))
            .background(
                if (isFocused) Color.White.copy(alpha = 0.45f)
                else Color.White.copy(alpha = 0.3f)
            )
    ) {
        val trackWidth = maxWidth

        // Buffered-ahead overlay: the theme accent, faded so it reads under the played
        // fill and on light themes.
        if (animatedBufferedProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(trackWidth * animatedBufferedProgress)
                    .clip(RoundedCornerShape(3.dp))
                    .background(NuvioTheme.colors.Secondary.copy(alpha = 0.35f))
            )
        }
        // Played fill.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(trackWidth * animatedProgress)
                .clip(RoundedCornerShape(3.dp))
                .background(accentBrush)
        )
    }
}

@Composable
private fun SeekOverlay(
    currentPosition: Long,
    duration: Long,
    bufferedPosition: Long = 0L,
    preview: SeekPreviewUi? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.xxl, vertical = NuvioTheme.spacing.xl)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            ProgressBar(
                currentPosition = currentPosition,
                duration = duration,
                onSeekPreview = {},
                onSeekCommit = {},
                bufferedPosition = bufferedPosition,
                preview = preview
            )

            Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatTime(currentPosition)} / ${formatTime(duration)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun SeekOverlayHost(viewModel: PlayerViewModel) {
    val playbackTimeline by viewModel.playbackTimeline.collectAsState()
    val seekPreview by viewModel.seekPreview.collectAsState()

    SeekOverlay(
        currentPosition = playbackTimeline.currentPosition,
        duration = playbackTimeline.duration,
        bufferedPosition = playbackTimeline.bufferedPosition,
        preview = seekPreview
    )
}

@Composable
private fun PlayerClockOverlay(
    currentPosition: Long,
    duration: Long,
    playbackSpeed: Float,
    isLive: Boolean = false
) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    val timeFormatter = remember(context) { DateFormat.getTimeFormat(context) }

    LaunchedEffect(Unit) {
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            val delayMs = (1_000L - (current % 1_000L)).coerceAtLeast(250L)
            delay(delayMs)
        }
    }

    val effectiveSpeed = playbackSpeed.takeIf { it > 0f } ?: 1f
    val remainingMediaMs = (duration - currentPosition).coerceAtLeast(0L)
    val remainingMs = kotlin.math.ceil(remainingMediaMs.toDouble() / effectiveSpeed.toDouble()).toLong()
    val endTimeText = if (duration > 0L) {
        timeFormatter.format(Date(nowMs + remainingMs))
    } else {
        "--:--"
    }

    Column(
        modifier = Modifier
            .padding(horizontal = NuvioTheme.spacing.xxs, vertical = NuvioTheme.spacing.xxs),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = timeFormatter.format(Date(nowMs)),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White.copy(alpha = 0.96f)
        )
        if (!isLive) {
            Text(
                text = stringResource(R.string.player_ends_at, endTimeText),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun PlayerClockOverlayHost(viewModel: PlayerViewModel, playbackSpeed: Float) {
    val playbackTimeline by viewModel.playbackTimeline.collectAsState()

    PlayerClockOverlay(
        currentPosition = playbackTimeline.currentPosition,
        duration = playbackTimeline.duration,
        playbackSpeed = playbackSpeed,
        isLive = playbackTimeline.isLive
    )
}

@Composable
private fun SubtitleTimingDialogHost(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    selectedAddonSubtitle: Subtitle?,
    cues: List<SubtitleSyncCue>,
    capturedVideoMs: Long?,
    statusMessage: String?,
    errorMessage: String?,
    isLoadingCues: Boolean,
    onCaptureNow: () -> Unit,
    onCueSelected: (SubtitleSyncCue) -> Unit
) {
    val playbackTimeline by viewModel.playbackTimeline.collectAsState()

    SubtitleTimingDialog(
        modifier = modifier,
        currentPositionMs = playbackTimeline.currentPosition,
        selectedAddonSubtitle = selectedAddonSubtitle,
        cues = cues,
        capturedVideoMs = capturedVideoMs,
        statusMessage = statusMessage,
        errorMessage = errorMessage,
        isLoadingCues = isLoadingCues,
        onCaptureNow = onCaptureNow,
        onCueSelected = onCueSelected
    )
}

@Composable
private fun AspectRatioIndicator(text: String) {
    val customAspectPainter = rememberRawSvgPainter(R.raw.ic_player_aspect_ratio)

    // Floating pill indicator for aspect ratio changes
    Row(
        modifier = Modifier
            .background(
                color = Color.Black.copy(alpha = 0.85f),
                shape = RoundedCornerShape(NuvioTheme.spacing.xl)
            )
            .padding(horizontal = 20.dp, vertical = NuvioTheme.spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Icon background circle
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = Color(0xFF3B3B3B),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = customAspectPainter,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(NuvioTheme.spacing.md))

        // Text
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White
        )
    }
}

@Composable
private fun StreamSourceIndicator(text: String) {
    Row(
        modifier = Modifier
            .background(
                color = Color.Black.copy(alpha = 0.82f),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 14.dp, vertical = NuvioTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlayerEngineSwitchIndicator(
    title: String,
    message: String
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.86f))
            .padding(horizontal = 22.dp, vertical = NuvioTheme.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.92f),
            textAlign = TextAlign.Center
        )
    }
}

private enum class SubtitleDelayFocusTarget {
    SLIDER,
    RESET,
    SYNC_LINE
}

@Composable
private fun SubtitleDelayOverlay(
    subtitleDelayMs: Int,
    isResetButtonFocused: Boolean,
    isSyncLineButtonFocused: Boolean,
    isSliderFocused: Boolean,
    onResetDelay: () -> Unit,
    onOpenSyncByLine: () -> Unit,
    resetFocusRequester: FocusRequester,
    syncLineFocusRequester: FocusRequester,
    onResetFocused: () -> Unit = {},
    onSyncLineFocused: () -> Unit = {}
) {
    val fraction = ((subtitleDelayMs - SUBTITLE_DELAY_MIN_MS).toFloat() /
        (SUBTITLE_DELAY_MAX_MS - SUBTITLE_DELAY_MIN_MS).toFloat()).coerceIn(0f, 1f)
    val sliderAccent = if (isSliderFocused) Color(0xFF4AA3FF) else Color.White

    Column(
        modifier = Modifier
            .fillMaxWidth(0.6f)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xCC0F0F0F))
            .padding(horizontal = 26.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.player_subtitle_delay),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = formatSubtitleDelay(subtitleDelayMs),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White.copy(alpha = 0.95f)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(NuvioTheme.spacing.xl)
        ) {
            val thumbWidth = 22.dp
            val thumbOffset = (maxWidth - thumbWidth) * fraction

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(NuvioTheme.spacing.xs)
                    .clip(RoundedCornerShape(NuvioTheme.radii.xxs))
                    .align(AbsoluteAlignment.CenterLeft)
                    .background(Color.White.copy(alpha = 0.15f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(5) { index ->
                    val tickHeight = if (index == 2) 13.dp else 9.dp
                    Box(
                        modifier = Modifier
                            .width(NuvioTheme.spacing.hairline)
                            .height(tickHeight)
                            .background(sliderAccent.copy(alpha = if (isSliderFocused) 0.52f else 0.22f))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .absoluteOffset(x = thumbOffset)
                    .align(AbsoluteAlignment.CenterLeft)
                    .width(thumbWidth)
                    .height(NuvioTheme.spacing.sm)
                    .clip(RoundedCornerShape(NuvioTheme.radii.sm))
                    .background(sliderAccent.copy(alpha = 0.95f))
            )
        }

        Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Card(
                onClick = onResetDelay,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(resetFocusRequester)
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            onResetFocused()
                        }
                    },
                colors = CardDefaults.colors(
                    containerColor = if (isResetButtonFocused) {
                        Color.White.copy(alpha = 0.22f)
                    } else {
                        Color.White.copy(alpha = 0.11f)
                    },
                    focusedContainerColor = Color.White.copy(alpha = 0.22f)
                ),
                shape = CardDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.subtitle_delay_reset),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            Card(
                onClick = onOpenSyncByLine,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(syncLineFocusRequester)
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            onSyncLineFocused()
                        }
                    },
                colors = CardDefaults.colors(
                    containerColor = if (isSyncLineButtonFocused) {
                        Color.White.copy(alpha = 0.22f)
                    } else {
                        Color.White.copy(alpha = 0.11f)
                    },
                    focusedContainerColor = Color.White.copy(alpha = 0.22f)
                ),
                shape = CardDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.player_sync_line),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberRawSvgPainter(@RawRes iconRes: Int): Painter {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val sizePx = with(density) { NuvioTheme.spacing.xl.roundToPx() }
    val request = remember(iconRes, context, sizePx) {
        ImageRequest.Builder(context)
            .data(iconRes)
            .size(sizePx)
            .build()
    }
    return rememberAsyncImagePainter(model = request)
}

@Composable
private fun LoadingIssueReportAction(
    elapsedMs: Long,
    reportStatus: PlaybackIssueReportStatus,
    reportId: String?,
    reportError: String?,
    onReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(NuvioTheme.radii.lg))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = NuvioTheme.spacing.lg, vertical = NuvioTheme.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        val reportMessage = when (reportStatus) {
            PlaybackIssueReportStatus.Sent -> stringResource(R.string.player_report_issue_sent, reportId.orEmpty())
            PlaybackIssueReportStatus.Failed -> reportError ?: stringResource(R.string.player_report_issue_failed)
            PlaybackIssueReportStatus.Sending -> stringResource(R.string.player_report_issue_sending)
            PlaybackIssueReportStatus.Idle -> {
                val elapsedSeconds = (elapsedMs / 1000L).coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                context.resources.getQuantityString(
                    R.plurals.player_report_loading_issue_prompt,
                    elapsedSeconds,
                    elapsedSeconds
                )
            }
        }
        Text(
            text = reportMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.86f),
            textAlign = TextAlign.Center
        )
        DialogButton(
            text = when (reportStatus) {
                PlaybackIssueReportStatus.Sending -> stringResource(R.string.player_report_issue_sending_button)
                PlaybackIssueReportStatus.Sent -> stringResource(R.string.player_report_issue_sent_button)
                else -> stringResource(R.string.player_report_loading_issue)
            },
            onClick = onReport,
            isPrimary = false,
            enabled = reportStatus != PlaybackIssueReportStatus.Sending &&
                reportStatus != PlaybackIssueReportStatus.Sent,
            modifier = Modifier.focusRequester(focusRequester)
        )
    }
}

@Composable
private fun ErrorOverlay(
    message: String,
    showSwitchToMpvAction: Boolean = false,
    onSwitchToMpv: (() -> Unit)? = null,
    showReportAction: Boolean,
    reportStatus: PlaybackIssueReportStatus,
    reportId: String?,
    reportError: String?,
    onReport: () -> Unit,
    onBack: () -> Unit
) {
    val exitFocusRequester = remember { FocusRequester() }
    val reportFocusRequester = remember { FocusRequester() }
    val mpvFocusRequester = remember { FocusRequester() }
    val onSwitchMpvAction = onSwitchToMpv.takeIf { showSwitchToMpvAction }
    val targetFocusRequester = if (onSwitchMpvAction != null) mpvFocusRequester else exitFocusRequester

    var targetButtonPlaced by remember(onSwitchMpvAction != null) { mutableStateOf(false) }
    var mpvFocused by remember(onSwitchMpvAction != null) { mutableStateOf(false) }
    var reportFocused by remember(onSwitchMpvAction != null) { mutableStateOf(false) }
    var exitFocused by remember(onSwitchMpvAction != null) { mutableStateOf(false) }
    val hasOverlayFocus = mpvFocused || reportFocused || exitFocused

    LaunchedEffect(targetButtonPlaced, onSwitchMpvAction != null) {
        if (!targetButtonPlaced) return@LaunchedEffect
        val focused = targetFocusRequester.requestFocusAfterFrames(frames = 0)
        if (!focused) {
            targetFocusRequester.requestFocusAfterFrames(frames = 2)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.9f))
            .zIndex(3f)
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val isDirection = when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT -> true
                    else -> false
                }
                if (!isDirection || hasOverlayFocus) return@onPreviewKeyEvent false
                runCatching { targetFocusRequester.requestFocus() }.isSuccess
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg)
        ) {
            Text(
                text = stringResource(R.string.player_error_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )

            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = NuvioTheme.spacing.xxl)
            )

            Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))

            val reportMessage = when (reportStatus) {
                PlaybackIssueReportStatus.Idle -> null
                PlaybackIssueReportStatus.Sending -> stringResource(R.string.player_report_issue_sending)
                PlaybackIssueReportStatus.Sent -> stringResource(R.string.player_report_issue_sent, reportId.orEmpty())
                PlaybackIssueReportStatus.Failed -> reportError ?: stringResource(R.string.player_report_issue_failed)
            }
            if (showReportAction && reportMessage != null) {
                Text(
                    text = reportMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (reportStatus) {
                        PlaybackIssueReportStatus.Sent -> NuvioTheme.colors.Secondary
                        PlaybackIssueReportStatus.Failed -> Color(0xFFFF8A80)
                        else -> Color.White.copy(alpha = 0.7f)
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = NuvioTheme.spacing.xxl)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSwitchMpvAction != null) {
                    PlayerOverlayButton(
                        text = stringResource(R.string.player_switch_to_mpv),
                        onClick = onSwitchMpvAction,
                        primary = true,
                        modifier = Modifier
                            .focusRequester(mpvFocusRequester)
                            .onPlaced { targetButtonPlaced = true }
                            .onFocusChanged { mpvFocused = it.isFocused }
                            .focusProperties {
                                right = if (showReportAction) reportFocusRequester else exitFocusRequester
                            }
                    )
                }
                if (showReportAction) {
                    PlayerOverlayButton(
                        text = when (reportStatus) {
                            PlaybackIssueReportStatus.Sending -> stringResource(R.string.player_report_issue_sending_button)
                            PlaybackIssueReportStatus.Sent -> stringResource(R.string.player_report_issue_sent_button)
                            else -> stringResource(R.string.player_report_issue)
                        },
                        onClick = onReport,
                        primary = false,
                        enabled = reportStatus != PlaybackIssueReportStatus.Sending &&
                            reportStatus != PlaybackIssueReportStatus.Sent,
                        modifier = Modifier
                            .focusRequester(reportFocusRequester)
                            .onFocusChanged { reportFocused = it.isFocused }
                            .focusProperties {
                                if (onSwitchMpvAction != null) left = mpvFocusRequester
                                right = exitFocusRequester
                            }
                    )
                }
                PlayerOverlayButton(
                    text = stringResource(R.string.player_go_back),
                    onClick = onBack,
                    primary = onSwitchMpvAction == null,
                    modifier = Modifier
                        .focusRequester(exitFocusRequester)
                        .onPlaced {
                            if (onSwitchMpvAction == null) targetButtonPlaced = true
                        }
                        .onFocusChanged { exitFocused = it.isFocused }
                        .focusProperties {
                            left = if (showReportAction) {
                                reportFocusRequester
                            } else if (onSwitchMpvAction != null) {
                                mpvFocusRequester
                            } else {
                                FocusRequester.Default
                            }
                        }
                )
            }
        }
    }
}

@Composable
internal fun PlayerOverlayButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(NuvioTheme.spacing.xxl)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = if (primary) Color.White else NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = if (primary) Color.White else NuvioTheme.colors.Secondary,
            contentColor = if (primary) Color.Black else NuvioTheme.colors.TextPrimary,
            focusedContentColor = if (primary) Color.Black else NuvioTheme.colors.OnSecondary
        ),
        shape = ButtonDefaults.shape(shape = shape),
        border = ButtonDefaults.border(
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = shape
            )
        ),
        contentPadding = PaddingValues(
            horizontal = NuvioTheme.spacing.lg,
            vertical = 14.dp
        ),
        scale = ButtonDefaults.scale()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpeedSelectionDialog(
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedIndex = remember(currentSpeed) {
        PLAYBACK_SPEEDS.indices.minByOrNull { index ->
            abs(PLAYBACK_SPEEDS[index] - currentSpeed)
        } ?: 0
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val speedFocusRequesters = remember {
        PLAYBACK_SPEEDS.map { FocusRequester() }
    }

    LaunchedEffect(selectedIndex) {
        runCatching { speedFocusRequesters[selectedIndex].requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(NuvioTheme.radii.xl))
                .background(NuvioTheme.colors.BackgroundElevated)
        ) {
            Column(
                modifier = Modifier.padding(NuvioTheme.spacing.xl)
            ) {
                Text(
                    text = stringResource(R.string.player_speed_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = NuvioTheme.colors.TextPrimary,
                    modifier = Modifier.padding(bottom = NuvioTheme.spacing.lg)
                )

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
                    contentPadding = PaddingValues(top = NuvioTheme.spacing.xs)
                ) {
                    itemsIndexed(PLAYBACK_SPEEDS) { index, speed ->
                        SpeedItem(
                            modifier = Modifier.focusRequester(speedFocusRequesters[index]),
                            speed = speed,
                            isSelected = speed == currentSpeed,
                            onClick = { onSpeedSelected(speed) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreActionsDialog(
    onPlaybackSpeed: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onOpenInExternalPlayer: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .width(360.dp)
                .clip(RoundedCornerShape(NuvioTheme.radii.xl))
                .background(NuvioTheme.colors.BackgroundElevated)
        ) {
            Column(
                modifier = Modifier.padding(NuvioTheme.spacing.xl),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_more_actions_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = NuvioTheme.colors.TextPrimary,
                    modifier = Modifier.padding(bottom = NuvioTheme.spacing.sm)
                )

                MoreActionItem(
                    text = stringResource(R.string.player_more_speed),
                    onClick = onPlaybackSpeed
                )
                MoreActionItem(
                    text = stringResource(R.string.player_more_aspect_ratio),
                    onClick = onToggleAspectRatio
                )
                MoreActionItem(
                    text = stringResource(R.string.player_more_open_external),
                    onClick = onOpenInExternalPlayer
                )
            }
        }
    }
}

@Composable
private fun MoreActionItem(
    text: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        colors = CardDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        shape = CardDefaults.shape(shape = RoundedCornerShape(10.dp))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = NuvioTheme.colors.TextPrimary,
            modifier = Modifier.padding(horizontal = NuvioTheme.spacing.lg, vertical = 14.dp)
        )
    }
}

@Composable
private fun SpeedItem(
    modifier: Modifier = Modifier,
    speed: Float,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        colors = CardDefaults.colors(
            containerColor = if (isSelected) NuvioTheme.colors.Secondary.copy(alpha = 0.2f) else NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        shape = CardDefaults.shape(shape = RoundedCornerShape(NuvioTheme.radii.sm))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(NuvioTheme.spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (speed == 1f) stringResource(R.string.player_speed_normal) else "${speed}x",
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) NuvioTheme.colors.Primary else NuvioTheme.colors.TextPrimary
            )

            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.cd_selected),
                    tint = NuvioTheme.colors.Secondary,
                    modifier = Modifier.size(NuvioTheme.spacing.xl)
                )
            }
        }
    }
}

@Composable
internal fun DialogButton(
    text: String,
    onClick: () -> Unit,
    isPrimary: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = if (isPrimary) NuvioTheme.colors.Secondary else NuvioTheme.colors.BackgroundCard,
            contentColor = if (isPrimary) NuvioTheme.colors.OnSecondary else NuvioTheme.colors.TextSecondary,
            focusedContainerColor = if (isPrimary) NuvioTheme.colors.SecondaryVariant else NuvioTheme.colors.FocusBackground,
            focusedContentColor = if (isPrimary) NuvioTheme.colors.OnSecondaryVariant else NuvioTheme.colors.Primary
        ),
        border = ButtonDefaults.border(
            focusedBorder = Border(
                border = if (isPrimary) {
                    BorderStroke(NuvioTheme.spacing.xxs, NuvioTheme.colors.SecondaryVariant)
                } else {
                    NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs)
                },
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            )
        ),
        shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md)),
        scale = ButtonDefaults.scale(focusedScale = 1f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatTime(millis: Long): String {
    if (millis <= 0) return "0:00"

    val hours = TimeUnit.MILLISECONDS.toHours(millis)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60

    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}

private fun formatSubtitleDelay(delayMs: Int): String {
    return String.format(Locale.US, "%+.3fs", delayMs / 1000f)
}

/**
 * Buffering indicator extracted into its own composable to isolate
 * recomposition scope. When [isBuffering] toggles, only this subtree
 * is recomposed — the rest of [PlayerScreen] is skipped by Compose.
 */
@Composable
private fun PlayerBufferingIndicator(
    isBuffering: Boolean,
    showLoadingOverlay: Boolean,
    isTorrentStream: Boolean,
    torrentBufferingMessage: String?,
    torrentBufferingProgress: Float
) {
    if (!isBuffering || showLoadingOverlay) return

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (isTorrentStream && torrentBufferingMessage != null) {
            // Torrent rebuffer: spinner + download stats + progress bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LoadingIndicator()
                Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
                Text(
                    text = torrentBufferingMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
                if (torrentBufferingProgress > 0f) {
                    Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
                    Box(
                        modifier = Modifier
                            .width(200.dp)
                            .height(3.dp)
                            .background(
                                color = Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(NuvioTheme.radii.xxs)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(torrentBufferingProgress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .background(
                                    color = Color.White.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(NuvioTheme.radii.xxs)
                                )
                        )
                    }
                }
            }
        } else {
            LoadingIndicator()
        }
    }
}

/** RCTV: how long OK is held (on a live channel) to go back to the channel watched before. */
private const val LIVE_OK_LONG_PRESS_MS = 600L

/** RCTV: a game's teams (found from Sports) stay over the player until the page under them faded out. */
private const val GAME_TEAMS_HANDOFF_MS = 350L

/** RCTV: a game's player closing sooner than this is noted (see GameLookupNotes.closedRightAway). */
private const val GAME_CLOSED_RIGHT_AWAY_MS = 5_000L

/** RCTV (game center): the video's share of the screen beside the panel, where it starts, the panel's share. */
private const val GAME_CENTER_VIDEO_WIDTH = 0.58f
private val GAME_CENTER_VIDEO_START = 40.dp
private const val GAME_CENTER_PANEL_WIDTH = 0.36f
private const val GAME_CENTER_TRANSITION_MS = 280
