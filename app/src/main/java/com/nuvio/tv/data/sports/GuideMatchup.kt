package com.nuvio.tv.data.sports

import com.nuvio.tv.core.util.FastText
import com.nuvio.tv.data.remote.espn.EspnSportsClient

/**
 * RCTV (owner, 1 Jan 2027: every game by its two teams, never by "NBA Basketball" nor its channel): the
 * two teams a guide program's own words say ("NBA Basketball", "Lakers at Pelicans"), by their full
 * names when the app knows them ([TeamDirectory]). Pure text: nothing is asked to ESPN.
 */
object GuideMatchup {

    /**
     * "Los Angeles Lakers at New Orleans Pelicans"; null when the words don't say two teams of a
     * league ([about]: the program's categories and channel, which can say the league too).
     */
    fun of(title: String, subtitle: String?, about: String = ""): String? {
        val heading = FastText.asciiWords("$title ${subtitle.orEmpty()}")
        if (isAbout(heading)) return null
        val leagues = EspnSportsClient.feedsForProgram(FastText.asciiWords("$heading $about"), orBigLeagues = false)
        // A fight, a race, tennis, golf: not two teams.
        if (leagues.isNotEmpty() && leagues.none { it.sportPath in TEAM_SPORTS }) return null
        val teamLeagues = leagues.filter { it.sportPath in TEAM_SPORTS }.map { "${it.sportPath}:${it.leaguePath}" }
        for ((text, own) in listOf(subtitle.orEmpty() to true, title to false)) {
            val sides = sidesOf(text) ?: continue
            fullNames(sides, teamLeagues.ifEmpty { KNOWN_LEAGUES })?.let { return it }
            // Teams the app doesn't know: the guide's own words, when they're the program's second
            // name and its first says the league ("College Football", "Texas at Wake Forest").
            if (own && teamLeagues.isNotEmpty()) return sides.joined()
        }
        return null
    }

    internal class Sides(val first: String, val second: String, val at: Boolean) {
        fun joined(a: String = first, b: String = second): String = if (at) "$a at $b" else "$a vs $b"
    }

    /** Both teams by their full names, when both are teams of the same league. */
    private fun fullNames(sides: Sides, leagues: List<String>): String? {
        for (league in leagues) {
            val second = TeamDirectory.find(league, sides.second) ?: continue
            // "NBA Basketball Heat vs Thunder": the last words before it are the team.
            val words = sides.first.split(' ').filter { it.isNotBlank() }
            val first = words.indices.asSequence()
                .map { words.drop(it).joinToString(" ") }
                .firstNotNullOfOrNull { TeamDirectory.find(league, it) } ?: continue
            if (first.id == second.id) continue
            return sides.joined(first.name, second.name)
        }
        return null
    }

    /** The two sides of "X at Y", "X vs. Y", "X @ Y": what's between the last ":" before it and the first "(" or "," after it. */
    internal fun sidesOf(text: String): Sides? {
        for (separator in SEPARATORS) {
            val at = text.indexOf(separator, ignoreCase = true)
            if (at <= 0) continue
            var first = text.substring(0, at)
            STARTS.forEach { mark -> if (mark in first) first = first.substringAfterLast(mark) }
            var second = text.substring(at + separator.length)
            ENDS.forEach { mark -> if (mark in second) second = second.substringBefore(mark) }
            first = first.trim()
            second = second.trim().trimEnd('.')
            if (!isName(first) || !isName(second)) continue
            return Sides(first, second, at = separator == " at " || separator == " @ ")
        }
        return null
    }

    private fun isName(text: String): Boolean =
        text.length in 2..45 && text.any { it.isLetter() } && text.count { it == ' ' } < 7

    /** A show about a game or an old one shown again ("NBA Classics: Lakers vs. Celtics"): its own name. */
    private fun isAbout(heading: String): Boolean {
        val words = " $heading "
        return NOT_THE_GAME.any { words.contains(" $it ") }
    }

    private val NOT_THE_GAME = listOf(
        "pregame", "pre game", "postgame", "post game", "previa", "postpartido", "highlights", "resumen",
        "recap", "classic", "classics", "preview", "review", "condensed", "best of", "press conference",
        "analysis", "analisis", "draft", "gameday", "game day", "countdown", "betting", "odds", "picks",
        "fantasy", "watch party", "watchalong"
    )

    private val SEPARATORS = listOf(" vs. ", " vs ", " @ ", " v. ", " v ", " contra ", " at ")
    private val STARTS = listOf(": ", " | ", " - ", " – ", " · ", "] ")
    private val ENDS = listOf(" - ", " – ", " | ", " (", " [", ", ", "; ", ": ", " at ", " · ")
    private val TEAM_SPORTS = setOf("football", "basketball", "baseball", "hockey", "soccer")

    /** When nothing says the league: both names must be teams of one of these. */
    private val KNOWN_LEAGUES = listOf("basketball:nba", "football:nfl", "baseball:mlb", "hockey:nhl", "basketball:wnba")
}
