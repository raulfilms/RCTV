package com.nuvio.tv.domain.model

import java.util.Locale

/**
 * RCTV (owner, 1 Jan 2027: "quiero que siempre salga el juego con los equipos… Los Angeles Lakers at
 * New Orleans Pelicans. Como YouTube TV… cada juego de cada equipo y deporte"): a game's name, the same
 * wherever it shows: its two teams by their full names, never ESPN's short name ("LAL @ NO"), nor the
 * channel it's on. The US's sports: "Away at Home"; soccer: "Home vs Away"; a fight, a race, a
 * tournament: its own name.
 */
object GameTitle {

    fun of(game: SportsEvent): String {
        val home = homeOf(game)
        val away = awayOf(game)
        val sport = sportOf(game)
        if (home.isEmpty() || away.isEmpty() || sport !in TEAM_SPORTS) {
            return game.name.trim().ifEmpty { listOf(away, home).filter { it.isNotEmpty() }.joinToString(" vs ") }
        }
        return between(home, away, sport)
    }

    /** "Away at Home", or soccer's "Home vs Away". */
    fun between(home: String, away: String, sport: String?): String =
        if (sport == "soccer") "$home vs $away" else "$away at $home"

    /** A game between two teams (not a fight, a race or a tournament). */
    fun isTeamGame(game: SportsEvent): Boolean =
        game.homeTeamName.isNotBlank() && game.awayTeamName.isNotBlank() && sportOf(game) in TEAM_SPORTS

    fun homeOf(game: SportsEvent): String = fullNameOf(game.homeTeamName, game.homeTeamAliases)
    fun awayOf(game: SportsEvent): String = fullNameOf(game.awayTeamName, game.awayTeamAliases)

    /**
     * ESPN's scores give a team's short name ("Lakers") and its others, the full one first ("Los
     * Angeles Lakers"): the longer of the two.
     */
    internal fun fullNameOf(name: String, aliases: List<String>): String {
        val own = name.trim()
        val full = aliases.firstOrNull { it.isNotBlank() }?.trim() ?: return own
        return if (own.isEmpty() || full.length > own.length) full else own
    }

    /** ESPN's short name of a game ("LAL @ NO", "RMA VS BAR"): only its teams' letters. */
    fun isShort(title: String): Boolean {
        val text = title.trim()
        val separator = listOf(" @ ", " VS ", " vs ", " at ").firstOrNull { it in text } ?: return false
        return listOf(text.substringBefore(separator), text.substringAfter(separator)).all { side ->
            side.length in 2..5 && side.all { it in 'A'..'Z' || it in '0'..'9' || it == '&' }
        }
    }

    /** "espn:football:nfl:401671808" → "football"; else what its sport's name says. */
    private fun sportOf(game: SportsEvent): String {
        val parts = game.id.split(':')
        if (parts.size >= 4 && parts[0] == "espn") return parts[1].lowercase(Locale.US)
        val name = game.sportName.orEmpty().lowercase(Locale.US)
        return when {
            "soccer" in name || "futbol" in name || "fútbol" in name -> "soccer"
            "football" in name -> "football"
            "basketball" in name -> "basketball"
            "baseball" in name || "beisbol" in name || "béisbol" in name -> "baseball"
            "hockey" in name -> "hockey"
            else -> name
        }
    }

    private val TEAM_SPORTS = setOf(
        "football", "basketball", "baseball", "hockey", "soccer", "lacrosse", "rugby", "rugby-league",
        "volleyball", "field-hockey", "australian-football", "cricket", "water-polo"
    )
}
