package com.nuvio.tv.data.dvr

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale

/** RCTV Cloud DVR: where a recording is in its life (as the website says). */
enum class DvrStatus {
    /** It will be recorded (from 5 minutes before it starts). */
    SCHEDULED,
    /** Being recorded now: it can be watched from the start while it goes on. */
    RECORDING,
    /** Recorded: kept 4 days from its end. */
    RECORDED,
    /** It couldn't be recorded. */
    FAILED;

    companion object {
        fun of(value: String?): DvrStatus? = when (value?.lowercase(Locale.ROOT)) {
            "scheduled" -> SCHEDULED
            "recording" -> RECORDING
            "recorded" -> RECORDED
            "failed" -> FAILED
            else -> null
        }
    }
}

/** A recording kept with the account (every profile sees it; [mine]: this profile asked for it). */
data class DvrRecording(
    val id: String,
    /** The Library item it records (a game's "espn:…" id or a guide program's "guide:…" id). */
    val eventKey: String,
    /** "sports", "news" or "event". */
    val kind: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
    val channelName: String,
    val channelLogo: String?,
    val startMs: Long,
    val endMs: Long,
    val status: DvrStatus,
    val durationSeconds: Long,
    val expiresAtMs: Long?,
    val mine: Boolean,
    /** The channel's other names (another version of it, the game's other networks). */
    val channelNames: List<String> = emptyList(),
    /** The Guide's channel id it was asked from (its guide), when known. */
    val epgChannelId: String? = null,
    /** The channel the recorder really recorded from (the IPTV's name for it). */
    val channelUsed: String? = null,
    /** A game: ESPN's id for it and its league ("football/nfl"), and its teams (home first). */
    val espnEventId: String? = null,
    val espnLeague: String? = null,
    val teams: List<String> = emptyList(),
    /** When it really ended (a game that ran long ends after [endMs]). */
    val endedAtMs: Long? = null,
    /** When the recorder really started it (5 minutes before [startMs], or later when asked late). */
    val startedAtMs: Long? = null,
    /** ★ PRIORITY: recorded with a backup version beside it (at most 2 at a time per account). */
    val priority: Boolean = false,
    /**
     * RCTV Skip Ads (owner): a finished recording's ad breaks, found on the account's VPS after it was
     * recorded (recorder ads.py); none while it's being recorded or before they're found.
     */
    val adBreaks: List<DvrAdBreak> = emptyList(),
    /**
     * RCTV Cloud DVR (owner: "van a DVR, van a ver The Five. Y aprieta The Five, entra con los
     * episodios grabados"): the show or team it was recorded for (its rule: news, a show, a team);
     * null for one event added by itself (a game, a special).
     */
    val ruleId: String? = null,
    val ruleKind: String = "",
    val ruleTitle: String = "",
    val ruleImage: String? = null,
    /**
     * RCTV (owner, 17 Dec): the Library item the profile on now added its show with (the DVR show
     * page's check stops the show from there); null when another profile added it.
     */
    val ruleOrigin: String? = null,
    /** RCTV (owner, 17 Dec): on the Master, the show's Schedules Direct picture (dvr-art). */
    val sdImage: String? = null
) {
    /**
     * It can be watched: recorded, or being recorded with something in it already (RCTV, owner: a
     * recording still looking for its channel has nothing to show; it isn't offered until it has).
     */
    val playable: Boolean
        get() = status == DvrStatus.RECORDED ||
            (status == DvrStatus.RECORDING && (!channelUsed.isNullOrBlank() || durationSeconds > 0L))

    /** The real time at the recording's first second (its playlist's position 0). */
    val recordedFromMs: Long get() = startedAtMs ?: (startMs - DvrRules.PRE_ROLL_MS)

    /** Where in the recording the real time [atMs] is (0 before it started). */
    fun positionAt(atMs: Long): Long = (atMs - recordedFromMs).coerceAtLeast(0L)
}

/** RCTV Skip Ads: one ad break of a finished recording, in seconds from its first second (position 0). */
data class DvrAdBreak(val startSec: Double, val endSec: Double)

