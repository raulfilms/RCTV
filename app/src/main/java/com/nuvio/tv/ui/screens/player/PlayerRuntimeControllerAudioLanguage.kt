package com.nuvio.tv.ui.screens.player

import android.util.Log
import com.nuvio.tv.core.imdb.EpisodeOrderRegistry
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.smartscraper.AudioLanguage
import com.nuvio.tv.core.smartscraper.AutoStreamEngine
import com.nuvio.tv.core.smartscraper.AutoStreamSession
import com.nuvio.tv.core.smartscraper.ProviderFamily
import com.nuvio.tv.core.smartscraper.ProviderVariant
import com.nuvio.tv.core.smartscraper.RejectReason
import com.nuvio.tv.core.smartscraper.ReleaseParser
import com.nuvio.tv.core.smartscraper.SmartScraperEnvironment
import com.nuvio.tv.core.smartscraper.SmartSourceRequest
import com.nuvio.tv.domain.model.Stream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * RCTV: the audio menu has two languages, English then Español, like Disney+: choosing one changes
 * only the audio. A file that has it switches its track; one that doesn't is swapped, at the same
 * moment, for the title's best source in that language (LatinoDebrid's for Spanish, say), the
 * movie or episode never changing. The choice is for this title only: every title starts in
 * English, the app's main language.
 */

private const val TAG = "AudioLanguage"
/**
 * How long the title's sources are waited for when looking for another language (the Spanish
 * servers can take a while to answer).
 */
private const val LANGUAGE_SEARCH_TIMEOUT_MS = 25_000L

/** How long the language just chosen waits for the new source's tracks. */
private const val PENDING_LANGUAGE_MS = 90_000L
private const val NOTICE_MS = 3_000L

/** The language playing now: the selected track's, else what the file says, else the title's own. */
internal fun PlayerRuntimeController.currentAudioLanguage(): AudioLanguage? {
    val state = _uiState.value
    val selected = state.audioTracks.firstOrNull { it.index == state.selectedAudioTrackIndex }
        ?: state.audioTracks.firstOrNull { it.isSelected }
    AudioLanguage.ofCode(selected?.language)?.let { return it }
    return currentFileAudioLanguages().firstOrNull()
}

/** What the playing file's name and source say about its audio (else the title's own language). */
internal fun PlayerRuntimeController.currentFileAudioLanguages(): Set<AudioLanguage> {
    val original = AudioLanguage.ofCode(contentLanguage)
    AutoStreamSession.current(currentVideoId)?.current?.let { stream ->
        return SmartScraperEnvironment.normalize(stream).audioLanguages(original)
    }
    val text = listOfNotNull(
        currentFilename,
        navigationArgs.filename,
        _uiState.value.currentStreamName,
        currentStreamDescription
    ).joinToString("\n")
    val said = ReleaseParser.audioLanguagesIn(text) +
        (if (currentAddonName?.contains("latino", ignoreCase = true) == true) setOf(AudioLanguage.SPANISH) else emptySet())
    return said.ifEmpty { setOf(original ?: AudioLanguage.ENGLISH) }
}

internal fun PlayerRuntimeController.selectAudioLanguage(language: AudioLanguage) {
    _uiState.update { it.copy(showAudioOverlay = false) }

    // This file has it: only its track changes.
    val tracks = _uiState.value.audioTracks
    val track = tracks.firstOrNull { AudioLanguage.ofCode(it.language) == language }
    if (track != null) {
        audioLanguageSwitchJob?.cancel()
        rememberAudioSelection(track.index)
        selectAudioTrack(track.index)
        _uiState.update { it.copy(currentAudioLanguage = language, audioLanguageSwitching = null) }
        followAudioWithSubtitle(language)
        return
    }
    // Its only audio, not labeled by language, is already it.
    if (tracks.none { AudioLanguage.ofCode(it.language) != null } && currentAudioLanguage() == language) {
        _uiState.update { it.copy(currentAudioLanguage = language) }
        return
    }
    switchToLanguageSource(language)
}

/**
 * The title's best source in [language] (Auto Stream's rules first, then any right one), playing
 * from the same moment; the current one keeps playing until it's found.
 */
