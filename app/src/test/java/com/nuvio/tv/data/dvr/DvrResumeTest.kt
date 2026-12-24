package com.nuvio.tv.data.dvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** RCTV (owner: "Resume from last watch"): when it's offered, and the choices around it. */
class DvrResumeTest {

    private val hour = 3_600_000L
    private val minute = 60_000L

    // A one-hour show from 20:00 (the recorder starts at 19:55).
    private fun rec(status: DvrStatus = DvrStatus.RECORDED, durationSeconds: Long = 3900) = DvrRecording(
        id = "r1", eventKey = "guide:r1", kind = "news", title = "The Five", subtitle = "", imageUrl = null,
        channelName = "FOX News Channel", channelLogo = null,
        startMs = 20 * hour, endMs = 21 * hour, status = status,
        durationSeconds = durationSeconds, expiresAtMs = null, mine = true
    )

    @Test
    fun notWatchedHasNoResume() {
        assertNull(DvrResume.resumeMs(null, rec(), 22 * hour))
    }

    @Test
    fun aMinuteOfTheShowItselfIsWatched() {
        // 5 minutes of pre-roll, then less than a minute of the show: not watched.
        assertNull(DvrResume.resumeMs(5 * minute + 30_000L to 0L, rec(), 22 * hour))
        assertEquals(20 * minute, DvrResume.resumeMs(20 * minute to 0L, rec(), 22 * hour))
    }

    @Test
    fun watchedToTheEndCountsAsNotWatched() {
        // 65 minutes long: within its last 2 minutes is the end.
        assertNull(DvrResume.resumeMs(64 * minute to 0L, rec(), 22 * hour))
        assertEquals(62 * minute, DvrResume.resumeMs(62 * minute to 0L, rec(), 22 * hour))
    }

    @Test
    fun stillRecordingMeasuresUpToLive() {
        val recording = rec(status = DvrStatus.RECORDING, durationSeconds = 0)
        val now = 20 * hour + 30 * minute // 35 minutes recorded
        assertEquals(20 * minute, DvrResume.resumeMs(20 * minute to 0L, recording, now))
        // Left a minute before live: Watch Live is the same thing.
        assertNull(DvrResume.resumeMs(34 * minute to 0L, recording, now))
    }

    @Test
    fun lengthFallsBackToThePlayerThenTheTimes() {
        assertEquals(3_900_000L, DvrResume.lengthOf(rec()))
        assertEquals(1_234_000L, DvrResume.lengthOf(rec(durationSeconds = 0), 1_234_000L))
        assertEquals(65 * minute, DvrResume.lengthOf(rec(durationSeconds = 0)))
    }

    @Test
    fun choicesInTheOwnersOrder() {
        val live = BeginOption.WATCH_LIVE
        val resume = BeginOption.RESUME
        val over = BeginOption.START_OVER
        assertEquals(listOf(live, resume, over), DvrResume.options(live = true, resume = true, startOver = true))
        assertEquals(listOf(live, over), DvrResume.options(live = true, resume = false, startOver = true))
        assertEquals(listOf(live), DvrResume.options(live = true, resume = false, startOver = false))
        assertEquals(listOf(resume, over), DvrResume.options(live = false, resume = true, startOver = true))
        assertEquals(listOf(over), DvrResume.options(live = false, resume = false, startOver = true))
        // One choice only: nothing is asked.
        assertEquals(live, DvrResume.only(DvrResume.options(live = true, resume = false, startOver = false)))
        assertEquals(over, DvrResume.only(DvrResume.options(live = false, resume = false, startOver = true)))
        assertNull(DvrResume.only(DvrResume.options(live = false, resume = true, startOver = true)))
    }

    @Test
    fun keyPlaysInTheOwnersOrder() {
        val live = BeginOption.WATCH_LIVE
        val resume = BeginOption.RESUME
        val plays = BeginOption.KEY_PLAYS
        val over = BeginOption.START_OVER
        // On now (owner's photo): Watch Live, Catch up to live through key plays, Start from beginning.
        assertEquals(listOf(live, plays, over), DvrResume.options(live = true, resume = false, startOver = true, keyPlays = true))
        // Watched before: Resume from last watch, Catch up with Key Plays, Start from beginning (last).
        assertEquals(listOf(live, resume, plays, over), DvrResume.options(live = true, resume = true, startOver = true, keyPlays = true))
        // Over: Watch Key Plays, Resume from last watch (watched), Start from Beginning.
        assertEquals(listOf(plays, resume, over), DvrResume.options(live = false, resume = true, startOver = true, keyPlays = true))
        assertEquals(listOf(plays, over), DvrResume.options(live = false, resume = false, startOver = true, keyPlays = true))
        // Key plays are always a choice: something is asked.
        assertNull(DvrResume.only(DvrResume.options(live = false, resume = false, startOver = true, keyPlays = true)))
    }

    @Test
    fun aRecordedGamesPanelInTheOwnersWords() {
        val live = BeginOption.WATCH_LIVE
        val resume = BeginOption.RESUME
        val plays = BeginOption.KEY_PLAYS
        val over = BeginOption.START_OVER
        // On now: Join live, the flame, Start from beginning; started: Resume instead of Join live.
        assertEquals(listOf(live, plays, over), DvrResume.gameOptions(live = true, resume = false, keyPlays = true))
        assertEquals(listOf(resume, plays, over), DvrResume.gameOptions(live = true, resume = true, keyPlays = true))
        // No key plays (yet, or a fight): the same without the flame.
        assertEquals(listOf(live, over), DvrResume.gameOptions(live = true, resume = false, keyPlays = false))
        assertEquals(listOf(resume, over), DvrResume.gameOptions(live = true, resume = true, keyPlays = false))
        // Over: Watch Key Plays, Resume (started), Start from beginning.
        assertEquals(listOf(plays, resume, over), DvrResume.gameOptions(live = false, resume = true, keyPlays = true))
        assertEquals(listOf(over), DvrResume.gameOptions(live = false, resume = false, keyPlays = false))
    }
}