/** What the TV sends when an event is added to the Library: what to record, from where, when. */
data class DvrEventInfo(
    val eventKey: String,
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String? = null,
    /** The channel as the Guide shows it (the recorder finds it in Jellyfin by name). */
    val channelName: String,
    /** Its other names (another version of the channel, the game's other networks). */
    val channelNames: List<String> = emptyList(),
    val channelLogo: String? = null,
    val epgChannelId: String? = null,
    val startMs: Long,
    /** When the guide says it ends (a game runs longer: ESPN says when it's really over). */
    val endMs: Long,
    val espnEventId: String? = null,
    /** "basketball/nba". */
    val espnLeague: String? = null,
    val teams: List<String> = emptyList(),
    /**
     * A news program or a show from the Guide: its next airings are recorded too, like YouTube TV,
     * but only the first time each one airs (never a repeat). A game is only that game.
     */
    val series: Boolean = false,
    /** The channel's id in the app (its later airings are named "guide:<id>:<start>" like the Guide's). */
    val channelKey: String? = null,
    /** What the guide says about this airing (to know a later repeat of it). */
    val airing: DvrAiring? = null
)

/** What the guide says about one airing: its episode, when it first aired, new, live. */
data class DvrAiring(
    val episodeTitle: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    /** The day it first aired, "yyyyMMdd"; null: not given. */
    val originalAirDay: String? = null,
    val description: String? = null,
    val isNew: Boolean = false,
    val isLive: Boolean = false
)

/**
 * RCTV Cloud DVR: which programs are recorded and what's sent for them. Only sports, news and
 * events are recorded: movies and series keep going to the Library through TMDB, as before.
 */
object DvrRules {
    const val KIND_SPORTS = "sports"
    const val KIND_NEWS = "news"
    const val KIND_EVENT = "event"

    /** The recorder starts this early (a 6:00 PM game starts recording at 5:55 PM). */
    const val PRE_ROLL_MS = 5L * 60 * 1000

    /** RCTV Skip Ads: at most this many ad breaks per recording (as the website keeps). */
    const val MAX_AD_BREAKS = 60

    /** A recording can't be longer than this (the website refuses it). */
    private const val MAX_LENGTH_MS = 12L * 60 * 60 * 1000

    private val NEWS_WORDS = setOf(
        "news", "newscast", "newsnight", "noticias", "noticiero", "noticiario", "telediario",
        "telenoticias", "informativo", "informativos"
    )
    private val NEWS_CATEGORIES = setOf("news", "noticias", "noticiero", "informativo", "informativos", "current affairs")

    /**
     * Only a-z and 0-9, in words, no accents. RCTV (owner, the SHIELD, 1 Jan 2027: the app froze and
     * closed opening a recorded game): it's asked for every channel of the Guide (thousands), so no
     * pattern is built here each time (that alone held the screen for seconds); the same answer.
     */
    fun plain(text: String): String {
        val simple = if (text.all { it.code < 128 }) text else {
            Normalizer.normalize(text, Normalizer.Form.NFKD)
                .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        }
        val lower = simple.lowercase(Locale.ROOT)
        val out = StringBuilder(lower.length)
        var gap = false
        for (c in lower) {
            if (c in 'a'..'z' || c in '0'..'9') {
                if (gap && out.isNotEmpty()) out.append(' ')
                gap = false
                out.append(c)
            } else {
                gap = true
            }
        }
        return out.toString()
    }

    /** "World News Tonight", "Noticiero Univision", or a program the guide files under News. */
    fun isNews(title: String, categories: List<String>): Boolean {
        if (plain(title).split(' ').any { it in NEWS_WORDS }) return true
        return categories.any { raw ->
            val cat = plain(raw)
            cat in NEWS_CATEGORIES || cat.split(' ').any { it == "news" || it == "noticias" }
        }
    }

