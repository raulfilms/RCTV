package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RCTV (owner's rule, 6-dic-2026): a two-part episode ("SEAL Team" S3 E11 "Siege Protocol", part 1;
 * E12 part 2): a file with both parts in it (bigger, and out of step with the episode list) is
 * never among the episode's sources nor what Auto Stream picks while there's a file with the
 * episode alone (3.3 GB, not the 6.1 GB of both).
 */
class BothPartsEpisodeTest {

    private val sealTeam = SmartSourceRequest(title = "SEAL Team", year = 2017, isSeries = true, season = 3, episode = 11, runtimeMinutes = 43)

    @Test
    fun `the episode alone, never the file with both parts`() {
        val result = AutoStreamEngine.rank(
            streams(
                stream("both", "SEAL.Team.S03E11-E12.Siege.Protocol.1080p.AMZN.WEB-DL.DDP5.1.H.264", 6.1),
                stream("part1", "Seal Team - 3x11 - Siege Protocol 1.1080p.WEB.DDP5.1.HEVC", 3.3)
            ),
            sealTeam,
            canVerifySize = true
        )
        assertEquals(listOf("part1"), result.candidates.map { it.stream.infoHash })
        assertEquals(AutoStreamReject.BOTH_PARTS, result.rejected.first { it.first.stream.infoHash == "both" }.second)
        // The player's list of sources and the sources screen: not there either.
        assertEquals(listOf("part1"), AutoStreamEngine.panelSources(streams(
            stream("both", "SEAL.Team.S03E11E12.1080p.WEB-DL.DDP5.1.H.264", 6.1),
            stream("part1", "SEAL.Team.S03E11.1080p.WEB-DL.DDP5.1.H.265", 3.3)
        ), sealTeam).map { it.stream.infoHash })
        val list = SmartScoreEngine.rank(streams(
            stream("both", "SEAL.Team.S03E11-12.1080p.WEB-DL.DDP5.1.H.264", 6.1),
            stream("part1", "SEAL.Team.S03E11.1080p.WEB-DL.DDP5.1.H.265", 3.3)
        ), sealTeam)
        assertEquals(listOf("part1"), list.all.map { it.stream.infoHash })
        assertTrue(list.rejected.any { it.stream.infoHash == "both" && it.rejection == RejectReason.BOTH_PARTS })
    }

    @Test
    fun `the name saying both parts, even when the addon calls it episode 11`() {
        val words = listOf(
            "SEAL.Team.S03E11.Siege.Protocol.Part.1.&.2.1080p.WEB-DL",
            "SEAL Team S03E11 Siege Protocol Parts 1-2 1080p",
            "SEAL.Team.S03E11.Siege.Protocol.Pt.1+2.1080p",
            "SEAL Team S03E11 Protocolo de Asedio Partes 1 y 2 1080p"
        )
        words.forEach { name ->
            assertTrue(name, ReleaseParser.parseName(name).bothParts)
            assertTrue(name, SmartScoreEngine.hasBothParts(ReleaseParser.parseName(name), sealTeam))
        }
        // "Siege Protocol 1": its first part only.
        assertFalse(SmartScoreEngine.hasBothParts(ReleaseParser.parseName("Seal Team - 3x11 - Siege Protocol 1"), sealTeam))
        // The addon's own episode (clientResolve) doesn't hide what the file's name says.
        val resolved = ReleaseParser.parse(ReleaseParser.Input(names = listOf("SEAL.Team.S03E11-E12.1080p.WEB-DL"), season = 3, episode = 11))
        assertEquals(listOf(11), resolved.episodes)
        assertEquals(listOf(11, 12), resolved.fileEpisodes)
        assertTrue(SmartScoreEngine.hasBothParts(resolved, sealTeam))
    }

    @Test
    fun `a torrent with both parts, playing the file of one, is that one`() {
        // The torrent's name says E11-E12, the file playing is E11 alone (its own name comes first).
        val single = stream("pack", "SEAL.Team.S03E11-E12.1080p.WEB-DL\nSEAL.Team.S03E11.1080p.WEB-DL.DDP5.1.H.264.mkv", 2.9, fileIdx = 0)
        val result = AutoStreamEngine.rank(streams(single), sealTeam, canVerifySize = true)
        assertEquals(listOf("pack"), result.candidates.map { it.stream.infoHash })
    }

    @Test
    fun `only the file with both parts - it plays rather than nothing`() {
        val result = AutoStreamEngine.rank(
            streams(stream("both", "SEAL.Team.S03E11-E12.1080p.WEB-DL.DDP5.1.H.264", 6.1)),
            sealTeam,
            canVerifySize = true
        )
        assertEquals(listOf("both"), result.candidates.map { it.stream.infoHash })
        assertEquals(listOf("both"), SmartScoreEngine.rank(streams(stream("both", "SEAL.Team.S03E11-E12.1080p", 6.1)), sealTeam).all.map { it.stream.infoHash })
    }

    @Test
    fun `a file named Show - 3x11 - Episode is the show's`() {
        val release = ReleaseParser.parseName("Seal Team - 3x11 - Siege Protocol 1")
        assertEquals("seal team", release.title)
        assertEquals(listOf(3), release.seasons)
        assertEquals(listOf(11), release.episodes)
        assertTrue(TitleMatcher.match(release.title, sealTeam) in setOf(TitleMatch.EXACT, TitleMatch.NORMALIZED))
    }

    @Test
    fun `a cartoon's halves told as one episode, and a whole season, aren't both parts`() {
        val halves = SmartSourceRequest(title = "Cartoon", year = 2010, isSeries = true, season = 1, episode = 3, equivalentEpisodes = setOf(5, 6))
        assertFalse(SmartScoreEngine.hasBothParts(ReleaseParser.parseName("Cartoon.S01E05E06.1080p.WEB-DL"), halves))
        assertFalse(SmartScoreEngine.hasBothParts(ReleaseParser.parseName("SEAL.Team.S03.1080p.WEB-DL"), sealTeam))
        // Another episode's two parts aren't this one's (that's the wrong episode, as before).
        assertFalse(SmartScoreEngine.hasBothParts(ReleaseParser.parseName("SEAL.Team.S03E12-E13.1080p"), sealTeam))
    }

    private fun streams(vararg streams: Stream) = streams.map(SourceProviderAdapters::normalize)

    private fun stream(hash: String, release: String, sizeGb: Double?, fileIdx: Int? = null) = Stream(
        name = "[RD+] Torrentio\n1080p",
        title = release,
        description = null,
        url = "https://example.com/$hash",
        ytId = null,
        infoHash = hash,
        fileIdx = fileIdx,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = null,
            countryWhitelist = null,
            proxyHeaders = null,
            videoSize = sizeGb?.let { (it * GB).toLong() }
        ),
        addonName = "Torrentio RD",
        addonLogo = null
    )

    private companion object {
        const val GB = 1_073_741_824L
    }
}
