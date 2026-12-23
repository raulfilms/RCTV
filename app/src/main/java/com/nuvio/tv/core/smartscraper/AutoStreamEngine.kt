package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.domain.model.Stream
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.ceil

/** Why a stream can't be Auto Stream's choice (spec §3), in the order the rules are checked. */
enum class AutoStreamReject(val description: String) {
    WRONG_CONTENT("Wrong title, year, season or episode"),
    /** RCTV (owner's rule): both parts of a two-part episode in one file. */
    BOTH_PARTS("Both parts of a two-part episode in one file"),
    EPISODE_NOT_IDENTIFIED("Its episode isn't identified (a whole season, or an episode with no season)"),
    NOT_PLAYABLE("Not playable here"),
    LOW_QUALITY_SOURCE("CAM/TS/TC/SCR release"),
    SIZE_UNKNOWN("Size not given (it can't be checked under the limit)"),
    TOO_LARGE("Over the Auto Stream size limit"),
    LOW_RESOLUTION("Below the lowest resolution allowed"),
    THREE_D("3D"),
    AUDIO_NOT_ALLOWED("Audio other than 7.1, 5.1 or 2.0"),
    AUDIO_UNVERIFIED("Audio layout not given"),
    NO_ORIGINAL_AUDIO("No English or original-language audio"),
    NO_SPANISH_AUDIO("No Spanish audio"),
    NOT_CACHED("Not marked ready on the debrid service")
}

/** Which streams a ranking is for. */
enum class AutoStreamPool {
    /** The video that plays: it has English or the title's own audio (§3 rule 6). */
    MAIN,

    /**
     * Streams with Spanish audio. RCTV, until the dual-language engine (Phase 3) adds Spanish to the
     * main video: what plays when Spanish is the language chosen, as Auto Stream v1 did.
     */
    SPANISH
}

/** RCTV: a version of a movie beyond the regular one, and its best file Auto Stream would play. */
data class AutoStreamEdition(val edition: ReleaseEdition, val best: ParsedRelease)

/** A release Auto Stream can play, its copies from other addons/services kept to fall back on. */
data class AutoStreamCandidate(
    val scored: ScoredSource,
    val pool: AutoStreamPool = AutoStreamPool.MAIN,
    /** Its place in the resolution order for this TV (higher first): see [AutoStreamEngine.tier]. */
    val tier: Int = 0,
    /** Its audio layout: surround (7.1 or 5.1) [AutoStreamEngine.LAYOUT_5_1], [AutoStreamEngine.LAYOUT_2_0] or not said (0). */
    val layout: Int = AutoStreamEngine.LAYOUT_UNKNOWN,
    /** E-AC-3 (Atmos too) 4 > DTS 3 > AC-3 2 > AAC 1 > the rest 0; one this box can't play: -1. */
    val audioCodecRank: Int = 0,
    /** Its average bitrate (Mbps) from its size and the title's length; null when its size isn't known. */
    val bitrateMbps: Double? = null,
    /** What it needs from the connection (Mbps): its bitrate times the headroom. */
    val requiredMbps: Double = 0.0,
    /** The connection keeps up with it. */
    val fitsConnection: Boolean = true,
    /** RCTV: the connection's own speed takes its bitrate (without the headroom for peaks). */
    val withinSpeed: Boolean = true,
    /**
     * The TV shows its picture as meant: no HDR on a TV without HDR, no Dolby Vision-only file on
     * one without Dolby Vision, a codec it decodes in hardware.
     */
    val tvCompatible: Boolean = true,
    /** Its picture beyond the bitrate, for this TV: release type, HDR, video codec, IMAX (higher better). */
    val videoPoints: Int = 0,
    /** It already has a Spanish track (no outside audio needed): the tie-breaker among comparable files. */
    val embeddedSpanish: Boolean = false,
    /** Its provider's success rate (0..1; 0.5 while not known; 0 when this very file failed lately). */
    val reliability: Double = 0.5,
    /** Its provider's average answer time (ms), when known. */
    val responseMs: Double? = null,
    /** RCTV: its server's place in [AutoStreamConfig.serverOrder] (lower first): AIO Stream, Torrentio... */
    val serverRank: Int = 0,
    /** This very file failed to play lately. */
    val recentlyFailed: Boolean = false,
    /** Its size is known (else it may play only once its link's size is checked: ranked after). */
    val sizeKnown: Boolean = true,
    /**
     * RCTV (owner's rule): a movie's file that says the movie's own year (its title already is the
     * movie's): before one whose year isn't said or is a year off. An episode's file that says its
     * season and episode: before a whole season's or one that says neither.
     */
    val identityConfirmed: Boolean = true,
    /**
     * RCTV (owner's rule): a movie's file big enough for the movie's length at its resolution (at
     * least [AutoStreamEngine.minimumMbps]): a picture worth watching. One far too small for a 2 or 3
     * hour movie (a 2 GB 1080p, a 1 GB "4K") comes after every one that is. The same for an episode,
     * by the episode's length.
     */
    val fullQuality: Boolean = true,
    /** Its file's size in bytes, when known (a season's pack size isn't an episode's). */
    val sizeBytes: Long? = null,
    /** It says it has English or the title's own audio (else that's presumed, and checked before it plays). */
    val originalAudioConfirmed: Boolean = false,
    /** The language wanted is in it (or none is wanted). */
    val languageMatch: Boolean = true,
    /** Its resolution is within what the connection and the TV allow (§5); else it's only a last resort. */
    val tierAllowed: Boolean = true,
    val copies: List<ScoredSource> = emptyList()
) {
    val stream: Stream get() = scored.stream
    val release: ParsedRelease get() = scored.release

    /** Its audio layout (5.1 or 2.0) and resolution are said; unverified ones come after. */
    val verified: Boolean get() = layout != AutoStreamEngine.LAYOUT_UNKNOWN && release.resolution.isKnown

    /** What's checked when it's opened, before its first picture (§3.1, §8.3). */
    val needsVerification: Boolean
        get() = !verified || !sizeKnown || (pool == AutoStreamPool.MAIN && !originalAudioConfirmed)
}

