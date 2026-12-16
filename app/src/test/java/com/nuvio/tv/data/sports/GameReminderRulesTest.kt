package com.nuvio.tv.data.sports

import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner): a Library game's reminders, 10, 5 and 2 minutes before it starts. */
class GameReminderRulesTest {

    private val minute = 60_000L
    private val start = 1_000_000_000L

    private fun game(status: SportsEventStatus = SportsEventStatus.UPCOMING, detail: String? = null, id: String = "espn:football:nfl:401") = SportsEvent(
        id = id, name = "Atlanta Falcons at New Orleans Saints", sportName = "Football", leagueId = "football:nfl", leagueName = "NFL",
        homeTeamId = "18", homeTeamName = "New Orleans Saints", homeTeamBadgeUrl = null,
        awayTeamId = "1", awayTeamName = "Atlanta Falcons", awayTeamBadgeUrl = null,
        homeScore = null, awayScore = null, startTimeMs = start, venue = null, status = status, statusDetail = detail
    )

    @Test
    fun stagesAtTenFiveAndTwoMinutes() {
        assertNull(GameReminderRules.stageAt(11 * minute))
        assertEquals(ReminderStage.TEN, GameReminderRules.stageAt(10 * minute))
        assertEquals(ReminderStage.TEN, GameReminderRules.stageAt(6 * minute))
        assertEquals(ReminderStage.FIVE, GameReminderRules.stageAt(5 * minute))
        assertEquals(ReminderStage.FIVE, GameReminderRules.stageAt(3 * minute))
        assertEquals(ReminderStage.TWO, GameReminderRules.stageAt(2 * minute))
        assertEquals(ReminderStage.TWO, GameReminderRules.stageAt(0))
        assertNull(GameReminderRules.stageAt(-2 * minute))
    }

    @Test
    fun minutesAreRoundedUp() {
        assertEquals(10, GameReminderRules.minutesLeft(10 * minute))
        assertEquals(4, GameReminderRules.minutesLeft(3 * minute + 20_000))
        assertEquals(1, GameReminderRules.minutesLeft(20_000))
        assertEquals(0, GameReminderRules.minutesLeft(0))
    }

    @Test
    fun eachStageOnceAndWatchOnlyAtTwoMinutes() {
        val ten = GameReminderRules.due(game(), start - 9 * minute, emptySet())!!
        assertEquals(ReminderStage.TEN, ten.stage)
        assertFalse(ten.canWatch)
        assertNull(GameReminderRules.due(game(), start - 8 * minute, setOf(ten.key)))
        val two = GameReminderRules.due(game(), start - 90_000, setOf(ten.key))!!
        assertTrue(two.canWatch)
        assertEquals(2, two.minutesLeft)
    }

    @Test
    fun onlyUpcomingGamesWithTheirTimeSet() {
        val now = start - 30 * minute
        assertTrue(GameReminderRules.remindable(game(), now))
        assertFalse(GameReminderRules.remindable(game(status = SportsEventStatus.LIVE), now))
        assertFalse(GameReminderRules.remindable(game(status = SportsEventStatus.FINISHED), now))
        assertFalse(GameReminderRules.remindable(game(detail = "TBA"), now))
        assertFalse(GameReminderRules.remindable(game(detail = "Sun, Dec 20 - TBD"), now))
        assertFalse(GameReminderRules.remindable(game(detail = "Postponed"), now))
        assertFalse(GameReminderRules.remindable(game(), start - 27 * 60 * minute))
    }

    @Test
    fun theSameGameWhateverLeaguePath() {
        assertTrue(GameReminderRules.sameGame("espn:soccer:uefa.champions:123", "espn:soccer:esp.1:123"))
        assertFalse(GameReminderRules.sameGame("espn:soccer:esp.1:123", null))
    }
}
