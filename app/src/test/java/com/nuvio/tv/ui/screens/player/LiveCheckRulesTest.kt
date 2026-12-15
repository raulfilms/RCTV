package com.nuvio.tv.ui.screens.player

// RCTV (owner: "¿cómo tú no puedes saber antes?"): the look a live channel gets before it plays.

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

private fun <T> runNow(block: suspend () -> T): T {
    var out: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { out = it })
    return out!!.getOrThrow()
}

/** A stream of [frames] video frames (PTS every 3003: 29.97 fps), as 188-byte packets. */
private fun tsStream(frames: Int, startPts: Long = 900_000L, garbage: Int = 0): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    repeat(garbage) { out.write(0x11) }
    for (f in 0 until frames) {
        val pts = (startPts + f * 3003L) and ((1L shl 33) - 1)
        // A PES start packet on PID 0x100 (video), then two plain packets.
        val p = ByteArray(188) { 0xFF.toByte() }
        p[0] = 0x47; p[1] = (0x40 or 0x01).toByte(); p[2] = 0x00; p[3] = 0x10
        var i = 4
        p[i++] = 0; p[i++] = 0; p[i++] = 1; p[i++] = 0xE0.toByte(); p[i++] = 0; p[i++] = 0
        p[i++] = 0x80.toByte(); p[i++] = 0x80.toByte(); p[i++] = 5
        p[i++] = (0x21 or (((pts shr 30) and 0x07).toInt() shl 1)).toByte()
        p[i++] = ((pts shr 22) and 0xFF).toByte()
        p[i++] = ((((pts shr 15) and 0x7F).toInt() shl 1) or 1).toByte()
        p[i++] = ((pts shr 7) and 0xFF).toByte()
        p[i] = ((((pts and 0x7F).toInt()) shl 1) or 1).toByte()
        out.write(p)
        repeat(2) {
            val q = ByteArray(188) { 0x55 }
            q[0] = 0x47; q[1] = 0x01; q[2] = 0x00; q[3] = 0x11
            out.write(q)
        }
    }
    return out.toByteArray()
}

class LiveTsClockTest {
    @Test fun `a stream's own clock says how much video came, in any pieces`() {
        val data = tsStream(frames = 91, garbage = 77)
        val clock = LiveTsClock()
        val rnd = java.util.Random(7)
        var at = 0
        while (at < data.size) {
            val n = minOf(1 + rnd.nextInt(700), data.size - at)
            clock.feed(data, at, n)
            at += n
        }
        assertTrue(clock.isTs)
        assertEquals(90 * 3003 / 90_000.0, clock.mediaSeconds, 0.001)
    }

    @Test fun `the clock going round (33 bits) still counts forward`() {
        val data = tsStream(frames = 61, startPts = (1L shl 33) - 3003L * 30)
        val clock = LiveTsClock()
        clock.feed(data, 0, data.size)
        assertEquals(60 * 3003 / 90_000.0, clock.mediaSeconds, 0.001)
    }

    @Test fun `bytes that aren't a TS stream aren't one`() {
        val rnd = java.util.Random(3)
        val data = ByteArray(200_000).also { rnd.nextBytes(it) }
        val clock = LiveTsClock()
        clock.feed(data, 0, data.size)
        assertFalse(clock.isTs)
        assertEquals(0.0, clock.mediaSeconds, 0.0)
    }
}

class LiveCheckRulesTest {
    private fun check(result: LiveCheckResult, ratio: Double = 0.0) = LiveCheck(result, ratio, ratio * 2)

    @Test fun `judged by how fast the video comes`() {
        assertEquals(LiveCheckResult.DEAD, LiveCheckRules.judge(0, false, 0.0, 0.0).result)
        assertEquals(LiveCheckResult.DEAD, LiveCheckRules.judge(1_000, true, 0.0, 2.0).result)
        assertEquals(LiveCheckResult.UNKNOWN, LiveCheckRules.judge(500_000, false, 0.0, 2.0).result)
        assertEquals(LiveCheckResult.GOOD, LiveCheckRules.judge(500_000, true, 1.9, 2.0).result)
        assertEquals(LiveCheckResult.SLOW, LiveCheckRules.judge(500_000, true, 1.2, 2.0).result)
        assertTrue(LiveCheckRules.goodEarly(true, 4.0, 0.4))
        assertFalse(LiveCheckRules.goodEarly(true, 1.4, 0.4))
        assertTrue(LiveCheckRules.isBad(check(LiveCheckResult.SLOW, 0.3)))
        assertFalse(LiveCheckRules.isBad(check(LiveCheckResult.SLOW, 0.7)))
    }

    private fun choose(results: Map<String, LiveCheck>, others: List<String>, elapsed: Long = 0L): Pair<String, List<String>> {
        val bad = ArrayList<String>()
        var asked = false
        val choice = runNow {
            LiveCheckRules.choose(
                first = LiveCheckCandidate("v1"),
                probe = { results.getValue(it.url) },
                alternatives = { asked = true; others.map { LiveCheckCandidate(it) } },
                onBad = { c, _ -> bad += c.url },
                elapsedMs = { elapsed }
            )
        }
        if (results.getValue("v1").result == LiveCheckResult.GOOD) assertFalse(asked)
        return choice.chosen.url to bad
    }

    @Test fun `a good first one plays without reading the others`() {
        assertEquals("v1", choose(mapOf("v1" to check(LiveCheckResult.GOOD, 1.5)), listOf("v2")).first)
        assertEquals("v1", choose(mapOf("v1" to check(LiveCheckResult.UNKNOWN)), listOf("v2")).first)
    }

    @Test fun `a slow or dead one gives way to the first good one`() {
        val (chosen, bad) = choose(
            mapOf("v1" to check(LiveCheckResult.SLOW, 0.4), "v2" to check(LiveCheckResult.DEAD), "v3" to check(LiveCheckResult.GOOD, 1.2), "v4" to check(LiveCheckResult.GOOD, 2.0)),
            listOf("v2", "v3", "v4")
        )
        assertEquals("v3", chosen)
        assertEquals(listOf("v1", "v2"), bad)
    }

    @Test fun `none good, the clearly fastest, else the first`() {
        assertEquals("v2", choose(mapOf("v1" to check(LiveCheckResult.DEAD), "v2" to check(LiveCheckResult.SLOW, 0.6)), listOf("v2")).first)
        assertEquals("v1", choose(mapOf("v1" to check(LiveCheckResult.SLOW, 0.6), "v2" to check(LiveCheckResult.SLOW, 0.7)), listOf("v2")).first)
        assertEquals("v2", choose(mapOf("v1" to check(LiveCheckResult.SLOW, 0.5), "v2" to check(LiveCheckResult.SLOW, 0.8)), listOf("v2")).first)
        assertEquals("v1", choose(mapOf("v1" to check(LiveCheckResult.DEAD), "v2" to check(LiveCheckResult.DEAD)), listOf("v2")).first)
    }

    @Test fun `out of time, no more are read`() {
        assertEquals("v1", choose(mapOf("v1" to check(LiveCheckResult.DEAD), "v2" to check(LiveCheckResult.GOOD, 1.0)), listOf("v2"), elapsed = 9_000L).first)
    }
}

