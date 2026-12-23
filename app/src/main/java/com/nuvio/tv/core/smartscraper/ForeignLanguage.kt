package com.nuvio.tv.core.smartscraper

/**
 * RCTV (owner, 22 Dec 2026, after Line of Fire chose a Chinese release with Chinese subtitles burned
 * into the picture: "no escoja ni enseñe las versiones con nombre en chino, subtítulos chinos pegados o
 * doblaje en ruso, a menos que también tengan audio en inglés… Solamente inglés y español, más nada…
 * si la película es italiana y no hay más nada, pues ahí sí"):
 *
 * - a release whose audio is only another language (a Russian dub, a French one) is neither chosen
 *   nor shown; one that also has English or Spanish (or says Dual/Multi) still is;
 * - a release with another language's subtitles burned in, or named in another script (Chinese,
 *   Japanese, Korean, Cyrillic...), never is;
 * - a title whose own language is another one (an Italian movie) gets its own-language releases
 *   only when there's nothing in English or Spanish.
 *
 * What a release says is read once, by [ReleaseParser] ([detect]); [keep] is applied where sources
 * are ranked, listed or chosen (the sources screen, Auto Stream, the player's list, Extras).
 */
object ForeignLanguage {

    enum class Verdict { CLEAN, ORIGINAL_ONLY, BLOCKED }

    /** What a release's names and text say: other audio languages, scripts, burned-in subtitles. */
    data class Detected(
        val audio: Set<String> = emptySet(),
        /** Of [audio], the ones a flag or a dubbing group says (not a word a title could have). */
        val marked: Set<String> = emptySet(),
        val script: Set<String> = emptySet(),
        val burnedSubs: Boolean = false,
        /** "Dual Audio", "MULTi" (not "Multi Subs"): it carries its original audio too. */
        val multiAudio: Boolean = false
    )

    fun detect(text: String): Detected {
        if (text.isBlank()) return Detected()
        // A language said of the subtitles ("Subs: French, German") isn't the audio's.
        val audioText = SUBTITLE_PART.replace(text, " ")
        val marked = buildSet {
            for ((pattern, code) in DUB_GROUPS) if (pattern.containsMatchIn(text)) add(code)
            FLAG.findAll(audioText).forEach { match ->
                val country = match.value.codePoints().toArray()
                    .joinToString("") { (it - 0x1F1E6 + 'A'.code).toChar().toString() }
                if (country !in ENGLISH_OR_SPANISH_FLAGS) add(FLAG_LANGUAGE[country] ?: country.lowercase())
            }
        }
        val audio = marked + namedIn(audioText)
        return Detected(
            audio = audio, marked = marked,
            script = scriptsIn(text), burnedSubs = BURNED_SUBS.containsMatchIn(text),
            multiAudio = MULTI_AUDIO.containsMatchIn(text)
        )
    }

    /** Languages [text] names in words ("Rus", "Italian"). */
    fun namedIn(text: String?): Set<String> {
        if (text.isNullOrBlank()) return emptySet()
        return buildSet { for ((pattern, code) in AUDIO_WORDS) if (pattern.containsMatchIn(text)) add(code) }
    }

