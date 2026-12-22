package com.nuvio.tv.core.cloud

import java.text.Normalizer
import java.util.Locale

/**
 * RCTV (owner, 22 Dec 2026: "Treehouse Masters… lo añado a mi Real-Debrid y RCTV sigue diciendo que no
 * hay links… si está en mi nube, RCTV tiene que encontrarlo"): which file of the account's debrid cloud
 * (Real-Debrid, TorBox, Premiumize) is a movie or an episode, by its name: the title first ("The Office
 * US" is "The Office"; "Lost in Space" is never "Lost"), then the episode (S01E01, 1x01, "Season 1
 * Episode 1", S01.E01, or a season pack's "E01" / "01 - …"), a movie's year (±1). Only videos: never a
 * sample, a trailer, an extra or subtitles.
 */
object CloudTitleMatcher {

    data class Wanted(
        /** The title's names (TMDB's English and original): any of them. */
        val names: List<String>,
        val year: Int?,
        val season: Int?,
        val episode: Int?
    ) {
        val isEpisode: Boolean get() = season != null && episode != null
        internal val keys: List<String> = names.map { key(it) }.filter { it.length >= 2 }
            .flatMap { k -> listOfNotNull(k, k.removePrefix("the ").takeIf { it != k && it.length >= 3 }) }
            .distinct()
    }

    private val VIDEO = setOf("mkv", "mp4", "avi", "m4v", "mov", "ts", "m2ts", "webm", "wmv", "mpg", "mpeg")
    private val NOT_THE_VIDEO = Regex("(?<![a-z0-9])(sample|trailer|extras?|featurettes?|behind the scenes|deleted scenes|bonus)(?![a-z0-9])")
    private val TAG_PREFIX = Regex("^(\\[[^]]*]|\\([^)]*\\)|www [a-z0-9 ]+ (com|org|net|to|me)|[a-z0-9]+ (com|org|net|to))\\s*")
    private val SKIPPABLE = Regex("^((19|20)\\d\\d|us|uk|au|ca|nz)\\b\\s*")
    private val FULL_EPISODE = Regex("^s(\\d{1,2}) ?e(\\d{1,3})\\b|^(\\d{1,2})x(\\d{2,3})\\b|^season (\\d{1,2}) episode (\\d{1,3})\\b")
    private val ANY_FULL_EPISODE = Regex("(?<![a-z0-9])(?:s(\\d{1,2}) ?e(\\d{1,3})|(\\d{1,2})x(\\d{2,3})|season (\\d{1,2}) episode (\\d{1,3}))(?![0-9])")
    private val SEASONS = Regex("(?<![a-z0-9])(?:s|season |seasons )(\\d{1,2})(?:(?: ?(?:-|to|and) ?s?(\\d{1,2})))?(?![0-9])")
    private val EPISODE_ONLY = Regex("(?<![a-z0-9])(?:e|ep|episode )(\\d{1,3})(?![0-9])")
    private val LEADING_NUMBER = Regex("^(\\d{1,3})(?![0-9])")
    private val YEAR = Regex("(?<![0-9])(19\\d\\d|20\\d\\d)(?![0-9])")
    private val MOVIE_NEXT = Regex("^((19|20)\\d\\d|2160p|1080p|720p|480p|4k|uhd|hdr|bluray|blu ray|bdrip|brrip|web|webrip|web dl|hdtv|dvdrip|remux|imax|extended|unrated|directors cut|proper|repack|multi|dual)\\b")

