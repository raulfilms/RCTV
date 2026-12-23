package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RCTV (owner, 22 Dec 2026, Line of Fire S1E9 chose a Chinese release with Chinese subtitles burned
 * in): only English and Spanish; another language only for a title in that language, when there's
 * nothing else. The releases are the ones the account's servers gave for that episode that night.
 */
class ForeignLanguageTest {

    private val lineOfFire = SmartSourceRequest(
        title = "Line of Fire", year = 2026, isSeries = true, season = 1, episode = 9,
        originalLanguage = AudioLanguage.ENGLISH, originalLanguageCode = "en"
    )

    private fun aio(id: String, file: String, description: String) = Stream(
        name = "🚀 Full HD • ⚡ Instant • 🛰️ PM",
        title = null,
        description = description,
        url = "https://example.com/$id",
        ytId = null,
        infoHash = id,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = null,
            countryWhitelist = null,
            proxyHeaders = null,
            videoSize = null,
            filename = file
        ),
        addonName = "AIOStreams",
        addonLogo = null
    )

    private fun lineOfFireStreams() = listOf(
        aio("amzn", "Line of Fire 2026 S01E09 Blind Eye 1080p AMZN WEB-DL DDP5 1 H 264-NTb.mkv",
            "🎬 Line Of Fire (2026) 🍂 S01 🎞️ E09 🎧 Audio: DD+ 🔊 Sound: 5.1 🌎 Language: 🇬🇧 💾 Size: 2.91 GB"),
        aio("en-ru", "Line.of.Fire.S01E09.1080p.mkv",
            "🎬 Line Of Fire 🍂 S01 🎞️ E09 🎧 Audio: DD+ • DD 🔊 Sound: 5.1 • 2.0 🌎 Language: 🇬🇧 • 🇷🇺 💾 Size: 2.97 GB"),
        aio("rudub", "Line.of.Fire.s01e09.HD1080p.WEBRip.Rus.RuDub.tv.mkv",
            "🎬 Line Of Fire 🍂 S01 🎞️ E09 🌎 Language: 🇷🇺 💾 Size: 2.52 GB"),
        aio("coldfilm", "Line.of.Fire.S01E09.1080p.ColdFilm.mkv",
            "🎬 Line Of Fire 🍂 S01 🎞️ E09 🎧 Audio: AAC 🔊 Sound: 2.0 💾 Size: 1.67 GB"),
        aio("chs-eng", "火线家族.Line.of.Fire.2026.S01E09.1080p.CHS&ENG.www.xingfan.cc.mp4",
            "🎬 Line Of Fire (2026) 🍂 S01 🎞️ E09 🎧 Audio: AAC 🔊 Sound: 5.1 💾 Size: 1.32 GB"),
        aio("zh-dual", "火线家族.Line.of.Fire.2026.S01E09.Blind.Eye.1080p.HD中英双字[最新电影www.dyg7.com].mp4",
            "🎬 Line Of Fire (2026) 🍂 S01 🎞️ E09 🌎 Language: 🇨🇳 💾 Size: 1.06 GB"),
        aio("ultradox", "Line.of.Fire.S01E09.720p.Ru.Ultradox.mkv",
            "🎬 Line Of Fire 🍂 S01 🎞️ E09 🌎 Language: 🇷🇺 💾 Size: 993.03 MB"),
        aio("fenix", "Line.of.Fire.2026.S01E09.720p.x264-FENiX.mkv",
            "🎬 Line Of Fire (2026) 🍂 S01 🎞️ E09 🎧 Audio: DD 🔊 Sound: 5.1 🌎 Language: 🇬🇧 💾 Size: 469.22 MB")
    )

    private fun kept(streams: List<Stream>, request: SmartSourceRequest) =
        ForeignLanguage.keep(streams.map(SourceProviderAdapters::normalize), request).map { it.stream.infoHash }.toSet()

    @Test
    fun `an English show keeps only English releases (and English with another track)`() {
        assertEquals(setOf("amzn", "en-ru", "fenix"), kept(lineOfFireStreams(), lineOfFire))
    }

    @Test
    fun `chinese burned-in subtitles and russian dubs are read from the names`() {
        val chs = ReleaseParser.parseName("火线家族.Line.of.Fire.2026.S01E09.1080p.CHS&ENG.www.xingfan.cc.mp4")
        assertTrue("zh" in chs.foreignScript)
        assertTrue(chs.foreignBurnedSubs)
        val rus = ReleaseParser.parseName("Line.of.Fire.s01e09.HD1080p.WEBRip.Rus.RuDub.tv.mkv")
        assertTrue("ru" in rus.otherLanguages)
        val clean = ReleaseParser.parseName("Line of Fire 2026 S01E09 Blind Eye 1080p AMZN WEB-DL DDP5 1 H 264-NTb.mkv")
        assertTrue(clean.otherLanguages.isEmpty() && clean.foreignScript.isEmpty())
        assertFalse(clean.foreignBurnedSubs)
    }

    @Test
    fun `spanish stays, subtitles named in another language don't count as its audio`() {
        val streams = listOf(
            aio("latino", "Line.of.Fire.2026.S01E09.1080p.Latino.mkv", "🌎 Language: 🇲🇽"),
            aio("subs", "Line.of.Fire.2026.S01E09.1080p.WEB-DL.mkv", "Subs: French, German, Italian")
        )
        assertEquals(setOf("latino", "subs"), kept(streams, lineOfFire))
    }

    @Test
    fun `an Italian movie gets its Italian releases only when there's nothing in English or Spanish`() {
        val italian = SmartSourceRequest(title = "La vita è bella", year = 1997, isSeries = false, originalLanguageCode = "it")
        val ita = aio("ita", "La.vita.e.bella.1997.ITA.1080p.BluRay.x264.mkv", "🌎 Language: 🇮🇹")
        val eng = aio("eng", "Life.Is.Beautiful.1997.1080p.BluRay.ENG.x264.mkv", "🌎 Language: 🇬🇧")
        val rus = aio("rus", "La.vita.e.bella.1997.1080p.Rus.mkv", "🌎 Language: 🇷🇺")
        assertEquals(setOf("eng"), kept(listOf(ita, eng, rus), italian))
        assertEquals(setOf("ita"), kept(listOf(ita, rus), italian))
        // Another language than the movie's own is never one.
        assertEquals(emptySet<String>(), kept(listOf(rus), italian))
    }

    @Test
    fun `a title that names a language isn't its releases' language`() {
        val job = SmartSourceRequest(title = "The Italian Job", year = 2003, isSeries = false, originalLanguageCode = "en")
        val plain = aio("plain", "The.Italian.Job.2003.1080p.BluRay.x264.mkv", "💾 Size: 9.1 GB")
        val dubbed = aio("dub", "The.Italian.Job.2003.1080p.BluRay.mkv", "🌎 Language: 🇮🇹")
        assertEquals(setOf("plain"), kept(listOf(plain, dubbed), job))
        val doll = SmartSourceRequest(title = "Russian Doll", year = 2019, isSeries = true, season = 1, episode = 1)
        val dollEp = aio("doll", "Russian.Doll.S01E01.1080p.NF.WEB-DL.DDP5.1.x264.mkv", "💾 Size: 1.1 GB")
        assertEquals(setOf("doll"), kept(listOf(dollEp), doll))
    }

    @Test
    fun `multi subs isn't multi audio, dual audio with English is fine`() {
        val torrentioName = "[RD+] Torrentio\n1080p"
        val multiSubs = aio("ms", "Line.of.Fire.S01E09.1080p.WEBRip.mkv", "Line.of.Fire.S01E09.1080p.WEBRip.mkv\n👤 4 💾 2.1 GB\nMulti Subs / 🇷🇺 / 🇺🇦")
            .copy(name = torrentioName)
        val dual = aio("dual", "Line.of.Fire.S01E09.1080p.WEB.Dual.Audio.mkv", "Dual Audio / 🇷🇺")
        assertEquals(setOf("dual"), kept(listOf(multiSubs, dual), lineOfFire))
    }

    @Test
    fun `untagged releases are kept`() {
        val untagged = aio("plain", "Line.of.Fire.2026.S01E09.1080p.WEB.h264-ETHEL.mkv", "💾 Size: 1.9 GB")
        assertEquals(setOf("plain"), kept(listOf(untagged), lineOfFire))
    }
}
