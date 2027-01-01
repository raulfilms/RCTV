package com.nuvio.tv.data.dvr

import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * RCTV Cloud DVR (owner: "que todo esté linkeado… si se está grabando el juego, salga en todos
 * lados"): which recording a game or a Guide program is, wherever it shows (the Guide, a channel's
 * page, Sports, a team, a league, Home, the Library), whichever screen it was added from.
 *
 * A game is its recording when it's the same Library id, the same ESPN game, or (a game added from
 * the Guide that ESPN didn't know) its teams at its time. A Guide program is a recording when it's
 * the same Guide id, the same channel at the same time, or (a game) the same teams at the game's time
 * on any channel showing it.
 */
object DvrLinks {

    /** How surely a Guide program is a game (0: it isn't): the app's own game finder. */
    fun interface GameScore {
        fun of(program: EpgProgram, game: SportsEvent): Int
    }

    /** The same airing, give or take (a Guide that starts it a few minutes off). */
    private const val SAME_AIRING_MS = 10L * 60 * 1000
    private const val GUIDE_PREFIX = "guide:"

    /** Words that aren't a team's own name ("Manchester United": "united" isn't Manchester's). */
    private val NOT_A_NICKNAME = setOf(
        "united", "city", "club", "town", "county", "athletic", "athletico", "rovers", "wanderers", "albion",
        "fc", "sc", "cf", "afc", "team", "state", "university", "college", "real", "sporting", "inter"
    )

    // ------------------------------------------------------------------ a game

    /** [game]'s recording among [recordings] (the first that's it, in their order), or null. */
    fun forGame(recordings: List<DvrRecording>, game: SportsEvent, score: GameScore): DvrRecording? {
        recordings.firstOrNull { it.eventKey == game.id }?.let { return it }
        val espn = DvrRules.espnParts(game.id)
        if (espn != null) {
            recordings.firstOrNull { rec ->
                rec.espnEventId == espn.second && (rec.espnLeague == null || rec.espnLeague == espn.first)
            }?.let { return it }
            recordings.firstOrNull { rec -> DvrRules.espnParts(rec.eventKey) == espn }?.let { return it }
        }
        // A game added from the Guide that ESPN didn't know: its teams in its title, at its time.
        return recordings.firstOrNull { rec ->
            rec.kind == DvrRules.KIND_SPORTS && rec.espnEventId == null && DvrRules.espnParts(rec.eventKey) == null &&
                score.of(programOf(rec), game) > 0
        }
    }

    // ------------------------------------------------------------------ a Guide program

    /** The Guide program's recording among [recordings] (its own first), or null. */
    fun forProgram(
        recordings: List<DvrRecording>,
        channel: LiveTvChannel,
        program: EpgProgram,
        score: GameScore
    ): DvrRecording? {
        val channelIds = listOfNotNull(channel.id, channel.versionOf).filter { it.isNotBlank() }.distinct()
        // Its own: "guide:<channel>:<start>".
        recordings.firstOrNull { rec -> channelIds.any { rec.eventKey == "$GUIDE_PREFIX$it:${program.startMs}" } }?.let { return it }
        // The same channel at the same time.
        recordings.firstOrNull { rec ->
            sameChannel(rec, channel, channelIds) && sameTime(rec, program)
        }?.let { return it }
        // A game: its teams in the program, at the game's time (any channel showing it).
        return recordings.firstOrNull { rec ->
            val game = gameOf(rec) ?: return@firstOrNull false
            overlap(program.startMs, program.endMs, rec.startMs, endOf(rec)) > 0 && score.of(program, game) > 0
        }
    }

    /** It was asked for from this channel (its Guide id), its guide, or a name it goes by. */
    fun sameChannel(rec: DvrRecording, channel: LiveTvChannel, channelIds: List<String> = listOfNotNull(channel.id, channel.versionOf)): Boolean =
        sameChannel(rec, channel, channelIds, lazy(LazyThreadSafetyMode.NONE) { namesOf(rec).toSet() })

    /** [names]: [rec]'s own names ([namesOf]), worked out once for the many channels asked about. */
    private fun sameChannel(rec: DvrRecording, channel: LiveTvChannel, channelIds: List<String>, names: Lazy<Set<String>>): Boolean {
        val guideChannel = guideChannelIdOf(rec.eventKey)
        if (guideChannel != null && guideChannel in channelIds) return true
        val epg = channel.epgChannelId?.takeIf { it.isNotBlank() }
        if (epg != null && rec.epgChannelId == epg) return true
        if (names.value.isEmpty()) return false
        val name = DvrRules.plain(channel.name)
        return name.isNotEmpty() && name in names.value
    }

