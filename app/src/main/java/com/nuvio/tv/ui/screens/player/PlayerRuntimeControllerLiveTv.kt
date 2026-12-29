package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * RCTV: a live channel never stops on its own. IPTV servers drop connections, publish segments
 * late and stall for a few seconds; the player keeps a deeper cushion than for movies, never
 * speeds up toward the live edge, and when the stream stalls, ends or fails it reconnects to the
 * live edge by itself instead of spinning or showing an error.
 */
internal object LiveTvPlaybackTuning {
    /** Keep up to a minute buffered (an HLS channel stops at its live edge, a TS one at real time). */
    const val MIN_BUFFER_MS = 30_000
    const val MAX_BUFFER_MS = 60_000
    /** Seconds gathered before the picture starts: the cushion against the server's hiccups. */
    const val BUFFER_FOR_PLAYBACK_MS = 3_500
    /** After a stall, gather a bigger cushion so the next hiccup doesn't stop the picture again. */
    const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 8_000

    /** Buffering this long without a single new byte means the connection is dead: reconnect. */
    const val STALL_RECONNECT_MS = 8_000L
    /** Buffering this long, even trickling, means a fresh connection will do better. */
    const val SLOW_STALL_RECONNECT_MS = 25_000L
    /** A reconnect that hasn't shown a picture after this long gets another one. */
    const val STARTUP_STUCK_RECONNECT_MS = 20_000L

    /**
     * RCTV (owner): a channel's first start that shows no picture (the server answers but sends
     * nothing, a game's channel off the air) waited forever: after this long it's opened again
     * (sooner with another version of it to turn to).
     */
    const val FIRST_START_STUCK_MS = 15_000L
    const val FIRST_START_VERSION_SWITCH_MS = 8_000L

    /** A channel that never showed a picture: each new try waits this long, and after this many it says so. */
    const val NEVER_PLAYED_RETRY_MS = 12_000L
    const val NEVER_PLAYED_MAX_RECONNECTS = 3
    /** Failed reconnects in a row before the error is shown. */
    const val MAX_RECONNECTS = 12
    /** Playing this long counts as healthy again: the reconnect count starts over. */
    const val HEALTHY_RESET_MS = 20_000L

    /**
     * RCTV (owner's rule): a channel with other versions (the provider has it more than once)
     * turns to the next one sooner, so the person doesn't sit through a stall: no new data for
     * this long, or buffering this long even trickling.
     */
    const val VERSION_STALL_SWITCH_MS = 4_000L
    const val VERSION_SLOW_STALL_SWITCH_MS = 12_000L

    /**
     * RCTV (owner, the stats on screen): a connection the server slowed to a trickle (0.4-1.2 Mbps
     * for a game that needs several times that) kept the picture stopped about 25 s, and the fresh
     * connection that followed brought 41 s of the game at once. Stopped this long with the video
     * arriving at less than [TRICKLE_FILL_RATIO] of its own speed, a fresh connection is opened.
     */
    const val TRICKLE_STALL_MS = 5_000L
    const val TRICKLE_FILL_RATIO = 0.5

    /**
     * RCTV (owner): still playing, but with less than [RUNNING_DRY_AHEAD_MS] left and the video
     * arriving at under [RUNNING_DRY_FILL_RATIO] of its speed for [RUNNING_DRY_WINDOW_MS], a fresh
     * connection is opened before the picture stops (once a minute at most).
     */
    const val RUNNING_DRY_AHEAD_MS = 4_000L
    const val RUNNING_DRY_WINDOW_MS = 15_000L
    const val RUNNING_DRY_FILL_RATIO = 0.4
    const val RUNNING_DRY_SPACING_MS = 60_000L

    /**
     * RCTV (owner): on a lower quality for a while (the better versions failed), this long playing
     * well before going back to the better one; looked at every [QUALITY_CHECK_EVERY_MS].
     */
    const val QUALITY_RETURN_AFTER_MS = 3L * 60 * 1000
    const val QUALITY_CHECK_EVERY_MS = 30_000L

    /**
     * RCTV (owner): every version of a channel failed: its provider's list read again, waited for
     * this long at most; once per channel this often.
     */
    const val LIST_READ_MAX_MS = 30_000L
    const val LIST_READ_AGAIN_MS = 10L * 60 * 1000

    fun reconnectDelayMs(attempt: Int): Long = when (attempt) {
        0 -> 250L
        1 -> 1_000L
        2 -> 2_000L
        else -> 4_000L
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun buildLoadControl(): DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            MIN_BUFFER_MS,
            MAX_BUFFER_MS,
            BUFFER_FOR_PLAYBACK_MS,
            BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
        )
        .setTargetBufferBytes(MemoryBudget.budgetMb.coerceAtLeast(MemoryBudget.MIN_BUFFER_MB) * 1024 * 1024)
        // RCTV (owner): the seconds always win over the size. A size cap on small boxes' live buffer
        // (48 MB) came with the update after which every channel stalled and glitched: removed.
        .setPrioritizeTimeOverSizeThresholds(true)
        // Live can't be rewound into, so nothing is kept behind the picture.
        .setBackBuffer(0, false)
        .build()

