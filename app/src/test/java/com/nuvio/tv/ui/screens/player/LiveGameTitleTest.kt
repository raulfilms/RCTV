package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/** RCTV (owner: "como el título del juego… como YouTube TV"): the game's name in the player. */
class LiveGameTitleTest {

    private fun game(id: String, home: String, away: String, name: String = "$away at $home", sport: String? = null) = SportsEvent(
        id = id, name = name, sportName = sport, leagueId = null, leagueName = null,
        homeTeamId = null, homeTeamName = home, homeTeamBadgeUrl = null,
        awayTeamId = null, awayTeamName = away, awayTeamBadgeUrl = null,
        homeScore = null, awayScore = null, startTimeMs = null, venue = null, status = SportsEventStatus.LIVE
    )

    @Test
    fun usSportsReadAwayAtHome() {
        assertEquals(
            "New Orleans Saints at Carolina Panthers",
            LiveGameTitle.of(game("espn:football:nfl:401", "Carolina Panthers", "New Orleans Saints", name = "NFL: New Orleans Saints"))
        )
        assertEquals("Boston Celtics at Miami Heat", LiveGameTitle.of(game("espn:basketball:nba:1", "Miami Heat", "Boston Celtics")))
    }

    @Test
    fun soccerReadsHomeVsAway() {
        assertEquals("Real Madrid vs Barcelona", LiveGameTitle.of(game("espn:soccer:esp.1:9", "Real Madrid", "Barcelona")))
    }

    @Test
    fun aFightOrARaceKeepsItsName() {
        assertEquals("UFC 320: Main Card", LiveGameTitle.of(game("espn:mma:ufc:5", "Fighter A", "Fighter B", name = "UFC 320: Main Card")))
        assertEquals("Daytona 500", LiveGameTitle.of(game("espn:racing:nascar-premier:7", "Daytona 500", "", name = "Daytona 500")))
    }
}
