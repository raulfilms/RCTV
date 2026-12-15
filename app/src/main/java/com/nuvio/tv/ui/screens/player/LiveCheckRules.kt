package com.nuvio.tv.ui.screens.player

/**
 * RCTV (owner: "¿cómo tú no puedes saber antes?… si un canal está malo y el otro canal está bueno"):
 * the rules of the look a live channel gets before it plays ([LiveVersionCheck]). Pure: no network,
 * no Android, so they're tested by themselves.
 */
internal enum class LiveCheckResult {
    /** Its video arrives at least as fast as it plays. */
    GOOD,
    /** Its video arrives, but slower than it plays (it would stop). */
    SLOW,
    /** Nothing (an error, no answer, or almost nothing in time). */
    DEAD,
    /** Can't be told this way (not an MPEG-TS stream: HLS, another format): it plays as always. */
    UNKNOWN
}

internal class LiveCheck(
    val result: LiveCheckResult,
    /** Seconds of video that arrived for each second waited (1.0: just in time). */
    val ratio: Double,
    val mediaSeconds: Double
) {
    /** For the logs: never the address. */
    fun describe(): String = when (result) {
        LiveCheckResult.GOOD -> "good (%.1f s of video in %.1f s)".format(mediaSeconds, if (ratio > 0) mediaSeconds / ratio else 0.0)
        LiveCheckResult.SLOW -> "slow (%.2f)".format(ratio)
        LiveCheckResult.DEAD -> "no video"
        LiveCheckResult.UNKNOWN -> "can't tell"
    }
}

/** A channel's version, or another channel showing the same game ([channel] then, for its name). */
internal class LiveCheckCandidate(val url: String, val channel: com.nuvio.tv.domain.model.LiveTvChannel? = null)

internal class LiveCheckChoice(val chosen: LiveCheckCandidate, val tried: List<Pair<LiveCheckCandidate, LiveCheck>>)

internal object LiveCheckRules {
    /** At most this long waiting for the first bytes, then this long reading them. */
    const val FIRST_BYTE_MS = 3_000L
    const val WINDOW_MS = 2_000L
    /** The whole look (every version tried) never takes longer. */
    const val TOTAL_MS = 8_000L
    /** Versions (or game channels) tried after the first one, at most. */
    const val MAX_OTHERS = 3
    /** Enough video at once (the server keeps some): good without waiting for the window to end. */
    const val AHEAD_ENOUGH_S = 2.5
    const val KEEPS_UP = 0.9
    /** So slow it counts as a stop of that version (for this TV and the account's others). */
    const val BAD_RATIO = 0.5
    private const val TOO_LITTLE_BYTES = 4_096L
    private const val CLOCKLESS_BYTES = 32_768L

    /** Good before the window ends: well ahead of the time waited. */
    fun goodEarly(isTs: Boolean, mediaSeconds: Double, waitedSeconds: Double): Boolean =
        isTs && mediaSeconds >= AHEAD_ENOUGH_S && mediaSeconds >= waitedSeconds + 1.0

    /** What [bytes] (an MPEG-TS stream when [isTs], its clock covering [mediaSeconds]) in [waitedSeconds] say. */
    fun judge(bytes: Long, isTs: Boolean, mediaSeconds: Double, waitedSeconds: Double): LiveCheck {
        if (bytes < TOO_LITTLE_BYTES) return LiveCheck(LiveCheckResult.DEAD, 0.0, 0.0)
        if (!isTs) return LiveCheck(LiveCheckResult.UNKNOWN, 0.0, 0.0)
        if (mediaSeconds <= 0.0) {
            // Bytes but no clock read: a trickle is as good as nothing; plenty can't be told.
            return if (bytes < CLOCKLESS_BYTES) LiveCheck(LiveCheckResult.DEAD, 0.0, 0.0)
            else LiveCheck(LiveCheckResult.UNKNOWN, 0.0, 0.0)
        }
        val ratio = mediaSeconds / maxOf(waitedSeconds, 0.5)
        return LiveCheck(if (ratio >= KEEPS_UP) LiveCheckResult.GOOD else LiveCheckResult.SLOW, ratio, mediaSeconds)
    }

    /** That look counts as a stop of the version (it would have stopped). */
    fun isBad(check: LiveCheck): Boolean =
        check.result == LiveCheckResult.DEAD || (check.result == LiveCheckResult.SLOW && check.ratio < BAD_RATIO)

    /**
     * The version to open: [first] when it's good (or can't be told); otherwise the first of
     * [alternatives] that is good, tried one at a time (one connection at a time); when none is,
     * the one whose video came fastest ([first] when every one gave nothing). [onBad] hears of each
     * one that would have stopped. Stops trying after [TOTAL_MS] ([elapsedMs] since the start).
     */
    suspend fun choose(
        first: LiveCheckCandidate,
        probe: suspend (LiveCheckCandidate) -> LiveCheck,
        alternatives: suspend () -> List<LiveCheckCandidate>,
        onBad: (LiveCheckCandidate, LiveCheck) -> Unit,
        elapsedMs: () -> Long
    ): LiveCheckChoice {
        val tried = ArrayList<Pair<LiveCheckCandidate, LiveCheck>>()
        val firstCheck = probe(first)
        tried += first to firstCheck
        if (firstCheck.result == LiveCheckResult.GOOD || firstCheck.result == LiveCheckResult.UNKNOWN) {
            return LiveCheckChoice(first, tried)
        }
        if (isBad(firstCheck)) onBad(first, firstCheck)
        for (other in alternatives().filter { it.url != first.url }.take(MAX_OTHERS)) {
            if (elapsedMs() >= TOTAL_MS) break
            val check = probe(other)
            tried += other to check
            when {
                check.result == LiveCheckResult.GOOD -> return LiveCheckChoice(other, tried)
                isBad(check) -> onBad(other, check)
            }
        }
        val fastest = tried
            .filter { it.second.result == LiveCheckResult.SLOW }
            .maxByOrNull { it.second.ratio }
        // Only a clearly faster one is worth leaving the first for.
        val chosen = if (fastest != null && fastest.first !== first &&
            (firstCheck.result != LiveCheckResult.SLOW || fastest.second.ratio >= firstCheck.ratio + 0.15)
        ) fastest.first else first
        return LiveCheckChoice(chosen, tried)
    }
}

