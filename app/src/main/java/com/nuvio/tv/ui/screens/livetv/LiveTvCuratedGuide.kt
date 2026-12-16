package com.nuvio.tv.ui.screens.livetv

import android.content.Context
import android.util.Log
import com.nuvio.tv.domain.model.LiveTvChannel
import org.json.JSONObject
import java.util.Locale

/**
 * RCTV (owner's list): the Guide's United States and Puerto Rico channels as the owner chose them
 * (assets/live-guide-curated.json, made from his spreadsheet by tools/live-guide): each one under
 * his name and in his category. Everything else from the provider's US groups stays out. The
 * other countries' channels are the International category, by country. Leagues, game passes and
 * events never show in the Guide: Sports finds games and fights in them.
 *
 * A channel the provider has more than once ("TNT", "TNT FHD backup", "TNT West"; a 24/7 show
 * from two of its lists) shows once; the others are its versions, which the player turns to when
 * the one playing fails ([LiveTvChannelVersions]).
 *
 * Used only when the playlist is the one the list was made from (enough of its names are in it):
 * any other provider's channels are sorted the usual way.
 */
internal object LiveTvCuratedGuide {

    private const val TAG = "LiveTvCuratedGuide"
    private const val ASSET = "live-guide-curated.json"

    /**
     * The categories in the list's order (the Guide lists its channels in this order). RCTV
     * (14-nov-2026): his categories ([GuideBrowse.CURATED_CATEGORIES]); a list of the earlier
     * kind is still read.
     */
    // RCTV (owner): Puerto Rico is the first category of the Guide's menu, but its channels come
    // after the others' in the whole list (the Guide still starts with ABC, NBC, FOX, CBS and CW).
    private val CATEGORY_ORDER = (
        GuideBrowse.CURATED_CATEGORIES.filter { it != GuideBrowse.INTERNATIONAL && it != GuideBrowse.PUERTO_RICO } + listOf(
            GuideBrowse.TV_SHOWS, GuideBrowse.NEWS, GuideBrowse.SPORTS, GuideBrowse.MOVIES,
            GuideBrowse.CHANNELS_24_7, GuideBrowse.LIFESTYLE, GuideBrowse.CRIME_REALITY, GuideBrowse.KIDS,
            GuideBrowse.DOCUMENTARIES, GuideBrowse.GAME_SHOWS_CLASSICS, GuideBrowse.MUSIC, GuideBrowse.LATINO,
            GuideBrowse.LOCAL, GuideBrowse.PUERTO_RICO
        )
        ).distinct()

    /** One of the list's channels: its category, the name it shows under and its country. */
    private class Listed(
        val category: GuideBrowse,
        val publicName: String,
        val country: String,
        val order: Int,
        /**
         * RCTV (owner): the name shown, when the row gives one apart from [publicName] (which still
         * finds the channel's versions): "Tennis 2 Channel" for "Tennis Channel 2".
         */
        val shownName: String = publicName,
        /** RCTV (owner): the app's own logo for it (a bundled logo's name), when the row gives one. */
        val logoKey: String? = null
    )

    private class Rules(
        /** Every listed name's channel, in the list's order. */
        val listed: List<Listed>,
        /** By the provider's name for the channel ([nameKey]). */
        val byOriginal: Map<String, Listed>,
        /**
         * RCTV: channels kept inside by name ([nameKey]) with their country: the local stations
         * (Sports finds games on them; a network's page lists its locals). Never in the Guide.
         */
        val internalNames: Map<String, String>,
        val internalGroups: Set<String>,
        /** Playlist group ([groupKey]) -> country code or region (International). */
        val countries: Map<String, String>
    )

    /** What a playlist becomes with the list. */
    class Applied(
        /** The Guide's channels: the list's, then the other countries'. */
        val visible: List<LiveTvChannel>,
        /** Not in the Guide: leagues and events (Sports reads them) and the channels' other versions. */
        val hidden: List<LiveTvChannel>
    )

    @Volatile private var rules: Rules? = null
    @Volatile private var loaded = false

