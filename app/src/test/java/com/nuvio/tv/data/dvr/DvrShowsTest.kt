package com.nuvio.tv.data.dvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV Cloud DVR (owner): the account's recordings by show, the same on every profile. */
class DvrShowsTest {

    private fun rec(
        id: String,
        title: String,
        endHour: Long,
        rule: String? = null,
        ruleTitle: String = "",
        status: DvrStatus = DvrStatus.RECORDED,
        ruleImage: String? = null
    ) = DvrRecording(
        id = id, eventKey = "guide:$id", kind = "news", title = title, subtitle = "", imageUrl = null,
        channelName = "FOX News Channel", channelLogo = "https://logo/fnc.png",
        startMs = (endHour - 1) * 3_600_000L, endMs = endHour * 3_600_000L, status = status,
        durationSeconds = 3600, expiresAtMs = null, mine = false,
        ruleId = rule, ruleKind = if (rule != null) "news" else "", ruleTitle = ruleTitle, ruleImage = ruleImage
    )

    @Test
    fun aShowsRecordingsAreOneTileNewestFirst() {
        val list = listOf(
            rec("a", "The Five", 10, rule = "r5", ruleTitle = "The Five"),
            rec("b", "The Five", 34, rule = "r5", ruleTitle = "The Five"),
            rec("c", "MIA @ CHI", 20),
            rec("d", "Miami Heat game", 40, rule = "heat", ruleTitle = "Miami Heat", ruleImage = "https://logo/heat.png"),
            rec("e", "The Five", 58, rule = "r5", ruleTitle = "The Five", status = DvrStatus.RECORDING)
        )
        val shows = DvrShows.completed(list)
        assertEquals(listOf("rule:heat", "rule:r5", "rec:c"), shows.map { it.key })
        val five = shows[1]
        assertEquals("The Five", five.title)
        assertEquals(listOf("b", "a"), five.recordings.map { it.id })
        assertTrue(five.isGroup)
        assertEquals("https://logo/heat.png", shows[0].imageUrl)
        assertFalse(shows[2].isGroup)
        assertEquals("https://logo/fnc.png", shows[2].imageUrl)
    }

    @Test
    fun homeGetsEachShowsNewestRecording() {
        val list = listOf(
            rec("a", "The Five", 10, rule = "r5", ruleTitle = "The Five"),
            rec("b", "The Five", 34, rule = "r5", ruleTitle = "The Five"),
            rec("c", "MIA @ CHI", 20),
            rec("x", "Outnumbered", 50, rule = "ro", ruleTitle = "Outnumbered", status = DvrStatus.FAILED)
        )
        assertEquals(listOf("b", "c"), DvrShows.latest(list, 20).map { it.id })
        assertEquals(listOf("b"), DvrShows.latest(list, 1).map { it.id })
    }

    @Test
    fun eventsKeepsOneTimeThingsShowsGoToDvr() {
        fun r(id: String, rule: String?, kind: String, origin: String?, status: DvrStatus = DvrStatus.RECORDED) =
            rec(id, id, 10, rule = rule, status = status).copy(ruleKind = kind, ruleOrigin = origin)
        val list = listOf(
            // News (Jesse Watters): a show from its first recording.
            r("n1", "news", "news", "guide:watters"),
            // A TV show (Jesse Watters Primetime, Jugando pelota dura): a show from its first recording.
            r("s1", "show", "event", "guide:show", DvrStatus.RECORDED),
            r("s2", "show", "event", "guide:show", DvrStatus.SCHEDULED),
            r("j1", "jugando", "event", "guide:jugando"),
            // A team's games are the team's (not an Events item).
            r("t1", "team", "team", "sports_team:saints"),
            r("t2", "team", "team", "sports_team:saints"),
            // Another profile's show: not this profile's item.
            r("o1", "other", "news", null),
            // One game added by itself: no rule.
            r("g1", null, "", null)
        )
        assertEquals(setOf("guide:watters", "guide:show", "guide:jugando"), DvrShows.showOrigins(list))
        // A one-time special stays in Events (the Guide's category says so).
        assertTrue(DvrShows.isOneTimeSpecial(listOf("Special")))
        assertTrue(DvrShows.isOneTimeSpecial(listOf("Awards")))
        assertTrue(DvrShows.isOneTimeSpecial(listOf("Desfile")))
        assertFalse(DvrShows.isOneTimeSpecial(listOf("News")))
        assertFalse(DvrShows.isOneTimeSpecial(listOf("Talk", "Sports talk")))
        assertFalse(DvrShows.isOneTimeSpecial(emptyList()))
    }

    @Test
    fun scheduledSoonestFirst() {
        val list = listOf(
            rec("late", "Late", 30, status = DvrStatus.SCHEDULED),
            rec("done", "Done", 5),
            rec("soon", "Soon", 20, status = DvrStatus.SCHEDULED),
            rec("now", "Now", 21, status = DvrStatus.RECORDING)
        )
        assertEquals(listOf("soon", "late"), DvrShows.scheduled(list).map { it.id })
    }
}