data class AutoStreamResult(
    /** What Auto Stream may play, best first, each release once. */
    val candidates: List<AutoStreamCandidate>,
    val rejected: List<Pair<ScoredSource, AutoStreamReject>>,
    /** What to play, then what to try next when it fails, in order (never another title or episode). */
    val chain: List<Stream>
) {
    val best: AutoStreamCandidate? get() = candidates.firstOrNull()

    /**
     * §8.1: the best needn't wait for slower addons: ready on the debrid service, in a wanted
     * resolution (RCTV: 4K, 2K or 1080p up to the TV's own; else the highest this TV and connection
     * allow), 5.1, everything about it said, from a source that starts at least
     * [AutoStreamConfig.earlyDecisionMinReliability] of the time.
     */
    fun bestIsIdeal(context: SmartRankingContext): Boolean {
        val best = best ?: return false
        return best.tierAllowed && best.languageMatch && best.fitsConnection && best.tvCompatible &&
            best.verified && best.sizeKnown && best.scored.source.cache == CacheState.CACHED &&
            best.layout == AutoStreamEngine.LAYOUT_5_1 &&
            best.reliability >= context.config.autoStream.earlyDecisionMinReliability &&
            (AutoStreamEngine.isWantedResolution(best.release.resolution, context.device, context.config.autoStream) ||
                // RCTV (owner's rule): a 720p never stops the search on a TV that shows 1080p.
                (!AutoStreamEngine.showsWanted(context.device, context.config.autoStream) &&
                    best.tier >= AutoStreamEngine.highestAllowedTier(context)))
    }

    companion object {
        val EMPTY = AutoStreamResult(emptyList(), emptyList(), emptyList())
    }
}

/**
 * Auto Stream v2.0's choice, made alone (no list, ever).
 *
 * Hard rules (§3), any failed and the stream is out: the right title, year, season and episode;
 * playable; never CAM/TS/TC/SCR; at most 8.00 GB (the episode's file, never a whole season's; RCTV:
 * 8 GB per 2 hours of a longer movie); 2160p to 480p; 7.1, 5.1 or 2.0 (one whose layout isn't said
 * may play, after the rest); English or the title's
 * own audio (a Spanish-only file is never the video); marked ready on the debrid service (RCTV,
 * owner's rule: or a Spanish server's link, see [NormalizedSource.isInstantOrSpanishServer]; never
 * one to download). Nothing is ever relaxed: when nothing passes, there's no automatic stream.
 *
 * RCTV (owner's rule, 4-nov-2026), before the ranking below: the wanted resolutions (4K, 2K, 1080p,
 * up to the TV's own) the connection and the TV take come first; a movie's file of its own year (an
 * episode's that says its season and episode) and one big enough for its length first ([AutoStreamCandidate.identityConfirmed],
 * [AutoStreamCandidate.fullQuality]); then 5.1 (or 7.1) before 2.0, then the smallest
 * file (files within [AutoStreamConfig.sameSizeMargin] are the same size: the higher resolution
 * first), then the sound and the rest as below. 720p and lower only after them ([order]).
 *
 * Ranking (§4, §5): the resolution first (a resolution whose best file the connection can't keep up
 * with, or the TV can't show as meant, steps down to the next); then 5.1 over 2.0; then the audio
 * format (E-AC-3 > DTS > AC-3 > AAC, one this box can't play last); then the picture: bitrate (files
 * within [AutoStreamConfig.comparableBitrateMargin] of each other are the same picture), release
 * type, HDR, codec, IMAX; then among comparable files one that already has Spanish, then the most
 * reliable source, then the fastest. RCTV: with the same sound, the server comes before the picture
 * ([AutoStreamConfig.serverOrder]: AIO Stream, Torrentio by TorBox, Real-Debrid, Premiumize,
 * LatinoDebrid, Addon LATAM, All-in-One-Nuvio); so does a copy of the same file. Never the largest or the smallest for being so: the size is a
 * ceiling and a sign of the bitrate only.
 */
object AutoStreamEngine {

    const val LAYOUT_5_1 = 2
    const val LAYOUT_2_0 = 1
    const val LAYOUT_UNKNOWN = 0

    /**
     * The title's streams ranked for Auto Stream. [canVerifySize]: a file whose size isn't given may
     * be a candidate (its link's size is checked before it plays, §3.1); false until that check exists.
     */
    fun rank(
        sources: List<NormalizedSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext = SmartRankingContext.DEFAULT,
        canVerifySize: Boolean = false
    ): AutoStreamResult {
        // RCTV (owner, 22 Dec 2026): only English and Spanish (see ForeignLanguage).
        val sources = ForeignLanguage.keep(sources, request)
        if (sources.isEmpty()) return AutoStreamResult.EMPTY
        val judged = SmartScoreEngine.bothPartsOnlyWhenAlone(sources.map { SmartScoreEngine.judge(it, request, context) })
        val main = rankJudged(judged, request, context, AutoStreamPool.MAIN, canVerifySize)
        if (!spanishFirst(request)) return main
        // RCTV (until Phase 3): Spanish chosen for a title in another language: a Spanish stream
        // first, then the main ones.
        val spanish = rankJudged(judged, request, context, AutoStreamPool.SPANISH, canVerifySize)
        if (spanish.candidates.isEmpty()) return main
        val spanishKeys = spanish.candidates
            .flatMap { listOf(it.scored) + it.copies }
            .mapTo(HashSet()) { SourceProviderAdapters.releaseKey(it.source) }
        val candidates = spanish.candidates +
            main.candidates.filter { SourceProviderAdapters.releaseKey(it.scored.source) !in spanishKeys }
        return AutoStreamResult(candidates, main.rejected, chainOf(candidates, context.config.autoStream))
    }

