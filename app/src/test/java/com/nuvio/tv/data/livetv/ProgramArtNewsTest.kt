package com.nuvio.tv.data.livetv

import com.nuvio.tv.domain.model.EpgProgram
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RCTV (owner, 28 Dec 2026): The Five and Outnumbered showed another show's TMDB picture in the Guide;
 * news and political shows take their Schedules Direct picture.
 */
class ProgramArtNewsTest {

    private val sd = "https://example.supabase.co/functions/v1/dvr-art?k=the-five"

    private fun program(title: String, genres: List<String>, image: String?) = EpgProgram(
        channelId = "fnc", title = title, category = genres.firstOrNull(), categories = genres,
        startMs = 0, endMs = 3_600_000, imageUrl = image
    )

    @Test
    fun theFiveWithItsSchedulesDirectPictureNeverTakesTmdb() {
        assertTrue(ProgramArtProvider.schedulesDirectNews(program("The Five", listOf("News", "Talk"), sd)))
        assertTrue(ProgramArtProvider.schedulesDirectNews(program("Outnumbered", listOf("Politics"), sd)))
        assertTrue(ProgramArtProvider.schedulesDirectNews(program("Face the Nation", listOf("Public affairs"), sd)))
    }

    @Test
    fun otherShowsAndOtherAccountsStayAsTheyWere() {
        // A late-night talk show or a series: TMDB first, as before.
        assertFalse(ProgramArtProvider.schedulesDirectNews(program("The Tonight Show", listOf("Talk", "Comedy"), sd)))
        // Without a Schedules Direct picture (accounts other than the Master): as before.
        assertFalse(ProgramArtProvider.schedulesDirectNews(program("The Five", listOf("News"), null)))
        assertFalse(ProgramArtProvider.schedulesDirectNews(program("The Five", listOf("News"), "https://iptv.example/icon.png")))
    }
}
