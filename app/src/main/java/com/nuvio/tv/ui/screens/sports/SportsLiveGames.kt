package com.nuvio.tv.ui.screens.sports

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.R
import com.nuvio.tv.core.util.FastText
import com.nuvio.tv.data.local.LiveTvDataStore
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot
import com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.math.abs

// ---------------------------------------------------------------------------------------------
// Live by the clock: a game whose start time has come is live, without waiting for the scores.
// ---------------------------------------------------------------------------------------------

/** How long after its start a game not yet marked over still counts as live. */
private const val LIVE_WINDOW_MS = 4L * 60 * 60 * 1000

/** How often the pages look at the clock (an upcoming game goes live on time). */
internal const val SPORTS_CLOCK_TICK_MS = 30_000L

/** Live now: marked live, or upcoming and its start time has come (within a game's length). */
internal fun SportsEvent.isLiveAt(now: Long): Boolean = when (status) {
    SportsEventStatus.LIVE -> true
    SportsEventStatus.FINISHED -> false
    SportsEventStatus.UPCOMING -> {
        val start = startTimeMs
        // On now by the guide or YouTube (Banana Ball, whose schedule has no live scores); a game
        // whose time isn't set yet (TBA), or a golf tournament (days long: ESPN says when it's on),
        // doesn't go live by the clock.
        id in BananaBallLiveIds.ids ||
            (!startTimeTba() && !isGolf() && start != null && now >= start && now < start + LIVE_WINDOW_MS)
    }
}

/** Its start time isn't set yet ("TBA", Banana Ball's schedule): only its day is known. */
internal fun SportsEvent.startTimeTba(): Boolean =
    status == SportsEventStatus.UPCOMING && statusDetail.equals(com.nuvio.tv.data.remote.espn.BananaBallSource.TIME_TBA, ignoreCase = true)

/**
 * Its time isn't set (TBA) but it's its day: it may be on now, so a channel showing it is looked
 * for before its page opens.
 */
internal fun SportsEvent.mayBeOnNow(now: Long): Boolean {
    val start = startTimeMs ?: return false
    return startTimeTba() && abs(now - start) < TBA_DAY_MS
}

/** A TBA game is put in its day's evening: this far either side is still its day. */
private const val TBA_DAY_MS = 14L * 60 * 60 * 1000

/** "Sat, Feb 6 • TBA": the day of a game whose time isn't set yet. */
internal fun tbaStartLabel(startMs: Long): String =
    java.text.SimpleDateFormat("EEE, MMM d", java.util.Locale.getDefault()).format(java.util.Date(startMs)) + " • TBA"

/** The game as the clock has it: an upcoming game whose time has come shows as live. */
internal fun SportsEvent.withClock(now: Long): SportsEvent = when {
    status != SportsEventStatus.UPCOMING || !isLiveAt(now) -> this
    // On now: "TBA" doesn't say where it's at.
    startTimeTba() -> copy(status = SportsEventStatus.LIVE, statusDetail = null)
    else -> copy(status = SportsEventStatus.LIVE)
}

// ---------------------------------------------------------------------------------------------
// The game in the TV guide: the channel showing it now.
// ---------------------------------------------------------------------------------------------

/** A game on a channel of the guide: the channel, its program, and how sure the match is. */
internal data class GameAiring(
    val channel: LiveTvChannel,
    val program: EpgProgram,
    val score: Int,
    /** How it was found: its guide program, a team's own channel, or a channel named after the game. */
    val kind: GameAiringKind = GameAiringKind.PROGRAM,
    /** RCTV (owner's order): its place among the channels showing the game ([SportsGameChannels.find]). */
    val tier: Int = 0
)

internal enum class GameAiringKind { PROGRAM, TEAM_CHANNEL, GAME_CHANNEL }

/**
 * Finds a game in the Live TV guide (the IPTV channels and their EPG): the programs on now (or
 * starting in a few minutes) whose title has both teams ("NBA Basketball: Chicago Bulls at Minnesota
 * Timberwolves", "Bulls vs. Timberwolves", "Real Madrid - Barcelona"), or one team when the rest
 * says it's that game (a live, game-length program starting with it). Not the shows about it
 * (pregame, highlights, replays).
 */
internal object SportsGameChannels {

    // -------------------------------------------------------------- by the network showing the game

    /** ESPN's short names for networks, as IPTV channels name them. */
    private val NETWORK_ALIASES = mapOf(
        "nflnet" to "nflnetwork", "nfln" to "nflnetwork", "mlbn" to "mlbnetwork", "nhln" to "nhlnetwork",
        "cbssn" to "cbssportsnetwork", "cbssports" to "cbssportsnetwork", "secn" to "secnetwork",
        "secnplus" to "secnetwork", "btn" to "bigtennetwork", "accn" to "accnetwork", "usanet" to "usanetwork",
        "usa" to "usanetwork", "nbatv" to "nbatv", "golf" to "golfchannel", "tennis" to "tennischannel",
        "fs1" to "foxsports1", "fs2" to "foxsports2", "foxsports1" to "foxsports1", "foxsports2" to "foxsports2",
        "tudn" to "tudn", "unimas" to "unimas", "univision" to "univision", "telemundo" to "telemundo",
        "beinsports" to "beinsports", "espndeportes" to "espndeportes", "trutv" to "trutv",
        "pac12" to "pac12network", "longhornnetwork" to "longhornnetwork", "lhn" to "longhornnetwork"
    )

    /** Streaming-only services: no IPTV channel to look for. */
    private val STREAMING_ONLY = setOf(
        "espn+", "espnplus", "peacock", "primevideo", "amazonprimevideo", "appletv", "appletv+", "netflix",
        "max", "paramount+", "paramountplus", "youtube", "youtubetv", "nbaleaguepass", "nhlpowerplay",
        "mlbtv", "nflplus", "dazn", "fubo", "fubotv", "espnapp", "espnunlimited", "foxone"
    )

    /** Over-the-air networks: their IPTV channels are local stations ("FOX 5 New York", "ABC 7 Chicago"). */
    private val BROADCAST_NETWORKS = setOf("abc", "cbs", "nbc", "fox", "cw")

    /** Words after an over-the-air network's name that make it another channel ("FOX News", "CBS Sports"). */
    private val NOT_THE_NETWORK = setOf(
        "news", "sports", "sport", "business", "life", "kids", "family", "soul", "deportes", "comedy",
        "weather", "now", "classics", "movies", "cinema", "reality", "nation", "radio"
    )

    /** "US: ESPN 2 FHD" → "espn2"; "US | NFL Network HD" → "nflnetwork". */
    private fun channelKey(name: String): String {
        val words = normalize(com.nuvio.tv.ui.screens.livetv.LiveTvViewModel.stripCountryTag(name))
            .split(' ')
            .filter { it.isNotBlank() && it !in CHANNEL_NOISE }
        return words.joinToString("")
    }

    private val CHANNEL_NOISE = setOf(
        "hd", "fhd", "uhd", "sd", "4k", "hevc", "h265", "1080p", "720p", "1080", "720", "east", "west",
        "us", "backup", "raw", "60fps", "50fps", "vip"
    )

    private fun networkKey(network: String): String {
        val raw = network.lowercase().replace("+", "plus")
        if (raw.replace(" ", "") in STREAMING_ONLY || network.lowercase().replace(" ", "") in STREAMING_ONLY) return ""
        val key = normalize(network).split(' ').filter { it.isNotBlank() && it !in CHANNEL_NOISE }.joinToString("")
        return NETWORK_ALIASES[key] ?: key
    }

    /**
     * RCTV: the channel of a network showing the game ([networks], ESPN's names), when the
     * provider's guide doesn't name the game: a US channel first, then any. Over-the-air networks
     * match their local stations ("FOX 5 New York" for FOX), never their other channels.
     */
    fun byNetwork(
        channels: List<LiveTvChannel>,
        networks: List<String>,
        spanish: Boolean = false,
        /** RCTV (owner): the event, for its teams' cities' local stations. */
        event: SportsEvent? = null
    ): LiveTvChannel? {
        val usOrder = event != null && !spanish && isUsMajorLeague(event)
        val markets = if (usOrder && event != null) teamMarkets(event) else emptyList()
        for (network in networks) {
            val wanted = networkKey(network)
            if (wanted.length < 2) continue
            // RCTV (owner's order): a game on ABC, CBS, FOX or NBC is surely on that network's
            // station in the teams' cities ("CO | Denver ABC KMGH"); ESPN may name the station itself
            // ("KMGH"). Those first, then the network's main channel.
            if (markets.isNotEmpty()) {
                channels.firstOrNull { channel ->
                    isLocalStation(channel) && inMarket(channel, markets) && localStationOf(channel, wanted) &&
                        !inSpanish(channel)
                }?.let { return it }
            }
            if (usOrder && wanted.length == 4 && (wanted[0] == 'k' || wanted[0] == 'w')) {
                channels.firstOrNull { channel ->
                    isLocalStation(channel) && has(normalize(channel.name), wanted) && !inSpanish(channel)
                }?.let { return it }
            }
            val matches = channels.filter { channel ->
                val key = channelKey(channel.name)
                val aliased = NETWORK_ALIASES[key] ?: key
                when {
                    aliased == wanted || key == wanted -> true
                    wanted in BROADCAST_NETWORKS -> {
                        val words = normalize(com.nuvio.tv.ui.screens.livetv.LiveTvViewModel.stripCountryTag(channel.name)).split(' ')
                        words.firstOrNull() == wanted && words.drop(1).none { it in NOT_THE_NETWORK }
                    }
                    else -> false
                }
            }
            if (matches.isEmpty()) continue
            // RCTV (owner): in English, the US's first (never another language's). For his leagues,
            // never a US channel in Spanish either (Univision, Telemundo, ESPN Deportes).
            val english = matches.mapNotNull { m ->
                if (usOrder && inSpanish(m)) null else languageRank(m, emptyList(), emptyList(), spanish)?.let { m to it }
            }
            english.minByOrNull { it.second }?.first?.let { return it }
        }
        return null
    }

