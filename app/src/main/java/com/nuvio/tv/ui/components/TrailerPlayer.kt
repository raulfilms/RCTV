package com.nuvio.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import com.nuvio.tv.core.player.LocalTrailerPlayerPool
import com.nuvio.tv.core.player.TrailerPlayerPool
import com.nuvio.tv.data.trailer.YoutubeChunkedDataSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import android.view.LayoutInflater
import com.nuvio.tv.R
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun TrailerPlayer(
    trailerUrl: String?,
    trailerAudioUrl: String? = null,
    isPlaying: Boolean,
    isPaused: Boolean = false,
    onEnded: () -> Unit,
    onFirstFrameRendered: () -> Unit = {},
    muted: Boolean = false,
    seekRequestToken: Int = 0,
    seekDeltaMs: Long = 0L,
    onProgressChanged: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onRemoteKey: (keyCode: Int, action: Int, repeatCount: Int) -> Boolean = { _, _, _ -> false },
    cropToFill: Boolean = false,
    overscanZoom: Float = 1f,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn(animationSpec = tween(800)),
    exit: ExitTransition = fadeOut(animationSpec = tween(500)),
    trailerPlayerPool: TrailerPlayerPool? = null,
    /** No longer used (YouTube's official player): kept so the screens that pass it don't change. */
    youTubeAllowed: Boolean = false,
    /** No longer used: RCTV never opens the YouTube app. */
    openYouTubeWhenBlocked: Boolean = false,
    /**
     * RCTV: a YouTube video that can't be read here ([YOUTUBE_NOT_READABLE]): told instead of [onEnded]
     * when set (a recap then tries the next one).
     */
    onYouTubeError: ((code: Int) -> Unit)? = null,
    /**
     * RCTV (owner): the video fills the screen on its own (a game's recap): drawn straight to the
     * screen, as the movies' player, for smooth pictures (the in-page trailers keep their fades).
     */
    fullScreen: Boolean = false
) {
    // RCTV (owner, 16 Dec): a TV whose video chip can't draw a playing video inside a page
    // (Arleen's TCL closed the app): only a video that fills the screen plays there.
    if (!fullScreen && !com.nuvio.tv.core.device.DeviceClass.drawsVideoInPages()) return
    // RCTV (owner's choice): a YouTube video plays in the app's own player again, from the
    // addresses RCTV reads off YouTube: YouTube's official player gave sound and no picture on the
    // Mi Box. A video that can't be read here is told to [onYouTubeError] (else it just ends).
    val youTubeId = remember(trailerUrl) { com.nuvio.tv.data.trailer.YouTubeVideo.idOf(trailerUrl) }
    // RCTV: nothing plays behind "Creating Your Experience", nor while a channel, movie or episode
    // goes on playing behind the app (Now Playing): one sound and one decoder at a time.
    val playbackBehind by com.nuvio.tv.core.playback.PlaybackSession.nowPlaying.collectAsState()
    val playing = isPlaying && !LocalStartupCovering.current && playbackBehind == null
    if (youTubeId == null) {
        ExoTrailerPlayer(
            trailerUrl = trailerUrl, trailerAudioUrl = trailerAudioUrl, isPlaying = playing, isPaused = isPaused,
            onEnded = onEnded, onFirstFrameRendered = onFirstFrameRendered, muted = muted,
            seekRequestToken = seekRequestToken, seekDeltaMs = seekDeltaMs, onProgressChanged = onProgressChanged,
            onRemoteKey = onRemoteKey, cropToFill = cropToFill, overscanZoom = overscanZoom, modifier = modifier,
            enter = enter, exit = exit, trailerPlayerPool = trailerPlayerPool, fullScreen = fullScreen
        )
        return
    }
    val appContext = LocalContext.current.applicationContext
    val extractor = remember(appContext) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(appContext, TrailerYouTubeEntryPoint::class.java).youTubeExtractor()
    }
    var source by remember(youTubeId) { mutableStateOf<com.nuvio.tv.data.trailer.TrailerPlaybackSource?>(null) }
    val currentOnYouTubeError by rememberUpdatedState(onYouTubeError)
    val currentOnEnded by rememberUpdatedState(onEnded)
    LaunchedEffect(youTubeId, playing) {
        if (!playing || source != null) return@LaunchedEffect
        val found = try {
            extractor.extractPlaybackSource(com.nuvio.tv.data.trailer.YouTubeVideo.watchUrl(youTubeId))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (found == null) {
            currentOnYouTubeError?.invoke(YOUTUBE_NOT_READABLE) ?: currentOnEnded()
        } else {
            source = found
        }
    }
    val playable = source ?: return
    ExoTrailerPlayer(
        trailerUrl = playable.videoUrl, trailerAudioUrl = playable.audioUrl, isPlaying = playing, isPaused = isPaused,
        onEnded = onEnded, onFirstFrameRendered = onFirstFrameRendered, muted = muted,
        seekRequestToken = seekRequestToken, seekDeltaMs = seekDeltaMs, onProgressChanged = onProgressChanged,
        onRemoteKey = onRemoteKey, cropToFill = cropToFill, overscanZoom = overscanZoom, modifier = modifier,
        enter = enter, exit = exit, trailerPlayerPool = trailerPlayerPool, fullScreen = fullScreen
    )
}

