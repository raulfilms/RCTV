package com.nuvio.tv.ui.screens.livetv

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * RCTV (owner): a channel the provider has more than once opens the version of it that has stopped
 * least on this TV. Each version keeps how long it played and how many times it stopped, fading
 * by half every [HALF_LIFE_MS] (a server the provider fixed gets its chance again).
 *
 * The version asked for (the Guide's) stays until it has stopped at least twice and another known
 * one clearly stops less; one that stops a lot with an untried version beside it tries that one.
 * RCTV (owner's rule): never a lower quality. Another version is only opened when both qualities
 * are known (as it played on this TV, else as the provider's name says) and it's as good or
 * better. A West feed or a FAST copy (its shows at other hours) is never opened first: it's still
 * where a failing channel turns to, as before. Kept on the TV by a fingerprint of each address,
 * never the address (it carries the IPTV login).
 *
 * RCTV (owner: "que todas las TVs aprendan juntas"): what the account's other TVs and its Cloud DVR
 * server saw of each version ([LiveVersionShare]) counts with this TV's own, and what this TV sees
 * is told to them.
 */
object LiveVersionScores {
    private const val TAG = "LiveVersionScores"
    private const val PREFS = "rctv_live_versions"
    private const val KEY_SCORES = "scores"
    private const val KEY_FALLBACK_ONLY = "fallback_only"
    private const val KEY_PLAYED_HEIGHTS = "played_heights"
    private const val KEY_NAMED_HEIGHTS = "named_heights"

    internal const val HOUR_MS = 3_600_000.0
    internal const val HALF_LIFE_MS = 3L * 24 * 60 * 60 * 1000
    /** Watched this long, or stopped twice (faded a little, still two), a version is judged. */
    internal const val KNOWN_WATCH_MS = 10.0 * 60 * 1000
    internal const val KNOWN_STOPS = 1.5
    /** Under a quarter of an hour watched counts as a quarter (one early stop isn't 60 an hour). */
    internal const val MIN_HOURS = 0.25
    /** Stops an hour that make a version bad: an untried one beside it gets tried. */
    internal const val BAD_RATE = 2.0
    /** Another version clearly stops less: at most half as often, and at least one an hour fewer. */
    internal const val BETTER_RATIO = 0.5
    internal const val BETTER_BY = 1.0
    /** The same version noted again this soon is the same stop (a handover, then its reconnect). */
    internal const val SAME_STOP_MS = 20_000L
    /** A version that failed this recently is skipped when another is there. */
    internal const val FAILED_RECENTLY_MS = 3L * 60 * 1000
    /** A better version that failed is tried again after this long (longer if it keeps failing). */
    internal const val RETURN_WAIT_MS = 5L * 60 * 1000
    private const val SAVE_EVERY_MS = 60_000L
    private const val MAX_KEPT = 400
    private const val MAX_HEIGHTS = 800

    /** Wall clock (the scores outlive the app and the TV's restarts). */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    private class Score(var stops: Double, var watchMs: Double, var atMs: Long)

    private val scores = HashMap<String, Score>()
    private val lastStopAtMs = HashMap<String, Long>()
    private var fallbackOnly: Set<String> = emptySet()
    /** Each version's picture height as it played here (truer than its name). */
    private val playedHeights = LinkedHashMap<String, Int>()
    /** Each version's picture height as the provider's name says ("FHD", "4K"...). */
    private var namedHeights: Map<String, Int> = emptyMap()
    private var pendingFallbackOnly: Set<String>? = null
    private var pendingNamedHeights: Map<String, Int>? = null
    private var prefs: SharedPreferences? = null
    private var loaded = false
    private var dirty = false
    private var lastSaveAtMs = 0L
    private var lastUrl: String? = null
    private var lastKey: String? = null
    /** Each channel's version it opened with (its quality is the one to keep), by channel. */
    private val homeByChannel = HashMap<String, String>()

    /**
     * The version of [url]'s channel to open (see above); [url] itself when it has no other.
     * [opening]: the channel opens with it (its quality is the one kept); false only asks (Quality's Auto).
     */
    @Synchronized
    fun pick(context: Context, url: String, opening: Boolean = true): String {
        val versions = LiveTvChannelVersions.of(url)
        if (versions.size < 2) return url
        load(context)
        val now = clock()
        val chosen = runCatching {
            choose(
                versions = versions,
                base = url,
                scoreOf = { version -> scoreNow(version, now) },
                fallbackOnly = { version -> keyOf(version) in fallbackOnly },
                qualityOf = { version -> qualityOf(version) }
            )
        }.getOrDefault(url)
        // Never the address: it carries the IPTV login.
        if (chosen != url && opening) {
            Log.i(TAG, "LIVE_BEST_VERSION: version ${versions.indexOf(chosen) + 1} of ${versions.size} instead of ${versions.indexOf(url) + 1}")
        }
        if (opening) {
            homeByChannel[LiveTvChannelVersions.channelKey(chosen)] = chosen
            if (homeByChannel.size > MAX_KEPT) homeByChannel.clear()
        }
        return chosen
    }

    /**
     * RCTV (owner, "baja un rato para no pararse"): the version to turn to when [current] fails,
     * null when the channel has no other. First the ones as good as the version the channel opened
     * with (its quality) or better, then the ones whose quality isn't known, a lower one last; each
     * group in the Guide's order after [current], skipping the ones that failed in the last
     * [FAILED_RECENTLY_MS] (unless every one did).
     */
    @Synchronized
    fun nextVersion(context: Context, current: String): String? {
        val versions = LiveTvChannelVersions.of(current)
        if (versions.size < 2) return null
        load(context)
        val now = clock()
        val start = versions.indexOf(current).coerceAtLeast(0)
        val rotated = (1 until versions.size).map { versions[(start + it) % versions.size] }
        val homeQuality = qualityOf(homeOf(current))
        val ordered = if (homeQuality == null) {
            rotated
        } else {
            rotated.sortedBy { version ->
                val quality = qualityOf(version)
                when {
                    quality == null -> 1
                    quality >= homeQuality -> 0
                    else -> 2
                }
            }
        }
        val chosen = ordered.firstOrNull { version -> !failedRecently(version, now) } ?: ordered.first()
        val quality = qualityOf(chosen)
        if (homeQuality != null && quality != null && quality < homeQuality) {
            Log.i(TAG, "LIVE_BEST_VERSION: the ones at ${homeQuality}p failed, ${quality}p for a while")
        }
        return chosen
    }

    /**
     * RCTV (owner): playing a lower quality than the channel opened with (its better versions
     * failed), the better one to go back to, or null (not lower, or none rested long enough). A
     * better version that failed waits [RETURN_WAIT_MS] since, twice as long for each of its
     * recent stops (up to 16 times): a dead one isn't tried over and over.
     */
    @Synchronized
    fun betterToReturnTo(context: Context, current: String): String? {
        val versions = LiveTvChannelVersions.of(current)
        if (versions.size < 2) return null
        load(context)
        val home = homeOf(current)
        val homeQuality = qualityOf(home) ?: return null
        val quality = qualityOf(current) ?: return null
        if (quality >= homeQuality) return null
        val now = clock()
        // Only versions the provider's list has now (it changes them when it's updated).
        val candidates = (listOf(home) + versions).distinct().filter { version ->
            version != current &&
                (version == home || keyOf(version) !in fallbackOnly) &&
                (qualityOf(version) ?: 0) >= homeQuality
        }
        return candidates.firstOrNull { version ->
            val key = keyOf(version)
            val last = lastStopAtMs[key] ?: return@firstOrNull true
            val stops = scores[key]?.let { decayed(it, now).first } ?: 0.0
            val wait = RETURN_WAIT_MS * (1L shl stops.toInt().coerceIn(0, 4))
            now - last !in 0 until wait
        }
    }

    /**
     * RCTV (owner: "¿cómo tú no puedes saber antes?"): the versions to try instead of [url] when it
     * isn't getting its video before it plays ([com.nuvio.tv.ui.screens.player.LiveVersionCheck]):
     * never a lower quality (both known and as good or better), never a West feed or a FAST copy,
     * none that stopped in the last minutes here or on another TV; the one that stops least first.
     */
    @Synchronized
    fun alternatives(context: Context, url: String): List<String> {
        val versions = LiveTvChannelVersions.of(url)
        if (versions.size < 2) return emptyList()
        load(context)
        val now = clock()
        val quality = qualityOf(url) ?: return emptyList()
        return versions.filter { version ->
            version != url &&
                keyOf(version) !in fallbackOnly &&
                (qualityOf(version) ?: 0) >= quality &&
                !failedRecently(version, now)
        }.sortedBy { version ->
            scoreNow(version, now)?.let { (stops, watchMs) -> stops / maxOf(watchMs / HOUR_MS, MIN_HOURS) } ?: 0.0
        }
    }

    /** (stops, watched ms) of [version] here and on the account's other TVs, faded to [now]; null untried. */
    private fun scoreNow(version: String, now: Long): Pair<Double, Double>? {
        val own = scores[keyOf(version)]?.let { decayed(it, now) }
        val others = LiveVersionShare.others(version)
        if (own == null) return others
        if (others == null) return own
        return (own.first + others.first) to (own.second + others.second)
    }

    /** [version] stopped in the last [FAILED_RECENTLY_MS], here or on another TV of the account. */
    private fun failedRecently(version: String, now: Long): Boolean {
        val here = lastStopAtMs[keyOf(version)]
        val there = LiveVersionShare.othersLastStopMs(version)
        return listOfNotNull(here, there).any { now - it in 0 until FAILED_RECENTLY_MS }
    }

    /** [url] picked by hand (Quality): its quality is the one kept for its channel from now on. */
    @Synchronized
    fun chosen(url: String) {
        if (LiveTvChannelVersions.of(url).size < 2) return
        homeByChannel[LiveTvChannelVersions.channelKey(url)] = url
    }

    /** The version [url]'s channel opened with, while the provider's list still has it (else the Guide's). */
    private fun homeOf(url: String): String {
        val versions = LiveTvChannelVersions.of(url)
        return homeByChannel[LiveTvChannelVersions.channelKey(url)]?.takeIf { it in versions } ?: versions.first()
    }

    private fun qualityOf(url: String): Int? = keyOf(url).let { playedHeights[it] ?: namedHeights[it] }

    /** [url] played [ms] more (the watchdog, once a second while the picture moves). */
    @Synchronized
    fun played(context: Context, url: String, ms: Long) {
        if (ms <= 0L) return
        if (LiveTvChannelVersions.of(url).size < 2) {
            // RCTV IPTV Status (owner, 24 Dec 2026: "lo que la TV ve"): a channel with one version is
            // told to the website too (its IPTV Status page); only told, nothing to rank here.
            LiveVersionShare.attach(context)
            LiveVersionShare.notePlayed(url, ms)
            return
        }
        load(context)
        val now = clock()
        val score = current(keyOf(url), now)
        score.watchMs += ms
        LiveVersionShare.notePlayed(url, ms)
        dirty = true
        if (now - lastSaveAtMs >= SAVE_EVERY_MS) save(now)
    }

    /** [url] stopped (a reconnect or a handover); the same stop noted twice counts once. */
    @Synchronized
    fun stopped(context: Context, url: String) {
        if (LiveTvChannelVersions.of(url).size < 2) {
            // RCTV IPTV Status (owner: "si no quiere load o load rápido y se para rápido, es que no sirve
            // el canal"): a channel with one version that didn't load or stopped is told too.
            val now = clock()
            val key = keyOf(url)
            val last = lastStopAtMs[key]
            if (last != null && now - last in 0 until SAME_STOP_MS) return
            lastStopAtMs[key] = now
            if (lastStopAtMs.size > MAX_KEPT) lastStopAtMs.clear()
            LiveVersionShare.attach(context)
            LiveVersionShare.noteStop(url)
            return
        }
        load(context)
        val now = clock()
        val key = keyOf(url)
        val last = lastStopAtMs[key]
        if (last != null && now - last in 0 until SAME_STOP_MS) return
        lastStopAtMs[key] = now
        if (lastStopAtMs.size > MAX_KEPT) lastStopAtMs.clear()
        current(key, now).stops += 1.0
        LiveVersionShare.noteStop(url)
        dirty = true
        save(now)
    }

    /** The picture height [url] plays at (the player, when its tracks are known). */
    @Synchronized
    fun playedHeight(context: Context, url: String, height: Int) {
        if (height <= 0 || LiveTvChannelVersions.of(url).size < 2) return
        load(context)
        val key = keyOf(url)
        if (playedHeights[key] == height) return
        playedHeights.remove(key)
        playedHeights[key] = height
        while (playedHeights.size > MAX_HEIGHTS) playedHeights.remove(playedHeights.keys.first())
        dirty = true
        save(clock())
    }

    /**
     * From the Guide's channel list, as the provider named each version: its West feeds and FAST
     * copies ([fallbackOnly], never opened first) and the heights the names say ([heights]).
     * Kept until the list is read again.
     */
    fun noteGuideVersions(fallbackOnly: Collection<String>, heights: Map<String, Int>) {
        val keys = fallbackOnly.mapTo(HashSet()) { hash(it) }
        val named = HashMap<String, Int>(heights.size)
        heights.forEach { (url, height) -> named[hash(url)] = height }
        synchronized(this) {
            if (loaded) {
                applyGuideVersions(keys, named)
            } else {
                pendingFallbackOnly = keys
                pendingNamedHeights = named
            }
        }
    }

    /**
     * The provider's list read again (it updates it: versions added, removed, renamed). A version
     * whose name now says another quality is another stream: what was learned of it is dropped.
     */
    private fun applyGuideVersions(keys: Set<String>, named: Map<String, Int>) {
        if (keys == fallbackOnly && named == namedHeights) return
        named.forEach { (key, height) ->
            val before = namedHeights[key]
            if (before != null && before != height) {
                playedHeights.remove(key)
                scores.remove(key)
            }
        }
        fallbackOnly = keys
        namedHeights = named
        dirty = true
        save(clock())
    }

    /**
     * Which of [versions] to open instead of [base]: (stops, watched ms) of each, null untried;
     * each one's picture height, null unknown. Pure, so it's tested by itself.
     */
    internal fun choose(
        versions: List<String>,
        base: String,
        scoreOf: (String) -> Pair<Double, Double>?,
        fallbackOnly: (String) -> Boolean,
        qualityOf: (String) -> Int?
    ): String {
        fun known(score: Pair<Double, Double>?) =
            score != null && (score.second >= KNOWN_WATCH_MS || score.first >= KNOWN_STOPS)
        fun rate(score: Pair<Double, Double>) = score.first / maxOf(score.second / HOUR_MS, MIN_HOURS)

        // One stop alone is chance: the version asked for is left only after two or more.
        val baseScore = scoreOf(base)?.takeIf { known(it) && it.first >= KNOWN_STOPS } ?: return base
        // RCTV (owner's rule): never a lower quality (nor one that can't be told).
        val baseQuality = qualityOf(base) ?: return base
        val baseRate = rate(baseScore)
        val others = versions.filter { version ->
            version != base && !fallbackOnly(version) && (qualityOf(version) ?: 0) >= baseQuality
        }
        val best = others
            .mapNotNull { version -> scoreOf(version)?.takeIf { known(it) }?.let { version to rate(it) } }
            .minByOrNull { it.second }
        if (best != null && best.second <= baseRate * BETTER_RATIO && baseRate - best.second >= BETTER_BY) {
            return best.first
        }
        if (baseRate >= BAD_RATE) {
            // An untried one (never stopped lately) before staying on a bad one.
            others.firstOrNull { version ->
                val score = scoreOf(version)
                !known(score) && (score == null || score.first < 1.0)
            }?.let { return it }
        }
        return base
    }

    private fun decayed(score: Score, now: Long): Pair<Double, Double> {
        val factor = fade(now - score.atMs)
        return score.stops * factor to score.watchMs * factor
    }

    /** [key]'s score faded to [now] (a new one when it has none). */
    private fun current(key: String, now: Long): Score {
        val score = scores.getOrPut(key) { Score(0.0, 0.0, now) }
        val factor = fade(now - score.atMs)
        score.stops *= factor
        score.watchMs *= factor
        score.atMs = now
        return score
    }

    private fun fade(elapsedMs: Long): Double =
        if (elapsedMs <= 0L) 1.0 else Math.pow(0.5, elapsedMs.toDouble() / HALF_LIFE_MS)

    private fun keyOf(url: String): String {
        if (url == lastUrl) lastKey?.let { return it }
        return hash(url).also {
            lastUrl = url
            lastKey = it
        }
    }

    /** A fingerprint of the address (not the address: it carries the IPTV login). */
    private fun hash(url: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun readHeights(values: Set<String>?): Map<String, Int> {
        val map = LinkedHashMap<String, Int>()
        values?.forEach { entry ->
            val key = entry.substringBefore(':')
            val height = entry.substringAfter(':', "").toIntOrNull() ?: return@forEach
            if (key.isNotEmpty() && height > 0) map[key] = height
        }
        return map
    }

    private fun Map<String, Int>.asStrings(): Set<String> = mapTo(HashSet()) { (key, height) -> "$key:$height" }

    private fun load(context: Context) {
        LiveVersionShare.attach(context)
        if (loaded) return
        loaded = true
        runCatching {
            val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = store
            store.getString(KEY_SCORES, null)?.let { text ->
                val json = JSONObject(text)
                json.keys().forEach { key ->
                    val values = json.optJSONArray(key) ?: return@forEach
                    if (values.length() < 3) return@forEach
                    scores[key] = Score(values.optDouble(0, 0.0), values.optDouble(1, 0.0), values.optLong(2, 0L))
                }
            }
            fallbackOnly = store.getStringSet(KEY_FALLBACK_ONLY, null)?.toHashSet() ?: emptySet()
            playedHeights.putAll(readHeights(store.getStringSet(KEY_PLAYED_HEIGHTS, null)))
            namedHeights = readHeights(store.getStringSet(KEY_NAMED_HEIGHTS, null))
        }.onFailure { Log.w(TAG, "LIVE_BEST_VERSION: saved scores unreadable, starting over") }
        val pendingKeys = pendingFallbackOnly
        val pendingHeights = pendingNamedHeights
        pendingFallbackOnly = null
        pendingNamedHeights = null
        if (pendingKeys != null && pendingHeights != null) applyGuideVersions(pendingKeys, pendingHeights)
    }

    private fun save(now: Long) {
        if (!dirty) return
        val store = prefs ?: return
        dirty = false
        lastSaveAtMs = now
        runCatching {
            if (scores.size > MAX_KEPT) {
                scores.entries.sortedBy { it.value.atMs }.take(scores.size - MAX_KEPT).map { it.key }.forEach { scores.remove(it) }
            }
            val json = JSONObject()
            scores.forEach { (key, score) ->
                json.put(key, JSONArray().put(score.stops).put(score.watchMs).put(score.atMs))
            }
            store.edit()
                .putString(KEY_SCORES, json.toString())
                .putStringSet(KEY_FALLBACK_ONLY, HashSet(fallbackOnly))
                .putStringSet(KEY_PLAYED_HEIGHTS, playedHeights.asStrings())
                .putStringSet(KEY_NAMED_HEIGHTS, namedHeights.asStrings())
                .apply()
        }
    }
}