    /**
     * RCTV (owner): every channel of the networks showing the game ([byNetwork]'s, in its order),
     * for when the one opened can't play: the teams' cities' stations of that network (both
     * cities), the stations ESPN names, then the network's own channels; never in Spanish for his
     * leagues.
     */
    fun byNetworkAll(
        channels: List<LiveTvChannel>,
        networks: List<String>,
        spanish: Boolean = false,
        event: SportsEvent? = null
    ): List<LiveTvChannel> {
        val usOrder = event != null && !spanish && isUsMajorLeague(event)
        val markets = if (usOrder && event != null) teamMarkets(event) else emptyList()
        val found = LinkedHashSet<LiveTvChannel>()
        for (network in networks) {
            val wanted = networkKey(network)
            if (wanted.length < 2) continue
            if (markets.isNotEmpty()) {
                // The home team's city first, then the other's.
                markets.forEach { market ->
                    channels.filterTo(found) { channel ->
                        isLocalStation(channel) && inMarket(channel, listOf(market)) && localStationOf(channel, wanted) &&
                            !inSpanish(channel)
                    }
                }
            }
            if (usOrder && wanted.length == 4 && (wanted[0] == 'k' || wanted[0] == 'w')) {
                channels.filterTo(found) { channel ->
                    isLocalStation(channel) && has(normalize(channel.name), wanted) && !inSpanish(channel)
                }
            }
            val matches = channels.filter { channel ->
                val key = channelKey(channel.name)
                val aliased = NETWORK_ALIASES[key] ?: key
                when {
                    aliased == wanted || key == wanted -> true
                    wanted in BROADCAST_NETWORKS -> {
                        val words = normalize(com.nuvio.tv.ui.screens.livetv.LiveTvViewModel.stripCountryTag(channel.name)).split(' ')
                        words.firstOrNull() == wanted && words.drop(1).none { it in NOT_THE_NETWORK }
                    }
                    else -> false
                }
            }
            matches
                .mapNotNull { m -> if (usOrder && inSpanish(m)) null else languageRank(m, emptyList(), emptyList(), spanish)?.let { m to it } }
                .sortedBy { it.second }
                .mapTo(found) { it.first }
        }
        return found.toList()
    }

    /**
     * RCTV (owner's order) for a network's channel among a game's channels: national, the teams'
     * cities' stations, other stations; an over-the-air network's main channel (it may show another
     * region's game) after the provider's game channels. Outside his leagues, after the guide's.
     */
    fun networkTier(channel: LiveTvChannel, event: SportsEvent, spanish: Boolean = false): Int {
        if (spanish || !isUsMajorLeague(event)) return TIER_OTHER_COUNTRY
        return when {
            isLocalStation(channel) -> if (inMarket(channel, teamMarkets(event))) TIER_LOCAL_TEAM_CITY else TIER_LOCAL
            isOverTheAirMain(channel) -> TIER_GAME_CHANNEL + 1
            else -> TIER_NATIONAL
        }
    }

    /** A program starting this soon can be the game (the guide's slot may start on the hour). */
    private const val STARTING_SOON_MS = 15L * 60 * 1000
    /** A program starting this close to the game's start is the game's slot. */
    private const val SAME_START_MS = 40L * 60 * 1000
    /** Shorter than this, a program with one team only isn't the game. */
    private const val GAME_LENGTH_MS = 80L * 60 * 1000
    private const val MIN_SCORE = 60
    /** A Banana Ball game with no time yet ("TBA", put in the evening): a program that day can be it. */
    private const val BANANA_BALL_DAY_MS = 14L * 60 * 60 * 1000

    /**
     * RCTV (owner): channels that talk about games and never show them (betting and talk
     * networks): "In-Game Live Gameday Denver Broncos vs. Pittsburgh Steelers" isn't the game.
     */
    private val NOT_GAME_CHANNELS = listOf("sports grid", "sportsgrid", "vsin")

    private fun isNotGameChannel(channel: LiveTvChannel): Boolean {
        val name = normalize(channel.name)
        return NOT_GAME_CHANNELS.any { has(name, it) }
    }

    /** RCTV (owner): programs about a game (by their title), not the game. */
    private val NOT_THE_GAME_SHOWS = listOf(
        "gameday", "game day", "countdown", "betting", "odds", "picks", "fantasy", "watch party",
        "watchalong", "live reaction", "in game live"
    )

    /** Shows about a game, not the game. */
    private val NOT_THE_GAME = listOf(
        "pregame", "pre game", "postgame", "post game", "previa", "postpartido", "post partido",
        "highlights", "resumen", "resumenes", "recap", "replay", "repeticion", "diferido", "encore",
        "rewind", "classic", "classics", "preview", "review", "condensed", "best of", "press conference",
        "rueda de prensa", "conferencia de prensa", "analysis", "analisis", "magazine", "draft"
    )

    /** Words that say what sport a program is ("NBA Basketball", "Fútbol"). */
    private fun sportWords(event: SportsEvent): List<String> {
        val sport = normalize(event.sportName.orEmpty())
        val league = normalize(event.leagueName.orEmpty())
        val words = ArrayList<String>()
        if (league.isNotBlank()) words += league
        event.leagueId?.substringAfter(':')?.substringBefore('.')?.let { words += normalize(it) }
        words += when {
            "basket" in sport -> listOf("basketball", "baloncesto", "basquetbol", "basket")
            "baseball" in sport -> listOf("baseball", "beisbol", "pelota")
            "hockey" in sport -> listOf("hockey")
            "soccer" in sport || "futbol" in sport -> listOf("soccer", "futbol", "football", "liga", "league", "cup", "copa")
            "football" in sport -> listOf("football", "futbol americano")
            "motor" in sport || "racing" in sport -> listOf("racing", "motorsport", "motorsports", "auto racing", "carreras")
            "boxing" in sport -> listOf("boxing", "boxeo", "ppv", "pay per view")
            "wrestling" in sport -> listOf("wrestling", "lucha libre", "ppv", "pay per view")
            else -> listOf(sport)
        }
        return words.filter { it.length >= 3 }.distinct()
    }

    /** "Man Utd" and "Manchester United" are one name. */
    internal fun canonical(text: String): String = (" $text ")
        .replace(" man utd ", " manchester united ")
        .replace(" man united ", " manchester united ")
        .replace(" man city ", " manchester city ")
        .replace(" utd ", " united ")
        .replace(" psg ", " paris saint germain ")
        .replace(" paris sg ", " paris saint germain ")
        .replace(" st ", " saint ")
        .trim()

    /**
     * "Chicago Bulls" → "chicago bulls": no accents, punctuation or case.
     *
     * RCTV (MEM-07): without regular expressions. This runs for every program on the guide, for
     * every game looked for: it compiled three new ones each time (nine per program), and on
     * Android their native memory piled up past 1 GB in seconds on a Mi Box 4 (the system closed
     * the app on Sports). The same texts come again and again (one program, many games): the
     * latest ones are kept.
     */
    internal fun normalize(text: String): String {
        if (text.length > NORMALIZED_KEPT_MAX_LENGTH) return FastText.asciiWords(text)
        synchronized(normalized) { normalized[text] }?.let { return it }
        val result = FastText.asciiWords(text)
        synchronized(normalized) { normalized[text] = result }
        return result
    }

    /** The latest texts made comparable (a program's title, its first 400 characters of description). */
    private val normalized = object : LinkedHashMap<String, String>(NORMALIZED_KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > NORMALIZED_KEPT
    }
    private const val NORMALIZED_KEPT = 4_096
    private const val NORMALIZED_KEPT_MAX_LENGTH = 600

    private val CLUB_SUFFIXES = setOf("fc", "cf", "afc", "sc")

