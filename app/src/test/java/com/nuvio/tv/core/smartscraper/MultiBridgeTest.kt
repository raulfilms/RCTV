package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, Dec 17 2026): Multi Bridge is one of the Spanish servers, Latino links only. */
class MultiBridgeTest {

    @Test
    fun `only its Latino links are kept`() {
        val streams = listOf(
            stream("lat", "Multi Bridge\nLatino", "Cuevana2 · 1080p"),
            stream("mx", "Multi Bridge\n\uD83C\uDDF2\uD83C\uDDFD 720p", "PoseidonHD"),
            stream("cast", "Multi Bridge\nCastellano", "CineCalidad · 1080p"),
            stream("vose", "Multi Bridge\nVOSE", "Subtitulado · 1080p"),
            stream("none", "Multi Bridge\n1080p", "Kindor")
        )
        val kept = MultiBridge.latinoOnly(MultiBridge.ADDON_ID, "Multi Bridge", streams)
        assertEquals(listOf("lat", "mx"), kept.map { it.url!!.substringAfterLast('/') })
    }

    @Test
    fun `other addons keep all their links`() {
        val streams = listOf(stream("cast", "Torrentio\n1080p", "Castellano"))
        assertEquals(streams, MultiBridge.latinoOnly("com.stremio.torrentio.addon", "Torrentio RD", streams))
    }

    @Test
    fun `its links are read as a Spanish server's`() {
        val source = SourceProviderAdapters.normalize(stream("lat", "Multi Bridge\nLatino", "Cuevana2 · 1080p"))
        assertEquals(ProviderFamily.LATAM, source.provider.family)
        assertTrue(source.isSpanishServer)
        assertTrue(MultiBridge.isName("MultiBridge"))
        assertFalse(MultiBridge.isName("Multi"))
    }

    private fun stream(id: String, name: String, title: String) = Stream(
        name = name,
        title = title,
        description = null,
        url = "https://example.com/$id",
        ytId = null,
        infoHash = null,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null, bingeGroup = null, countryWhitelist = null, proxyHeaders = null,
            filename = null
        ),
        addonName = if (name.startsWith("Torrentio")) "Torrentio RD" else "Multi Bridge",
        addonLogo = null
    )
}
