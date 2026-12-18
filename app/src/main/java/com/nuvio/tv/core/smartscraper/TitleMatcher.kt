package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.core.util.FastText

/**
 * Whether a release's title is the one asked for: the same words ("The Batman"), the same once
 * punctuation, articles and numbering are set aside ("Mission: Impossible – Part One" /
 * "Mission.Impossible.Part.1"), another of its names (a localized title), one inside the other, or
 * another title altogether. The year and the season/episode are checked by [SmartScoreEngine].
 */
object TitleMatcher {

    fun match(releaseTitle: String?, request: SmartSourceRequest): TitleMatch {
        val wanted = request.title?.takeIf { it.isNotBlank() } ?: return TitleMatch.UNKNOWN
        val found = releaseTitle?.takeIf { it.isNotBlank() } ?: return TitleMatch.UNKNOWN
        val foundNormal = normalize(found)
        if (foundNormal.isEmpty()) return TitleMatch.UNKNOWN
        val wantedNormal = normalize(wanted)
        if (foundNormal == wantedNormal) return TitleMatch.EXACT
        val foundLoose = loose(found)
        if (foundLoose.isNotEmpty() && foundLoose == loose(wanted)) return TitleMatch.NORMALIZED
        for (alias in request.alternateTitles) {
            if (alias.isBlank()) continue
            if (normalize(alias) == foundNormal || (foundLoose.isNotEmpty() && loose(alias) == foundLoose)) return TitleMatch.ALIAS
        }
        val candidates = listOf(wanted) + request.alternateTitles
        if (candidates.any { contains(loose(it), foundLoose) || contains(foundLoose, loose(it)) }) return TitleMatch.PARTIAL
        return TitleMatch.MISMATCH
    }

    /**
     * RCTV (owner's rule): a series' release whose title holds the one asked for, or is held in it
     * ([TitleMatch.PARTIAL]), is another show when the words that differ come after it: a spin-off
     * ("Below Deck" for "Below", "NCIS: Los Angeles" for "NCIS", "Daredevil: Born Again" for
     * "Daredevil") or the show it comes from ("NCIS" for "NCIS: Los Angeles"). Words before it are
     * its brand ("Marvel's Daredevil", "Star Wars: Andor" / "Andor"); a country, a number or an
     * episode's words after it are the same show ("The Office US", "Show Episode 4", "Frieren - 05").
     */
    fun anotherShow(releaseTitle: String?, request: SmartSourceRequest): Boolean {
        val found = releaseTitle?.let(::wordsOf)?.takeIf { it.isNotEmpty() } ?: return false
        val names = (listOfNotNull(request.title) + request.alternateTitles).map(::wordsOf).filter { it.isNotEmpty() }
        if (names.isEmpty()) return false
        return names.none { wanted -> sameShow(found, wanted) }
    }

    /**
     * RCTV (owner's rule: "The Beast" is The Beast, never "Heart of the Beast", never "Beast"; it
     * can't happen again): a movie's release is the one asked for only when its title is this
     * one's word for word, articles included (accents, signs, "&"/"and" and numbers written as
     * words aside: "Mission Impossible Part One" is "Mission: Impossible – Part 1"). A version's
     * words after it are the same movie ("The Beast Extended Cut", "The Beast IMAX Edition"), and
     * either name of an "AKA" release counts ("La Bestia AKA The Beast").
     */
    fun sameMovieTitle(releaseTitle: String?, request: SmartSourceRequest): Boolean {
        val found = releaseTitle?.takeIf { it.isNotBlank() } ?: return false
        val names = movieNames(request)
        if (names.isEmpty()) return false
        return akaParts(found).any { part ->
            val words = movieWords(part)
            words.isNotEmpty() && names.any { name -> words == name || editionAfter(words, name) }
        }
    }

    /**
     * RCTV: a Spanish server's name of the movie asked for (it finds the movie by its id and names
     * it in Spanish): another name altogether ("La bestia", "Batman: El caballero de la noche"), this
     * one without its article ("Batman" for "The Batman"), or this one with Spanish words before or
     * after it ("Frozen: Una aventura congelada", "La bestia - The Beast"). Never this title with
     * other words around it that aren't Spanish ("Heart of the Beast", "The Beast Within").
     */
    fun spanishNameOf(releaseTitle: String?, request: SmartSourceRequest, match: TitleMatch): Boolean {
        if (match != TitleMatch.PARTIAL) return true
        val found = releaseTitle?.let(::movieWords)?.takeIf { it.isNotEmpty() } ?: return false
        val names = movieNames(request).flatMap { name ->
            listOf(name, name.dropWhile { it in ARTICLES }).filter { it.isNotEmpty() }
        }
        return names.any { name ->
            if (found.size <= name.size) return@any false
            val rest = when {
                found.subList(0, name.size) == name -> found.drop(name.size)
                found.subList(found.size - name.size, found.size) == name -> found.dropLast(name.size)
                else -> return@any false
            }
            rest.any { it in SPANISH_WORDS }
        }
    }

