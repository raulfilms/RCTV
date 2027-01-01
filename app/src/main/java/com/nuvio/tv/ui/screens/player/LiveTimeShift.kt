package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.util.Log
import com.nuvio.tv.domain.model.LiveTvChannel
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS", as YouTube TV; only the account
 * with the VPS, his family's): a channel is watched through the account's VPS. The VPS opens it with one
 * of its own connections (the recordings always first) and keeps its last 2 hours, so it pauses, goes
 * back and forward, and comes back live. The TV never opens the channel itself while it watches it
 * through the VPS (never two connections), and two TVs on the same channel share one.
 *
 * How: a ticket from the website (its `dvr` function, 12 hours) is given to the VPS, which answers with
 * this TV's playlist of the channel (an HLS live playlist, each piece with its real time). While it
 * plays, the VPS is told every 45 s that this TV is still there; another channel, a recording, or the
 * player closing lets it go. When the VPS can't give a channel (all its connections recording, the
 * channel not on its list, it doesn't answer) the channel plays by itself, as always.
 *
 * Never logged: tickets, session ids, addresses.
 */
object LiveTimeShift {
    /** This TV's session on the VPS: its playlist and which channel ([key]). */
    data class Session(val id: String, val base: String, val playlistUrl: String, val key: String)

    private const val TAG = "LiveTimeShift"
    private const val KEEP_EVERY_MS = 45_000L
    // A ticket is asked again this long before it ends (the website gives 12 hours).
    private const val TICKET_LIFE_MS = 11 * 60 * 60 * 1000L
    // The website said the account has no VPS answering: asked again after this.
    private const val NO_VPS_MS = 5 * 60 * 1000L
    // The VPS didn't answer, or every connection is recording: tried again after this.
    private const val VPS_UNREACHABLE_MS = 2 * 60 * 1000L
    private const val POOL_FULL_MS = 90_000L
    // A channel the VPS doesn't have, or couldn't start: that channel plays by itself for this long.
    private const val NO_CHANNEL_MS = 60 * 60 * 1000L
    private const val DIDNT_START_MS = 5 * 60 * 1000L
    private const val FAILED_MS = 10 * 60 * 1000L

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val ID = Regex("^[A-Za-z0-9_-]{43}$")
    private val BASE = Regex("^https://[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")
    private val PLAYLIST = Regex("^/ts/s/[A-Za-z0-9_-]{43}/live\\.m3u8$")
    private val STREAM_ID = Regex("/(\\d{1,10})(?:\\.[A-Za-z0-9]{1,5})?$")

    internal data class Ticket(val base: String, val value: String, val untilMs: Long)

    /** What the VPS answered to a start. */
    internal sealed class Answer {
        data class Started(val session: Session) : Answer()
        object Unauthorized : Answer()
        object PoolFull : Answer()
        object NoChannel : Answer()
        object DidntStart : Answer()
        object Unreachable : Answer()
    }

    private val opening = Mutex()
    private val state = Any()
    private var ticket: Ticket? = null
    private var noVpsUntilMs = 0L
    private val failedUntil = HashMap<String, Long>()
    private var current: Session? = null
    // Counts each time this TV let its channel go: a start asked before that is let go as it comes.
    private var generation = 0L
    private var keepJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var http: OkHttpClient? = null

    /** The session this TV plays now, if any. */
    fun current(): Session? = synchronized(state) { current }

    /** [url] is this TV's time-shift playlist (the VPS's). */
    fun isTimeShiftUrl(url: String?): Boolean = url != null && synchronized(state) { current?.playlistUrl == url }

    /**
     * The channel through the VPS: where it plays (its playlist, live), or null when it can't (the
     * channel plays by itself). The same channel already open on this TV is kept as it is.
     */
    suspend fun open(context: Context, channel: LiveTvChannel, versions: List<String>): LiveDvrStart? =
        withContext(Dispatchers.IO) {
            val asked = synchronized(state) { generation }
            opening.withLock { openLocked(context.applicationContext, channel, versions, asked) }
        }

