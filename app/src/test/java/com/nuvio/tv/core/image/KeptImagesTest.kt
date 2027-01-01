package com.nuvio.tv.core.image

import com.nuvio.tv.core.image.StaleWhileRevalidateCacheStrategy.Companion.COMPARE_MAX_BYTES
import com.nuvio.tv.core.image.StaleWhileRevalidateCacheStrategy.Companion.isLasting
import com.nuvio.tv.core.image.StaleWhileRevalidateCacheStrategy.Companion.isSameImage
import com.nuvio.tv.core.network.RctvServers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 1 Jan 2027: logos at once): an image the TV has stays until it really changes. */
class KeptImagesTest {

    private val logo = ByteArray(900) { it.toByte() }

    @Test
    fun theSameImageIsKept() {
        assertTrue(isSameImage(900, 900, { logo.copyOf() }, { logo }))
        // Its size not said.
        assertTrue(isSameImage(-1, 900, { logo.copyOf() }, { logo }))
        // Too big to compare: the same size is the same.
        assertTrue(isSameImage(COMPARE_MAX_BYTES + 5, COMPARE_MAX_BYTES + 5, { error("not read") }, { error("not read") }))
    }

    @Test
    fun anotherImageIsNot() {
        assertFalse(isSameImage(901, 900, { error("not read") }, { logo }))
        assertFalse(isSameImage(900, 900, { ByteArray(900) }, { logo }))
        assertFalse(isSameImage(-1, 900, { null }, { logo }))
        assertFalse(isSameImage(-1, 0, { logo }, { null }))
    }

    @Test
    fun sportsLogosLastAndComeInOneSize() {
        val bulls = "https://a.espncdn.com/i/teamlogos/nba/500/chi.png"
        val small = RctvServers.shrunkImage(bulls, 40, 40, nowMs = 0)!!
        assertTrue(small.endsWith("&w=192&h=192"))
        assertEquals(small, RctvServers.shrunkImage(bulls, 180, 120, nowMs = 0))
        assertTrue(RctvServers.shrunkImage(bulls, 300, 300, nowMs = 0)!!.endsWith("&w=384&h=384"))
        assertTrue(isLasting(small))
        assertFalse(isLasting("https://image.tmdb.org/t/p/w500/x.jpg"))
    }
}