/**
 * RCTV: an MPEG-TS stream's own clock, read as its bytes arrive: how many seconds of video came
 * (its first stream with a video clock, else audio). Nothing else is kept of the bytes.
 */
internal class LiveTsClock {
    private var carry = ByteArray(0)
    private var synced = false
    var bytes = 0L
        private set
    private var packets = 0
    private var lostSync = 0
    private var pid = -1
    private var pidIsVideo = false
    private var basePts = -1L
    private var minPts = Long.MAX_VALUE
    private var maxPts = Long.MIN_VALUE

    /** Mostly well-formed 188-byte packets. */
    val isTs: Boolean get() = packets >= 8 && lostSync * 8 < packets

    /** Seconds between the earliest and the latest moment its clock showed. */
    val mediaSeconds: Double get() = if (maxPts > minPts) (maxPts - minPts) / 90_000.0 else 0.0

    fun feed(data: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        bytes += length
        val buf = if (carry.isEmpty()) data.copyOfRange(offset, offset + length)
        else ByteArray(carry.size + length).also {
            System.arraycopy(carry, 0, it, 0, carry.size)
            System.arraycopy(data, offset, it, carry.size, length)
        }
        var i = 0
        val n = buf.size
        while (i < n) {
            if (!synced) {
                val start = findSync(buf, i, n)
                if (start < 0) {
                    // Keep the tail that may start a packet.
                    val keep = minOf(n - i, PACKET * 2)
                    carry = buf.copyOfRange(n - keep, n)
                    return
                }
                i = start
                synced = true
            }
            if (n - i < PACKET) break
            if (buf[i] != SYNC) {
                lostSync++
                synced = false
                i++
                continue
            }
            readPacket(buf, i)
            packets++
            i += PACKET
        }
        carry = if (i < n) buf.copyOfRange(i, n) else ByteArray(0)
    }

    /** A packet start confirmed by the next one (or two) when they're there. */
    private fun findSync(buf: ByteArray, from: Int, n: Int): Int {
        var i = from
        while (i < n) {
            if (buf[i] == SYNC) {
                val next = i + PACKET
                val after = i + 2 * PACKET
                if (next >= n) return if (n - i >= PACKET) i else -1
                if (buf[next] == SYNC && (after >= n || buf[after] == SYNC)) return i
            }
            i++
        }
        return -1
    }

    private fun readPacket(buf: ByteArray, at: Int) {
        val b1 = buf[at + 1].toInt() and 0xFF
        val unitStart = (b1 and 0x40) != 0
        if (!unitStart) return
        val packetPid = ((b1 and 0x1F) shl 8) or (buf[at + 2].toInt() and 0xFF)
        val control = (buf[at + 3].toInt() shr 4) and 0x3
        if (control == 0 || control == 2) return
        var p = at + 4
        if (control == 3) p += 1 + (buf[at + 4].toInt() and 0xFF)
        val end = at + PACKET
        if (p + 14 > end) return
        if (buf[p].toInt() != 0 || buf[p + 1].toInt() != 0 || buf[p + 2].toInt() != 1) return
        val streamId = buf[p + 3].toInt() and 0xFF
        val video = streamId in 0xE0..0xEF
        val audio = streamId in 0xC0..0xDF
        if (!video && !audio) return
        if (pid == -1 || (video && !pidIsVideo && packets < SWITCH_TO_VIDEO_BEFORE)) {
            if (pid != packetPid) {
                pid = packetPid
                pidIsVideo = video
                basePts = -1L
                minPts = Long.MAX_VALUE
                maxPts = Long.MIN_VALUE
            }
        }
        if (packetPid != pid) return
        val flags = (buf[p + 7].toInt() shr 6) and 0x3
        if ((flags and 0x2) == 0) return
        val q = p + 9
        val pts = (((buf[q].toLong() and 0x0E) shr 1) shl 30) or
            ((buf[q + 1].toLong() and 0xFF) shl 22) or
            (((buf[q + 2].toLong() and 0xFE) shr 1) shl 15) or
            ((buf[q + 3].toLong() and 0xFF) shl 7) or
            ((buf[q + 4].toLong() and 0xFE) shr 1)
        if (basePts < 0) basePts = pts
        var unwrapped = pts
        val diff = unwrapped - basePts
        if (diff < -HALF_WRAP) unwrapped += WRAP else if (diff > HALF_WRAP) unwrapped -= WRAP
        if (unwrapped < minPts) minPts = unwrapped
        if (unwrapped > maxPts) maxPts = unwrapped
    }

    private companion object {
        const val PACKET = 188
        const val SYNC: Byte = 0x47
        const val WRAP = 1L shl 33
        const val HALF_WRAP = 1L shl 32
        const val SWITCH_TO_VIDEO_BEFORE = 2_000
    }
}
