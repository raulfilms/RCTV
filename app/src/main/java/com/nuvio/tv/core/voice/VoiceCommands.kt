package com.nuvio.tv.core.voice

import java.text.Normalizer

/**
 * RCTV (owner, 23 Dec 2026): the remote's microphone button inside RCTV is the app's, not Google's,
 * and does what's said ("go to Fox News", "pon Home Alone 2", "record the Saints"). Built hidden
 * first (owner: "construirlo, pero escondido"); on from Beta 1.19.3 (owner, 23 Dec 2026, 5:28 PM:
 * "activa para esta beta lo de los keyplays y el micrófono"). Off again from 19.5 (owner, 25 Dec 2026,
 * 1:43 AM, after trying it on his Mi Box: "Quítame la función del micrófono, porque el micrófono no
 * sirve. No coge las cosas"): the remote's button is Google's again, no "RCTV Mic Button" in the TV's
 * Accessibility and no message asking for it. The code stays, off, for the redesign.
 */
object VoiceControl {
    /** On: the button is RCTV's inside the app (off: it stays Google's and nothing of this runs). */
    const val ENABLED = false
}

/** "Go to / play / put on / pon" put something on; "record / graba" only record. */
enum class VoiceVerb { PLAY, RECORD }

/**
 * What was said: [verb] and what it's about ([target], plain lowercase words, numbers as digits).
 * [isThis]: "this" / "esto" (what's playing). [isGame]: "the Saints game" / "el juego de los Saints".
 * [channelNumber]: "channel 206" / "canal 206".
 */
data class VoiceCommand(
    val verb: VoiceVerb,
    val target: String,
    val isThis: Boolean = false,
    val isGame: Boolean = false,
    val channelNumber: String? = null
)

/** Reads what was heard (English, Spanish or both mixed) into a [VoiceCommand]. Pure: tested. */
object VoiceCommands {

    // Longest first: "put on" before "put", "pon el canal" before "pon".
    private val RECORD_WORDS = listOf(
        "please record", "can you record", "start recording", "record", "grabame", "grabar", "graba", "grabe"
    )
    private val PLAY_WORDS = listOf(
        "i want to watch", "quiero ver", "switch to", "change to", "tune to", "go to", "put on",
        "cambia para", "cambia al", "cambia a", "vete a", "ve al", "ve a", "llevame a", "ponme", "poner",
        "pon", "put", "play", "watch", "open", "abre", "ver"
    )
    private val LEADING_FILLER = listOf("hey", "ok", "okay", "oye", "please", "por favor", "can you", "puedes")
    private val TRAILING_FILLER = listOf("please", "por favor", "now", "ahora", "ahora mismo", "right now")
    private val ARTICLES = setOf("the", "el", "la", "los", "las", "a", "al", "un", "una", "del", "de")
    private val THIS = setOf(
        "this", "this show", "this game", "this channel", "what i m watching", "what im watching",
        "esto", "este", "esta", "este show", "este juego", "este programa", "lo que estoy viendo", "eso"
    )
    private val GAME_WORDS = setOf("game", "juego", "partido", "match")

    /** Numbers said as words at the end ("Shrek dos", "Toy Story three"): never "one" ("Rogue One"). */
    private val NUMBER_WORDS = mapOf(
        "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6", "seven" to "7",
        "eight" to "8", "nine" to "9", "ten" to "10",
        "dos" to "2", "tres" to "3", "cuatro" to "4", "cinco" to "5", "seis" to "6", "siete" to "7",
        "ocho" to "8", "nueve" to "9", "diez" to "10"
    )

    fun parse(heard: String): VoiceCommand? {
        var text = plain(heard)
        if (text.isEmpty()) return null
        text = dropLeading(text, LEADING_FILLER)
        text = dropTrailing(text, TRAILING_FILLER)
        val record = RECORD_WORDS.firstOrNull { startsWithWords(text, it) }
        val play = if (record == null) PLAY_WORDS.firstOrNull { startsWithWords(text, it) } else null
        val verb = if (record != null) VoiceVerb.RECORD else VoiceVerb.PLAY
        val said = record ?: play
        if (said != null) text = text.removePrefix(said).trim()
        // "channel 206" / "canal 206".
        Regex("^(?:the |el )?(?:channel|canal|channel number|canal numero) (\\d{1,5})$").find(text)?.let {
            return VoiceCommand(verb, it.groupValues[1], channelNumber = it.groupValues[1])
        }
        if (text.isEmpty()) return null
        if (text in THIS || dropArticles(text) in THIS) return VoiceCommand(verb, text, isThis = true)
        var words = text.split(' ').filter { it.isNotEmpty() }
        // "in Spanish" / "en español" at the end: not part of the name.
        words = dropTail(words, listOf(listOf("in", "spanish"), listOf("en", "espanol"), listOf("in", "english"), listOf("en", "ingles")))
        // "the Saints game", "el juego de los Saints", "el partido del Real Madrid".
        var isGame = false
        if (words.size > 1 && words.last() in GAME_WORDS) {
            isGame = true
            words = words.dropLast(1)
        }
        val firstReal = words.indexOfFirst { it !in ARTICLES }
        if (firstReal >= 0 && words[firstReal] in GAME_WORDS && words.size > firstReal + 1) {
            isGame = true
            words = words.drop(firstReal + 1)
        }
        // "canal Fox News" / "channel ESPN": the name.
        if (words.firstOrNull() in setOf("canal", "channel") && words.size > 1) words = words.drop(1)
        words = words.dropWhile { it in ARTICLES }
        if (words.isEmpty()) return null
        // "part two" / "parte dos" and a number said as a word at the end.
        val last = words.last()
        NUMBER_WORDS[last]?.let { digit ->
            words = words.dropLast(1)
            if (words.lastOrNull() in setOf("part", "parte")) words = words.dropLast(1)
            words = words + digit
        }
        val target = words.joinToString(" ").trim()
        if (target.isEmpty()) return null
        return VoiceCommand(verb, target, isGame = isGame)
    }

    /** Lowercase, no accents or signs ("¡Pon Telemundo!" → "pon telemundo", "I'm" → "i m"). */
    fun plain(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private fun startsWithWords(text: String, words: String): Boolean = text == words || text.startsWith("$words ")

    private fun dropLeading(text: String, fillers: List<String>): String {
        var out = text
        var changed = true
        while (changed) {
            changed = false
            for (f in fillers) if (out.startsWith("$f ")) {
                out = out.removePrefix("$f ").trim()
                changed = true
            }
        }
        return out
    }

    private fun dropTrailing(text: String, fillers: List<String>): String {
        var out = text
        var changed = true
        while (changed) {
            changed = false
            for (f in fillers) if (out.endsWith(" $f")) {
                out = out.removeSuffix(" $f").trim()
                changed = true
            }
        }
        return out
    }

    private fun dropArticles(text: String): String = text.split(' ').dropWhile { it in ARTICLES }.joinToString(" ")

    private fun dropTail(words: List<String>, tails: List<List<String>>): List<String> {
        for (tail in tails) if (words.size > tail.size && words.takeLast(tail.size) == tail) return words.dropLast(tail.size)
        return words
    }
}
