package com.nuvio.tv.core.player

import com.nuvio.tv.data.dvr.DvrKeyPlays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV Key Plays (owner, 23 Dec 2026): a recorded game's key plays, from `dvr-play` with the
 * recording's own permission. While the game is still recorded they're asked again every
 * [DvrKeyPlays.REFRESH_MS] ("que se vaya siempre updating"); once final, until the recorder has placed
 * them with the delay it measured after the game (owner, 27 Dec 2026: "sale una jugada y no es la que
 * es": a TV that had the game open kept the first final ones), then kept. A game without them
 * (not a sport the recorder does, or recorded before and not done yet) is asked again after a while.
 * Nothing is logged (the play address carries the recording's permission).
 */
@Singleton
class DvrKeyPlaysLoader @Inject constructor(okHttpClient: OkHttpClient) {

    private val http = okHttpClient.newBuilder().callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS).build()
    private val known = HashMap<String, DvrKeyPlays>()
    private val askedAt = HashMap<String, Long>()
    private val noneUntil = HashMap<String, Long>()
    private val lock = Any()

    /**
     * The key plays of recording [recordingId] (played from [playUrl], its `dvr-play` address), as
     * fresh as they need to be; null when it has none (yet). Never throws.
     */
    suspend fun keyPlays(recordingId: String, playUrl: String, force: Boolean = false): DvrKeyPlays? =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val (have, asked, none) = synchronized(lock) {
                Triple(known[recordingId], askedAt[recordingId] ?: 0L, (noneUntil[recordingId] ?: 0L) > now)
            }
            val stale = have == null || have.staleAt(now)
            if (now - asked < MIN_ASK_MS) return@withContext have
            if (!force && (none || !stale)) return@withContext have
            val address = DvrKeyPlays.addressFor(playUrl) ?: return@withContext have
            synchronized(lock) { askedAt[recordingId] = now }
            val loaded = try {
                http.newCall(Request.Builder().url(address).get().build()).execute().use { response ->
                    when {
                        response.isSuccessful -> {
                            val text = response.body?.let { body ->
                                if (body.contentLength() > MAX_BYTES) null else body.string().takeIf { it.length <= MAX_BYTES }
                            }
                            DvrKeyPlays.parse(text, now)
                        }
                        response.code == 404 -> {
                            synchronized(lock) { noneUntil[recordingId] = now + NONE_RETRY_MS }
                            null
                        }
                        else -> null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (loaded != null) synchronized(lock) {
                known[recordingId] = loaded
                noneUntil.remove(recordingId)
                if (known.size > MAX_KEPT) known.keys.firstOrNull { it != recordingId }?.let { known.remove(it) }
            }
            loaded ?: have
        }

    /** What's known of [recordingId] now, without asking. */
    fun cached(recordingId: String): DvrKeyPlays? = synchronized(lock) { known[recordingId] }

    private companion object {
        const val CALL_TIMEOUT_S = 15L
        const val MIN_ASK_MS = 10_000L
        const val NONE_RETRY_MS = 5L * 60 * 1000
        const val MAX_BYTES = 512 * 1024
        const val MAX_KEPT = 12
    }
}
