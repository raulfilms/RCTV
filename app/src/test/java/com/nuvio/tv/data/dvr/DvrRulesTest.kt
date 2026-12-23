package com.nuvio.tv.data.dvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV Cloud DVR: what's recorded (sports, news, events) and what the TV sends and reads. */
class DvrRulesTest {

    @Test
    fun `news is found by its words or its category, a drama isn't`() {
        assertTrue(DvrRules.isNews("ABC World News Tonight", emptyList()))
        assertTrue(DvrRules.isNews("Noticiero Univisión", emptyList()))
        assertTrue(DvrRules.isNews("Anderson Cooper 360", listOf("News")))
        assertFalse(DvrRules.isNews("The Newsroom", listOf("Drama")))
        assertFalse(DvrRules.isNews("Grey's Anatomy", listOf("Series")))
    }

    @Test
    fun `kinds`() {
        assertEquals("sports", DvrRules.kindOf(isGame = true, isNews = true))
        assertEquals("news", DvrRules.kindOf(isGame = false, isNews = true))
        assertEquals("event", DvrRules.kindOf(isGame = false, isNews = false))
    }

    @Test
    fun `a game's espn id gives its league and event`() {
        assertEquals("basketball/nba" to "401585", DvrRules.espnParts("espn:basketball:nba:401585"))
        assertEquals("soccer/eng.1" to "7001", DvrRules.espnParts("espn:soccer:eng.1:7001"))
        assertNull(DvrRules.espnParts("guide:abc:1700000000000"))
    }

    @Test
    fun `networks in order without repeats`() {
        assertEquals(listOf("ESPN", "ABC", "ESPN+"), DvrRules.networks("ESPN/ABC • ESPN+, ESPN"))
        assertTrue(DvrRules.networks(null).isEmpty())
    }

    @Test
    fun `only what hasn't ended, with a channel (or a game's teams), up to 12 hours`() {
        val now = 1_800_000_000_000L
        val news = DvrEventInfo(eventKey = "guide:c1:1", kind = "news", title = "Evening News", channelName = "ABC",
            startMs = now + 3_600_000, endMs = now + 5_400_000)
        assertTrue(DvrRules.recordable(news, now))
        assertFalse(DvrRules.recordable(news.copy(endMs = now - 1), now))
        assertFalse(DvrRules.recordable(news.copy(endMs = news.startMs + 13 * 3_600_000L), now))
        assertFalse(DvrRules.recordable(news.copy(channelName = ""), now))
        assertTrue(DvrRules.recordable(news.copy(kind = "sports", channelName = "", teams = listOf("Heat", "Celtics")), now))
    }

    @Test
    fun `the request carries its times and nothing unsafe`() {
        val json = DvrRules.requestJson(DvrEventInfo(eventKey = "guide:c1:1", kind = "news", title = "Evening News",
            channelName = "ABC", channelNames = listOf("ABC", "ABC HD"), imageUrl = "javascript:x",
            startMs = 1_800_000_000_000L, endMs = 1_800_001_800_000L))
        assertEquals("2027-01-15T08:00:00Z", json.optString("start_at"))
        assertEquals(1, json.optJSONArray("channel_names")!!.length())
        assertEquals("", json.optString("image_url"))
    }

    @Test
    fun `a recording still looking for its channel isn't offered yet`() {
        fun rec(status: DvrStatus, seconds: Long, used: String?) = DvrRecording(
            id = "r", eventKey = "k", kind = "sports", title = "Heat at Bulls", subtitle = "", imageUrl = null,
            channelName = "", channelLogo = null, startMs = 0L, endMs = 1L, status = status, durationSeconds = seconds,
            expiresAtMs = null, mine = true, channelUsed = used
        )
        assertTrue(!rec(DvrStatus.RECORDING, 0L, null).playable)
        assertTrue(rec(DvrStatus.RECORDING, 0L, "NBA: Chicago Bulls").playable)
        assertTrue(rec(DvrStatus.RECORDING, 12L, null).playable)
        assertTrue(rec(DvrStatus.RECORDED, 0L, null).playable)
        assertTrue(!rec(DvrStatus.FAILED, 0L, null).playable)
    }