private fun PlayerRuntimeController.switchToLanguageSource(language: AudioLanguage) {
    audioLanguageSwitchJob?.cancel()
    val isEpisode = contentType in listOf("series", "tv") && currentSeason != null && currentEpisode != null
    val videoId = (if (isEpisode) currentVideoId ?: contentId else contentId) ?: return
    // RCTV: found and opened already while the title played: it switches at once.
    val key = languageKey()
    val prepared = preparedLanguage?.takeIf {
        it.key == key && it.language == language && System.currentTimeMillis() - it.preparedAtMs < PREPARED_LANGUAGE_MAX_AGE_MS
    }
    _uiState.update { it.copy(audioLanguageSwitching = language) }
    if (prepared == null) {
        showPlayerNotice(
            context.getString(com.nuvio.tv.R.string.audio_language_searching, language.nativeName),
            LANGUAGE_SEARCH_TIMEOUT_MS + NOTICE_MS
        )
    }

    audioLanguageSwitchJob = scope.launch {
        val chain = (prepared?.chain ?: languageChain(language)).orEmpty()
        if (prepared != null) preparedLanguage = null
        val target = chain.firstOrNull()
        if (target == null) {
            Log.i(TAG, "No ${language.nativeName} source for this title")
            _uiState.update { it.copy(audioLanguageSwitching = null) }
            showPlayerNotice(context.getString(com.nuvio.tv.R.string.audio_language_not_found, language.nativeName), NOTICE_MS)
            return@launch
        }
        val position = (currentPlaybackPositionMs() ?: _playbackTimeline.value.currentPosition).coerceAtLeast(0L)
        Log.i(TAG, "Playing the ${language.nativeName} source from ${position / 1000} s")
        AutoStreamSession.begin(
            videoId = currentVideoId ?: videoId,
            current = target,
            candidates = chain.drop(1),
            config = SmartScraperEnvironment.config.autoStream,
            wantedLanguages = setOf(language.code)
        )
        // RCTV: a new source with both languages (a "dual" file, English first) plays the one chosen,
        // not the one it starts with, nor the English one picked before.
        pendingAudioLanguage = language
        pendingAudioLanguageUntilMs = System.currentTimeMillis() + PENDING_LANGUAGE_MS
        persistedTrackPreference = persistedTrackPreference?.copy(audio = null)
            ?.takeUnless { it.audio == null && it.subtitle == null }
        switchToSourceStream(target)
        _uiState.update {
            it.copy(
                pendingSeekPosition = position.takeIf { p -> p > 0L },
                currentAudioLanguage = language,
                audioLanguageSwitching = null
            )
        }
        val summary = AutoStreamEngine.summary(SmartScraperEnvironment.normalize(target).release, language)
        showPlayerNotice(summary.ifBlank { language.nativeName }, NOTICE_MS)
        // The subtitle follows, once the new source shows (its own tracks are known then).
        val waitUntil = System.currentTimeMillis() + SUBTITLE_FOLLOW_WAIT_MS
        delay(1_000)
        while (!hasRenderedFirstFrame && System.currentTimeMillis() < waitUntil) delay(300)
        followAudioWithSubtitle(language)
    }
}

private const val SUBTITLE_FOLLOW_WAIT_MS = 30_000L

/**
 * RCTV: the language just chosen ([PlayerRuntimeController.pendingAudioLanguage]) on the source
 * swapped in for it: once its tracks show one in that language (by its code, else its name:
 * "Latino", "Español"), that one plays and is remembered. A file whose tracks don't say is that
 * source's language already.
 */
internal fun PlayerRuntimeController.applyPendingAudioLanguage(audioTracks: List<TrackInfo>) {
    val language = pendingAudioLanguage ?: return
    if (System.currentTimeMillis() > pendingAudioLanguageUntilMs) {
        pendingAudioLanguage = null
        return
    }
    if (audioTracks.isEmpty()) return
    val index = audioTracks.indexOfFirst { AudioLanguage.ofCode(it.language) == language }
        .takeIf { it >= 0 }
        ?: audioTracks.indexOfFirst { AudioLanguage.ofCode(it.language) == null && audioLanguageOfName(it.name) == language }
    // Not in these tracks (still the old source's, or a file that doesn't say): looked at again.
    if (index < 0) return
    pendingAudioLanguage = null
    val selected = _uiState.value.selectedAudioTrackIndex
    if (selected == index || (selected < 0 && audioTracks[index].isSelected)) return
    Log.i(TAG, "The new source plays its ${language.nativeName} track")
    rememberAudioSelection(index)
    selectAudioTrack(index)
    _uiState.update { it.copy(selectedAudioTrackIndex = index, currentAudioLanguage = language) }
}

/** A track's language from its name ("Latino", "Español 5.1", "English"). */
private fun audioLanguageOfName(name: String?): AudioLanguage? {
    val value = name?.lowercase() ?: return null
    return when {
        Regex("latino|espa[ñn]ol|castellano|spanish").containsMatchIn(value) -> AudioLanguage.SPANISH
        Regex("english|ingl[eé]s").containsMatchIn(value) -> AudioLanguage.ENGLISH
        else -> null
    }
}