    /**
     * The Guide's channel [rec] is recorded from (the Guide's own first, then the Sports channels kept
     * out of it: a team's, a game's): its Guide id, its guide, or a name it goes by (the recorder's too).
     */
    fun channelOf(rec: DvrRecording, guideChannels: List<LiveTvChannel>, allChannels: List<LiveTvChannel>): LiveTvChannel? {
        guideChannelIdOf(rec.eventKey)?.let { id -> allChannels.firstOrNull { it.id == id }?.let { return it } }
        val names = lazy(LazyThreadSafetyMode.NONE) { namesOf(rec).toSet() }
        guideChannels.firstOrNull { sameChannel(rec, it, listOfNotNull(it.id, it.versionOf), names) }?.let { return it }
        return allChannels.firstOrNull { it.versionOf == null && sameChannel(rec, it, listOf(it.id), names) }
    }

    /** The same airing: starting within minutes, or most of both of them together. */
    fun sameTime(rec: DvrRecording, program: EpgProgram): Boolean {
        if (abs(rec.startMs - program.startMs) <= SAME_AIRING_MS) return true
        val together = overlap(program.startMs, program.endMs, rec.startMs, endOf(rec))
        val programLength = (program.endMs - program.startMs).coerceAtLeast(1L)
        val recordingLength = (endOf(rec) - rec.startMs).coerceAtLeast(1L)
        return together * 2 >= programLength && together * 2 >= recordingLength
    }

    // ------------------------------------------------------------------ adding: no second recording

    /**
     * An event being added that's already recorded (or set to record) for the account, from another
     * screen or profile: [info] asks for that recording instead of a second one of the same thing.
     */
    fun sameEvent(recordings: List<DvrRecording>, info: DvrEventInfo, score: GameScore): DvrRecording? {
        val live = recordings.filter { it.status != DvrStatus.FAILED }
        live.firstOrNull { it.eventKey == info.eventKey }?.let { return it }
        if (info.kind == DvrRules.KIND_SPORTS) {
            val espnId = info.espnEventId?.takeIf { it.isNotBlank() }
            if (espnId != null) {
                live.firstOrNull { rec ->
                    (rec.espnEventId == espnId && (rec.espnLeague == null || info.espnLeague.isNullOrBlank() || rec.espnLeague == info.espnLeague)) ||
                        DvrRules.espnParts(rec.eventKey)?.second == espnId
                }?.let { return it }
            }
            val asGame = gameOf(info)
            if (asGame != null) {
                live.firstOrNull { rec ->
                    rec.kind == DvrRules.KIND_SPORTS && score.of(programOf(rec), asGame) > 0
                }?.let { return it }
            }
        }
        // The same channel at the same time (a game: only another game).
        val channel = infoChannel(info)
        val program = infoProgram(info)
        return live.firstOrNull { rec ->
            (rec.kind == DvrRules.KIND_SPORTS) == (info.kind == DvrRules.KIND_SPORTS) &&
                sameChannel(rec, channel) && sameTime(rec, program)
        }
    }

    // ------------------------------------------------------------------ helpers

    /** "guide:<channel id>:<start>" → the channel id. */
    fun guideChannelIdOf(eventKey: String): String? =
        eventKey.takeIf { it.startsWith(GUIDE_PREFIX) }?.removePrefix(GUIDE_PREFIX)?.substringBeforeLast(':')?.takeIf { it.isNotBlank() }

    /** When it ends (or really ended: a game that ran long). */
    fun endOf(rec: DvrRecording): Long = max(rec.endMs, rec.endedAtMs ?: 0L)

    private fun namesOf(rec: DvrRecording): List<String> =
        (listOf(rec.channelName) + rec.channelNames + listOfNotNull(rec.channelUsed))
            .map { DvrRules.plain(it) }
            .filter { it.isNotEmpty() }

