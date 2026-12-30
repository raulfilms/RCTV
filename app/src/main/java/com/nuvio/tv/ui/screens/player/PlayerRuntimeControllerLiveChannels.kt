package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.core.player.LastPlaybackDiagnostics
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * RCTV (Networks): switches the Live TV player to another channel without leaving the player.
 * The engine playing now (ExoPlayer or mpv) is kept and handed the new channel; it's only built
 * again when there is none, when the last channel needed one of the player's fallbacks (audio
 * off, safe audio, a codec workaround), or when handing it over fails. A newer switch cancels an
 * older one that hasn't started yet. A channel that fails to play goes through the player's usual
 * live reconnects and then its error screen, whose retry plays this channel again.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.switchToLiveChannel(
    url: String,
    name: String,
    logo: String?,
    /** RCTV (owner, the DVR): [url] is the channel's recording (catch-up), played from [startPositionMs]. */
    recording: Boolean = false,
    startPositionMs: Long = 0L,
    /** RCTV Cloud DVR: that recording is the account's own (its HLS playlist). */
    cloudRecording: Boolean = false,
    /** RCTV Skip Ads: which recording it is (its ad breaks). */
    cloudRecordingId: String? = null
) {
    liveChannelSwitchJob?.cancel()
    // RCTV ("Cambio sin pausa"): another channel: nothing of the last one's handover kept.
    LiveHandover.reset()
    // RCTV (owner, 29 Dec 2026): another channel opens on the Main (the Backup only when it fails).
    leaveLiveBackup()
    // RCTV time-shift: anything but this TV's channel on the VPS: the VPS lets it go (never two).
    LiveTimeShift.leaveUnless(url)
    // Whatever was queued after the recording gives way to what's asked now.
    queuedLiveAfterRecording = null
    liveRecordingPlayback = recording
    val cloud = recording && cloudRecording
    // Live again after the account's recording: the channel's own player, when ExoPlayer was put in for it.
    val leavingCloud = !cloud && liveEngineForcedForCloud
    liveCloudRecordingPlayback = cloud
    liveCloudRecordingId = if (cloud) cloudRecordingId else null
    val startAtMs = if (recording) startPositionMs.coerceAtLeast(0L) else 0L
    liveChannelSwitchJob = null
    if (url.isBlank()) {
        _uiState.update { it.copy(error = context.getString(com.nuvio.tv.R.string.player_error_no_stream_url)) }
        return
    }
    // The last channel's fallbacks live in the player itself: a fresh one for the new channel.
    val needsFreshPlayer = isAudioDisabledForCurrentPlayback ||
        isSafeAudioModeActiveForCurrentPlayback ||
        pendingAudioPcmFallbackRebuild ||
        isVc1TrackSelectionBypassActiveForCurrentPlayback ||
        isExperimentalDv7ToDv81ActiveForCurrentPlayback ||
        leavingCloud

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    errorRetryJob?.cancel()
    errorRetryJob = null
    stopLiveTvWatchdog()

    // RCTV (owner): a channel opens its version that has stopped least on this TV (not a recording).
    val channelUrl = if (recording) url else com.nuvio.tv.ui.screens.livetv.LiveVersionScores.pick(context, url)
    // RCTV (owner: "¿cómo tú no puedes saber antes?"): a channel (not a recording) is read a moment
    // before it plays, and a version (or the game's channel) whose video isn't arriving gives way.
    if (!recording && LiveVersionCheck.applies(channelUrl) &&
        (com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(channelUrl).size > 1 ||
            LiveGameChannels.pendingFor(channelUrl) != null)
    ) {
        // The channel before it stops now: never two connections while it's read. mpv has no stop
        // of its own: it's let go and built again for the channel.
        val released = isUsingMpvEngine()
        if (released) releasePlayer(flushPlaybackState = false) else _exoPlayer?.stop()
        _uiState.update {
            it.copy(
                title = name,
                contentName = name,
                logo = logo,
                error = null,
                liveChannelProblem = false,
                isBuffering = true,
                showPauseOverlay = false,
                playbackEnded = false,
                liveRecordingEnded = false
            )
        }
        liveChannelSwitchJob = scope.launch {
            val (checkedUrl, _) = checkedLiveStart(channelUrl, emptyMap())
            // The game's other channel, when that's the one read good, shows its own name.
            val shown = _uiState.value
            openLiveChannel(
                channelUrl = checkedUrl,
                name = shown.title.takeIf { it.isNotBlank() } ?: name,
                logo = shown.logo ?: logo,
                startAtMs = startAtMs,
                cloud = cloud,
                needsFreshPlayer = needsFreshPlayer || released
            )
        }
        return
    }
    openLiveChannel(channelUrl, name, logo, startAtMs, cloud, needsFreshPlayer)
}