    /**
     * RCTV: a word of the movie asked for is in the release's title ("Beasts" and "Heart of the
     * Beast" for "The Beast"; not "La bête" or "Gisaengchung"). A name with none of its words is
     * another language's name of it; one with some is another title like it.
     */
    fun sharesWords(releaseTitle: String?, request: SmartSourceRequest): Boolean {
        val found = releaseTitle?.let(::keyWords)?.takeIf { it.isNotEmpty() } ?: return false
        return (listOfNotNull(request.title) + request.alternateTitles).any { name -> keyWords(name).any { it in found } }
    }

    /**
     * RCTV (owner, Dec 17 2026: "El Señor de los Cielos" played "El Genio de los Deseos"): the show
     * has a Spanish name and the release's title is another Spanish name, so another show. A
     * Spanish server calls a show by its Spanish name, and this one already is. A release named in
     * another language ("Lord of the Skies") isn't caught here.
     */
    fun anotherSpanishShow(releaseTitle: String?, request: SmartSourceRequest): Boolean {
        val found = releaseTitle?.takeIf { it.isNotBlank() } ?: return false
        if (!isSpanishName(found)) return false
        return (listOfNotNull(request.title) + request.alternateTitles).any(::isSpanishName)
    }

    /** Two or more different little Spanish words ("El Señor de los Cielos"); "La La Land" or "El Camino" isn't. */
    private fun isSpanishName(text: String): Boolean =
        normalize(text).split(' ').filter { it in SPANISH_WORDS }.toSet().size >= 2

    /** The movie's names ([SmartSourceRequest.title] and its others) as [movieWords]. */
    private fun movieNames(request: SmartSourceRequest): List<List<String>> =
        (listOfNotNull(request.title) + request.alternateTitles).map(::movieWords).filter { it.isNotEmpty() }

    /** [normalize]d words, articles kept, without "and", numbers as digits ("The Matrix Part II" → the matrix part 2). */
    private fun movieWords(text: String): List<String> =
        normalize(text).split(' ')
            .filter { it.isNotEmpty() && it != "and" && it != "y" }
            .map { ROMAN[it] ?: NUMBER_WORDS[it] ?: it }

    /** "La Bestia AKA The Beast" → "La Bestia", "The Beast"; a name without "AKA", itself. */
    private fun akaParts(title: String): List<String> {
        val words = normalize(title).split(' ').filter { it.isNotEmpty() }
        if ("aka" !in words) return listOf(title)
        val parts = ArrayList<String>()
        var current = ArrayList<String>()
        for (word in words) {
            if (word == "aka") {
                if (current.isNotEmpty()) parts += current.joinToString(" ")
                current = ArrayList()
            } else {
                current += word
            }
        }
        if (current.isNotEmpty()) parts += current.joinToString(" ")
        return parts
    }

    /**
     * [found] is [name] and a version's words after it ("extended cut", "imax edition", "25th
     * anniversary edition"), or its first part's ("Dune Part One" is Dune of 2021, "It Chapter
     * One" is It: named so once the second came; "Part Two" never is).
     */
    private fun editionAfter(found: List<String>, name: List<String>): Boolean {
        if (found.size <= name.size || found.subList(0, name.size) != name) return false
        var after = found.drop(name.size)
        if (after.size >= 2 && after[0] in PART_WORDS && (after[1] == "1" || after[1] == "i")) {
            after = after.drop(2)
            if (after.isEmpty()) return true
        }
        return after.all { it in EDITION_WORDS || ORDINAL.matches(it) } && after.any { it in EDITION_MARKS }
    }

    /** The words that tell a title apart (three letters or more, not an article, "of", a number...), "beasts" as "beast". */
    private fun keyWords(text: String): Set<String> =
        normalize(text).split(' ')
            .filter { it.length >= 3 && it !in ARTICLES && it !in COMMON_WORDS && !it.all(Char::isDigit) && it !in ROMAN }
            .map { if (it.length > 4 && it.endsWith('s')) it.dropLast(1) else it }
            .toSet()

