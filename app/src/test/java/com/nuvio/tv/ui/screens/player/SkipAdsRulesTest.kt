package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.DvrAdBreak
import com.nuvio.tv.data.repository.SkipInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipAdsRulesTest {

    private val breaks = listOf(DvrAdBreak(180.5, 303.2), DvrAdBreak(482.5, 574.6))

    @Test
    fun breaksBecomeSkipAdTimes() {
        val times = SkipAdsRules.intervals(breaks)
        assertEquals(
            listOf(SkipInterval(180.5, 303.2, "ad", "rctv-dvr"), SkipInterval(482.5, 574.6, "ad", "rctv-dvr")),
            times
        )
        // The button shows while the break plays, not before it nor once the show is back.
        assertEquals(null, findActiveSkipInterval(times, 180_000L))
        assertEquals(times[0], findActiveSkipInterval(times, 181_000L))
        assertEquals(null, findActiveSkipInterval(times, 303_300L))
    }

    @Test
    fun goBackShowsAfterAnAutomaticSkip() {
        val ad = SkipAdsRules.intervals(breaks)[0]
        val back = SkipAdsRules.goBackAfter(ad)
        assertEquals(SkipInterval(303.2, 311.2, "ad-back", "rctv-dvr"), back)
        val times = SkipAdsRules.withGoBack(breaks, back)
        assertEquals(back, findActiveSkipInterval(times, 304_000L))
        assertEquals(null, findActiveSkipInterval(times, 312_000L))
        // An ad break where the chip is comes first.
        val close = listOf(DvrAdBreak(10.0, 40.0), DvrAdBreak(46.0, 80.0))
        val chip = SkipAdsRules.goBackAfter(SkipAdsRules.intervals(close)[0])
        assertEquals("ad", findActiveSkipInterval(SkipAdsRules.withGoBack(close, chip), 47_000L)?.type)
    }

    @Test
    fun onlyAutomaticSkipsByItselfAndOnlyOnce() {
        val ad = SkipAdsRules.intervals(breaks)[0]
        assertTrue(SkipAdsRules.skipsByItself(ad, automatic = true, alreadySkipped = false, positionMs = 181_000L))
        assertFalse(SkipAdsRules.skipsByItself(ad, automatic = false, alreadySkipped = false, positionMs = 181_000L))
        assertFalse(SkipAdsRules.skipsByItself(ad, automatic = true, alreadySkipped = true, positionMs = 181_000L))
        assertFalse(SkipAdsRules.skipsByItself(ad, automatic = true, alreadySkipped = false, positionMs = 179_000L))
        val back = SkipAdsRules.goBackAfter(ad)
        assertFalse(SkipAdsRules.skipsByItself(back, automatic = true, alreadySkipped = false, positionMs = 305_000L))
    }

    @Test
    fun adTimesAreLeftAsTheyAreForThisFile() {
        val times = SkipAdsRules.intervals(breaks)
        assertEquals(times, skipIntervalsForThisFile(times, null))
        assertEquals(null, skipIntervalShownAt(times, 178_000L))
    }
}
