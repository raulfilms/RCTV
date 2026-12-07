package com.nuvio.tv.data.livetv

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * RCTV (owner, 7-dic-2026: next to YouTube TV's, the Live TV text read badly): a guide's tags in tiny
 * letters ("FOX and Friends ᴸᶦᵛᵉ") are left out of the titles shown; LIVE already shows.
 */
class GuideTitleTinyTagsTest {

    @Test
    fun `tiny tags are left out`() {
        assertEquals("FOX and Friends", LiveProgramLibrary.cleanTitle("FOX and Friends ᴸᶦᵛᵉ"))
        assertEquals("Eyewitness News at 11", LiveProgramLibrary.cleanTitle("Eyewitness News at 11 ᴺᵉʷ"))
        assertEquals("NBA Basketball", LiveProgramLibrary.cleanTitle("ᴸᴵⱽᴱ NBA Basketball"))
        assertEquals("Show", LiveProgramLibrary.cleanTitle("ʟɪᴠᴇ: Show"))
    }

    @Test
    fun `everything else stays as it was`() {
        assertEquals("America's Newsroom", LiveProgramLibrary.cleanTitle("America's Newsroom"))
        assertEquals("Donʼt Stop", LiveProgramLibrary.cleanTitle("Donʼt Stop"))
        assertEquals("Show", LiveProgramLibrary.cleanTitle("🏈 Show [NEW]"))
        assertEquals("Plain Title", LiveProgramLibrary.withoutTinyTags("Plain Title"))
    }
}