    /** A team's names to look for: "chicago bulls", "bulls"; "arsenal" (not "arsenal fc"). */
    private fun teamNames(name: String, aliases: List<String>): List<String> =
        (listOf(name) + aliases)
            .map { canonical(normalize(it)) }
            .map { FastText.withoutWords(it, CLUB_SUFFIXES) }
            .filter { it.length >= 3 }
            .distinct()

    private fun has(text: String, phrase: String): Boolean = " $text ".contains(" $phrase ")

    /** How a team shows in a text: 2 with a name of two words or more, 1 with a one-word name, 0 not at all. */
    private fun teamIn(text: String, names: List<String>): Int {
        var best = 0
        names.forEach { name ->
            if (has(text, name)) best = maxOf(best, if (' ' in name) 2 else 1)
        }
        return best
    }

    fun find(
        channels: List<LiveTvChannel>,
        epgByChannel: Map<String, List<EpgProgram>>,
        event: SportsEvent,
        now: Long,
        /** RCTV (owner): La Liga's or the Champions League's game in Spanish (else in English). */
        spanish: Boolean = false,
        /**
         * RCTV (owner: the game was on NBA TV Canada while Altitude showed a talk show): another
         * country's channels after the US's instead of left out, for the game's list of channels
         * to turn to. The US's still come first.
         */
        otherCountriesLast: Boolean = false
    ): List<GameAiring> {
        val home = teamNames(event.homeTeamName, event.homeTeamAliases)
        val away = teamNames(event.awayTeamName, event.awayTeamAliases)
        if (home.isEmpty() && away.isEmpty()) return emptyList()
        val sportWords = sportWords(event)
        // Banana Ball's times are often "TBA" (or just its schedule's), as are some PPV shows': any
        // program of the game on now is it.
        val gameStart = event.startTimeMs?.takeUnless { event.isBananaBall() || event.isGolf() || event.startTimeTba() }
        // RCTV (owner): his order (the US first, in English) is for the NFL, NBA, MLB and NHL and the
        // NCAA's football, basketball and baseball only.
        val usOrder = !spanish && isUsMajorLeague(event)
        val markets = if (usOrder) teamMarkets(event) else emptyList()
        val found = ArrayList<GameAiring>()
        val seen = HashSet<String>()
        channels.forEach { channel ->
            // RCTV (owner): a betting or talk channel's show about the game isn't the game.
            if (usOrder && isNotGameChannel(channel)) return@forEach
            val channelPrograms = epgByChannel[channel.epgChannelId ?: channel.id]
            // A channel named after the game, often with no guide: a PPV show ("PPV 1: Fundora vs
            // Hadribeaj"); RCTV, any game a provider's event channels carry today ("NBA 1: Boston
            // Celtics vs Charlotte Hornets 7:00 PM ET", "EPL 01: Everton v Coventry City", "(63) Yale
            // vs. Brown (2026-11-06 18:00:00 ET)").
            ppvChannelAiring(channel, channelPrograms, home, away, event, now)?.let { airing ->
                if (seen.add("${channel.id}|ppv")) found += airing
            }
            // RCTV (owner): a team's own channel ("NFL | Washington Commanders") during its game.
            teamChannelAiring(channel, channelPrograms, home, away, event, now)?.let { airing ->
                if (seen.add("${channel.id}|team")) found += airing
            }
            val programs = channelPrograms ?: return@forEach
            programs.forEach program@{ program ->
                // On now, or starting in a few minutes.
                if (program.endMs <= now || program.startMs > now + STARTING_SOON_MS) return@program
                // Around the game's own time (not an old game between the same teams).
                if (gameStart != null && (program.endMs <= gameStart || program.startMs >= gameStart + LIVE_WINDOW_MS)) return@program
                var score = scoreOf(program, home, away, sportWords, gameStart, usOrder)
                // RCTV (owner): a local station in one of the teams' cities with its league's game
                // on at the game's time ("NFL Football" on Denver's ABC during the Broncos' game).
                if (usOrder && score < MIN_SCORE && gameStart != null && markets.isNotEmpty() &&
                    isLocalStation(channel) && inMarket(channel, markets) &&
                    leagueGameHeading(program, event) && program.startMs <= gameStart + SAME_START_MS
                ) {
                    score = LOCAL_LEAGUE_GAME_SCORE
                }
                if (score < MIN_SCORE) return@program
                if (!seen.add("${channel.id}|${program.startMs}")) return@program
                found += GameAiring(channel, program, score + channelBonus(channel))
            }
        }
        if (!usOrder) {
            // Every other game as before: in English, the US's channels first, then the UK's, then
            // other English-speaking countries'; never one in another language. In Spanish, the US's
            // Spanish networks, then Spain's, then Latin America's.
            return found
                .mapNotNull { airing -> languageRank(airing.channel, home, away, spanish)?.let { airing.copy(tier = it) } }
                .sortedWith(compareBy<GameAiring> { it.tier }.thenByDescending { it.score })
        }
        // RCTV (owner's order, games in English): the US first, always: a national channel showing
        // it, then a local station (the teams' cities' first), then the playlist's team channels,
        // then its channels named after the game. Another country's channel (Canada's, the UK's)
        // only when no US channel has the game; never one in another language, not even a US
        // channel in Spanish (Univision, Telemundo).
        val ranked = found.mapNotNull { airing ->
            englishTier(airing, home, away, markets)?.let { airing.copy(tier = it) }
        }
        val inTheUs = ranked.filter { it.tier < TIER_OTHER_COUNTRY }
        // Another country's tiers are all after the US's: kept, they come last.
        return (if (otherCountriesLast) ranked else inTheUs.ifEmpty { ranked })
            .sortedWith(compareBy<GameAiring> { it.tier }.thenByDescending { it.score })
    }

    /**
     * RCTV (owner): the leagues his order (the US first, in English) is for: the NFL, NBA, MLB and
     * NHL, and the NCAA's football, basketball (men's and women's) and baseball.
     */
    private val US_MAJOR_LEAGUES = setOf(
        "nfl", "nba", "mlb", "nhl",
        "college-football", "mens-college-basketball", "womens-college-basketball", "college-baseball"
    )

    /** An NFL, NBA, MLB, NHL or NCAA football, basketball or baseball game. */
    fun isUsMajorLeague(event: SportsEvent): Boolean =
        event.leagueId?.substringAfter(':')?.substringBefore('.')?.lowercase() in US_MAJOR_LEAGUES

    /** One of those leagues' feeds ("nfl", "college-football"), for More to Watch. */
    fun isUsMajorLeaguePath(leaguePath: String): Boolean = leaguePath.lowercase() in US_MAJOR_LEAGUES

    /** RCTV (owner's order): national, local (the teams' cities', any), team channel, game channel, other countries. */
    const val TIER_NATIONAL = 0
    const val TIER_LOCAL_TEAM_CITY = 1
    const val TIER_LOCAL = 2
    const val TIER_TEAM_CHANNEL = 3
    const val TIER_GAME_CHANNEL = 4
    const val TIER_OTHER_COUNTRY = 10

    private fun englishTier(airing: GameAiring, home: List<String>, away: List<String>, markets: List<String>): Int? {
        // RCTV (owner): his leagues' games in English: never a channel in Spanish, even the US's.
        if (inSpanish(airing.channel)) return null
        val rank = languageRank(airing.channel, home, away) ?: return null
        if (rank != 0) return TIER_OTHER_COUNTRY + rank
        return when (airing.kind) {
            GameAiringKind.TEAM_CHANNEL -> TIER_TEAM_CHANNEL
            GameAiringKind.GAME_CHANNEL -> TIER_GAME_CHANNEL
            GameAiringKind.PROGRAM -> when {
                !isLocalStation(airing.channel) -> TIER_NATIONAL
                inMarket(airing.channel, markets) -> TIER_LOCAL_TEAM_CITY
                else -> TIER_LOCAL
            }
        }
    }

    /** An over-the-air network's main channel ("ABC", "FOX"), not one of its local stations. */
    fun isOverTheAirMain(channel: LiveTvChannel): Boolean {
        if (isLocalStation(channel)) return false
        val words = normalize(com.nuvio.tv.ui.screens.livetv.LiveTvViewModel.stripCountryTag(channel.name)).split(' ')
        return words.firstOrNull() in BROADCAST_NETWORKS && words.drop(1).none { it in NOT_THE_NETWORK }
    }

    /**
     * RCTV (owner): a US channel in English, for the lists that keep to the US when they can (not
     * Puerto Rico's, nor a US channel in Spanish).
     */
    fun isUsEnglishChannel(channel: LiveTvChannel): Boolean = countryOf(channel) == "US" && !inSpanish(channel)