    private fun sameShow(found: List<String>, wanted: List<String>): Boolean {
        if (found == wanted) return true
        val inFound = indexOf(found, wanted)
        if (inFound >= 0) return found.drop(inFound + wanted.size).all(::sameShowWord)
        val inWanted = indexOf(wanted, found)
        if (inWanted >= 0) return wanted.drop(inWanted + found.size).all(::sameShowWord)
        // Neither holds the other word for word: nothing here to tell them apart.
        return true
    }

    private fun sameShowWord(word: String): Boolean =
        word in COUNTRIES || word in EPISODE_WORDS || word.all(Char::isDigit)

    private fun wordsOf(text: String): List<String> = loose(text).split(' ').filter { it.isNotEmpty() }

    private fun indexOf(outer: List<String>, inner: List<String>): Int {
        if (inner.isEmpty() || inner.size > outer.size) return -1
        for (start in 0..outer.size - inner.size) {
            if (outer.subList(start, start + inner.size) == inner) return start
        }
        return -1
    }

    private val COUNTRIES = setOf("us", "usa", "uk", "au", "nz", "ca")
    private val EPISODE_WORDS = setOf(
        "episode", "ep", "episodio", "capitulo", "cap", "chapter", "part", "parte",
        "season", "temporada", "series", "serie", "vol", "volume", "complete", "completa"
    )

    /**
     * "Squidward's  Tiki-Land!" → "squidwards tiki land"; "Amélie & Co" → "amelie and co". RCTV
     * (MEM-07): without regular expressions (it runs for every source, each time the list changes;
     * see [FastText]), the same as
     * `NFD.replace("\p{Mn}+", "").lowercase().replace("&", " and ").replace("['’`´]", "")
     * .replace("[^\p{L}\p{N}]+", " ").replace("\s+", " ").trim()`.
     */
    fun normalize(text: String): String =
        FastText.letterDigitWords(text.replace("&", " and ").filterNot { it in APOSTROPHES })

    /** [normalize]d, without articles and "and", numbers as digits ("the matrix part ii" → "matrix part 2"). */
    fun loose(text: String): String =
        normalize(text).split(' ')
            .filter { it.isNotEmpty() && it !in ARTICLES && it != "and" && it != "y" }
            .map { ROMAN[it] ?: NUMBER_WORDS[it] ?: it }
            .joinToString(" ")

    /** [inner]'s words, in order, inside [outer]'s (a whole word at least three letters long). */
    private fun contains(outer: String, inner: String): Boolean {
        if (inner.length < 3 || outer.length <= inner.length) return false
        return " $outer ".contains(" $inner ")
    }

    private const val APOSTROPHES = "'’`´"
    private val ARTICLES = setOf("the", "a", "an", "el", "la", "los", "las", "le", "les", "der", "die", "das", "il", "lo", "o", "os", "as")
    private val ROMAN = mapOf("ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9")
    private val NUMBER_WORDS = mapOf(
        "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
        "uno" to "1", "dos" to "2", "tres" to "3", "cuatro" to "4", "cinco" to "5"
    )
    /** A version's words after a movie's title; one of [EDITION_MARKS] must be among them. */
    private val EDITION_WORDS = setOf(
        "extended", "extendida", "extendido", "edition", "edicion", "cut", "director", "directors",
        "version", "del", "unrated", "uncut", "remastered", "remasterizada", "remasterizado", "restored",
        "theatrical", "imax", "special", "ultimate", "collectors", "anniversary", "criterion", "final",
        "open", "matte", "enhanced", "expanded"
    )
    /** The words that make words after a title a version's ("special" alone, "final" alone aren't). */
    private val EDITION_MARKS = setOf(
        "extended", "extendida", "extendido", "edition", "edicion", "cut", "director", "directors", "unrated", "uncut",
        "remastered", "remasterizada", "remasterizado", "restored", "theatrical", "imax", "criterion", "matte"
    )
    private val ORDINAL = Regex("\\d+(st|nd|rd|th)")
    private val PART_WORDS = setOf("part", "chapter", "vol", "volume", "parte", "capitulo")
    /** Spanish words a Spanish name of a movie has and an English title doesn't. */
    private val SPANISH_WORDS = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "y", "en", "con", "para",
        "por", "al", "que", "su", "sus", "mi", "tu", "lo", "se", "sin", "como", "mas", "muy", "nuestro",
        "nuestra", "entre", "hacia", "desde", "hasta", "sobre", "contra", "otra", "otro", "parte"
    )
    /** Words too common to tell two titles apart. */
    private val COMMON_WORDS = setOf("and", "of", "in", "on", "to", "for", "with", "from", "at", "by", "part", "movie", "film")
}
