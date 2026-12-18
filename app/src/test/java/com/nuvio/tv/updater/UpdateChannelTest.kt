package com.nuvio.tv.updater

import org.junit.Assert.assertEquals
import org.junit.Test

/** RCTV (owner, Dec 16 2026): every TV is put on Stable once; a channel chosen after that stays. */
class UpdateChannelTest {

    @Test
    fun firstStableVersionPutsABetaTvOnStable() {
        assertEquals(UpdateChannel.STABLE, UpdateChannel.resolve(UpdateChannel.BETA, "1.17.0", stableAlreadySet = false))
    }

    @Test
    fun aTvSwitchedToBetaByHandStaysOnBeta() {
        assertEquals(UpdateChannel.BETA, UpdateChannel.resolve(UpdateChannel.BETA, "1.17.0", stableAlreadySet = true))
        assertEquals(UpdateChannel.BETA, UpdateChannel.resolve(UpdateChannel.BETA, "1.18.0-beta", stableAlreadySet = true))
        assertEquals(UpdateChannel.BETA, UpdateChannel.resolve(UpdateChannel.BETA, "1.18.0", stableAlreadySet = true))
    }

    @Test
    fun aTvThatNeverRanAStableIsPutOnStableToo() {
        // Julio's Mi Box (Sentry, Dec 18): 1.16 Beta straight to 1.18 Beta, never ran 1.17.
        assertEquals(UpdateChannel.STABLE, UpdateChannel.resolve(UpdateChannel.BETA, "1.18.1-beta", stableAlreadySet = false))
        assertEquals(UpdateChannel.STABLE, UpdateChannel.resolve(null, "1.18.1-beta", stableAlreadySet = false))
    }

    @Test
    fun afterThatWhatWasChosenStays() {
        assertEquals(UpdateChannel.STABLE, UpdateChannel.resolve(null, "1.17.0", stableAlreadySet = true))
        assertEquals(UpdateChannel.BETA, UpdateChannel.resolve(null, "1.18.1-beta", stableAlreadySet = true))
        assertEquals(UpdateChannel.STABLE, UpdateChannel.resolve(UpdateChannel.STABLE, "1.18.1-beta", stableAlreadySet = true))
    }
}