    @Test
    fun `the website's list`() {
        val parsed = DvrRules.parseList("""{"record_limit":10,"recordings":[
            {"id":"a1","event_key":"espn:basketball:nba:1","kind":"sports","title":"Heat at Celtics","image_url":"",
             "channel_name":"ESPN","start_at":"2026-12-04T23:00:00+00:00","end_at":"2026-12-05T01:30:00.123456+00:00",
             "status":"recording","expires_at":null,"duration_seconds":600,"mine":true},
            {"id":"b","event_key":"x","status":"weird","start_at":"2026-12-03T23:00:00+00:00","end_at":"2026-12-03T23:30:00+00:00"}]}""")
        assertNotNull(parsed)
        assertEquals(10, parsed!!.first)
        assertEquals(1, parsed.second.size)
        val r = parsed.second[0]
        assertEquals(DvrStatus.RECORDING, r.status)
        assertTrue(r.playable && r.mine)
        assertEquals(1_796_434_200_123L, r.endMs)
        assertNull(DvrRules.parseList("<html>"))
    }

    @Test
    fun `a moment's place in a recording is from when the recorder really started`() {
        val parsed = DvrRules.parseList("""{"record_limit":10,"recordings":[
            {"id":"a","event_key":"k1","status":"recording","start_at":"2026-12-04T23:00:00+00:00",
             "end_at":"2026-12-05T01:00:00+00:00","started_at":"2026-12-04T22:55:02+00:00","priority":true},
            {"id":"b","event_key":"k2","status":"recording","start_at":"2026-12-04T23:00:00+00:00",
             "end_at":"2026-12-05T01:00:00+00:00"}]}""")!!.second
        val started = parsed[0]
        val start = started.startMs
        assertEquals(start - 298_000L, started.recordedFromMs)
        assertEquals(10L * 60 * 1000 + 298_000L, started.positionAt(start + 10L * 60 * 1000))
        assertEquals(0L, started.positionAt(start - 20L * 60 * 1000))
        // Not told when it started: the recorder starts 5 minutes early.
        assertEquals(start - DvrRules.PRE_ROLL_MS, parsed[1].recordedFromMs)
        // ★ PRIORITY: said by the website, off when it doesn't say.
        assertEquals(true, started.priority)
        assertEquals(false, parsed[1].priority)
    }

    @Test
    fun `a recording plays only from the website's own function`() {
        val base = "https://p.supabase.co/functions/v1"
        assertEquals("$base/dvr-play?t=abc", DvrRules.parsePlayUrl("""{"url":"$base/dvr-play?t=abc"}""", base))
        assertNull(DvrRules.parsePlayUrl("""{"url":"https://evil.example/functions/v1/dvr-play?t=abc"}""", base))
    }

    @Test
    fun `a news program or show asks for its series with what the guide says`() {
        val info = DvrEventInfo(eventKey = "guide:c1:1", kind = "news", title = "Noticias D5", channelName = "Canal 5",
            startMs = 1_800_000_000_000L, endMs = 1_800_001_800_000L, series = true, channelKey = "c1",
            airing = DvrAiring(episodeTitle = "Edición estelar", originalAirDay = DvrRules.airDay(20426), isNew = true))
        val json = DvrRules.requestJson(info)
        assertTrue(json.optBoolean("series", false))
        assertEquals("c1", json.optString("channel_key"))
        assertEquals("20251204", json.optJSONObject("airing")!!.optString("original_air_day"))
        // An airing that already ended still asks for the next ones.
        assertTrue(DvrRules.recordable(info.copy(startMs = 1_000L, endMs = 2_000L), 1_800_000_000_000L))
        assertFalse(DvrRules.recordable(info.copy(startMs = 1_000L, endMs = 2_000L, series = false), 1_800_000_000_000L))
    }

