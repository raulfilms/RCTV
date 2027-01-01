package com.nuvio.tv.data.dvr

import com.nuvio.tv.domain.model.LiveTvChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.Normalizer
import java.util.Locale

/**
 * RCTV (owner, the SHIELD, 1 Jan 2027: froze and closed opening a recorded game): [DvrRules.plain] gives
 * exactly what it gave with its pattern, and a recording whose channel isn't in the Guide is looked for
 * without working its own names out again for each channel.
 */
class DvrPlainTest {

    /** As it was. */
    private fun before(text: String): String {
        val noAccents = Normalizer.normalize(text, Normalizer.Form.NFKD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return noAccents.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    @Test
    fun `the same answer as with its pattern`() {
        listOf(
            "", " ", "---", "FOX News Channel", "  USA: ESPN HD  ", "NBA 13: Los Angeles Lakers vs New Orleans Pelicans 8:00 PM ET",
            "Noticiero Univisión", "Sporting Gijón", "Peña's 24/7 · Café", "A&E", "ESPN+", "TeleOnce PR", "ⓧ TNT", "ＦＯＸ ５", "½ hour",
            "İstanbul", "Straße", "日本 TV", "tab\tand\nline", "a", "9", "é", "...x...", "24/7 · 13 Reasons Why", "🏀 NBA 🏀"
        ).forEach { assertEquals(it, before(it), DvrRules.plain(it)) }
    }

    @Test
    fun `a big Guide without the recording's channel gives none, and with it gives it`() {
        val guide = List(9_000) { LiveTvChannel(id = "c$it", name = "USA: Channel Número $it HD", streamUrl = "") }
        val game = DvrRecording(
            id = "r", eventKey = "espn:basketball:nba:401910232", kind = DvrRules.KIND_SPORTS,
            title = "Los Angeles Lakers at New Orleans Pelicans", subtitle = "", imageUrl = null,
            channelName = "NBA League Pass", channelLogo = null, startMs = 0, endMs = 1, status = DvrStatus.RECORDED,
            durationSeconds = 0, expiresAtMs = null, mine = false, channelNames = listOf("NBA League Pass", "Spectrum Sports Net", "GCSEN"),
            epgChannelId = null, channelUsed = "NBA 13: Los Angeles Lakers vs New Orleans Pelicans 8:00 PM ET",
            espnEventId = "401910232", espnLeague = "basketball/nba", teams = emptyList()
        )
        assertNull(DvrLinks.channelOf(game, guide.take(500), guide))
        val its = LiveTvChannel(id = "its", name = "NBA 13 | Los Angeles Lakers vs New Orleans Pelicans 8:00 PM ET", streamUrl = "")
        assertEquals(its, DvrLinks.channelOf(game, guide.take(500), guide + its))
    }
}
