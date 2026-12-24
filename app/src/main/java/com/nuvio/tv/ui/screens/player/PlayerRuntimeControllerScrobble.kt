package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.nuvio.tv.data.local.toTrackPreference

internal fun PlayerRuntimeController.preparePlaybackBeforeStart(
    url: String,
    headers: Map<String, String>,
    loadSavedProgress: Boolean
) {
    val playbackRequest = PlayerMediaSourceFactory.normalizePlaybackRequest(url, headers)
    val playbackUrl = playbackRequest.url
    val playbackHeaders = playbackRequest.headers
    if (playbackUrl != currentStreamUrl || playbackHeaders != currentHeaders) {
        currentStreamUrl = playbackUrl
        currentHeaders = playbackHeaders
        _uiState.update { it.copy(currentStreamUrl = playbackUrl) }
    }

    logSwitchTrace(
        stage = "prepare-playback-before-start",
        message = "urlHash=${playbackUrl.hashCode().toUInt().toString(16)} loadSavedProgress=$loadSavedProgress " +
            "clearPendingSwitchPref=true"
    )
    val clickElapsedMs = launchStartedAtElapsedMs
        ?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L) }
        ?: -1L
    queuePlaybackRawEventLine(
        "PREPARE_PLAYBACK: clickElapsedMs=$clickElapsedMs host=${playbackUrl.safeScrobbleHost()} " +
            "loadSavedProgress=$loadSavedProgress currentSeason=${currentSeason ?: -1} " +
            "currentEpisode=${currentEpisode ?: -1} streamName=${_uiState.value.currentStreamName ?: "n/a"}"
    )
    clearPendingEngineSwitchTrackPreference()
    playbackPreparationJob?.cancel()

    // Fire-and-forget: warm the Trakt episode mapping in the background.
    traktMappingJob?.cancel()
    traktMappingJob = scope.launch {
        warmTraktEpisodeMappingForCurrentPlayback()
    }

    playbackPreparationJob = scope.launch {
        setLoadingStatus(
            phase = "preparing_metadata",
            message = context.getString(com.nuvio.tv.R.string.player_loading_preparing)
        )
        refreshScrobbleItem()
        if (persistedTrackPreference == null) {
            contentId?.let { id ->
                val loaded = trackPreferenceDataStore.load(id)?.toTrackPreference()
                logSwitchTrace(
                    stage = "track-pref-load",
                    message = "contentId=$id loadedAudio=${loaded?.audio?.language}/${loaded?.audio?.name} " +
                        "loadedSubtitle=${loaded?.subtitle?.javaClass?.simpleName ?: "none"}"
                )
                Log.d(
                    PlayerRuntimeController.TAG,
                    "TRACK_PREF load: contentId=$id S${currentSeason}E${currentEpisode} " +
                        "result=${if (loaded == null) "null (no saved preference)" else "audio=${loaded.audio?.language}/${loaded.audio?.name} subtitle=${loaded.subtitle?.javaClass?.simpleName}"}"
                )
                persistedTrackPreference = loaded
            } ?: Log.d(PlayerRuntimeController.TAG, "TRACK_PREF load: skipped (contentId is null)")
        } else {
            Log.d(
                PlayerRuntimeController.TAG,
                "TRACK_PREF load: skipped (persistedTrackPreference already set: " +
                    "audio=${persistedTrackPreference?.audio?.language}/${persistedTrackPreference?.audio?.name} " +
                    "subtitle=${persistedTrackPreference?.subtitle?.javaClass?.simpleName})"
            )
            logSwitchTrace(
                stage = "track-pref-load",
                message = "skipped=true reason=persisted-already-set " +
                    "audio=${persistedTrackPreference?.audio?.language}/${persistedTrackPreference?.audio?.name} " +
                    "subtitle=${persistedTrackPreference?.subtitle?.javaClass?.simpleName ?: "none"}"
            )
        }
        // Subtitle delay is keyed per-videoId, so it is loaded separately
        // from the track selection above. This happens before
        // initializePlayer() because the renderers factory snapshots
        // subtitleDelayUs from _uiState.value.subtitleDelayMs on build.
        // RCTV (owner, 24 Dec 2026): another video (episode or release) starts with its own saved
        // delay, or with none: Young Sheldon S3E13's own subtitles came out 6 s late, S3E12's sync
        // shift kept on. The same one started again (a retry) keeps the delay it has.
        val delayOwner = subtitleDelayOwnerNow()
        if (delayOwner != subtitleDelayOwner) {
            subtitleDelayOwner = delayOwner
            // RCTV (owner's rule): only this release's own correction (see subtitleCorrectionKey).
            val savedDelayMs = subtitleCorrectionKey()
                ?.let { trackPreferenceDataStore.loadSubtitleDelayMs(it) }
                ?.takeIf { it != 0 } ?: 0
            subtitleDelayUs.set(savedDelayMs.toLong() * 1000L)
            _uiState.update { it.copy(subtitleDelayMs = savedDelayMs) }
            subtitleDelayByApp = savedDelayMs != 0
            setSubtitleTimeScale(1.0)
            Log.d(
                PlayerRuntimeController.TAG,
                "TRACK_PREF load: subtitleDelayMs=$savedDelayMs for this video " +
                    if (savedDelayMs != 0) "(its saved one)" else "(none saved)"
            )
        }
        contentId?.takeIf { it.isNotBlank() }?.let { id ->
            trackPreferenceDataStore.loadPlaybackSpeed(id)?.let { speed ->
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        // Load saved watch progress BEFORE player init.
        // This eliminates the race condition where ExoPlayer's STATE_READY
        // callback fired before the DB read completed, causing the resume
        // seek to be silently skipped — the player would start from 0:00
        // or hang in buffering after a late seek.
        if (loadSavedProgress) {
            recordLoadingDiagnosticEvent(
                phase = "loading_saved_progress",
                message = context.getString(com.nuvio.tv.R.string.player_loading_preparing)
            )
            loadSavedProgressSuspend(currentSeason, currentEpisode)
        }
        // RCTV (owner: "¿cómo tú no puedes saber antes?"): a live channel is read a moment before it
        // plays; a version (or the game's channel) whose video isn't arriving gives way to one that is.
        var startUrl = playbackUrl
        var startHeaders = playbackHeaders
        if (isLiveTvPlayback && !isDvrPlayback && !liveRecordingPlayback) {
            val (checkedUrl, checkedHeaders) = checkedLiveStart(playbackUrl, playbackHeaders)
            if (checkedUrl != playbackUrl || checkedHeaders != playbackHeaders) {
                startUrl = checkedUrl
                startHeaders = checkedHeaders
                currentStreamUrl = checkedUrl
                currentHeaders = checkedHeaders
                currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
                    url = checkedUrl,
                    filename = currentFilename,
                    responseHeaders = currentStreamResponseHeaders
                )
                _uiState.update { it.copy(currentStreamUrl = checkedUrl) }
            }
        }
        recordLoadingDiagnosticEvent(
            phase = "initializing_player",
            message = context.getString(com.nuvio.tv.R.string.player_loading_building)
        )
        initializePlayer(startUrl, startHeaders)
    }
}

