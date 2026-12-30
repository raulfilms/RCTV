package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): what the TV and the VPS say. */
class LiveTimeShiftTest {
    private val ticket = "A".repeat(20) + "b_-" + "9".repeat(20)
    private val session = "s".repeat(40) + "_-1"

    @Test
    fun `a channel's numbers on the panel, in its versions' order, each once`() {
        val ids = LiveTimeShift.streamIds(
            listOf(
                "http://panel.example:8080/live/user/pass/12345.ts",
                "http://panel.example/live/user/pass/678.m3u8",
                "http://panel.example:8080/live/user/pass/12345.ts",
                "http://panel.example/live/user/pass/901",
                "https://other.example/channel/news.ts",
                "not an address"
            )
        )
        assertEquals(listOf("12345", "678", "901"), ids)
    }

    @Test
    fun `the same channel for every TV, as the VPS keys it`() {
        assertEquals("n:12345", LiveTimeShift.keyOf(listOf("12345", "678"), "FOX News"))
        assertEquals("name:fox news hd", LiveTimeShift.keyOf(emptyList(), "  FOX   News HD "))
    }

    @Test
    fun `the website's ticket: only an HTTPS name and a ticket`() {
        val found = LiveTimeShift.ticketOf("""{"url":"https://rctvdvr.duckdns.org/","ticket":"$ticket","expires_at":"x"}""", 1_000L)!!
        assertEquals("https://rctvdvr.duckdns.org", found.base)
        assertEquals(ticket, found.value)
        assertTrue(found.untilMs > 1_000L)
        // No VPS answering, or anything else: nothing.
        assertNull(LiveTimeShift.ticketOf("""{"url":null}""", 0L))
        assertNull(LiveTimeShift.ticketOf("""{"url":"http://rctvdvr.duckdns.org","ticket":"$ticket"}""", 0L))
        assertNull(LiveTimeShift.ticketOf("""{"url":"https://user:pw@rctvdvr.duckdns.org","ticket":"$ticket"}""", 0L))
        assertNull(LiveTimeShift.ticketOf("""{"url":"https://rctvdvr.duckdns.org","ticket":"short"}""", 0L))
        assertNull(LiveTimeShift.ticketOf("not json", 0L))
        assertNull(LiveTimeShift.ticketOf(null, 0L))
    }

    @Test
    fun `the VPS's answer to a start`() {
        val base = "https://rctvdvr.duckdns.org"
        val started = LiveTimeShift.answerOf(
            200,
            """{"session":"$session","playlist":"/ts/s/$session/live.m3u8","window_seconds":7200,"backup":false}""",
            base,
            "n:1"
        )
        assertTrue(started is LiveTimeShift.Answer.Started)
        started as LiveTimeShift.Answer.Started
        assertEquals("$base/ts/s/$session/live.m3u8", started.session.playlistUrl)
        assertEquals("n:1", started.session.key)
        // A playlist that isn't this session's own: not played.
        assertEquals(
            LiveTimeShift.Answer.DidntStart,
            LiveTimeShift.answerOf(200, """{"session":"$session","playlist":"https://elsewhere.example/x.m3u8"}""", base, "n:1")
        )
        assertEquals(LiveTimeShift.Answer.Unauthorized, LiveTimeShift.answerOf(401, """{"error":{"code":"UNAUTHORIZED"}}""", base, "n:1"))
        assertEquals(LiveTimeShift.Answer.PoolFull, LiveTimeShift.answerOf(503, """{"error":{"code":"POOL_FULL"}}""", base, "n:1"))
        assertEquals(LiveTimeShift.Answer.Unreachable, LiveTimeShift.answerOf(503, """{"error":{"code":"WEBSITE_UNREACHABLE"}}""", base, "n:1"))
        assertEquals(LiveTimeShift.Answer.NoChannel, LiveTimeShift.answerOf(404, """{"error":{"code":"NO_CHANNEL"}}""", base, "n:1"))
        assertEquals(LiveTimeShift.Answer.DidntStart, LiveTimeShift.answerOf(502, """{"error":{"code":"CHANNEL_DIDNT_START"}}""", base, "n:1"))
        assertEquals(LiveTimeShift.Answer.Unreachable, LiveTimeShift.answerOf(500, "", base, "n:1"))
    }
}