    /** One pool's ranking alone (the rules and the order, nothing before or after it). */
    fun rankPool(
        sources: List<NormalizedSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext,
        pool: AutoStreamPool,
        canVerifySize: Boolean = false
    ): AutoStreamResult {
        if (sources.isEmpty()) return AutoStreamResult.EMPTY
        return rankJudged(
            SmartScoreEngine.bothPartsOnlyWhenAlone(sources.map { SmartScoreEngine.judge(it, request, context) }),
            request, context, pool, canVerifySize
        )
    }

    /**
     * §8.3: the audio languages the video must have one of, checked with its tracks before the first
     * picture: English, the title's own ([originalLanguageCode], any form), and Spanish when it's the
     * language chosen (RCTV, until Phase 3: a Spanish stream may play then).
     */
    fun wantedAudioLanguages(originalLanguageCode: String?, preferred: AudioLanguage?): Set<String> = buildSet {
        add(AudioLanguage.ENGLISH.code)
        originalLanguageCode?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        if (preferred == AudioLanguage.SPANISH) add(AudioLanguage.SPANISH.code)
    }

    /** RCTV (until Phase 3): Spanish is the language chosen and the title's own isn't. */
    fun spanishFirst(request: SmartSourceRequest): Boolean =
        request.preferredLanguage == AudioLanguage.SPANISH && request.originalLanguage != AudioLanguage.SPANISH

    private fun rankJudged(
        judged: List<ScoredSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext,
        pool: AutoStreamPool,
        canVerifySize: Boolean
    ): AutoStreamResult {
        val config = context.config.autoStream
        val rejected = ArrayList<Pair<ScoredSource, AutoStreamReject>>()
        val valid = judged.mapNotNull { scored ->
            val reject = rejection(scored, request, config, pool, canVerifySize)
            if (reject != null) {
                rejected += scored to reject
                null
            } else {
                candidate(scored, request, context, pool)
            }
        }
        val ordered = regularFirst(order(valid, config, context.device), request)
        // §9: the same file from several addons/services is one choice; its copy from the first
        // server (RCTV's order), then the most reliable, fastest, first (the order already put it
        // first), the others to fall back on.
        val groups = LinkedHashMap<String, MutableList<AutoStreamCandidate>>()
        ordered.forEach { groups.getOrPut(SourceProviderAdapters.releaseKey(it.scored.source)) { mutableListOf() }.add(it) }
        val candidates = groups.values.map { members -> members.first().copy(copies = members.drop(1).map { it.scored }) }
        return AutoStreamResult(candidates = candidates, rejected = rejected, chain = chainOf(candidates, config))
    }

    private fun chainOf(candidates: List<AutoStreamCandidate>, config: AutoStreamConfig): List<Stream> =
        candidates
            .flatMap { candidate -> listOf(candidate.stream) + candidate.copies.map { it.stream } }
            .take(1 + config.maxChain)

    // ==================================================================== Hard rules (§3)

    /** The hard rules, in their order; null: none failed. */
    fun rejection(
        scored: ScoredSource,
        request: SmartSourceRequest,
        config: AutoStreamConfig,
        pool: AutoStreamPool = AutoStreamPool.MAIN,
        canVerifySize: Boolean = false
    ): AutoStreamReject? {
        if (scored.rejection == RejectReason.BOTH_PARTS) return AutoStreamReject.BOTH_PARTS
        if (scored.rejection in WRONG_CONTENT) return AutoStreamReject.WRONG_CONTENT
        val source = scored.source
        val release = scored.release
        if (request.isEpisode && !episodeIdentified(source, request)) return AutoStreamReject.EPISODE_NOT_IDENTIFIED
        if (!source.isPlayable) return AutoStreamReject.NOT_PLAYABLE
        if (release.source.isLowQuality) return AutoStreamReject.LOW_QUALITY_SOURCE
        val size = fileSize(release, request)
        if (size == null) {
            if (!canVerifySize) return AutoStreamReject.SIZE_UNKNOWN
        } else if (size > config.maxFileSizeBytesFor(request.runtimeMinutes, request.isSeries)) {
            return AutoStreamReject.TOO_LARGE
        }
        if (release.resolution.isKnown && release.resolution !in config.resolutions) return AutoStreamReject.LOW_RESOLUTION
        if (release.is3d) return AutoStreamReject.THREE_D
        when {
            release.channels in config.allowedChannels -> Unit
            release.channels != AudioChannels.UNKNOWN -> return AutoStreamReject.AUDIO_NOT_ALLOWED
            !config.allowUnverifiedAudio -> return AutoStreamReject.AUDIO_UNVERIFIED
        }
        val said = saidLanguages(source)
        when (pool) {
            AutoStreamPool.MAIN -> if (!mayHaveOriginalAudio(said, release, request)) return AutoStreamReject.NO_ORIGINAL_AUDIO
            AutoStreamPool.SPANISH -> if (AudioLanguage.SPANISH !in said) return AutoStreamReject.NO_SPANISH_AUDIO
        }
        // RCTV (owner's rule): only files ready on a debrid service (nothing to download first) and the
        // Spanish servers' links (LatinoDebrid, Addon LATAM: not debrid). Their links stand for the
        // title's own audio only for a title in Spanish (a Mexican or Colombian telenovela the other
        // servers often don't have); for Spanish audio, always. A link's first bytes are checked
        // before it plays.
        if (!source.isInstantOrSpanishServer) return AutoStreamReject.NOT_CACHED
        if (source.cache != CacheState.CACHED && pool == AutoStreamPool.MAIN &&
            request.originalLanguage != AudioLanguage.SPANISH
        ) {
            return AutoStreamReject.NOT_CACHED
        }
        return null
    }

