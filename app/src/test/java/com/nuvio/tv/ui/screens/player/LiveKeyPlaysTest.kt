package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.DvrKeyPlays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV Key Plays (owner, 23 Dec 2026): reading the recorder's key plays and catching up through them. */
class LiveKeyPlaysTest {

    // What dvr-play gives (the recorder's keyplays.json without what it keeps for itself).
    private val answer = """
        {"v":1,"event":"401873139","league":"football/nfl","delay":28.5,"updated":1798032000,"final":false,
         "teams":{"12":{"abbr":"KC","name":"Kansas City Chiefs","logo":"https://a.espncdn.com/kc.png","home":true},
                  "17":{"abbr":"NE","name":"New England Patriots","logo":"https://a.espncdn.com/ne.png","home":false}},
         "plays":[
          {"id":"a","kind":"touchdown","text":"E.Raridon 6 Yd pass from T.DeVito","period":1,"periodText":"1st Quarter",
           "clock":"9:12","team":"17","away":7,"home":0,"wall":1798031000,"start":600.0,"end":632.0,
           "athlete":{"id":"5","name":"Eli Raridon","photo":"https://a.espncdn.com/i/headshots/nfl/players/full/5.png"}},
          {"id":"b","kind":"field_goal","text":"H.Butker 45 Yd Field Goal","period":1,"periodText":"1st Quarter",
           "clock":"2:01","team":"12","away":7,"home":3,"wall":1798031400,"start":1000.0,"end":1022.0},
          {"id":"bad","kind":"sack","start":50.0,"end":40.0},
          {"id":"c","kind":"sack","text":"T.DeVito sacked","period":2,"periodText":"2nd Quarter","clock":"14:00",
           "team":"12","away":7,"home":3,"wall":1798031800,"start":1400.0,"end":1420.0,
           "athlete":{"id":"9","name":"Chris Jones","photo":"http://not-https.example/x.png"}}
         ]}
    """.trimIndent()

    @Test
    fun readsTheRecordersKeyPlaysAndLeavesOutWhatIsWrong() {
        val keyPlays = DvrKeyPlays.parse(answer, nowMs = 1L)
        assertNotNull(keyPlays)
        keyPlays!!
        assertEquals(listOf("a", "b", "c"), keyPlays.plays.map { it.id })
        assertFalse(keyPlays.final)
        assertEquals("Eli Raridon", keyPlays.plays[0].athlete?.name)
        assertNull("only https pictures", keyPlays.plays[2].athlete?.photoUrl)
        assertEquals("KC", keyPlays.teams["12"]?.abbreviation)
        assertEquals(32_000L, keyPlays.plays[0].lengthMs)
        assertEquals("b", keyPlays.playAt(1010.0)?.id)
        assertNull(keyPlays.playAt(700.0))
        assertEquals(1, keyPlays.firstFrom(700.0))
        assertNull(DvrKeyPlays.parse("""{"v":2,"plays":[]}""", 1L))
        assertNull(DvrKeyPlays.parse("not json", 1L))
    }

    @Test
    fun theAddressIsTheRecordingsOwnWithKeyPlays() {
        assertEquals(
            "https://x.supabase.co/functions/v1/dvr-play?t=abc&keyplays=1",
            DvrKeyPlays.addressFor("https://x.supabase.co/functions/v1/dvr-play?t=abc")
        )
        assertNull(DvrKeyPlays.addressFor("http://x.supabase.co/functions/v1/dvr-play?t=abc"))
        assertNull(DvrKeyPlays.addressFor("https://x.supabase.co/functions/v1/dvr-play?t=abc&pictures=1"))
        assertTrue(DvrKeyPlays.isSportWithKeyPlays("football/nfl"))
        assertFalse(DvrKeyPlays.isSportWithKeyPlays("mma/ufc"))
    }

    private val recordedFrom = 1_000_000_000L
    private val moments get() = KeyPlaysRun.moments(DvrKeyPlays.parse(answer, 1L)!!, recordedFrom)

    @Test
    fun catchingUpPlaysOneAfterAnotherThenLive() {
        // From the beginning: play 1 of 3.
        var run = KeyPlaysRun.from("r", moments, recordedFrom)!!
        assertEquals(1, run.number)
        assertEquals(3, run.total)
        assertEquals(recordedFrom + 600_000L, run.current!!.startAtMs)
        // While it plays, it keeps playing.
        assertEquals(KeyPlaysRun.Step.Keep, run.step(recordedFrom + 610_000L))
        // At its end: the next one, from its start.
        val next = run.step(recordedFrom + 632_000L) as KeyPlaysRun.Step.Play
        run = next.run
        assertEquals("b", run.current!!.play.id)
        run = (run.step(recordedFrom + 1_022_000L) as KeyPlaysRun.Step.Play).run
        assertEquals("c", run.current!!.play.id)
        // After the last one: done (live, or the end of a finished game).
        assertEquals(KeyPlaysRun.Step.Done, run.step(recordedFrom + 1_420_000L))
    }