    @Test
    fun `a guide program finds its recording`() {
        val now = 1_800_000_000_000L
        fun rec(id: String, key: String, channel: String, start: Long) =
            DvrRecording(id, key, "news", "News", "", null, channel, null, start, start + 1_800_000, DvrStatus.RECORDED, 0, null, true)
        val recordings = listOf(rec("a", "guide:c1:$now", "ABC HD", now), rec("b", "guide:c1:9", "ABC HD", now + 86_520_000),
            rec("c", "espn:basketball:nba:9", "ESPN HD", now + 7_200_000))
        assertEquals("a", DvrRules.recordingForProgram(recordings, "c1", "ABC HD", now)?.id)
        assertEquals("b", DvrRules.recordingForProgram(recordings, "c1", "ABC HD", now + 86_400_000)?.id)
        assertEquals("c", DvrRules.recordingForProgram(recordings, "c7", "ESPN HD", now + 7_260_000)?.id)
        assertNull(DvrRules.recordingForProgram(recordings, "c1", "ABC HD", now + 3_600_000))
    }

    @Test
    fun `My Teams become the teams the DVR follows, by their league, never one half known`() {
        val saints = com.nuvio.tv.domain.model.SportsTeam(id = "18", name = "New Orleans Saints", leagueId = "football:nfl", badgeUrl = "https://a.espncdn.com/no.png")
        val club = com.nuvio.tv.domain.model.SportsTeam(id = "360", name = "Manchester United", leagueId = "soccer:eng.1")
        val heat = com.nuvio.tv.domain.model.SportsTeam(id = "14", name = "Miami Heat", leagueId = "basketball:nba", badgeUrl = "http://x/heat.png")
        val teams = DvrRules.teamsToFollow(
            favoriteKeys = setOf("football:nfl/18", "soccer/360", "basketball:nba/14", "hockey:nhl/99", "77"),
            saved = listOf(saints, club, heat)
        )
        assertEquals(DvrRules.DvrTeam("football/nfl", "18", "New Orleans Saints", "https://a.espncdn.com/no.png"), teams["football:nfl/18"])
        assertEquals(DvrRules.DvrTeam("soccer/eng.1", "360", "Manchester United", ""), teams["soccer/360"])
        // Only an https badge goes.
        assertEquals("", teams["basketball:nba/14"]?.logo)
        // No name known yet (nor sent before): left out, never sent half known.
        assertNull(teams["hockey:nhl/99"])
        assertNull(teams["77"])
        // Sent before: kept while its details load again.
        val known = mapOf("hockey:nhl/99" to DvrRules.DvrTeam("hockey/nhl", "99", "Somebody", ""))
        assertEquals("Somebody", DvrRules.teamsToFollow(setOf("hockey:nhl/99"), emptyList(), known)["hockey:nhl/99"]?.name)
        // A team saved before teams had their league, by its saved details.
        assertEquals("football/nfl", DvrRules.teamsToFollow(setOf("18"), listOf(saints))["18"]?.league)
    }

    @Test
    fun `a TV show is recorded, a series isn't (the owner's examples)`() {
        // The guide's categories (Schedules Direct).
        assertTrue(DvrRules.isTvShow("The Tonight Show Starring Jimmy Fallon", listOf("Talk", "Comedy")))
        assertTrue(DvrRules.isTvShow("Jimmy Kimmel Live", listOf("Talk", "Comedy")))
        assertTrue(DvrRules.isTvShow("Family Feud", listOf("Game show")))
        assertTrue(DvrRules.isTvShow("The Five", listOf("News", "Talk")))
        assertTrue(DvrRules.isTvShow("Jesse Watters Primetime", listOf("News")))
        assertTrue(DvrRules.isTvShow("Hunting Hitler", listOf("Documentary", "History")))
        assertFalse(DvrRules.isTvShow("NCIS", listOf("Crime drama", "Action")))
        assertFalse(DvrRules.isTvShow("Young Sheldon", listOf("Sitcom", "Comedy")))
        assertFalse(DvrRules.isTvShow("Law & Order", listOf("Crime drama", "Drama")))
        assertFalse(DvrRules.isTvShow("Below Deck", listOf("Reality")))
        // No categories (an IPTV guide): TMDB's genres, then a few known names.
        assertTrue(DvrRules.isTvShow("Jimmy Fallon", emptyList(), listOf("Talk", "Comedy")))
        assertTrue(DvrRules.isTvShow("Blood and Fury", emptyList(), listOf("Documentary")))
        assertFalse(DvrRules.isTvShow("NCIS", emptyList(), listOf("Crime", "Drama", "Action & Adventure")))
        assertFalse(DvrRules.isTvShow("Below Deck", emptyList(), listOf("Reality")))
        assertFalse(DvrRules.isTvShow("Docudrama", emptyList(), listOf("Documentary", "Drama")))
        assertTrue(DvrRules.isTvShow("Celebrity Family Feud", emptyList(), listOf("Reality")))
        assertTrue(DvrRules.isTvShow("The Five", emptyList()))
        assertFalse(DvrRules.isTvShow("The Famous Five", emptyList()))
        assertFalse(DvrRules.isTvShow("Hawaii Five-0", emptyList()))
    }

