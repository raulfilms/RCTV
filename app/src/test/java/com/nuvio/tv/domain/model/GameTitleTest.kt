package com.nuvio.tv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 1 Jan 2027): a game by its two teams' full names, wherever it shows. */
class GameTitleTest {

    private fun game(
        id: String, home: String, away: String, name: String,
        homeNames: List<String> = emptyList(), awayNames: List<String> = emptyList()
    ) = SportsEvent(
        id = id, name = name, sportName = null, leagueId = null, leagueName = null,
        homeTeamId = null, homeTeamName = home, homeTeamBadgeUrl = null,
        awayTeamId = null, awayTeamName = away, awayTeamBadgeUrl = null,
        homeScore = null, awayScore = null, startTimeMs = null, venue = null, status = SportsEventStatus.LIVE,
        homeTeamAliases = homeNames, awayTeamAliases = awayNames
    )

    @Test
    fun espnsShortNamesBecomeTheTeams() {
        assertEquals(
            "Los Angeles Lakers at New Orleans Pelicans",
            GameTitle.of(game("espn:basketball:nba:401910232", "Pelicans", "Lakers", "LAL @ NO",
                listOf("New Orleans Pelicans", "Pelicans"), listOf("Los Angeles Lakers", "Lakers")))
        )
        assertEquals(
            "Miami Heat at Oklahoma City Thunder",
            GameTitle.of(game("espn:basketball:nba:401910233", "Thunder", "Heat", "MIA @ OKC",
                listOf("Oklahoma City Thunder", "Thunder"), listOf("Miami Heat", "Heat")))
        )
        assertEquals(
            "Iowa State Cyclones at LSU Tigers",
            GameTitle.of(game("espn:football:college-football:1", "LSU", "Iowa State", "ISU @ LSU",
                listOf("LSU Tigers", "LSU", "Tigers"), listOf("Iowa State Cyclones", "Iowa State", "Cyclones")))
        )
    }

    @Test
    fun soccerReadsHomeVsAwayAndWithoutOtherNamesItsOwn() {
        assertEquals("Manchester City vs Real Madrid",
            GameTitle.of(game("espn:soccer:uefa.champions:9", "Man City", "Real Madrid", "RMA @ MNC", listOf("Manchester City", "Man City"))))
        assertEquals("Lakers at Pelicans", GameTitle.of(game("espn:basketball:nba:1", "Pelicans", "Lakers", "LAL @ NO")))
        assertEquals("UFC 320", GameTitle.of(game("espn:mma:ufc:5", "A", "B", "UFC 320", listOf("Fighter A"))))
    }

    @Test
    fun shortNamesAreTold() {
        listOf("LAL @ NO", "LAS @ RMA", "MIA @ CHI", "TEX VS OU").forEach { assertTrue(it, GameTitle.isShort(it)) }
        listOf("Los Angeles Lakers at New Orleans Pelicans", "Lakers at Pelicans", "NBA Basketball", "").forEach { assertFalse(it, GameTitle.isShort(it)) }
    }
}
