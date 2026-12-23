package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.core.util.PooledRegex

import com.nuvio.tv.domain.model.Stream

/*
 * RCTV Smart Scraper: what a stream is (read from its release name and what its addon says about
 * it), whether it's the title asked for, and how good a choice it is for this person, this device
 * and this connection. Where a stream comes from (its addon, its debrid service) is known here only
 * to rank and group; the app never shows it.
 */

/** A picture's height, as releases name it ("4K", "UHD", "3840x2160" are all 2160p). */
enum class VideoResolution(val level: Int, val label: String) {
    UHD_2160(5, "4K"),
    QHD_1440(4, "2K"),
    FHD_1080(3, "1080p"),
    HD_720(2, "720p"),
    /** 480p/576p. */
    SD(1, "SD"),
    /** 360p and lower. */
    LOW(0, "360p"),
    UNKNOWN(-1, "");

    val isKnown: Boolean get() = this != UNKNOWN

    companion object {
        fun ofHeight(height: Int): VideoResolution = when {
            height >= 2000 -> UHD_2160
            height >= 1400 -> QHD_1440
            height >= 1000 -> FHD_1080
            height >= 700 -> HD_720
            height >= 450 -> SD
            height > 0 -> LOW
            else -> UNKNOWN
        }

        fun ofLevel(level: Int): VideoResolution = entries.firstOrNull { it.level == level } ?: UNKNOWN
    }
}

/** Where the release was taken from, best first. CAM, TS, TC and screeners are never offered. */
enum class ReleaseSource(val label: String, val isLowQuality: Boolean = false) {
    REMUX("Remux"),
    BLURAY("BluRay"),
    WEB_DL("WEB-DL"),
    WEBRIP("WEBRip"),
    HDTV("HDTV"),
    DVD("DVD"),
    SCREENER("SCR", isLowQuality = true),
    TELECINE("TC", isLowQuality = true),
    TELESYNC("TS", isLowQuality = true),
    CAM("CAM", isLowQuality = true),
    UNKNOWN("")
}

enum class VideoCodec(val label: String) {
    HEVC("HEVC"),
    AV1("AV1"),
    AVC("H.264"),
    VP9("VP9"),
    LEGACY("XviD"),
    UNKNOWN("")
}

enum class HdrFormat(val label: String) {
    DOLBY_VISION("Dolby Vision"),
    HDR10_PLUS("HDR10+"),
    HDR10("HDR10"),
    HDR("HDR"),
    HLG("HLG"),
    SDR("SDR")
}

/** An audio track's format; Atmos is told apart on its own (TrueHD Atmos, DDP Atmos...). */
enum class AudioCodec(val label: String, val shortLabel: String) {
    TRUEHD("Dolby TrueHD", "TrueHD"),
    DTS_X("DTS:X", "DTS:X"),
    DTS_HD_MA("DTS-HD MA", "DTS-HD MA"),
    DTS_HD("DTS-HD", "DTS-HD"),
    DDP("Dolby Digital Plus", "DDP"),
    DTS("DTS", "DTS"),
    DD("Dolby Digital", "DD"),
    LPCM("LPCM", "LPCM"),
    FLAC("FLAC", "FLAC"),
    AAC("AAC", "AAC"),
    OPUS("Opus", "Opus"),
    MP3("MP3", "MP3"),
    UNKNOWN("", "")
}

enum class AudioChannels(val label: String, val count: Int) {
    CH_7_1("7.1", 8),
    CH_5_1("5.1", 6),
    CH_2_0("2.0", 2),
    CH_1_0("1.0", 1),
    UNKNOWN("", 0)
}

/**
 * The audio languages the player offers: English first, then Spanish (like Disney+, only the
 * audio changes, never the movie).
 */
enum class AudioLanguage(val code: String, val nativeName: String) {
    ENGLISH("en", "English"),
    SPANISH("es", "Español");

    companion object {
        /** "en", "eng", "en-US" → English; "es", "spa", "es-419", "lat" → Spanish; anything else null. */
        fun ofCode(code: String?): AudioLanguage? {
            val base = code?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_') ?: return null
            return when (base) {
                "en", "eng" -> ENGLISH
                "es", "spa", "esp", "lat", "la" -> SPANISH
                else -> null
            }
        }
    }
}

/** How sure the parser is of each thing it read (0 = not found: UNKNOWN; 1 = said plainly by the addon). */
data class FieldConfidence(
    val title: Float = 0f,
    val year: Float = 0f,
    val episode: Float = 0f,
    val resolution: Float = 0f,
    val source: Float = 0f,
    val codec: Float = 0f,
    val hdr: Float = 0f,
    val audio: Float = 0f,
    val channels: Float = 0f,
    val size: Float = 0f
) {
    /** All of them together (what a stream's metadata is worth overall). */
    val overall: Float
        get() = (title + year + episode + resolution + codec + hdr + audio + size) / 8f
}