    /**
     * §3 rule 2 for an episode (its season and episode, when said, were already checked against the
     * one asked for): a whole season's pack only when its addon points to one file in it; an episode
     * number with no season isn't this exact episode. A file that says nothing of either is the
     * addon's answer for this episode's id.
     */
    private fun episodeIdentified(source: NormalizedSource, request: SmartSourceRequest): Boolean {
        val release = source.release
        if (release.seasons.isNotEmpty() && release.episodes.isNotEmpty()) return true
        if (release.isSeasonPack) return source.fileIdx != null
        // RCTV: a Spanish server's link that says only "Episodio 45" (telenovelas): its answer for
        // this episode's id, when the number is the one asked for.
        if (source.isSpanishServer && release.seasons.isEmpty() && release.episodes.isNotEmpty()) {
            return request.episode in release.episodes || release.episodes.any { it in request.equivalentEpisodes }
        }
        // RCTV (owner's rule): a file that says nothing is an addon's answer for this episode's id; a
        // local plugin's scrapers find theirs by name, so one may be a movie of the same name.
        return release.episodes.isEmpty() && source.stream.pluginRepository == null
    }

    /** The file's own size: a whole season's pack size isn't an episode's (unknown then). */
    private fun fileSize(release: ParsedRelease, request: SmartSourceRequest): Long? =
        if (release.sizeIsPack && request.isSeries) null else release.sizeBytes

    /** The audio languages the release or its provider says it has (empty: it says none). */
    private fun saidLanguages(source: NormalizedSource): Set<AudioLanguage> =
        source.release.audioLanguages + source.providerLanguages

    /**
     * §3 rule 6: it has English or the title's own audio. One that says no language is in the
     * title's own (an untagged release is); "Dual"/"Multi" has it among its tracks. Both are
     * checked before the first picture (Phase 2).
     */
    private fun mayHaveOriginalAudio(said: Set<AudioLanguage>, release: ParsedRelease, request: SmartSourceRequest): Boolean {
        if (said.isEmpty() || AudioLanguage.ENGLISH in said) return true
        val original = request.originalLanguage
        if (original != null && original in said) return true
        return MULTI_LABEL in release.languages
    }

    // ==================================================================== Ranking (§4, §5)

    private fun candidate(
        scored: ScoredSource,
        request: SmartSourceRequest,
        context: SmartRankingContext,
        pool: AutoStreamPool
    ): AutoStreamCandidate {
        val config = context.config.autoStream
        val release = scored.release
        val source = scored.source
        val device = context.device
        val compatible = tvCompatible(release, device)
        val bitrate = bitrateMbps(scored, request, config)
        val estimate = bitrate ?: SmartScoreEngine.defaultMbps(release.resolution)
        val stats = context.providerStats[source.provider.key]?.takeIf { it.samples >= 1.0 }
        val failed = SourceProviderAdapters.releaseKey(source) in context.failedReleaseKeys
        val said = saidLanguages(source)
        val original = request.originalLanguage
        return AutoStreamCandidate(
            scored = scored,
            pool = pool,
            tier = tier(release.resolution, device),
            layout = layoutOf(release.channels),
            audioCodecRank = audioCodecRank(release.audioCodec, device),
            bitrateMbps = bitrate,
            requiredMbps = estimate * config.bitrateHeadroom,
            fitsConnection = fitsConnection(estimate, context),
            withinSpeed = withinSpeed(estimate, context),
            tvCompatible = compatible,
            videoPoints = videoPoints(release, compatible, context),
            embeddedSpanish = AudioLanguage.SPANISH in said,
            reliability = if (failed) 0.0 else stats?.successRate ?: ProviderStats.NONE.successRate,
            responseMs = stats?.averageResponseMs,
            serverRank = config.serverRank(source.provider),
            recentlyFailed = failed,
            sizeKnown = fileSize(release, request) != null,
            identityConfirmed = identityConfirmed(release, request),
            fullQuality = fullQuality(release, bitrate, request),
            sizeBytes = fileSize(release, request),
            originalAudioConfirmed = AudioLanguage.ENGLISH in said || (original != null && original in said),
            languageMatch = request.preferredLanguage == null || request.preferredLanguage in scored.audioLanguages
        )
    }

    /**
     * RCTV (owner's rule): first the wanted resolutions (4K, 2K, 1080p, up to the TV's own) the
     * connection and the TV take, the smallest file first ([smallestFirst]); then the other files
     * they take (720p, 480p, a 4K on a 1080p TV), resolutions highest first; last, as a last resort,
     * every file the connection or the TV can't take (§5), resolutions highest first. RCTV (owner's
     * rule, 13-nov-2026): a wanted file the connection's measured speed takes, but without the
     * headroom for peaks, still comes before a 720p (after the wanted files with the headroom).
     */
    private fun order(
        candidates: List<AutoStreamCandidate>,
        config: AutoStreamConfig,
        device: DeviceProfile,
        readyFirst: Boolean = false
    ): List<AutoStreamCandidate> {
        val (takes, rest) = candidates.partition { it.fitsConnection && it.tvCompatible }
        val (wanted, other) = takes.partition { isWantedResolution(it.release.resolution, device, config) }
        val (tight, capped) = rest.partition {
            it.tvCompatible && it.withinSpeed && isWantedResolution(it.release.resolution, device, config)
        }
        return smallestFirst(wanted, config, readyFirst) +
            smallestFirst(tight, config, readyFirst) +
            byResolution(other, config, readyFirst) +
            byResolution(capped, config, readyFirst).map { it.copy(tierAllowed = false) }
    }

