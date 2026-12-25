package com.nuvio.tv.domain.model

/** A team page's header: its names, colors, logo, record and standing (ESPN's team endpoint). */
data class SportsTeamProfile(
    val id: String,
    val leagueId: String,
    /** The city or state ("Buffalo", "New Orleans"); a soccer club's whole name ("Real Madrid"). */
    val location: String?,
    /** The team's own name ("Bills", "Saints"). */
    val nickname: String?,
    /** "Buffalo Bills", "Real Madrid". */
    val displayName: String,
    /** "BUF". */
    val abbreviation: String?,
    /** Main color ("00338d", no #). */
    val color: String?,
    val alternateColor: String?,
    val logoUrl: String?,
    /** "13-3"; soccer: wins-draws-losses ("5-0-2"). */
    val recordSummary: String?,
    /** "1st in AFC East", "4th in Spanish LALIGA". */
    val standingSummary: String?,
    /** The team's seed in its conference (NFL, NBA...), when ESPN has it. */
    val playoffSeed: Int?,
    /** League points (soccer). */
    val points: Int?,
    val venueName: String?,
    /** "Orchard Park, NY". */
    val venueCity: String?,
    val venueImageUrl: String?
)

/** One game of a team's season, as its schedule lists it. */
data class SportsTeamGame(
    val event: SportsEvent,
    /** "Week 5", "Wild Card" (NFL and other leagues played in weeks); null otherwise. */
    val weekLabel: String?,
    /** The week's number, when the game is in a numbered week. */
    val weekNumber: Int?,
    /** "Preseason", "Regular Season", "Postseason". */
    val seasonTypeLabel: String?,
    /** ESPN's season type: 1 preseason, 2 regular season, 3 postseason. */
    val seasonType: Int?,
    /** "CBS", "ESPN"... */
    val broadcast: String?,
    /** The players who led each team (by team id), when the schedule has them (games played). */
    val leaders: Map<String, List<SportsAthlete>> = emptyMap(),
    /** The competition the game is in ("LALIGA", "UEFA Champions League", "Copa del Rey"). */
    val competitionName: String? = null,
    /** That competition's logo (the light one, for dark backgrounds). */
    val competitionLogoUrl: String? = null
)

/** A player: on a team's roster, or one of a game's leaders. */
data class SportsAthlete(
    val id: String,
    val name: String,
    val shortName: String? = null,
    val jersey: String? = null,
    /** "QB", "PG", "FW". */
    val position: String? = null,
    /** ESPN's photo of the player (a cut-out on a clear background). */
    val headshotUrl: String? = null,
    val age: Int? = null,
    val height: String? = null,
    val weight: String? = null,
    val experienceYears: Int? = null,
    val college: String? = null,
    /** The roster's group ("Offense", "Defense", "Pitchers"...), when it has groups. */
    val group: String? = null,
    /** RCTV redesign (team page cards): "Kodai" and "Senga", when ESPN gives them apart. */
    val firstName: String? = null,
    val lastName: String? = null,
    /** ESPN's injury status ("Questionable", "Out", "Injured Reserve") while the player is hurt. */
    val injuryStatus: String? = null,
    /** The hand a baseball player throws with ("R", "L"): a pitcher is an RHP or an LHP. */
    val throws: String? = null
)

/** A team's coach: ESPN gives the head coach (the manager in baseball) and his years. */
data class SportsCoach(val name: String, val experienceYears: Int?)

/** A team's roster as ESPN has it: its players, its coach and the season it's for. */
data class SportsTeamRoster(
    val athletes: List<SportsAthlete>,
    val coaches: List<SportsCoach> = emptyList(),
    val seasonYear: Int? = null
)

/** One of a player's season numbers ("homeRuns", "HR", "43"). */
data class SportsPlayerStat(val name: String, val abbreviation: String, val displayValue: String, val value: Double?)

/** A player's season numbers by group ("batting", "pitching", "passing"...), the group's name lowercased. */
data class SportsPlayerSeason(val athleteId: String, val groups: Map<String, List<SportsPlayerStat>>) {
    fun stat(group: String, name: String): SportsPlayerStat? =
        groups[group.lowercase()]?.firstOrNull { it.name.equals(name, ignoreCase = true) }
}

/** A team's leaders in one stat ("Home Runs"), best first. */
data class SportsLeaderCategory(
    val name: String,
    val displayName: String,
    val abbreviation: String,
    val leaders: List<SportsLeader>
)

/** One leader: the player (ESPN's id) and his number ("43", "Matches: 16, Goals: 6"). */
data class SportsLeader(val athleteId: String, val displayValue: String, val value: Double?)

/** One group of a team's season stats ("Passing": Completions 344, Yards 4,120...). */
data class SportsTeamStatCategory(val name: String, val stats: List<SportsStandingStat>)

/** A team's history: Wikipedia's summary of the team, and its picture. */
data class SportsTeamHistory(
    val title: String,
    val summary: String,
    val imageUrl: String?,
    val pageUrl: String?
)