/**
 * What a release is, read from its name and its addon's words: anything not found stays unknown
 * (null, empty or UNKNOWN), never guessed.
 */
data class ParsedRelease(
    val releaseName: String? = null,
    val title: String? = null,
    val year: Int? = null,
    val seasons: List<Int> = emptyList(),
    val episodes: List<Int> = emptyList(),
    val isSeasonPack: Boolean = false,
    val resolution: VideoResolution = VideoResolution.UNKNOWN,
    val source: ReleaseSource = ReleaseSource.UNKNOWN,
    val codec: VideoCodec = VideoCodec.UNKNOWN,
    val hdr: Set<HdrFormat> = emptySet(),
    val audioCodec: AudioCodec = AudioCodec.UNKNOWN,
    val channels: AudioChannels = AudioChannels.UNKNOWN,
    val atmos: Boolean = false,
    val imax: Boolean = false,
    val is3d: Boolean = false,
    val tenBit: Boolean = false,
    val sizeBytes: Long? = null,
    /** True when [sizeBytes] is the whole season pack's, not the episode's. */
    val sizeIsPack: Boolean = false,
    val languages: List<String> = emptyList(),
    /** The audio languages the release says it has (its words, its flags); empty when it says none. */
    val audioLanguages: Set<AudioLanguage> = emptySet(),
    val confidence: FieldConfidence = FieldConfidence(),
    /** RCTV: an Extended or Director's Cut version (it plays from the movie's Extras); NONE: the regular one. */
    val edition: ReleaseEdition = ReleaseEdition.NONE,
    /**
     * RCTV: the episodes the file's own name says it has ("S03E11-E12": 11 and 12), whatever the
     * addon said it is; empty when its name says none.
     */
    val fileEpisodes: List<Int> = emptyList(),
    /** RCTV: the file's own name says it has both parts ("Part 1 & 2", "Partes 1 y 2"). */
    val bothParts: Boolean = false,
    /** RCTV: audio languages other than English and Spanish it says ("Rus", 🇷🇺): see [ForeignLanguage]. */
    val otherLanguages: Set<String> = emptySet(),
    /** RCTV: of [otherLanguages], the ones a flag or a dubbing group says (not a word in a title). */
    val otherLanguagesMarked: Set<String> = emptySet(),
    /** RCTV: languages of the other scripts it's named in (Chinese characters: "zh"). */
    val foreignScript: Set<String> = emptySet(),
    /** RCTV: another language's subtitles burned into the picture ("中英双字", "CHS", "HC"). */
    val foreignBurnedSubs: Boolean = false,
    /** RCTV: "Dual Audio", "MULTi" (not "Multi Subs"): it carries its original audio too. */
    val multiAudio: Boolean = false
) {
    val hasEpisodeInfo: Boolean get() = seasons.isNotEmpty() || episodes.isNotEmpty()
    val sizeGb: Double? get() = sizeBytes?.let { it / BYTES_PER_GB }

    companion object {
        const val BYTES_PER_GB = 1_073_741_824.0
    }
}

/**
 * Which addon family a stream came from (only to rank, group and learn; never shown). RCTV: AIO
 * Stream (Main, IMAX, Extended, Dubbed), Torrentio (one per debrid service), LatinoDebrid and Addon
 * LATAM (Spanish), a local plugin (All-in-One-Nuvio), anything else.
 */
enum class ProviderFamily { AIOSTREAMS, TORRENTIO, LATINODEBRID, LATAM, PLUGIN, OTHER }

/** The AIOStreams setups the person runs (each its own addon). */
enum class ProviderVariant { MAIN, IMAX, EXTENDED, DUBBED, NONE }

/** The debrid service a stream plays through. */
enum class DebridService { REAL_DEBRID, TORBOX, PREMIUMIZE, ALL_DEBRID, DEBRID_LINK, OTHER, NONE }

/** Whether the file is ready on the debrid service (plays at once) or would have to be fetched first. */
enum class CacheState { CACHED, UNCACHED, UNKNOWN }

data class ProviderIdentity(
    /** The addon's name as installed: the key its reliability is kept under. */
    val key: String,
    val family: ProviderFamily,
    val variant: ProviderVariant = ProviderVariant.NONE,
    val debrid: DebridService = DebridService.NONE
)

