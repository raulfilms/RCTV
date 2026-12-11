package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipIntroVisibilityRulesTest {

    private val intro = SkipInterval(
        startTime = 10.0,
        endTime = 70.0,
        type = "intro",
        provider = "introdb",
    )

    private val intervals = listOf(intro)

    // ── Interval matching (ViewModel) ──────────────────────────────────────

    @Test
    fun `interval is inactive before start`() {
        assertNull(nextActiveSkipInterval(intervals, positionMs = 9_999L))
    }

    @Test
    fun `interval is active at start boundary`() {
        assertEquals(intro, nextActiveSkipInterval(intervals, positionMs = 10_000L))
    }

    @Test
    fun `interval stays active through mid segment`() {
        assertEquals(intro, nextActiveSkipInterval(intervals, positionMs = 40_000L))
    }

    @Test
    fun `interval stays active in the final half-second of the segment`() {
        assertNotNull(nextActiveSkipInterval(intervals, positionMs = 69_600L))
        assertEquals(intro, nextActiveSkipInterval(intervals, positionMs = 69_999L))
    }

    @Test
    fun `interval clears exactly at endTime`() {
        assertNull(nextActiveSkipInterval(intervals, positionMs = 70_000L))
        assertNull(nextActiveSkipInterval(intervals, positionMs = 120_000L))
    }

    @Test
    fun `empty intervals always resolve to null`() {
        assertNull(nextActiveSkipInterval(emptyList(), positionMs = 30_000L))
    }

    @Test
    fun `state transition clears previous active when playhead exits`() {
        val whileInside = nextActiveSkipInterval(intervals, positionMs = 30_000L)
        assertEquals(intro, whileInside)

        val afterExit = nextActiveSkipInterval(intervals, positionMs = 70_000L)
        assertNull(
            "activeSkipInterval must become null once playhead leaves the segment",
            afterExit,
        )
    }

    // ── Button visibility (SkipIntroButton) ────────────────────────────────

    @Test
    fun `button visible when interval active and not dismissed or auto-hidden`() {
        assertTrue(
            isSkipIntroButtonVisible(
                hasActiveInterval = true,
                dismissed = false,
                controlsVisible = false,
                autoHidden = false,
            )
        )
    }

    @Test
    fun `button auto-hides after timeout while controls are hidden`() {
        assertFalse(
            isSkipIntroButtonVisible(
                hasActiveInterval = true,
                dismissed = false,
                controlsVisible = false,
                autoHidden = true,
            )
        )
    }

    @Test
    fun `auto-hidden button reappears only while controls are visible`() {
        assertTrue(
            isSkipIntroButtonVisible(
                hasActiveInterval = true,
                dismissed = false,
                controlsVisible = true,
                autoHidden = true,
            )
        )
        assertFalse(
            isSkipIntroButtonVisible(
                hasActiveInterval = true,
                dismissed = false,
                controlsVisible = false,
                autoHidden = true,
            )
        )
    }

    @Test
    fun `manually dismissed button stays hidden until controls are shown`() {
        assertFalse(
            isSkipIntroButtonVisible(
                hasActiveInterval = true,
                dismissed = true,
                controlsVisible = false,
                autoHidden = false,
            )
        )
        assertTrue(
            isSkipIntroButtonVisible(
                hasActiveInterval = true,
                dismissed = true,
                controlsVisible = true,
                autoHidden = false,
            )
        )
    }

    @Test
    fun `no active interval means button is never visible`() {
        assertFalse(
            isSkipIntroButtonVisible(
                hasActiveInterval = false,
                dismissed = false,
                controlsVisible = true,
                autoHidden = false,
            )
        )
        assertFalse(
            isSkipIntroButtonVisible(
                hasActiveInterval = false,
                dismissed = false,
                controlsVisible = false,
                autoHidden = false,
            )
        )
    }

    @Test
    fun `after interval clears auto-hidden state cannot keep button on screen`() {
        assertFalse(
            isSkipIntroButtonVisible(
                hasActiveInterval = false,
                dismissed = false,
                controlsVisible = false,
                autoHidden = false,
            )
        )
    }

    // ── Focus while overlays open (#2874) ─────────────────────────────────

    @Test
    fun `skip intro can accept focus when subtitle overlay is closed`() {
        assertTrue(isSkipIntroCanFocus(subtitleOverlayVisible = false))
    }

    @Test
    fun `skip intro cannot accept focus while subtitle selection overlay is open`() {
        // DPAD_DOWN past the last subtitle card must not escape onto Skip Intro.
        assertFalse(isSkipIntroCanFocus(subtitleOverlayVisible = true))
    }

    // ── Auto-hide countdown ────────────────────────────────────────────────

    @Test
    fun `auto-hide remaining duration is full timeout at progress zero`() {
        assertEquals(
            SKIP_INTRO_AUTO_HIDE_TIMEOUT_MS,
            skipIntroAutoHideRemainingMs(progress = 0f),
        )
    }

    @Test
    fun `auto-hide remaining duration halves at mid progress`() {
        assertEquals(5_000, skipIntroAutoHideRemainingMs(progress = 0.5f))
    }

    @Test
    fun `auto-hide remaining duration collapses to 1ms when progress already complete`() {
        assertEquals(1, skipIntroAutoHideRemainingMs(progress = 1f))
    }

    // ── RCTV (owner): intro times fitted to this file ──────────────────────

    private val ncisIntro = SkipInterval(startTime = 119.0, endTime = 148.0, type = "intro", provider = "introdb")

    @Test
    fun `an intro lands half a second before its end`() {
        val fitted = skipIntervalsForThisFile(listOf(ncisIntro), null).single()
        assertEquals(119.0, fitted.startTime, 0.0)
        assertEquals(147.5, fitted.endTime, 0.0)
    }

    @Test
    fun `a short title card gets no Skip Intro`() {
        assertTrue(skipIntervalsForThisFile(listOf(SkipInterval(60.0, 66.0, "intro", "introdb")), null).isEmpty())
    }

    @Test
    fun `an 18 second intro keeps its Skip Intro`() {
        assertEquals(1, skipIntervalsForThisFile(listOf(SkipInterval(66.0, 84.0, "intro", "introdb")), null).size)
    }

    @Test
    fun `the cold open's last lines move the Skip after them`() {
        val lines = listOf(110.0..118.5, 119.5..122.0, 123.0..125.0)
        val fitted = skipIntervalsForThisFile(listOf(ncisIntro), lines).single()
        assertEquals(125.3, fitted.startTime, 1e-9)
        assertEquals(147.5, fitted.endTime, 1e-9)
    }

    @Test
    fun `act one's first lines move the landing before them`() {
        val lines = listOf(141.0..143.0, 144.0..146.0, 150.0..153.0)
        val fitted = skipIntervalsForThisFile(listOf(ncisIntro), lines).single()
        assertEquals(119.0, fitted.startTime, 1e-9)
        assertEquals(140.5, fitted.endTime, 1e-9)
    }

    @Test
    fun `lyrics all through the intro leave its times as they are`() {
        val lines = listOf(121.0..124.0, 130.0..133.0, 139.0..142.0, 145.0..147.0)
        val fitted = skipIntervalsForThisFile(listOf(ncisIntro), lines).single()
        assertEquals(119.0, fitted.startTime, 0.0)
        assertEquals(147.5, fitted.endTime, 0.0)
    }

    @Test
    fun `a recap only gets the landing margin and an outro is untouched`() {
        val recap = SkipInterval(0.0, 43.0, "recap", "introdb")
        val outro = SkipInterval(1185.0, 1212.0, "outro", "introdb")
        val fitted = skipIntervalsForThisFile(listOf(recap, outro), listOf(1.0..40.0, 1190.0..1195.0))
        assertEquals(42.5, fitted[0].endTime, 0.0)
        assertEquals(outro, fitted[1])
    }

    @Test
    fun `nothing is active once the skip landed`() {
        val fitted = skipIntervalsForThisFile(listOf(ncisIntro), null)
        assertNull(findActiveSkipInterval(fitted, positionMs = 147_500L))
        assertNotNull(findActiveSkipInterval(fitted, positionMs = 147_400L))
    }

    // ── RCTV (owner: Young Sheldon): Skip Intro a few seconds before the intro ──────

    @Test
    fun `a 13 second intro keeps its Skip Intro`() {
        assertEquals(1, skipIntervalsForThisFile(listOf(SkipInterval(66.0, 79.0, "intro", "introdb")), null).size)
    }

    @Test
    fun `the intro's button shows three seconds before it starts`() {
        val ys = SkipInterval(104.75, 120.625, "intro", "theintrodb+skipdb")
        assertNull(skipIntervalShownAt(listOf(ys), positionMs = 101_700L))
        assertEquals(ys, skipIntervalShownAt(listOf(ys), positionMs = 101_750L))
        assertEquals(ys, skipIntervalShownAt(listOf(ys), positionMs = 110_000L))
        assertNull(skipIntervalShownAt(listOf(ys), positionMs = 120_625L))
    }

    @Test
    fun `a recap's button doesn't show early`() {
        val recap = SkipInterval(10.0, 40.0, "recap", "introdb")
        assertNull(skipIntervalShownAt(listOf(recap), positionMs = 8_000L))
    }
}