    /**
     * RCTV (owner): a channel in Spanish, the US's too ("CA | San Francisco Univision 14 KDTV",
     * "Telemundo 52 Los Angeles", "ESPN Deportes"): never one for his leagues' games, which are in
     * English. By its name; by its group only when the group says it's in Spanish ("USA | Latino").
     */
    internal fun inSpanish(channel: LiveTvChannel): Boolean {
        val name = canonical(normalize(channel.name))
        if (SPANISH_CHANNEL_WORDS.any { has(name, it) }) return true
        val group = canonical(normalize(channel.groupTitle.orEmpty()))
        return SPANISH_GROUP_WORDS.any { has(group, it) }
    }

    private val SPANISH_CHANNEL_WORDS = listOf(
        "univision", "unimas", "telemundo", "galavision", "tudn", "universo", "deportes", "espanol",
        "estrella", "azteca", "latino", "telexitos", "canal"
    )
    private val SPANISH_GROUP_WORDS = listOf("latino", "latin", "espanol", "spanish", "hispan")

    // -------------------------------------------------------------- the teams' cities' local stations

    /**
     * RCTV: a local over-the-air station ("CO | Denver ABC KMGH", "FOX 5 WNYW"): the owner's list
     * puts them in Local; else a US call sign (K or W and three letters) beside a network's name.
     */
    internal fun isLocalStation(channel: LiveTvChannel): Boolean {
        if (channel.guideCategory == com.nuvio.tv.ui.screens.livetv.GuideBrowse.LOCAL.name) return true
        val words = normalize(channel.name).split(' ')
        return words.any { it in LOCAL_NETWORK_WORDS } &&
            words.any { it.length == 4 && (it[0] == 'k' || it[0] == 'w') && it !in NOT_CALL_SIGNS }
    }

    private val LOCAL_NETWORK_WORDS = setOf("abc", "cbs", "nbc", "fox", "cw", "pbs", "my", "mytv", "ion", "telemundo", "univision", "independent")
    private val NOT_CALL_SIGNS = setOf("west", "wild", "kids", "king", "kings", "wolf", "wing", "wins", "keys", "kick", "wire", "wave", "word", "work", "wwe")

    /** [channel] is a local station of [network] ("abc" for "PA | Pittsburgh ABC WTAE"). */
    private fun localStationOf(channel: LiveTvChannel, network: String): Boolean {
        if (network !in BROADCAST_NETWORKS) return false
        val words = normalize(channel.name).split(' ')
        val at = words.indexOf(network)
        return at >= 0 && words.drop(at + 1).none { it in NOT_THE_NETWORK }
    }

    /**
     * RCTV: the cities whose local stations carry the game: each team's city ("Pittsburgh
     * Steelers" -> "pittsburgh"), or its market when the team is named after a region ("New
     * England" -> Boston, "Golden State" -> San Francisco).
     */
    internal fun teamMarkets(event: SportsEvent): List<String> {
        val result = LinkedHashSet<String>()
        for (team in listOf(event.homeTeamName, event.awayTeamName)) {
            val words = canonical(normalize(team)).split(' ').filter { it.isNotBlank() }
            if (words.size < 2) continue
            // Every name before the nickname ("los angeles", "los"): the longer first.
            for (size in (words.size - 1) downTo 1) {
                val place = words.take(size).joinToString(" ")
                REGION_MARKETS[place]?.let { result += it }
                if (place.length >= 4 && place !in NOT_A_CITY) result += place
            }
        }
        return result.toList()
    }

    private fun inMarket(channel: LiveTvChannel, markets: List<String>): Boolean {
        if (markets.isEmpty()) return false
        val name = canonical(normalize(channel.name))
        return markets.any { has(name, it) }
    }

    /** Teams named after a region: the cities of its local stations. */
    private val REGION_MARKETS: Map<String, List<String>> = mapOf(
        "new england" to listOf("boston"),
        "golden state" to listOf("san francisco", "oakland", "san jose"),
        "minnesota" to listOf("minneapolis"),
        "carolina" to listOf("charlotte", "raleigh"),
        "arizona" to listOf("phoenix"),
        "utah" to listOf("salt lake"),
        "florida" to listOf("miami", "fort lauderdale"),
        "colorado" to listOf("denver"),
        "texas" to listOf("dallas", "fort worth"),
        "tennessee" to listOf("nashville"),
        "indiana" to listOf("indianapolis"),
        "green bay" to listOf("green bay", "milwaukee"),
        "vegas" to listOf("las vegas"),
        "anaheim" to listOf("los angeles"),
        "la" to listOf("los angeles"),
        "new jersey" to listOf("new york"),
        "brooklyn" to listOf("new york"),
        "tampa bay" to listOf("tampa"),
        "washington" to listOf("washington"),
        "seattle" to listOf("seattle")
    )

    /** First words of team names that aren't a station's city. */
    private val NOT_A_CITY = setOf(
        "golden", "team", "real", "inter", "club", "saint", "santa", "fort", "green",
        // College teams ("North Carolina", "West Virginia", "Central Michigan").
        "north", "south", "east", "west", "central", "northern", "southern", "eastern", "western", "middle"
    )

    /** "NFL Football", "NBA Basketball", "Thursday Night Football": the league's game, as a local station lists it. */
    private fun leagueGameHeading(program: EpgProgram, event: SportsEvent): Boolean {
        val heading = canonical(normalize(listOfNotNull(program.title, program.subtitle).joinToString(" ")))
        if (NOT_THE_GAME.any { has(heading, it) } || NOT_THE_GAME_SHOWS.any { has(heading, it) }) return false
        val league = event.leagueId?.substringAfter(':')?.substringBefore('.')?.lowercase() ?: return false
        val sport = when (league) {
            "nfl" -> "football"
            "nba", "wnba" -> "basketball"
            "mlb" -> "baseball"
            "nhl" -> "hockey"
            else -> return false
        }
        if (!has(heading, sport)) return false
        return has(heading, league) || has(heading, "night") || has(heading, "sunday") || has(heading, "thanksgiving")
    }

    /** RCTV (every game by its teams): [program] says only [event]'s league ("NBA Basketball"), not which game. */
    internal fun saysLeagueGame(program: EpgProgram, event: SportsEvent): Boolean = leagueGameHeading(program, event)

    /** A local station in a team's city with its league's game on at the game's time. */
    private const val LOCAL_LEAGUE_GAME_SCORE = 70

    /**
     * Where [channel] stands for a game in English: 0 the US's (or one named after the game, which
     * the provider's English event channels are), 1 the UK's or a country it doesn't say, 2 another
     * English-speaking country's; null for another language's, never shown for a game.
     */
    internal fun languageRank(channel: LiveTvChannel, home: List<String>, away: List<String>, spanish: Boolean = false): Int? {
        if (spanish) return spanishRank(channel)
        val country = countryOf(channel)
        if (country != null) return ENGLISH_COUNTRIES[country]
        val name = canonical(normalize(channel.name))
        val group = canonical(normalize(channel.groupTitle.orEmpty()))
        if (NOT_ENGLISH.any { has(name, it) || has(group, it) }) return null
        return if (teamIn(name, home) > 0 && teamIn(name, away) > 0) 0 else 1
    }

    /**
     * RCTV (owner): a channel for a game in Spanish (La Liga, the Champions League): 0 the US's
     * Spanish networks (ESPN Deportes, TUDN, Univision...), 1 Spain's, 2 Latin America's; null for
     * any other (an English one).
     */
    private fun spanishRank(channel: LiveTvChannel): Int? {
        val name = canonical(normalize(channel.name))
        val group = canonical(normalize(channel.groupTitle.orEmpty()))
        val saysSpanish = SPANISH_NETWORKS.any { has(name, it) || has(group, it) }
        val country = countryOf(channel)
        return when {
            saysSpanish && (country == null || country == "US") -> 0
            country == "ES" -> 1
            country in LATIN_AMERICA -> 2
            saysSpanish -> 2
            else -> null
        }
    }

    /** The leagues whose games can also be watched in Spanish. */
    private val SPANISH_LEAGUES = setOf("esp.1", "uefa.champions")

    /** Whether [event] can be watched in Spanish too (La Liga, the Champions League). */
    fun hasSpanish(event: SportsEvent): Boolean =
        event.leagueId?.substringAfter(':')?.lowercase() in SPANISH_LEAGUES

    private val SPANISH_NETWORKS = listOf(
        "espn deportes", "fox deportes", "deportes", "espanol", "en espanol", "tudn", "univision", "unimas",
        "telemundo", "universo", "galavision", "movistar", "laliga tv", "gol", "vix", "bein sports xtra espanol"
    )

    private val LATIN_AMERICA = setOf(
        "MX", "AR", "CO", "CL", "PE", "VE", "EC", "UY", "PY", "BO", "CR", "PA", "DO", "GT", "HN", "SV", "NI", "PR"
    )

    private fun countryOf(channel: LiveTvChannel): String? {
        channel.country?.let { com.nuvio.tv.ui.screens.livetv.LiveTvCountry.normalize(it) }?.let { return it }
        for (text in listOfNotNull(channel.name, channel.groupTitle)) {
            val code = com.nuvio.tv.core.util.GuideText.countryPrefix(text)?.first ?: continue
            com.nuvio.tv.ui.screens.livetv.LiveTvCountry.normalize(code)?.let { return it }
        }
        return null
    }