/** A stream read and normalized by its provider's adapter: every provider's look the same here. */
data class NormalizedSource(
    val stream: Stream,
    val provider: ProviderIdentity,
    val release: ParsedRelease,
    val cache: CacheState,
    val infoHash: String?,
    val fileIdx: Int?,
    /** A stream that can't play here (a web page, no link at all). */
    val isPlayable: Boolean,
    /** Played from a torrent on this device (no debrid in between). */
    val isPeerToPeer: Boolean,
    /** Languages its provider is known for (LatinoDebrid: Spanish), whatever the release says. */
    val providerLanguages: Set<AudioLanguage> = emptySet()
) {
    /**
     * Its audio languages: what the release or its provider says; when neither says any, the
     * title's own language (an untagged release is in the original audio), else English.
     */
    fun audioLanguages(originalLanguage: AudioLanguage?): Set<AudioLanguage> {
        val said = release.audioLanguages + providerLanguages
        return said.ifEmpty { setOf(originalLanguage ?: AudioLanguage.ENGLISH) }
    }

    /** From one of the Spanish servers (LatinoDebrid, Addon LATAM). */
    val isSpanishServer: Boolean
        get() = provider.family == ProviderFamily.LATINODEBRID || provider.family == ProviderFamily.LATAM

    /**
     * RCTV: a source that names a movie by its Spanish title (a Spanish server, AIOStreams' dubbed
     * setup): found by the movie's id, so another name than the English one can still be it.
     */
    val namesInSpanish: Boolean
        get() = isSpanishServer || (provider.family == ProviderFamily.AIOSTREAMS && provider.variant == ProviderVariant.DUBBED)

    /**
     * RCTV (owner's rule): the only sources the Smart Scraper and Auto Stream use. Ready on a debrid
     * service (it plays at once), or a link of the Spanish servers, which aren't debrid. Never one
     * the debrid service would have to download first, a torrent to fetch on the device, or any other
     * link (a plugin's, a site's).
     */
    val isInstantOrSpanishServer: Boolean
        get() = when (cache) {
            CacheState.CACHED -> true
            CacheState.UNCACHED -> false
            CacheState.UNKNOWN -> isSpanishServer && isPlayable && !isPeerToPeer && stream.getStreamUrl() != null
        }
}

/** RCTV: a movie's version beyond the regular one. [key]: how it travels between screens. */
enum class ReleaseEdition(val key: String) {
    NONE("none"),
    EXTENDED("extended"),
    DIRECTORS_CUT("directors_cut");

    companion object {
        /** The version [key] names; null for none or the regular one. */
        fun ofKey(key: String?): ReleaseEdition? =
            entries.firstOrNull { it.key == key?.trim() }?.takeIf { it != NONE }
    }
}

/**
 * RCTV: the version this file is of [request]'s movie: its [ParsedRelease.edition], unless that word
 * is the movie's own title's ("Extended Family" is the regular version of itself).
 */
fun ParsedRelease.editionFor(request: SmartSourceRequest): ReleaseEdition {
    if (edition == ReleaseEdition.NONE) return ReleaseEdition.NONE
    val title = TitleMatcher.normalize(request.title.orEmpty())
    val word = if (edition == ReleaseEdition.EXTENDED) "extend" else "director"
    return if (word in title) ReleaseEdition.NONE else edition
}

/** The title the person asked for, as the app knows it (TMDB/IMDb metadata). */
data class SmartSourceRequest(
    val title: String?,
    val alternateTitles: List<String> = emptyList(),
    val year: Int?,
    val isSeries: Boolean,
    val season: Int? = null,
    val episode: Int? = null,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    /** The movie's or episode's length: tells a file's bitrate from its size. */
    val runtimeMinutes: Int? = null,
    /**
     * The other numbers [episode] goes by (a cartoon's halves TMDB numbers apart that IMDb and the
     * addons tell as one episode): a file named by any of them is this episode too.
     */
    val equivalentEpisodes: Set<Int> = emptySet(),
    /** The audio wanted (the language chosen in the player last); null: no preference. */
    val preferredLanguage: AudioLanguage? = null,
    /** The title's own language, when it's English or Spanish. */
    val originalLanguage: AudioLanguage? = null,
    /**
     * RCTV: the title's own language as TMDB says it, any one ("it", "ko"): an Italian movie gets
     * its Italian releases when there's nothing in English or Spanish ([ForeignLanguage]).
     */
    val originalLanguageCode: String? = null,
    /**
     * RCTV: only this version of the movie (chosen in its Extras); null: the regular one first, an
     * Extended or Director's Cut only when there's no other.
     */
    val edition: ReleaseEdition? = null
) {
    val isEpisode: Boolean get() = isSeries && season != null && episode != null

    companion object {
        /** Nothing known about the title: streams are only ranked, never checked against it. */
        val UNKNOWN = SmartSourceRequest(title = null, year = null, isSeries = false)

        private val YEAR = PooledRegex("(?:19|20)\\d{2}")

        /** "2022", "2008-2013", "2008–" → 2008/2022 (the first year in it). */
        fun yearOf(text: String?): Int? = text?.let { YEAR.find(it)?.value?.toIntOrNull() }
    }
}

