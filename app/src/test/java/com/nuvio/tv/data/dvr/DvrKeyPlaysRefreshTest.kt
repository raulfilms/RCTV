package com.nuvio.tv.data.dvr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RCTV Key Plays (owner, 27 Dec 2026: "sale una jugada y no es la que es"): a TV that had a game open
 * when it ended kept the plays placed while it recorded, and never got the ones the recorder placed
 * again with the delay it measured after the game.
 */
class DvrKeyPlaysRefreshTest {

    private val minute = 60_000L
    private val now = 1_800_000_000_000L

    private fun file(final: Boolean, measured: Boolean?, updatedSec: Double) = DvrKeyPlays.parse(
        """{"v":1,"event":"401873153","league":"football/nfl","final":$final,""" +
            (if (measured != null) """"measured":$measured,""" else "") +
            """"updated":$updatedSec,"teams":{},"plays":[{"id":"1","kind":"big_play","start":176.6,"end":212.6}]}""",
        now
    )!!

    @Test
    fun whileTheGameRecordsTheyAreAskedEveryHalfMinute() {
        val k = file(final = false, measured = null, updatedSec = now / 1000.0)
        assertFalse(k.staleAt(now + 20_000))
        assertTrue(k.staleAt(now + 31_000))
    }

    @Test
    fun aFinishedGameNotYetMeasuredIsAskedAgain() {
        val k = file(final = true, measured = null, updatedSec = now / 1000.0)
        assertFalse(k.staleAt(now + minute))
        assertTrue(k.staleAt(now + 3 * minute))
    }

    @Test
    fun onceMeasuredTheyAreKept() {
        val k = file(final = true, measured = true, updatedSec = now / 1000.0)
        assertFalse(k.staleAt(now + 3 * minute))
        assertFalse(k.staleAt(now + 24 * 60 * minute))
    }

    @Test
    fun oneNeverMeasuredIsLeftAfterSixHours() {
        // No ad breaks found: the recorder can't measure it; the TV stops asking after a while.
        val k = file(final = true, measured = false, updatedSec = (now - 7 * 60 * minute) / 1000.0)
        assertFalse(k.staleAt(now + 3 * minute))
    }
}