    private fun overlap(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Long =
        (min(aEnd, bEnd) - max(aStart, bStart)).coerceAtLeast(0L)

    /** A recording as a Guide program (its title and time), to ask the game finder. */
    fun programOf(rec: DvrRecording): EpgProgram = EpgProgram(
        channelId = "",
        title = rec.title,
        subtitle = rec.subtitle.takeIf { it.isNotBlank() },
        startMs = rec.startMs,
        endMs = endOf(rec),
        isLive = true
    )

    /** A recorded game (its teams known) as a game, to ask the game finder. */
    fun gameOf(rec: DvrRecording): SportsEvent? {
        if (rec.kind != DvrRules.KIND_SPORTS || rec.teams.size < 2) return null
        return game(
            id = rec.eventKey,
            name = rec.title,
            home = rec.teams[0],
            away = rec.teams[1],
            league = rec.espnLeague,
            startMs = rec.startMs,
            recorded = rec.status == DvrStatus.RECORDED
        )
    }

    /**
     * RCTV (owner, 24 Dec 2026: "todo el tiempo que está recording o que tenga live o lo que sea en un
     * juego, tiene que tener este simbolito de los scores, stats y key plays"): a recorded game ESPN
     * knows, as the game the player's stats button and its panel show (ESPN's own id, as Sports'
     * games: "espn:basketball:nba:401…"). Null: not a game ESPN knows.
     */
    fun espnGameOf(rec: DvrRecording): SportsEvent? {
        val espnId = rec.espnEventId?.trim()?.takeIf { it.isNotEmpty() && ':' !in it } ?: return null
        val league = rec.espnLeague?.trim().orEmpty()
        val sport = league.substringBefore('/', "")
        val path = league.substringAfter('/', "")
        if (sport.isBlank() || path.isBlank() || ':' in league || '/' in path) return null
        // The title's teams first ("New England Patriots at Kansas City Chiefs": away at home), the way
        // the recording is named (owner, 25 Dec 2026: "Quiero que salga el nombre que es"; a team
        // recording's list of teams isn't always home first, and the name came out backwards), else
        // its teams (home first).
        val (home, away) = teamsOf(rec)
        return game(
            id = "espn:$sport:$path:$espnId",
            name = rec.title,
            home = home,
            away = away,
            league = league,
            startMs = rec.startMs,
            recorded = rec.status == DvrStatus.RECORDED
        )
    }

    /** [rec]'s teams, home first: as its name says them ("away at home"), else its list; "" when unknown. */
    fun teamsOf(rec: DvrRecording): Pair<String, String> = when {
        " at " in rec.title -> rec.title.substringAfter(" at ").trim() to rec.title.substringBefore(" at ").trim()
        rec.teams.size >= 2 -> rec.teams[0] to rec.teams[1]
        else -> "" to ""
    }

    /**
     * RCTV (owner, 1 Jan 2027: "quiero que siempre salga el juego con los equipos… Los Angeles Lakers at
     * New Orleans Pelicans, como YouTube TV"): a recorded game's own name, for wherever it was named by
     * the team it's recorded for ("Lakers"), by its day and network, by ESPN's short name ("LAS @ RMA")
     * or by the guide's ("NBA Basketball", its teams in its second name). Null: not a game, or which
     * isn't known.
     */
    fun gameNameOf(rec: DvrRecording): String? {
        val title = rec.title.trim()
        if (!rec.espnEventId.isNullOrBlank()) {
            if (com.nuvio.tv.domain.model.GameTitle.isShort(title) && rec.teams.size >= 2) {
                return com.nuvio.tv.domain.model.GameTitle.between(
                    home = fullTeamName(rec, rec.teams[0]), away = fullTeamName(rec, rec.teams[1]),
                    sport = rec.espnLeague?.substringBefore('/')
                )
            }
            return title.takeIf { it.isNotEmpty() }
        }
        if (rec.kind != DvrRules.KIND_SPORTS) return null
        return com.nuvio.tv.data.sports.GuideMatchup.of(title, rec.subtitle, rec.channelName)
    }

    private fun fullTeamName(rec: DvrRecording, name: String): String =
        com.nuvio.tv.data.sports.TeamDirectory.find(rec.espnLeague, name)?.name ?: name

    private fun gameOf(info: DvrEventInfo): SportsEvent? {
        if (info.kind != DvrRules.KIND_SPORTS || info.teams.size < 2) return null
        return game(info.eventKey, info.title, info.teams[0], info.teams[1], info.espnLeague, info.startMs, recorded = false)
    }

    private fun game(id: String, name: String, home: String, away: String, league: String?, startMs: Long, recorded: Boolean): SportsEvent =
        SportsEvent(
            id = id,
            name = name,
            sportName = null,
            leagueId = league?.takeIf { it.isNotBlank() }?.replace('/', ':'),
            leagueName = null,
            homeTeamId = null,
            homeTeamName = home,
            // Its logo from the teams the app already has (at once), when it's one of them.
            homeTeamBadgeUrl = com.nuvio.tv.data.sports.TeamDirectory.find(league, home)?.badgeUrl,
            awayTeamId = null,
            awayTeamName = away,
            awayTeamBadgeUrl = com.nuvio.tv.data.sports.TeamDirectory.find(league, away)?.badgeUrl,
            homeScore = null,
            awayScore = null,
            startTimeMs = startMs,
            venue = null,
            status = if (recorded) SportsEventStatus.FINISHED else SportsEventStatus.LIVE,
            homeTeamAliases = nicknameOf(home),
            awayTeamAliases = nicknameOf(away)
        )

    /** "New Orleans Saints" → "Saints" (a team's own word, not "United" or "City"). */
    fun nicknameOf(team: String): List<String> {
        val words = team.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size < 2) return emptyList()
        val last = words.last()
        val plainLast = DvrRules.plain(last)
        if (plainLast.length < 4 || plainLast in NOT_A_NICKNAME) return emptyList()
        return listOf(last)
    }

    private fun infoChannel(info: DvrEventInfo): LiveTvChannel = LiveTvChannel(
        id = info.channelKey.orEmpty(),
        name = info.channelName,
        streamUrl = "",
        epgChannelId = info.epgChannelId
    )

    private fun infoProgram(info: DvrEventInfo): EpgProgram = EpgProgram(
        channelId = "",
        title = info.title,
        startMs = info.startMs,
        endMs = info.endMs
    )
}
