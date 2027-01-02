package com.nuvio.tv.core.titlestatus

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV: a movie's marks never show on the series that has its same TMDB number. */
class TitleStatusTest {

    private class Saved(val id: String, val type: String)

    @Test
    fun `the movie in the Library doesn't mark the series with its number`() {
        val saved = listOf(Saved("tmdb:881", "movie"), Saved("tmdb:1399", "series"))
        val status = TitleStatus(
            library = TitleIds.from(saved, { it.id }, { it.type }),
            imdbList = TitleIds.of(setOf("tmdb:881"), "movie")
        )
        assertTrue(status.of(card("tmdb:881", ContentType.MOVIE)).inLibrary)
        assertTrue(status.of(card("tmdb:881", ContentType.MOVIE)).inImdbList)
        assertFalse(status.of(card("tmdb:881", ContentType.SERIES)).inLibrary)
        assertFalse(status.of(card("tmdb:881", ContentType.SERIES)).inImdbList)
        assertTrue(status.of(card("tmdb:1399", ContentType.SERIES)).inLibrary)
        assertFalse(status.of(card("tmdb:1399", ContentType.MOVIE)).inLibrary)
        assertTrue(status.inImdbList("movie", null, "tmdb:881"))
        assertFalse(status.inImdbList("series", "tmdb:881", null))
    }

    @Test
    fun `what doesn't say its kind keeps its mark on both`() {
        val status = TitleStatus(library = TitleIds.of(setOf("tt0104257"), null))
        assertTrue(status.of(card("tt0104257", ContentType.MOVIE)).inLibrary)
        assertTrue(status.of(card("tt0104257", ContentType.SERIES)).inLibrary)
    }

    @Test
    fun `taking the movie out leaves the series in`() {
        val both = TitleIds.of(setOf("tmdb:881"), "movie") + TitleIds.of(setOf("tmdb:881"), "series")
        val left = both - TitleIds.of(setOf("tmdb:881"), "movie")
        assertFalse(left.hasAny(listOf("tmdb:881"), "movie"))
        assertTrue(left.hasAny(listOf("tmdb:881"), "series"))
    }

    private fun card(id: String, type: ContentType) = MetaPreview(
        id = id,
        type = type,
        name = "Title",
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = null,
        releaseInfo = null,
        imdbRating = null,
        genres = emptyList()
    )
}
