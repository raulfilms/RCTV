package com.nuvio.tv.ui.screens.player

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.nuvio.tv.core.debrid.DirectDebridResolver
import com.nuvio.tv.core.debrid.DirectDebridStreamPreparer
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackSessionStore
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackProgressStore
import com.nuvio.tv.core.cloud.CloudLibraryRepository
import com.nuvio.tv.core.plugin.PluginManager
import com.nuvio.tv.core.player.StreamAutoPlayPolicy
import com.nuvio.tv.core.tracking.TrackingScrobbleCoordinator
import com.nuvio.tv.core.torrent.TorrentService
import com.nuvio.tv.core.torrent.TorrentSettings
import com.nuvio.tv.data.local.AudioDelayRouteDataStore
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.DeviceLocalPlayerPreferences
import com.nuvio.tv.data.local.MDBListSettingsDataStore
import com.nuvio.tv.data.local.StreamLinkCacheDataStore
import com.nuvio.tv.data.local.StreamBadgeSettingsDataStore
import com.nuvio.tv.data.repository.ParentalGuideRepository
import com.nuvio.tv.data.repository.MDBListRepository
import com.nuvio.tv.data.repository.SkipIntroRepository
import com.nuvio.tv.data.repository.TraktEpisodeMappingService
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.StreamRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.local.TraktAuthDataStore
import com.nuvio.tv.data.local.TraktSettingsDataStore
import com.nuvio.tv.data.local.TrailerSettingsDataStore
import com.nuvio.tv.data.local.WatchedSeriesStateHolder
import com.nuvio.tv.data.repository.TraktRelatedService
import com.nuvio.tv.data.trailer.TrailerService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val watchProgressRepository: WatchProgressRepository,
    private val metaRepository: MetaRepository,
    private val streamRepository: StreamRepository,
    private val addonRepository: AddonRepository,
    private val pluginManager: PluginManager,
    private val subtitleRepository: com.nuvio.tv.domain.repository.SubtitleRepository,
    private val parentalGuideRepository: ParentalGuideRepository,
    private val trackingScrobbleCoordinator: TrackingScrobbleCoordinator,
    private val traktEpisodeMappingService: TraktEpisodeMappingService,
    private val skipIntroRepository: SkipIntroRepository,
    private val playerSettingsDataStore: PlayerSettingsDataStore,
    private val deviceLocalPlayerPreferences: DeviceLocalPlayerPreferences,
    private val streamLinkCacheDataStore: StreamLinkCacheDataStore,
    private val streamBadgeSettingsDataStore: StreamBadgeSettingsDataStore,
    private val bingeGroupCacheDataStore: com.nuvio.tv.data.local.BingeGroupCacheDataStore,
    private val layoutPreferenceDataStore: com.nuvio.tv.data.local.LayoutPreferenceDataStore,
    private val watchedItemsPreferences: com.nuvio.tv.data.local.WatchedItemsPreferences,
    private val watchedSeriesStateHolder: WatchedSeriesStateHolder,
    private val trackPreferenceDataStore: com.nuvio.tv.data.local.TrackPreferenceDataStore,
    private val audioDelayRouteDataStore: AudioDelayRouteDataStore,
    private val torrentService: TorrentService,
    private val torrentSettings: TorrentSettings,
    private val tmdbService: TmdbService,
    private val tmdbMetadataService: TmdbMetadataService,
    private val tmdbSettingsDataStore: TmdbSettingsDataStore,
    private val mdbListRepository: MDBListRepository,
    private val mdbListSettingsDataStore: MDBListSettingsDataStore,
    private val trailerPlayerPool: com.nuvio.tv.core.player.TrailerPlayerPool,
    private val trailerService: TrailerService,
    private val trailerSettingsDataStore: TrailerSettingsDataStore,
    private val traktRelatedService: TraktRelatedService,
    private val traktAuthDataStore: TraktAuthDataStore,
    private val traktSettingsDataStore: TraktSettingsDataStore,
    private val directDebridResolver: DirectDebridResolver,
    private val directDebridStreamPreparer: DirectDebridStreamPreparer,
    private val cloudLibraryRepository: CloudLibraryRepository,
    private val cloudPlaybackProgressStore: CloudLibraryPlaybackProgressStore,
    private val cloudPlaybackSessionStore: CloudLibraryPlaybackSessionStore,
    private val streamBadgePresentation: com.nuvio.tv.core.streams.StreamBadgePresentation,
    private val playbackIssueReportRepository: com.nuvio.tv.data.repository.PlaybackIssueReportRepository,
    private val externalPlaybackTracker: com.nuvio.tv.core.player.ExternalPlaybackTracker,
    private val subtitleFileCache: com.nuvio.tv.core.player.SubtitleFileCache,
    private val tvRecommendationManager: com.nuvio.tv.core.recommendations.TvRecommendationManager,
    private val libraryRepository: com.nuvio.tv.domain.repository.LibraryRepository,
    /** RCTV (owner): the bug button in the player opens the bug report's list. */
    private val bugReports: com.nuvio.tv.core.bugreport.BugReports,
    profileManager: com.nuvio.tv.core.profile.ProfileManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    init {
        // Release trailer player codec resources so the full-screen player can
        // claim hardware decoders without contention (prevents black screen).
        trailerPlayerPool.yield()
    }

    internal val controller = PlayerRuntimeController(
        context = context,
        watchProgressRepository = watchProgressRepository,
        metaRepository = metaRepository,
        streamRepository = streamRepository,
        addonRepository = addonRepository,
        pluginManager = pluginManager,
        subtitleRepository = subtitleRepository,
        parentalGuideRepository = parentalGuideRepository,
        trackingScrobbleCoordinator = trackingScrobbleCoordinator,
        traktEpisodeMappingService = traktEpisodeMappingService,
        skipIntroRepository = skipIntroRepository,
        playerSettingsDataStore = playerSettingsDataStore,
        deviceLocalPlayerPreferences = deviceLocalPlayerPreferences,
        streamLinkCacheDataStore = streamLinkCacheDataStore,
        streamBadgeSettingsDataStore = streamBadgeSettingsDataStore,
        bingeGroupCacheDataStore = bingeGroupCacheDataStore,
        layoutPreferenceDataStore = layoutPreferenceDataStore,
        watchedItemsPreferences = watchedItemsPreferences,
        trackPreferenceDataStore = trackPreferenceDataStore,
        audioDelayRouteDataStore = audioDelayRouteDataStore,
        torrentService = torrentService,
        torrentSettings = torrentSettings,
        tmdbService = tmdbService,
        tmdbMetadataService = tmdbMetadataService,
        tmdbSettingsDataStore = tmdbSettingsDataStore,
        directDebridResolver = directDebridResolver,
        directDebridStreamPreparer = directDebridStreamPreparer,
        cloudLibraryRepository = cloudLibraryRepository,
        cloudPlaybackProgressStore = cloudPlaybackProgressStore,
        cloudPlaybackSessionStore = cloudPlaybackSessionStore,
        streamBadgePresentation = streamBadgePresentation,
        playbackIssueReportRepository = playbackIssueReportRepository,
        tvRecommendationManager = tvRecommendationManager,
        profileId = savedStateHandle.get<String>("profileId")?.toIntOrNull()
            ?: profileManager.activeProfileId.value,
        savedStateHandle = savedStateHandle,
        scope = viewModelScope
    )

    private val postPlayRecommendationController = PostPlayRecommendationController(
        playbackController = controller,
        playerSettingsDataStore = playerSettingsDataStore,
        metaRepository = metaRepository,
        tmdbService = tmdbService,
        tmdbMetadataService = tmdbMetadataService,
        tmdbSettingsDataStore = tmdbSettingsDataStore,
        mdbListRepository = mdbListRepository,
        mdbListSettingsDataStore = mdbListSettingsDataStore,
        traktRelatedService = traktRelatedService,
        traktAuthDataStore = traktAuthDataStore,
        traktSettingsDataStore = traktSettingsDataStore,
        layoutPreferenceDataStore = layoutPreferenceDataStore,
        watchProgressRepository = watchProgressRepository,
        watchedSeriesStateHolder = watchedSeriesStateHolder,
        trailerService = trailerService,
        trailerSettingsDataStore = trailerSettingsDataStore,
        trailerPlayerPool = trailerPlayerPool,
        scope = viewModelScope
    )

    val uiState: StateFlow<PlayerUiState>
        get() = controller.uiState

    val playbackTimeline: StateFlow<PlaybackTimelineState>
        get() = controller.playbackTimeline

    /**
     * RCTV (seek preview): the window over the timeline while the remote moves it (null when it
     * isn't being moved): where it is, its picture, and whether this movie gives pictures.
     */
    val seekPreview: StateFlow<SeekPreviewUi?> = combine(
        controller.uiState.map { it.pendingPreviewSeekPosition }.distinctUntilChanged(),
        controller.seekPreviewFrames.image,
        controller.seekPreviewFrames.showsPictures
    ) { position, image, showsPictures ->
        position?.let { SeekPreviewUi(positionMs = it, image = image, showsPictures = showsPictures) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val postPlayRecommendationUiState: StateFlow<PostPlayRecommendationUiState>
        get() = postPlayRecommendationController.uiState

    val effectiveAutoplayEnabled = playerSettingsDataStore.playerSettings
        .map(StreamAutoPlayPolicy::isEffectivelyEnabled)
        .distinctUntilChanged()

    val exoPlayer: ExoPlayer?
        get() = controller.exoPlayer

    fun getCurrentStreamUrl(): String = controller.getCurrentStreamUrl()

    fun getCurrentHeaders(): Map<String, String> = controller.getCurrentHeaders()

    fun getCurrentFileSizeBytes(): Long? = controller.currentVideoSize

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getPlayerNativeMemoryBytes(): Long? {
        val allocator = controller._loadControl?.allocator as? androidx.media3.exoplayer.upstream.DefaultAllocator ?: return null
        return allocator.totalBytesAllocated.toLong().coerceAtLeast(0L)
    }

    fun stopAndRelease() {
        postPlayRecommendationController.stop()
        controller.stopAndRelease()
    }

    /** RCTV: the account's recording playing is still being recorded (its end is live). */
    fun recordingStillGrowing(): Boolean = controller.recordingStillGrowing()

    /**
     * RCTV (owner, 28 Dec 2026: "que siga el rolo"): the channel's live goes right after the account's
     * recording that's ending, in this same player, so it plays on with no loading screen. False: it
     * can't (the switch at the end happens as before).
     */
    fun queueLiveAfterRecording(url: String, name: String, logo: String?, timeShift: Boolean = false): Boolean =
        controller.queueLiveAfterRecording(url, name, logo, timeShift)

    /** RCTV time-shift: the real time where the channel's live playlist starts now (null: unknown). */
    fun liveWindowStartMs(): Long? = controller.liveWindowStartMs()

    /** RCTV time-shift: what plays stops (the next channel is asked of the VPS: never two connections). */
    fun stopForLiveSwitch(name: String, logo: String?) {
        controller.stopForLiveSwitch(name, logo)
    }

    /** RCTV (Networks): plays another Live TV channel in this same player. */
    fun switchLiveChannel(url: String, name: String, logo: String?) {
        controller.switchToLiveChannel(url, name, logo)
    }

    /** RCTV redesign: the chosen channel can't be opened: the player is on it, with his channel screen. */
    fun showLiveChannelUnavailable(name: String, logo: String?) {
        controller.showLiveChannelUnavailable(name, logo)
    }

    /**
     * RCTV (owner, the DVR): plays the channel's recording (catch-up) from [startPositionMs] in this
     * same player, or ([recording] false) its live stream again. [cloud]: the account's own Cloud
     * DVR recording.
     */
    fun playLiveRecording(
        url: String,
        name: String,
        logo: String?,
        recording: Boolean,
        startPositionMs: Long = 0L,
        cloud: Boolean = false,
        /** RCTV Skip Ads: the account's recording playing (its ad breaks). */
        recordingId: String? = null
    ) {
        controller.switchToLiveChannel(
            url,
            name,
            logo,
            recording = recording,
            startPositionMs = startPositionMs,
            cloudRecording = cloud,
            cloudRecordingId = recordingId
        )
    }

    fun playPostPlayTrailer() {
        postPlayRecommendationController.playTrailer()
    }

    fun onPostPlayTrailerEnded() {
        postPlayRecommendationController.onTrailerEnded()
    }

    fun showPreviousPostPlayRecommendation() {
        postPlayRecommendationController.showPreviousRecommendation()
    }

    fun showNextPostPlayRecommendation() {
        postPlayRecommendationController.showNextRecommendation()
    }

    fun returnToPlayerFromPostPlay() {
        postPlayRecommendationController.returnToPlayer()
    }

    fun scheduleHideControls() {
        controller.scheduleHideControls()
    }

    fun onUserInteraction() {
        controller.onUserInteraction()
    }

    fun hideControls() {
        controller.hideControls()
    }

    /** RCTV movie controls: the movie playing is in the watchlist (or the library). */
    val isInWatchlist: StateFlow<Boolean> = run {
        val id = controller.contentId?.takeIf { it.isNotBlank() }
        val type = controller.contentType?.takeIf { it.isNotBlank() }
        if (id == null || type == null) {
            MutableStateFlow(false)
        } else {
            combine(
                libraryRepository.isInWatchlist(id, type),
                libraryRepository.isInLibrary(id, type)
            ) { watchlist, library -> watchlist || library }
                .catch { emit(false) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
        }
    }

    /** RCTV movie controls' bookmark: adds the movie to the watchlist, or takes it out. */
    fun toggleWatchlist() {
        val id = controller.contentId?.takeIf { it.isNotBlank() } ?: return
        val type = controller.contentType?.takeIf { it.isNotBlank() } ?: return
        val state = controller.uiState.value
        val ids = com.nuvio.tv.data.repository.parseContentIds(id)
        val input = com.nuvio.tv.domain.model.LibraryEntryInput(
            itemId = id,
            itemType = type,
            title = controller.contentName?.takeIf { it.isNotBlank() } ?: state.title.ifBlank { controller.title },
            year = controller.year?.let { Regex("(\\d{4})").find(it)?.value?.toIntOrNull() },
            traktId = ids.trakt,
            imdbId = ids.imdb,
            tmdbId = ids.tmdb,
            poster = controller.poster,
            background = controller.backdrop,
            logo = state.logo ?: controller.logo,
            description = state.description
        )
        viewModelScope.launch {
            runCatching { libraryRepository.toggleDefault(input) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }

    /** RCTV title controls' quality indicator: "4K", "Full HD" or "HD" for the picture playing; null: none. */
    fun videoQualityLabel(): String? {
        val size = if (controller.isUsingMpvEngine()) controller.mpvView?.videoSizeNow() else null
        return com.nuvio.tv.ui.screens.player.videoQualityLabel(
            size?.first ?: controller.currentVideoWidth,
            size?.second ?: controller.currentVideoHeight
        )
    }

    fun attachHostActivity(activity: android.app.Activity?) {
        controller.attachHostActivity(activity)
    }

    fun attachMpvView(view: NuvioMpvSurfaceView?) {
        controller.attachMpvView(view)
    }

    /** Sentry RCTV-TV-3: libmpv couldn't load on this TV right now: back to ExoPlayer. */
    fun onMpvUnavailable() {
        controller.onMpvUnavailableAtScreen()
    }

    fun pauseForLifecycle() {
        controller.pauseForLifecycle()
    }

    fun resumeForLifecycle() {
        controller.resumeForLifecycle()
    }

    /**
     * RCTV (owner): the app left the screen: something from the IPTV playing lets its stream and the
     * provider's connection go (rebuilt when the app is back).
     */
    fun releaseIptvForBackground() {
        controller.releaseIptvStreamForBackground()
    }

    /** RCTV (the DVR): the person paused it (a channel stalling or reconnecting isn't a pause). */
    fun isPausedByPerson(): Boolean = controller.userPausedManually

    /** RCTV: a live channel plays again after the app was in the background (not left paused). */
    fun clearLifecyclePause() {
        controller.userPausedManually = false
    }

    fun startInitialPlaybackIfNeeded() {
        controller.startInitialPlaybackIfNeeded()
    }

    /** RCTV time-shift (owner, 1 Jan 2027): [channel] plays through the VPS ([PlayerRuntimeController.followGameThroughVps]). */
    fun followGameThroughVps(openedUrl: String?, channel: com.nuvio.tv.domain.model.LiveTvChannel) {
        controller.followGameThroughVps(openedUrl, channel)
    }

    /** What opens a game's next channel through the VPS (null: nothing, it opens by itself). */
    fun openGameChannelsWith(opener: ((com.nuvio.tv.domain.model.LiveTvChannel) -> Boolean)?) {
        controller.liveGameOpener = opener
    }

    /** RCTV: the route's address, as it was opened. */
    val initialStreamUrl: String get() = controller.initialStreamUrl

    /** RCTV (owner, 17 Dec): a recording opened from the DVR is the first thing played ([LiveDvrHandoff.Opening]). */
    fun startWithCloudRecording(start: LiveDvrStart, name: String, logo: String?) {
        controller.startWithCloudRecording(start.url, name, logo, start.startPositionMs, start.recordingId)
    }

    /**
     * RCTV (owner, 24 Dec 2026): the recording's end was handled while it goes on playing (it had
     * ended before its end): a later end is seen again.
     */
    fun recordingEndHandled() {
        controller._uiState.update { it.copy(liveRecordingEnded = false) }
    }

    fun onEvent(event: PlayerEvent) {
        controller.onEvent(event)
    }

    /** RCTV (owner): OK held on CC: the subtitles on screen are synced again (as turning them off and on). */
    /** RCTV (owner): the live channel's version picked in Quality (4K, 1080p...). */
    fun playLiveVersion(url: String) {
        controller.playLiveVersion(url)
    }

    /** RCTV (owner): a game's version picked in Quality ([index]: Version index + 1; null = Auto). */
    fun playGameVersion(index: Int?) {
        controller.playGameVersion(index)
    }

    fun resyncSubtitles() {
        controller.resyncSubtitlesNow()
    }

    /** RCTV (owner): the player's bug button: the list of problems shows over the player. */
    fun openBugReport() {
        bugReports.open()
    }

    fun bindExoSubtitleView(subtitleView: androidx.media3.ui.SubtitleView?) {
        controller.bindExoSubtitleView(subtitleView)
    }

    fun consumePendingExitReason() {
        controller.consumePendingExitReason()
    }

    override fun onCleared() {
        postPlayRecommendationController.stop()
        controller.onCleared()
        // Allow the trailer player to be re-created when returning to home screen.
        trailerPlayerPool.reclaim()
        super.onCleared()
    }

    /**
     * Save watch progress returned by an external player after "Open in External Player".
     * Uses the controller's current content metadata (contentId, season, episode, etc.)
     * which are still available since the controller hasn't been cleared yet.
     */
    fun saveExternalPlayerProgress(positionMs: Long, durationMs: Long?) {
        val effectiveDuration = durationMs ?: controller.playbackTimeline.value.duration
        controller.saveWatchProgressInternal(
            position = positionMs,
            duration = effectiveDuration
        )
    }

    /**
     * Launch the current stream in an external player via the centralized tracker.
     *
     * Keep the ViewModel alive until the external intent has been handed to the launcher.
     * This lets the caller navigate away only after a successful handoff, while failures
     * remain visible on the current player screen (#2560).
     */
    fun launchInExternalPlayer(
        activityContext: Context,
        resumePositionMs: Long,
        onResult: (Boolean) -> Unit
    ) {
        val url = controller.getCurrentStreamUrl()
        if (url.isBlank()) {
            onResult(false)
            return
        }
        val contentId = controller.contentId
            ?: controller.cloudPlaybackContext?.item?.stableKey
            ?: run {
            onResult(false)
            return
        }
        val videoId = controller.currentVideoId ?: contentId
        val metadata = com.nuvio.tv.core.player.ExternalPlaybackMetadata(
            contentId = contentId,
            contentType = controller.contentType ?: "movie",
            contentName = controller.contentName ?: controller.title,
            poster = controller.poster,
            backdrop = controller.backdrop,
            logo = controller.logo,
            videoId = videoId,
            season = controller.currentSeason,
            episode = controller.currentEpisode,
            episodeTitle = controller.currentEpisodeTitle,
            year = controller.year,
            profileId = controller.profileId
        )
        val headers = controller.getCurrentHeaders()
        val nextEpisodeSnapshot = controller.metaVideos
            .takeIf { it.isNotEmpty() }
            ?.let { videos ->
                com.nuvio.tv.core.player.resolveExternalNextEpisodeSnapshot(
                    videos = videos,
                    currentSeason = metadata.season,
                    currentEpisode = metadata.episode
                )
            }

        // Capture already-loaded addon subtitles before handing off. Preparation stays in the
        // ViewModel scope because the player screen remains alive until the intent is sent.
        val subtitleInputs = if (controller.uiState.value.subtitleStyle.preferredLanguage.trim().lowercase() != "none") {
            val addonSubtitles = controller.uiState.value.addonSubtitles
            if (addonSubtitles.isNotEmpty()) {
                addonSubtitles.map {
                    com.nuvio.tv.core.player.SubtitleInput(
                        url = it.url,
                        name = "${it.getDisplayLanguage()} - ${it.addonName}",
                        lang = it.lang
                    )
                }
            } else null
        } else null

        viewModelScope.launch {
            val cachedSubtitles = subtitleInputs?.let { inputs ->
                try {
                    withTimeoutOrNull(10_000L) {
                        subtitleFileCache.cacheSubtitles(inputs)
                    }
                } catch (_: Exception) {
                    // Subtitle forwarding is best-effort; the external launch must still proceed.
                    null
                }
            }

            // Stop the internal player only after preparation has completed and immediately
            // before sending the external intent.
            controller.stopAndRelease()
            val launched = try {
                externalPlaybackTracker.launchPlayer(
                    metadata = metadata,
                    url = url,
                    title = metadata.buildPlayerTitle(),
                    headers = headers,
                    resumePositionMs = resumePositionMs,
                    subtitles = cachedSubtitles,
                    nextEpisodeSnapshot = nextEpisodeSnapshot,
                    cloudSessionToken = controller.cloudSessionToken,
                    context = activityContext
                )
            } catch (_: Exception) {
                false
            }
            onResult(launched)
        }
    }
}