/**
 * RCTV: the audio changed to [language]: a subtitle that's on changes to that language too (the
 * file's own track in it, else the addons' best one, synced to the audio on its own); subtitles
 * that are off stay off, and one already in that language stays.
 */
internal fun PlayerRuntimeController.followAudioWithSubtitle(language: AudioLanguage) {
    val state = _uiState.value
    val addonOn = state.selectedAddonSubtitle
    val internalOn = state.subtitleTracks.firstOrNull { it.index == state.selectedSubtitleTrackIndex && !it.isForced }
    if (addonOn == null && internalOn == null) return
    val onLanguage = subtitleLanguageOf(addonOn?.lang ?: internalOn?.language ?: internalOn?.name)
    if (onLanguage == language) return

    // The file's own subtitle in that language (not a forced one) first.
    val track = state.subtitleTracks.firstOrNull { !it.isForced && subtitleLanguageOf(it.language ?: it.name) == language }
    if (track != null) {
        autoSubtitleSelected = true
        pendingAddonSubtitleLanguage = null
        pendingAddonSubtitleTrackId = null
        resetSubtitleAutoSyncState()
        rememberInternalSubtitleSelection(track.index)
        selectSubtitleTrack(track.index)
        Log.i(TAG, "Subtitles follow the audio: the file's ${language.nativeName} track")
        return
    }
    // Else the addons' first one in it (they come best first).
    val subtitle = state.addonSubtitles.firstOrNull { subtitleLanguageOf(it.lang) == language } ?: run {
        Log.i(TAG, "No ${language.nativeName} subtitle to follow the audio")
        return
    }
    autoSubtitleSelected = true
    rememberAddonSubtitleSelection(subtitle)
    selectAddonSubtitle(subtitle)
    Log.i(TAG, "Subtitles follow the audio: ${language.nativeName}")
}

/** A subtitle's language from its code or name ("spa", "es-419", "Spanish", "Español (Latino)"...). */
private fun subtitleLanguageOf(text: String?): AudioLanguage? {
    val value = text?.trim()?.lowercase() ?: return null
    AudioLanguage.ofCode(value)?.let { return it }
    return when {
        Regex("spanish|espa[ñn]ol|castellano|latino").containsMatchIn(value) -> AudioLanguage.SPANISH
        Regex("english|ingl[eé]s").containsMatchIn(value) -> AudioLanguage.ENGLISH
        else -> null
    }
}

/**
 * The title's sources in [language], the best first (Auto Stream's rules first, then any right one);
 * null when it has none. RCTV: Spanish comes from LatinoDebrid and the LATAM addon (and AIOStreams'
 * dubbed setup), English from the others (Torrentio, AIOStreams...); the rest only after them.
 */
internal suspend fun PlayerRuntimeController.languageChain(language: AudioLanguage): List<Stream>? {
    val isEpisode = contentType in listOf("series", "tv") && currentSeason != null && currentEpisode != null
    val type = contentType ?: "movie"
    val videoId = (if (isEpisode) currentVideoId ?: contentId else contentId) ?: return null
    val streams = titleStreams(type, videoId, if (isEpisode) currentSeason else null, if (isEpisode) currentEpisode else null)
    val request = currentSourceRequest(language)
    val playing = currentStreamUrl
    val auto = SmartScraperEnvironment.autoStreamRank(streams, request)
    var chain = auto.candidates
        .filter { it.languageMatch }
        .flatMap { candidate -> listOf(candidate.stream) + candidate.copies.map { it.stream } }
    if (chain.isEmpty()) {
        // Beyond Auto Stream's limits (bigger, 7.1...): any right source in that language.
        chain = SmartScraperEnvironment.rank(streams, request).all
            .filter { language in it.audioLanguages && (it.rejection !in UNUSABLE || foundByIdUnderItsName(it, language, request)) }
            .map { it.stream }
    }
    chain = chain.filterNot { it.getStreamUrl() != null && it.getStreamUrl() == playing }
    return preferredProviders(chain, language).ifEmpty { null }
}

