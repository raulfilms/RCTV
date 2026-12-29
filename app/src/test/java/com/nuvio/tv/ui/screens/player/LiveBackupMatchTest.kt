package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 29 Dec 2026): the same channel found on the Backup IPTV by its name. */
class LiveBackupMatchTest {
    @Test
    fun `two providers' names of the same channel are the same channel`() {
        val fox = LiveBackupMatch.key("FOX News")
        listOf("USA: FOX NEWS FHD", "US| Fox News HD", "FOX NEWS [US]", "US - Fox News Channel", "FOX NEWS ᴴᴰ", "Fox News (FHD)", "USA | FOX NEWS 1080p")
            .forEach { assertEquals(it, fox, LiveBackupMatch.key(it)) }
        assertEquals(LiveBackupMatch.key("TNT"), LiveBackupMatch.key("USA: TNT West"))
        assertEquals(LiveBackupMatch.key("24/7 · 13 Reasons Why"), LiveBackupMatch.key("EN 24/7 | 13 Reasons Why"))
    }

    @Test
    fun `other channels are never taken for it`() {
        val fox = LiveBackupMatch.key("FOX News")
        listOf("FOX Business", "FOX", "FOX News +1", "FOX 5 New York", "UK: Sky News").forEach {
            assertNotEquals(it, fox, LiveBackupMatch.key(it))
        }
        // A name that is only a quality word stays itself (never "").
        assertEquals("hd", LiveBackupMatch.key("HD"))
        // A local station keeps its whole name.
        assertNotEquals(LiveBackupMatch.key("FOX"), LiveBackupMatch.key("FOX (WNYW New York)"))
    }

    @Test
    fun `the US version and the best picture first, SD last`() {
        val us = LiveBackupMatch.rank("US: ESPN FHD", null)
        val uk = LiveBackupMatch.rank("UK: ESPN FHD", null)
        assertTrue(us > uk)
        assertTrue(LiveBackupMatch.rank("ESPN", "USA SPORTS") > LiveBackupMatch.rank("ESPN", "LATINO"))
        assertTrue(LiveBackupMatch.rank("US: ESPN FHD", null) > LiveBackupMatch.rank("US: ESPN 4K", null))
        assertTrue(LiveBackupMatch.rank("US: ESPN 4K", null) > LiveBackupMatch.rank("US: ESPN HD", null))
        assertTrue(LiveBackupMatch.rank("US: ESPN", null) > LiveBackupMatch.rank("US: ESPN SD", null))
        // "USA" in a word isn't the US ("Jerusalem Sports" isn't a US group).
        assertEquals(LiveBackupMatch.rank("ESPN", "Jerusalem"), LiveBackupMatch.rank("ESPN", null))
    }
}