    /**
     * Plays at exactly 1x: speeding up chases the live edge (where every late segment is a stall)
     * and any speed change flips Dolby passthrough audio to PCM and back.
     */
    val liveConfiguration: MediaItem.LiveConfiguration = MediaItem.LiveConfiguration.Builder()
        .setMinPlaybackSpeed(1f)
        .setMaxPlaybackSpeed(1f)
        .build()
}

/** Live TV, a sports channel or a live event: anything opened as a channel. */
internal val PlayerRuntimeController.isLiveTvPlayback: Boolean
    get() = LivePlaybackUiPolicy.isLiveTvContentType(contentType)

/**
 * Opened as a channel and playing like one: the player calls it live or it has no end. A replay
 * opened from a channel row has a length, so it ends, seeks and resumes like any video.
 */
internal fun PlayerRuntimeController.isLiveTvStreamNow(): Boolean {
    if (!isLiveTvPlayback) return false
    // RCTV (owner, the DVR): the channel's recording plays like a show (it ends, pauses and seeks).
    if (liveRecordingPlayback) return false
    if (isUsingMpvEngine()) {
        val view = mpvView ?: return true
        return view.isLiveStreamNow() || view.durationMs() <= 0L
    }
    val player = _exoPlayer ?: return true
    val duration = player.duration
    return player.isCurrentMediaItemLive || duration == C.TIME_UNSET || duration <= 0L
}

/** Whether [error] on a live channel is one a fresh connection fixes. */
internal fun PlayerRuntimeController.shouldReconnectLiveTv(error: PlaybackException): Boolean {
    if (!isLiveTvStreamNow()) return false
    if (liveReconnectAttempts >= LiveTvPlaybackTuning.MAX_RECONNECTS) return false
    val played = liveTvHasPlayed || hasRenderedFirstFrame
    val code = error.errorCode
    // RCTV (owner's rule): another version of the channel is tried before any error shows.
    val hasOtherVersion = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.next(currentStreamUrl) != null
    return when {
        code == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> true
        code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            val status = error.findInvalidResponseCodeException()?.responseCode
            // A channel that never played and answers "forbidden / not found" is off the air
            // (unless it has another version).
            played || hasOtherVersion || status == null || status !in setOf(401, 403, 404, 410)
        }
        code in 2000..2999 -> true // network and source errors
        code in 3000..3999 -> played || hasOtherVersion // a stream that played and then sent garbage
        code == PlaybackException.ERROR_CODE_TIMEOUT -> true
        else -> false
    }
}