    // RCTV (owner: "NCIS es una serie… Jimmy Fallon es un TV show… The Five es un TV show… Below Deck
    // es una serie"): what the guide (or TMDB) says a TV show is, never a series.
    private val SHOW_CATEGORIES = setOf(
        "talk", "talk show", "talk shows", "late night", "game show", "game shows", "concurso", "concursos",
        "newsmagazine", "public affairs", "interview", "entrevista", "entrevistas", "debate", "magazine",
        "variety", "variedades"
    )
    private val SERIES_CATEGORIES = setOf(
        "sitcom", "drama", "crime drama", "comedy drama", "medical drama", "legal drama", "police drama",
        "soap", "soap opera", "telenovela", "telenovelas", "science fiction", "fantasy", "animated", "anime",
        "action", "thriller", "mystery", "horror", "western", "reality", "miniseries", "series"
    )
    private val DOCUMENTARY_CATEGORIES = setOf("documentary", "documental", "documentales")
    private val SHOW_GENRES = setOf("talk", "news", "noticias", "charla")
    private val SERIES_GENRES = setOf(
        "drama", "crime", "crimen", "animation", "animacion", "soap", "telenovela", "sci fi fantasy",
        "sci fi y fantasy", "ciencia ficcion y fantasia", "action adventure", "accion y aventura", "kids", "ninos",
        "mystery", "misterio", "western", "war politics", "guerra y politica", "comedy", "comedia", "reality"
    )
    private val DOCUMENTARY_GENRES = setOf("documentary", "documental")
    /** Shows the guide may not file (an IPTV guide without categories). */
    private val SHOW_TITLES = listOf(
        "tonight show", "late show", "late late show", "late night with", "jimmy kimmel", "family feud",
        "jeopardy", "wheel of fortune", "price is right", "lets make a deal", "good morning america",
        "the daily show", "jesse watters", "gutfeld", "hannity", "ingraham angle", "press your luck"
    )
    private val SHOW_EXACT_TITLES = setOf("the five", "the view", "the talk", "outnumbered", "today")

    /**
     * RCTV (owner): a TV show (news, a talk or late-night show, a game show, a documentary show)
     * rather than a series (NCIS, Law & Order, Young Sheldon, Below Deck): Add to Library records
     * it every time it airs for the first time, like a game. A series and a movie go to the Library
     * through TMDB as always. By the guide's categories first, then TMDB's genres ([tmdbGenres],
     * when there's a match), then a few well-known names.
     */
    fun isTvShow(title: String, categories: List<String>, tmdbGenres: List<String> = emptyList()): Boolean {
        if (isNews(title, categories)) return true
        val cats = categories.map { plain(it) }.filter { it.isNotEmpty() }
        if (cats.any { it in SHOW_CATEGORIES }) return true
        if (cats.any { it in SERIES_CATEGORIES }) return false
        if (cats.any { it in DOCUMENTARY_CATEGORIES }) return true
        val genres = tmdbGenres.map { plain(it) }.filter { it.isNotEmpty() }
        if (genres.any { it in SHOW_GENRES }) return true
        if (genres.any { it in DOCUMENTARY_GENRES } && genres.none { it in SERIES_GENRES }) return true
        val name = plain(title)
        if (name in SHOW_EXACT_TITLES) return true
        return SHOW_TITLES.any { " $name ".contains(" $it ") }
    }

    /** sports (a game), news, or event (anything else the Library keeps as an event). */
    fun kindOf(isGame: Boolean, isNews: Boolean): String = when {
        isGame -> KIND_SPORTS
        isNews -> KIND_NEWS
        else -> KIND_EVENT
    }

    private val ESPN_ID = Regex("^espn:([a-z0-9-]{1,40}):([a-z0-9.-]{1,40}):([A-Za-z0-9_-]{1,40})$")

    /** A game's Library id "espn:basketball:nba:401" → ("basketball/nba", "401"). */
    /**
     * RCTV (owner: "como seleccionar un equipo en YouTube TV"): a team in My Teams as the website's
     * rule takes it ([league] "football/nfl", ESPN's [teamId]); its recording server records its games.
     */
    data class DvrTeam(val league: String, val teamId: String, val name: String, val logo: String)

