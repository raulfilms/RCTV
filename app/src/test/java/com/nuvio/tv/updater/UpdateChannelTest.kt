package com.nuvio.tv.updater

import org.junit.Assert.assertEquals
import org.junit.Test

/** RCTV (owner, Dec 16 2026): the first stable version puts every TV on Stable, once. */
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
    fun aBetaVersionKeepsWhatWasChosen() {
        assertEquals(UpdateChannel.BETA, UpdateChannel.resolve(UpdateChannel.BETA, "1.16.0-beta", stableAlreadySet = false))
        assertEquals(UpdateChannel.BETA, UpdateChannel.resolve(null, "1.16.0-beta", stableAlreadySet = false))
        assertEquals(UpdateChannel.STABLE, UpdateChannel.resolve(null, "1.17.0", stableAlreadySet = true))
    }
}