    private suspend fun openLocked(context: Context, channel: LiveTvChannel, versions: List<String>, asked: Long): LiveDvrStart? {
        val streams = streamIds(versions.ifEmpty { listOf(channel.streamUrl) })
        val name = channel.name.trim().take(120)
        if (streams.isEmpty() && name.isEmpty()) return null
        val key = keyOf(streams, name)
        val now = System.currentTimeMillis()
        val entry = try {
            dagger.hilt.android.EntryPointAccessors.fromApplication(context, LiveTimeShiftEntryPoint::class.java)
        } catch (e: Exception) {
            return null
        }
        val client = clientOf(entry.okHttpClient())
        // The same channel, still open on the VPS: kept (nothing opens again).
        synchronized(state) { current }?.takeIf { it.key == key }?.let { same ->
            if (post(client, same.base, "/ts/keep", JSONObject().put("session", same.id)) == 200) return startOf(same)
            synchronized(state) { if (current === same) clearLocked() }
        }
        val last = synchronized(state) {
            if (now < noVpsUntilMs) return null
            if ((failedUntil[key] ?: 0L) > now) return null
            // Another channel: this TV's last one on the VPS is let go (one at a time).
            current.also { clearLocked() }
        }
        if (last != null) stopLater(client, last)
        repeat(2) {
            val ticketNow = ticketFor(entry, now) ?: return null
            val body = JSONObject()
                .put("ticket", ticketNow.value)
                .put("streams", JSONArray(streams))
                .put("name", name)
                // RCTV (owner, 1 Jan 2027: "para que nunca se pare"): live plays this far behind (its reserve).
                .put("behind", LivePoint.RESERVE_MS / 1000)
            when (val answer = start(client, ticketNow.base, body, key)) {
                is Answer.Started -> {
                    val stale = synchronized(state) {
                        if (generation != asked) {
                            true
                        } else {
                            current = answer.session
                            keepJob?.cancel()
                            keepJob = scope.launch { keepAlive(client, answer.session) }
                            false
                        }
                    }
                    if (stale) {
                        // This TV went elsewhere meanwhile (another channel, or the player closed).
                        stopLater(client, answer.session)
                        return null
                    }
                    Log.i(TAG, "a channel plays through the VPS")
                    return startOf(answer.session)
                }
                Answer.Unauthorized -> synchronized(state) { ticket = null }
                Answer.PoolFull -> {
                    // RCTV (owner, 23 Dec 2026): the recordings win: the channel plays by itself for now.
                    Log.i(TAG, "every VPS connection is in use: the channel plays by itself")
                    synchronized(state) { noVpsUntilMs = now + POOL_FULL_MS }
                    return null
                }
                Answer.NoChannel -> {
                    Log.i(TAG, "the VPS doesn't have this channel: it plays by itself")
                    synchronized(state) { failedUntil[key] = now + NO_CHANNEL_MS }
                    return null
                }
                Answer.DidntStart -> {
                    Log.i(TAG, "the VPS couldn't start this channel: it plays by itself")
                    synchronized(state) { failedUntil[key] = now + DIDNT_START_MS }
                    return null
                }
                Answer.Unreachable -> {
                    Log.i(TAG, "the VPS didn't answer: the channel plays by itself")
                    synchronized(state) { noVpsUntilMs = now + VPS_UNREACHABLE_MS }
                    return null
                }
            }
        }
        return null
    }

    /** The channel failed through the VPS: it plays by itself for a while (and the VPS lets it go). */
    fun failed(channel: LiveTvChannel, versions: List<String>) {
        val key = keyOf(streamIds(versions.ifEmpty { listOf(channel.streamUrl) }), channel.name.trim().take(120))
        synchronized(state) { failedUntil[key] = System.currentTimeMillis() + FAILED_MS }
        leave()
    }

    /** Another channel or a recording plays (or the player closed): the VPS lets this TV's channel go. */
    fun leave() {
        val gone = synchronized(state) {
            generation++
            current.also { clearLocked() }
        } ?: return
        val client = http ?: return
        stopLater(client, gone)
    }

    private fun stopLater(client: OkHttpClient, session: Session) {
        scope.launch {
            post(client, session.base, "/ts/stop", JSONObject().put("session", session.id))
        }
    }

    /** As [leave], unless [url] is this TV's time-shift playlist (it goes on). */
    fun leaveUnless(url: String?) {
        if (!isTimeShiftUrl(url)) leave()
    }

    private fun clearLocked() {
        current = null
        keepJob?.cancel()
        keepJob = null
    }

    private fun startOf(session: Session): LiveDvrStart {
        val now = System.currentTimeMillis()
        return LiveDvrStart(
            url = session.playlistUrl,
            // 0: the playlist's live point (the player's own start of a live playlist).
            startPositionMs = 0L,
            // Until the player reads the playlist's real times (PlayerScreen keeps it right).
            segmentStartMs = now - 10_000L,
            segmentEndMs = Long.MAX_VALUE,
            cloud = true,
            recordingId = null,
            timeShift = true
        )
    }