    /** RCTV: the TV shows one of the wanted resolutions (1080p or more). */
    fun showsWanted(device: DeviceProfile, config: AutoStreamConfig): Boolean =
        tvMaxLevel(device) >= config.lowestWantedResolution.level

    /** RCTV: 1080p up to the TV's own resolution (4K on a 4K TV). */
    fun isWantedResolution(resolution: VideoResolution, device: DeviceProfile, config: AutoStreamConfig): Boolean =
        resolution.isKnown && resolution.level >= config.lowestWantedResolution.level && resolution.level <= tvMaxLevel(device)

    private fun byResolution(
        candidates: List<AutoStreamCandidate>,
        config: AutoStreamConfig,
        readyFirst: Boolean
    ): List<AutoStreamCandidate> =
        candidates.groupBy { it.tier }
            .toSortedMap(compareByDescending { it })
            .values
            .flatMap { withinResolution(it, config, readyFirst) }

    /**
     * RCTV (owner's rule): the wanted resolutions' files, 5.1 before 2.0 (and before a layout not
     * said), then the smallest first: files within [AutoStreamConfig.sameSizeMargin] of the
     * smallest of their group are the same size, and among them the higher resolution, then the
     * audio format, the server, the picture, Spanish, the most reliable and fastest source. A file
     * whose size isn't known comes after the ones whose is. [readyFirst]: as in [withinResolution].
     */
    private fun smallestFirst(
        members: List<AutoStreamCandidate>,
        config: AutoStreamConfig,
        readyFirst: Boolean
    ): List<AutoStreamCandidate> {
        fun waits(candidate: AutoStreamCandidate): Boolean = readyFirst && !playsAtOnce(candidate.scored.source)
        val sizeGroup = IdentityHashMap<AutoStreamCandidate, Int>()
        var smallest = 0.0
        var index = -1
        members.filter { it.sizeBytes != null }.sortedBy { it.sizeBytes }.forEach { candidate ->
            val size = candidate.sizeBytes!!.toDouble()
            if (index < 0 || size > smallest * (1.0 + config.sameSizeMargin)) {
                smallest = size
                index++
            }
            sizeGroup[candidate] = index
        }
        members.filter { it.sizeBytes == null }.forEach { sizeGroup[it] = Int.MAX_VALUE }
        return members.sortedWith(
            compareBy<AutoStreamCandidate> { if (waits(it)) 1 else 0 }
                .thenBy { if (it.recentlyFailed) 1 else 0 }
                .thenByDescending { it.identityConfirmed }
                .thenByDescending { it.fullQuality }
                .thenByDescending { it.layout }
                .thenBy { sizeGroup.getValue(it) }
                .thenByDescending { it.tier }
                .thenByDescending { it.audioCodecRank }
                .thenBy { it.serverRank }
                .thenByDescending { it.videoPoints }
                .thenByDescending { it.embeddedSpanish }
                .thenByDescending { it.reliability }
                .thenBy { it.responseMs ?: Double.MAX_VALUE }
                .thenBy { it.sizeBytes ?: Long.MAX_VALUE }
        )
    }

    /**
     * One resolution's files, best first (see [AutoStreamEngine]). [readyFirst]: the ones that play at
     * once (ready on the debrid service, or a direct link) before the ones still to be fetched.
     */
    private fun withinResolution(
        members: List<AutoStreamCandidate>,
        config: AutoStreamConfig,
        readyFirst: Boolean = false
    ): List<AutoStreamCandidate> {
        fun waits(candidate: AutoStreamCandidate): Boolean = readyFirst && !playsAtOnce(candidate.scored.source)
        // Comparable files (§4): the same layout and audio format, bitrates within the margin of the
        // group's highest. A file whose bitrate isn't known comes after the ones whose is.
        val group = IdentityHashMap<AutoStreamCandidate, Int>()
        members.groupBy { listOf(it.tvCompatible, waits(it), it.recentlyFailed, it.layout, it.audioCodecRank, it.serverRank) }.values.forEach { part ->
            var head = 0.0
            var index = -1
            part.filter { it.bitrateMbps != null }.sortedByDescending { it.bitrateMbps }.forEach { candidate ->
                val bitrate = candidate.bitrateMbps!!
                if (index < 0 || head <= 0.0 || (head - bitrate) / head > config.comparableBitrateMargin) {
                    head = bitrate
                    index++
                }
                group[candidate] = index
            }
            part.filter { it.bitrateMbps == null }.forEach { group[it] = Int.MAX_VALUE }
        }
        return members.sortedWith(
            compareBy<AutoStreamCandidate> { if (it.tvCompatible) 0 else 1 }
                .thenBy { if (waits(it)) 1 else 0 }
                .thenBy { if (it.recentlyFailed) 1 else 0 }
                .thenByDescending { it.identityConfirmed }
                .thenByDescending { it.fullQuality }
                .thenByDescending { it.layout }
                .thenByDescending { it.audioCodecRank }
                // RCTV: the same sound, the server first (AIO Stream, Torrentio, LatinoDebrid, LATAM...).
                .thenBy { it.serverRank }
                .thenBy { group.getValue(it) }
                .thenByDescending { it.videoPoints }
                .thenByDescending { it.embeddedSpanish }
                .thenByDescending { it.reliability }
                .thenBy { it.responseMs ?: Double.MAX_VALUE }
                .thenByDescending { it.bitrateMbps ?: -1.0 }
        )
    }