/**
 * Reconnects the channel at its live edge. [light] re-prepares the same player (what a fallen
 * behind HLS window needs); otherwise the stream is opened again from scratch.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.reconnectLiveTv(
    reason: String,
    light: Boolean = false,
    version: String? = null,
    /** [version] isn't a hand pick: the picture on screen stays until it shows its own (no loading screen). */
    holdPicture: Boolean = false
) {
    val attempt = liveReconnectAttempts
    // A version picked by hand isn't a failure.
    if (version == null) liveReconnectAttempts++
    // RCTV (owner): the version that stopped is remembered (the next time, the one that stops least opens).
    val versions = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(currentStreamUrl)
    if (version == null) com.nuvio.tv.ui.screens.livetv.LiveVersionScores.stopped(context, currentStreamUrl)
    // RCTV (owner): a game's channel that keeps stopping (whatever its versions): the game's next channel.
    if (version == null && !light && noteGameStop() && switchToNextGameChannel("stopping again and again ($reason)")) return
    // RCTV (owner's rule): a channel the provider has more than once turns to its next version at
    // once instead of opening the same one again (the person stays on the same channel). RCTV
    // (owner): one as good as the one it opened with first; a lower one only for a while, when those failed.
    val otherVersion = version ?: if (light) null else com.nuvio.tv.ui.screens.livetv.LiveVersionScores.nextVersion(context, currentStreamUrl)
    // Never the address: it carries the IPTV login.
    Log.w(
        PlayerRuntimeController.TAG,
        "LIVE_RECONNECT: attempt=${attempt + 1} light=$light otherVersion=${otherVersion != null} reason=$reason"
    )
    // RCTV (owner): every channel that stops is noted in Sentry (its name, never its address).
    if (version == null) {
        com.nuvio.tv.core.diagnostics.LiveStopNotes.note(
            outcome = if (otherVersion != null) {
                com.nuvio.tv.core.diagnostics.LiveStopNotes.RECONNECT_OTHER_VERSION
            } else {
                com.nuvio.tv.core.diagnostics.LiveStopNotes.RECONNECT
            },
            channel = _uiState.value.title,
            details = buildMap<String, String> {
                put("reason", reason)
                put("attempt", (attempt + 1).toString())
                put("seamless_switch", LiveSeamlessSwitch.isOn(context).toString())
                if (versions.size > 1) put("version", "${versions.indexOf(currentStreamUrl) + 1} of ${versions.size}")
            }
        )
    }
    errorRetryJob?.cancel()
    errorRetryJob = scope.launch {
        _uiState.update {
            it.copy(error = null, liveChannelProblem = false, isBuffering = true, showPauseOverlay = false, playbackEnded = false)
        }
        // RCTV (owner): turning to the other version by itself, the picture on screen stays there
        // (frozen) until the other version shows its own: no loading screen with the channel's logo.
        val frozen = if (otherVersion != null && (version == null || holdPicture) && !isUsingMpvEngine() && hasRenderedFirstFrame) {
            LiveSwitchFrame.grab(exoPlayerView)
        } else {
            null
        }
        // Handed to keepLiveSwitchFrame once the other version starts; any other way out of here
        // (cancelled, another path) takes the frozen picture away at once.
        var frozenHandedOver = false
        try {
            if (frozen != null) {
                liveSwitchFrame.value = frozen
                // On screen before the old version's video goes away (no black flash in between).
                delay(LIVE_SWITCH_FRAME_SHOW_MS)
            }
            if (otherVersion != null) {
                val request = PlayerMediaSourceFactory.normalizePlaybackRequest(otherVersion, emptyMap())
                currentStreamUrl = request.url
                currentHeaders = request.headers
                currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
                    url = request.url,
                    filename = null,
                    responseHeaders = emptyMap()
                )
                currentStreamResponseHeaders = emptyMap()
                currentStreamCacheKey = null
                _uiState.update { it.copy(currentStreamUrl = request.url) }
            } else {
                delay(LiveTvPlaybackTuning.reconnectDelayMs(attempt))
            }
            val paused = userPausedManually
            if (isUsingMpvEngine()) {
                val view = mpvView
                if (view != null) {
                    hasRenderedFirstFrame = false
                    view.applyLiveStreamTuning(true)
                    val (mpvUrl, mpvHeaders) = mpvMediaFor(currentStreamUrl, currentHeaders)
                    view.setMediaUsingLoadfile(mpvUrl, mpvHeaders)
                    view.setPaused(paused)
                    liveStuckSinceMs = SystemClock.elapsedRealtime()
                    return@launch
                }
            }
            val player = _exoPlayer
            if (light && player != null) {
                player.seekToDefaultPosition()
                player.prepare()
                player.playWhenReady = !paused
                return@launch
            }
            releasePlayer(flushPlaybackState = false)
            if (frozen != null) {
                // Nothing of the other version is on screen yet (its first picture sets this again).
                hasRenderedFirstFrame = false
                keepLiveSwitchFrame(frozen)
                frozenHandedOver = true
            }
            initializePlayer(currentStreamUrl, currentHeaders, startPaused = paused)
        } finally {
            if (frozen != null && !frozenHandedOver) liveSwitchFrame.compareAndSet(frozen, null)
        }
    }
}

/**
 * RCTV (owner): the frozen picture stays until the other version's first picture is up, an error
 * shows, another channel is picked, or [LiveSwitchFrame.MAX_MS] passes (then the usual loading
 * screen). Its own job: the reconnect, the watchdog and the player go on exactly as before.
 */
internal fun PlayerRuntimeController.keepLiveSwitchFrame(frozen: LiveSwitchFrame) {
    val channelKey = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.channelKey(currentStreamUrl)
    scope.launch {
        try {
            val deadline = SystemClock.elapsedRealtime() + LiveSwitchFrame.MAX_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                if (liveSwitchFrame.value !== frozen) break
                if (hasRenderedFirstFrame) break
                if (_uiState.value.error != null) break
                if (com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.channelKey(currentStreamUrl) != channelKey) break
                delay(LIVE_SWITCH_FRAME_POLL_MS)
            }
        } finally {
            liveSwitchFrame.compareAndSet(frozen, null)
        }
    }
}

/** How often the switch checks whether the other version's picture is up. */
private const val LIVE_SWITCH_FRAME_POLL_MS = 80L

/** Long enough for the frozen picture to be drawn (a few screen refreshes). */
internal const val LIVE_SWITCH_FRAME_SHOW_MS = 60L

/**
 * RCTV (owner, as YouTube TV's Quality): the channel's version picked by hand (4K, 1080p...), played
 * right there on the same channel. Nothing when it's the one playing.
 */