private fun String.safeScrobbleHost(): String {
    return runCatching {
        android.net.Uri.parse(this).host ?: substringBefore("://").takeIf { it.isNotBlank() } ?: "unknown"
    }.getOrDefault("unknown")
}

internal suspend fun PlayerRuntimeController.warmTraktEpisodeMappingForCurrentPlayback() {
    if (!traktEpisodeMappingService.isTraktAuthenticated()) {
        currentTraktEpisodeMapping = null
        currentTraktEpisodeMappingKey = null
        return
    }

    val normalizedType = contentType?.lowercase()
    if (normalizedType !in listOf("series", "tv")) {
        currentTraktEpisodeMapping = null
        currentTraktEpisodeMappingKey = null
        return
    }

    val resolvedContentId = contentId?.takeIf { it.isNotBlank() } ?: run {
        currentTraktEpisodeMapping = null
        currentTraktEpisodeMappingKey = null
        return
    }
    val season = currentSeason ?: run {
        currentTraktEpisodeMapping = null
        currentTraktEpisodeMappingKey = null
        return
    }
    val episode = currentEpisode ?: run {
        currentTraktEpisodeMapping = null
        currentTraktEpisodeMappingKey = null
        return
    }

    currentTraktEpisodeMapping = withTimeoutOrNull(12_000L) {
        traktEpisodeMappingService.prefetchEpisodeMapping(
            contentId = resolvedContentId,
            contentType = contentType,
            videoId = currentVideoId,
            season = season,
            episode = episode
        )
    }
    currentTraktEpisodeMappingKey = currentEpisodeMappingCacheKey()
}

internal fun PlayerRuntimeController.currentEpisodeMappingCacheKey(): String? {
    val resolvedContentId = contentId?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val resolvedType = contentType?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
    val season = currentSeason ?: return null
    val episode = currentEpisode ?: return null
    val videoId = currentVideoId?.trim().orEmpty()
    return "$resolvedType|$resolvedContentId|$videoId|$season|$episode"
}
