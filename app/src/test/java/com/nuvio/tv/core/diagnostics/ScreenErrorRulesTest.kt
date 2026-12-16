package com.nuvio.tv.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner: every error on screen goes to Sentry and his email): which words are an error, and how often. */
class ScreenErrorRulesTest {

    @Test
    fun theAppsErrorsAreErrors() {
        listOf(
            "Too many people are watching",
            "You have reached your playback limit",
            "Live TV isn't included in your plan",
            "Live TV is no longer included in your plan",
            "Couldn't play this recording",
            "No streams found for this title.",
            "Streams couldn't be loaded. Try again in a moment.",
            "Couldn't load the channels. Try again.",
            "Something went wrong.",
            "Connection timed out. Please try again.",
            "Playback failed: 403",
            "This channel isn't available right now",
            "Algo salió mal. Inténtalo de nuevo.",
            "No se pudo reproducir",
            "YouTube isn't installed on this TV",
            "That channel isn't in your guide",
            "This game isn't on any of your channels right now",
            "Playback isn’t available for this title with your current setup.",
            "The recording couldn't be opened. Try again in a moment."
        ).forEach { assertTrue(it, ScreenErrorRules.looksLikeError(it)) }
    }

    @Test
    fun informationIsNotAnError() {
        listOf(
            "Press back again to exit",
            "Installing addon…",
            "Finding the game's channel…",
            "Not on your channels: looking for it live on YouTube…",
            "Opening the YouTube app",
            "Added to Library",
            "",
            "   "
        ).forEach { assertFalse(it, ScreenErrorRules.looksLikeError(it)) }
        assertFalse(ScreenErrorRules.looksLikeError(null))
    }

    @Test
    fun numbersDontMakeAnotherKind() {
        assertEquals(
            ScreenErrorRules.groupOf("Profile is locked. Try again in 30s."),
            ScreenErrorRules.groupOf("Profile is locked. Try again in 12s.")
        )
        assertEquals("playback failed: #", ScreenErrorRules.groupOf("  Playback   failed: 403 "))
    }

    @Test
    fun theSameOneAtMostOnceAMinuteAndSixtyAnHour() {
        val sent = ArrayDeque<Long>()
        val last = HashMap<String, Long>()
        assertTrue(ScreenErrorRules.allowed("a", 0L, sent, last))
        assertFalse(ScreenErrorRules.allowed("a", 30_000L, sent, last))
        assertTrue(ScreenErrorRules.allowed("b", 30_000L, sent, last))
        assertTrue(ScreenErrorRules.allowed("a", 61_000L, sent, last))
        // 60 an hour at most, whatever they are.
        var allowed = 3
        for (i in 0 until 100) if (ScreenErrorRules.allowed("k$i", 100_000L + i, sent, last)) allowed++
        assertEquals(ScreenErrorRules.MAX_PER_HOUR, allowed)
        // An hour later there's room again.
        assertTrue(ScreenErrorRules.allowed("new", 100_000L + 3_700_000L, sent, last))
    }
}
