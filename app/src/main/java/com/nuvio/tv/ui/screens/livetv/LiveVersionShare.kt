package com.nuvio.tv.ui.screens.livetv

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest

/**
 * RCTV (owner: "que todas las TVs aprendan juntas"): what the account's other TVs and its Cloud DVR
 * server (the VPS) saw of each live channel version, so this TV opens the one that's working (and
 * what this TV saw, for them).
 *
 * A version is told by a fingerprint of its stream number ([keyOf]), never its address (it carries
 * the IPTV login); the VPS makes the same one. It goes with the website calls the TV already makes
 * while it plays (playback's start and beat, once a minute: no call of its own). Stops and watched
 * time fade by half every 3 days, as on this TV ([LiveVersionScores]).
 */
object LiveVersionShare {
    private const val PREFS = "rctv_live_versions_shared"
    private const val KEY_OTHERS = "others"
    private const val KEY_SINCE = "since"
    /** The VPS's versions.SALT: the same text, the same fingerprint. */
    private const val SALT = "rctv-live-version:"
    private const val MAX_KEPT = 1000
    private const val MAX_PENDING = 400
    private const val MAX_SENT = 60
    /** Asked for again at least this often (also when there's nothing to tell). */
    private const val ASK_EVERY_MS = 50_000L

    /** Wall clock (the others' scores are kept across restarts). */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    /** The others' (stops, watched ms) at [atMs], and their last stop (0: none). */
    internal class Seen(val stops: Double, val watchMs: Double, val atMs: Long, val lastStopMs: Long)

    private val others = LinkedHashMap<String, Seen>()
    /** This TV's stops and watched ms since the last report, by fingerprint. */
    private val pending = LinkedHashMap<String, DoubleArray>()
    private var inFlight: Map<String, DoubleArray> = emptyMap()
    /** The website's moment of the last answer (its own clock): only what changed since is asked. */
    private var since = 0L
    private var askedAtMs = 0L
    private var prefs: SharedPreferences? = null
    private var loaded = false
    private var lastUrl: String? = null
    private var lastKey: String? = null

    /** The fingerprint of [url]'s stream number (…/live/<login>/<number>.ts), or null. */
    @Synchronized
    fun keyOf(url: String): String? {
        if (url == lastUrl) return lastKey
        val key = runCatching {
            val path = URI(url.trim()).rawPath ?: return@runCatching null
            val parts = path.split('/').filter { it.isNotEmpty() }
            if (parts.size < 3) return@runCatching null
            val number = parts.last().substringBefore('.')
            if (number.isEmpty() || number.length > 12 || !number.all { it in '0'..'9' }) return@runCatching null
            val bytes = MessageDigest.getInstance("SHA-256").digest((SALT + number).toByteArray(Charsets.UTF_8))
            bytes.take(8).joinToString("") { "%02x".format(it) }
        }.getOrNull()
        lastUrl = url
        lastKey = key
        return key
    }