    /** RCTV (owner): the US first, then the UK, then other English-speaking countries. */
    private val ENGLISH_COUNTRIES = mapOf("US" to 0, "GB" to 1, "CA" to 2, "IE" to 2, "AU" to 2, "NZ" to 2)

    /** Channels in another language that don't say their country. */
    private val NOT_ENGLISH = listOf(
        "sportv", "deportes", "espanol", "en espanol", "tudn", "univision", "telemundo", "movistar",
        "globo", "premiere", "sky sport", "dazn", "eleven", "viaplay", "ziggo", "rmc", "canal", "latino",
        "brasil", "brazil", "portugal", "mexico", "argentina", "france", "italia", "deutschland"
    )

    /** The leagues whose teams have their own channels with some providers. */
    private val TEAM_CHANNEL_LEAGUES = setOf("nfl", "nba", "mlb", "nhl", "wnba", "mls")

    /**
     * RCTV (owner): a team's own channel during its game: named after one of the two teams and its
     * league ("NFL | Washington Commanders", in an "NBA Teams" group), from a little before the game
     * to its end. Just below a channel named after the game; the home team's first.
     */
    private fun teamChannelAiring(
        channel: LiveTvChannel,
        programs: List<EpgProgram>?,
        home: List<String>,
        away: List<String>,
        event: SportsEvent,
        now: Long
    ): GameAiring? {
        val league = event.leagueId?.substringAfter(':')?.substringBefore('.')?.lowercase()
            ?.takeIf { it in TEAM_CHANNEL_LEAGUES } ?: return null
        val name = canonical(normalize(channel.name))
        val group = canonical(normalize(channel.groupTitle.orEmpty()))
        if (!has(name, league) && !has(group, league)) return null
        val homeIn = teamIn(name, home) > 0
        val awayIn = teamIn(name, away) > 0
        if (homeIn == awayIn) return null // neither team, or both (the game's own channel, above)
        if (NOT_THE_GAME.any { has(name, it) || has(group, it) }) return null
        val start = event.startTimeMs ?: return null
        if (now < start - STARTING_SOON_MS || now > start + LIVE_WINDOW_MS) return null
        val onNow = programs?.firstOrNull { it.isAiringAt(now) }
        // RCTV (owner, 22 Dec: a Steelers game played basketball on the Steelers' channel): the
        // team's channel whose guide says it's on something else isn't the game.
        if (onNow != null && showsSomethingElse(onNow, home, away, event)) return null
        val program = onNow ?: EpgProgram(
            channelId = channel.epgChannelId ?: channel.id,
            title = com.nuvio.tv.domain.model.GameTitle.of(event),
            startMs = now,
            endMs = now + LIVE_WINDOW_MS,
            isLive = true
        )
        return GameAiring(
            channel, program, TEAM_CHANNEL_SCORE + (if (homeIn) 1 else 0) + channelBonus(channel),
            kind = GameAiringKind.TEAM_CHANNEL
        )
    }

    /** A team's own channel: below one named after the game. */
    private const val TEAM_CHANNEL_SCORE = 100

    /**
     * RCTV (owner, 22 Dec: "the event selected must always be the event delivered"): a team channel's
     * program on now that's plainly not this game: a show about a game, another sport's program, or
     * another matchup that names neither team. A program naming a team, or saying nothing (the
     * channel's own name, "Off air"), doesn't rule it out.
     */
    private fun showsSomethingElse(program: EpgProgram, home: List<String>, away: List<String>, event: SportsEvent): Boolean {
        val text = canonical(normalize(listOfNotNull(program.title, program.subtitle).joinToString(" ")))
        if (text.isBlank()) return false
        if (NOT_THE_GAME.any { has(text, it) } || NOT_THE_GAME_SHOWS.any { has(text, it) }) return true
        if (teamIn(text, home) > 0 || teamIn(text, away) > 0) return false
        val own = sportWords(event)
        val anotherSport = own.none { has(text, it) } &&
            OTHER_SPORT_WORDS.any { word -> word !in own && has(text, word) }
        // "at" alone is too common ("Live at 8"): with a sport's word only.
        val anySport = own.any { has(text, it) } || OTHER_SPORT_WORDS.any { has(text, it) }
        val anotherMatchup = listOf("vs", "v", "@", "contra").any { has(text, it) } || (anySport && has(text, "at"))
        return anotherSport || anotherMatchup
    }

    /** Words that name a sport in a program's title (any sport). */
    private val OTHER_SPORT_WORDS = listOf(
        "football", "nfl", "basketball", "nba", "wnba", "baseball", "mlb", "hockey", "nhl", "soccer",
        "futbol", "mls", "tennis", "golf", "ufc", "mma", "boxing", "boxeo", "nascar", "racing", "beisbol",
        "baloncesto", "basquetbol"
    )

    /**
     * How surely a guide program (now or later) is [event] itself, 0 when it isn't: the game's teams
     * in it, at the game's time (not another game between the same teams, nor a show about it).
     */
    fun scoreFor(program: EpgProgram, event: SportsEvent): Int {
        val home = teamNames(event.homeTeamName, event.homeTeamAliases)
        val away = teamNames(event.awayTeamName, event.awayTeamAliases)
        if (home.isEmpty() || away.isEmpty()) return 0
        val gameStart = event.startTimeMs ?: return 0
        if (event.isGolf()) {
            // A tournament: any of its days.
            val lastDay = (event.endTimeMs ?: (gameStart + 3 * 24 * 60 * 60 * 1000L)) + 24 * 60 * 60 * 1000L
            if (program.endMs <= gameStart || program.startMs >= lastDay) return 0
            val score = scoreOf(program, home, away, sportWords(event), null)
            return if (score >= MIN_SCORE) score else 0
        }
        if (event.isBananaBall() || event.startTimeTba()) {
            // Its schedule's time is often "TBA": the game's day is what counts.
            if (abs(program.startMs - gameStart) > BANANA_BALL_DAY_MS) return 0
            val score = scoreOf(program, home, away, sportWords(event), null)
            return if (score >= MIN_SCORE) score else 0
        }
        if (program.endMs <= gameStart || program.startMs >= gameStart + LIVE_WINDOW_MS) return 0
        val score = scoreOf(program, home, away, sportWords(event), gameStart, isUsMajorLeague(event))
        return if (score >= MIN_SCORE) score else 0
    }

    private fun scoreOf(
        program: EpgProgram,
        home: List<String>,
        away: List<String>,
        sportWords: List<String>,
        gameStart: Long?,
        /** RCTV (owner): one of his leagues' games (the NFL, the NCAA's...): shows about it ("Gameday", betting) aren't it. */
        usOrder: Boolean = false
    ): Int {
        val heading = canonical(normalize(listOfNotNull(program.title, program.subtitle).joinToString(" ")))
        if (NOT_THE_GAME.any { has(heading, it) }) return 0
        if (usOrder && NOT_THE_GAME_SHOWS.any { has(heading, it) }) return 0
        val description = canonical(normalize(program.description.orEmpty().take(400)))
        val homeInHeading = teamIn(heading, home)
        val awayInHeading = teamIn(heading, away)
        val homeAnywhere = maxOf(homeInHeading, teamIn(description, home))
        val awayAnywhere = maxOf(awayInHeading, teamIn(description, away))

        val sportInHeading = sportWords.any { has(heading, it) }

        var score = when {
            homeInHeading > 0 && awayInHeading > 0 -> 100
            (homeInHeading > 0 && awayAnywhere > 0) || (awayInHeading > 0 && homeAnywhere > 0) -> 80
            // "NBA Basketball", the teams in its description: the game. "SportsCenter" with the
            // teams in its description: a show about it.
            homeAnywhere > 0 && awayAnywhere > 0 ->
                if (sportInHeading && NOT_THE_GAME.none { has(description, it) }) 60 else return 0
            homeInHeading > 0 || awayInHeading > 0 -> 15 + 15 * maxOf(homeInHeading, awayInHeading)
            else -> return 0
        }
        val bothTeams = homeAnywhere > 0 && awayAnywhere > 0
        // One team only: it must look like the game itself (game-length, live, at the game's time).
        if (!bothTeams && program.endMs - program.startMs < GAME_LENGTH_MS) return 0
        if (program.isLive) score += 20
        if (gameStart != null && abs(program.startMs - gameStart) <= SAME_START_MS) score += 15
        val everything = "$heading $description ${normalize(program.categories.joinToString(" "))}"
        if (sportWords.any { has(everything, it) }) score += 10
        return score
    }

