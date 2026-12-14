package com.nuvio.tv.ui.screens.livetv

import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, Master account): his own server's guide for his table's channels; the rest as before. */
class AccountGuideTest {

    private val now = 1_800_000_000_000L
    private fun channel(id: String, name: String, epg: String? = "src:$id", versionOf: String? = null) =
        LiveTvChannel(id = id, name = name, streamUrl = "http://example.invalid/$id", epgChannelId = epg, versionOf = versionOf)
    private fun show(key: String, from: Long, to: Long) = EpgProgram(channelId = key, title = "Show", startMs = from, endMs = to)

    private val names = mapOf(
        LiveTvCuratedGuide.nameKey("USA: A&E") to "acct:I1",
        LiveTvCuratedGuide.nameKey("USA: A&E West") to "acct:I1+3",
        LiveTvCuratedGuide.nameKey("PRI: WAPA") to "acct:I2",
        LiveTvCuratedGuide.nameKey("USA: TNT FHD backup") to "acct:I3"
    )

    @Test
    fun `table channels by their names in the IPTV`() {
        val loaded = listOf(channel("1", "USA:  A&E"), channel("2", "pri: wapa"), channel("3", "USA: Not in table"))
        assertEquals(mapOf("1" to "acct:I1", "2" to "acct:I2"), AccountGuide.keysById(loaded, names))
        assertTrue(AccountGuide.keysById(loaded, emptyMap()).isEmpty())
    }

    @Test
    fun `only channels it has programs for now take it, the rest keep the provider's`() {
        val shown = listOf(channel("1", "A&E"), channel("2", "WAPA PR"), channel("4", "TNT"), channel("5", "CNN"))
        val hidden = listOf(
            channel("6", "TNT", epg = "src:6", versionOf = "4"),
            channel("7", "A&E", epg = "src:7", versionOf = "1")
        )
        val keys = mapOf("1" to "acct:I1", "2" to "acct:I2", "6" to "acct:I3", "7" to "acct:I1+3")
        val epg = mapOf(
            "acct:I1" to listOf(show("acct:I1", now - 1_000, now + 1_000)),
            // Only later programs: not now, so the provider's stays.
            "acct:I2" to listOf(show("acct:I2", now + 60_000, now + 120_000)),
            "acct:I3" to listOf(show("acct:I3", now - 1_000, now + 1_000))
        )
        val (channels, versions) = AccountGuide.point(shown, hidden, keys, epg, now)
        val byId = channels.associateBy { it.id }
        assertEquals("acct:I1", byId.getValue("1").epgChannelId) // its own name, not its West version's
        assertEquals("src:2", byId.getValue("2").epgChannelId)
        assertEquals("acct:I3", byId.getValue("4").epgChannelId) // by its version's name
        assertEquals("src:5", byId.getValue("5").epgChannelId)
        assertEquals(listOf("src:6", "src:7"), versions.map { it.epgChannelId }) // versions as they are
    }

    @Test
    fun `nothing for an account without it`() {
        val shown = listOf(channel("1", "A&E"))
        assertEquals(shown to emptyList<LiveTvChannel>(), AccountGuide.point(shown, emptyList(), emptyMap(), emptyMap(), now))
        assertTrue(AccountGuide.isOwnKey("acct:I1+3"))
        assertTrue(!AccountGuide.isOwnKey("src:acct"))
    }
}