    /** Plays at once: ready on the debrid service, or a direct link (not a torrent to fetch). */
    private fun playsAtOnce(source: NormalizedSource): Boolean = when (source.cache) {
        CacheState.CACHED -> true
        CacheState.UNCACHED -> false
        CacheState.UNKNOWN -> source.isPlayable && !source.isPeerToPeer && source.stream.getStreamUrl() != null
    }

    // ==================================================================== The player's source list

    /**
     * RCTV: the player's list of sources (its cloud button), for choosing another one: the title's
     * right sources (the wrong title, year, season or episode are left out, as the Smart Scraper's
     * list leaves them out) at most [AutoStreamConfig.maxFileSizeBytes] (never a bigger file), only
     * the ones the connection keeps up with (all of them within the size when none does), in quality
     * order: the resolution first, the ones that play at once before the ones to be fetched, then
     * Auto Stream's order (5.1, the audio format, the picture, reliability). A file whose size isn't
     * given comes after every one whose size is (in the same order), but never a remux (always far
     * bigger than the limit).
     */
    fun panelSources(
        sources: List<NormalizedSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext = SmartRankingContext.DEFAULT
    ): List<ScoredSource> {
        // RCTV (owner, 22 Dec 2026): only English and Spanish (see ForeignLanguage).
        val sources = ForeignLanguage.keep(sources, request)
        if (sources.isEmpty()) return emptyList()
        val config = context.config.autoStream
        val playable = SmartScoreEngine.bothPartsOnlyWhenAlone(sources.map { SmartScoreEngine.judge(it, request, context) })
            .filter { it.rejection?.removesFromAll != true }
            // RCTV (owner's rule): only what plays at once on a debrid service, and the Spanish servers.
            .filter { it.source.isInstantOrSpanishServer }
        val withinSize = playable.filter { scored ->
            val size = fileSize(scored.release, request)
            if (size == null) scored.release.source != ReleaseSource.REMUX else size <= config.maxFileSizeBytesFor(request.runtimeMinutes, request.isSeries)
        }
        // RCTV (owner's rule): nothing within the size: the title's bigger files, to choose from anyway.
        val candidates = withinSize.ifEmpty { playable.filter { fileSize(it.release, request) != null } }
            .map { candidate(it, request, context, AutoStreamPool.MAIN) }
        val device = context.device
        // RCTV: with the 1080p and 4K the measured speed takes (as Auto Stream plays them).
        val shown = candidates.filter {
            it.fitsConnection || (it.withinSpeed && isWantedResolution(it.release.resolution, device, config))
        }.ifEmpty { candidates }
        val (sized, unsized) = shown.partition { it.sizeKnown }
        return regularFirst(order(sized, config, device, readyFirst = true) + order(unsized, config, device, readyFirst = true), request)
            .map { it.scored }
    }

    /**
     * RCTV: the versions beyond the regular one (Extended, Director's Cut) Auto Stream can play from
     * [sources] (a movie's Extras), each with its best file; the ones with none that passes its rules
     * aren't there. A size not given is checked from the link before it plays.
     */
    fun editions(
        sources: List<NormalizedSource>,
        request: SmartSourceRequest,
        context: SmartRankingContext = SmartRankingContext.DEFAULT
    ): List<AutoStreamEdition> {
        // RCTV (owner, 22 Dec 2026): only English and Spanish (see ForeignLanguage).
        val sources = ForeignLanguage.keep(sources, request)
        if (request.isSeries || sources.isEmpty()) return emptyList()
        val judged = HashMap<ReleaseEdition, AutoStreamEdition>()
        for (edition in listOf(ReleaseEdition.EXTENDED, ReleaseEdition.DIRECTORS_CUT)) {
            val own = sources.filter { it.release.editionFor(request) == edition }
            if (own.isEmpty()) continue
            val best = rank(own, request.copy(edition = edition), context, canVerifySize = true).best ?: continue
            judged[edition] = AutoStreamEdition(edition, best.release)
        }
        return listOf(ReleaseEdition.EXTENDED, ReleaseEdition.DIRECTORS_CUT).mapNotNull { judged[it] }
    }

    /**
     * RCTV: with no version asked for, the regular one's files first; an Extended or Director's Cut
     * (they play from the movie's Extras) only after them, in the same order.
     */
    private fun regularFirst(ordered: List<AutoStreamCandidate>, request: SmartSourceRequest): List<AutoStreamCandidate> {
        if (request.edition != null) return ordered
        val (regular, editions) = ordered.partition { it.release.editionFor(request) == ReleaseEdition.NONE }
        return regular + editions
    }

    /**
     * Its place in the resolution order for [device] (higher first): up to the TV's own resolution
     * 4K 60 → 2K 50 → 1080p 40 → 720p 30 → 480p 20 → 360p 10 → unknown 0 (§3.1: the lowest). Above
     * the TV's own (a 4K on a 1080p TV) it comes right after the TV's own resolution.
     */
    fun tier(resolution: VideoResolution, device: DeviceProfile): Int {
        val level = resolution.level
        if (level < 0) return 0
        val cap = tvMaxLevel(device)
        return if (level <= cap) (level + 1) * 10 else (cap + 1) * 10 - (level - cap)
    }

    /** The tier of the TV's own resolution. */
    fun tvTier(device: DeviceProfile): Int = (tvMaxLevel(device) + 1) * 10

