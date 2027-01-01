package com.nuvio.tv.ui.screens.sports

import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 1 Jan 2027): the Guide's and Home's programs by the game they are. */
class GuideGameNamesTest {

    private val min = 60_000L
    private val tip = 1_798_761_600_000L

    private fun game(id: String, home: Pair<String, String>, away: Pair<String, String>, start: Long = tip, on: String? = null) = SportsEvent(
        id = "espn:basketball:nba:$id", name = "AWY @ HOM", sportName = "Basketball", leagueId = "basketball:nba", leagueName = "NBA",
        homeTeamId = null, homeTeamName = home.first, homeTeamBadgeUrl = null,
        awayTeamId = null, awayTeamName = away.first, awayTeamBadgeUrl = null,
        homeScore = null, awayScore = null, startTimeMs = start, venue = null, status = SportsEventStatus.UPCOMING,
        homeTeamAliases = listOf(home.second, home.first), awayTeamAliases = listOf(away.second, away.first), broadcast = on
    )

    private val lakers = game("1", "Pelicans" to "New Orleans Pelicans", "Lakers" to "Los Angeles Lakers", on = "ESPN")
    private val heat = game("2", "Thunder" to "Oklahoma City Thunder", "Heat" to "Miami Heat", start = tip + 30 * min)
    private val games = listOf(lakers, heat)

    private fun program(title: String, subtitle: String? = null, start: Long = tip - 5 * min, hours: Double = 2.5, text: String? = null) = EpgProgram(
        channelId = "c", title = title, subtitle = subtitle, description = text, startMs = start, endMs = start + (hours * 60 * min).toLong(),
        category = "Sports"
    )

    private fun channel(name: String) = LiveTvChannel(id = name, name = name, streamUrl = "", country = "US")

    @Test
    fun aProgramIsItsGame() {
        val nba = channel("NBA TV")
        assertEquals("Los Angeles Lakers at New Orleans Pelicans", GuideGameNames.work(program("NBA Basketball", "Lakers at Pelicans"), nba, games))
        assertEquals("Miami Heat at Oklahoma City Thunder",
            GuideGameNames.work(program("NBA Basketball", start = tip + 30 * min, text = "The Heat visit the Thunder in Oklahoma City."), nba, games))
    }

    @Test
    fun onlyTheLeagueSaidItsChannelsGame() {
        // ESPN shows one game then: that one; NBA TV's isn't known.
        assertEquals("Los Angeles Lakers at New Orleans Pelicans", GuideGameNames.work(program("NBA Basketball"), channel("ESPN"), games))
        assertNull(GuideGameNames.work(program("NBA Basketball"), channel("NBA TV"), games))
        // Another hour: another game.
        assertNull(GuideGameNames.work(program("NBA Basketball", start = tip + 180 * min), channel("ESPN"), games))
    }

    @Test
    fun whatIsNotAGameKeepsItsName() {
        assertNull(GuideGameNames.work(program("SportsCenter", hours = 1.0), channel("ESPN"), games))
        assertNull(GuideGameNames.work(program("NBA Countdown", "Lakers at Pelicans", start = tip - 60 * min, hours = 1.2), channel("ESPN"), games))
        assertTrue(GuideGameNames.mayBeGame(program("Anything")))
        assertFalse(GuideGameNames.mayBeGame(program("The Five").copy(category = "News")))
    }

    @Test
    fun theSameGamesAreNotAnotherVersion() {
        GuideGameNames.learn(games)
        val version = GuideGameNames.version.value
        GuideGameNames.learn(games.map { it.copy(homeScore = 10) })
        assertEquals(version, GuideGameNames.version.value)
        GuideGameNames.learn(listOf(lakers))
        assertEquals(version + 1, GuideGameNames.version.value)
        GuideGameNames.learn(emptyList())
    }
}
