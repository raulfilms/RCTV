package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.ui.screens.sports.SportsGameChannels
import com.nuvio.tv.ui.screens.sports.isLiveAt
import com.nuvio.tv.ui.screens.sports.mayBeOnNow
import java.text.Normalizer
import java.util.Locale

/**
 * RCTV (owner: "no importa si el juego lo pongo desde el home, el live guide, el library, los
 * scores… siempre me aparecen los stats… y toda la aplicación va a saber que estoy viendo este
 * juego"): the game a channel is showing, whatever opened it, found the way Sports finds a game's
 * channels ([SportsGameChannels.find]: its guide program, a team's own channel, a channel named
 * after the game), else by the network ESPN says shows it, when only one game is on it.
 */
internal object LiveGameFinder {

    /** A game on now (or about to start) that [channel] shows; null when none of [games] is. */
    fun gameOn(
        channel: LiveTvChannel,
        epgByChannel: Map<String, List<EpgProgram>>,
        games: List<SportsEvent>,
        now: Long,
        /** The channel's program and name, for the games named in it ("Bulls at Celtics"). */
        text: String = ""
    ): SportsEvent? {
        val onNow = games.filter { isOnNow(it, now) }.distinctBy { it.id }
        if (onNow.isEmpty()) return null
        // As Sports finds it (in English, else in Spanish: the channel may be either).
        onNow.mapNotNull { game ->
            val airing = SportsGameChannels.find(listOf(channel), epgByChannel, game, now, otherCountriesLast = true).firstOrNull()
                ?: SportsGameChannels.find(listOf(channel), epgByChannel, game, now, spanish = true, otherCountriesLast = true).firstOrNull()
            airing?.let { game to it.score }
        }.maxByOrNull { it.second }?.let { return it.first }
        // Both teams in the program or the channel's name (as the game center did before).
        val words = " ${plainWords(text)} "
        onNow.filter { it.isLiveAt(now) && mentions(words, it.homeTeamAliases + it.homeTeamName) &&
            mentions(words, it.awayTeamAliases + it.awayTeamName) }
            .singleOrNull()?.let { return it }
        // The network ESPN says shows it ("ESPN", "FOX"), when the guide doesn't name the game: only
        // when one game alone is on that network now.
        return onNow.filter { game ->
            game.isLiveAt(now) && networksOf(game).let { names ->
                names.isNotEmpty() && SportsGameChannels.byNetwork(listOf(channel), names, false, game) != null
            }
        }.singleOrNull()
    }

    /** Another channel of the same game (a team's own channel, another version): it names a team of [game]. */
    fun namesTeamOf(text: String, game: SportsEvent): Boolean {
        val words = " ${plainWords(text)} "
        return mentions(words, game.homeTeamAliases + game.homeTeamName) || mentions(words, game.awayTeamAliases + game.awayTeamName)
    }

    /** Live, or about to start (or its time not set but it's its day). */
    fun isOnNow(game: SportsEvent, now: Long): Boolean {
        if (game.status == SportsEventStatus.FINISHED) return false
        if (game.isLiveAt(now) || game.mayBeOnNow(now)) return true
        val start = game.startTimeMs ?: return false
        return game.status == SportsEventStatus.UPCOMING && start - now in 0..STARTING_SOON_MS
    }

    /** The networks of a game as ESPN lists them ("CBS • NFL+" → CBS, NFL+). */
    fun networksOf(game: SportsEvent): List<String> =
        game.broadcast.orEmpty().split('•', ',', '/', '|', ';').map { it.trim() }.filter { it.length >= 2 }

    private fun mentions(words: String, names: List<String>): Boolean = names.asSequence()
        .map(::plainWords)
        .filter { it.length >= 4 }
        .any { words.contains(" $it ") }

    /** Plain lowercase words: accents and symbols taken out ("Vikings @ Saints" → "vikings saints"). */
    fun plainWords(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** A game starting this soon is the one on the channel (its pregame shows). */
    private const val STARTING_SOON_MS = 30L * 60 * 1000
}
