package com.nuvio.tv.ui.screens.sports

import com.nuvio.tv.R
import com.nuvio.tv.domain.model.SportsAthlete
import com.nuvio.tv.domain.model.SportsPlayerSeason
import java.util.Locale

/**
 * RCTV redesign (owner, 25 Dec 2026, his team page designs: "Cada uno con lo suyo"): what the team
 * page's Roster cards and Stats tables show for each sport, from ESPN's player numbers (the group and
 * the stat's own name in ESPN's core API, checked against its answers).
 */
internal object TeamStatsProfiles {

    /** One column: ESPN's group and stat, and the short label shown over it. */
    data class Column(val group: String, val stat: String, val label: String)

    /**
     * One of the Stats tab's tables ("Batting"): who's in it ([qualifies]: more than 0 of it), how
     * it's sorted (the most first), its columns, and the numbers shown for the player picked in it.
     */
    data class Table(
        @androidx.annotation.StringRes val title: Int,
        val qualifies: Column,
        val sortBy: Column,
        val columns: List<Column>,
        val detail: List<Column>,
        /** Only these positions (goalies, keepers); null: anyone with numbers in it. */
        val positions: Set<String>? = null,
        /** Never these positions. */
        val notPositions: Set<String> = emptySet(),
        /** Its few columns when it shows beside another table (its leaders); null: its first three. */
        val side: List<Column>? = null
    ) {
        val sideColumns: List<Column> get() = side ?: columns.take(3)
    }

    data class Profile(
        val tables: List<Table>,
        /** ESPN's season type for the season's numbers: 2 (regular season); soccer: 1. */
        val seasonType: Int,
        /** "Manager" (baseball) or "Head Coach". */
        @androidx.annotation.StringRes val coachTitle: Int
    )

    private fun c(group: String, stat: String, label: String) = Column(group, stat, label)

    private val BASEBALL = Profile(
        tables = listOf(
            Table(
                title = R.string.rctv_team_table_batting,
                qualifies = c("batting", "atBats", "AB"),
                sortBy = c("batting", "atBats", "AB"),
                columns = listOf(
                    c("batting", "gamesPlayed", "G"), c("batting", "atBats", "AB"), c("batting", "runs", "R"),
                    c("batting", "hits", "H"), c("batting", "homeRuns", "HR")
                ),
                detail = listOf(
                    c("batting", "runs", "R"), c("batting", "hits", "H"), c("batting", "homeRuns", "HR"),
                    c("batting", "RBIs", "RBI"), c("batting", "stolenBases", "SB"), c("batting", "avg", "AVG"),
                    c("batting", "OPS", "OPS")
                ),
                side = listOf(c("batting", "avg", "AVG"), c("batting", "homeRuns", "HR"), c("batting", "RBIs", "RBI"))
            ),
            Table(
                title = R.string.rctv_team_table_pitching,
                qualifies = c("pitching", "innings", "IP"),
                sortBy = c("pitching", "innings", "IP"),
                columns = listOf(
                    c("pitching", "gamesPlayed", "G"), c("pitching", "wins", "W"), c("pitching", "losses", "L"),
                    c("pitching", "ERA", "ERA"), c("pitching", "strikeouts", "SO"), c("pitching", "saves", "SV")
                ),
                detail = listOf(
                    c("pitching", "innings", "IP"), c("pitching", "wins", "W"), c("pitching", "losses", "L"),
                    c("pitching", "ERA", "ERA"), c("pitching", "strikeouts", "SO"), c("pitching", "WHIP", "WHIP"),
                    c("pitching", "saves", "SV")
                ),
                side = listOf(c("pitching", "wins", "W"), c("pitching", "ERA", "ERA"), c("pitching", "strikeouts", "SO"))
            )
        ),
        seasonType = 2,
        coachTitle = R.string.rctv_team_coach_manager
    )

