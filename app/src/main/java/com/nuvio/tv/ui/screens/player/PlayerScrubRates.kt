package com.nuvio.tv.ui.screens.player

/**
 * Scrub / seek step sizes for remote D-pad and media keys.
 *
 * Android TV remotes fire repeated ACTION_DOWN events while a direction
 * key is held (`KeyEvent.repeatCount` increases). Mapping that count to
 * progressively larger steps makes long holds scrub faster without changing
 * the feel of a single tap.
 */
object PlayerScrubRates {
    const val STEP_SHORT_MS = 10_000L
    const val STEP_MEDIUM_MS = 20_000L
    const val STEP_LONG_MS = 30_000L
    const val STEP_VERY_LONG_MS = 60_000L

    private const val MEDIUM_REPEAT_THRESHOLD = 3
    private const val LONG_REPEAT_THRESHOLD = 8
    private const val VERY_LONG_REPEAT_THRESHOLD = 15

    /**
     * Returns the seek delta magnitude (always positive) for the given key
     * repeat count. Callers apply the sign for forward / backward.
     */
    fun stepMsForKeyRepeat(repeatCount: Int): Long {
        val count = repeatCount.coerceAtLeast(0)
        return when {
            count >= VERY_LONG_REPEAT_THRESHOLD -> STEP_VERY_LONG_MS
            count >= LONG_REPEAT_THRESHOLD -> STEP_LONG_MS
            count >= MEDIUM_REPEAT_THRESHOLD -> STEP_MEDIUM_MS
            else -> STEP_SHORT_MS
        }
    }

    /** Signed delta for a left/rewind (negative) or right/forward (positive) scrub. */
    fun deltaMsForKeyRepeat(repeatCount: Int, forward: Boolean): Long {
        val step = stepMsForKeyRepeat(repeatCount)
        return if (forward) step else -step
    }
}

/**
 * RCTV (owner, 29 Dec 2026, his mother with The Five: held forward, it reached the end in a few
 * seconds): back and forward through a recording (the DVR). A press moves 10 seconds; held, it goes
 * faster by how long it's held, not by how many repeats the remote sends: about 30 seconds of video
 * a second at first, a minute a second after 1 s, 3 minutes a second after 3 s (an hour in about
 * 20 seconds), so it can be let go where it's wanted.
 */
object DvrScrubRates {
    const val STEP_MS = 10_000L
    private const val FAST_AFTER_MS = 1_000L
    private const val FASTEST_AFTER_MS = 3_000L
    private const val SPEED_START = 30L
    private const val SPEED_FAST = 60L
    private const val SPEED_FASTEST = 180L
    // The time a repeat stands for, at most (a remote that sends few repeats doesn't jump far).
    private const val MAX_REPEAT_GAP_MS = 250L
    private const val MIN_REPEAT_GAP_MS = 20L

    /** Video seconds moved per second held, after [heldMs]. */
    fun speedFor(heldMs: Long): Long = when {
        heldMs >= FASTEST_AFTER_MS -> SPEED_FASTEST
        heldMs >= FAST_AFTER_MS -> SPEED_FAST
        else -> SPEED_START
    }

    /**
     * The signed move for one key event: [repeatCount] 0 is a press (10 s); a repeat moves the held
     * speed for the time since the last event ([gapMs]), held for [heldMs].
     */
    fun deltaMs(repeatCount: Int, forward: Boolean, heldMs: Long, gapMs: Long): Long {
        val magnitude = if (repeatCount <= 0) {
            STEP_MS
        } else {
            val gap = gapMs.coerceIn(MIN_REPEAT_GAP_MS, MAX_REPEAT_GAP_MS)
            (speedFor(heldMs) * gap).coerceAtLeast(1_000L)
        }
        return if (forward) magnitude else -magnitude
    }

    private var lastDownMs = -1L
    private var lastEventMs = 0L

    /** [deltaMs] for a key event of the remote (its press time and this event's time, uptime ms). */
    fun deltaForKey(repeatCount: Int, forward: Boolean, downTimeMs: Long, eventTimeMs: Long): Long {
        val gap = if (downTimeMs == lastDownMs) eventTimeMs - lastEventMs else MAX_REPEAT_GAP_MS
        lastDownMs = downTimeMs
        lastEventMs = eventTimeMs
        return deltaMs(repeatCount, forward, heldMs = eventTimeMs - downTimeMs, gapMs = gap)
    }

    /** [deltaForKey] for an Android key event. */
    fun deltaForKey(event: android.view.KeyEvent, forward: Boolean): Long =
        deltaForKey(event.repeatCount, forward, event.downTime, event.eventTime)
}