    /** Languages written in [text]'s own scripts (Han → zh, Kana → ja, Hangul → ko, Cyrillic → ru...). */
    fun scriptsIn(text: String): Set<String> {
        val out = HashSet<String>(2)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp < 0x0370) continue
            val code = when (runCatching { Character.UnicodeScript.of(cp) }.getOrNull()) {
                Character.UnicodeScript.HAN -> "zh"
                Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> "ja"
                Character.UnicodeScript.HANGUL -> "ko"
                Character.UnicodeScript.CYRILLIC -> "ru"
                Character.UnicodeScript.ARABIC -> "ar"
                Character.UnicodeScript.HEBREW -> "he"
                Character.UnicodeScript.GREEK -> "el"
                Character.UnicodeScript.THAI -> "th"
                Character.UnicodeScript.DEVANAGARI -> "hi"
                Character.UnicodeScript.TAMIL -> "ta"
                Character.UnicodeScript.TELUGU -> "te"
                Character.UnicodeScript.MALAYALAM -> "ml"
                Character.UnicodeScript.KANNADA -> "kn"
                Character.UnicodeScript.BENGALI -> "bn"
                else -> null
            } ?: continue
            out += code
        }
        // Japanese is written with Han too: Kana says it's Japanese.
        if ("ja" in out) out -= "zh"
        return out
    }

    /** [source] for [request]: fine, only when nothing else is ([Verdict.ORIGINAL_ONLY]), or never. */
    fun verdict(source: NormalizedSource, request: SmartSourceRequest): Verdict =
        verdict(source, request, titleLanguages(request))

    /**
     * A language the title itself names ("The Italian Job", "Russian Doll", "My Big Fat Greek
     * Wedding") isn't what its releases are dubbed in: only a flag or a dubbing group says so then.
     */
    private fun titleLanguages(request: SmartSourceRequest): Set<String> =
        (listOfNotNull(request.title) + request.alternateTitles).flatMapTo(HashSet()) { namedIn(it) }

    private fun verdict(source: NormalizedSource, request: SmartSourceRequest, titleLanguages: Set<String>): Verdict {
        val release = source.release
        val other = if (titleLanguages.isEmpty()) release.otherLanguages
        else release.otherLanguages.filterTo(HashSet()) { it !in titleLanguages || it in release.otherLanguagesMarked }
        if (other.isEmpty() && release.foreignScript.isEmpty() && !release.foreignBurnedSubs) {
            return Verdict.CLEAN
        }
        val said = release.audioLanguages + source.providerLanguages
        val englishOrSpanish = AudioLanguage.ENGLISH in said || AudioLanguage.SPANISH in said || release.multiAudio
        // Another language among English or Spanish (a dual-audio file): its English plays.
        if (englishOrSpanish && release.foreignScript.isEmpty() && !release.foreignBurnedSubs) return Verdict.CLEAN
        val original = originalCode(request)
        if (original != null && original !in ENGLISH_OR_SPANISH_CODES &&
            (original in other || original in release.foreignScript)
        ) return Verdict.ORIGINAL_ONLY
        return Verdict.BLOCKED
    }

    /**
     * The sources RCTV may show or choose: the clean ones; when there's none, the title's own
     * language (an Italian movie in Italian); never another language's.
     */
    fun keep(sources: List<NormalizedSource>, request: SmartSourceRequest): List<NormalizedSource> {
        if (sources.isEmpty()) return sources
        val titleLanguages = titleLanguages(request)
        val verdicts = sources.map { it to verdict(it, request, titleLanguages) }
        if (verdicts.all { it.second == Verdict.CLEAN }) return sources
        val clean = verdicts.filter { it.second == Verdict.CLEAN }.map { it.first }
        if (clean.isNotEmpty()) return clean
        return verdicts.filter { it.second == Verdict.ORIGINAL_ONLY }.map { it.first }
    }

    private fun originalCode(request: SmartSourceRequest): String? =
        (request.originalLanguageCode ?: request.originalLanguage?.code)
            ?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')
            ?.let { ISO3_TO_2[it] ?: it }
            ?.takeIf { it.isNotEmpty() }

    // ==================================================================== Patterns

    private const val B = "(?<![\\p{L}\\p{N}])"
    private const val E = "(?![\\p{L}\\p{N}])"
    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val ENGLISH_OR_SPANISH_CODES = setOf("en", "es")

    /** English and Spanish flags (as [ReleaseParser] reads them). */
    private val ENGLISH_OR_SPANISH_FLAGS = setOf(
        "US", "GB", "CA", "AU", "NZ", "IE",
        "MX", "ES", "AR", "CO", "CL", "PE", "VE", "UY", "PY", "BO", "EC", "GT", "HN", "SV", "NI", "CR", "PA", "DO", "CU", "PR"
    )

    private val FLAG = Regex("[\\x{1F1E6}-\\x{1F1FF}]{2}")

    private val FLAG_LANGUAGE = mapOf(
        "RU" to "ru", "UA" to "uk", "BY" to "ru", "KZ" to "ru",
        "CN" to "zh", "TW" to "zh", "HK" to "zh", "SG" to "zh",
        "JP" to "ja", "KR" to "ko", "IN" to "hi", "PK" to "ur", "BD" to "bn",
        "FR" to "fr", "BE" to "fr", "CH" to "de", "DE" to "de", "AT" to "de",
        "IT" to "it", "PT" to "pt", "BR" to "pt", "PL" to "pl", "TR" to "tr",
        "NL" to "nl", "SE" to "sv", "NO" to "no", "DK" to "da", "FI" to "fi", "IS" to "is",
        "CZ" to "cs", "SK" to "sk", "HU" to "hu", "RO" to "ro", "BG" to "bg", "GR" to "el",
        "RS" to "sr", "HR" to "hr", "SI" to "sl", "LT" to "lt", "LV" to "lv", "EE" to "et",
        "IL" to "he", "SA" to "ar", "AE" to "ar", "EG" to "ar", "IR" to "fa",
        "TH" to "th", "VN" to "vi", "ID" to "id", "MY" to "ms", "PH" to "tl"
    )

    private val ISO3_TO_2 = mapOf(
        "eng" to "en", "spa" to "es", "ita" to "it", "fra" to "fr", "fre" to "fr", "deu" to "de", "ger" to "de",
        "jpn" to "ja", "kor" to "ko", "zho" to "zh", "chi" to "zh", "rus" to "ru", "por" to "pt", "hin" to "hi"
    )

    /** Words a release uses for its audio's language (only clear ones: no "fin", "dan", "por"). */
    private val AUDIO_WORDS: List<Pair<Regex, String>> = listOf(
        rx("$B(rus|russian|rudub|ru[ .-]?dub|dub[ .-]?ru)$E") to "ru",
        rx("$B(ukr|ukrainian)$E") to "uk",
        rx("$B(chinese|mandarin|cantonese)$E") to "zh",
        rx("$B(japanese|jap|jpn)$E") to "ja",
        rx("$B(korean)$E") to "ko",
        rx("$B(hindi)$E") to "hi",
        rx("$B(tamil)$E") to "ta",
        rx("$B(telugu)$E") to "te",
        rx("$B(malayalam)$E") to "ml",
        rx("$B(kannada)$E") to "kn",
        rx("$B(bengali)$E") to "bn",
        rx("$B(french|truefrench|vff|vfq|vf2|vfi)$E") to "fr",
        rx("$B(german|deutsch)$E") to "de",
        rx("$B(italian|ita)$E") to "it",
        rx("$B(portuguese|dublado|pt[ .-]?br)$E") to "pt",
        rx("$B(polish|pldub|lektor)$E") to "pl",
        rx("$B(turkish)$E") to "tr",
        rx("$B(dutch|flemish)$E") to "nl",
        rx("$B(swedish)$E") to "sv",
        rx("$B(norwegian)$E") to "no",
        rx("$B(danish)$E") to "da",
        rx("$B(finnish)$E") to "fi",
        rx("$B(czech)$E") to "cs",
        rx("$B(hungarian)$E") to "hu",
        rx("$B(romanian)$E") to "ro",
        rx("$B(greek)$E") to "el",
        rx("$B(arabic)$E") to "ar",
        rx("$B(hebrew)$E") to "he",
        rx("$B(thai)$E") to "th",
        rx("$B(vietnamese)$E") to "vi",
        rx("$B(persian|farsi)$E") to "fa"
    )

    /** Groups known for dubbing in another language (their files have only that audio). */
    private val DUB_GROUPS: List<Pair<Regex, String>> = listOf(
        rx("$B(coldfilm|lostfilm|newstudio|hdrezka|rezka|jaskier|ultradox|baibako|alexfilm|novamedia|kerob|ideafilm|kubik ?v ?kube|amedia|gears ?media)$E") to "ru"
    )

    /** "Subs: French, German", "Subtitulado en…": the rest of that part says the subtitles. */
    private val SUBTITLE_PART = rx("$B(subs?|subtitles?|subtitled|subbed|subt[ií]tulos?|subtitulado|sous[ .-]?titres?|vostfr|multisubs?)$E[^\\n/|]{0,80}")

    /** Several audio tracks ("Dual Audio", "MULTi", "Dual Latino"); "Multi Subs" is subtitles. */
    private val MULTI_AUDIO = rx("$B(dual|multi)(?![ .-]?(subs?|subtitles?|subbed)$E)$E")

    /** Another language's subtitles burned into the picture. */
    private val BURNED_SUBS = rx(
        "$B(hardsubs?|hard[ .-]subs?|hardsubbed|hardcoded|hc|korsub|kor[ .-]subs?|chs|cht|vostfr)$E|中字|双字|中英|英中|简繁|简体|繁体|字幕|内嵌"
    )
}