/** What plays (the movie, or the episode), as the Smart Scraper looks for its sources; [language]: the audio wanted. */
internal fun PlayerRuntimeController.currentSourceRequest(language: AudioLanguage?): SmartSourceRequest {
    val isEpisode = contentType in listOf("series", "tv") && currentSeason != null && currentEpisode != null
    val durationMinutes = (_exoPlayer?.duration ?: 0L).takeIf { it > 0 }?.let { (it / 60_000L).toInt() }
    return SmartSourceRequest(
        title = contentName ?: title,
        alternateTitles = listOfNotNull(title.takeIf { it.isNotBlank() && it != contentName }),
        year = SmartSourceRequest.yearOf(year),
        isSeries = isEpisode,
        season = if (isEpisode) currentSeason else null,
        episode = if (isEpisode) currentEpisode else null,
        imdbId = contentId?.takeIf { it.startsWith("tt") }?.substringBefore(':'),
        runtimeMinutes = durationMinutes,
        equivalentEpisodes = if (isEpisode) {
            EpisodeOrderRegistry.equivalentEpisodes(contentId, currentSeason, currentEpisode)
        } else {
            emptySet()
        },
        preferredLanguage = language,
        originalLanguage = AudioLanguage.ofCode(contentLanguage),
        originalLanguageCode = contentLanguage,
        // RCTV: the version chosen in the movie's Extras stays (its scenes, its times).
        edition = AutoStreamSession.current(currentVideoId)?.edition
    )
}

/**
 * [chain] with the providers meant for [language] first (in their order: the chain is already in
 * the servers' order, AIO Stream Dubbed, LatinoDebrid, Addon LATAM for Spanish), the others after.
 */
private fun preferredProviders(chain: List<Stream>, language: AudioLanguage): List<Stream> {
    val (preferred, others) = chain.partition { stream ->
        val provider = runCatching { SmartScraperEnvironment.normalize(stream).provider }.getOrNull()
            ?: return@partition false
        val spanishServer = provider.family == ProviderFamily.LATINODEBRID ||
            provider.family == ProviderFamily.LATAM ||
            (provider.family == ProviderFamily.AIOSTREAMS && provider.variant == ProviderVariant.DUBBED)
        if (language == AudioLanguage.SPANISH) spanishServer else !spanishServer
    }
    return preferred + others
}

/**
 * RCTV: a Spanish server's source (found by the title's id) named by its Spanish title ("Batman:
 * El caballero de la noche" for The Dark Knight): the right movie under another name. Never a
 * movie whose name holds this one's with other words that aren't Spanish (owner: "The Beast"
 * never plays "Heart of the Beast").
 */
private fun foundByIdUnderItsName(
    scored: com.nuvio.tv.core.smartscraper.ScoredSource,
    language: AudioLanguage,
    request: com.nuvio.tv.core.smartscraper.SmartSourceRequest
): Boolean {
    if (language != AudioLanguage.SPANISH || scored.rejection != RejectReason.WRONG_TITLE) return false
    if (!scored.source.namesInSpanish) return false
    return request.isSeries ||
        com.nuvio.tv.core.smartscraper.TitleMatcher.sameMovieTitle(scored.release.title, request) ||
        com.nuvio.tv.core.smartscraper.TitleMatcher.spanishNameOf(scored.release.title, request, scored.titleMatch)
}

/** Sources that can't be played as they are. */
private val UNUSABLE = setOf(
    RejectReason.NOT_PLAYABLE,
    RejectReason.NOT_CACHED,
    RejectReason.LOW_QUALITY_SOURCE,
    RejectReason.WRONG_TITLE
)

/** The title's streams: the sources panel's when it has them, else every addon's (all at once). */
private suspend fun PlayerRuntimeController.titleStreams(
    type: String,
    videoId: String,
    season: Int?,
    episode: Int?
): List<Stream> {
    val requestKey = buildSourceRequestKey(type = type, videoId = videoId, season = season, episode = episode)
    val loaded = _uiState.value.sourceAllStreams
    if (requestKey == sourceStreamsCacheRequestKey && sourceStreamsFetchCompleted && loaded.isNotEmpty()) return loaded
    var latest: List<Stream> = emptyList()
    withTimeoutOrNull(LANGUAGE_SEARCH_TIMEOUT_MS) {
        streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = videoId,
            season = season,
            episode = episode
        ).collect { result ->
            if (result is NetworkResult.Success) latest = result.data.flatMap { it.streams }
        }
    }
    return latest
}

/** A short line over the picture (what's happening), gone after [durationMs]. */
internal fun PlayerRuntimeController.showPlayerNotice(text: String, durationMs: Long) {
    hideStreamSourceIndicatorJob?.cancel()
    _uiState.update { it.copy(showStreamSourceIndicator = true, streamSourceIndicatorText = text) }
    hideStreamSourceIndicatorJob = scope.launch {
        delay(durationMs)
        _uiState.update { it.copy(showStreamSourceIndicator = false) }
    }
}