    // RCTV Skip Ads: the list's ad breaks, only for a finished recording, in order and apart.
    @Test
    fun adBreaksComeWithAFinishedRecording() {
        val text = """{"record_limit":2,"recordings":[
            {"id":"a","event_key":"guide:x:1","status":"recorded","start_at":"2026-12-14T23:00:00Z","end_at":"2026-12-15T00:00:00Z",
             "ad_breaks":[[60,120.5],[100,130],[900,1080],[5,2],["x",3],[1200]]},
            {"id":"b","event_key":"guide:x:2","status":"recording","start_at":"2026-12-15T00:00:00Z","end_at":"2026-12-15T01:00:00Z",
             "ad_breaks":[[60,120]]},
            {"id":"c","event_key":"guide:x:3","status":"recorded","start_at":"2026-12-15T01:00:00Z","end_at":"2026-12-15T02:00:00Z"}]}"""
        val (_, list) = DvrRules.parseList(text)!!
        assertEquals(listOf(DvrAdBreak(60.0, 120.5), DvrAdBreak(900.0, 1080.0)), list[0].adBreaks)
        assertTrue(list[1].adBreaks.isEmpty())
        assertTrue(list[2].adBreaks.isEmpty())
    }

    // RCTV Cloud DVR (owner): each recording says which show or team it's from.
    @Test
    fun aRecordingSaysItsShow() {
        val text = """{"record_limit":2,"recordings":[
            {"id":"a","event_key":"guide:x:1","status":"recorded","start_at":"2026-12-14T23:00:00Z","end_at":"2026-12-15T00:00:00Z",
             "rule_id":"7c0e","rule_kind":"news","rule_title":"The Five","rule_image":"https://img/five.png"},
            {"id":"b","event_key":"espn:basketball:nba:1","status":"recorded","start_at":"2026-12-15T00:00:00Z","end_at":"2026-12-15T01:00:00Z",
             "rule_id":null,"rule_kind":"","rule_title":"","rule_image":"http://insecure/x.png"}]}"""
        val (_, list) = DvrRules.parseList(text)!!
        assertEquals("7c0e", list[0].ruleId)
        assertEquals("The Five", list[0].ruleTitle)
        assertEquals("https://img/five.png", list[0].ruleImage)
        assertEquals(null, list[1].ruleId)
        assertEquals(null, list[1].ruleImage)
    }

    @Test
    fun onNowCountsTheRecordersEarlyMinutesNotTheEnd() {
        // RCTV (owner, 23 Dec 2026): what's on now is watched for until it can be gone back in.
        val show = DvrEventInfo(eventKey = "guide:c1:1", kind = "news", title = "Evening News", channelName = "ABC",
            startMs = 10_000_000L, endMs = 13_600_000L)
        assertTrue(DvrRules.onNow(show, 10_000_000L))
        assertTrue(DvrRules.onNow(show, 13_599_999L))
        assertTrue(DvrRules.onNow(show, 10_000_000L - DvrRules.PRE_ROLL_MS))
        assertFalse(DvrRules.onNow(show, 10_000_000L - DvrRules.PRE_ROLL_MS - 1L))
        assertFalse(DvrRules.onNow(show, 13_600_000L))
    }
}