internal fun PlayerRuntimeController.playLiveVersion(url: String) {
    if (!isLiveTvStreamNow() || url == currentStreamUrl) return
    if (url !in com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(currentStreamUrl)) return
    // RCTV (owner): the quality picked is the one kept from now on (a failure turns to one as good).
    com.nuvio.tv.ui.screens.livetv.LiveVersionScores.chosen(url)
    reconnectLiveTv(reason = "version picked", version = url)
}

/**
 * Watches a live channel once a second: a stall that gets no new data, a stream that ended or a
 * reconnect that never came back is reconnected; 20 seconds of healthy picture reset the count.
 */
internal fun PlayerRuntimeController.startLiveTvWatchdog(url: String) {
    liveWatchdogJob?.cancel()
    liveWatchdogJob = null
    if (!isLiveTvPlayback) return
    // RCTV: one channel whatever version of it plays (its reconnect count goes on across them).
    val channelKey = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.channelKey(url)
    if (liveTvUrl != channelKey) {
        liveTvUrl = channelKey
        liveTvHasPlayed = false
        liveReconnectAttempts = 0
        // RCTV (owner): the game it was opened for (its other channels), or none.
        followLiveGame(url, channelKey)
    }
    liveStuckSinceMs = SystemClock.elapsedRealtime()
    // RCTV ("Cambio sin pausa"): a new player's video is counted from its own start.
    LiveHandover.watch.playerRebuilt()
    liveWatchdogJob = scope.launch {
        var stalledSinceMs = 0L
        var lastProgressAtMs = 0L
        var lastBufferedMarker = -1L
        var healthySinceMs = 0L
        // RCTV: how fast the video arrives (stall start, and the last seconds while it plays).
        var stallStartMarker = 0L
        val recentMarkers = ArrayDeque<Pair<Long, Long>>()
        var lastRunningDryAtMs = 0L
        var lastQualityCheckAtMs = 0L
        while (isActive) {
            delay(1_000L)
            val now = SystemClock.elapsedRealtime()
            if (errorRetryJob?.isActive == true || isInBackground) {
                stalledSinceMs = 0L
                healthySinceMs = 0L
                recentMarkers.clear()
                continue
            }
            val snapshot = liveTvSnapshot() ?: continue
            if (!isLiveTvStreamNow()) {
                // A replay: it buffers, ends and errs like any video.
                stalledSinceMs = 0L
                healthySinceMs = 0L
                continue
            }
            // RCTV (owner: "Cambio sin pausa", on in Settings): a stall handed over to a fresh
            // connection is left to it this second. Off, it never starts one (all as before).
            if (liveHandoverTick(
                    started = snapshot.started,
                    playing = snapshot.playing,
                    stalled = snapshot.stalled,
                    markerMs = snapshot.bufferedMarkerMs,
                    positionMs = snapshot.positionMs
                )
            ) {
                stalledSinceMs = 0L
                recentMarkers.clear()
                continue
            }
            when {
                !snapshot.started -> {
                    stalledSinceMs = 0L
                    healthySinceMs = 0L
                    val stuckMs = now - liveStuckSinceMs
                    val neverPlayed = !liveTvHasPlayed
                    // RCTV (owner): a game's channel showing nothing once each of its versions was
                    // tried: the game's next channel (another city's station, a team's channel...).
                    val gameNext = neverPlayed && liveGame != null &&
                        liveReconnectAttempts >= com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(currentStreamUrl).size &&
                        stuckMs >= LiveTvPlaybackTuning.FIRST_START_VERSION_SWITCH_MS
                    if (gameNext && switchToNextGameChannel("no picture on any version")) {
                        // The game's next channel is opening.
                    } else when {
                        // RCTV (owner): the first start showing nothing no longer waits forever.
                        liveReconnectAttempts == 0 -> {
                            val hasOtherVersion = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.next(currentStreamUrl) != null ||
                                nextGameChannel() != null
                            val limit = if (hasOtherVersion) LiveTvPlaybackTuning.FIRST_START_VERSION_SWITCH_MS else LiveTvPlaybackTuning.FIRST_START_STUCK_MS
                            if (stuckMs >= limit) reconnectLiveTv(reason = "no picture on first start")
                        }
                        // Never showed a picture after a few tries: it says so (Back or try again).
                        neverPlayed && liveReconnectAttempts >= LiveTvPlaybackTuning.NEVER_PLAYED_MAX_RECONNECTS -> {
                            if (stuckMs >= LiveTvPlaybackTuning.NEVER_PLAYED_RETRY_MS) {
                                giveUpLiveTv()
                                return@launch
                            }
                        }
                        liveReconnectAttempts < LiveTvPlaybackTuning.MAX_RECONNECTS &&
                            stuckMs >= (if (neverPlayed) LiveTvPlaybackTuning.NEVER_PLAYED_RETRY_MS else LiveTvPlaybackTuning.STARTUP_STUCK_RECONNECT_MS) -> {
                            reconnectLiveTv(reason = "no picture after reconnect")
                        }
                    }
                }
                snapshot.ended -> {
                    stalledSinceMs = 0L
                    healthySinceMs = 0L
                    reconnectLiveTv(reason = "stream ended")
                }
                snapshot.stalled -> {
                    healthySinceMs = 0L
                    recentMarkers.clear()
                    if (stalledSinceMs == 0L) {
                        stalledSinceMs = now
                        lastProgressAtMs = now
                        lastBufferedMarker = snapshot.bufferedMarkerMs
                        stallStartMarker = snapshot.bufferedMarkerMs
                    } else if (snapshot.bufferedMarkerMs > lastBufferedMarker) {
                        lastBufferedMarker = snapshot.bufferedMarkerMs
                        lastProgressAtMs = now
                    }
                    val noDataMs = now - lastProgressAtMs
                    val stalledMs = now - stalledSinceMs
                    // RCTV: with another version to turn to, it turns sooner.
                    val hasOtherVersion = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.next(currentStreamUrl) != null
                    val noDataLimit = if (hasOtherVersion) LiveTvPlaybackTuning.VERSION_STALL_SWITCH_MS else LiveTvPlaybackTuning.STALL_RECONNECT_MS
                    val stallLimit = if (hasOtherVersion) LiveTvPlaybackTuning.VERSION_SLOW_STALL_SWITCH_MS else LiveTvPlaybackTuning.SLOW_STALL_RECONNECT_MS
                    // RCTV (owner): a trickle won't fill the picture back: a fresh connection now (only
                    // the first time; if the fresh one trickles too, the usual waits apply).
                    val fillRatio = (snapshot.bufferedMarkerMs - stallStartMarker).toDouble() / stalledMs.coerceAtLeast(1L)
                    val trickling = liveReconnectAttempts == 0 &&
                        stalledMs >= LiveTvPlaybackTuning.TRICKLE_STALL_MS &&
                        fillRatio < LiveTvPlaybackTuning.TRICKLE_FILL_RATIO
                    if (trickling || noDataMs >= noDataLimit || stalledMs >= stallLimit) {
                        stalledSinceMs = 0L
                        reconnectLiveTv(
                            reason = "stalled ${stalledMs}ms, no new data for ${noDataMs}ms, fill ${"%.2f".format(fillRatio)}"
                        )
                    }
                }
                snapshot.playing -> {
                    stalledSinceMs = 0L
                    liveStuckSinceMs = now
                    // RCTV (owner): how long each version of the channel plays (with its stops: the best one opens).
                    com.nuvio.tv.ui.screens.livetv.LiveVersionScores.played(context, currentStreamUrl, 1_000L)
                    if (healthySinceMs == 0L) healthySinceMs = now
                    if (now - healthySinceMs >= LiveTvPlaybackTuning.HEALTHY_RESET_MS) {
                        liveTvHasPlayed = true
                        liveReconnectAttempts = 0
                    }
                    // RCTV (owner): a game's channel it turned to, playing well: opened first next time.
                    if (now - healthySinceMs >= LiveGameTuning.GAME_WORKED_MS) noteGameChannelWorks()
                    // RCTV (owner): about to run dry on a slow connection: a fresh one before it stops.
                    recentMarkers.addLast(now to snapshot.bufferedMarkerMs)
                    while (recentMarkers.size > 1 &&
                        now - recentMarkers.first().first > LiveTvPlaybackTuning.RUNNING_DRY_WINDOW_MS
                    ) {
                        recentMarkers.removeFirst()
                    }
                    val (oldestAtMs, oldestMarker) = recentMarkers.first()
                    val windowMs = now - oldestAtMs
                    val aheadMs = snapshot.bufferedMarkerMs - snapshot.positionMs
                    if (liveReconnectAttempts == 0 &&
                        windowMs >= LiveTvPlaybackTuning.RUNNING_DRY_WINDOW_MS - 1_000L &&
                        aheadMs in 0 until LiveTvPlaybackTuning.RUNNING_DRY_AHEAD_MS &&
                        (snapshot.bufferedMarkerMs - oldestMarker).toDouble() / windowMs < LiveTvPlaybackTuning.RUNNING_DRY_FILL_RATIO &&
                        now - lastRunningDryAtMs >= LiveTvPlaybackTuning.RUNNING_DRY_SPACING_MS
                    ) {
                        lastRunningDryAtMs = now
                        recentMarkers.clear()
                        healthySinceMs = 0L
                        // RCTV ("Cambio sin pausa" on): a fresh connection behind the picture instead.
                        if (!tryLiveHandoverRunningDry(aheadMs, snapshot.bufferedMarkerMs)) {
                            reconnectLiveTv(reason = "running dry, ${aheadMs}ms left")
                        }
                    }
                    // RCTV (owner, "baja un rato para no pararse"): on a lower quality than the channel
                    // opened with (its better versions failed), healthy a while: back to the better one,
                    // the picture held on screen meanwhile.
                    if (healthySinceMs > 0L &&
                        now - healthySinceMs >= LiveTvPlaybackTuning.QUALITY_RETURN_AFTER_MS &&
                        now - lastQualityCheckAtMs >= LiveTvPlaybackTuning.QUALITY_CHECK_EVERY_MS
                    ) {
                        lastQualityCheckAtMs = now
                        val better = com.nuvio.tv.ui.screens.livetv.LiveVersionScores.betterToReturnTo(context, currentStreamUrl)
                        if (better != null) {
                            healthySinceMs = 0L
                            recentMarkers.clear()
                            reconnectLiveTv(reason = "back to its quality", version = better, holdPicture = true)
                        }
                    }
                }
                else -> {
                    stalledSinceMs = 0L
                    healthySinceMs = 0L
                    liveStuckSinceMs = now
                    recentMarkers.clear()
                }
            }
        }
    }
}