    private suspend fun ticketFor(entry: LiveTimeShiftEntryPoint, now: Long): Ticket? {
        synchronized(state) { ticket?.takeIf { it.untilMs > now }?.let { return it } }
        val profiles = entry.profileManager()
        val slot = profiles.activeProfileId.value.coerceIn(1, com.nuvio.tv.core.profile.ProfileManager.MAX_PROFILES)
        val asked = try {
            entry.rctvAccess().dvr(JSONObject().put("action", "timeshift").put("slot", slot))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val (status, text) = asked ?: return null
        val found = if (status == 200) ticketOf(text, now) else null
        synchronized(state) {
            ticket = found
            if (found == null) noVpsUntilMs = now + NO_VPS_MS
        }
        return found
    }

    private fun start(client: OkHttpClient, base: String, body: JSONObject, key: String): Answer {
        val request = Request.Builder()
            .url("$base/ts/start")
            .post(body.toString().toRequestBody(JSON))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                answerOf(response.code, response.body?.string(), base, key)
            }
        } catch (e: Exception) {
            // Only its kind (never the address).
            Log.w(TAG, "the VPS couldn't be reached (${e.javaClass.simpleName})")
            Answer.Unreachable
        }
    }

    private suspend fun keepAlive(client: OkHttpClient, session: Session) {
        while (true) {
            delay(KEEP_EVERY_MS)
            val code = post(client, session.base, "/ts/keep", JSONObject().put("session", session.id))
            if (code == 410) {
                // The VPS let it go (a recording needed its connection, or the channel failed there):
                // the player finds out from its playlist and goes on by itself.
                synchronized(state) { if (current === session) current = null }
                return
            }
        }
    }

    /** The answer's code, or 0 when the VPS couldn't be reached. */
    private fun post(client: OkHttpClient, base: String, path: String, body: JSONObject): Int {
        val request = Request.Builder()
            .url("$base$path")
            .post(body.toString().toRequestBody(JSON))
            .build()
        return try {
            client.newCall(request).execute().use { it.code }
        } catch (e: Exception) {
            0
        }
    }

    private fun clientOf(base: OkHttpClient): OkHttpClient =
        http ?: synchronized(state) {
            http ?: base.newBuilder()
                .cache(null)
                .connectTimeout(8, TimeUnit.SECONDS)
                // The VPS answers a new channel once its first pieces are ready (up to ~35 s with the Backup).
                .readTimeout(40, TimeUnit.SECONDS)
                .callTimeout(45, TimeUnit.SECONDS)
                .build()
                .also { http = it }
        }

    // ---------------------------------------------------------------- pure parts (tested)

    /** The website's answer: the VPS's HTTPS address and a ticket; null without a VPS answering. */
    internal fun ticketOf(text: String?, now: Long): Ticket? {
        val json = objectOf(text) ?: return null
        val base = json.text("url")?.trim()?.trimEnd('/') ?: return null
        val value = json.text("ticket") ?: return null
        if (!BASE.matches(base) || base.length > 200 || !ID.matches(value)) return null
        return Ticket(base, value, now + TICKET_LIFE_MS)
    }

    /** The VPS's answer to a start. */
    internal fun answerOf(code: Int, text: String?, base: String, key: String): Answer {
        val json = objectOf(text)
        if (code == 200) {
            val id = json?.text("session").orEmpty()
            val playlist = json?.text("playlist").orEmpty()
            if (!ID.matches(id) || !PLAYLIST.matches(playlist) || !playlist.contains(id)) return Answer.DidntStart
            return Answer.Started(Session(id = id, base = base, playlistUrl = base + playlist, key = key))
        }
        val error = (json?.get("error") as? kotlinx.serialization.json.JsonObject)?.text("code").orEmpty()
        return when {
            code == 401 -> Answer.Unauthorized
            code == 503 && error == "POOL_FULL" -> Answer.PoolFull
            code == 404 && error == "NO_CHANNEL" -> Answer.NoChannel
            code == 400 || code == 404 -> Answer.NoChannel
            code == 502 -> Answer.DidntStart
            else -> Answer.Unreachable
        }
    }

    private fun objectOf(text: String?): kotlinx.serialization.json.JsonObject? = try {
        kotlinx.serialization.json.Json.parseToJsonElement(text ?: "") as? kotlinx.serialization.json.JsonObject
    } catch (e: Exception) {
        null
    }

    private fun kotlinx.serialization.json.JsonObject.text(name: String): String? =
        (get(name) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content

    /** The channel's numbers on the IPTV panel, in its versions' order (each once, 8 at most). */
    internal fun streamIds(urls: List<String>): List<String> =
        urls.mapNotNull { url ->
            val path = try {
                java.net.URI(url.trim()).rawPath
            } catch (e: Exception) {
                null
            } ?: return@mapNotNull null
            STREAM_ID.find(path)?.groupValues?.get(1)
        }.distinct().take(8)

    /** The same channel for every TV: its first number on the panel, else its name (as the VPS's). */
    internal fun keyOf(streams: List<String>, name: String): String =
        streams.firstOrNull()?.let { "n:$it" } ?: ("name:" + name.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " "))
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LiveTimeShiftEntryPoint {
    fun okHttpClient(): OkHttpClient
    fun profileManager(): com.nuvio.tv.core.profile.ProfileManager
    fun rctvAccess(): com.nuvio.tv.core.rctvcontrol.RctvAccessManager
}