    private val LEAGUE_PATH = Regex("^[a-z0-9-]{1,40}/[a-z0-9.-]{1,40}$")
    private val TEAM_NUMBER = Regex("^[0-9]{1,12}$")

    /**
     * The teams of [favoriteKeys] (My Teams: "football:nfl/18", "soccer/360", or a number alone from
     * before teams had their league), by their saved details ([saved]: name, badge, league), else by
     * what was sent before ([known], by key). One whose league or name isn't known yet is left out.
     */
    fun teamsToFollow(
        favoriteKeys: Set<String>,
        saved: List<com.nuvio.tv.domain.model.SportsTeam>,
        known: Map<String, DvrTeam> = emptyMap()
    ): Map<String, DvrTeam> {
        val out = LinkedHashMap<String, DvrTeam>()
        for (key in favoriteKeys.sorted()) {
            val id = com.nuvio.tv.domain.model.SportsTeamKey.teamIdOf(key)
            val team = saved.firstOrNull { com.nuvio.tv.domain.model.SportsTeamKey.of(it) == key }
                ?: saved.firstOrNull { it.id == id && com.nuvio.tv.domain.model.SportsTeamKey.isLegacy(key) }
            val fromKey = key.substringBeforeLast('/', "").takeIf { it.contains(':') }
            val league = (team?.leagueId ?: fromKey)?.trim()?.lowercase(Locale.ROOT)
                ?.replace(':', '/')?.takeIf { LEAGUE_PATH.matches(it) }
                ?: if (key.startsWith("soccer/")) "soccer/all" else null
            val name = team?.name?.trim().orEmpty()
            val made = if (league != null && name.isNotEmpty() && TEAM_NUMBER.matches(id)) {
                DvrTeam(
                    league = league,
                    teamId = id,
                    name = name.take(200),
                    logo = team?.badgeUrl?.takeIf { it.startsWith("https://") }.orEmpty()
                )
            } else {
                null
            }
            (made ?: known[key])?.let { out[key] = it }
        }
        return out
    }

    fun espnParts(eventKey: String): Pair<String, String>? {
        val m = ESPN_ID.matchEntire(eventKey) ?: return null
        return "${m.groupValues[1]}/${m.groupValues[2]}" to m.groupValues[3]
    }

    /** "ESPN/ABC", "CBS • NFL+", "FOX, FS1" → each network, in order. */
    fun networks(broadcast: String?): List<String> =
        broadcast.orEmpty()
            .split('•', '/', ',', '|', ';')
            .map { it.trim() }
            .filter { it.length in 2..60 }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(10)

    /** A game's usual length by sport (the guide's end when it has one; ESPN extends it). */
    fun usualGameLengthMs(sportPath: String?): Long {
        val hours = when (sportPath?.lowercase(Locale.ROOT)) {
            "football" -> 3.5
            "baseball" -> 3.25
            "basketball", "hockey" -> 2.75
            "soccer", "rugby" -> 2.25
            "mma", "boxing" -> 4.0
            else -> 3.0
        }
        return (hours * 60 * 60 * 1000).toLong()
    }

    /**
     * Recording it makes sense: its times are right, it has a channel or teams, and it hasn't ended
     * (a series' airing that ended still asks for its next ones).
     */
    /** RCTV (owner, 23 Dec 2026): it's on now (or in the recorder's 5 early minutes). */
    fun onNow(info: DvrEventInfo, nowMs: Long): Boolean =
        nowMs >= info.startMs - PRE_ROLL_MS && nowMs < info.endMs

    fun recordable(info: DvrEventInfo, nowMs: Long): Boolean =
        info.title.isNotBlank() &&
            info.endMs > info.startMs &&
            info.endMs - info.startMs <= MAX_LENGTH_MS &&
            (info.endMs > nowMs || (info.series && info.channelName.isNotBlank())) &&
            (info.channelName.isNotBlank() || (info.kind == KIND_SPORTS && info.teams.isNotEmpty()))

