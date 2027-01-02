package com.nuvio.tv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, Jan 2 2027): movie 881 (A Few Good Men) and series 881 (a soap) are two titles. */
class TitleKindTest {

    @Test
    fun `a TMDB number goes with its kind, an IMDb id is one title only`() {
        assertNotEquals(TitleKind.key("tmdb:881", "movie"), TitleKind.key("tmdb:881", "series"))
        assertEquals(TitleKind.key("tmdb:881", "tv"), TitleKind.key("tmdb:881", "series"))
        assertEquals("tt0104257", TitleKind.key("tt0104257", "movie"))
    }

    @Test
    fun `a show isn't an answer for a movie, nor a movie for a show`() {
        assertTrue(TitleKind.isOtherKind("movie", meta("series", episodes = 3)))
        assertTrue(TitleKind.isOtherKind("movie", meta("series")))
        assertTrue("says movie, but brings a show's episodes", TitleKind.isOtherKind("movie", meta("movie", episodes = 3)))
        assertTrue(TitleKind.isOtherKind("series", meta("movie")))
        assertFalse(TitleKind.isOtherKind("movie", meta("movie")))
        assertFalse(TitleKind.isOtherKind("series", meta("series", episodes = 3)))
        assertFalse(TitleKind.isOtherKind("tv", meta("series", episodes = 3)))
        assertFalse(TitleKind.isOtherKind("series", meta("movie", episodes = 3)))
        assertFalse(TitleKind.isOtherKind("other", meta("series", episodes = 3)))
    }

    @Test
    fun `a movie's page has no episodes, whatever came with it`() {
        val wrong = meta("movie", id = "tmdb:881", episodes = 3)
        assertFalse(wrong.hasEpisodes)
        assertEquals(emptyList<Video>(), wrong.openedAs("movie", "tmdb:881").videos)
        val single = meta("movie", id = "tt0104257", episodes = 1)
        assertFalse(single.hasEpisodes)
        assertEquals(emptyList<Video>(), single.openedAs("movie", "tt0104257").videos)
    }

    @Test
    fun `shows and a server's own folders keep their lists`() {
        val show = meta("series", id = "tmdb:881", episodes = 3)
        assertTrue(show.hasEpisodes)
        assertEquals(3, show.openedAs("series", "tmdb:881").videos.size)
        val folder = meta("other", id = "cloud:1", episodes = 3)
        assertTrue(folder.hasEpisodes)
        assertEquals(3, folder.openedAs("other", "cloud:1").videos.size)
        val ownMovie = meta("movie", id = "cloud:1", episodes = 3)
        assertTrue(ownMovie.hasEpisodes)
        assertEquals(3, ownMovie.openedAs("movie", "cloud:1").videos.size)
    }

    private fun meta(type: String, id: String = "tmdb:881", episodes: Int = 0) = Meta(
        id = id,
        type = ContentType.fromString(type),
        rawType = type,
        name = "Title",
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = null,
        releaseInfo = null,
        imdbRating = null,
        genres = emptyList(),
        runtime = null,
        director = emptyList(),
        cast = emptyList(),
        videos = (1..episodes).map {
            Video(
                id = "$id:1:$it", title = "Episode $it", released = null, thumbnail = null,
                season = 1, episode = it, overview = null
            )
        },
        country = null,
        awards = null,
        language = null,
        links = emptyList()
    )
}