/**
 * RCTV (owner): a channel that never showed a picture after a few tries stops trying and says so,
 * instead of loading for minutes (Back leaves; the error's own button tries again).
 */
private fun PlayerRuntimeController.giveUpLiveTv() {
    Log.w(PlayerRuntimeController.TAG, "LIVE_GIVE_UP: no picture after $liveReconnectAttempts tries")
    errorRetryJob?.cancel()
    runCatching { _exoPlayer?.stop() }
    // RCTV (owner): a game: its next channel. Every version failed: the provider's list first (it
    // may have changed the channel).
    if (switchToNextGameChannel("no picture after its tries")) return
    if (tryChannelFromNewList()) return
    // RCTV (owner, 29 Dec 2026): the Main failed: the same channel on the profile's Backup IPTV.
    if (tryBackupIptv()) return
    showLiveChannelFailed()
}

/** "This channel isn't working" (Back leaves; the error's own button tries again). */
internal fun PlayerRuntimeController.showLiveChannelFailed() {
    _uiState.update {
        it.copy(
            error = context.getString(com.nuvio.tv.R.string.player_live_channel_failed, it.title.ifBlank { "this channel" }),
            liveChannelProblem = isLiveChannelNotRecording(),
            isBuffering = false,
            showLoadingOverlay = false
        )
    }
}

