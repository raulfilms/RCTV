package com.nuvio.tv.data.dvr

import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * RCTV Cloud DVR (owner: "que todo esté linkeado"): a recording is found from a game (Sports, a
 * team, a league, Home) and from a Guide program (the Guide, a channel's page), whichever screen it
 * was added from; and the same game isn't recorded twice.
 */
class DvrLinksTest {

    private val hour = 60L * 60 * 1000
    private val min = 60L * 1000
    private val kickoff = 1_800_000_000_000L

    /** The test's game finder: both teams' last words in the program's title or subtitle. */
    private val score = DvrLinks.GameScore { program, game ->
        val text = DvrRules.plain(listOfNotNull(program.title, program.subtitle).joinToString(" "))
        val home = (listOf(game.homeTeamName) + game.homeTeamAliases).map { DvrRules.plain(it) }
        val away = (listOf(game.awayTeamName) + game.awayTeamAliases).map { DvrRules.plain(it) }
        val start = game.startTimeMs ?: return@GameScore 0
        val inWindow = program.endMs > start && program.startMs < start + 4 * hour
        if (inWindow && home.any { " $text ".contains(" $it ") } && away.any { " $text ".contains(" $it ") }) 100 else 0
    }

    private fun rec(
        key: String,
        kind: String = DvrRules.KIND_SPORTS,
        title: String = "",
        subtitle: String = "",
        channel: String = "",
        start: Long = kickoff,
        end: Long = kickoff + 3 * hour,
        status: DvrStatus = DvrStatus.RECORDING,
        espnId: String? = null,
        espnLeague: String? = null,
        teams: List<String> = emptyList(),
        channelNames: List<String> = emptyList(),
        epg: String? = null,
        used: String? = null
    ) = DvrRecording(
        id = "id-$key", eventKey = key, kind = kind, title = title, subtitle = subtitle, imageUrl = null,
        channelName = channel, channelLogo = null, startMs = start, endMs = end, status = status,
        durationSeconds = 0, expiresAtMs = null, mine = false, channelNames = channelNames,
        epgChannelId = epg, channelUsed = used, espnEventId = espnId, espnLeague = espnLeague, teams = teams
    )

    private fun game(id: String, home: String, away: String, start: Long = kickoff) = SportsEvent(
        id = id, name = "$away at $home", sportName = "Football", leagueId = "football:nfl", leagueName = "NFL",
        homeTeamId = null, homeTeamName = home, homeTeamBadgeUrl = null, awayTeamId = null, awayTeamName = away,
        awayTeamBadgeUrl = null, homeScore = null, awayScore = null, startTimeMs = start, venue = null,
        status = SportsEventStatus.LIVE, homeTeamAliases = listOf(home.substringAfterLast(' ')),
        awayTeamAliases = listOf(away.substringAfterLast(' '))
    )

    private fun channel(id: String, name: String, epg: String? = null, versionOf: String? = null) =
        LiveTvChannel(id = id, name = name, streamUrl = "", epgChannelId = epg, versionOf = versionOf)

    private fun program(title: String, start: Long, end: Long, subtitle: String? = null) =
        EpgProgram(channelId = "x", title = title, subtitle = subtitle, startMs = start, endMs = end)

    private val saintsEspn = "espn:football:nfl:401772000"

    // ------------------------------------------------------------------ from a game

    @Test
    fun `a game added from Sports is found from Sports by its id`() {
        val r = rec(saintsEspn, espnId = "401772000", espnLeague = "football/nfl", teams = listOf("Atlanta Falcons", "New Orleans Saints"))
        assertEquals(r, DvrLinks.forGame(listOf(r), game(saintsEspn, "Atlanta Falcons", "New Orleans Saints"), score))
    }

    @Test
    fun `a game recorded by its ESPN id under another key is still that game`() {
        val r = rec("espn:football:nfl:401772000", espnId = "401772000", espnLeague = "football/nfl")
        val other = rec("espn:football:nfl:401772999", espnId = "401772999", espnLeague = "football/nfl")
        assertEquals(r, DvrLinks.forGame(listOf(other, r), game(saintsEspn, "Atlanta Falcons", "New Orleans Saints"), score))
    }

    @Test
    fun `a game added from the Guide that ESPN didn't know is found from Sports by its teams and time`() {
        val r = rec("guide:fox5:${kickoff - 5 * min}", title = "NFL Football", subtitle = "Saints at Falcons",
            channel = "FOX 5 New York", start = kickoff - 5 * min)
        assertEquals(r, DvrLinks.forGame(listOf(r), game(saintsEspn, "Atlanta Falcons", "New Orleans Saints"), score))
    }

    @Test
    fun `another game, or the same teams another week, isn't it`() {
        val r = rec("guide:fox5:$kickoff", title = "NFL Football", subtitle = "Saints at Falcons", channel = "FOX 5")
        assertNull(DvrLinks.forGame(listOf(r), game(saintsEspn, "Dallas Cowboys", "Philadelphia Eagles"), score))
        assertNull(DvrLinks.forGame(listOf(r), game(saintsEspn, "Atlanta Falcons", "New Orleans Saints", start = kickoff + 7 * 24 * hour), score))
        val news = rec("guide:fox5:$kickoff", kind = DvrRules.KIND_NEWS, title = "Saints at Falcons preview", channel = "FOX 5")
        assertNull(DvrLinks.forGame(listOf(news), game(saintsEspn, "Atlanta Falcons", "New Orleans Saints"), score))
    }

    // ------------------------------------------------------------------ its name and teams

    @Test
    fun `a recorded game is named by its two teams, a show isn't`() {
        val lakers = rec("espn:basketball:nba:401910232", title = "Los Angeles Lakers at New Orleans Pelicans", subtitle = "NBA League Pass",
            espnId = "401910232", espnLeague = "basketball/nba", teams = listOf("New Orleans Pelicans", "Los Angeles Lakers"))
        assertEquals("Los Angeles Lakers at New Orleans Pelicans", DvrLinks.gameNameOf(lakers))
        assertEquals("New Orleans Pelicans" to "Los Angeles Lakers", DvrLinks.teamsOf(lakers))
        assertNull(DvrLinks.gameNameOf(rec("guide:fnc:1", kind = DvrRules.KIND_NEWS, title = "The Five", channel = "FOX News Channel")))
    }

    @Test
    fun `its name says who is home, whatever the order of its list of teams`() {
        val heat = rec("espn:basketball:nba:401910233", title = "Miami Heat at Oklahoma City Thunder", espnId = "401910233",
            espnLeague = "basketball/nba", teams = listOf("Miami Heat", "Oklahoma City Thunder"))
        assertEquals("Oklahoma City Thunder" to "Miami Heat", DvrLinks.teamsOf(heat))
        val noName = rec("espn:soccer:esp.1:1", title = "Barcelona vs Espanyol", teams = listOf("Barcelona", "Espanyol"))
        assertEquals("Barcelona" to "Espanyol", DvrLinks.teamsOf(noName))
    }

    // ------------------------------------------------------------------ its channel (the live player)

    @Test
    fun `a recording's channel is the Guide's first, then a game's channel kept out of it`() {
        val fnc = channel("fnc", "FOX News Channel")
        val bulls = channel("b", "NBA: Chicago Bulls")
        val news = rec("guide:x:1", kind = DvrRules.KIND_NEWS, channel = "FOX News Channel")
        assertEquals(fnc, DvrLinks.channelOf(news, listOf(fnc), listOf(fnc, bulls)))
        val game = rec("espn:basketball:nba:1", used = "NBA: Chicago Bulls")
        assertEquals(bulls, DvrLinks.channelOf(game, listOf(fnc), listOf(fnc, bulls)))
        assertNull(DvrLinks.channelOf(rec("espn:basketball:nba:2", used = "NBA: Miami Heat"), listOf(fnc), listOf(fnc, bulls)))
    }

    // ------------------------------------------------------------------ from the Guide

    @Test
    fun `a program added from the Guide is found by its own id`() {
        val fnc = channel("fnc", "Fox News Channel")
        val five = program("The Five", kickoff, kickoff + hour)
        val r = rec("guide:fnc:$kickoff", kind = DvrRules.KIND_NEWS, title = "The Five", channel = "Fox News Channel", end = kickoff + hour)
        assertEquals(r, DvrLinks.forProgram(listOf(r), fnc, five, score))
    }

    @Test
    fun `a game added from Sports is found in the Guide by its teams on whatever channel shows it`() {
        val r = rec(saintsEspn, channel = "FOX", espnId = "401772000", espnLeague = "football/nfl",
            teams = listOf("Atlanta Falcons", "New Orleans Saints"), start = kickoff, end = kickoff + 3 * hour + 15 * min)
        val fox5 = channel("fox5", "US| FOX 5 New York (WNYW)")
        // The Guide starts it at 1:00 with the pregame on before it.
        val game = program("NFL Football", kickoff - 25 * min, kickoff + 3 * hour, subtitle = "New Orleans Saints at Atlanta Falcons")
        val pregame = program("FOX NFL Kickoff", kickoff - 2 * hour, kickoff - 25 * min)
        assertEquals(r, DvrLinks.forProgram(listOf(r), fox5, game, score))
        assertNull(DvrLinks.forProgram(listOf(r), fox5, pregame, score))
    }

    @Test
    fun `the same channel by its guide, its other name or the channel really recorded from`() {
        val c = channel("abc7", "ABC 7 New York", epg = "WABC.us")
        val p = program("World News Tonight", kickoff, kickoff + 30 * min)
        val byGuide = rec("espn:x:y:1", kind = DvrRules.KIND_NEWS, channel = "ABC", epg = "WABC.us", end = kickoff + 30 * min)
        val byName = rec("espn:x:y:2", kind = DvrRules.KIND_NEWS, channel = "ABC", channelNames = listOf("abc 7 new york"), end = kickoff + 30 * min)
        val byUsed = rec("espn:x:y:3", kind = DvrRules.KIND_NEWS, channel = "ABC", used = "ABC 7 NEW YORK", end = kickoff + 30 * min)
        assertEquals(byGuide, DvrLinks.forProgram(listOf(byGuide), c, p, score))
        assertEquals(byName, DvrLinks.forProgram(listOf(byName), c, p, score))
        assertEquals(byUsed, DvrLinks.forProgram(listOf(byUsed), c, p, score))
    }

    @Test
    fun `the show after a game that ran long on the same channel isn't the game`() {
        val c = channel("fox5", "FOX 5")
        val r = rec("guide:fox5:$kickoff", title = "NFL Football", channel = "FOX 5", end = kickoff + 3 * hour).copy(endedAtMs = kickoff + 3 * hour + 40 * min)
        val postgame = program("The OT", kickoff + 3 * hour, kickoff + 3 * hour + hour)
        assertNull(DvrLinks.forProgram(listOf(r), c, postgame, score))
    }

    @Test
    fun `another version of the channel is the same channel`() {
        val backup = channel("fnc-hd", "Fox News HD", versionOf = "fnc")
        val p = program("The Five", kickoff, kickoff + hour)
        val r = rec("guide:fnc:$kickoff", kind = DvrRules.KIND_NEWS, title = "The Five", end = kickoff + hour)
        assertEquals(r, DvrLinks.forProgram(listOf(r), backup, p, score))
    }

    // ------------------------------------------------------------------ adding

    @Test
    fun `adding the same game from another screen asks for the recording already there`() {
        val fromGuide = rec("guide:fox5:${kickoff - 25 * min}", title = "NFL Football", subtitle = "New Orleans Saints at Atlanta Falcons",
            channel = "FOX 5", start = kickoff - 25 * min, status = DvrStatus.SCHEDULED)
        val fromSports = DvrEventInfo(
            eventKey = saintsEspn, kind = DvrRules.KIND_SPORTS, title = "New Orleans Saints at Atlanta Falcons",
            channelName = "FOX", startMs = kickoff, endMs = kickoff + 3 * hour, espnEventId = "401772000",
            espnLeague = "football/nfl", teams = listOf("Atlanta Falcons", "New Orleans Saints")
        )
        assertEquals(fromGuide, DvrLinks.sameEvent(listOf(fromGuide), fromSports, score))
    }

    @Test
    fun `a failed recording or another game isn't asked for again`() {
        val failed = rec(saintsEspn, status = DvrStatus.FAILED, espnId = "401772000")
        val info = DvrEventInfo(eventKey = saintsEspn, kind = DvrRules.KIND_SPORTS, title = "x", channelName = "FOX",
            startMs = kickoff, endMs = kickoff + 3 * hour, espnEventId = "401772000")
        assertNull(DvrLinks.sameEvent(listOf(failed), info, score))
        val other = rec("espn:football:nfl:5", espnId = "5", channel = "CBS", teams = listOf("Dallas Cowboys", "Philadelphia Eagles"))
        assertNull(DvrLinks.sameEvent(listOf(other), info.copy(teams = listOf("Atlanta Falcons", "New Orleans Saints")), score))
    }

    @Test
    fun `a nickname is a team's own last word`() {
        assertEquals(listOf("Saints"), DvrLinks.nicknameOf("New Orleans Saints"))
        assertEquals(emptyList<String>(), DvrLinks.nicknameOf("Manchester United"))
        assertEquals(emptyList<String>(), DvrLinks.nicknameOf("Arsenal"))
    }
}
