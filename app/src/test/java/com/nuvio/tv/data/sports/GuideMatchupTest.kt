package com.nuvio.tv.data.sports

import com.nuvio.tv.domain.model.SportsTeam
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** RCTV (owner, 1 Jan 2027): a guide's program by the two teams its own words say. */
class GuideMatchupTest {

    private fun team(league: String, name: String) = SportsTeam(
        id = name, name = name, leagueId = league, badgeUrl = "https://a.espncdn.com/i/teamlogos/x/500/${name.length}.png", color = "552583"
    )

    @Before
    fun teams() = TeamDirectory.learn(
        listOf("Los Angeles Lakers", "New Orleans Pelicans", "Los Angeles Clippers", "Miami Heat", "Oklahoma City Thunder",
            "Philadelphia 76ers", "Portland Trail Blazers").map { team("basketball:nba", it) } +
            listOf("New Orleans Saints", "Atlanta Falcons", "New York Giants").map { team("football:nfl", it) } +
            listOf("Boston Red Sox", "Chicago White Sox", "New York Yankees").map { team("baseball:mlb", it) } +
            listOf("Texas Longhorns", "Texas A&M Aggies", "Wake Forest Demon Deacons").map { team("football:college-football", it) }
    )

    @After
    fun none() = TeamDirectory.learn(listOf(team("none:none", "None")))

    @Test
    fun aTeamIsFoundByItsNames() {
        assertEquals("Los Angeles Lakers", TeamDirectory.find("basketball:nba", "Lakers")?.name)
        assertEquals("New Orleans Pelicans", TeamDirectory.find("basketball/nba", "New Orleans Pelicans")?.name)
        assertEquals("Philadelphia 76ers", TeamDirectory.find("basketball:nba", "Sixers")?.name)
        assertEquals("New Orleans Saints", TeamDirectory.find("football:nfl", "New Orleans")?.name)
        // Two teams have it, or none does.
        assertNull(TeamDirectory.find("basketball:nba", "Los Angeles"))
        assertNull(TeamDirectory.find("baseball:mlb", "Sox"))
        assertNull(TeamDirectory.find("football:college-football", "Texas"))
        assertNull(TeamDirectory.find("basketball:nba", "Saints"))
        assertNull(TeamDirectory.find(null, "Lakers"))
    }

    @Test
    fun theGuidesWordsBecomeTheGame() {
        assertEquals("Los Angeles Lakers at New Orleans Pelicans", GuideMatchup.of("NBA Basketball", "Lakers at Pelicans"))
        assertEquals("Los Angeles Lakers at New Orleans Pelicans", GuideMatchup.of("NBA Basketball", "Los Angeles Lakers at New Orleans Pelicans"))
        assertEquals("Miami Heat vs Oklahoma City Thunder", GuideMatchup.of("NBA: Heat vs. Thunder", null))
        assertEquals("Miami Heat at Oklahoma City Thunder", GuideMatchup.of("NBA Basketball Heat @ Thunder (LIVE)", null))
        assertEquals("New Orleans Saints at Atlanta Falcons", GuideMatchup.of("NFL Football", "Saints at Falcons"))
        // Only the channel says the league, or nothing does.
        assertEquals("Miami Heat at Oklahoma City Thunder", GuideMatchup.of("Heat at Thunder", "", "NBA League Pass"))
        assertEquals("New York Yankees at Boston Red Sox", GuideMatchup.of("Yankees at Red Sox", null))
    }

    @Test
    fun teamsItDoesntKnowStayAsTheGuideHasThem() {
        assertEquals("Texas at Wake Forest", GuideMatchup.of("College Football", "Texas at Wake Forest"))
        assertEquals("Betis vs Sevilla", GuideMatchup.of("LaLiga Soccer", "Betis vs. Sevilla"))
    }

    @Test
    fun whatIsNotAGameKeepsItsName() {
        assertNull(GuideMatchup.of("America Says", "Puppy Pals vs. Dancing Queens", "Game Show Network"))
        assertNull(GuideMatchup.of("Breakfast at Tiffany's", null))
        assertNull(GuideMatchup.of("NBA Basketball", null))
        assertNull(GuideMatchup.of("NBA Classics", "Lakers vs. Heat"))
        assertNull(GuideMatchup.of("Lakers Pregame", "Lakers at Pelicans"))
        assertNull(GuideMatchup.of("UFC 300", "Pereira vs. Hill"))
        assertNull(GuideMatchup.of("The Herd With Colin Cowherd", "", "Fox Sports 1"))
        assertNull(GuideMatchup.of("Special Report With Bret Baier", "", "FOX News Channel"))
    }
}
