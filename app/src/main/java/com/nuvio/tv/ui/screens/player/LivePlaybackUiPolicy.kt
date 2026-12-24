package com.nuvio.tv.ui.screens.player

/**
 * Live TV and VOD both commonly use HLS (.m3u8). The URL is not a reliable
 * discriminator. Use the player's live-window signal (ExoPlayer
 * [androidx.media3.common.Player.isCurrentMediaItemLive], or MPV unseekable)
 * plus the Stremio catalog type `channel`.
 *
 * Do not treat `tv` as live: in this app it is the series synonym.
 */
object LivePlaybackUiPolicy {
    fun isLiveContentType(contentType: String?): Boolean {
        return contentType.equals("channel", ignoreCase = true)
    }

    /**
     * RCTV: what the Live TV guide, sports channels and live events open the player with. Some
     * are replays, so the player's own live signal still decides seeking and the timeline.
     */
    fun isLiveTvContentType(contentType: String?): Boolean {
        return isLiveContentType(contentType) || contentType.equals("live", ignoreCase = true)
    }

    /**
     * RCTV Cloud DVR: what the player's live signal counts for. A recording playing ([recordingPlaying]:
     * the movies' DVR player, or a recording or catch-up in the live TV player) is a video, also while
     * it's still being recorded (its playlist looks live to the player): back, forward, pause. RCTV
     * (owner, 23 Dec 2026: "no me está dando para adelante ni para atrás… lo mismo que antes"): since
     * recordings play in the live TV player (22 Dec), that player's recordings counted as live and
     * every move was refused.
     */
    fun playerLiveSignal(playerReportsLive: Boolean, recordingPlaying: Boolean): Boolean =
        playerReportsLive && !recordingPlaying

    fun nextLiveLatch(playerReportsLive: Boolean, previouslyLatched: Boolean): Boolean {
        return previouslyLatched || playerReportsLive
    }

    fun isLivePlayback(
        playerReportsLive: Boolean,
        contentType: String?,
        latchedLive: Boolean = false
    ): Boolean {
        return latchedLive ||
            playerReportsLive ||
            isLiveContentType(contentType)
    }
}

/** Accumulates wall-clock time spent actually playing a live stream. */
class LivePlaybackWatchClock {
    private var accumulatedMs = 0L
    private var segmentStartedAtElapsedMs: Long? = null

    fun reset() {
        accumulatedMs = 0L
        segmentStartedAtElapsedMs = null
    }

    fun watchedDurationMs(
        isLive: Boolean,
        isPlaying: Boolean,
        nowElapsedMs: Long
    ): Long {
        if (!isLive) {
            if (accumulatedMs != 0L || segmentStartedAtElapsedMs != null) {
                reset()
            }
            return 0L
        }
        if (isPlaying) {
            if (segmentStartedAtElapsedMs == null) {
                segmentStartedAtElapsedMs = nowElapsedMs
            }
        } else {
            val started = segmentStartedAtElapsedMs
            if (started != null) {
                accumulatedMs += (nowElapsedMs - started).coerceAtLeast(0L)
                segmentStartedAtElapsedMs = null
            }
        }
        val running = segmentStartedAtElapsedMs
            ?.let { (nowElapsedMs - it).coerceAtLeast(0L) }
            ?: 0L
        return accumulatedMs + running
    }
}