/** RCTV: "1920x1080 video/x-vnd.on2.vp9 30 fps, in the page (texture)": the trailer's picture, for the session notes. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun trailerNote(player: ExoPlayer, fullScreen: Boolean): String {
    val format = player.videoFormat
    val picture = if (format == null) {
        "picture not known"
    } else {
        buildString {
            append(format.width).append('x').append(format.height)
            format.sampleMimeType?.let { append(' ').append(it) }
            if (format.frameRate > 0f) append(' ').append(format.frameRate.toInt()).append(" fps")
        }
    }
    return picture + if (fullScreen) ", full screen (surface)" else ", in the page (texture)"
}

/** RCTV: a YouTube video RCTV couldn't read (taken down, private, or its owner keeps it on YouTube). */
const val YOUTUBE_NOT_READABLE = 150

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
internal interface TrailerYouTubeEntryPoint {
    fun youTubeExtractor(): com.nuvio.tv.data.trailer.InAppYouTubeExtractor
}

/** The trailer in ExoPlayer (a direct address, or YouTube's video and audio read by RCTV). */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun ExoTrailerPlayer(
    trailerUrl: String?,
    trailerAudioUrl: String?,
    isPlaying: Boolean,
    isPaused: Boolean,
    onEnded: () -> Unit,
    onFirstFrameRendered: () -> Unit,
    muted: Boolean,
    seekRequestToken: Int,
    seekDeltaMs: Long,
    onProgressChanged: (positionMs: Long, durationMs: Long) -> Unit,
    onRemoteKey: (keyCode: Int, action: Int, repeatCount: Int) -> Boolean,
    cropToFill: Boolean,
    overscanZoom: Float,
    modifier: Modifier,
    enter: EnterTransition,
    exit: ExitTransition,
    trailerPlayerPool: TrailerPlayerPool?,
    fullScreen: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activityLifecycleOwner = remember(context) { context as? androidx.lifecycle.LifecycleOwner ?: lifecycleOwner }
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentTrailerUrl by rememberUpdatedState(trailerUrl)
    val currentTrailerAudioUrl by rememberUpdatedState(trailerAudioUrl)
    val currentOnEnded by rememberUpdatedState(onEnded)
    val currentOnFirstFrameRendered by rememberUpdatedState(onFirstFrameRendered)
    val currentOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val currentOnRemoteKey by rememberUpdatedState(onRemoteKey)
    val zoomScale = if (cropToFill) overscanZoom.coerceAtLeast(1f) else 1f
    var hasRenderedFirstFrame by remember(trailerUrl) { mutableStateOf(false) }
    val playerAlphaState = animateFloatAsState(
        targetValue = if (isPlaying && hasRenderedFirstFrame) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "trailerFirstFrameAlpha"
    )

    // Resolve pool: explicit parameter > CompositionLocal
    val resolvedPool = trailerPlayerPool ?: LocalTrailerPlayerPool.current

    // Use the shared pool instance instead of creating a new ExoPlayer per focus.
    // The pool keeps one ExoPlayer alive across poster focus changes, eliminating
    // the expensive create/teardown cycle that was the app-launch bottleneck.
    val trailerPlayer = remember(trailerUrl, resolvedPool) {
        if (trailerUrl != null) {
            resolvedPool?.acquire()
        } else {
            null
        }
    }

    // Configure player settings when acquired
    LaunchedEffect(trailerPlayer, muted, cropToFill) {
        val player = trailerPlayer ?: return@LaunchedEffect
        player.volume = if (muted) 0f else 1f
        player.videoScalingMode = if (cropToFill) {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        } else {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }
    }

    LaunchedEffect(isPlaying, trailerUrl, trailerAudioUrl, muted, trailerPlayer) {
        val player = trailerPlayer ?: return@LaunchedEffect
        player.volume = if (muted) 0f else 1f
        if (isPlaying && trailerUrl != null) {
            hasRenderedFirstFrame = false
            if (!trailerAudioUrl.isNullOrBlank()) {
                val mediaSourceFactory = DefaultMediaSourceFactory(YoutubeChunkedDataSourceFactory())
                val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(trailerUrl))
                val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(trailerAudioUrl))
                player.setMediaSource(MergingMediaSource(videoSource, audioSource))
            } else {
                player.setMediaItem(MediaItem.fromUri(trailerUrl))
            }
            player.prepare()
            player.playWhenReady = true
        } else {
            hasRenderedFirstFrame = false
            player.playWhenReady = false
            // Defer heavy stop and clear until focus settling/collapse has finished
            delay(150)
            if (!isPlaying) {
                player.stop()
                player.clearMediaItems()
            }
        }
    }

    LaunchedEffect(trailerPlayer, cropToFill) {
        val player = trailerPlayer ?: return@LaunchedEffect
        player.videoScalingMode = if (cropToFill) {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        } else {
            C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }
    }

    LaunchedEffect(isPaused, trailerPlayer) {
        val player = trailerPlayer ?: return@LaunchedEffect
        if (!isPlaying) return@LaunchedEffect
        player.playWhenReady = !isPaused
    }

    LaunchedEffect(seekRequestToken, seekDeltaMs, trailerPlayer) {
        val player = trailerPlayer ?: return@LaunchedEffect
        if (seekRequestToken <= 0) return@LaunchedEffect
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        val current = player.currentPosition
        val target = (current + seekDeltaMs).coerceIn(0L, duration.coerceAtLeast(0L))
        player.seekTo(target)
    }

    LaunchedEffect(trailerPlayer, isPlaying) {
        val player = trailerPlayer ?: return@LaunchedEffect
        while (isPlaying) {
            val position = player.currentPosition.coerceAtLeast(0L)
            val duration = player.duration.takeIf { it > 0 } ?: 0L
            currentOnProgressChanged(position, duration)
            delay(250)
        }
        currentOnProgressChanged(0L, 0L)
    }

    DisposableEffect(activityLifecycleOwner, trailerPlayer) {
        val player = trailerPlayer ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    currentOnEnded()
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                currentOnFirstFrameRendered()
                // RCTV (owner: the app closed while a trailer played in a movie's page): which picture
                // plays, in the session notes (its size and kind; never its address).
                com.nuvio.tv.core.diagnostics.SessionTrail.noteTrailer(trailerNote(player, fullScreen))
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying && player.playbackState != Player.STATE_READY) {
                    com.nuvio.tv.core.diagnostics.SessionTrail.noteTrailer(null)
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (currentIsPlaying && !currentTrailerUrl.isNullOrBlank()) {
                        if (player.currentMediaItem == null) {
                            if (!currentTrailerAudioUrl.isNullOrBlank()) {
                                val mediaSourceFactory = DefaultMediaSourceFactory(YoutubeChunkedDataSourceFactory())
                                val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(currentTrailerUrl!!))
                                val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(currentTrailerAudioUrl!!))
                                player.setMediaSource(MergingMediaSource(videoSource, audioSource))
                            } else {
                                player.setMediaItem(MediaItem.fromUri(currentTrailerUrl!!))
                            }
                            player.prepare()
                        }
                        player.playWhenReady = true
                    }
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    player.playWhenReady = false
                    player.pause()
                    player.stop()
                    player.clearMediaItems()
                }
                // Do NOT release on destroy — the pool owns the lifecycle.
                else -> Unit
            }
        }
        player.addListener(listener)
        activityLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            com.nuvio.tv.core.diagnostics.SessionTrail.noteTrailer(null)
            runCatching { activityLifecycleOwner.lifecycle.removeObserver(observer) }
            runCatching { player.removeListener(listener) }
            // Only stop — never release. The pool manages the ExoPlayer lifecycle.
            resolvedPool?.stop()
        }
    }

    if (trailerPlayer != null) {
        AnimatedVisibility(
            visible = isPlaying,
            enter = enter,
            exit = exit
        ) {
            AndroidView(
                factory = { ctx ->
                    // RCTV (owner): full screen, straight to the screen (a SurfaceView, as the movies'
                    // player): a TextureView goes through the app's drawing and its pictures stuttered.
                    val layout = if (fullScreen) R.layout.trailer_player_surface_view else R.layout.trailer_player_view
                    (LayoutInflater.from(ctx).inflate(layout, null) as PlayerView).apply {
                        player = trailerPlayer
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setOnKeyListener { _, keyCode, event ->
                            currentOnRemoteKey(keyCode, event.action, event.repeatCount)
                        }
                        keepScreenOn = true
                        resizeMode = if (cropToFill) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    }
                },
                update = { view ->
                    // Re-attach player in case it was reclaimed after yield
                    if (view.player !== trailerPlayer) {
                        view.player = trailerPlayer
                    }
                    view.resizeMode = if (cropToFill) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                onRelease = { view ->
                    view.player = null
                    view.keepScreenOn = false
                },
                modifier = modifier
                    .clipToBounds()
                    .graphicsLayer {
                        // Full screen: never see-through (the screen's own surface shows only then);
                        // black covers it until its first picture.
                        alpha = if (fullScreen) 1f else playerAlphaState.value
                        scaleX = zoomScale
                        scaleY = zoomScale
                    }
            )
        }
    }
}