    /** Reads the list once (off the main thread). */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            rules = runCatching {
                parse(context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
            }.onFailure { Log.w(TAG, "Channel list unavailable: ${it.javaClass.simpleName}") }.getOrNull()
            loaded = true
        }
    }

    /** For tests: the list from its text. */
    internal fun loadForTest(json: String) {
        synchronized(this) {
            rules = parse(json)
            loaded = true
        }
    }

    private fun parse(text: String): Rules {
        val json = JSONObject(text)
        val lists = json.getJSONObject("lists")
        val byOriginal = HashMap<String, Listed>()
        val all = ArrayList<Listed>()
        var order = 0
        for (category in CATEGORY_ORDER) {
            val list = lists.optJSONArray(category.name) ?: continue
            val categoryCountry = if (category == GuideBrowse.PUERTO_RICO) "PR" else "US"
            for (i in 0 until list.length()) {
                val row = list.optJSONArray(i) ?: continue
                val original = row.optString(0).trim()
                if (original.isEmpty()) continue
                val public = row.optString(1, "").trim().ifEmpty { original }
                // RCTV: the row's territory ("US", "PR") when it gives one.
                val country = row.optString(2, "").trim().uppercase(Locale.ROOT).ifEmpty { categoryCountry }
                // RCTV: the name shown, when the row gives one (its fourth column).
                val shown = row.optString(3, "").trim().ifEmpty { public }
                // RCTV (owner): the app's own logo for it, when the row gives one (its fifth column).
                val logoKey = row.optString(4, "").trim().ifEmpty { null }
                val listed = Listed(category, public, country, order++, shown, logoKey)
                all += listed
                // A name listed twice keeps its first place.
                byOriginal.putIfAbsent(nameKey(original), listed)
            }
        }
        val internalNames = HashMap<String, String>()
        json.optJSONArray("internal")?.let { names ->
            for (i in 0 until names.length()) {
                val row = names.optJSONArray(i) ?: continue
                val original = row.optString(0).trim()
                if (original.isEmpty()) continue
                internalNames[nameKey(original)] = row.optString(1, "").trim().uppercase(Locale.ROOT).ifEmpty { "US" }
            }
        }
        val internal = json.optJSONArray("internalGroups")
        val internalGroups = HashSet<String>()
        if (internal != null) for (i in 0 until internal.length()) internalGroups += groupKey(internal.optString(i))
        val countries = HashMap<String, String>()
        json.optJSONObject("countries")?.let { map ->
            map.keys().forEach { group -> countries[groupKey(group)] = map.optString(group) }
        }
        return Rules(all, byOriginal, internalNames, internalGroups, countries)
    }

    /**
     * [channels] (the playlist's, as loaded) with the list: or null when the list doesn't fit this
     * playlist (another provider), so the Guide sorts them the usual way.
     */
    fun apply(channels: List<LiveTvChannel>): Applied? {
        val rules = rules ?: return null
        if (rules.byOriginal.isEmpty() || channels.isEmpty()) return null

        // The list's channels found, each with every version of it.
        class Slot(val listed: Listed) {
            val members = ArrayList<LiveTvChannel>()
        }
        // One per channel the list names (two names of one show in a category are one channel).
        val slotsByKey = LinkedHashMap<String, Slot>()
        /** A list channel by its version key alone: the provider's other versions find it so. */
        val slotByVersion = HashMap<String, Slot>()
        fun slotKey(listed: Listed) = "${listed.category.name}|${versionKey(listed.publicName)}"
        rules.listed.forEach { listed ->
            val slot = slotsByKey.getOrPut(slotKey(listed)) { Slot(listed) }
            slotByVersion.putIfAbsent(versionKey(listed.publicName), slot)
        }
        val unlisted = ArrayList<LiveTvChannel>()
        var found = 0
        for (channel in channels) {
            val listed = rules.byOriginal[nameKey(channel.name)]
            if (listed == null) {
                unlisted += channel
                continue
            }
            found++
            slotsByKey.getValue(slotKey(listed)).members += channel
        }
        // Not this provider's playlist: too few of the list's names in it.
        if (found < minimumMatches(rules.byOriginal.size)) return null

        val hidden = ArrayList<LiveTvChannel>()
        val international = LinkedHashMap<String, MutableList<LiveTvChannel>>()
        for (channel in unlisted) {
            // RCTV: a local station: inside, as a station ([GuideBrowse.LOCAL]) of its country.
            val stationCountry = rules.internalNames[nameKey(channel.name)]
            if (stationCountry != null) {
                hidden += channel.copy(country = stationCountry, guideCategory = GuideBrowse.LOCAL.name)
                continue
            }
            val group = channel.groupTitle?.let(::groupKey).orEmpty()
            when {
                group in rules.internalGroups -> hidden += channel
                rules.countries.containsKey(group) -> {
                    val country = rules.countries.getValue(group)
                    international.getOrPut("$country|${versionKey(channel.name)}") { ArrayList() } +=
                        channel.copy(country = country)
                }
                isUsOrPuertoRicoGroup(group) -> {
                    // Another version of one of the list's channels ("USA: TNT West"); anything
                    // else from the US groups isn't in the owner's list.
                    slotByVersion[versionKey(channel.name)]?.members?.add(channel)
                }
                // Streaming services' copies and anything else: not in the Guide.
            }
        }

        val visible = ArrayList<LiveTvChannel>(slotsByKey.size + international.size)
        // RCTV (owner): by the names the provider gives them (the Guide's versions carry its
        // channel's name): West feeds and FAST copies, never the version a channel opens first,
        // and each version's quality ("FHD", "4K"...), as a channel never opens a lower one.
        val fallbackOnly = ArrayList<String>()
        val namedHeights = HashMap<String, Int>()
        fun noteVersions(ordered: List<LiveTvChannel>) {
            if (ordered.size < 2) return
            ordered.forEach { version ->
                if (versionPenalty(version) >= FALLBACK_ONLY_PENALTY) fallbackOnly += version.streamUrl
                LiveTvChannelVersions.heightInName(version.name)?.let { namedHeights[version.streamUrl] = it }
            }
        }
        slotsByKey.values
            .filter { it.members.isNotEmpty() }
            .sortedBy { it.listed.order }
            .forEach { slot ->
                val ordered = orderVersions(slot.members)
                noteVersions(ordered)
                // RCTV (owner): the logo he chose for it, over the provider's ("Tele 11").
                val ownLogo = slot.listed.logoKey?.let { key -> runCatching { ChannelLogoLibrary.logoUriForKey(key) }.getOrNull() }
                val shown = ordered.first().copy(
                    name = slot.listed.shownName,
                    guideCategory = slot.listed.category.name,
                    country = slot.listed.country,
                    logoUrl = ownLogo ?: ordered.first().logoUrl
                )
                visible += shown
                ordered.drop(1).forEach { version ->
                    hidden += version.copy(
                        name = shown.name,
                        country = shown.country,
                        versionOf = shown.id,
                        logoUrl = ownLogo ?: version.logoUrl
                    )
                }
            }
        international.values.forEach { members ->
            val ordered = orderVersions(members)
            noteVersions(ordered)
            val shown = ordered.first().copy(guideCategory = GuideBrowse.INTERNATIONAL.name)
            visible += shown
            ordered.drop(1).forEach { version -> hidden += version.copy(versionOf = shown.id) }
        }
        LiveVersionScores.noteGuideVersions(fallbackOnly, namedHeights)
        return Applied(visible, hidden)
    }

    /** The provider's best version first: its own feed, then a backup, a FAST copy, a West feed. */
    private fun orderVersions(members: List<LiveTvChannel>): List<LiveTvChannel> =
        members.withIndex().sortedWith(compareBy({ versionPenalty(it.value) }, { it.index })).map { it.value }

    private fun versionPenalty(channel: LiveTvChannel): Int {
        val name = channel.name.lowercase(Locale.ROOT)
        val group = channel.groupTitle?.lowercase(Locale.ROOT).orEmpty()
        return when {
            westWord.containsMatchIn(name) -> 3
            name.startsWith("tubi") || "tubi" in group -> 2
            "backup" in name -> 1
            else -> 0
        }
    }

    private val westWord = Regex("\\bwest\\b")

    /** A FAST copy (2) or a West feed (3): its shows at other hours than the Guide's. */
    private const val FALLBACK_ONLY_PENALTY = 2

    private fun minimumMatches(listed: Int): Int = maxOf(30, listed / 7)

    private fun isUsOrPuertoRicoGroup(group: String): Boolean =
        group.startsWith("usa") || group.startsWith("us|") || group.startsWith("pri") || group.startsWith("24/7")

    /** A provider's name compared as it is, any case or spacing. */
    internal fun nameKey(name: String): String =
        name.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).joinToString(" ")

    /** A group's name, any case or spacing ("USA |  Flo Sports" is "USA | Flo Sports"). */
    internal fun groupKey(group: String): String =
        group.lowercase(Locale.ROOT).filterNot { it.isWhitespace() }

    private val prefix = Regex("^\\s*(usa|us|tubi|pri|pr)\\s*[:|]\\s*")
    private val sevenPrefix = Regex("^\\s*(en\\s+)?24/7\\s*[·:|]?\\s*")
    private val versionWords = setOf("hd", "fhd", "uhd", "4k", "sd", "backup", "bk", "east", "west", "channel", "feed")

    /**
     * What makes two of the provider's channels the same one: "USA: TNT FHD backup", "USA: TNT
     * West" and "TNT" are "tnt"; "24/7 · 13 Reasons Why" and "EN 24/7 | 13 Reasons Why" are
     * "13 reasons why".
     */
    internal fun versionKey(name: String): String {
        var text = name.lowercase(Locale.ROOT).replace("ⓧ", " ")
        var before: String
        do {
            before = text
            text = prefix.replaceFirst(text, "")
            text = sevenPrefix.replaceFirst(text, "")
        } while (text != before)
        val words = text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toMutableList()
        while (words.size > 1 && words.last() in versionWords) words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }
}