    private val FOOTBALL = Profile(
        tables = listOf(
            Table(
                title = R.string.rctv_team_table_passing,
                qualifies = c("passing", "passingAttempts", "ATT"),
                sortBy = c("passing", "passingYards", "YDS"),
                columns = listOf(
                    c("passing", "completions", "CMP"), c("passing", "passingAttempts", "ATT"),
                    c("passing", "passingYards", "YDS"), c("passing", "passingTouchdowns", "TD"),
                    c("passing", "interceptions", "INT"), c("passing", "QBRating", "RTG")
                ),
                detail = listOf(
                    c("passing", "completionPct", "CMP%"), c("passing", "passingYards", "YDS"),
                    c("passing", "passingTouchdowns", "TD"), c("passing", "interceptions", "INT"),
                    c("passing", "longPassing", "LNG"), c("passing", "sacks", "SACK"), c("passing", "QBRating", "RTG")
                )
            ),
            Table(
                title = R.string.rctv_team_table_rushing,
                qualifies = c("rushing", "rushingAttempts", "CAR"),
                sortBy = c("rushing", "rushingYards", "YDS"),
                columns = listOf(
                    c("rushing", "rushingAttempts", "CAR"), c("rushing", "rushingYards", "YDS"),
                    c("rushing", "yardsPerRushAttempt", "AVG"), c("rushing", "rushingTouchdowns", "TD"),
                    c("rushing", "longRushing", "LNG")
                ),
                detail = listOf(
                    c("rushing", "rushingAttempts", "CAR"), c("rushing", "rushingYards", "YDS"),
                    c("rushing", "yardsPerRushAttempt", "AVG"), c("rushing", "rushingTouchdowns", "TD"),
                    c("rushing", "longRushing", "LNG"), c("rushing", "rushingFirstDowns", "FD"),
                    c("rushing", "rushingYardsPerGame", "YDS/G")
                )
            ),
            Table(
                title = R.string.rctv_team_table_receiving,
                qualifies = c("receiving", "receptions", "REC"),
                sortBy = c("receiving", "receivingYards", "YDS"),
                columns = listOf(
                    c("receiving", "receptions", "REC"), c("receiving", "receivingTargets", "TGTS"),
                    c("receiving", "receivingYards", "YDS"), c("receiving", "yardsPerReception", "AVG"),
                    c("receiving", "receivingTouchdowns", "TD")
                ),
                detail = listOf(
                    c("receiving", "receptions", "REC"), c("receiving", "receivingTargets", "TGTS"),
                    c("receiving", "receivingYards", "YDS"), c("receiving", "yardsPerReception", "AVG"),
                    c("receiving", "receivingTouchdowns", "TD"), c("receiving", "longReception", "LNG"),
                    c("receiving", "receivingYardsPerGame", "YDS/G")
                )
            ),
            Table(
                title = R.string.rctv_team_table_defense,
                qualifies = c("defensive", "totalTackles", "TOT"),
                sortBy = c("defensive", "totalTackles", "TOT"),
                columns = listOf(
                    c("defensive", "totalTackles", "TOT"), c("defensive", "soloTackles", "SOLO"),
                    c("defensive", "sacks", "SACK"), c("defensive", "tacklesForLoss", "TFL"),
                    c("defensive", "passesDefended", "PD"), c("defensiveinterceptions", "interceptions", "INT")
                ),
                detail = listOf(
                    c("defensive", "totalTackles", "TOT"), c("defensive", "soloTackles", "SOLO"),
                    c("defensive", "sacks", "SACK"), c("defensive", "tacklesForLoss", "TFL"),
                    c("defensive", "QBHits", "QBH"), c("defensive", "passesDefended", "PD"),
                    c("defensiveinterceptions", "interceptions", "INT")
                )
            )
        ),
        seasonType = 2,
        coachTitle = R.string.rctv_team_coach_head
    )

    private val BASKETBALL = Profile(
        tables = listOf(
            Table(
                title = R.string.rctv_team_table_players,
                qualifies = c("general", "gamesPlayed", "GP"),
                sortBy = c("offensive", "avgPoints", "PTS"),
                columns = listOf(
                    c("general", "gamesPlayed", "GP"), c("general", "avgMinutes", "MIN"), c("offensive", "avgPoints", "PTS"),
                    c("general", "avgRebounds", "REB"), c("offensive", "avgAssists", "AST"), c("offensive", "fieldGoalPct", "FG%")
                ),
                detail = listOf(
                    c("offensive", "avgPoints", "PTS"), c("general", "avgRebounds", "REB"), c("offensive", "avgAssists", "AST"),
                    c("defensive", "avgSteals", "STL"), c("defensive", "avgBlocks", "BLK"), c("offensive", "fieldGoalPct", "FG%"),
                    c("offensive", "threePointFieldGoalPct", "3P%")
                )
            ),
            Table(
                title = R.string.rctv_team_table_shooting,
                qualifies = c("offensive", "fieldGoalsAttempted", "FGA"),
                sortBy = c("offensive", "fieldGoalsMade", "FGM"),
                columns = listOf(
                    c("offensive", "avgFieldGoalsMade", "FGM"), c("offensive", "avgFieldGoalsAttempted", "FGA"),
                    c("offensive", "fieldGoalPct", "FG%"), c("offensive", "avgThreePointFieldGoalsMade", "3PM"),
                    c("offensive", "threePointFieldGoalPct", "3P%"), c("offensive", "freeThrowPct", "FT%")
                ),
                detail = listOf(
                    c("offensive", "fieldGoals", "FG"), c("offensive", "fieldGoalPct", "FG%"),
                    c("offensive", "threePointFieldGoalPct", "3P%"), c("offensive", "freeThrowPct", "FT%"),
                    c("offensive", "effectiveFGPct", "EFG%"), c("offensive", "trueShootingPct", "TS%"),
                    c("offensive", "avgTurnovers", "TO")
                )
            )
        ),
        seasonType = 2,
        coachTitle = R.string.rctv_team_coach_head
    )