/** The rest of [switchToLiveChannel]: [channelUrl] (the version to open) plays, in place when it can. */
@androidx.annotation.OptIn(UnstableApi::class)
private fun PlayerRuntimeController.openLiveChannel(
    channelUrl: String,
    name: String,
    logo: String?,
    startAtMs: Long,
    cloud: Boolean,
    needsFreshPlayer: Boolean
) {
    val request = PlayerMediaSourceFactory.normalizePlaybackRequest(channelUrl, emptyMap())
    currentStreamUrl = request.url
    currentHeaders = request.headers
    // The account's recording is an HLS playlist (its address doesn't say so).
    currentFilename = if (cloud) "recording.m3u8" else null
    currentStreamResponseHeaders = emptyMap()
    currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
        url = request.url,
        filename = currentFilename,
        responseHeaders = emptyMap()
    )
    currentStreamCacheKey = null
    parsingErrorProbeAttempted = false
    resetErrorRetryState()
    lastSavedPosition = 0L
    startupEngineFailoverTriggered = false
    autoSubtitleSelected = false
    hasScannedTextTracksOnce = false
    lastPlaybackDiagnosticsForReport = LastPlaybackDiagnostics.EMPTY
    lastPlaybackIssueError = null
    playbackAnalyticsDiagnostics.reset()
    resetLoadingOverlayForNewStream()

    _uiState.update {
        it.copy(
            title = name,
            contentName = name,
            logo = logo,
            error = null,
            liveChannelProblem = false,
            isBuffering = true,
            showPauseOverlay = false,
            playbackEnded = false,
            liveRecordingEnded = false,
            pendingSeekPosition = null,
            currentStreamUrl = request.url,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1
        )
    }

    val playbackUrl = currentStreamUrl
    val playbackHeaders = currentHeaders

    if (!needsFreshPlayer && isUsingMpvEngine() && startAtMs == 0L && !cloud) {
        val view = mpvView
        if (view != null) {
            // The same way a live reconnect hands mpv the stream again.
            hasRenderedFirstFrame = false
            view.applyLiveStreamTuning(true)
            val (mpvUrl, mpvHeaders) = mpvMediaFor(playbackUrl, playbackHeaders)
            view.setMediaUsingLoadfile(mpvUrl, mpvHeaders)
            view.setPaused(false)
            startLiveTvWatchdog(playbackUrl)
            liveStuckSinceMs = SystemClock.elapsedRealtime()
            return
        }
    }

    val player = _exoPlayer
    if (needsFreshPlayer || player == null || isUsingMpvEngine()) {
        releasePlayer(flushPlaybackState = false)
        // A recording starts where it was asked to (once the new player is ready).
        if (startAtMs > 0L) _uiState.update { it.copy(pendingSeekPosition = startAtMs) }
        initializePlayer(playbackUrl, playbackHeaders)
        return
    }

    liveChannelSwitchJob = scope.launch {
        try {
            val playerSettings = playerSettingsDataStore.playerSettings.first()
            runAfrPreflightIfEnabled(
                url = playbackUrl,
                headers = playbackHeaders,
                frameRateMatchingMode = playerSettings.frameRateMatchingMode,
                resolutionMatchingEnabled = playerSettings.resolutionMatchingEnabled,
                mimeType = currentStreamMimeType
            )
            // A newer switch (or leaving the player) since: this one is outdated.
            if (_exoPlayer !== player || currentStreamUrl != playbackUrl) return@launch
            player.stop()
            val source = mediaSourceFactory.createMediaSource(
                context = context,
                url = playbackUrl,
                headers = playbackHeaders,
                filename = currentFilename,
                responseHeaders = currentStreamResponseHeaders,
                mimeTypeOverride = currentStreamMimeType,
                audioDelayUsProvider = audioDelayUs::get,
                cacheKey = currentStreamCacheKey
            )
            // RCTV (owner, the DVR): a recording starts where it was asked to.
            if (startAtMs > 0L) player.setMediaSource(source, startAtMs) else player.setMediaSource(source)
            player.playWhenReady = true
            player.prepare()
            startLiveTvWatchdog(playbackUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the error's kind: a channel's address can carry the IPTV login.
            Log.w(PlayerRuntimeController.TAG, "LIVE_SWITCH: handing over failed (${e.javaClass.simpleName}), building the player again")
            if (currentStreamUrl != playbackUrl) return@launch
            releasePlayer(flushPlaybackState = false)
            if (startAtMs > 0L) _uiState.update { it.copy(pendingSeekPosition = startAtMs) }
            initializePlayer(playbackUrl, playbackHeaders)
        }
    }
}