    @Test
    fun fromWherePersonLeftTheGame() {
        // Left at 800 s into the recording: the plays after it (the field goal first).
        val run = KeyPlaysRun.from("r", moments, recordedFrom + 800_000L)!!
        assertEquals("b", run.current!!.play.id)
        assertEquals(2, run.number)
        // Nothing after the last one.
        assertNull(KeyPlaysRun.from("r", moments, recordedFrom + 2_000_000L))
    }

    @Test
    fun newPlaysComeInAtTheEndAndTheRunGoesOnThroughThem() {
        val first = moments.take(2)
        var run = KeyPlaysRun.from("r", first, recordedFrom + 900_000L)!!
        assertEquals("b", run.current!!.play.id)
        // The recorder found one more while it played.
        run = run.withMoments(moments)
        assertEquals("b", run.current!!.play.id)
        assertEquals(3, run.total)
        val step = run.step(recordedFrom + 1_022_000L)
        assertTrue(step is KeyPlaysRun.Step.Play)
        assertEquals("c", (step as KeyPlaysRun.Step.Play).run.current!!.play.id)
    }

    @Test
    fun whereCatchingUpBeginsAndTheHandOff() {
        val keyPlays = DvrKeyPlays.parse(answer, 1L)!!
        // From the game's start: its first play; from where it was left: the next one after.
        assertEquals(recordedFrom + 600_000L, KeyPlaysRun.startAt(keyPlays, recordedFrom, recordedFrom))
        assertEquals(recordedFrom + 1_000_000L, KeyPlaysRun.startAt(keyPlays, recordedFrom, recordedFrom + 800_000L))
        assertNull(KeyPlaysRun.startAt(keyPlays, recordedFrom, recordedFrom + 5_000_000L))
        // Sent to a play: there once the player is at it (a little early counts).
        val first = moments.first()
        assertTrue(KeyPlaysRun.reached(first, first.startAtMs - 1_000L))
        assertFalse(KeyPlaysRun.reached(first, first.startAtMs - 10_000L))
        assertFalse(KeyPlaysRun.reached(first, first.endAtMs))
        // Chosen outside the player: taken once, by that recording only.
        LiveKeyPlaysHandoff.request("rec-1", 123L)
        assertNull(LiveKeyPlaysHandoff.take("rec-2"))
        assertEquals(123L, LiveKeyPlaysHandoff.take("rec-1"))
        assertNull(LiveKeyPlaysHandoff.take("rec-1"))
    }

    @Test
    fun movedFarAheadByHandGoesOnFromThePlayThere() {
        val run = KeyPlaysRun.from("r", moments, recordedFrom)!!
        val step = run.step(recordedFrom + 1_005_000L)
        assertTrue(step is KeyPlaysRun.Step.Play)
        assertEquals("b", (step as KeyPlaysRun.Step.Play).run.current!!.play.id)
        assertEquals("a", run.next()!!.previous().current!!.play.id)
    }

    @Test
    fun theTabHidesWhatWasNotSeenAndListsTheNewestFirst() {
        // Nothing seen: all 3 hidden, catching up from the first.
        var tab = KeyPlaysTabState.of(moments, emptySet())
        assertEquals(3, tab.hidden)
        assertTrue(tab.seen.isEmpty())
        assertEquals(recordedFrom + 600_000L, tab.firstHiddenAtMs)
        // Playing through the first and the second: seen, the newest on top.
        assertEquals(listOf("a"), KeyPlaysTabState.playingAt(moments, recordedFrom + 610_000L))
        assertTrue(KeyPlaysTabState.playingAt(moments, recordedFrom + 700_000L).isEmpty())
        assertTrue(KeyPlaysSeen.mark("tab", listOf("a")))
        assertFalse(KeyPlaysSeen.mark("tab", listOf("a")))
        KeyPlaysSeen.mark("tab", listOf("b"))
        tab = KeyPlaysTabState.of(moments, KeyPlaysSeen.of("tab"))
        assertEquals(1, tab.hidden)
        assertEquals(listOf("b", "a"), tab.seen.map { it.play.id })
        assertEquals(recordedFrom + 1_400_000L, tab.firstHiddenAtMs)
    }
}