    /** An epoch day (the guide's "first aired") as "yyyyMMdd"; null when not given. */
    fun airDay(epochDay: Int): String? =
        if (epochDay <= 0) null else runCatching {
            java.time.LocalDate.ofEpochDay(epochDay.toLong()).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
        }.getOrNull()

    /**
     * A program's recording in the Guide: the one with its name ("guide:<channel>:<start>"), or one
     * on the same channel starting within 10 minutes of it (the recorder's guide may differ a little).
     */
    fun recordingForProgram(
        recordings: List<DvrRecording>,
        channelId: String,
        channelName: String,
        startMs: Long
    ): DvrRecording? {
        recordings.firstOrNull { it.eventKey == "guide:$channelId:$startMs" }?.let { return it }
        val prefix = "guide:$channelId:"
        val name = plain(channelName)
        return recordings.firstOrNull { rec ->
            kotlin.math.abs(rec.startMs - startMs) <= SAME_AIRING_MS &&
                (rec.eventKey.startsWith(prefix) || (name.isNotEmpty() && plain(rec.channelName) == name))
        }
    }

    private const val SAME_AIRING_MS = 10L * 60 * 1000

    fun requestJson(info: DvrEventInfo): JSONObject = JSONObject()
        .put("event_key", info.eventKey.take(200))
        .put("kind", info.kind)
        .put("title", info.title.take(200))
        .put("subtitle", info.subtitle.take(300))
        .put("image_url", info.imageUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty())
        .put("channel_name", info.channelName.take(120))
        .put("channel_names", JSONArray(info.channelNames.filter { it.isNotBlank() && it != info.channelName }.map { it.take(120) }.take(10)))
        .put("channel_logo", info.channelLogo?.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty())
        .put("epg_channel_id", info.epgChannelId.orEmpty().take(200))
        .put("start_at", Instant.ofEpochMilli(info.startMs).toString())
        .put("end_at", Instant.ofEpochMilli(info.endMs).toString())
        .put("espn_event_id", info.espnEventId.orEmpty())
        .put("espn_league", info.espnLeague.orEmpty())
        .put("teams", JSONArray(info.teams.filter { it.isNotBlank() }.map { it.take(80) }.take(4)))
        .put("series", info.series)
        .put("channel_key", info.channelKey.orEmpty().take(160))
        .apply {
            info.airing?.let { a ->
                put("airing", JSONObject()
                    .put("episode_title", a.episodeTitle.orEmpty().take(200))
                    .put("season", a.season.coerceIn(0, 9999))
                    .put("episode", a.episode.coerceIn(0, 99999))
                    .put("original_air_day", a.originalAirDay.orEmpty())
                    .put("description", a.description.orEmpty().take(1000))
                    .put("is_new", a.isNew)
                    .put("is_live", a.isLive))
            }
        }

