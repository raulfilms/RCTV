package com.nuvio.tv.core.voice

import com.nuvio.tv.core.rctvcontrol.RctvChannelMatcher
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsTeam

/**
 * RCTV (owner, 23 Dec 2026, voice): a channel said out loud ("Fox News", "NBA TV", "ESPN"): the
 * Guide's channel of that name. Only a sure match (the whole name, or the name and its extras: "ESPN"
 * is "ESPN HD"), never a word inside another name (that's for teams, shows and titles).
 */
object VoiceChannels {
    fun find(spoken: String, channels: List<LiveTvChannel>): LiveTvChannel? {
        val target = RctvChannelMatcher.normalize(spoken)
        if (target.isEmpty()) return null
        val named = channels.map { it to RctvChannelMatcher.normalize(it.name) }.filter { it.second.isNotEmpty() }
        named.firstOrNull { it.second == target }?.let { return it.first }
        val compact = target.replace(" ", "")
        named.firstOrNull { it.second.replace(" ", "") == compact }?.let { return it.first }
        return named.filter { it.second.startsWith("$target ") }.minByOrNull { it.second.length }?.first
    }

    /** "Channel 206": the channel with that number in the lineup. */
    fun byNumber(number: String, channels: List<LiveTvChannel>): LiveTvChannel? =
        channels.firstOrNull { channel ->
            val own = channel.number?.trim()?.trimStart('0')
            !own.isNullOrEmpty() && own == number.trimStart('0')
        }
}

/**
 * RCTV (owner, 23 Dec 2026, voice): a team said out loud ("the Saints", "New Orleans Saints", "los
 * Yankees", "los Medias Rojas"): by its whole name or its nickname, never a city alone ("New
 * Orleans" is the Saints and the Pelicans).
 */
object VoiceTeams {
    /** Spanish names said for US teams (the rest are said as they are). */
    private val SPANISH = mapOf(
        "yanquis" to "yankees", "medias rojas" to "red sox", "medias blancas" to "white sox",
        "azulejos" to "blue jays", "cachorros" to "cubs", "gigantes" to "giants", "piratas" to "pirates",
        "vaqueros" to "cowboys", "delfines" to "dolphins", "santos" to "saints", "halcones" to "falcons",
        "aguilas" to "eagles", "osos" to "bears", "empacadores" to "packers", "acereros" to "steelers",
        "patriotas" to "patriots", "toros" to "bulls", "celticos" to "celtics", "calor" to "heat",
        "rayos" to "rays", "marineros" to "mariners", "cardenales" to "cardinals", "tigres" to "tigers",
        "nacionales" to "nationals", "bravos" to "braves", "mellizos" to "twins", "reales" to "royals",
        "astros" to "astros", "dodgers" to "dodgers"
    )

    /** The team said, best first (the order of [teams] breaks a tie: the bigger leagues first). */
    fun find(spoken: String, teams: List<SportsTeam>): SportsTeam? = ranked(spoken, teams).firstOrNull()

    fun ranked(spoken: String, teams: List<SportsTeam>): List<SportsTeam> {
        val said = english(VoiceCommands.plain(spoken))
        if (said.length < 3) return emptyList()
        return teams.mapIndexedNotNull { index, team ->
            val score = score(said, team)
            if (score > 0) Triple(team, score, index) else null
        }.sortedWith(compareByDescending<Triple<SportsTeam, Int, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
    }

    private fun english(said: String): String {
        SPANISH[said]?.let { return it }
        return SPANISH.entries.fold(said) { acc, (es, en) -> if (acc.endsWith(" $es")) acc.removeSuffix(es) + en else acc }
    }

    private fun score(said: String, team: SportsTeam): Int {
        val full = VoiceCommands.plain(team.name)
        if (full.isEmpty()) return 0
        if (said == full) return 100
        val words = full.split(' ')
        val nicknames = buildList {
            add(words.last())
            if (words.size >= 3) add(words.takeLast(2).joinToString(" "))
            // "Tigres del Licey", "Leones del Escogido": the words around "del".
            val del = words.indexOf("del")
            if (del > 0) {
                add(words.take(del).joinToString(" "))
                add(words.drop(del + 1).joinToString(" "))
            }
            // "Real Madrid", "Inter Miami CF": the name without "CF"/"FC".
            val core = words.filter { it !in setOf("fc", "cf", "sc", "afc") }
            if (core.size in 1 until words.size) add(core.joinToString(" "))
        }.filter { it.length >= 3 }
        if (said in nicknames) return 90
        if (said.endsWith(" $full") || full.endsWith(" $said") && said.split(' ').size >= 2) return 80
        team.shortName?.let { if (VoiceCommands.plain(it) == said && said.length >= 3) return 60 }
        return 0
    }
}

/**
 * RCTV (owner, 23 Dec 2026, voice: "pon Home Alone 2", "pon Shrek", "play John Wick"): which of
 * TMDB's movies and series is the one said: its name exactly, or its name and what follows ("Home
 * Alone 2: Lost in New York"); a number said must be in it ("Shrek 2" is never "Shrek"); among
 * several, the best known.
 */
object VoiceTitles {
    data class Candidate(val title: String?, val originalTitle: String?, val votes: Int)

    private val ROMAN = mapOf("ii" to "2", "iii" to "3", "iv" to "4", "v" to "5", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9", "x" to "10")

    /** The best of [candidates] for [spoken] (index into the list), or null when none is it. */
    fun best(spoken: String, candidates: List<Candidate>): Int? {
        val said = comparable(spoken)
        if (said.isEmpty()) return null
        val number = said.split(' ').lastOrNull()?.takeIf { it.all(Char::isDigit) }
        return candidates.indices
            .map { i -> i to score(said, number, candidates[i]) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    private fun score(said: String, number: String?, candidate: Candidate): Int {
        val names = listOfNotNull(candidate.title, candidate.originalTitle).map(::comparable).filter { it.isNotEmpty() }
        if (names.isEmpty()) return 0
        val match = names.maxOf { name ->
            when {
                number != null && number !in name.split(' ') -> 0
                name == said -> 1000
                name.startsWith("$said ") -> 800
                " $name ".contains(" $said ") -> 500
                else -> 0
            }
        }
        if (match == 0) return 0
        // The best known wins among the same kind of match (up to 200 more).
        return match + (candidate.votes.coerceIn(0, 20_000) / 100)
    }

    /** Plain words, numbers as digits ("Rocky II" → "rocky 2"), no "the"/"a" in front. */
    fun comparable(text: String): String {
        val words = VoiceCommands.plain(text).split(' ').filter { it.isNotEmpty() }.map { ROMAN[it] ?: it }
        return words.dropWhile { it in setOf("the", "a", "an", "el", "la", "los", "las") }.joinToString(" ")
    }
}

/**
 * RCTV (owner, 23 Dec 2026, voice: "pon Jesse Watters" while it's on): a show on now on the Guide,
 * by its name ("Jesse Watters" is "Jesse Watters Primetime").
 */
object VoiceShows {
    fun matches(spoken: String, programTitle: String): Boolean {
        val said = VoiceTitles.comparable(spoken)
        val title = VoiceTitles.comparable(programTitle)
        if (said.length < 4 || title.isEmpty()) return false
        return title == said || title.startsWith("$said ")
    }
}