/**
 * RCTV: every version of the Guide's channels by their address, so the player can turn to
 * another when the one playing fails. Addresses carry the IPTV login: never logged.
 */
object LiveTvChannelVersions {
    @Volatile private var byUrl: Map<String, List<String>> = emptyMap()
    /** RCTV (owner): each version's picture height, as its name says it ("4K", "FHD", "HD"). */
    @Volatile private var namedHeight: Map<String, Int> = emptyMap()
    /** RCTV (owner): each version's picture height as it played (truer than its name). */
    private val playedHeight = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** From the Guide's channels and their versions ([LiveTvChannel.versionOf]). */
    fun update(channels: List<LiveTvChannel>, hidden: List<LiveTvChannel>) {
        val versions = hidden.filter { it.versionOf != null }.groupBy { it.versionOf }
        if (versions.isEmpty()) {
            byUrl = emptyMap()
            namedHeight = emptyMap()
            return
        }
        val map = HashMap<String, List<String>>()
        val heights = HashMap<String, Int>()
        channels.forEach { channel ->
            val others = versions[channel.id] ?: return@forEach
            val all = (listOf(channel) + others)
                .filter { it.streamUrl.startsWith("http://") || it.streamUrl.startsWith("https://") }
                .distinctBy { it.streamUrl }
            val urls = all.map { it.streamUrl }
            if (urls.size > 1) {
                urls.forEach { map[it] = urls }
                all.forEach { version -> heightInName(version.name)?.let { heights[version.streamUrl] = it } }
            }
        }
        byUrl = map
        namedHeight = heights
    }