    @Synchronized
    fun attach(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = store
            since = store.getLong(KEY_SINCE, 0L)
            store.getString(KEY_OTHERS, null)?.let { text ->
                val json = JSONObject(text)
                json.keys().forEach { key ->
                    val v = json.optJSONArray(key) ?: return@forEach
                    if (v.length() < 4) return@forEach
                    others[key] = Seen(v.optDouble(0, 0.0), v.optDouble(1, 0.0), v.optLong(2, 0L), v.optLong(3, 0L))
                }
            }
        }
    }

    /** This TV's version [url] stopped (a reconnect, a handover, nothing at all before it played). */
    @Synchronized
    fun noteStop(url: String) {
        val key = keyOf(url) ?: return
        entry(key)[0] += 1.0
    }

    /** This TV's version [url] played well [ms] more. */
    @Synchronized
    fun notePlayed(url: String, ms: Long) {
        if (ms <= 0L) return
        val key = keyOf(url) ?: return
        entry(key)[1] += ms.toDouble()
    }

    private fun entry(key: String): DoubleArray =
        pending.getOrPut(key) {
            if (pending.size >= MAX_PENDING) pending.remove(pending.keys.first())
            DoubleArray(2)
        }

    /**
     * What goes with a playback call ({since, report}), or null: nothing to tell and asked a moment
     * ago. What's sent waits for [answered]; not answered, it's told next time.
     */
    @Synchronized
    fun outgoing(): JSONObject? {
        if (!loaded) return null
        val now = clock()
        if (inFlight.isNotEmpty()) return null
        if (pending.isEmpty() && now - askedAtMs in 0 until ASK_EVERY_MS) return null
        askedAtMs = now
        val keys = pending.entries.sortedByDescending { it.value[0] }.take(MAX_SENT).map { it.key }
        val sent = LinkedHashMap<String, DoubleArray>()
        val report = JSONArray()
        keys.forEach { key ->
            val values = pending.remove(key) ?: return@forEach
            sent[key] = values
            report.put(JSONObject().put("k", key).put("s", values[0]).put("w", values[1].toLong()))
        }
        inFlight = sent
        val body = JSONObject().put("since", since)
        if (report.length() > 0) body.put("report", report)
        return body
    }

    /**
     * The website's answer to a call that carried [outgoing] ([versions]: its "versions", null when
     * it had none or the call failed).
     */
    @Synchronized
    fun answered(versions: JSONObject?) {
        val sent = inFlight
        inFlight = emptyMap()
        if (versions == null) {
            // Not taken: told next time.
            sent.forEach { (key, values) ->
                val e = entry(key)
                e[0] += values[0]
                e[1] += values[1]
            }
            return
        }
        val at = versions.optLong("at", 0L)
        val items = versions.optJSONArray("items")
        val now = clock()
        if (items != null) {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val key = item.optString("k")
                if (key.length != 16 || !key.all { it in '0'..'9' || it in 'a'..'f' }) continue
                others.remove(key)
                others[key] = Seen(
                    stops = item.optDouble("s", 0.0).coerceAtLeast(0.0),
                    watchMs = item.optDouble("w", 0.0).coerceAtLeast(0.0),
                    atMs = now,
                    lastStopMs = item.optLong("l", 0L).coerceAtLeast(0L)
                )
            }
            while (others.size > MAX_KEPT) others.remove(others.keys.first())
        }
        if (at > 0L) since = at
        save()
    }

    /** The others' (stops, watched ms) for [url], faded to now; null when they have none. */
    @Synchronized
    fun others(url: String): Pair<Double, Double>? {
        val key = keyOf(url) ?: return null
        val seen = others[key] ?: return null
        val factor = fade(clock() - seen.atMs)
        return seen.stops * factor to seen.watchMs * factor
    }

    /** When another TV (or the VPS) last saw [url] stop (its own clock); null when never. */
    @Synchronized
    fun othersLastStopMs(url: String): Long? {
        val key = keyOf(url) ?: return null
        return others[key]?.lastStopMs?.takeIf { it > 0L }
    }

    private fun fade(elapsedMs: Long): Double =
        if (elapsedMs <= 0L) 1.0 else Math.pow(0.5, elapsedMs.toDouble() / LiveVersionScores.HALF_LIFE_MS)

    private fun save() {
        val store = prefs ?: return
        runCatching {
            val json = JSONObject()
            others.forEach { (key, seen) ->
                json.put(key, JSONArray().put(seen.stops).put(seen.watchMs).put(seen.atMs).put(seen.lastStopMs))
            }
            store.edit().putString(KEY_OTHERS, json.toString()).putLong(KEY_SINCE, since).apply()
        }
    }

    /** For tests: everything forgotten. */
    @Synchronized
    internal fun resetForTest() {
        others.clear()
        pending.clear()
        inFlight = emptyMap()
        since = 0L
        askedAtMs = 0L
        prefs = null
        loaded = true
        lastUrl = null
        lastKey = null
    }
}