    /**
     * A channel whose name is the PPV show (both fighters, or the show and its promotion), on the
     * show's day: it's showing it (its program now, else the show itself).
     */
    private fun ppvChannelAiring(
        channel: LiveTvChannel,
        programs: List<EpgProgram>?,
        home: List<String>,
        away: List<String>,
        event: SportsEvent,
        now: Long
    ): GameAiring? {
        val name = canonical(normalize(channel.name))
        if (teamIn(name, home) == 0 || teamIn(name, away) == 0) return null
        // A replay or a show about it ("NBA | Replay"), not the game.
        val group = normalize(channel.groupTitle.orEmpty())
        if (NOT_THE_GAME.any { has(name, it) || has(group, it) }) return null
        val start = event.startTimeMs ?: return null
        if (abs(now - start) > BANANA_BALL_DAY_MS) return null
        val program = programs?.firstOrNull { it.isAiringAt(now) } ?: EpgProgram(
            channelId = channel.epgChannelId ?: channel.id,
            title = com.nuvio.tv.domain.model.GameTitle.of(event),
            startMs = now,
            endMs = now + LIVE_WINDOW_MS,
            isLive = true
        )
        return GameAiring(channel, program, PPV_CHANNEL_SCORE + channelBonus(channel), kind = GameAiringKind.GAME_CHANNEL)
    }

    /** A channel named after the show: as sure as a program with both teams in its title. */
    private const val PPV_CHANNEL_SCORE = 110

    /** Between copies of a channel: the HD one first, the backups last. */
    private fun channelBonus(channel: LiveTvChannel): Int {
        val name = normalize(channel.name)
        return when {
            has(name, "backup") || has(name, "sd") -> -3
            has(name, "fhd") || has(name, "uhd") || has(name, "4k") -> 2
            has(name, "hd") -> 1
            else -> 0
        }
    }
}

/**
 * Plays a live game: finds the channel showing it in the Live TV guide (the guide loads first
 * when it isn't yet) and gives it ready to play, like the Guide's own channels.
 */