    /**
     * The highest tier this TV and connection allow (§8.1): the TV's own resolution, or the highest
     * below it whose usual bitrate the connection keeps up with.
     */
    fun highestAllowedTier(context: SmartRankingContext): Int {
        val config = context.config.autoStream
        val cap = tvMaxLevel(context.device)
        val allowed = config.resolutions
            .filter { it.level <= cap }
            .sortedByDescending { it.level }
            .firstOrNull { fitsConnection(SmartScoreEngine.defaultMbps(it), context) }
            ?: return 0
        return tier(allowed, context.device)
    }

    private fun tvMaxLevel(device: DeviceProfile): Int =
        if (device.isKnown && device.maxResolution.isKnown) device.maxResolution.level else VideoResolution.UHD_2160.level

    /**
     * Whether the TV shows the file as meant: a TV without HDR gets no HDR (it would look washed
     * out), one without Dolby Vision no Dolby Vision-only file (wrong colors); a codec it can't
     * decode in hardware stutters. Unknown TV: anything.
     */
    fun tvCompatible(release: ParsedRelease, device: DeviceProfile): Boolean {
        if (!device.isKnown) return true
        when (release.codec) {
            VideoCodec.AV1 -> if (!device.hasHardwareAv1) return false
            VideoCodec.HEVC -> if (!device.hasHardwareHevc) return false
            else -> Unit
        }
        val hdr = release.hdr - HdrFormat.SDR
        if (hdr.isEmpty()) return true
        val dolbyVision = HdrFormat.DOLBY_VISION in hdr
        val hdr10 = hdr.any { it == HdrFormat.HDR10 || it == HdrFormat.HDR10_PLUS || it == HdrFormat.HDR }
        val hlg = HdrFormat.HLG in hdr
        return (dolbyVision && device.supportsDolbyVision) ||
            (hdr10 && device.supportsHdr10) ||
            (hlg && device.supportsHlg)
    }

    /**
     * Its average bitrate (Mbps): size × 8 ÷ the title's length (a movie's or an episode's usual one
     * when it isn't known); null when its size isn't.
     */
    fun bitrateMbps(scored: ScoredSource, request: SmartSourceRequest, config: AutoStreamConfig): Double? {
        scored.bitrateMbps?.let { return it }
        val size = fileSize(scored.release, request) ?: return null
        val minutes = if (request.isSeries) config.typicalEpisodeMinutes else config.typicalMovieMinutes
        return size * 8.0 / (minutes * 60.0) / 1_000_000.0
    }

    /**
     * §5: the connection keeps up with a file of [bitrateMbps] (its average bitrate) times the
     * headroom: what plays have shown (the bitrate above which they buffered, the speed measured),
     * else the kind of network. A connection not known yet keeps up with anything.
     */
    fun fitsConnection(bitrateMbps: Double, context: SmartRankingContext): Boolean {
        if (!context.config.connectionAware) return true
        val config = context.config.autoStream
        val connection = context.connection
        val required = bitrateMbps * config.bitrateHeadroom
        connection.learnedMaxMbps?.let { if (bitrateMbps > it) return false }
        connection.availableMbps?.let { return required <= it }
        return when (connection.profile) {
            ConnectionProfile.FAST, ConnectionProfile.UNKNOWN -> true
            ConnectionProfile.MEDIUM -> required <= config.mediumConnectionMaxMbps
            ConnectionProfile.SLOW -> required <= config.slowConnectionMaxMbps
        }
    }

    /**
     * RCTV: the connection's own speed takes a file of [bitrateMbps], without [fitsConnection]'s
     * headroom for peaks (what was measured, else the network's kind), and it's not above the
     * bitrate plays have kept buffering at.
     */
    fun withinSpeed(bitrateMbps: Double, context: SmartRankingContext): Boolean {
        if (!context.config.connectionAware) return true
        val config = context.config.autoStream
        val connection = context.connection
        connection.learnedMaxMbps?.let { if (bitrateMbps > it) return false }
        connection.availableMbps?.let { return bitrateMbps <= it }
        return when (connection.profile) {
            ConnectionProfile.FAST, ConnectionProfile.UNKNOWN -> true
            ConnectionProfile.MEDIUM -> bitrateMbps <= config.mediumConnectionMaxMbps
            ConnectionProfile.SLOW -> bitrateMbps <= config.slowConnectionMaxMbps
        }
    }

    /**
     * RCTV: [release] (a movie's) says the movie's own year; an episode's always is. Its title was
     * already checked by the hard rules (another title needs the exact year, see [SmartScoreEngine]).
     */
    fun identityConfirmed(release: ParsedRelease, request: SmartSourceRequest): Boolean = when {
        // RCTV (owner's rule): an episode's file that says this season and episode, before a whole
        // season's file or one that says neither.
        request.isEpisode -> request.season in release.seasons &&
            (request.episode in release.episodes || release.episodes.any { it in request.equivalentEpisodes })
        request.isSeries -> true
        else -> request.year == null || release.year == request.year
    }

    /**
     * RCTV (owner's rule): a movie's file of [bitrateMbps] (from its size and the movie's length) is
     * big enough for its resolution: not a picture far below what that resolution needs, nor a file
     * too small to be the whole movie. Unknown sizes and episodes aren't held back here.
     */
    fun fullQuality(release: ParsedRelease, bitrateMbps: Double?, request: SmartSourceRequest): Boolean =
        (request.isSeries && !request.isEpisode) || bitrateMbps == null || bitrateMbps >= minimumMbps(release)