    private val HOCKEY = Profile(
        tables = listOf(
            Table(
                title = R.string.rctv_team_table_skaters,
                qualifies = c("general", "games", "GP"),
                sortBy = c("offensive", "points", "PTS"),
                columns = listOf(
                    c("general", "games", "GP"), c("offensive", "goals", "G"), c("offensive", "assists", "A"),
                    c("offensive", "points", "PTS"), c("general", "plusMinus", "+/-"), c("penalties", "penaltyMinutes", "PIM")
                ),
                detail = listOf(
                    c("offensive", "goals", "G"), c("offensive", "assists", "A"), c("offensive", "points", "PTS"),
                    c("general", "plusMinus", "+/-"), c("offensive", "powerPlayGoals", "PPG"),
                    c("offensive", "shotsTotal", "S"), c("general", "timeOnIcePerGame", "TOI/G")
                ),
                notPositions = setOf("G")
            ),
            Table(
                title = R.string.rctv_team_table_goalies,
                qualifies = c("general", "games", "GP"),
                sortBy = c("general", "games", "GP"),
                columns = listOf(
                    c("general", "games", "GP"), c("general", "wins", "W"), c("general", "losses", "L"),
                    c("defensive", "avgGoalsAgainst", "GAA"), c("defensive", "savePct", "SV%"), c("defensive", "shutouts", "SO")
                ),
                detail = listOf(
                    c("general", "wins", "W"), c("general", "losses", "L"), c("defensive", "avgGoalsAgainst", "GAA"),
                    c("defensive", "savePct", "SV%"), c("defensive", "saves", "SV"), c("defensive", "shotsAgainst", "SA"),
                    c("defensive", "shutouts", "SO")
                ),
                positions = setOf("G")
            )
        ),
        seasonType = 2,
        coachTitle = R.string.rctv_team_coach_head
    )

    private val SOCCER = Profile(
        tables = listOf(
            Table(
                title = R.string.rctv_team_table_players,
                qualifies = c("general", "appearances", "APP"),
                sortBy = c("offensive", "totalGoals", "G"),
                columns = listOf(
                    c("general", "appearances", "APP"), c("offensive", "totalGoals", "G"), c("offensive", "goalAssists", "A"),
                    c("offensive", "totalShots", "SH"), c("offensive", "shotsOnTarget", "SOT"), c("general", "yellowCards", "YC")
                ),
                detail = listOf(
                    c("general", "appearances", "APP"), c("general", "minutes", "MIN"), c("offensive", "totalGoals", "G"),
                    c("offensive", "goalAssists", "A"), c("offensive", "shotsOnTarget", "SOT"),
                    c("general", "yellowCards", "YC"), c("general", "redCards", "RC")
                ),
                notPositions = setOf("G", "GK")
            ),
            Table(
                title = R.string.rctv_team_table_goalkeepers,
                qualifies = c("general", "appearances", "APP"),
                sortBy = c("general", "appearances", "APP"),
                columns = listOf(
                    c("general", "appearances", "APP"), c("goalkeeping", "cleanSheet", "CS"),
                    c("goalkeeping", "goalsConceded", "GA"), c("goalkeeping", "saves", "SV")
                ),
                detail = listOf(
                    c("general", "appearances", "APP"), c("goalkeeping", "cleanSheet", "CS"),
                    c("goalkeeping", "goalsConceded", "GA"), c("goalkeeping", "saves", "SV"),
                    c("goalkeeping", "shotsFaced", "SHF"), c("goalkeeping", "penaltyKicksSaved", "PKS")
                ),
                positions = setOf("G", "GK")
            )
        ),
        seasonType = 1,
        coachTitle = R.string.rctv_team_coach_head
    )