/** How a release's title stands against the one asked for. */
enum class TitleMatch(val confidence: Float) {
    EXACT(1f),
    NORMALIZED(0.95f),
    ALIAS(0.9f),
    PARTIAL(0.75f),
    UNKNOWN(0.6f),
    MISMATCH(0.45f)
}

/** Why a stream isn't offered among the smart sources (or at all). */
enum class RejectReason(val removesFromAll: Boolean, val description: String) {
    /** Another title with no year or episode to tell: kept among all sources (it may be a localized name), never a smart one. */
    WRONG_TITLE(false, "Wrong title"),
    WRONG_YEAR(true, "Year mismatch"),
    WRONG_TYPE(true, "Wrong media type"),
    WRONG_SEASON(true, "Wrong season"),
    WRONG_EPISODE(true, "Wrong episode"),
    LOW_RESOLUTION(false, "Below the minimum resolution"),
    LOW_QUALITY_SOURCE(false, "CAM/TS/TC release"),
    TOO_LARGE(false, "Maximum size exceeded"),
    SEASON_PACK_TOO_LARGE(false, "Season pack, not an episode source"),
    NOT_PLAYABLE(false, "Not playable here"),
    NOT_CACHED(false, "Not cached on the debrid service"),
    /** RCTV: not the version chosen (Extended, Director's Cut) in the movie's Extras. */
    WRONG_EDITION(true, "Another version of the movie"),
    /**
     * RCTV (owner's rule): a two-part episode's both parts in one file (bigger, and out of step with
     * the episode list): left out while there's a file with this episode alone.
     */
    BOTH_PARTS(true, "Both parts of a two-part episode in one file"),
    FILTERED(false, "Outside the chosen filters")
}

/** The informational tags on a smart source (they always tell the truth about its metadata). */
enum class SmartLabel {
    BEST_MATCH,
    BEST_4K,
    BEST_AUDIO,
    LOW_BANDWIDTH,
    FAST_SOURCE,
    IMAX,
    ATMOS,
    CHANNELS_7_1,
    CHANNELS_5_1
}

/** The parts of a stream's Smart Score, each 0..1. */
data class ScoreBreakdown(
    val metadata: Float,
    val video: Float,
    val audio: Float,
    val size: Float,
    val connection: Float,
    val sourceReliability: Float,
    val playbackReliability: Float
)

/** One stream, judged. */
data class ScoredSource(
    val source: NormalizedSource,
    val titleMatch: TitleMatch,
    val rejection: RejectReason?,
    val score: Int,
    val breakdown: ScoreBreakdown,
    /** The bitrate its size and the title's length give (Mbps); null when either is unknown. */
    val bitrateMbps: Double?,
    /** What it needs from the connection to play smoothly (Mbps), estimated from its bitrate or picture. */
    val requiredMbps: Double,
    /** Its audio languages (said, or the title's own when none is said). */
    val audioLanguages: Set<AudioLanguage> = emptySet()
) {
    val stream: Stream get() = source.stream
    val release: ParsedRelease get() = source.release
}

/** A release, once: the same file from several addons/services is one entry, its other copies kept to fall back on. */
data class SmartSourceEntry(
    val best: ScoredSource,
    val copies: List<ScoredSource>,
    val labels: List<SmartLabel>
) {
    val stream: Stream get() = best.stream
    /** How many addons/services offer this same file. */
    val copyCount: Int get() = 1 + copies.size
}

/** Everything the scraper made of a title's streams. */
data class SmartSourcesResult(
    /** The best practical choices, best first, each release once. */
    val smart: List<SmartSourceEntry>,
    /** Every stream that is the right title (the person can still pick any of them), in Smart order. */
    val all: List<ScoredSource>,
    /** What was left out entirely (wrong title, year, season or episode), for the logs. */
    val rejected: List<ScoredSource>,
    /** Smart's order, with every copy after its release: what to try, one after another, if one fails. */
    val fallbackChain: List<Stream>
) {
    companion object {
        val EMPTY = SmartSourcesResult(emptyList(), emptyList(), emptyList(), emptyList())
    }
}