/** A live channel playing as a channel: not the channel's recording or a DVR recording. */
internal fun PlayerRuntimeController.isLiveChannelNotRecording(): Boolean =
    isLiveTvPlayback && !liveRecordingPlayback && !isDvrPlayback

/**
 * RCTV redesign (owner: "ya tú estás en Cooking Channel"): a channel chosen in the player whose
 * address can't be had: the one playing stops (never two connections, nothing kept behind), the
 * player is on the chosen channel and shows "There's a problem with this channel."
 */
internal fun PlayerRuntimeController.showLiveChannelUnavailable(name: String, logo: String?) {
    liveChannelSwitchJob?.cancel()
    liveChannelSwitchJob = null
    errorRetryJob?.cancel()
    stopLiveTvWatchdog()
    LiveHandover.reset()
    if (isUsingMpvEngine()) releasePlayer(flushPlaybackState = false) else runCatching { _exoPlayer?.stop() }
    _uiState.update {
        it.copy(
            title = name,
            contentName = name,
            logo = logo,
            error = context.getString(com.nuvio.tv.R.string.player_live_channel_failed, name.ifBlank { "this channel" }),
            liveChannelProblem = true,
            isBuffering = false,
            showLoadingOverlay = false,
            showPauseOverlay = false,
            playbackEnded = false,
            liveRecordingEnded = false
        )
    }
}

/**
 * RCTV (owner: "they update the list, they change channels' versions"): every version of the
 * channel failed, so the provider may have changed it. Its list is read again now (at most
 * [LiveTvPlaybackTuning.LIST_READ_MAX_MS], loading meanwhile) and the channel, found by its name,
 * opens with its new versions. Once per channel every [LiveTvPlaybackTuning.LIST_READ_AGAIN_MS];
 * when its versions didn't change, or it's no longer there, "this channel isn't working" as before.
 * False: nothing to try (a recording, a channel without a name, read already, no list).
 */
