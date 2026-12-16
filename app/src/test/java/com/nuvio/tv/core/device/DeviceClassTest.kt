package com.nuvio.tv.core.device

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner): boxes keep everything as it is; TV sets with little memory get the lighter guide. */
class DeviceClassTest {

    private val twoGb = 2_083_676_160L
    private val threeGb = 3_089_108_992L

    @Test
    fun boxesAreBoxes() {
        assertTrue(DeviceClass.isStreamingBox("Xiaomi", "MIBOX4", "oneday"))
        assertTrue(DeviceClass.isStreamingBox("NVIDIA", "SHIELD Android TV", "mdarcy"))
        assertTrue(DeviceClass.isStreamingBox("onn", "onn. 4K Streaming Box", "dopinder"))
        assertTrue(DeviceClass.isStreamingBox("Google", "Chromecast", "sabrina"))
        assertTrue(DeviceClass.isStreamingBox("Amazon", "AFTMM", "mantis"))
        assertFalse(DeviceClass.isStreamingBox("TCL", "Smart TV", "fushan_euT"))
        assertFalse(DeviceClass.isStreamingBox("Hisense", "HU50A6800F", "hisense"))
        assertFalse(DeviceClass.isStreamingBox("Xiaomi", "MiTV-MSSP2", "machuca"))
    }

    @Test
    fun onlyTvSetsWithLittleMemoryGetTheLighterGuide() {
        assertTrue(DeviceClass.isLowMemoryTv("TCL", "Smart TV", "fushan_euT", 1_850_839_040L))
        assertTrue(DeviceClass.isLowMemoryTv("TCL", "Smart TV", "fushan_euT", twoGb + 64_000_000L))
        assertTrue(DeviceClass.isLowMemoryTv("Hisense", "HU50A6800F", "hisense", threeGb))
        assertFalse(DeviceClass.isLowMemoryTv("Xiaomi", "MIBOX4", "oneday", twoGb))
        assertFalse(DeviceClass.isLowMemoryTv("NVIDIA", "SHIELD Android TV", "mdarcy", threeGb))
        assertFalse(DeviceClass.isLowMemoryTv("onn", "onn. 4K Streaming Box", "dopinder", twoGb))
        assertFalse(DeviceClass.isLowMemoryTv("Sony", "BRAVIA 4K UR3", "BRAVIA_UR3", 4_000_000_000L))
        assertFalse(DeviceClass.isLowMemoryTv("TCL", "Smart TV", "fushan_euT", 0L))
    }
}
