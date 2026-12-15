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
}