    /** Lower case, no accents, words only ("Treehouse.Masters.S01E01" → "treehouse masters s01e01"). */
    fun key(text: String): String {
        val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain.lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace("'", "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }

    /** A video file (not a sample, trailer, extra or subtitles). */
    fun isVideo(path: String): Boolean {
        val name = path.substringAfterLast('/')
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return extension in VIDEO && !NOT_THE_VIDEO.containsMatchIn(key(path))
    }

    /** What's after the title at the start of [text] (a release's or folder's name), or null. */
    internal fun afterTitle(text: String, wanted: Wanted): String? {
        var name = key(text)
        while (true) {
            val stripped = TAG_PREFIX.replace(name, "")
            if (stripped == name) break
            name = stripped
        }
        for (k in wanted.keys) {
            if (name == k) return ""
            if (name.startsWith("$k ")) {
                var rest = name.substring(k.length).trim()
                while (true) {
                    val skipped = SKIPPABLE.replace(rest, "")
                    if (skipped == rest) break
                    rest = skipped
                }
                return rest
            }
        }
        return null
    }

    private val SEASONS_FIRST = Regex("^(?:s|season |seasons )(\\d{1,2})(?: ?(?:-|to|and) ?s?(\\d{1,2}))?(?![0-9])")

    /** A torrent or folder named [name] may hold the wanted title (its name starts with it). */
    fun mayHold(name: String, wanted: Wanted): Boolean {
        val base = withoutExtension(name)
        val rest = afterTitle(base, wanted) ?: return false
        if (!wanted.isEpisode) return movieFits(base, rest, wanted)
        if (rest.isEmpty() || rest.startsWith("complete")) return true
        FULL_EPISODE.find(rest)?.let { return episodeOf(it)?.first == wanted.season }
        SEASONS_FIRST.find(rest)?.let { return seasonCovers(it, wanted.season!!) }
        // Every season ("Treehouse Masters 720p HDTV"): its files say which.
        return MOVIE_NEXT.containsMatchIn(rest)
    }

    private fun withoutExtension(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return if (extension in VIDEO || extension in setOf("srt", "sub", "idx", "nfo", "txt")) name.substringBeforeLast('.') else name
    }

    private fun movieFits(name: String, rest: String, wanted: Wanted): Boolean {
        if (ANY_FULL_EPISODE.containsMatchIn(key(name))) return false
        if (rest.isNotEmpty() && !MOVIE_NEXT.containsMatchIn(rest)) return false
        val year = wanted.year ?: return true
        val found = YEAR.findAll(key(name)).map { it.value.toInt() }.toList()
        return found.isEmpty() || found.any { kotlin.math.abs(it - year) <= 1 }
    }

    private fun episodeOf(match: MatchResult): Pair<Int, Int>? {
        val g = match.groupValues
        return when {
            g[1].isNotEmpty() -> g[1].toInt() to g[2].toInt()
            g[3].isNotEmpty() -> g[3].toInt() to g[4].toInt()
            g[5].isNotEmpty() -> g[5].toInt() to g[6].toInt()
            else -> null
        }
    }

    private fun seasonCovers(match: MatchResult, season: Int): Boolean {
        val from = match.groupValues[1].toIntOrNull() ?: return false
        val to = match.groupValues[2].toIntOrNull() ?: from
        return season in from..maxOf(from, to)
    }

    /**
     * Whether [path] (a file, with its folders) inside the torrent or folder [holder] is the wanted
     * movie or episode.
     */
    fun isTheOne(holder: String, path: String, wanted: Wanted): Boolean {
        if (!isVideo(path)) return false
        val fileBase = withoutExtension(path.substringAfterLast('/'))
        val holderFits = mayHold(holder, wanted)
        val fileRest = afterTitle(fileBase, wanted)
        if (!wanted.isEpisode) {
            return if (fileRest != null) movieFits(fileBase, fileRest, wanted) else holderFits
        }
        val fileKey = key(fileBase)
        // The file says its season and episode: they're the wanted ones, and the title is right (the
        // file's own name starts with it, or the pack it's in is the show's).
        ANY_FULL_EPISODE.find(fileKey)?.let { match ->
            val (s, e) = episodeOf(match) ?: return false
            if (s != wanted.season || e != wanted.episode) return false
            return (fileRest != null && FULL_EPISODE.find(fileRest) != null) || holderFits
        }
        // A season pack's file ("E01", "Episode 1", "01 - Twenty Ton Texas Treehouse"): its season
        // from the folders' or the torrent's name.
        if (!holderFits) return false
        val folders = key(holder + " " + path.substringBeforeLast('/', ""))
        val season = SEASONS.findAll(folders).firstOrNull()
        if (season != null && !seasonCovers(season, wanted.season!!)) return false
        val rest = fileRest ?: fileKey
        val episode = EPISODE_ONLY.find(rest)?.groupValues?.get(1)?.toIntOrNull()
            ?: LEADING_NUMBER.find(rest)?.groupValues?.get(1)?.toIntOrNull()
        return episode == wanted.episode
    }
}