/** RCTV (owner, 28 Dec 2026): the channel's live queued after the account's recording. */
internal class QueuedLive(
    val url: String,
    val headers: Map<String, String>,
    val mimeType: String?,
    val name: String,
    val logo: String?,
    /** RCTV time-shift: the channel through the account's VPS (its live playlist). */
    val timeShift: Boolean = false
)

/**
 * RCTV (owner, 28 Dec 2026: "en 10 segundos antes... que la aplicación internamente abra el live... Y
 * lo una ahí para que no se vea que cargue... Quiero que siga el rolo"): the account's recording of
 * the show has ended and plays its last seconds; the channel's live goes right after it in this same
 * ExoPlayer, already loading, so it plays on from the recording's end with no loading screen
 * ([joinQueuedLive] when it does). False: it can't here (the channel plays in the other player, or
 * nothing's playing in ExoPlayer): the switch at the end happens as before.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.queueLiveAfterRecording(
    url: String,
    name: String,
    logo: String?,
    /** RCTV time-shift: [url] is the channel through the account's VPS (its live playlist). */
    timeShift: Boolean = false
): Boolean {
    if (queuedLiveAfterRecording != null) return true
    // A channel through the VPS can go only where ExoPlayer plays (it goes back and forward in it).
    if (!liveRecordingPlayback || !liveCloudRecordingPlayback || isUsingMpvEngine()) return false
    if (!timeShift && liveEngineForcedForCloud) return false
    val player = _exoPlayer ?: return false
    if (url.isBlank() || player.isCurrentMediaItemDynamic) return false
    // The channel's version that has stopped least on this TV (no reading ahead: it's already loading).
    val request = PlayerMediaSourceFactory.normalizePlaybackRequest(
        if (timeShift) url else com.nuvio.tv.ui.screens.livetv.LiveVersionScores.pick(context, url),
        emptyMap()
    )
    // The VPS's playlist is HLS (its address doesn't say so).
    val filename = if (timeShift) "recording.m3u8" else null
    val mimeType = PlayerMediaSourceFactory.inferMimeType(url = request.url, filename = filename, responseHeaders = emptyMap())
    val source = try {
        mediaSourceFactory.createMediaSource(
            context = context,
            url = request.url,
            headers = request.headers,
            filename = filename,
            responseHeaders = emptyMap(),
            mimeTypeOverride = mimeType,
            audioDelayUsProvider = audioDelayUs::get,
            cacheKey = null
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Only the error's kind: a channel's address can carry the IPTV login.
        Log.w(PlayerRuntimeController.TAG, "LIVE_QUEUE: not queued (${e.javaClass.simpleName})")
        return false
    }
    queuedLiveAfterRecording = QueuedLive(request.url, request.headers, mimeType, name, logo, timeShift)
    player.addMediaSource(source)
    Log.i(PlayerRuntimeController.TAG, "LIVE_QUEUE: the channel's live goes on after the recording")
    return true
}

/** The queued live began playing from the recording's end: from here it's the channel's live. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.joinQueuedLive() {
    val queued = queuedLiveAfterRecording ?: return
    queuedLiveAfterRecording = null
    val player = _exoPlayer ?: return
    // The recording before it is let go (only the live is left in the player).
    val index = player.currentMediaItemIndex
    if (index > 0) player.removeMediaItems(0, index)
    LiveHandover.reset()
    // RCTV time-shift: the channel through the VPS goes on as the recording did (back, forward, Go
    // Live in it); the channel by itself instead: a VPS session opened ahead for it is let go.
    liveRecordingPlayback = queued.timeShift
    liveCloudRecordingPlayback = queued.timeShift
    liveCloudRecordingId = null
    if (!queued.timeShift) LiveTimeShift.leave()
    currentStreamUrl = queued.url
    currentHeaders = queued.headers
    currentFilename = if (queued.timeShift) "recording.m3u8" else null
    currentStreamResponseHeaders = emptyMap()
    currentStreamMimeType = queued.mimeType
    currentStreamCacheKey = null
    lastSavedPosition = 0L
    _uiState.update {
        it.copy(
            title = queued.name,
            contentName = queued.name,
            logo = queued.logo,
            error = null,
            playbackEnded = false,
            liveRecordingEnded = false,
            currentStreamUrl = queued.url,
            liveChannelProblem = false,
            liveJoinedFromRecording = it.liveJoinedFromRecording + 1
        )
    }
    startLiveTvWatchdog(queued.url)
    Log.i(PlayerRuntimeController.TAG, "LIVE_QUEUE: on live from the recording's end")
}

/**
 * RCTV time-shift: the real time where the live playlist playing starts now (its first piece's
 * EXT-X-PROGRAM-DATE-TIME), or null when it doesn't say (or nothing plays in ExoPlayer).
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.liveWindowStartMs(): Long? {
    if (!liveCloudRecordingPlayback || isUsingMpvEngine()) return null
    val player = _exoPlayer ?: return null
    val timeline = player.currentTimeline
    if (timeline.isEmpty || player.currentMediaItemIndex >= timeline.windowCount) return null
    val window = androidx.media3.common.Timeline.Window()
    timeline.getWindow(player.currentMediaItemIndex, window)
    return window.windowStartTimeMs.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0L }
}

/**
 * RCTV time-shift (owner: "nunca dos conexiones"): what plays now stops before the next channel is
 * asked of the VPS (the VPS opens it with its own connection while this TV holds none), and the
 * player shows that channel loading.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.stopForLiveSwitch(name: String, logo: String?) {
    liveChannelSwitchJob?.cancel()
    liveChannelSwitchJob = null
    errorRetryJob?.cancel()
    errorRetryJob = null
    stopLiveTvWatchdog()
    LiveHandover.reset()
    leaveLiveBackup()
    queuedLiveAfterRecording = null
    // mpv has no stop of its own: it's let go (built again for the next channel).
    if (isUsingMpvEngine()) releasePlayer(flushPlaybackState = false) else _exoPlayer?.stop()
    _uiState.update {
        it.copy(
            title = name,
            contentName = name,
            logo = logo,
            error = null,
            isBuffering = true,
            showPauseOverlay = false,
            playbackEnded = false,
            liveRecordingEnded = false
        )
    }
}

/** RCTV: the account's recording playing is still being recorded (its playlist still grows). */
internal fun PlayerRuntimeController.recordingStillGrowing(): Boolean =
    liveCloudRecordingPlayback && _exoPlayer?.isCurrentMediaItemDynamic == true
