package com.nuvio.tv.data.dvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV Cloud DVR (owner: "el thumbnail como el Seekr"): a recording's timeline pictures. */
class DvrPicturesTest {

    private val json = """{"every":10,"w":320,"h":180,"cols":6,"rows":5,"count":61,"done":false,""" +
        """"sheets":["https://r2/a/pics/0000.jpg?x=1","https://r2/a/pics/0001.jpg?x=1","https://r2/a/pics/0002.jpg?x=1"]}"""

    private fun set() = DvrPictureSet.parse(json, 1000L)!!

    @Test
    fun parsesTheRecordersList() {
        val set = set()
        assertEquals(61, set.count)
        assertEquals(10_000L, set.everyMs)
        assertFalse(set.done)
        assertEquals(3, set.sheets.size)
    }

    @Test
    fun picksTheNearestPictureAndItsPlaceOnTheSheet() {
        val set = set()
        val first = set.tileAt(0)!!
        assertEquals(listOf(0, 0, 0, 0, 320, 180), listOf(first.index, first.sheet, first.x, first.y, first.w, first.h))
        assertEquals(1, set.tileAt(14_000)!!.index)
        assertEquals(320, set.tileAt(14_000)!!.x)
        assertEquals(2, set.tileAt(16_000)!!.index)
        val secondRow = set.tileAt(70_000)!!
        assertEquals(listOf(7, 320, 180), listOf(secondRow.index, secondRow.x, secondRow.y))
        val nextSheet = set.tileAt(300_000)!!
        assertEquals(listOf(30, 1, 0, 0), listOf(nextSheet.index, nextSheet.sheet, nextSheet.x, nextSheet.y))
        assertTrue(nextSheet.sheetUrl.contains("0001"))
        val lastPlace = set.tileAt(590_000)!!
        assertEquals(listOf(59, 5 * 320, 4 * 180), listOf(lastPlace.index, lastPlace.x, lastPlace.y))
        assertEquals(0, set.tileAt(-5_000)!!.index)
    }

    @Test
    fun pastWhatsMadeThereIsNoneYet() {
        val set = set()
        assertEquals(60, set.tileAt(600_000)!!.index)
        assertEquals(60, set.tileAt(610_000)!!.index)
        assertNull(set.tileAt(625_000))
        assertTrue(set.isBehind(700_000))
        assertFalse(set.isBehind(100_000))
        val ended = DvrPictureSet.parse(json.replace("\"done\":false", "\"done\":true"), 0L)!!
        assertFalse(ended.isBehind(700_000))
        val empty = DvrPictureSet.parse("""{"every":10,"w":320,"h":180,"cols":6,"rows":5,"count":0,"done":false,"sheets":[]}""", 0L)
        assertNotNull(empty)
        assertNull(empty!!.tileAt(0))
        assertTrue(empty.isBehind(0))
    }

    @Test
    fun refusesWhatIsntTheRecorders() {
        assertNull(DvrPictureSet.parse(json.replace("https://r2/a/pics/0001", "http://r2/a/pics/0001"), 0L))
        assertNull(DvrPictureSet.parse(json.replace(",\"https://r2/a/pics/0002.jpg?x=1\"", ""), 0L))
        assertNull(DvrPictureSet.parse(json.replace("\"w\":320", "\"w\":5000"), 0L))
        assertNull(DvrPictureSet.parse(json.replace("\"count\":61", "\"count\":61.5"), 0L))
        assertNull(DvrPictureSet.parse("nope", 0L))
        assertNull(DvrPictureSet.parse(null, 0L))
    }

    @Test
    fun picturesAddressOnlyForADvrPlayAddress() {
        val play = "https://x.supabase.co/functions/v1/dvr-play?t=abc"
        assertEquals("$play&pictures=1", DvrPictureSet.addressFor(play))
        assertNull(DvrPictureSet.addressFor("https://evil.example/x?t=1"))
        assertNull(DvrPictureSet.addressFor("http://x/functions/v1/dvr-play?t=a"))
        assertNull(DvrPictureSet.addressFor(null))
        assertNull(DvrPictureSet.addressFor("$play&pictures=1"))
    }
}
