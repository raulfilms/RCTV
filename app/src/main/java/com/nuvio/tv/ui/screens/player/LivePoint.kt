package com.nuvio.tv.ui.screens.player

/**
 * RCTV (owner, 1 Jan 2027: "que el canal tenga 10 segundos de atraso... tú crees que está live, pero
 * siempre tiene esos segundos guardados"; "si está live, no me dice go to live... cuando yo paro para irme
 * a hacer alguna cosa y lo vuelvo a poner, ahí dice go to live"): what's live in a channel through the
 * account's VPS. It always plays some seconds behind now (its reserve, so it doesn't stop), and a stop of
 * its own leaves it a little farther: both are still live. Only the person leaves live: pausing, or moving
 * the timeline back. Go Live (or forward up to there) is live again.
 *
 * Fed about once a second with how far behind now it plays ([tick]). Nothing of Android here (tested).
 */
internal class LivePoint {
    /** How far behind now live plays. */
    var delayMs: Long = RESERVE_MS
        private set

    /** It plays live (the person didn't pause it or move it back). */
    var live: Boolean = true
        private set

    /** When the person last moved it, on [tick]'s clock (it loads again then: not a stop of its own). */
    var movedAtMs: Long = Long.MIN_VALUE / 2
        private set

    private var lastDelayMs: Long? = null
    private var lastAtMs = 0L
    private var openedAtMs: Long? = null
    private var personMoved = false
    private var goingLiveUntilMs = Long.MIN_VALUE / 2

    /**
     * [atMs]: a clock that only goes forward; [behindMs]: how far behind now it plays; [paused]: by the
     * person (never a stop of its own).
     */
    fun tick(atMs: Long, behindMs: Long, paused: Boolean) {
        // Ahead of now: another playlist's position, read while this one opens.
        if (behindMs < -NONSENSE_MS) return
        val before = lastDelayMs
        val openedAt = openedAtMs ?: atMs.also { openedAtMs = it }
        val elapsedMs = atMs - lastAtMs
        lastDelayMs = behindMs
        lastAtMs = atMs
        if (paused) {
            personMoved = true
            return
        }
        if (atMs < goingLiveUntilMs) {
            // Go Live was pressed: until the picture is there, it's live already.
            if (behindMs > delayMs + JUMP_MS) return
            goingLiveUntilMs = Long.MIN_VALUE / 2
            personMoved = false
            settle(behindMs)
            return
        }
        if (before == null || atMs - openedAt < OPENING_MS) {
            // Just opened: wherever it starts is live (its first moments may still be read wrong).
            personMoved = false
            settle(behindMs)
            return
        }
        // A stop of its own leaves it behind by the time it lasted, never more: more is the timeline moved.
        if (behindMs - before > elapsedMs + JUMP_MS) {
            personMoved = true
            movedAtMs = atMs
        }
        if (personMoved) {
            personMoved = false
            if (behindMs > delayMs + SLACK_MS) {
                live = false
                return
            }
        }
        if (!live && behindMs > delayMs + SLACK_MS) return
        settle(behindMs)
    }

    private fun settle(behindMs: Long) {
        // Too far to be called live (Go Live shows): it goes back to the usual reserve.
        live = behindMs <= LONGEST_MS
        if (live) delayMs = behindMs
    }

    /**
     * Go Live: where to, in what the VPS has ([lengthMs], playing at [positionMs]): the reserve before its
     * end when that's forward; after a short pause, just what was paused.
     */
    fun goLive(atMs: Long, positionMs: Long, lengthMs: Long, behindMs: Long): Long {
        val reserve = lengthMs - END_MS
        val target = if (reserve > positionMs + 2_000L) {
            reserve
        } else {
            minOf(positionMs + (behindMs - delayMs).coerceAtLeast(0L), lengthMs - END_NEAREST_MS)
                .coerceAtLeast(positionMs)
        }.coerceAtLeast(0L)
        delayMs = (behindMs - (target - positionMs)).coerceAtMost(LONGEST_MS)
        live = true
        personMoved = false
        goingLiveUntilMs = atMs + GOING_LIVE_MS
        movedAtMs = atMs
        return target
    }

    /** [realTimeMs] on the timeline counts as live ([nowMs]: the clock now). */
    fun isLiveAt(realTimeMs: Long, nowMs: Long): Boolean = realTimeMs >= nowMs - delayMs - SLACK_MS

    companion object {
        /** The reserve asked of the VPS (YouTube TV plays about 30 s behind; the owner asked for 10 to 20). */
        const val RESERVE_MS = 20_000L

        /** The VPS's last piece is about 2 s behind now: [RESERVE_MS] behind now, from its end. */
        const val END_MS = 18_000L

        /** Never closer than this to the VPS's last piece. */
        const val END_NEAREST_MS = 8_000L

        /** Within this much of live is live (a pause of a moment). */
        const val SLACK_MS = 4_000L

        /** Farther than the time that passed by more than this: the timeline was moved. */
        const val JUMP_MS = 3_000L

        /** Its own stops can leave live this far behind; farther, Go Live shows. */
        const val LONGEST_MS = 90_000L

        /** The channel's first moments. */
        const val OPENING_MS = 5_000L

        /** A TV's clock is never this far off. */
        const val NONSENSE_MS = 60_000L

        /** The picture is at the live point within this long after Go Live. */
        const val GOING_LIVE_MS = 8_000L
    }
}
