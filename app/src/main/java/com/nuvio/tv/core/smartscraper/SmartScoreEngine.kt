package com.nuvio.tv.core.smartscraper

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The Smart Scraper's ranking: every stream of a title is checked against the title asked for
 * (wrong title, year, season or episode is left out), kept from the smart sources when it breaks a
 * hard rule (under 720p, CAM/TS/TC, over 8 GB (more for a movie over 2 hours), can't play), and given a Smart Score from its
 * metadata, picture, sound, size, the connection, its provider's reliability and how it plays.
 * The same file from several providers is one smart source, its copies kept to fall back on.
 * Nothing here is shown as it is: the UI shows what a source is, never where it comes from.
 */
object SmartScoreEngine {

    fun rank(
        sources: List<NormalizedSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext = SmartRankingContext.DEFAULT,
        listLanguage: AudioLanguage? = null
    ): SmartSourcesResult {
        // RCTV (owner, 22 Dec 2026): only English and Spanish (see ForeignLanguage).
        val sources = ForeignLanguage.keep(sources, request)
        if (sources.isEmpty()) return SmartSourcesResult.EMPTY
        val judged = bothPartsOnlyWhenAlone(sources.map { judge(it, request, context) })
        val (rejected, kept) = judged.partition { it.rejection?.removesFromAll == true }
        val ordered = kept.sortedWith(SMART_ORDER)
        // RCTV (owner's rule): nothing within the size limit: the title's bigger files are offered
        // anyway (a long movie may only come in big files), rather than nothing.
        val eligible = wantedFirst(ordered.filter { it.rejection == null }.ifEmpty { ordered.filter { it.rejection == RejectReason.TOO_LARGE } }, request, context)
        val shown = if (listLanguage == null) eligible else listable(eligible, listLanguage, context)
        val groups = group(shown, context.config).take(context.config.maxSmartSources.coerceAtLeast(1))
        val smart = label(groups, context)
        val fallbackChain = smart.flatMap { entry -> listOf(entry.best.stream) + entry.copies.map { it.stream } }
        return SmartSourcesResult(smart = smart, all = ordered, rejected = rejected, fallbackChain = fallbackChain)
    }

    /**
     * RCTV (owner's rule), the sources screen: only the sources in [language] (a file with both
     * languages is in both lists; one that says none is in the title's own), and only the ones the
     * connection keeps up with (every one when none does). Never a pile of every source found.
     */
    fun listable(sources: List<ScoredSource>, language: AudioLanguage, context: SmartRankingContext): List<ScoredSource> {
        val inLanguage = sources.filter { language in it.audioLanguages }
        val keptUp = inLanguage.filter {
            AutoStreamEngine.fitsConnection(it.bitrateMbps ?: defaultMbps(it.release.resolution), context)
        }
        return keptUp.ifEmpty { inLanguage }
    }

    /**
     * RCTV: the sources screen's manual list before its filters: every source that passes the rules,
     * in [language] and within the connection ([listable]), one of each file.
     */
    fun manualBase(all: List<ScoredSource>, language: AudioLanguage, context: SmartRankingContext): List<ScoredSource> {
        val withinRules = all.filter { it.rejection == null }.ifEmpty { all.filter { it.rejection == RejectReason.TOO_LARGE } }
        val shown = listable(withinRules, language, context)
        return if (context.config.duplicateGrouping) shown.distinctBy { SourceProviderAdapters.releaseKey(it.source) } else shown
    }

    /** One stream checked and scored. */
    fun judge(source: NormalizedSource, request: SmartSourceRequest, context: SmartRankingContext): ScoredSource {
        val config = context.config
        val release = source.release
        val titleMatch = TitleMatcher.match(release.title, request)
        // RCTV: a featurette, a making-of, a trailer... isn't the movie or the episode.
        val metadata = if (ExtraContent.wordIn(source, request) != null) {
            MetadataCheck(0f, RejectReason.WRONG_TYPE)
        } else {
            checkMetadata(source, titleMatch, request, config).let { checked ->
                // RCTV: a cartoon told in halves: a file of another episode's halves isn't this one
                // (see EpisodeOrderRegistry.fileFits).
                if (checked.rejection == null && request.isEpisode && fitsAnotherEpisode(source, request)) {
                    MetadataCheck(0f, RejectReason.WRONG_EPISODE)
                } else if (checked.rejection == null && request.isEpisode && hasBothParts(release, request)) {
                    // RCTV (owner's rule): both parts of a two-part episode in one file.
                    MetadataCheck(checked.score, RejectReason.BOTH_PARTS)
                } else {
                    checked
                }
            }
        }
        val bitrate = bitrateOf(release, request)
        val required = (bitrate ?: defaultMbps(release.resolution)) * HEADROOM
        val rejection = metadata.rejection
            ?: RejectReason.WRONG_EDITION.takeIf { request.edition != null && release.editionFor(request) != request.edition }
            ?: qualityRejection(source, request, config)
        val breakdown = ScoreBreakdown(
            metadata = metadata.score,
            video = videoScore(release, bitrate, context),
            audio = audioScore(release, config),
            size = sizeScore(release, request, context),
            connection = connectionScore(required, context),
            sourceReliability = sourceReliabilityScore(source, context),
            playbackReliability = playbackReliabilityScore(source, context)
        )
        return ScoredSource(
            source = source,
            titleMatch = titleMatch,
            rejection = rejection,
            score = weighted(breakdown, config.weights),
            breakdown = breakdown,
            bitrateMbps = bitrate,
            requiredMbps = required,
            audioLanguages = source.audioLanguages(request.originalLanguage)
        )
    }

    // ==================================================================== Metadata (hard checks first)

    private data class MetadataCheck(val score: Float, val rejection: RejectReason?)

    /**
     * RCTV (owner's rule): the file has this episode and the next part too: its name lists another
     * episode with this one ("S03E11-E12", "S03E11E12"), or says both parts ("Part 1 & 2"). A
     * cartoon's halves told as one episode ([SmartSourceRequest.equivalentEpisodes]) aren't another.
     */
    fun hasBothParts(release: ParsedRelease, request: SmartSourceRequest): Boolean {
        val episode = request.episode ?: return false
        if (release.bothParts) return true
        val named = release.fileEpisodes
        if (named.size < 2) return false
        val same = request.equivalentEpisodes + episode
        if (named.none { it in same }) return false
        return named.any { it !in same }
    }

    /**
     * RCTV (owner's rule): a file with both parts of a two-part episode is left out while there's a
     * file of the title's that isn't (the one with this episode alone plays, in step with the episode
     * list); when it's all there is, it's offered rather than nothing.
     */
    fun bothPartsOnlyWhenAlone(judged: List<ScoredSource>): List<ScoredSource> {
        if (judged.none { it.rejection == RejectReason.BOTH_PARTS }) return judged
        if (judged.any { it.rejection?.removesFromAll != true }) return judged
        return judged.map { if (it.rejection == RejectReason.BOTH_PARTS) it.copy(rejection = null) else it }
    }

    /** RCTV: the file is another episode's of a cartoon told in halves (its name or its numbers say so). */
    private fun fitsAnotherEpisode(source: NormalizedSource, request: SmartSourceRequest): Boolean {
        val showId = request.imdbId?.takeIf { it.startsWith("tt") }
            ?: request.tmdbId?.let { "tmdb:" + it.removePrefix("tmdb:") }
            ?: return false
        val stream = source.stream
        val text = listOfNotNull(stream.behaviorHints?.filename, stream.title, stream.description, stream.name)
            .joinToString("\n")
        return com.nuvio.tv.core.imdb.EpisodeOrderRegistry.fileFits(
            showId, request.season, request.episode, source.release.episodes.toSet(), text
        ) == false
    }

    private fun checkMetadata(
        source: NormalizedSource,
        titleMatch: TitleMatch,
        request: SmartSourceRequest,
        config: SmartScraperConfig
    ): MetadataCheck {
        val release = source.release
        val title = titleMatch.confidence
        val wantedYear = request.year
        val foundYear = release.year
        if (!request.isSeries) {
            // A movie asked for: an episode or a season isn't it.
            if (release.seasons.isNotEmpty()) return MetadataCheck(0f, RejectReason.WRONG_TYPE)
            // RCTV: a movie of this year or last whose release doesn't say its year is most likely an
            // older one of the same name (The Odyssey of 2026, not of 1997): kept in the list, never
            // picked on its own.
            if (wantedYear != null && foundYear == null && wantedYear >= java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - 1) {
                return MetadataCheck(0.6f * title, RejectReason.WRONG_TITLE)
            }
            val year = when {
                wantedYear == null || foundYear == null -> 0.6f
                foundYear == wantedYear -> 1f
                abs(foundYear - wantedYear) <= config.yearTolerance -> 0.7f
                else -> return MetadataCheck(0f, RejectReason.WRONG_YEAR)
            }
            // RCTV (owner's rule: "The Beast" played "Heart of the Beast", both of 2026; "it can't
            // happen again"): the movie is only its own title, word for word, articles included
            // ("Beast" isn't "The Beast"); a version's words after it are the same movie ("Extended
            // Cut"). One title inside another ("Heart of the Beast", "The Dark Knight Rises",
            // "Spider-Man 2", "Dune" for "Dune: Part Two") never is, whatever its year. Another name
            // altogether is this movie only when its year is this one's exactly and it's another
            // language's name: a Spanish server's (it finds the movie by its id and names it in
            // Spanish: "La bestia", "Frozen: Una aventura congelada"), or one with no word of this
            // title ("La bête", "Gisaengchung"). Anything else is never played on its own.
            if (titleMatch != TitleMatch.UNKNOWN &&
                titleMatch != TitleMatch.EXACT &&
                !TitleMatcher.sameMovieTitle(release.title, request)
            ) {
                val otherLanguageName = wantedYear != null && foundYear == wantedYear && when {
                    source.namesInSpanish -> TitleMatcher.spanishNameOf(release.title, request, titleMatch)
                    else -> titleMatch == TitleMatch.MISMATCH && !TitleMatcher.sharesWords(release.title, request)
                }
                if (!otherLanguageName) return MetadataCheck(0.6f * title + 0.4f * year, RejectReason.WRONG_TITLE)
            }
            return MetadataCheck(0.6f * title + 0.4f * year, null)
        }

        // RCTV (owner's rule): a series is the series, as a movie is the movie.
        if (request.isEpisode) {
            // A movie's file (a year said, no season or episode, not a whole season): "Below" (2002)
            // the movie is never an episode of the series "Below".
            val saysEpisode = release.seasons.isNotEmpty() || release.episodes.isNotEmpty() || release.isSeasonPack
            if (!saysEpisode && foundYear != null) return MetadataCheck(0f, RejectReason.WRONG_TYPE)
        }
        if (wantedYear != null && foundYear != null) {
            // A show of the same name from before this one began is another show (Shōgun of 1980 for
            // the one of 2024); for its first season, so is one from after it began (a newer show of
            // its name). A later year is a later season's own.
            if (foundYear < wantedYear - config.yearTolerance) return MetadataCheck(0f, RejectReason.WRONG_YEAR)
            if (request.season == 1 && foundYear > wantedYear + config.yearTolerance) {
                return MetadataCheck(0.5f * title, RejectReason.WRONG_TITLE)
            }
        }
        // A spin-off or the show it comes from ("Below Deck" for "Below", "NCIS" for "NCIS: Los
        // Angeles"): kept in the list to choose by hand, never played on its own.
        if (titleMatch == TitleMatch.PARTIAL && TitleMatcher.anotherShow(release.title, request)) {
            return MetadataCheck(0.5f * title, RejectReason.WRONG_TITLE)
        }
        val year = when {
            wantedYear == null || foundYear == null -> 0.8f
            abs(foundYear - wantedYear) <= config.yearTolerance -> 1f
            else -> 0.5f
        }
        if (!request.isEpisode) return MetadataCheck(0.7f * title + 0.3f * year, null)
        val season = request.season!!
        val episode = request.episode!!
        val episodeScore = when {
            release.seasons.isNotEmpty() && release.episodes.isNotEmpty() -> {
                if (season !in release.seasons) return MetadataCheck(0f, RejectReason.WRONG_SEASON)
                if (episode !in release.episodes && release.episodes.none { it in request.equivalentEpisodes }) {
                    return MetadataCheck(0f, RejectReason.WRONG_EPISODE)
                }
                1f
            }
            release.isSeasonPack -> {
                if (release.seasons.isNotEmpty() && season !in release.seasons) {
                    return MetadataCheck(0f, RejectReason.WRONG_SEASON)
                }
                0.75f
            }
            // "Episode 14" with no season (or an absolute number): can't be checked.
            release.episodes.isNotEmpty() -> if (episode in release.episodes) 0.8f else 0.5f
            else -> 0.5f
        }
        val score = 0.35f * title + 0.15f * year + 0.5f * episodeScore
        // RCTV (owner, Dec 17 2026: "El Señor de los Cielos" S1 E1 played "El Genio de los Deseos"
        // S1 E1): another title is only this show when it can be another language's name of it. A
        // Spanish name for a show whose own name is Spanish is another show, whatever its episode:
        // kept in the list to choose by hand, never played on its own.
        if (titleMatch == TitleMatch.MISMATCH &&
            (episodeScore < 0.75f || TitleMatcher.anotherSpanishShow(release.title, request))
        ) {
            return MetadataCheck(score, RejectReason.WRONG_TITLE)
        }
        return MetadataCheck(score, null)
    }

    // ==================================================================== Hard rules (smart sources only)

    private fun qualityRejection(
        source: NormalizedSource,
        request: SmartSourceRequest,
        config: SmartScraperConfig
    ): RejectReason? {
        val release = source.release
        if (!source.isPlayable) return RejectReason.NOT_PLAYABLE
        // RCTV (owner's rule): ready on a debrid service, or a Spanish server's link; nothing to download.
        if (!source.isInstantOrSpanishServer) return RejectReason.NOT_CACHED
        if (release.source.isLowQuality) return RejectReason.LOW_QUALITY_SOURCE
        if (release.resolution.isKnown && release.resolution.level < config.minResolution.level) {
            return RejectReason.LOW_RESOLUTION
        }
        // RCTV: the limit grows with a long movie's length (a 2 h 45 min movie's 10 GB file is its own).
        val maxBytes = config.maxFileSizeBytesFor(request.runtimeMinutes, request.isSeries) ?: return null
        val size = release.sizeBytes ?: return null
        if (size <= maxBytes) return null
        // A whole season's pack is never an episode's source when it's bigger than the limit.
        return if (release.sizeIsPack && request.isEpisode) RejectReason.SEASON_PACK_TOO_LARGE else RejectReason.TOO_LARGE
    }

    // ==================================================================== Picture

    private fun videoScore(release: ParsedRelease, bitrate: Double?, context: SmartRankingContext): Float {
        val config = context.config
        val resolution = resolutionScore(release.resolution, context)
        val hdr = if (config.preferHdr) hdrScore(release.hdr, context.device) else 0.5f
        val codec = codecScore(release.codec, config, context.device)
        val source = sourceScore(release.source)
        val bitrateScore = bitrateScore(bitrate, release)
        var video = 0.55f * resolution + 0.15f * hdr + 0.10f * codec + 0.12f * source + 0.08f * bitrateScore
        if (release.imax && config.preferImax) video += 0.06f
        if (release.is3d) video -= 0.25f
        return video.coerceIn(0f, 1f)
    }

    /** The picture wanted: the preferred one, less on a slower connection or a smaller screen. */
    fun targetResolution(context: SmartRankingContext): VideoResolution {
        val config = context.config
        var target = config.preferredResolution.level
        if (config.connectionAware) {
            when (context.connection.profile) {
                ConnectionProfile.MEDIUM -> target = minOf(target, VideoResolution.FHD_1080.level)
                ConnectionProfile.SLOW -> target = minOf(target, VideoResolution.HD_720.level)
                else -> Unit
            }
        }
        if (context.device.isKnown && context.device.maxResolution.isKnown) {
            target = minOf(target, context.device.maxResolution.level)
        }
        return VideoResolution.ofLevel(target.coerceAtLeast(VideoResolution.HD_720.level))
    }

    private fun resolutionScore(resolution: VideoResolution, context: SmartRankingContext): Float {
        if (!resolution.isKnown) return 0.35f
        val difference = resolution.level - targetResolution(context).level
        return when {
            difference == 0 -> 1f
            difference < 0 -> BELOW_TARGET[minOf(-difference - 1, BELOW_TARGET.lastIndex)]
            else -> ABOVE_TARGET[minOf(difference - 1, ABOVE_TARGET.lastIndex)]
        }
    }

    /** Dolby Vision counts where the TV shows it; where it doesn't, a file with HDR10 too is the same as HDR10. */
    private fun hdrScore(hdr: Set<HdrFormat>, device: DeviceProfile): Float {
        if (hdr.isEmpty()) return 0.45f
        if (hdr == setOf(HdrFormat.SDR)) return if (device.isKnown && !device.supportsHdr10) 0.75f else 0.5f
        val dolbyVision = HdrFormat.DOLBY_VISION in hdr
        val hdr10Plus = HdrFormat.HDR10_PLUS in hdr
        val hdr10 = HdrFormat.HDR10 in hdr || HdrFormat.HDR in hdr || hdr10Plus
        val hdrDevice = !device.isKnown || device.supportsHdr10
        return when {
            dolbyVision && (device.supportsDolbyVision) -> 1f
            dolbyVision && !device.isKnown -> 0.92f
            dolbyVision && hdr10 -> if (hdrDevice) 0.88f else 0.4f
            dolbyVision -> 0.25f
            hdr10Plus -> if (device.supportsHdr10Plus) 0.95f else if (hdrDevice) 0.9f else 0.4f
            hdr10 -> if (hdrDevice) 0.9f else 0.4f
            HdrFormat.HLG in hdr -> if (!device.isKnown || device.supportsHlg) 0.8f else 0.4f
            else -> 0.45f
        }
    }

    private fun codecScore(codec: VideoCodec, config: SmartScraperConfig, device: DeviceProfile): Float = when (codec) {
        VideoCodec.HEVC -> if (config.preferHevc && device.hasHardwareHevc) 1f else 0.8f
        VideoCodec.AV1 -> when {
            device.hasHardwareAv1 -> 0.95f
            !device.isKnown -> 0.7f
            else -> 0.25f
        }
        VideoCodec.AVC -> 0.75f
        VideoCodec.VP9 -> 0.7f
        VideoCodec.LEGACY -> 0.2f
        VideoCodec.UNKNOWN -> 0.5f
    }

    private fun sourceScore(source: ReleaseSource): Float = when (source) {
        ReleaseSource.REMUX -> 1f
        ReleaseSource.BLURAY -> 0.95f
        ReleaseSource.WEB_DL -> 0.9f
        ReleaseSource.WEBRIP -> 0.75f
        ReleaseSource.HDTV -> 0.55f
        ReleaseSource.DVD -> 0.35f
        ReleaseSource.UNKNOWN -> 0.5f
        else -> 0f
    }

    /** A file's bitrate (Mbps) from its size and the title's length; null when either is unknown. */
    fun bitrateOf(release: ParsedRelease, request: SmartSourceRequest): Double? {
        val minutes = request.runtimeMinutes?.takeIf { it > 0 } ?: return null
        if (release.sizeIsPack) return null
        val bytes = release.sizeBytes ?: return null
        return bytes * 8.0 / (minutes * 60.0) / 1_000_000.0
    }

    /** A good bitrate for the picture: below it a file of that resolution looks worse. */
    private fun bitrateScore(bitrate: Double?, release: ParsedRelease): Float {
        bitrate ?: return 0.5f
        var reference = when (release.resolution) {
            VideoResolution.UHD_2160 -> 14.0
            VideoResolution.QHD_1440 -> 9.0
            VideoResolution.FHD_1080 -> 5.0
            VideoResolution.HD_720 -> 2.5
            VideoResolution.SD -> 1.2
            VideoResolution.LOW -> 0.6
            VideoResolution.UNKNOWN -> 5.0
        }
        when (release.codec) {
            VideoCodec.AVC, VideoCodec.LEGACY -> reference *= 1.6
            VideoCodec.AV1 -> reference *= 0.8
            else -> Unit
        }
        return (bitrate / reference).toFloat().coerceIn(0.15f, 1f)
    }

    /** What a file of this picture usually needs when its bitrate isn't known (Mbps). */
    fun defaultMbps(resolution: VideoResolution): Double = when (resolution) {
        VideoResolution.UHD_2160 -> 20.0
        VideoResolution.QHD_1440 -> 12.0
        VideoResolution.FHD_1080 -> 8.0
        VideoResolution.HD_720 -> 4.0
        VideoResolution.SD -> 2.0
        VideoResolution.LOW -> 1.0
        VideoResolution.UNKNOWN -> 8.0
    }

    // ==================================================================== Sound

    /** Atmos > TrueHD > DTS:X > DTS-HD MA > DDP > DTS > DD, then 7.1 > 5.1 > stereo. */
    private fun audioScore(release: ParsedRelease, config: SmartScraperConfig): Float {
        val codecBase = when (release.audioCodec) {
            AudioCodec.TRUEHD -> 0.9f
            AudioCodec.DTS_X -> 0.88f
            AudioCodec.DTS_HD_MA -> 0.84f
            AudioCodec.DTS_HD -> 0.78f
            AudioCodec.DDP -> 0.74f
            AudioCodec.LPCM -> 0.7f
            AudioCodec.FLAC -> 0.68f
            AudioCodec.DTS -> 0.66f
            AudioCodec.DD -> 0.6f
            AudioCodec.AAC, AudioCodec.OPUS -> 0.42f
            AudioCodec.MP3 -> 0.3f
            AudioCodec.UNKNOWN -> null
        }
        val channels = release.channels
        var audio = when {
            release.atmos && config.preferredAudio == PreferredAudio.ATMOS -> 1f
            release.atmos -> maxOf(codecBase ?: 0.74f, 0.8f)
            codecBase != null -> codecBase
            else -> when (channels) {
                AudioChannels.CH_7_1 -> 0.56f
                AudioChannels.CH_5_1 -> 0.5f
                AudioChannels.CH_2_0 -> 0.3f
                AudioChannels.CH_1_0 -> 0.2f
                AudioChannels.UNKNOWN -> 0.35f
            }
        }
        if (codecBase != null || release.atmos) {
            audio += when (channels) {
                AudioChannels.CH_7_1 -> 0.06f
                AudioChannels.CH_5_1 -> 0.03f
                AudioChannels.CH_2_0 -> -0.15f
                AudioChannels.CH_1_0 -> -0.25f
                AudioChannels.UNKNOWN -> 0f
            }
        }
        if (config.preferredAudio == PreferredAudio.SURROUND && channels.count >= AudioChannels.CH_5_1.count) audio += 0.05f
        if (config.preferredAudio == PreferredAudio.ANY) audio = 0.5f + (audio - 0.5f) * 0.4f
        if (channels != AudioChannels.UNKNOWN && channels.count < config.minAudioChannels.count) audio *= 0.7f
        return audio.coerceIn(0f, 1f)
    }

    // ==================================================================== Size

    /**
     * 6–8 GB is best for a movie (4–6 high, 2–4 moderate, under 2 lower); an episode's sizes are
     * in proportion to its length. Never "the smallest" or "the biggest": the most practical.
     */
    private fun sizeScore(release: ParsedRelease, request: SmartSourceRequest, context: SmartRankingContext): Float {
        val config = context.config
        val bytes = if (release.sizeIsPack && request.isEpisode) null else release.sizeBytes
        bytes ?: return 0.35f
        val gb = bytes / ParsedRelease.BYTES_PER_GB
        val scale = if (request.isSeries) {
            ((request.runtimeMinutes ?: SmartScraperConfig.DEFAULT_EPISODE_MINUTES).toDouble() /
                SmartScraperConfig.REFERENCE_RUNTIME_MINUTES).coerceIn(0.15, 1.0)
        } else {
            1.0
        }
        val preferredMin = config.preferredSizeMinGb * scale
        val preferredMax = config.preferredSizeMaxGb * scale
        val profile = if (config.connectionAware) context.connection.profile else ConnectionProfile.UNKNOWN
        return when (profile) {
            ConnectionProfile.SLOW -> when {
                gb <= 2 * scale -> 0.65f
                gb <= 4 * scale -> 1f
                gb <= 6 * scale -> 0.8f
                gb <= preferredMax -> 0.55f
                else -> 0.4f
            }
            ConnectionProfile.MEDIUM -> when {
                gb < 2 * scale -> 0.3f
                gb < 4 * scale -> 0.6f
                gb <= preferredMax -> 1f
                else -> 0.75f
            }
            else -> when {
                gb < 2 * scale -> 0.3f
                gb < 4 * scale -> 0.55f
                gb < preferredMin -> 0.8f
                gb <= preferredMax -> 1f
                else -> 0.85f
            }
        }
    }

    // ==================================================================== Connection, reliability

    private fun connectionScore(requiredMbps: Double, context: SmartRankingContext): Float {
        if (!context.config.connectionAware) return 0.6f
        val connection = context.connection
        val available = listOfNotNull(connection.availableMbps, connection.learnedMaxMbps).minOrNull()
        if (available != null && available > 0) {
            val ratio = available / requiredMbps
            return when {
                ratio >= 2.0 -> 1f
                ratio >= 1.4 -> 0.85f
                ratio >= 1.0 -> 0.6f
                ratio >= 0.7 -> 0.35f
                else -> 0.1f
            }
        }
        return when (connection.profile) {
            ConnectionProfile.FAST -> if (requiredMbps <= 60) 1f else 0.8f
            ConnectionProfile.MEDIUM -> when {
                requiredMbps <= 12 -> 1f
                requiredMbps <= 20 -> 0.7f
                else -> 0.4f
            }
            ConnectionProfile.SLOW -> when {
                requiredMbps <= 5 -> 1f
                requiredMbps <= 10 -> 0.6f
                else -> 0.25f
            }
            ConnectionProfile.UNKNOWN -> 0.6f
        }
    }

    private fun sourceReliabilityScore(source: NormalizedSource, context: SmartRankingContext): Float {
        val stats = context.providerStats[source.provider.key] ?: return 0.6f
        if (stats.samples < 1.0) return 0.6f
        val speed = stats.averageResponseMs?.let { ms ->
            when {
                ms <= 1500 -> 1.0
                ms >= 10_000 -> 0.2
                else -> 1.0 - (ms - 1500) / 8500 * 0.8
            }
        } ?: 0.6
        return (0.75 * stats.successRate + 0.25 * speed).toFloat().coerceIn(0f, 1f)
    }

    private fun playbackReliabilityScore(source: NormalizedSource, context: SmartRankingContext): Float {
        var score = when {
            !source.isPlayable -> 0f
            source.cache == CacheState.CACHED -> 1f
            source.cache == CacheState.UNCACHED -> 0.1f
            source.stream.debridCacheStatus?.state == com.nuvio.tv.domain.model.StreamDebridCacheState.CHECKING -> 0.5f
            source.isPeerToPeer -> 0.35f
            source.stream.getStreamUrl() != null -> 0.8f
            else -> 0.5f
        }
        if (SourceProviderAdapters.releaseKey(source) in context.failedReleaseKeys) score *= 0.2f
        return score
    }

    private fun weighted(breakdown: ScoreBreakdown, weights: SmartScoreWeights): Int {
        val sum = weights.metadata * breakdown.metadata +
            weights.video * breakdown.video +
            weights.audio * breakdown.audio +
            weights.size * breakdown.size +
            weights.connection * breakdown.connection +
            weights.sourceReliability * breakdown.sourceReliability +
            weights.playbackReliability * breakdown.playbackReliability
        return (sum / weights.total * 100f).roundToInt().coerceIn(0, 100)
    }

    // ==================================================================== The owner's rule

    /**
     * RCTV (owner's rule, 4-nov-2026; Auto Stream's too, see [AutoStreamEngine]): the wanted
     * resolutions (4K, 2K, 1080p, up to the TV's own) the connection keeps up with and the TV shows
     * as meant come first; a movie's own year's files (an episode's that say its season and episode)
     * and the ones big enough for its length first (as Auto Stream's); 5.1 or more before stereo, then the smallest file (files within
     * [AutoStreamConfig.sameSizeMargin] are the same size: the higher resolution first, then the
     * Smart Score). The rest (720p, unknown, too much for the connection) after them, by Smart Score.
     */
    private fun wantedFirst(
        sources: List<ScoredSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext
    ): List<ScoredSource> {
        val config = context.config.autoStream
        val (wanted, rest) = sources.partition { scored ->
            AutoStreamEngine.isWantedResolution(scored.release.resolution, context.device, config) &&
                AutoStreamEngine.tvCompatible(scored.release, context.device) &&
                scored.breakdown.connection >= CONNECTION_KEEPS_UP
        }
        if (wanted.isEmpty()) return sources
        fun sizeOf(scored: ScoredSource): Long? =
            if (scored.release.sizeIsPack && request.isEpisode) null else scored.release.sizeBytes
        val sizeGroup = java.util.IdentityHashMap<ScoredSource, Int>()
        var smallest = 0.0
        var index = -1
        wanted.filter { sizeOf(it) != null }.sortedBy { sizeOf(it) }.forEach { scored ->
            val size = sizeOf(scored)!!.toDouble()
            if (index < 0 || size > smallest * (1.0 + config.sameSizeMargin)) {
                smallest = size
                index++
            }
            sizeGroup[scored] = index
        }
        wanted.filter { sizeOf(it) == null }.forEach { sizeGroup[it] = Int.MAX_VALUE }
        val ordered = wanted.sortedWith(
            compareByDescending<ScoredSource> { AutoStreamEngine.identityConfirmed(it.release, request) }
                .thenByDescending { AutoStreamEngine.fullQuality(it.release, it.bitrateMbps, request) }
                .thenByDescending { if (it.release.channels.count >= AudioChannels.CH_5_1.count) 1 else 0 }
                .thenBy { sizeGroup.getValue(it) }
                .thenByDescending { it.release.resolution.level }
                .then(SMART_ORDER)
        )
        return ordered + rest
    }

    // ==================================================================== Duplicates, labels

    private fun group(sorted: List<ScoredSource>, config: SmartScraperConfig): List<List<ScoredSource>> {
        if (!config.duplicateGrouping) return sorted.map { listOf(it) }
        val byKey = LinkedHashMap<String, MutableList<ScoredSource>>()
        sorted.forEach { byKey.getOrPut(SourceProviderAdapters.releaseKey(it.source)) { mutableListOf() }.add(it) }
        return byKey.values.toList()
    }

    private fun label(groups: List<List<ScoredSource>>, context: SmartRankingContext): List<SmartSourceEntry> {
        if (groups.isEmpty()) return emptyList()
        val bests = groups.map { it.first() }
        val best4k = bests.indexOfFirst { it.release.resolution == VideoResolution.UHD_2160 }
        val bestAudio = bests.indices.maxByOrNull { bests[it].breakdown.audio }
            ?.takeIf { bests[it].breakdown.audio >= 0.74f }
        val lowBandwidth = bests.indexOfFirst {
            it.requiredMbps <= context.config.lowBandwidthMbps && it.release.resolution.level >= VideoResolution.HD_720.level
        }
        return groups.mapIndexed { index, members ->
            val best = members.first()
            val release = best.release
            val labels = buildList {
                if (index == 0) add(SmartLabel.BEST_MATCH)
                if (index == best4k && index != 0) add(SmartLabel.BEST_4K)
                if (index == bestAudio && index != 0) add(SmartLabel.BEST_AUDIO)
                if (index == lowBandwidth && index != 0) add(SmartLabel.LOW_BANDWIDTH)
                if (members.any { isFastSource(it, context) }) add(SmartLabel.FAST_SOURCE)
                addAll(attributeLabels(release))
            }
            SmartSourceEntry(best = best, copies = members.drop(1), labels = labels)
        }
    }

    /** The labels that only tell what a source is (IMAX, Atmos, 7.1, 5.1). */
    fun attributeLabels(release: ParsedRelease): List<SmartLabel> = buildList {
        if (release.imax) add(SmartLabel.IMAX)
        if (release.atmos) add(SmartLabel.ATMOS)
        when (release.channels) {
            AudioChannels.CH_7_1 -> add(SmartLabel.CHANNELS_7_1)
            AudioChannels.CH_5_1 -> add(SmartLabel.CHANNELS_5_1)
            else -> Unit
        }
    }

    /** A copy that's ready at once from a provider that has answered fast and reliably lately. */
    private fun isFastSource(source: ScoredSource, context: SmartRankingContext): Boolean {
        if (source.source.cache != CacheState.CACHED) return false
        val stats = context.providerStats[source.source.provider.key] ?: return false
        val responseMs = stats.averageResponseMs ?: return false
        return stats.samples >= 3 && stats.successRate >= 0.85 && responseMs <= 2_000
    }

    // ==================================================================== Manual mode

    /** The sources that fit the person's filters exactly, in the order chosen. */
    fun applyManual(all: List<ScoredSource>, filters: SmartSourceFilters, sort: SmartSort): List<ScoredSource> {
        val filtered = all.filter { filters.accepts(it) }
        return when (sort) {
            SmartSort.SMART -> filtered.sortedWith(SMART_ORDER)
            SmartSort.RESOLUTION -> filtered.sortedWith(
                compareByDescending<ScoredSource> { it.release.resolution.level }.thenByDescending { it.score }
            )
            SmartSort.AUDIO -> filtered.sortedWith(
                compareByDescending<ScoredSource> { it.breakdown.audio }.thenByDescending { it.score }
            )
            SmartSort.SIZE -> filtered.sortedWith(
                compareByDescending<ScoredSource> { it.release.sizeBytes ?: -1L }.thenByDescending { it.score }
            )
        }
    }

    private val SMART_ORDER: Comparator<ScoredSource> =
        compareByDescending<ScoredSource> { it.score }
            .thenByDescending { it.breakdown.playbackReliability }
            .thenByDescending { it.breakdown.metadata }

    private val BELOW_TARGET = floatArrayOf(0.78f, 0.5f, 0.3f, 0.15f)
    private val ABOVE_TARGET = floatArrayOf(0.9f, 0.72f, 0.45f)

    /** What a stream needs beyond its average bitrate to play smoothly (its peaks, the network's ups and downs). */
    const val HEADROOM = 1.3

    /** [connectionScore] when the connection keeps up (ratio 1.0 or more, or not measured). */
    private const val CONNECTION_KEEPS_UP = 0.6f
}

/** How the person sorts the sources in manual mode (never by provider: providers aren't shown). */
enum class SmartSort { SMART, RESOLUTION, AUDIO, SIZE }

enum class AudioFilter { ANY, ATMOS, CH_7_1, CH_5_1 }

enum class HdrFilter { ANY, HDR, DOLBY_VISION, SDR }

/** Manual mode's filters: each one exactly as chosen (null / ANY = all). */
data class SmartSourceFilters(
    val resolution: VideoResolution? = null,
    val audio: AudioFilter = AudioFilter.ANY,
    val hdr: HdrFilter = HdrFilter.ANY,
    val codec: VideoCodec? = null,
    val imaxOnly: Boolean = false,
    val maxSizeGb: Double? = null,
    val language: AudioLanguage? = null
) {
    val isEmpty: Boolean
        get() = resolution == null && audio == AudioFilter.ANY && hdr == HdrFilter.ANY && codec == null &&
            !imaxOnly && maxSizeGb == null && language == null

    fun accepts(source: ScoredSource): Boolean {
        val release = source.release
        if (resolution != null && release.resolution != resolution) return false
        when (audio) {
            AudioFilter.ANY -> Unit
            AudioFilter.ATMOS -> if (!release.atmos) return false
            AudioFilter.CH_7_1 -> if (release.channels != AudioChannels.CH_7_1) return false
            AudioFilter.CH_5_1 -> if (release.channels.count < AudioChannels.CH_5_1.count) return false
        }
        when (hdr) {
            HdrFilter.ANY -> Unit
            HdrFilter.HDR -> if (release.hdr.none { it != HdrFormat.SDR }) return false
            HdrFilter.DOLBY_VISION -> if (HdrFormat.DOLBY_VISION !in release.hdr) return false
            HdrFilter.SDR -> if (release.hdr.any { it != HdrFormat.SDR }) return false
        }
        if (codec != null && release.codec != codec) return false
        if (imaxOnly && !release.imax) return false
        if (language != null && language !in source.audioLanguages) return false
        if (maxSizeGb != null) {
            val gb = release.sizeGb ?: return false
            if (gb > maxSizeGb) return false
        }
        return true
    }
}