@HiltViewModel
class SportsWatchViewModel @Inject constructor(
    private val guideLoader: LiveTvGuideLoader,
    private val liveTvDataStore: LiveTvDataStore,
    private val bananaBallLive: BananaBallLive,
    private val espnClient: com.nuvio.tv.data.remote.espn.EspnSportsClient,
    private val playerSession: com.nuvio.tv.data.livetv.LiveTvPlayerSession
) : ViewModel() {

    /** A Banana Ball game no channel is showing: its live stream on YouTube, ready to play; else null. */
    suspend fun youTubeStreamFor(event: SportsEvent): String? = bananaBallLive.youTubeStreamFor(event)

    /**
     * RCTV Cloud DVR (owner): a game still being recorded, from its start, on the channel it's recorded
     * from in the live TV player (back and forward through it, forward to live); null: not there.
     */
    suspend fun dvrLiveRoute(
        recording: com.nuvio.tv.data.dvr.DvrRecording,
        fromMs: Long?,
        playUrl: suspend (com.nuvio.tv.data.dvr.DvrRecording) -> String?
    ): String? {
        // RCTV (owner, 17 Dec): the recording itself at once, never the channel live first.
        val route = com.nuvio.tv.ui.screens.player.dvrOpenRoute(recording, guideLoader.guide.value, fromMs, playUrl) ?: return null
        // The player's Networks row has the Guide's channels (it was empty when a game came first).
        guideLoader.guide.value?.takeIf { !it.isPreview && it.channels.isNotEmpty() }?.let { guide ->
            if (playerSession.guide.value.channels.isEmpty()) {
                playerSession.publish(
                    com.nuvio.tv.data.livetv.LiveTvPlayerSession.Guide(
                        channels = guide.channels,
                        epgByChannel = guide.epgByChannel,
                        customChannelIds = liveTvDataStore.customChannelIds.value
                    )
                )
            }
        }
        return route
    }

    /** The channel showing [event] now, ready to play; null when no channel is showing it. */
    suspend fun liveChannelFor(event: SportsEvent, spanish: Boolean = false): LiveTvChannel? {
        lastListReadAgain = null
        channelOnGuide(event, spanish)?.let { return it }
        // RCTV (owner: Julio watched TV all day and no game opened; on a TV just set up they do):
        // the provider names its event channels for each day's games, and a TV that always has
        // something playing (or up in Now Playing) never reads its channel list again, so today's
        // games weren't in it. Not found on a list read over an hour ago: what plays behind stops
        // (the game takes its place; never two connections), the list is read again now (the
        // game's teams showing; Back stops it) and the game looked for on it. Not inside the player.
        if (spanish) return null
        val sources = runCatching { liveTvDataStore.sources.first() }.getOrDefault(emptyList()).filter { it.enabled }
        if (sources.isEmpty()) return null
        val guide = guideLoader.guide.value
        if (guide == null || guide.isPreview) return null
        val startedAt = System.currentTimeMillis()
        // Its list is recent, or was just read (a read already under way, say): nothing more to find.
        if (!guideLoader.isOld(sources) || startedAt - guideLoader.channelsReadAt.value < LIST_JUST_READ_MS) return null
        val reading = withContext(Dispatchers.Main) {
            com.nuvio.tv.core.playback.PlaybackSession.stopMinimized()
            // The full player open (a game chosen inside it): its list isn't read under its picture.
            !com.nuvio.tv.core.playback.PlaybackSession.hasPlayer && guideLoader.refreshNow(sources, onlyIfOld = true)
        }
        if (!reading) return null
        lastListReadAgain = event.id
        withTimeoutOrNull(LIST_READ_WAIT_MS) { guideLoader.channelsReadAt.first { it >= startedAt } } ?: return null
        return channelOnGuide(event, spanish)
    }

    /** RCTV (Julio's games): the game whose search read the channel list again (for its note). */
    @Volatile private var lastListReadAgain: String? = null

    /** The channel showing [event] on the guide as loaded (its programs waited for while they load). */
    private suspend fun channelOnGuide(event: SportsEvent, spanish: Boolean): LiveTvChannel? {
        val sources = runCatching { liveTvDataStore.sources.first() }.getOrDefault(emptyList()).filter { it.enabled }
        if (sources.isEmpty()) return null
        // RCTV (owner): an old guide isn't read again as a game opens (its channel is about to
        // play): it's read again once nothing plays.
        guideLoader.ensureLoaded(sources)
        val now = System.currentTimeMillis()
        // On the guide as it is.
        val first = guideLoader.guide.value
        var airings = first?.let { guide -> com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("game-channels") { allAirings(guide, event, now, spanish) } }.orEmpty()
        var airing = airings.firstOrNull()
        // RCTV (owner's rule): the provider's guide doesn't name the game: the channel of the network
        // showing it (ESPN, TNT, FOX...), as ESPN says. RCTV (owner: a game took long to open): that
        // right away, on the guide as it is; the guide's programs still loading (or being read
        // again) are waited for only when no channel of that network is there either.
        var networks: List<String>? = null
        suspend fun networkChannel(guide: LiveGuideSnapshot?): LiveTvChannel? {
            if (guide == null || guide.isPreview || guide.channels.isEmpty()) return null
            val names = networks ?: networksOf(event).also {
                networks = it
                lastNetworks = event.id to it
            }
            if (names.isEmpty()) return null
            return withContext(Dispatchers.Default) { SportsGameChannels.byNetwork(guide.allChannels, names, spanish, event) }
        }
        var byNetwork = if (airing == null) networkChannel(first) else null
        if (airing == null && byNetwork == null) {
            // RCTV (owner: Julio's new TV, its guide's programs still coming the first time): the
            // game's teams show meanwhile (Back stops it), so their first load is waited for longer.
            val firstLoad = first == null || first.isLoading || (first.isEpgLoading && first.epgByChannel.isEmpty())
            val waitUntil = System.currentTimeMillis() + if (firstLoad) GUIDE_FIRST_LOAD_WAIT_MS else GUIDE_WAIT_MS
            var lookedThrough = first
            // RCTV (any account): a channel list still coming is looked through as soon as its
            // channels are in (one named after the game, or its network's, needs no programs).
            if (first == null || first.isLoading) {
                val withChannels = withTimeoutOrNull(GUIDE_FIRST_LOAD_WAIT_MS) {
                    guideLoader.guide.first { guide -> guide != null && !guide.isLoading }
                }
                if (withChannels != null && withChannels !== first) {
                    lookedThrough = withChannels
                    airings = com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("game-channels") { allAirings(withChannels, event, System.currentTimeMillis(), spanish) }
                    airing = airings.firstOrNull()
                    if (airing == null) byNetwork = networkChannel(withChannels)
                }
            }
            if (airing == null && byNetwork == null) {
                val left = waitUntil - System.currentTimeMillis()
                val loaded = (if (left > 0L) withTimeoutOrNull(left) {
                    guideLoader.guide.first { guide -> guide != null && !guide.isLoading && !guide.isEpgLoading }
                } else null) ?: guideLoader.guide.value
                // The same guide already looked through: nothing new to find on it.
                if (loaded != null && loaded !== lookedThrough) {
                    airings = com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("game-channels") { allAirings(loaded, event, System.currentTimeMillis(), spanish) }
                    airing = airings.firstOrNull()
                    if (airing == null) byNetwork = networkChannel(loaded)
                }
            }
        }
        // RCTV (owner's order): also when only a team channel, a channel named after the game or
        // another country's has it: a US national or local channel of that network comes first.
        val usOrder = !spanish && SportsGameChannels.isUsMajorLeague(event)
        val found = airing
        if (found != null && usOrder && found.tier >= SportsGameChannels.TIER_TEAM_CHANNEL) {
            byNetwork = networkChannel(guideLoader.guide.value)
        }
        val network = byNetwork
        val channel = when {
            found == null -> network
            network == null || !usOrder || !SportsGameChannels.isUsEnglishChannel(network) -> found.channel
            // Only another country's channel has it: the US network's channel.
            found.tier >= SportsGameChannels.TIER_OTHER_COUNTRY -> network
            // A team's channel surely shows it; an ABC/CBS/FOX/NBC main channel may show another
            // region's game (Sunday afternoons): the network's channel only when it's a cable
            // network's or a local station.
            SportsGameChannels.isLocalStation(network) || !SportsGameChannels.isOverTheAirMain(network) -> network
            else -> found.channel
        } ?: return null
        // RCTV (owner: "ABC Miami doesn't connect"): every channel showing the game, in his order
        // after the one chosen (the network's stations in both teams' cities, the teams' channels,
        // the provider's channels named after the game): the player turns to the next when one
        // can't play. The one that played well after the first failed opens first next time.
        val gameKey = "${event.id}|${if (spanish) "es" else "en"}"
        val gameChannels = try {
            val guideNow = guideLoader.guide.value?.takeIf { !it.isPreview }
            val names = networks.orEmpty()
            val byNetworks = if (guideNow != null && names.isNotEmpty()) {
                withContext(Dispatchers.Default) { SportsGameChannels.byNetworkAll(guideNow.allChannels, names, spanish, event) }
            } else {
                emptyList()
            }
            val ranked = (airings.map { it.channel to it.tier } +
                byNetworks.map { it to SportsGameChannels.networkTier(it, event, spanish) })
                .sortedBy { it.second }
                .map { it.first }
            com.nuvio.tv.ui.screens.player.LiveGameChannels.withWorkedFirst(
                gameKey,
                (listOf(channel) + ranked)
                    .distinctBy { com.nuvio.tv.ui.screens.player.LiveGameChannels.keyOf(it) }
                    .take(MAX_GAME_CHANNELS)
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            listOf(channel)
        }
        val opening = gameChannels.first()
        val openingUrl = guideLoader.resolvePlaybackUrl(opening, sources)
        com.nuvio.tv.ui.screens.player.LiveGameChannels.set(
            gameKey,
            listOf(opening.copy(streamUrl = openingUrl)) + gameChannels.drop(1)
        )
        // RCTV (owner): the player's Networks row has the Guide's channels even when Live TV wasn't
        // opened first (it was empty from a game).
        guideLoader.guide.value?.takeIf { !it.isPreview && it.channels.isNotEmpty() }?.let { guide ->
            if (playerSession.guide.value.channels.isEmpty()) {
                playerSession.publish(
                    com.nuvio.tv.data.livetv.LiveTvPlayerSession.Guide(
                        channels = guide.channels,
                        epgByChannel = guide.epgByChannel,
                        customChannelIds = liveTvDataStore.customChannelIds.value
                    )
                )
            }
        }
        return opening.copy(streamUrl = openingUrl)
    }

    /** RCTV (Julio's games): the networks ESPN named for the last game looked for (for its note). */
    @Volatile private var lastNetworks: Pair<String, List<String>>? = null

    /**
     * RCTV (owner: on Julio's TV a game "says it's finding the game and does nothing"): no channel
     * showed [event]: noted in Sentry with the guide as it was then (counts and yes/no only, never
     * an address), so why shows without the TV in hand.
     */
    fun noteNotFound(event: SportsEvent, waitedMs: Long) {
        val guide = guideLoader.guide.value
        val networks = lastNetworks?.takeIf { it.first == event.id }?.second
        val listReadAgain = lastListReadAgain
        val listReadAt = guideLoader.channelsReadAt.value
        viewModelScope.launch(Dispatchers.Default) {
            runCatching {
                val now = System.currentTimeMillis()
                val programs = guide?.epgByChannel.orEmpty()
                val withProgramNow = programs.values.count { list -> list.any { it.startMs <= now && it.endMs > now } }
                val details = linkedMapOf(
                    "waited_s" to (waitedMs / 1000).toString(),
                    "guide" to when {
                        guide == null -> "none"
                        guide.isPreview -> "sample"
                        guide.isLoading -> "loading"
                        else -> "loaded"
                    },
                    "programs_loading" to (guide?.isEpgLoading == true).toString(),
                    "channels" to (guide?.channels?.size ?: 0).toString(),
                    "league_and_event_channels" to (guide?.hiddenChannels?.count { it.versionOf == null } ?: 0).toString(),
                    "channels_with_programs" to programs.size.toString(),
                    "channels_with_a_program_now" to withProgramNow.toString(),
                    "guide_age_min" to (guide?.loadedAtMs?.takeIf { it > 0L }?.let { ((now - it) / 60_000L).toString() } ?: "unknown"),
                    "owner_list" to (guide?.curated == true).toString(),
                    "networks" to (networks?.joinToString(", ")?.ifBlank { null } ?: "none"),
                    "playing_behind" to com.nuvio.tv.core.playback.PlaybackSession.isMinimized.toString(),
                    "list_read_again" to (listReadAgain == event.id).toString(),
                    "list_read_min_ago" to (listReadAt.takeIf { it > 0L }?.let { ((now - it) / 60_000L).toString() } ?: "not this session"),
                    "league_id" to event.leagueId.orEmpty()
                )
                com.nuvio.tv.core.diagnostics.GameLookupNotes.notFound(event, details)
            }
        }
    }

    /** The networks ESPN says show [event] ("ABC", "FS1"); empty when it can't say. */
    private suspend fun networksOf(event: SportsEvent): List<String> = withContext(Dispatchers.IO) {
        try {
            espnClient.fetchBroadcasts(event.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emptyList()
        }
    }

    /** Every channel showing [event] on [guide], in his order (the best first). */
    private suspend fun allAirings(guide: LiveGuideSnapshot, event: SportsEvent, now: Long, spanish: Boolean = false): List<GameAiring> {
        if (guide.isPreview || guide.channels.isEmpty()) return emptyList()
        return withContext(Dispatchers.Default) {
            // The first is the one opened (the US's when it has the game); the rest are what the
            // player turns to, another country's last.
            SportsGameChannels.find(guide.allChannels, guide.epgByChannel, event, now, spanish, otherCountriesLast = true)
        }
    }

    private companion object {
        const val GUIDE_WAIT_MS = 12_000L
        /** RCTV: the guide's programs coming in for the first time (a new TV) are waited for this long. */
        const val GUIDE_FIRST_LOAD_WAIT_MS = 45_000L
        /** RCTV: a game not found: its channel list read again unless it was read this recently. */
        const val LIST_JUST_READ_MS = 10L * 60 * 1000
        /** RCTV: how long the channel list read again for a game is waited for. */
        const val LIST_READ_WAIT_MS = 30_000L
        /** A game's channels the player may turn to (the first one opened; another country's last). */
        const val MAX_GAME_CHANNELS = 10
    }
}

/**
 * What choosing a game does on the Sports pages: a live game plays right away on the channel
 * showing it (the Guide's player, like any channel); an upcoming or finished game opens its page.
 * A live game no channel is showing opens its page too, saying so.
 */
@Composable
fun rememberSportsGameOpener(
    onOpenGamePage: (SportsEvent) -> Unit,
    onPlayChannel: (LiveTvChannel) -> Unit,
    /** A stream to play as live (a Banana Ball game streaming on YouTube): its URL and the game. */
    onPlayStream: ((url: String, event: SportsEvent) -> Unit)? = null,
    /**
     * RCTV (owner): the game's two teams show at once, full screen, while its channel is found
     * ([com.nuvio.tv.ui.screens.player.GameOpening]); false inside the player (it has its picture).
     */
    showTeams: Boolean = true,
    /**
     * RCTV Cloud DVR (owner): opens a route (a recording's player). Given, a live game being
     * recorded asks "Watch Live" or "Start from beginning" first; null (inside the player): live.
     */
    onOpenRoute: ((String) -> Unit)? = null,
    viewModel: SportsWatchViewModel = hiltViewModel()
): (SportsEvent) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val openPage by rememberUpdatedState(onOpenGamePage)
    val play by rememberUpdatedState(onPlayChannel)
    val playStream by rememberUpdatedState(onPlayStream)
    val busy = remember { booleanArrayOf(false) }
    val openLive: (SportsEvent) -> Unit = remember(viewModel, scope, context, showTeams) {
        { event: SportsEvent ->
            val now = System.currentTimeMillis()
            // Its time not set but its day: played if a channel has it on, else its page.
            val maybeOn = !event.isLiveAt(now) && event.mayBeOnNow(now)
            if (!event.isLiveAt(now) && !maybeOn) {
                openPage(event)
            } else if (!busy[0]) {
                busy[0] = true
                val teams = com.nuvio.tv.ui.screens.player.GameMatchupArt.of(event)
                var lookup: kotlinx.coroutines.Job? = null
                if (showTeams) com.nuvio.tv.ui.screens.player.GameOpening.show(teams) { lookup?.cancel() }
                lookup = scope.launch {
                    // Found: the player takes the teams over (it hides them as it shows its own).
                    var handedOff = false
                    try {
                        // Looking takes a moment when the guide is still loading: say so.
                        val notice = launch {
                            delay(700)
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.sports_finding_game_channel, Toast.LENGTH_SHORT).show()
                        }
                        val startedAt = android.os.SystemClock.elapsedRealtime()
                        var lookupFailed = false
                        // RCTV: never forever (Back stops it sooner).
                        val channel = try {
                            withTimeoutOrNull(LOOKUP_MAX_MS) { viewModel.liveChannelFor(event) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            // RCTV: told in Sentry (Julio's games), never the stream's address.
                            lookupFailed = true
                            com.nuvio.tv.core.diagnostics.GameLookupNotes.failed(event, error)
                            null
                        } finally {
                            notice.cancel()
                            busy[0] = false
                        }
                        // Left the page meanwhile: nothing to open.
                        if (!isActive) return@launch
                        // Not on a channel: Banana Ball streams its games on YouTube.
                        val streamPlayer = playStream
                        val youTubeStream = if (channel == null && streamPlayer != null && event.isBananaBall() && !maybeOn) {
                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.sports_finding_game_youtube, Toast.LENGTH_SHORT).show()
                            busy[0] = true
                            try {
                                viewModel.youTubeStreamFor(event)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                null
                            } finally {
                                busy[0] = false
                            }
                        } else {
                            null
                        }
                        if (!isActive) return@launch
                        if (channel != null) {
                            // RCTV: the player loads with the two teams, not the channel's logo.
                            com.nuvio.tv.ui.screens.player.LiveGameMatchup.set(teams)
                            if (showTeams) com.nuvio.tv.ui.screens.player.GameOpening.handedOff(teams)
                            handedOff = true
                            play(channel)
                        } else if (youTubeStream != null && streamPlayer != null) {
                            com.nuvio.tv.ui.screens.player.LiveGameMatchup.set(teams)
                            if (showTeams) com.nuvio.tv.ui.screens.player.GameOpening.handedOff(teams)
                            handedOff = true
                            streamPlayer(youTubeStream, event)
                        } else {
                            if (showTeams) com.nuvio.tv.ui.screens.player.GameOpening.hide(teams)
                            // RCTV (Julio's games): why it wasn't found, in Sentry (the guide's state, never an address).
                            if (!lookupFailed) viewModel.noteNotFound(event, android.os.SystemClock.elapsedRealtime() - startedAt)
                            // Only a game surely on now says it isn't on the channels.
                            if (!maybeOn) com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.sports_game_not_on_channels, Toast.LENGTH_LONG).show()
                            openPage(event)
                        }
                    } finally {
                        busy[0] = false
                        // Stopped (Back, the page left) or not found: the teams go; found, the player has them.
                        if (showTeams && !handedOff) com.nuvio.tv.ui.screens.player.GameOpening.hide(teams)
                    }
                }
                // RCTV: stopped before it began (the page already gone): the teams never stay up.
                if (showTeams) {
                    lookup?.invokeOnCompletion { com.nuvio.tv.ui.screens.player.GameOpening.hideIfStillLooking(teams) }
                }
            }
        }
    }

    // RCTV Cloud DVR (owner: "si se está grabando el juego… con todas las opciones"): a live game
    // being recorded (from any screen, any profile) asks "Watch Live" or "Start from beginning".
    val openRoute by rememberUpdatedState(onOpenRoute)
    val dvr = com.nuvio.tv.ui.components.rememberCloudDvr()
    val dvrChoice = remember { androidx.compose.runtime.mutableStateOf<Pair<SportsEvent, com.nuvio.tv.data.dvr.DvrRecording>?>(null) }
    // RCTV (owner: "Resume from last watch"): from where this profile left it ([resumeMs]), or from its start.
    fun playRecording(recording: com.nuvio.tv.data.dvr.DvrRecording, resumeMs: Long?) {
        // Still being recorded: its channel in the live TV player.
        scope.launch {
            // RCTV (owner, 22 Dec): always the live TV player, never the movies' (asked twice).
            val fromMs = resumeMs?.let { recording.recordedFromMs + it }
            val liveRoute = viewModel.dvrLiveRoute(recording, fromMs) { dvr.playUrl(it) }
                ?: viewModel.dvrLiveRoute(recording, fromMs) { dvr.playUrl(it) }
            val opener = openRoute
            if (liveRoute != null && opener != null) {
                opener(liveRoute)
            } else {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, R.string.dvr_play_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    dvrChoice.value?.let { (event, recording) ->
        // RCTV (owner: "Resume from last watch"): Watch Live, Resume from last watch (this profile
        // watched it), Start from beginning.
        val resumeMs = remember(recording.id) { dvr.resumeMs(recording) }
        // RCTV Key Plays (owner, 23 Dec 2026): "Catch up to live through key plays" (from where this
        // profile left it: "Catch up with Key Plays"), once its key plays are known.
        val keyPlays = com.nuvio.tv.ui.components.rememberDvrKeyPlays(recording)
        val keyPlaysAt = remember(recording.id, keyPlays, resumeMs) {
            com.nuvio.tv.ui.screens.player.keyPlaysBeginAt(recording, keyPlays, live = true, resumeMs = resumeMs)
        }
        val isGame = com.nuvio.tv.ui.screens.livetv.RecordedGameInfo.isGame(recording)
        val options = if (isGame) {
            com.nuvio.tv.data.dvr.DvrResume.gameOptions(live = true, resume = resumeMs != null, keyPlays = keyPlaysAt != null)
        } else {
            com.nuvio.tv.data.dvr.DvrResume.options(live = true, resume = resumeMs != null, startOver = true)
        }
        val onChoose: (com.nuvio.tv.data.dvr.BeginOption) -> Unit = { option ->
            dvrChoice.value = null
            when (option) {
                com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE -> openLive(event)
                com.nuvio.tv.data.dvr.BeginOption.RESUME -> playRecording(recording, resumeMs)
                com.nuvio.tv.data.dvr.BeginOption.KEY_PLAYS -> {
                    keyPlaysAt?.let { com.nuvio.tv.ui.screens.player.LiveKeyPlaysHandoff.request(recording.id, it) }
                    playRecording(recording, null)
                }
                com.nuvio.tv.data.dvr.BeginOption.START_OVER -> playRecording(recording, null)
            }
        }
        if (isGame) {
            // RCTV Key Plays (owner, 23 Dec 2026): the app's side panel with the game's card on top.
            val game = remember(recording.id, event.id, keyPlays) {
                com.nuvio.tv.ui.screens.livetv.RecordedGameInfo.of(recording, event, keyPlays)
            }
            com.nuvio.tv.ui.screens.livetv.RecordedGameChoicePanel(
                game = game,
                options = options,
                live = true,
                onChoose = onChoose,
                onDismiss = { dvrChoice.value = null }
            )
        } else {
            // RCTV (owner, 22 Dec 2026: "igual que el live guide"): in the Guide's panel on the right.
            val recordingNow = androidx.compose.ui.res.stringResource(R.string.library_dvr_recording_now)
            val program = remember(recording.id, event.id) {
                com.nuvio.tv.ui.screens.library.dvrProgramOf(recording).copy(
                    title = com.nuvio.tv.domain.model.GameTitle.of(event),
                    description = recordingNow
                )
            }
            com.nuvio.tv.ui.screens.livetv.ShowChoicePanel(
                channelName = recording.channelName,
                channelLogo = recording.channelLogo,
                program = program,
                options = options,
                onChoose = onChoose,
                onDismiss = { dvrChoice.value = null }
            )
        }
    }
    return remember(openLive, dvr) {
        { event: SportsEvent ->
            val now = System.currentTimeMillis()
            val recording = if (openRoute != null && (event.isLiveAt(now) || event.mayBeOnNow(now))) {
                dvr.playableRecordingForGame(event)?.takeIf { it.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING }
            } else {
                null
            }
            if (recording != null) dvrChoice.value = event to recording else openLive(event)
        }
    }
}

/** RCTV: the longest a game's channel is looked for (its list read again included) before its page opens instead. */
private const val LOOKUP_MAX_MS = 90_000L
