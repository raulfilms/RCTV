package com.nuvio.tv.domain.model

/** A sport as exposed by TheSportsDB's `strSport` field (e.g. "Soccer", "Basketball"). */
data class Sport(
    val id: String,
    val name: String,
    val iconUrl: String? = null
)

/** A league/competition (e.g. "English Premier League", "NBA"). */
data class SportsLeague(
    val id: String,
    val name: String,
    val sportName: String,
    val badgeUrl: String? = null,
    val country: String? = null
)

/** A team belonging to one or more leagues. */
data class SportsTeam(
    val id: String,
    val name: String,
    val shortName: String? = null,
    val sportName: String? = null,
    val leagueId: String? = null,
    val leagueName: String? = null,
    val badgeUrl: String? = null,
    /** The team's main color ("002244", no #), when the source gives it. */
    val color: String? = null,
    /** RCTV redesign: the team's own name without its city ("Astros"), when the source gives it. */
    val nickname: String? = null
)

enum class SportsEventStatus { LIVE, UPCOMING, FINISHED }

/**
 * A single game/match. TheSportsDB's free tier has no real live-score feed, so [status] is
 * derived locally by comparing [startTimeMs] (and a rough estimated duration) against the
 * device clock rather than coming from the API as a genuine live state.
 */
data class SportsEvent(
    val id: String,
    val name: String,
    val sportName: String?,
    val leagueId: String?,
    val leagueName: String?,
    val homeTeamId: String?,
    val homeTeamName: String,
    val homeTeamBadgeUrl: String?,
    val awayTeamId: String?,
    val awayTeamName: String,
    val awayTeamBadgeUrl: String?,
    val homeScore: Int?,
    val awayScore: Int?,
    val startTimeMs: Long?,
    val venue: String?,
    val status: SportsEventStatus,
    /** Free-form progress text when known/estimated, e.g. "4th Quarter", "76'", "Final". */
    val statusDetail: String? = null,
    /** The teams' short names ("BUF", "KC"), when the source gives them. */
    val homeTeamAbbreviation: String? = null,
    val awayTeamAbbreviation: String? = null,
    /** The teams' main colors ("002244", no #), when the source gives them. */
    val homeTeamColor: String? = null,
    val awayTeamColor: String? = null,
    /** The teams' other names ("Chicago Bulls", "Bulls"), to find the game in the TV guide. */
    val homeTeamAliases: List<String> = emptyList(),
    val awayTeamAliases: List<String> = emptyList(),
    /** A golf tournament's leader ("Scottie Scheffler") and score to par ("-12"), once it's begun. */
    val leaderName: String? = null,
    val leaderScore: String? = null,
    /** When a tournament (golf: four days) ends. */
    val endTimeMs: Long? = null,
    /** A picture of the event (a fight's poster), when the source has one. */
    val imageUrl: String? = null,
    /** RCTV: the TV networks that carry it ("FOX", "CBS • NFL+"), when the source says. */
    val broadcast: String? = null
)

/** A driver's place in a race: in its results once it's run, in the running order while it's on. */
data class SportsRaceResult(
    val position: Int,
    val driver: String,
    val carNumber: String,
    /** The car's number badge. */
    val carBadgeUrl: String?,
    val team: String?,
    val laps: Int?,
    val lapsLed: Int?,
    /** "Running", "Accident"... (results); the gap to the leader ("+1.234", "-2 L") while it's on. */
    val status: String?,
    val points: Int?
)

/** A PPV show's page (a fight card, a wrestling event): its poster, what it's about and its card. */
data class SportsShowDetails(
    val promotion: String,
    val posterUrl: String?,
    val imageUrl: String?,
    val description: String?,
    /** The fights or matches, one a line (with their results once it's over). */
    val card: List<String>
)

/** A lightweight "sports talk" article/discussion item. No live API for this yet; curated/mock. */
data class SportsTalkItem(
    val id: String,
    val title: String,
    val summary: String,
    val imageUrl: String? = null,
    val sourceName: String? = null
)

/** An item the user was watching (a game or sports VOD) and can resume. */
data class SportsContinueWatchingItem(
    val id: String,
    val title: String,
    val subtitle: String?,
    val imageUrl: String?,
    val progress: Float,
    val event: SportsEvent? = null
)

/** One display-ready stat column in a standings row, e.g. label "W" value "12". */
data class SportsStandingStat(val label: String, val value: String)

/** One team's row in a league standings table. [rank] is the team's position within its [SportsStandingsGroup]. */
data class SportsStandingEntry(
    val rank: Int,
    val team: SportsTeam,
    val stats: List<SportsStandingStat>
)

/**
 * One standings group - a conference/division for leagues that split their table (e.g. NFL's AFC/NFC),
 * or the whole league for single-table sports (most soccer leagues).
 */
data class SportsStandingsGroup(
    val name: String,
    val entries: List<SportsStandingEntry>
)

/** A single ESPN news headline for a league's News tab. */
data class SportsNewsArticle(
    val id: String,
    val headline: String,
    val description: String?,
    val imageUrl: String?,
    val publishedMs: Long?,
    val link: String?
)

/** One row of a game's team-vs-team stat comparison (e.g. label "Total Yards", homeValue "412", awayValue "356"). */
data class SportsGameStat(
    val label: String,
    val homeValue: String,
    val awayValue: String
)