    private fun time(value: Any?): Long? {
        val text = (value as? String)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(text.replace(' ', 'T')).toInstant().toEpochMilli() }.getOrNull()
    }

    /** The website's list: how many recordings at once the account has (0: no DVR), and its recordings. */
    fun parseList(text: String?): Pair<Int, List<DvrRecording>>? {
        val root = runCatching { JSONObject(text.orEmpty()) }.getOrNull() ?: return null
        val limit = root.optInt("record_limit", 0)
        val list = root.optJSONArray("recordings") ?: JSONArray()
        val out = ArrayList<DvrRecording>(list.length())
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
            val key = o.optString("event_key").takeIf { it.isNotBlank() } ?: continue
            val status = DvrStatus.of(o.optString("status")) ?: continue
            val start = time(o.opt("start_at")) ?: continue
            val end = time(o.opt("end_at")) ?: continue
            out += DvrRecording(
                id = id,
                eventKey = key,
                kind = o.optString("kind", KIND_EVENT),
                title = o.optString("title"),
                subtitle = o.optString("subtitle"),
                imageUrl = o.optString("image_url").takeIf { it.isNotBlank() },
                channelName = o.optString("channel_name"),
                channelLogo = o.optString("channel_logo").takeIf { it.isNotBlank() },
                startMs = start,
                endMs = end,
                status = status,
                durationSeconds = o.optLong("duration_seconds", 0L),
                expiresAtMs = time(o.opt("expires_at")),
                mine = o.optBoolean("mine", false),
                channelNames = texts(o.optJSONArray("channel_names")),
                epgChannelId = o.optString("epg_channel_id").takeIf { it.isNotBlank() },
                channelUsed = o.optString("channel_used").takeIf { it.isNotBlank() },
                espnEventId = o.optString("espn_event_id").takeIf { it.isNotBlank() },
                espnLeague = o.optString("espn_league").takeIf { it.isNotBlank() },
                teams = texts(o.optJSONArray("teams")),
                endedAtMs = time(o.opt("ended_at")),
                startedAtMs = time(o.opt("started_at")),
                priority = o.optBoolean("priority", false),
                adBreaks = if (status == DvrStatus.RECORDED) adBreaks(o.optJSONArray("ad_breaks")) else emptyList(),
                ruleId = o.optString("rule_id").takeIf { it.isNotBlank() && it != "null" },
                ruleKind = o.optString("rule_kind"),
                ruleTitle = o.optString("rule_title"),
                ruleImage = o.optString("rule_image").takeIf { it.startsWith("https://") },
                ruleOrigin = o.optString("rule_origin").takeIf { it.isNotBlank() && it != "null" },
                sdImage = o.optString("sd_image").takeIf { it.startsWith("https://") }
            )
        }
        return limit to out
    }

    /**
     * RCTV Skip Ads: the list's ad breaks ([[start, end], ...] in seconds), in order and apart; any
     * break that isn't is left out (at most [MAX_AD_BREAKS]).
     */
    fun adBreaks(array: JSONArray?): List<DvrAdBreak> {
        if (array == null) return emptyList()
        val out = ArrayList<DvrAdBreak>()
        for (i in 0 until minOf(array.length(), MAX_AD_BREAKS)) {
            val pair = array.optJSONArray(i) ?: continue
            if (pair.length() != 2) continue
            val start = pair.optDouble(0, Double.NaN)
            val end = pair.optDouble(1, Double.NaN)
            if (!start.isFinite() || !end.isFinite() || start < 0.0 || end <= start) continue
            if (out.isNotEmpty() && start < out.last().endSec) continue
            out += DvrAdBreak(start, end)
        }
        return out
    }

    private fun texts(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until minOf(array.length(), 20)).mapNotNull { i ->
            array.optString(i).trim().takeIf { it.isNotEmpty() && it != "null" }
        }
    }

    /** The playlist address the website gives for one recording (its own function, HTTPS only). */
    fun parsePlayUrl(text: String?, functionsBase: String): String? {
        val url = runCatching { JSONObject(text.orEmpty()).optString("url") }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val base = functionsBase.trimEnd('/')
        return url.takeIf { it.startsWith("https://") && it.startsWith("$base/dvr-play?t=") }
    }

    /**
     * RCTV (owner: recordings in Continue Watching on every TV): where this profile left each
     * recording, as the account keeps it ({progress:[{recording_id, position_ms, duration_ms,
     * watched_at}]}); null when the answer can't be read.
     */
    fun parseProgress(text: String?): List<DvrProgressStore.Entry>? {
        val list = runCatching { JSONObject(text.orEmpty()).optJSONArray("progress") }.getOrNull() ?: return null
        return (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            val id = item.optString("recording_id").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
            val position = item.optLong("position_ms", -1L).takeIf { it >= 0L } ?: return@mapNotNull null
            DvrProgressStore.Entry(
                recordingId = id.lowercase(),
                positionMs = position,
                durationMs = item.optLong("duration_ms", 0L).coerceAtLeast(0L),
                savedAtMs = time(item.opt("watched_at")) ?: 0L
            )
        }
    }
}