    /** RCTV (owner): a version's picture height: as it played, else as its name says; null unknown. */
    fun heightOf(url: String): Int? = playedHeight[url] ?: namedHeight[url]

    /** RCTV: the picture height [url] played at (its quality shown truly from then on). */
    fun learnHeight(url: String, height: Int) {
        if (height > 0 && byUrl.containsKey(url)) playedHeight[url] = height
    }

    private val heightWords = listOf(
        Regex("\\b(4k|uhd|2160p?)\\b") to 2160,
        Regex("\\b(fhd|1080[pi]?)\\b") to 1080,
        Regex("\\b(hd|720p?)\\b") to 720,
        Regex("\\b(sd|480p?|576p?)\\b") to 480
    )

    /** "Bravo 4K" 2160, "Bravo FHD" 1080, "Bravo HD" 720, "Bravo SD" 480; null when it doesn't say. */
    internal fun heightInName(name: String): Int? {
        val text = name.lowercase(java.util.Locale.ROOT)
        return heightWords.firstOrNull { (words, _) -> words.containsMatchIn(text) }?.second
    }

    /** The channel's versions in order (the first is the one the Guide shows), or just [url]. */
    fun of(url: String): List<String> = byUrl[url] ?: listOf(url)

    /** The version after [url] (around to the first), or null when the channel has no other. */
    fun next(url: String): String? {
        val all = byUrl[url] ?: return null
        val index = all.indexOf(url)
        return all[(index + 1) % all.size].takeIf { it != url }
    }

    /** One key for every version of a channel (its first address). */
    fun channelKey(url: String): String = byUrl[url]?.firstOrNull() ?: url
}
