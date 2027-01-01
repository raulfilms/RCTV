package com.nuvio.tv.ui.screens.player

/**
 * RCTV time-shift (owner, 1 Jan 2027: "se está parando mucho y no entiendo por qué"): a channel through the
 * VPS that stops by itself and goes on: when it does, how long it was stopped and what it had. Fed about
 * once a second; nothing of Android here (tested).
 */
internal class LiveStopWatch {
    /**
     * [aheadBeforeMs]: the most the TV had loaded in its last minute playing (its reserve); [readyMs]: what the
     * VPS had that hadn't reached the TV, at most (much: the internet is slow; little: the channel stopped).
     */
    data class Stop(val lengthMs: Long, val aheadBeforeMs: Long, val readyMs: Long)

    private var played = false
    private var stoppedAtMs: Long? = null
    private var playingSinceMs: Long? = null
    private val ahead = ArrayDeque<Long>()
    private var readyMs = 0L

    /** A stop that just ended, else null. [expected]: loading the person caused (paused, moved). */
    fun tick(atMs: Long, playing: Boolean, buffering: Boolean, expected: Boolean, aheadMs: Long, readyMs: Long): Stop? {
        if (expected) {
            stoppedAtMs = null
            playingSinceMs = null
            return null
        }
        if (playing) {
            val since = stoppedAtMs
            stoppedAtMs = null
            played = true
            if (playingSinceMs == null) playingSinceMs = atMs
            val stop = since?.let { Stop(atMs - it, ahead.maxOrNull() ?: 0L, this.readyMs) }
            if (stop != null) ahead.clear()
            ahead.addLast(aheadMs)
            if (ahead.size > LAST_TICKS) ahead.removeFirst()
            return stop
        }
        if (buffering && played) {
            playingSinceMs = null
            if (stoppedAtMs == null) {
                stoppedAtMs = atMs
                this.readyMs = 0L
            }
            this.readyMs = maxOf(this.readyMs, readyMs)
        }
        return null
    }

    /** How long it has played with no stop. */
    fun playingWellMs(atMs: Long): Long = playingSinceMs?.let { atMs - it } ?: 0L

    companion object {
        /** A minute, one each second. */
        private const val LAST_TICKS = 60

        /** After the timeline is moved, loading this long is normal. */
        const val AFTER_MOVE_MS = 15_000L
    }
}
