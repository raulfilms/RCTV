package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 29 Dec 2026): forward through a recording, not too fast while held. */
class DvrScrubRatesTest {
    /** A held key as a remote sends it: a press, then a repeat every [gapMs] after [delayMs]. */
    private fun heldFor(ms: Long, gapMs: Long = 50L, delayMs: Long = 400L): Long {
        var moved = DvrScrubRates.deltaForKey(0, true, downTimeMs = 1_000L, eventTimeMs = 1_000L)
        var t = 1_000L + delayMs
        var repeat = 1
        while (t <= 1_000L + ms) {
            moved += DvrScrubRates.deltaForKey(repeat++, true, downTimeMs = 1_000L, eventTimeMs = t)
            t += gapMs
        }
        return moved
    }

    @Test
    fun `a press is 10 seconds, either way`() {
        assertEquals(10_000L, DvrScrubRates.deltaMs(0, forward = true, heldMs = 0L, gapMs = 0L))
        assertEquals(-10_000L, DvrScrubRates.deltaMs(0, forward = false, heldMs = 0L, gapMs = 0L))
    }

    @Test
    fun `held, an hour takes about 20 seconds (it used to take 4)`() {
        val hour = 3_600_000L
        // 20 seconds held moves about an hour...
        val in20 = heldFor(20_000L)
        assertTrue("moved ${in20 / 1000} s", in20 in (hour * 8 / 10)..(hour * 12 / 10))
        // ...and 4 seconds is far from it.
        val in4 = heldFor(4_000L)
        assertTrue("moved ${in4 / 1000} s", in4 < 10 * 60_000L)
    }

    @Test
    fun `the same speed whatever repeats the remote sends`() {
        val fast = heldFor(10_000L, gapMs = 33L)
        val slow = heldFor(10_000L, gapMs = 100L)
        assertTrue("fast ${fast / 1000} s, slow ${slow / 1000} s", kotlin.math.abs(fast - slow) < 90_000L)
    }

    @Test
    fun `it goes faster the longer it's held`() {
        assertEquals(30L, DvrScrubRates.speedFor(500L))
        assertEquals(60L, DvrScrubRates.speedFor(1_500L))
        assertEquals(180L, DvrScrubRates.speedFor(5_000L))
    }
}
