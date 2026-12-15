package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * RCTV (owner: "¿cómo tú no puedes saber antes?… si un canal está malo y el otro canal está bueno"):
 * before a live channel plays, the version about to open is read for a moment (at most
 * [LiveCheckRules.FIRST_BYTE_MS] + [LiveCheckRules.WINDOW_MS]): does its video arrive as fast as it
 * plays? Its own clock says (MPEG-TS: what the provider's live channels send). A good one plays at
 * once; a slow or dead one lets the next version of the channel (as good a quality or better), or
 * the game's next channel, be read the same way, and the best one plays.
 *
 * Never two connections (the owner's rule): only one read at a time, the channel before it already
 * stopped, and each read closed before the next one (or the player) opens. HLS and other formats
 * can't be read this way: they play as always. Never the address in the logs: it carries the login.
 */
internal object LiveVersionCheck {
    private val client by lazy {
        PlayerPlaybackNetworking.playbackHttpClient.newBuilder()
            .readTimeout(LiveCheckRules.FIRST_BYTE_MS, TimeUnit.MILLISECONDS)
            .callTimeout(LiveCheckRules.FIRST_BYTE_MS + LiveCheckRules.WINDOW_MS + 2_000L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** [url] can be read this way (an http(s) stream that isn't HLS or DASH). */
    fun applies(url: String): Boolean {
        val lower = url.trim().lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val path = lower.substringBefore('?').substringBefore('#')
        return !path.endsWith(".m3u8") && !path.endsWith(".m3u") && !path.endsWith(".mpd") && !path.contains(".m3u8/")
    }

    /** Reads [url] a moment (see above) and says how its video arrives. */
    suspend fun probe(url: String, headers: Map<String, String>): LiveCheck {
        val request = try {
            val clean = PlayerMediaSourceFactory.sanitizeHeaders(headers)
            Request.Builder().url(url).apply {
                clean.forEach { (key, value) -> if (!key.equals("Range", ignoreCase = true)) header(key, value) }
                if (clean.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    header("User-Agent", PlayerMediaSourceFactory.DEFAULT_USER_AGENT)
                }
            }.build()
        } catch (_: Exception) {
            return LiveCheck(LiveCheckResult.UNKNOWN, 0.0, 0.0)
        }
        return suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(LiveCheckRules.judge(0L, false, 0.0, 0.0))
                }

                override fun onResponse(call: Call, response: Response) {
                    // Closed here, before the answer: its connection is gone when the next one opens.
                    val check = response.use { read(it) }
                    if (cont.isActive) cont.resume(check)
                }
            })
        }
    }

    private fun read(response: Response): LiveCheck {
        if (!response.isSuccessful) return LiveCheck(LiveCheckResult.DEAD, 0.0, 0.0)
        val type = response.header("Content-Type").orEmpty().lowercase()
        if ("mpegurl" in type || "dash" in type) return LiveCheck(LiveCheckResult.UNKNOWN, 0.0, 0.0)
        val source = response.body?.source() ?: return LiveCheck(LiveCheckResult.DEAD, 0.0, 0.0)
        // Every read together, waiting for the first bytes included: never longer than this.
        source.timeout().deadline(LiveCheckRules.FIRST_BYTE_MS + LiveCheckRules.WINDOW_MS, TimeUnit.MILLISECONDS)
        val clock = LiveTsClock()
        val buffer = ByteArray(16 * 1024)
        var firstAt = 0L
        try {
            while (true) {
                val count = source.read(buffer, 0, buffer.size)
                if (count < 0) break
                val now = SystemClock.elapsedRealtime()
                if (firstAt == 0L) firstAt = now
                clock.feed(buffer, 0, count)
                val waited = (now - firstAt) / 1000.0
                if (LiveCheckRules.goodEarly(clock.isTs, clock.mediaSeconds, waited)) {
                    return LiveCheckRules.judge(clock.bytes, true, clock.mediaSeconds, waited)
                }
                if (now - firstAt >= LiveCheckRules.WINDOW_MS) break
                if (clock.bytes > NOT_TS_AFTER_BYTES && !clock.isTs) return LiveCheck(LiveCheckResult.UNKNOWN, 0.0, 0.0)
            }
        } catch (_: IOException) {
            // Its time ran out or it closed: what came is judged.
        }
        val waited = if (firstAt == 0L) 0.0 else (SystemClock.elapsedRealtime() - firstAt) / 1000.0
        return LiveCheckRules.judge(clock.bytes, clock.isTs, clock.mediaSeconds, waited)
    }

    private const val NOT_TS_AFTER_BYTES = 256 * 1024L
}
