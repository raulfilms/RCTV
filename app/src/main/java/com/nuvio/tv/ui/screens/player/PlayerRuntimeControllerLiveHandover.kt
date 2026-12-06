package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.core.diagnostics.LiveStopNotes
import com.nuvio.tv.data.trailer.InAppYouTubeExtractor
import com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions
import com.nuvio.tv.ui.screens.livetv.LiveVersionScores
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * RCTV (owner: "Cambio sin pausa"): the live watchdog's part for a stall handed over to a fresh
 * connection ([LiveHandover]). Called once a second; true when the handover takes care of this
 * second (the usual stall reconnect waits). With the switch off, or on mpv, or on an HLS channel,
 * it never starts one and the watchdog works exactly as before.
 *
 * How: video stops arriving for longer than the channel's usual pauses while the picture still has
 * some saved → the stalled connection is closed and a fresh one opens behind the saved video (RCTV,
 * owner's rule: never two connections at once, on any account) → when the saved video is about to
 * run out (or the picture already stopped, or the memory for it is nearly full), the player starts
 * again on the fresh connection, the last picture held on screen meanwhile (no loading screen). If
 * the fresh one fails or takes too long, the usual reconnect does its job. A channel that keeps
 * stalling moves to its other version, if the provider has one.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.liveHandoverTick(
    started: Boolean,
    playing: Boolean,
    stalled: Boolean,
    markerMs: Long,
    positionMs: Long
): Boolean {
    val now = SystemClock.elapsedRealtime()
    val watch = LiveHandover.watch
    val key = LiveTvChannelVersions.channelKey(currentStreamUrl)
    if (watch.channelKey != key) {
        LiveHandover.abandon()
        watch.reset(key)
    }

    // The player moved to the fresh connection: its first picture says how long the last one was held.
    if (watch.swappedAtMs > 0L) {
        val sinceSwapMs = now - watch.swappedAtMs
        if (started && playing) {
            // Playing without having taken the fresh connection (the switch went off meanwhile):
            // nothing of it is kept.
            val freshUsed = !LiveHandover.handedButNotTaken()
            if (!freshUsed) LiveHandover.abandon()
            LiveStopNotes.note(
                outcome = LiveStopNotes.SEAMLESS,
                channel = _uiState.value.title,
                details = mapOf("picture_held_ms" to sinceSwapMs.toString(), "fresh_used" to freshUsed.toString()) +
                    watch.lastDetails
            )
            Log.i(PlayerRuntimeController.TAG, "LIVE_HANDOVER: picture back after ${sinceSwapMs}ms")
            watch.swappedAtMs = 0L
        } else if (sinceSwapMs > PICTURE_BACK_WAIT_MS) {
            // The player didn't start on it (the switch turned off since, a failure): the usual
            // watchdog goes on, and nothing of the fresh connection is kept.
            if (LiveHandover.handedButNotTaken()) LiveHandover.abandon()
            LiveStopNotes.note(
                outcome = LiveStopNotes.SEAMLESS_NO_PICTURE,
                channel = _uiState.value.title,
                details = watch.lastDetails
            )
            watch.swappedAtMs = 0L
        }
    }
    if (!started) return false

    // Handed to the new player already: not a handover going on (the new player takes it, or it's dropped).
    val fresh = LiveHandover.prefetchNow()?.takeIf { !LiveHandover.handedButNotTaken() }
    val aheadMs = markerMs - positionMs
    when {
        // Another player's timeline (rebuilt): its video is counted from here.
        watch.lastMarkerMs >= 0 && markerMs < watch.lastMarkerMs - TIMELINE_RESTART_MS -> {
            watch.lastMarkerMs = markerMs
            watch.lastGrowthAtMs = now
        }
        markerMs > watch.lastMarkerMs ->
            watch.noteGrowth(markerMs, now, countGap = playing && fresh == null && watch.lastMarkerMs >= 0)
        // Paused, or a buffer this full (the player rests): no wait for new video counts.
        watch.lastGrowthAtMs == 0L || !playing || aheadMs >= LiveTvPlaybackTuning.MIN_BUFFER_MS ->
            watch.lastGrowthAtMs = now
    }

    if (fresh == null) {
        if (!playing || !seamlessAvailable()) return false
        // The channel's usual pauses between new video are learned first (a server sending it in
        // pieces every few seconds isn't stalling).
        if (watch.normalGapsMs.size < MIN_LEARNED_GAPS) return false
        val noDataMs = now - watch.lastGrowthAtMs
        if (noDataMs < watch.stallThresholdMs() || aheadMs < MIN_AHEAD_TO_HAND_OVER_MS) return false
        // A buffer this full isn't asked for more (the player rests): no new video is no stall.
        if (aheadMs >= LiveTvPlaybackTuning.MIN_BUFFER_MS) return false
        startLiveHandover("no new video for ${noDataMs}ms", aheadMs, markerMs, now)
        return true
    }

    // A handover is on.
    val elapsedMs = now - watch.startedAtMs
    return when {
        fresh.failed -> {
            giveUpHandover("fresh connection failed", stalled, elapsedMs)
            stalled
        }
        fresh.ready && (stalled || aheadMs <= SWAP_AHEAD_MS || fresh.nearlyFull) -> {
            swapToFreshConnection(aheadMs, fresh, now)
            true
        }
        // Ready, it waits for the saved video to end however long that takes; not ready this long: given up.
        !fresh.ready && elapsedMs >= HANDOVER_GIVE_UP_MS -> {
            giveUpHandover("fresh connection too slow", stalled, elapsedMs)
            stalled
        }
        else -> true
    }
}

/**
 * RCTV: the video still arrives but too slowly to keep up ("running dry"): with the switch on, a
 * fresh connection behind the picture instead of a reconnect that stops it. False: the usual way.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.tryLiveHandoverRunningDry(aheadMs: Long, markerMs: Long): Boolean {
    if (LiveHandover.prefetchNow() != null || !seamlessAvailable()) return false
    startLiveHandover("running dry, ${aheadMs}ms left", aheadMs, markerMs, SystemClock.elapsedRealtime())
    return true
}

/** The switch is on and built this channel's stream (an own stream on ExoPlayer, not a recording). */
private fun PlayerRuntimeController.seamlessAvailable(): Boolean =
    !isUsingMpvEngine() &&
        !liveRecordingPlayback &&
        LiveSeamlessSwitch.isOn(context) &&
        LiveHandover.isBuiltFor(currentStreamUrl)

@androidx.annotation.OptIn(UnstableApi::class)
private fun PlayerRuntimeController.startLiveHandover(reason: String, aheadMs: Long, markerMs: Long, now: Long) {
    val watch = LiveHandover.watch
    // RCTV (owner): the version that stopped is remembered, even with the stop hidden.
    LiveVersionScores.stopped(context, currentStreamUrl)
    while (watch.recentStartsMs.isNotEmpty() && now - watch.recentStartsMs.first() > FREQUENT_WINDOW_MS) {
        watch.recentStartsMs.removeFirst()
    }
    // RCTV (owner): a channel that keeps stalling moves to its other version (the provider has it
    // twice): one as good as the one it opened with first, a lower one only when those failed.
    val otherVersion = if (watch.recentStartsMs.size >= FREQUENT_COUNT) LiveVersionScores.nextVersion(context, currentStreamUrl) else null
    val target = otherVersion?.let { PlayerMediaSourceFactory.normalizePlaybackRequest(it, emptyMap()) }
    val targetUrl = target?.url ?: currentStreamUrl
    val targetHeaders = target?.headers ?: currentHeaders
    // RCTV (owner's rule): never two connections at once, on any account: the stalled one closes
    // first, then the fresh one opens behind the saved video.
    val closeFirst = true
    val dispatcher = okhttp3.Dispatcher()
    val factory = PlayerPlaybackNetworking.createLiveDataSourceFactory(
        context,
        PlayerMediaSourceFactory.sanitizeHeaders(targetHeaders),
        targetUrl.toHttpUrlOrNull(),
        dispatcher
    )
    val capBytes = if (InAppYouTubeExtractor.smallTv) SMALL_TV_CAP_BYTES else CAP_BYTES
    val fresh = LivePrefetch(targetUrl, factory, { dispatcher.cancelAll() }, capBytes)
    watch.startedAtMs = now
    watch.target = targetUrl
    watch.targetHeaders = targetHeaders
    watch.reason = reason
    watch.aheadAtStartMs = aheadMs
    watch.markerAtStartMs = markerMs
    watch.closedFirst = closeFirst
    watch.toOtherVersion = otherVersion != null
    watch.recentStartsMs.addLast(now)
    // Never the address: it carries the IPTV login.
    Log.w(
        PlayerRuntimeController.TAG,
        "LIVE_HANDOVER: start, ${aheadMs}ms saved, $reason " +
            "(usual pause ${watch.normalGapsMs.maxOrNull() ?: 0}ms), closeFirst=$closeFirst otherVersion=${otherVersion != null}"
    )
    LiveHandover.start(fresh, closeFirst)
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun PlayerRuntimeController.swapToFreshConnection(aheadMs: Long, fresh: LivePrefetch, now: Long) {
    val watch = LiveHandover.watch
    val targetUrl = watch.target ?: currentStreamUrl
    val targetHeaders = watch.targetHeaders ?: currentHeaders
    watch.lastDetails = watch.details(aheadMs, fresh) + ("handover_ms" to (now - watch.startedAtMs).toString())
    Log.i(
        PlayerRuntimeController.TAG,
        "LIVE_HANDOVER: switching with ${aheadMs}ms saved left, ${fresh.pipe.buffered / 1024} KB fresh"
    )
    LiveHandover.handTo(targetUrl)
    watch.swappedAtMs = now
    watch.clearHandover()
    errorRetryJob?.cancel()
    errorRetryJob = scope.launch {
        // The picture on screen stays there until the fresh connection's first one (no loading screen).
        val frozen = if (hasRenderedFirstFrame) LiveSwitchFrame.grab(exoPlayerView) else null
        var frozenHandedOver = false
        try {
            if (frozen != null) {
                liveSwitchFrame.value = frozen
                delay(LIVE_SWITCH_FRAME_SHOW_MS)
            }
            if (targetUrl != currentStreamUrl) {
                currentStreamUrl = targetUrl
                currentHeaders = targetHeaders
                currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
                    url = targetUrl,
                    filename = null,
                    responseHeaders = emptyMap()
                )
                currentStreamResponseHeaders = emptyMap()
                currentStreamCacheKey = null
                _uiState.update { it.copy(currentStreamUrl = targetUrl) }
            }
            val paused = userPausedManually
            releasePlayer(flushPlaybackState = false)
            if (frozen != null) {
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

/** The fresh connection didn't make it: the usual reconnect takes over (at once if the picture stopped). */
private fun PlayerRuntimeController.giveUpHandover(why: String, stalled: Boolean, elapsedMs: Long) {
    val watch = LiveHandover.watch
    Log.w(PlayerRuntimeController.TAG, "LIVE_HANDOVER: gave up ($why after ${elapsedMs}ms)")
    LiveStopNotes.note(
        outcome = LiveStopNotes.SEAMLESS_FAILED,
        channel = _uiState.value.title,
        details = mapOf(
            "why" to why,
            "after_ms" to elapsedMs.toString(),
            "saved_at_start_ms" to watch.aheadAtStartMs.toString(),
            "closed_first" to watch.closedFirst.toString()
        )
    )
    LiveHandover.abandon()
    watch.clearHandover()
    if (stalled) reconnectLiveTv(reason = "handover gave up: $why")
}

/** Usual pauses seen on the channel before a stall can be told from them. */
private const val MIN_LEARNED_GAPS = 4
/** The picture's timeline went back this much: another player (rebuilt), counted afresh. */
private const val TIMELINE_RESTART_MS = 1_000L
/** Below this much saved video a fresh connection can't come in time: the usual reconnect. */
private const val MIN_AHEAD_TO_HAND_OVER_MS = 2_500L
/** The player moves to the fresh connection with this much saved video left (the watchdog looks once a second). */
private const val SWAP_AHEAD_MS = 1_500L
/** A fresh connection that isn't ready by then is given up. */
private const val HANDOVER_GIVE_UP_MS = 15_000L
/** The fresh connection's first picture is waited for this long. */
private const val PICTURE_BACK_WAIT_MS = 12_000L
/** This many handovers within [FREQUENT_WINDOW_MS]: the next goes to the channel's other version. */
private const val FREQUENT_COUNT = 2
private const val FREQUENT_WINDOW_MS = 5 * 60_000L
/** Memory for what the fresh connection brings before the player takes it. */
private const val CAP_BYTES = 24L * 1024 * 1024
private const val SMALL_TV_CAP_BYTES = 12L * 1024 * 1024