    /**
     * The least average bitrate (Mbps) a file of [release]'s resolution looks right at: 4K 5, 2K 3.5,
     * 1080p 2, 720p 1 for HEVC/AV1/VP9 (a 2 h 30 min movie: 4K from about 5.3 GB, 1080p from about
     * 2.1 GB); 1.5 times that for H.264 and older codecs (1080p from 3 Mbps, about 3.1 GB).
     */
    fun minimumMbps(release: ParsedRelease): Double {
        val base = when (release.resolution) {
            VideoResolution.UHD_2160 -> 5.0
            VideoResolution.QHD_1440 -> 3.5
            VideoResolution.FHD_1080 -> 2.0
            VideoResolution.HD_720 -> 1.0
            VideoResolution.SD -> 0.5
            VideoResolution.LOW -> 0.25
            VideoResolution.UNKNOWN -> 0.0
        }
        return when (release.codec) {
            VideoCodec.AVC, VideoCodec.LEGACY -> base * 1.5
            else -> base
        }
    }

    fun layoutOf(channels: AudioChannels): Int = when (channels) {
        // RCTV: 7.1 is surround too, with 5.1 (the audio format, then the rest, tell them apart).
        AudioChannels.CH_7_1, AudioChannels.CH_5_1 -> LAYOUT_5_1
        AudioChannels.CH_2_0 -> LAYOUT_2_0
        else -> LAYOUT_UNKNOWN
    }

    /**
     * §4: E-AC-3 (Atmos too) > DTS > AC-3 > AAC > the rest; a format this box can neither decode nor
     * pass to the receiver comes after every one it can.
     */
    fun audioCodecRank(codec: AudioCodec, device: DeviceProfile): Int {
        val outputs = device.audioOutputs
        if (outputs != null && codec != AudioCodec.UNKNOWN && codec !in outputs) return -1
        return when (codec) {
            AudioCodec.DDP -> 4
            AudioCodec.DTS, AudioCodec.DTS_HD, AudioCodec.DTS_HD_MA, AudioCodec.DTS_X -> 3
            AudioCodec.DD -> 2
            AudioCodec.AAC -> 1
            else -> 0
        }
    }

    /**
     * §4: the picture beyond its bitrate, for this TV: release type (BluRay > WEB-DL > WEBRip >
     * HDTV; not said: in the middle), HDR the TV shows (Dolby Vision only where it shows it; HDR10+
     * and HDR10 over SDR), a codec it decodes in hardware, IMAX.
     */
    private fun videoPoints(release: ParsedRelease, compatible: Boolean, context: SmartRankingContext): Int {
        val device = context.device
        var points = when (release.source) {
            ReleaseSource.REMUX, ReleaseSource.BLURAY -> 3
            ReleaseSource.WEB_DL -> 2
            ReleaseSource.WEBRIP, ReleaseSource.UNKNOWN -> 1
            ReleaseSource.HDTV -> 0
            else -> -1
        }
        val hdr = release.hdr - HdrFormat.SDR
        if (compatible && device.isKnown && context.config.preferHdr && hdr.isNotEmpty()) {
            points += when {
                HdrFormat.DOLBY_VISION in hdr && device.supportsDolbyVision -> 3
                hdr.any { it == HdrFormat.HDR10_PLUS || it == HdrFormat.HDR10 || it == HdrFormat.HDR } && device.supportsHdr10 -> 2
                HdrFormat.HLG in hdr && device.supportsHlg -> 1
                else -> 0
            }
        }
        points += when (release.codec) {
            VideoCodec.HEVC -> if (device.hasHardwareHevc) 1 else 0
            VideoCodec.AV1 -> if (device.isKnown && device.hasHardwareAv1) 1 else 0
            VideoCodec.LEGACY -> -2
            else -> 0
        }
        if (release.imax && context.config.preferImax) points += 1
        return points
    }

    // ==================================================================== What will play

    /**
     * "4K · 5.7 GB · 5.1 · HDR10 · IMAX · Español": what will play (never where from). The size is
     * rounded up, in [bytesPerGb] (the rule's unit): a file shown at the limit is never over it.
     */
    fun summary(
        release: ParsedRelease,
        language: AudioLanguage? = null,
        bytesPerGb: Double = ParsedRelease.BYTES_PER_GB
    ): String = buildList {
        if (release.resolution.isKnown) add(release.resolution.label)
        release.sizeBytes?.takeIf { !release.sizeIsPack }?.let { add(formatSize(it, bytesPerGb)) }
        if (release.channels != AudioChannels.UNKNOWN) add(release.channels.label)
        when {
            HdrFormat.DOLBY_VISION in release.hdr -> add(HdrFormat.DOLBY_VISION.label)
            HdrFormat.HDR10_PLUS in release.hdr -> add(HdrFormat.HDR10_PLUS.label)
            HdrFormat.HDR10 in release.hdr -> add(HdrFormat.HDR10.label)
            HdrFormat.HDR in release.hdr -> add(HdrFormat.HDR.label)
        }
        if (release.imax) add("IMAX")
        language?.let { add(it.nativeName) }
    }.joinToString(" · ")

    /** "7.4 GB" (tenths, rounded up), "980 MB" under 1 GB. */
    fun formatSize(bytes: Long, bytesPerGb: Double = ParsedRelease.BYTES_PER_GB): String {
        val gb = bytes / bytesPerGb
        if (gb < 1.0) return String.format(Locale.US, "%.0f MB", bytes / (bytesPerGb / 1024.0))
        // A hair over a tenth (a float's error) isn't the next tenth.
        val tenths = ceil(gb * 10.0 - 1e-6) / 10.0
        return String.format(Locale.US, "%.1f GB", tenths)
    }

    private val WRONG_CONTENT = setOf(
        RejectReason.WRONG_TITLE,
        RejectReason.WRONG_YEAR,
        RejectReason.WRONG_TYPE,
        RejectReason.WRONG_SEASON,
        RejectReason.WRONG_EPISODE,
        RejectReason.WRONG_EDITION
    )

    /** The parser's word for "Dual" / "Multi" audio. */
    private const val MULTI_LABEL = "Multi"
}
