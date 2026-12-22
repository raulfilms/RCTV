package com.nuvio.tv.core.cloud

import com.nuvio.tv.core.cloud.CloudTitleMatcher.Wanted
import com.nuvio.tv.core.cloud.CloudTitleMatcher.isTheOne
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 22 Dec 2026): the movie or episode among the account's debrid cloud files. */
class CloudTitleMatcherTest {
    private val treehouse = Wanted(listOf("Treehouse Masters"), 2013, 1, 1)

    @Test
    fun `an episode by its name, whatever the naming`() {
        assertTrue(isTheOne("Treehouse.Masters.S01.720p.HDTV", "Treehouse.Masters.S01E01.Twenty.Ton.Texas.Treehouse.720p.mkv", treehouse))
        assertTrue(isTheOne("Treehouse Masters", "Treehouse Masters 1x01.mp4", treehouse))
        assertTrue(isTheOne("Treehouse Masters Season 1", "Treehouse Masters Season 1 Episode 1.mkv", treehouse))
        assertTrue(isTheOne("x", "Treehouse.Masters.S01.E01.mkv", treehouse))
        assertTrue(isTheOne("[TGx] Treehouse Masters S01", "Treehouse.Masters.S01E01.mkv", treehouse))
        assertFalse(isTheOne("Treehouse.Masters.S01.720p.HDTV", "Treehouse.Masters.S01E02.mkv", treehouse))
    }

    @Test
    fun `a season pack's file`() {
        assertTrue(isTheOne("Treehouse Masters (2013) Season 1 Complete", "Season 1/E01 - Twenty Ton Texas Treehouse.mkv", treehouse))
        assertTrue(isTheOne("Treehouse Masters S01", "01 - Twenty Ton Texas Treehouse.mkv", treehouse))
        assertTrue(isTheOne("Treehouse Masters S01-S03", "Treehouse.Masters.S01E01.mkv", treehouse))
        assertFalse(isTheOne("Treehouse Masters S02", "01 - Something.mkv", treehouse))
    }

    @Test
    fun `never a sample, subtitles nor another show`() {
        assertFalse(isTheOne("Treehouse.Masters.S01", "Sample/treehouse.masters.s01e01.sample.mkv", treehouse))
        assertFalse(isTheOne("Treehouse.Masters.S01", "Treehouse.Masters.S01E01.srt", treehouse))
        assertFalse(isTheOne("Treehouse Masters of Disaster S01", "Treehouse.Masters.of.Disaster.S01E01.mkv", treehouse))
        val lost = Wanted(listOf("Lost"), 2004, 1, 1)
        assertFalse(isTheOne("Lost.in.Space.S01E01.mkv", "Lost.in.Space.S01E01.mkv", lost))
        assertTrue(isTheOne("Lost.S01E01.Pilot.mkv", "Lost.S01E01.Pilot.mkv", lost))
        assertTrue(isTheOne("The.Office.US.S02E03.mkv", "The.Office.US.S02E03.mkv", Wanted(listOf("The Office"), 2005, 2, 3)))
    }

    @Test
    fun `a movie by its name and year`() {
        val matrix = Wanted(listOf("The Matrix"), 1999, null, null)
        assertTrue(isTheOne("The.Matrix.1999.1080p.BluRay", "The.Matrix.1999.1080p.BluRay.x264.mkv", matrix))
        assertTrue(isTheOne("The Matrix 1080p", "The Matrix 1080p.mp4", matrix))
        assertTrue(isTheOne("The.Matrix.1999.2160p.UHD", "matrix.mkv", matrix))
        assertFalse(isTheOne("The.Matrix.Reloaded.2003.1080p", "The.Matrix.Reloaded.2003.1080p.mkv", matrix))
        assertFalse(isTheOne("The.Matrix.2021.1080p", "The.Matrix.2021.1080p.mkv", matrix))
        assertFalse(isTheOne("The.Matrix.S01E01.mkv", "The.Matrix.S01E01.mkv", matrix))
        assertTrue(isTheOne("Amelie.2001.1080p", "Amelie.2001.1080p.mkv", Wanted(listOf("Amélie"), 2001, null, null)))
    }
}
