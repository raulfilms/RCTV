package com.nuvio.tv.data.sports

import com.nuvio.tv.core.util.FastText
import com.nuvio.tv.domain.model.SportsTeam
import java.util.concurrent.ConcurrentHashMap

/**
 * RCTV (owner, 1 Jan 2027: "los logos que salgan inmediatamente"; every game by its two teams): the
 * leagues' teams the app already has (Search's list, kept on the TV between launches), found by any of
 * their names with nothing to ask the network: "Lakers" → Los Angeles Lakers, its logo and its color.
 */
object TeamDirectory {

    private class League(val byName: Map<String, SportsTeam>, val byPart: Map<String, SportsTeam>)

    @Volatile private var teamsByLeague: Map<String, List<SportsTeam>> = emptyMap()
    /** A league's names, worked out the first time one of its teams is looked for. */
    private val leagues = ConcurrentHashMap<String, League>()

    /** The teams the app has now (all the leagues'). */
    fun learn(teams: List<SportsTeam>) {
        if (teams.isEmpty()) return
        teamsByLeague = teams.groupBy { leagueKey(it.leagueId.orEmpty()) }
        leagues.clear()
    }

    /** The team of [leagueId] ("basketball:nba", "basketball/nba") called [name]; null when none, or more than one, is. */
    fun find(leagueId: String?, name: String): SportsTeam? {
        val key = leagueKey(leagueId ?: return null)
        val wanted = FastText.asciiWords(name)
        if (wanted.isEmpty()) return null
        val league = leagues[key] ?: run {
            val teams = teamsByLeague[key] ?: return null
            indexOf(teams).also { leagues[key] = it }
        }
        return league.byName[wanted] ?: league.byPart[wanted]
    }

    private fun leagueKey(leagueId: String): String = leagueId.replace('/', ':').lowercase(java.util.Locale.US)

    private fun indexOf(teams: List<SportsTeam>): League {
        val byName = HashMap<String, SportsTeam>(teams.size * 2)
        val parts = HashMap<String, SportsTeam?>(teams.size * 4)
        fun part(text: String, team: SportsTeam) {
            // The same part in two teams ("Los Angeles", "Sox"): neither.
            if (parts.containsKey(text) && parts[text]?.id != team.id) parts[text] = null else parts[text] = team
        }
        teams.forEach { team ->
            val words = FastText.asciiWords(team.name).split(' ').filter { it.isNotEmpty() }
            if (words.isEmpty()) return@forEach
            byName[words.joinToString(" ")] = team
            for (size in 1 until words.size) {
                part(words.takeLast(size).joinToString(" "), team)
                part(words.take(size).joinToString(" "), team)
            }
        }
        OTHER_NAMES.forEach { (other, name) -> byName[name]?.let { parts[other] = it } }
        val byPart = HashMap<String, SportsTeam>(parts.size * 2)
        parts.forEach { (text, team) -> if (team != null && text.length >= 2) byPart[text] = team }
        return League(byName, byPart)
    }

    /** Names the guides use that aren't a part of the team's. */
    private val OTHER_NAMES = mapOf(
        "sixers" to "philadelphia 76ers", "cavs" to "cleveland cavaliers", "mavs" to "dallas mavericks",
        "wolves" to "minnesota timberwolves", "blazers" to "portland trail blazers",
        "la clippers" to "los angeles clippers", "los angeles clippers" to "la clippers", "la lakers" to "los angeles lakers",
        "la rams" to "los angeles rams", "la chargers" to "los angeles chargers",
        "ny giants" to "new york giants", "ny jets" to "new york jets", "ny knicks" to "new york knicks",
        "ny yankees" to "new york yankees", "ny mets" to "new york mets",
        "ny rangers" to "new york rangers", "ny islanders" to "new york islanders",
        "man city" to "manchester city", "man united" to "manchester united", "man utd" to "manchester united"
    )
}