    fun of(sportPath: String): Profile? = when (sportPath) {
        "baseball" -> BASEBALL
        "football" -> FOOTBALL
        "basketball" -> BASKETBALL
        "hockey" -> HOCKEY
        "soccer" -> SOCCER
        else -> null
    }

    /** The number shown for [column], or "--". */
    fun valueOf(season: SportsPlayerSeason?, column: Column): String =
        season?.stat(column.group, column.stat)?.displayValue ?: "--"

    private fun number(season: SportsPlayerSeason?, column: Column): Double =
        season?.stat(column.group, column.stat)?.let { it.value ?: it.displayValue.replace(",", "").toDoubleOrNull() } ?: 0.0

    /** The players in [table], best first. */
    fun rows(table: Table, roster: List<SportsAthlete>, seasons: Map<String, SportsPlayerSeason>): List<SportsAthlete> =
        roster.filter { athlete ->
            val position = athlete.position?.uppercase(Locale.ROOT).orEmpty()
            (table.positions == null || position in table.positions) &&
                position !in table.notPositions &&
                number(seasons[athlete.id], table.qualifies) > 0.0
        }.sortedByDescending { number(seasons[it.id], table.sortBy) }

    /**
     * The two numbers on a roster card ("ERA: 2.98", "SO: 202"), by the player's sport and position.
     */
    fun cardLine(sportPath: String, athlete: SportsAthlete, season: SportsPlayerSeason?): List<Pair<String, String>> {
        season ?: return emptyList()
        val position = athlete.position?.uppercase(Locale.ROOT).orEmpty()
        val wanted: List<Column> = when (sportPath) {
            "baseball" -> if (isPitcher(position)) {
                listOf(c("pitching", "ERA", "ERA"), c("pitching", "strikeouts", "SO"))
            } else {
                listOf(c("batting", "avg", "AVG"), c("batting", "homeRuns", "HR"))
            }
            "football" -> when (position) {
                "QB" -> listOf(c("passing", "passingYards", "YDS"), c("passing", "passingTouchdowns", "TD"))
                "RB", "FB" -> listOf(c("rushing", "rushingYards", "YDS"), c("rushing", "rushingTouchdowns", "TD"))
                "WR", "TE" -> listOf(c("receiving", "receptions", "REC"), c("receiving", "receivingYards", "YDS"))
                "PK", "K" -> listOf(c("scoring", "fieldGoals", "FG"), c("scoring", "totalPoints", "PTS"))
                else -> listOf(c("defensive", "totalTackles", "TOT"), c("defensive", "sacks", "SACK"))
            }
            "basketball" -> listOf(c("offensive", "avgPoints", "PTS"), c("general", "avgRebounds", "REB"))
            "hockey" -> if (position == "G") {
                listOf(c("defensive", "avgGoalsAgainst", "GAA"), c("defensive", "savePct", "SV%"))
            } else {
                listOf(c("offensive", "goals", "G"), c("offensive", "assists", "A"))
            }
            "soccer" -> if (position == "G" || position == "GK") {
                listOf(c("goalkeeping", "cleanSheet", "CS"), c("goalkeeping", "saves", "SV"))
            } else {
                listOf(c("offensive", "totalGoals", "G"), c("offensive", "goalAssists", "A"))
            }
            else -> emptyList()
        }
        return wanted.mapNotNull { column -> season.stat(column.group, column.stat)?.let { column.label to it.displayValue } }
    }

    fun isPitcher(position: String): Boolean = position in setOf("P", "SP", "RP", "RHP", "LHP", "CP")

    /** "RHP" / "LHP" for a baseball pitcher (by the hand he throws with), else ESPN's position. */
    fun positionLabel(sportPath: String, athlete: SportsAthlete): String? {
        val position = athlete.position?.takeIf { it.isNotBlank() } ?: return null
        if (sportPath == "baseball" && isPitcher(position.uppercase(Locale.ROOT))) {
            when (athlete.throws?.uppercase(Locale.ROOT)) {
                "R" -> return "RHP"
                "L" -> return "LHP"
            }
        }
        return position
    }
}
