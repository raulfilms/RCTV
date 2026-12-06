package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RCTV (owner, 2-dec-2026): "I was playing The Beast and Heart of the Beast came on. It can't do
 * that, only The Beast. This can't happen again." A movie plays on its own only under its own
 * title, word for word; a title inside another, or another title like it, never does.
 */
class MovieTitleTest {

    private val beast = SmartSourceRequest(title = "The Beast", year = 2026, isSeries = false, runtimeMinutes = 120)

    @Test
    fun `The Beast never plays Heart of the Beast, Beast or The Beast Within`() {
        val result = rank(
            beast,
            torrent("heart", "Heart.of.the.Beast.2026.2160p.WEB-DL.DDP5.1.HEVC", 9.0),
            torrent("heart-2025", "Heart.of.the.Beast.2025.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("no-the", "Beast.2026.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("within", "The.Beast.Within.2026.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("beauty", "Beauty.and.the.Beast.2026.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("beasts", "Beasts.2026.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("final", "The.Beast.Final.2026.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("part-two", "The.Beast.Part.Two.2026.1080p.WEB-DL.DDP5.1.x264", 5.0),
            torrent("the-beast", "The.Beast.2026.1080p.WEB-DL.DDP5.1.x264", 4.0)
        )
        assertEquals(listOf("the-beast"), hashes(result))
        listOf("heart", "heart-2025", "no-the", "within", "beauty", "beasts", "final", "part-two").forEach {
            assertEquals(it, AutoStreamReject.WRONG_CONTENT, reason(result, it))
        }
    }

    @Test
    fun `the movie's own title still plays in every way it's written`() {
        val request = beast
        assertTrue(TitleMatcher.sameMovieTitle("The Beast", request))
        assertTrue(TitleMatcher.sameMovieTitle("THE BEAST", request))
        assertTrue(TitleMatcher.sameMovieTitle("the beast extended cut", request))
        assertTrue(TitleMatcher.sameMovieTitle("The Beast IMAX Edition", request))
        assertTrue(TitleMatcher.sameMovieTitle("The Beast 25th Anniversary Edition", request))
        assertTrue(TitleMatcher.sameMovieTitle("La Bestia AKA The Beast", request))
        assertFalse(TitleMatcher.sameMovieTitle("Heart of the Beast", request))
        assertFalse(TitleMatcher.sameMovieTitle("Beast", request))
        assertFalse(TitleMatcher.sameMovieTitle("The Beast Special", request))
        assertFalse(TitleMatcher.sameMovieTitle("Heart of the Beast AKA Corazon", request))

        val mission = SmartSourceRequest(title = "Mission: Impossible – Dead Reckoning Part One", year = 2023, isSeries = false)
        assertTrue(TitleMatcher.sameMovieTitle("Mission Impossible Dead Reckoning Part 1", mission))
        val deadpool = SmartSourceRequest(title = "Deadpool & Wolverine", year = 2024, isSeries = false)
        assertTrue(TitleMatcher.sameMovieTitle("Deadpool and Wolverine", deadpool))
        val rocky = SmartSourceRequest(title = "Rocky II", year = 1979, isSeries = false)
        assertTrue(TitleMatcher.sameMovieTitle("Rocky 2", rocky))
        val dune = SmartSourceRequest(title = "Dune", year = 2021, isSeries = false)
        assertTrue(TitleMatcher.sameMovieTitle("Dune Part One", dune))
        assertFalse(TitleMatcher.sameMovieTitle("Dune Part Two", dune))

        val result = rank(
            beast,
            torrent("extended", "The.Beast.Extended.Cut.2026.1080p.WEB-DL.DDP5.1.x264", 6.0),
            torrent("plain", "The.Beast.2026.1080p.WEB-DL.DDP5.1.x264", 5.0)
        )
        assertEquals(setOf("extended", "plain"), hashes(result).toSet())
    }

    @Test
    fun `another language's name of the movie plays only with no word of its title and its exact year`() {
        val bonello = SmartSourceRequest(title = "The Beast", year = 2023, isSeries = false, runtimeMinutes = 146)
        val result = rank(
            bonello,
            torrent("la-bete", "La.Bete.2023.1080p.BluRay.DD5.1.x264", 6.0),
            torrent("la-bete-2024", "La.Bete.2024.1080p.BluRay.DD5.1.x264", 6.0)
        )
        assertEquals(listOf("la-bete"), hashes(result))
        assertEquals(AutoStreamReject.WRONG_CONTENT, reason(result, "la-bete-2024"))
    }

    @Test
    fun `a Spanish server's Spanish name plays, never another title with English words around it`() {
        assertEquals(null, titleCheck(beast, latam("bestia", "La bestia (2026) 1080p")))
        assertEquals(null, titleCheck(beast, latam("the-beast", "The Beast (2026) 1080p")))
        assertEquals(RejectReason.WRONG_TITLE, titleCheck(beast, latam("heart", "Heart of the Beast (2026) 1080p")))
        assertEquals(RejectReason.WRONG_TITLE, titleCheck(beast, latam("within", "The Beast Within (2026) 1080p")))
        assertEquals(RejectReason.WRONG_TITLE, titleCheck(beast, latam("bestia-2025", "La bestia (2025) 1080p")))

        val frozen = SmartSourceRequest(title = "Frozen", year = 2013, isSeries = false, runtimeMinutes = 102)
        assertEquals(null, titleCheck(frozen, latam("frozen", "Frozen: Una aventura congelada (2013) 1080p")))
        val batman = SmartSourceRequest(title = "The Batman", year = 2022, isSeries = false, runtimeMinutes = 176)
        assertTrue(TitleMatcher.spanishNameOf("Batman", batman, TitleMatcher.match("Batman", batman)))
        assertTrue(TitleMatcher.spanishNameOf("La bestia - The Beast", beast, TitleMatcher.match("La bestia - The Beast", beast)))
        assertFalse(TitleMatcher.spanishNameOf("Heart of the Beast", beast, TitleMatcher.match("Heart of the Beast", beast)))
    }

    private fun rank(request: SmartSourceRequest, vararg streams: Stream) =
        AutoStreamEngine.rank(streams.map(SourceProviderAdapters::normalize), request, canVerifySize = true)

    /** The title's check alone: null when the source is the movie, else why not. */
    private fun titleCheck(request: SmartSourceRequest, stream: Stream): RejectReason? =
        SmartScoreEngine.judge(SourceProviderAdapters.normalize(stream), request, SmartRankingContext.DEFAULT).rejection
            ?.takeIf { it == RejectReason.WRONG_TITLE || it == RejectReason.WRONG_YEAR || it == RejectReason.WRONG_TYPE }

        private fun hashes(result: AutoStreamResult) = result.candidates.map { it.stream.infoHash }

    private fun reason(result: AutoStreamResult, hash: String) =
        result.rejected.first { it.first.stream.infoHash == hash }.second

    private fun torrent(hash: String, release: String, sizeGb: Double) = Stream(
        name = "[RD+] Torrentio\n4k",
        title = release,
        description = null,
        url = "https://example.com/$hash",
        ytId = null,
        infoHash = hash,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = null,
            countryWhitelist = null,
            proxyHeaders = null,
            videoSize = (sizeGb * GB).toLong()
        ),
        addonName = "Torrentio RD",
        addonLogo = null
    )

    private fun latam(id: String, title: String) = Stream(
        name = "LATAM\n1080p",
        title = title,
        description = null,
        url = "https://example.com/$id",
        ytId = null,
        infoHash = null,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null, bingeGroup = null, countryWhitelist = null, proxyHeaders = null,
            filename = title.replace(' ', '.') + ".mp4"
        ),
        addonName = "Addon LATAM",
        addonLogo = null
    )

    private companion object {
        const val GB = 1_073_741_824L
    }
}
