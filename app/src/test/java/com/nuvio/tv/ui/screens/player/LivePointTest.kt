package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 1 Jan 2027): a channel through the VPS plays some seconds behind and says LIVE; only the person leaves it. */
class LivePointTest {
    private var clock = 1_000_000L
    private var behind = 12_000L
    private val point = LivePoint()

    /** [seconds] of it playing ([stopped]: of it stopped by itself; [paused]: by the person). */
    private fun pass(seconds: Int, stopped: Boolean = false, paused: Boolean = false) = repeat(seconds) {
        clock += 1_000L
        if (stopped || paused) behind += 1_000L
        point.tick(clock, behind, paused)
    }

    @Test
    fun `it opens live, however far behind it starts`() {
        pass(60)
        assertTrue(point.live)
        assertEquals(12_000L, point.delayMs)
    }

    @Test
    fun `a stop of its own is still live`() {
        pass(20)
        pass(9, stopped = true)
        pass(20)
        pass(12, stopped = true)
        pass(20)
        assertTrue(point.live)
        assertEquals(33_000L, point.delayMs)
        assertTrue(point.isLiveAt(5_000_000L - 33_000L, 5_000_000L))
        assertFalse(point.isLiveAt(5_000_000L - 43_000L, 5_000_000L))
    }

    @Test
    fun `paused by the person, it isn't live anymore`() {
        pass(20)
        pass(30, paused = true)
        pass(1)
        assertFalse(point.live)
        // What it's behind live is what was paused.
        assertEquals(30_000L, behind - point.delayMs)
        // A stop after that doesn't make it live.
        pass(5, stopped = true)
        pass(30)
        assertFalse(point.live)
        assertEquals(12_000L, point.delayMs)
    }

    @Test
    fun `a pause of a moment is still live`() {
        pass(20)
        pass(3, paused = true)
        pass(5)
        assertTrue(point.live)
        assertEquals(15_000L, point.delayMs)
    }

    @Test
    fun `moved back on the timeline, it isn't live`() {
        pass(20)
        behind += 10_000L
        pass(1)
        assertFalse(point.live)
        assertEquals(clock, point.movedAtMs)
        // Forward up to live: live.
        behind -= 9_000L
        pass(1)
        assertTrue(point.live)
    }

    @Test
    fun `Go Live keeps its seconds of reserve`() {
        pass(20)
        behind += 600_000L
        pass(5)
        assertFalse(point.live)
        val length = 3_600_000L
        val position = length + 2_000L - behind
        val target = point.goLive(clock, position, length, behind)
        assertEquals(length - LivePoint.END_MS, target)
        assertTrue(point.live)
        // Until it's there, live all the same; then it settles there.
        pass(2)
        assertTrue(point.live)
        behind -= target - position
        pass(20)
        assertTrue(point.live)
        assertEquals(LivePoint.RESERVE_MS, point.delayMs)
    }

    @Test
    fun `Go Live after a short pause goes forward only what was paused, never back`() {
        pass(20)
        pass(6, paused = true)
        pass(1)
        assertFalse(point.live)
        val length = 600_000L
        val position = length + 2_000L - behind
        val target = point.goLive(clock, position, length, behind)
        assertEquals(position + 6_000L, target)
        behind -= target - position
        pass(20)
        assertTrue(point.live)
        assertEquals(12_000L, point.delayMs)
    }

    @Test
    fun `too far behind by its own stops, Go Live shows`() {
        pass(20)
        pass(100, stopped = true)
        pass(3)
        assertFalse(point.live)
        assertTrue(point.delayMs <= LivePoint.LONGEST_MS)
    }

    @Test
    fun `another channel's position read while this one opens changes nothing`() {
        point.tick(clock, -3_000_000L, false)
        clock += 1_000L
        point.tick(clock, 3_500_000L, false)
        pass(20)
        assertTrue(point.live)
        assertEquals(12_000L, point.delayMs)
    }

    @Test
    fun `a stop is how long it was, its reserve before and what the VPS had ready`() {
        val stops = LiveStopWatch()
        // Opening isn't a stop.
        assertNull(stops.tick(0, playing = false, buffering = true, expected = false, aheadMs = 0, readyMs = 0))
        for (s in 1..30) assertNull(stops.tick(s * 1_000L, true, false, false, aheadMs = 11_000L - s * 300L, readyMs = 4_000))
        assertEquals(29_000L, stops.playingWellMs(30_000))
        assertNull(stops.tick(31_000, false, true, false, 0, 8_000))
        assertNull(stops.tick(33_000, false, true, false, 2_000, 14_000))
        val stop = stops.tick(36_000, true, false, false, 8_000, 9_000)
        assertNotNull(stop)
        assertEquals(LiveStopWatch.Stop(5_000, 10_700, 14_000), stop)
        assertEquals(0L, stops.playingWellMs(36_000))
        // Loading after the person moved or paused it isn't one.
        assertNull(stops.tick(37_000, false, true, true, 0, 0))
        assertNull(stops.tick(40_000, true, false, false, 9_000, 0))
    }
}