internal fun PlayerRuntimeController.tryChannelFromNewList(): Boolean {
    if (!isLiveTvPlayback || liveRecordingPlayback) return false
    val name = _uiState.value.title.trim()
    if (name.isEmpty()) return false
    val nowMs = SystemClock.elapsedRealtime()
    val readKey = name.lowercase(java.util.Locale.ROOT)
    if (liveListReadFor == readKey && nowMs - liveListReadAtMs < LiveTvPlaybackTuning.LIST_READ_AGAIN_MS) return false
    val entry = runCatching {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            com.nuvio.tv.ui.screens.livetv.LiveTvListEntryPoint::class.java
        )
    }.getOrNull() ?: return false
    val loader = entry.guideLoader()
    val sources = entry.liveTvDataStore().sources.value.filter { it.enabled }
    if (sources.isEmpty()) return false
    liveListReadFor = readKey
    liveListReadAtMs = nowMs
    val oldVersions = com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(currentStreamUrl).toSet()
    Log.w(PlayerRuntimeController.TAG, "LIVE_LIST_READ: every version failed, the provider's list read again")
    errorRetryJob?.cancel()
    _uiState.update { it.copy(error = null, liveChannelProblem = false, isBuffering = true) }
    errorRetryJob = scope.launch {
        val startedAt = System.currentTimeMillis()
        val found = try {
            loader.refreshNow(sources, onlyIfOld = false)
            kotlinx.coroutines.withTimeoutOrNull(LiveTvPlaybackTuning.LIST_READ_MAX_MS) {
                loader.channelsReadAt.first { it >= startedAt }
            }
            val guide = loader.guide.value
            (guide?.channels.orEmpty() + guide?.hiddenChannels.orEmpty().filter { it.versionOf == null })
                .firstOrNull { it.name.trim().equals(name, ignoreCase = true) }
                ?.let { channel -> channel to loader.resolvePlaybackUrl(channel, sources) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val changed = found != null && found.second.isNotBlank() &&
            com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(found.first.streamUrl).toSet() != oldVersions
        if (found == null || !changed) {
            Log.w(
                PlayerRuntimeController.TAG,
                "LIVE_LIST_READ: ${if (found == null) "the channel isn't in the list" else "its versions didn't change"}"
            )
            // RCTV (owner, 29 Dec 2026): the Main failed: the same channel on the profile's Backup IPTV.
            if (!tryBackupIptv()) showLiveChannelFailed()
            return@launch
        }
        Log.i(PlayerRuntimeController.TAG, "LIVE_LIST_READ: the channel has new versions, opened again")
        liveReconnectAttempts = 0
        liveTvHasPlayed = false
        val (channel, url) = found
        val logo = channel.logoUrl ?: _uiState.value.logo
        // Its own job (this one is the channel switch's to cancel).
        scope.launch { switchToLiveChannel(url, channel.name.ifBlank { name }, logo) }
    }
    return true
}

/**
 * RCTV (owner, 29 Dec 2026: "Solo si falla el Main"): every way of playing the channel on the Main
 * failed (its versions, the provider's list read again): the same channel, found by its name, opens
 * on the Backup IPTV of the profile watching, with its own user. The Main's connection is already
 * closed (never two). The website ends this TV's Main session and counts the TVs on that Backup user
 * ("TVs at once"); with no room, or the Backup without that channel, "this channel isn't working" as
 * before. Once per channel; another channel goes back to the Main. False: nothing to try (no Backup
 * for this profile, a recording, already on the Backup).
 */
internal fun PlayerRuntimeController.tryBackupIptv(): Boolean {
    if (!isLiveTvPlayback || liveRecordingPlayback || liveCloudRecordingPlayback || liveOnBackup) return false
    val name = _uiState.value.title.trim()
    if (name.isEmpty()) return false
    val key = name.lowercase(java.util.Locale.ROOT)
    if (liveBackupTriedFor == key) return false
    val entry = runCatching {
        dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, LiveBackupEntryPoint::class.java)
    }.getOrNull() ?: return false
    val backup = entry.managedServices().services.value.iptvBackup ?: return false
    val slot = entry.profileManager().activeProfileId.value
    val login = backup.logins[slot] ?: return false
    liveBackupTriedFor = key
    val connection = com.nuvio.tv.domain.model.LiveTvConnection.Xtream(
        serverUrl = backup.server,
        username = login.username,
        password = login.password
    )
    // Never the address nor the login.
    Log.w(PlayerRuntimeController.TAG, "LIVE_BACKUP: the channel failed on the Main, looking for it on the Backup")
    errorRetryJob?.cancel()
    runCatching { _exoPlayer?.stop() }
    _uiState.update { it.copy(error = null, isBuffering = true) }
    errorRetryJob = scope.launch {
        val loader = entry.guideLoader()
        val guide = loader.guide.value
        val channelIds = guide?.channels.orEmpty().filter { it.name.trim().equals(name, ignoreCase = true) }.map { it.id }.toSet()
        val names = buildList {
            add(name)
            guide?.hiddenChannels.orEmpty().filter { it.versionOf != null && it.versionOf in channelIds }.forEach { add(it.name) }
        }
        val url = try {
            kotlinx.coroutines.withTimeoutOrNull(LIVE_BACKUP_FIND_MS) {
                LiveBackupIndex.urlFor(entry.xtreamClient(), connection, names) {
                    val now = loader.guide.value
                    now?.channels.orEmpty().map { it.name } + now?.hiddenChannels.orEmpty().map { it.name }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (url == null) {
            Log.w(PlayerRuntimeController.TAG, "LIVE_BACKUP: the Backup doesn't have the channel (or couldn't be read)")
            com.nuvio.tv.core.diagnostics.LiveStopNotes.note(
                outcome = com.nuvio.tv.core.diagnostics.LiveStopNotes.BACKUP_NOT_FOUND,
                channel = name,
                details = mapOf("names" to names.size.toString())
            )
            showLiveChannelFailed()
            return@launch
        }
        val start = entry.rctvAccess().startBackupPlayback(slot, name)
        if (start is com.nuvio.tv.core.rctvcontrol.RctvPlaybackStart.Denied) {
            Log.w(PlayerRuntimeController.TAG, "LIVE_BACKUP: the website said ${start.reason}")
            if (start.reason == "TOO_MANY_BACKUP") {
                _uiState.update {
                    it.copy(
                        error = context.getString(com.nuvio.tv.R.string.rctv_playback_too_many_backup),
                        isBuffering = false,
                        showLoadingOverlay = false
                    )
                }
            } else {
                showLiveChannelFailed()
            }
            return@launch
        }
        Log.i(PlayerRuntimeController.TAG, "LIVE_BACKUP: the channel opens on the Backup")
        com.nuvio.tv.core.diagnostics.LiveStopNotes.note(
            outcome = com.nuvio.tv.core.diagnostics.LiveStopNotes.BACKUP,
            channel = name,
            details = emptyMap()
        )
        liveOnBackup = true
        LiveIptvBackup.start(
            LiveIptvBackup.Session(
                slot = slot,
                title = name,
                sessionId = (start as? com.nuvio.tv.core.rctvcontrol.RctvPlaybackStart.Allowed)?.sessionId,
                ownerId = System.identityHashCode(this@tryBackupIptv)
            )
        )
        liveReconnectAttempts = 0
        liveTvHasPlayed = false
        // Its own job (this one is the reconnect's to cancel).
        scope.launch { reconnectLiveTv(reason = "the Main failed: the Backup", version = url) }
    }
    return true
}

/** RCTV (the Backup IPTV): back on the Main (another channel, or the player closed). */
internal fun PlayerRuntimeController.leaveLiveBackup() {
    liveBackupTriedFor = null
    if (!liveOnBackup) return
    liveOnBackup = false
    LiveIptvBackup.leave(System.identityHashCode(this))
}

/** RCTV (the Backup IPTV): how long finding the channel on the Backup may take (its list downloads). */
private const val LIVE_BACKUP_FIND_MS = 30_000L

internal fun PlayerRuntimeController.stopLiveTvWatchdog() {
    liveWatchdogJob?.cancel()
    liveWatchdogJob = null
}

private data class LiveTvSnapshot(
    val started: Boolean,
    val playing: Boolean,
    val stalled: Boolean,
    val ended: Boolean,
    /** Grows while data keeps arriving (buffered position, or position plus cache). */
    val bufferedMarkerMs: Long,
    /** RCTV: where the picture is (with [bufferedMarkerMs], how much is left ahead). */
    val positionMs: Long
)

private fun PlayerRuntimeController.liveTvSnapshot(): LiveTvSnapshot? {
    if (isUsingMpvEngine()) {
        val view = mpvView ?: return null
        val started = hasRenderedFirstFrame
        val cacheMs = (view.demuxerCacheDurationSec() * 1000.0).toLong()
        val positionMs = view.currentPositionMs().coerceAtLeast(0L)
        val waiting = view.isPausedForCacheNow() || view.isCoreIdleNow()
        return LiveTvSnapshot(
            started = started,
            playing = started && view.isPlayingNow() && !waiting,
            stalled = started && !userPausedManually && waiting && !view.isEofReached(),
            ended = started && !userPausedManually && view.isEofReached(),
            bufferedMarkerMs = positionMs + cacheMs,
            positionMs = positionMs
        )
    }
    val player = _exoPlayer ?: return null
    val started = hasRenderedFirstFrame
    val state = player.playbackState
    return LiveTvSnapshot(
        started = started,
        playing = started && player.isPlaying,
        stalled = started && player.playWhenReady && state == Player.STATE_BUFFERING,
        ended = started && state == Player.STATE_ENDED,
        bufferedMarkerMs = player.bufferedPosition.takeIf { it != C.TIME_UNSET } ?: 0L,
        positionMs = player.currentPosition.coerceAtLeast(0L)
    )
}
