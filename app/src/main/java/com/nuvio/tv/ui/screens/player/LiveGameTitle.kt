package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.domain.model.SportsEvent
import java.util.Locale

/**
 * RCTV (owner: "en todas las versiones de ese juego va a decir New Orleans Saints… Carolina Panthers
 * en el player, como el título del juego… como YouTube TV"): a game's name as the player's title,
 * the same on every channel and version showing it. The US's sports: "Away at Home"; soccer: "Home
 * vs Away"; a fight, a race, a tournament: its own name.
 */
internal object LiveGameTitle {
    fun of(game: SportsEvent): String {
        val home = game.homeTeamName.trim()
        val away = game.awayTeamName.trim()
        val sport = sportOf(game)
        if (home.isEmpty() || away.isEmpty() || sport !in TEAM_SPORTS) return game.name.trim().ifEmpty { listOf(away, home).filter { it.isNotEmpty() }.joinToString(" vs ") }
        return if (sport == "soccer") "$home vs $away" else "$away at $home"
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
