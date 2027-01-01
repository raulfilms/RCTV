package com.nuvio.tv.ui.screens.library

import com.nuvio.tv.domain.model.hasTeam
import com.nuvio.tv.domain.model.SportsTeamKey
import com.nuvio.tv.ui.screens.sports.isLiveAt
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.cloud.CloudLibraryFile
import com.nuvio.tv.core.cloud.CloudLibraryItem
import com.nuvio.tv.core.cloud.CloudLibraryItemType
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackInfo
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackContext
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackResult
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackSessionStore
import com.nuvio.tv.core.cloud.CloudLibraryRepository
import com.nuvio.tv.core.cloud.CloudLibraryUiState
import com.nuvio.tv.core.player.ExternalPlaybackMetadata
import com.nuvio.tv.core.player.ExternalPlaybackTracker
import com.nuvio.tv.core.debrid.DebridProviderCapability
import com.nuvio.tv.core.debrid.DebridProviders
import com.nuvio.tv.core.debrid.supports
import com.nuvio.tv.core.tracking.TrackingListManagementCapabilities
import com.nuvio.tv.core.tracking.TrackingLibraryProviderRegistry
import com.nuvio.tv.core.tracking.providerId
import com.nuvio.tv.core.poster.withCustomPosterUrls
import com.nuvio.tv.data.local.DebridSettingsDataStore
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.LibraryPreferences
import com.nuvio.tv.data.livetv.LiveProgramLibrary
import com.nuvio.tv.data.local.LiveTvDataStore
import com.nuvio.tv.data.local.SportsLibraryStore
import com.nuvio.tv.data.remote.espn.EspnSportsClient
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.SportsEventStatus
import com.nuvio.tv.domain.model.SportsLeague
import com.nuvio.tv.domain.model.SportsTeam
import com.nuvio.tv.ui.navigation.Screen
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LibraryListTab
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.LibraryListPrivacy
import com.nuvio.tv.domain.repository.LibraryRepository
import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.nuvio.tv.R
import java.util.Locale
import javax.inject.Inject

private val YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")

data class LibraryTypeTab(
    val key: String,
    val label: String
) {
    companion object {
        const val ALL_KEY = "__all__"
        val All = LibraryTypeTab(key = ALL_KEY, label = "")
    }
}

enum class LibrarySortOption(
    val key: String,
    val labelResId: Int
) {
    DEFAULT("default", R.string.library_sort_provider_order),
    ADDED_DESC("added_desc", R.string.library_sort_added_desc),
    ADDED_ASC("added_asc", R.string.library_sort_added_asc),
    TITLE_ASC("title_asc", R.string.library_sort_title_asc),
    TITLE_DESC("title_desc", R.string.library_sort_title_desc);

    companion object {
        val TrackingOptions = listOf(DEFAULT, ADDED_DESC, ADDED_ASC, TITLE_ASC, TITLE_DESC)
        val LocalOptions = listOf(ADDED_DESC, ADDED_ASC, TITLE_ASC, TITLE_DESC)
    }
}

enum class LibraryWatchedFilter(val key: String, val labelResId: Int) {
    ALL("all", R.string.library_watched_filter_all),
    WATCHED("watched", R.string.library_watched_filter_watched),
    UNWATCHED("unwatched", R.string.library_watched_filter_unwatched);
}

/** RCTV: the IMDb List's titles by kind: all, its movies, or its TV shows. */
enum class LibraryTitleType(val key: String, val labelResId: Int) {
    ALL("all", R.string.library_title_type_all),
    MOVIES("movies", R.string.library_title_type_movies),
    SHOWS("shows", R.string.library_title_type_shows);

    fun matches(entry: LibraryEntry): Boolean = when (this) {
        ALL -> true
        MOVIES -> entry.type.equals(LIBRARY_TYPE_MOVIE, ignoreCase = true)
        SHOWS -> entry.type.equals(LIBRARY_TYPE_SHOW, ignoreCase = true)
    }
}

data class FilterOption(
    val key: String,
    val label: String,
    val count: Int
)

/** RCTV Cloud DVR: a recording's card in the Library's DVR (its logos, and its time). */
data class LibraryDvrCard(
    val recording: com.nuvio.tv.data.dvr.DvrRecording,
    val entry: LibraryEntry,
    val logos: List<String>,
    val event: SportsEvent
)

/** RCTV Cloud DVR: a show in the DVR (news, a TV show, a team) and its recordings' cards, newest first. */
data class LibraryDvrShow(
    val show: com.nuvio.tv.data.dvr.DvrShow,
    val cards: List<LibraryDvrCard>
)

data class LibraryListEditorState(
    val mode: Mode,
    val listId: String? = null,
    val name: String = "",
    val description: String = "",
    val privacy: LibraryListPrivacy = LibraryListPrivacy.PRIVATE
) {
    enum class Mode {
        CREATE,
        EDIT
    }
}

data class LibraryUiState(
    val sourceMode: LibrarySourceMode = LibrarySourceMode.LOCAL,
    val allItems: List<LibraryEntry> = emptyList(),
    val visibleItems: List<LibraryEntry> = emptyList(),
    val cloudLibrary: CloudLibraryUiState = CloudLibraryUiState(),
    val visibleCloudItems: List<CloudLibraryItem> = emptyList(),
    val availableCloudProviders: List<FilterOption> = emptyList(),
    val availableCloudTypes: List<FilterOption> = emptyList(),
    val selectedCloudProviderId: String? = null,
    val selectedCloudType: CloudLibraryItemType? = null,
    /** Free-text filter applied to the cloud library only. Never queries addons or the saved list. */
    val cloudSearchQuery: String = "",
    val resolvingCloudFileKey: String? = null,
    val cloudLibrarySettingsVersion: Long = 0L,
    val listTabs: List<LibraryListTab> = emptyList(),
    val availableTypeTabs: List<LibraryTypeTab> = emptyList(),
    val availableSortOptions: List<LibrarySortOption> = emptyList(),
    val selectedListKey: String? = null,
    val selectedTypeTab: LibraryTypeTab? = null,
    val selectedSortOption: LibrarySortOption = LibrarySortOption.DEFAULT,
    val sortSelectionVersion: Long = 0L,
    val providerAddedOrder: LibraryProviderOrder? = null,
    val availableGenres: List<FilterOption> = emptyList(),
    val availableYears: List<FilterOption> = emptyList(),
    val selectedGenre: String? = null,
    val selectedYear: String? = null,
    val selectedWatchedFilter: LibraryWatchedFilter = LibraryWatchedFilter.ALL,
    /** RCTV: the IMDb List's Title Type filter (movies or TV shows), and how many of each it has. */
    val selectedTitleType: LibraryTitleType = LibraryTitleType.ALL,
    val availableTitleTypes: List<FilterOption> = emptyList(),
    val watchedMovieIds: Set<String> = emptySet(),
    val watchedSeriesIds: Set<String> = emptySet(),
    val isNuvioAccount: Boolean = false,
    val isTrackingAuthenticated: Boolean = false,
    val posterCardWidthDp: Int = 126,
    val posterCardCornerRadiusDp: Int = 12,
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
    val transientMessage: String? = null,
    val listManagement: TrackingListManagementCapabilities? = null,
    val showManageDialog: Boolean = false,
    val manageSelectedListKey: String? = null,
    val listEditorState: LibraryListEditorState? = null,
    val pendingOperation: Boolean = false,
    val customPosterUrlPattern: String = "",
    /** Sports teams, leagues, events and the Guide's custom channels: the Library's extra types. */
    val extraItems: List<LibraryEntry> = emptyList(),
    /** The logos each extra item shows (a game: both teams'), by "type:id". */
    val extraLogos: Map<String, List<String>> = emptyMap(),
    /** The saved games (when they start, whether they're on), by "type:id". */
    val extraEvents: Map<String, SportsEvent> = emptyMap(),
    /** RCTV Cloud DVR: the recording of each event ("type:id"): REC while it's recorded, then Recorded. */
    val extraRecordings: Map<String, com.nuvio.tv.data.dvr.DvrRecording> = emptyMap(),
    /** RCTV Cloud DVR: the account records (the Type menu has DVR). */
    val dvrEnabled: Boolean = false,
    /** RCTV Cloud DVR: the account's recordings, as they come. */
    val dvrRecordings: List<com.nuvio.tv.data.dvr.DvrRecording> = emptyList(),
    /** RCTV Cloud DVR (owner): DVR's ON NOW (being recorded now) and DVR COMPLETED, newest first. */
    val dvrOnNow: List<LibraryDvrCard> = emptyList(),
    /** RCTV (owner, 23 Dec 2026): DVR's Scheduled row (what will be recorded), the soonest first. */
    val dvrScheduled: List<LibraryDvrCard> = emptyList(),
    val dvrCompleted: List<LibraryDvrCard> = emptyList(),
    /** RCTV Cloud DVR (owner): DVR COMPLETED by show, the account's (every profile's) recordings. */
    val dvrShows: List<LibraryDvrShow> = emptyList(),
    /** The IMDb watchlist, as titles (the "IMDb List" type). */
    val imdbItems: List<LibraryEntry> = emptyList(),
    /** The series rated on IMDb (the "IMDb TV Rated" type). */
    val imdbRatedSeries: List<LibraryEntry> = emptyList(),
    /** An IMDb account is linked (the "IMDb List" type shows). */
    val imdbConnected: Boolean = false,
    /** Why the IMDb watchlist couldn't be read last time (private...). */
    val imdbError: com.nuvio.tv.data.remote.imdb.ImdbException.Reason? = null,
    /** RCTV: the IMDb lists are being read again (the sync button turns). */
    val imdbSyncing: Boolean = false
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val cloudLibraryRepository: CloudLibraryRepository,
    private val cloudPlaybackSessionStore: CloudLibraryPlaybackSessionStore,
    private val externalPlaybackTracker: ExternalPlaybackTracker,
    private val playerSettingsDataStore: PlayerSettingsDataStore,
    private val metaRepository: com.nuvio.tv.domain.repository.MetaRepository,
    private val debridSettingsDataStore: DebridSettingsDataStore,
    private val layoutPreferenceDataStore: LayoutPreferenceDataStore,
    private val libraryPreferences: LibraryPreferences,
    private val authManager: AuthManager,
    private val trackingProviderRegistry: TrackingLibraryProviderRegistry,
    private val watchProgressRepository: com.nuvio.tv.domain.repository.WatchProgressRepository,
    private val watchedSeriesStateHolder: com.nuvio.tv.data.local.WatchedSeriesStateHolder,
    private val profileManager: com.nuvio.tv.core.profile.ProfileManager,
    val posterOptions: com.nuvio.tv.ui.components.posteroptions.PosterOptionsController,
    private val sportsLibraryStore: SportsLibraryStore,
    private val sportsPreferences: com.nuvio.tv.data.local.SportsPreferencesDataStore,
    private val liveTvDataStore: LiveTvDataStore,
    private val liveProgramLibrary: LiveProgramLibrary,
    private val imdbSync: com.nuvio.tv.data.imdb.ImdbSyncService,
    @ApplicationContext private val context: Context,
    // RCTV Control: the account's plan (Light has no teams, leagues, games or channels); none in tests.
    private val rctvAccess: com.nuvio.tv.core.rctvcontrol.RctvAccessManager? = null,
    // RCTV Cloud DVR: the account's recordings (shown on every profile's Events); none in tests.
    private val cloudDvr: com.nuvio.tv.data.dvr.CloudDvr? = null,
    // RCTV Cloud DVR: the Guide's channels, for DVR's "Watch Live"; none in tests.
    private val guideLoader: com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader? = null
) : ViewModel() {

    /**
     * RCTV (owner): the Library's Cloud (the debrid services' own files) only for a profile he let
     * have it on the website; nobody else sees it (nor without an account: no tests' one either).
     */
    val cloudAllowed: StateFlow<Boolean> = (rctvAccess?.cloudSlots ?: MutableStateFlow(emptySet()))
        .combine(profileManager.activeProfileId) { slots, profileId -> profileId in slots }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * RCTV Control, Light: the Library has only All, Movies and Shows (no sports, channels, IMDb
     * lists or other types).
     */
    @Volatile
    private var lightPlan: Boolean = isLightPlan(rctvAccess?.state?.value?.plan)

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _watchedMovieIds = MutableStateFlow<Set<String>>(emptySet())
    val watchedMovieIds: StateFlow<Set<String>> = _watchedMovieIds.asStateFlow()
    val watchedSeriesIds: StateFlow<Set<String>> = watchedSeriesStateHolder.fullyWatchedSeriesIds

    private class ListManagementContext(val profileId: Int, val source: LibrarySourceMode)
    private var listManagementContext: ListManagementContext? = null
    private var messageClearJob: Job? = null
    private var cloudRefreshJob: Job? = null
    private var selectedSortOverride: Pair<Int, LibrarySortOption>? = null

    init {
        posterOptions.bind(viewModelScope)
        observeLayoutPreferences()
        observeLibraryData()
        observeLibraryExtras()
        observeImdbList()
        observeProviderSortOrder()
        viewModelScope.launch {
            profileManager.activeProfileId.collect { profileId ->
                if (selectedSortOverride?.first != profileId) selectedSortOverride = null
                onCloseManageLists()
            }
        }
        observeCloudLibrarySettings()
        viewModelScope.launch {
            // Titles the Live TV guide saved under their TMDB id become the titles' own entries.
            profileManager.activeProfileId.collectLatest { liveProgramLibrary.mergeGuideEntries() }
        }
        viewModelScope.launch {
            watchProgressRepository.observeWatchedMovieIds()
                .collect { ids ->
                    _watchedMovieIds.value = ids
                    _uiState.update { current ->
                        current.copy(watchedMovieIds = ids).withVisibleItems()
                    }
                }
        }
        viewModelScope.launch {
            watchedSeriesStateHolder.fullyWatchedSeriesIds
                .collect { ids ->
                    _uiState.update { current ->
                        current.copy(watchedSeriesIds = ids).withVisibleItems()
                    }
                }
        }
    }

    private val metaPrefetchedIds: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var metaPrefetchJob: Job? = null

    /**
     * Prefetch meta from addons in background when an item receives focus.
     * Warms the MetaRepository cache so the detail screen loads instantly.
     * Debounced to avoid flooding the network during rapid scrolling.
     */
    fun prefetchMetaOnFocus(id: String, type: String) {
        if (id.isBlank() || id in metaPrefetchedIds) return
        // Teams, leagues, games and channels aren't addon titles.
        if (type.lowercase(Locale.ROOT) in LIBRARY_EXTRA_TYPES) return
        metaPrefetchJob?.cancel()
        metaPrefetchJob = viewModelScope.launch {
            delay(150)
            if (id in metaPrefetchedIds) return@launch
            metaPrefetchedIds.add(id)
            metaRepository.getMetaFromAllAddons(type = type, id = id)
                .first { it !is com.nuvio.tv.core.network.NetworkResult.Loading }
            watchProgressRepository.getAllEpisodeProgress(id.substringBefore(":")).first()
        }
    }

    fun getCachedBackdrop(id: String, type: String): String? {
        return metaRepository.getCachedMeta(type, id)?.backdropUrl
    }

    fun onSelectTypeTab(tab: LibraryTypeTab) {
        _uiState.update { current ->
            val updated = current.copy(selectedTypeTab = tab)
            updated.withVisibleItems()
        }
        viewModelScope.launch {
            libraryPreferences.setLastSelectedType(tab.key)
        }
    }

    fun onSelectListTab(listKey: String) {
        _uiState.update { current ->
            val updated = current.copy(selectedListKey = listKey)
            updated.withVisibleItems()
        }
        viewModelScope.launch {
            libraryPreferences.setLastSelectedList(listKey)
        }
    }

    fun onSelectGenre(key: String?) {
        _uiState.update { current ->
            val updated = current.copy(selectedGenre = key)
            updated.withVisibleItems()
        }
    }

    fun onSelectYear(key: String?) {
        _uiState.update { current ->
            val updated = current.copy(selectedYear = key)
            updated.withVisibleItems()
        }
    }

    fun onSelectTitleType(titleType: LibraryTitleType) {
        _uiState.update { current ->
            current.copy(selectedTitleType = titleType).withVisibleItems()
        }
    }

    fun onSelectWatchedFilter(filter: LibraryWatchedFilter) {
        _uiState.update { current ->
            val updated = current.copy(selectedWatchedFilter = filter)
            updated.withVisibleItems()
        }
    }

    fun onSelectSortOption(option: LibrarySortOption) {
        val profileId = profileManager.activeProfileId.value
        selectedSortOverride = profileId to option
        _uiState.update { current ->
            val nextVersion = if (current.selectedSortOption != option) {
                current.sortSelectionVersion + 1L
            } else {
                current.sortSelectionVersion
            }
            val updated = current.copy(
                selectedSortOption = option,
                sortSelectionVersion = nextVersion
            )
            updated.withVisibleItems()
        }
        viewModelScope.launch {
            if (profileManager.activeProfileId.value == profileId) libraryPreferences.setSortOption(option.key)
        }
    }

    private fun observeProviderSortOrder() {
        viewModelScope.launch {
            combine(profileManager.activeProfileId, uiState) { profileId, state ->
                profileId to Triple(state.sourceMode.takeIf { state.isTrackingAuthenticated },
                    state.selectedListKey, state.selectedSortOption)
            }.distinctUntilChanged().collectLatest { (profileId, selection) ->
                _uiState.update { it.copy(providerAddedOrder = null).withVisibleItems() }
                val (source, listKey, sortOption) = selection
                if (source == null || listKey == null ||
                    sortOption !in listOf(LibrarySortOption.ADDED_ASC, LibrarySortOption.ADDED_DESC)) return@collectLatest
                val sorter = source.providerId?.let(trackingProviderRegistry::provider)?.listSorter ?: return@collectLatest
                try {
                    sorter.observeAddedOrder(listKey, sortOption == LibrarySortOption.ADDED_DESC).collect { keys ->
                        if (profileManager.activeProfileId.value != profileId) return@collect
                        _uiState.update { current ->
                            if (current.sourceMode != source || current.selectedListKey != listKey ||
                                current.selectedSortOption != sortOption) current else current.copy(
                                providerAddedOrder = keys?.let { LibraryProviderOrder(source, listKey, sortOption,
                                    it.withIndex().associate { (index, key) -> key to index }) }
                            ).withVisibleItems()
                        }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    val current = _uiState.value
                    if (profileManager.activeProfileId.value == profileId && current.sourceMode == source &&
                        current.selectedListKey == listKey && current.selectedSortOption == sortOption) {
                        onSelectSortOption(LibrarySortOption.DEFAULT)
                        setError(context.getString(R.string.library_error_sort_failed))
                    }
                }
            }
        }
    }

    fun ensureCloudLibraryLoaded() {
        val current = _uiState.value.cloudLibrary
        if (current.isLoaded || current.isRefreshing) return
        refreshCloudLibrary()
    }

    fun refreshCloudLibrary() {
        val current = _uiState.value.cloudLibrary
        if (current.isRefreshing) return
        cloudRefreshJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    cloudLibrary = state.cloudLibrary.copy(
                        isRefreshing = true,
                        providers = state.cloudLibrary.providers.map { provider -> provider.copy(isLoading = true, errorMessage = null) }
                    )
                )
            }
            runCatching {
                cloudLibraryRepository.refresh()
            }.onSuccess { refreshed ->
                _uiState.update { state ->
                    state.copy(cloudLibrary = refreshed).withVisibleCloudItems()
                }
            }.onFailure { error ->
                if (error is CancellationException) return@launch
                setError(error.message ?: context.getString(R.string.cloud_library_play_failed))
                _uiState.update { state ->
                    state.copy(cloudLibrary = state.cloudLibrary.copy(isLoaded = true, isRefreshing = false)).withVisibleCloudItems()
                }
            }
        }
    }

    fun onSelectCloudProvider(providerId: String?) {
        _uiState.update { current ->
            current.copy(selectedCloudProviderId = providerId).withVisibleCloudItems()
        }
    }

    fun onCloudSearchQueryChange(query: String) {
        _uiState.update { current ->
            current.copy(cloudSearchQuery = query).withVisibleCloudItems()
        }
    }

    fun onSelectCloudType(type: CloudLibraryItemType?) {
        _uiState.update { current ->
            current.copy(selectedCloudType = type).withVisibleCloudItems()
        }
    }

    fun onCloudItemHasNoPlayableFiles() {
        setError(context.getString(R.string.cloud_library_no_playable_files))
    }

    fun resolveCloudPlayback(
        item: CloudLibraryItem,
        file: CloudLibraryFile,
        onResolved: (CloudLibraryPlaybackInfo) -> Unit
    ) {
        val resolveKey = "${item.stableKey}:${file.stableKey}"
        if (_uiState.value.resolvingCloudFileKey != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(resolvingCloudFileKey = resolveKey, errorMessage = null) }
            val result = cloudLibraryRepository.resolvePlayback(item, file)
            _uiState.update { it.copy(resolvingCloudFileKey = null) }
            when (result) {
                is CloudLibraryPlaybackResult.Success -> {
                    val playbackContext = CloudLibraryPlaybackContext.create(item, file)
                    if (playbackContext == null) {
                        setError(context.getString(R.string.cloud_library_play_failed))
                        return@launch
                    }
                    val sessionToken = cloudPlaybackSessionStore.create(playbackContext)
                    onResolved(
                        CloudLibraryPlaybackInfo(
                            item = item,
                            file = file,
                            url = result.url,
                            filename = result.filename ?: file.name.takeIf { it.isNotBlank() },
                            videoSizeBytes = result.videoSizeBytes ?: file.sizeBytes,
                            sessionToken = sessionToken,
                            sequenceIndex = playbackContext.currentIndex
                        )
                    )
                }
                CloudLibraryPlaybackResult.MissingCredentials -> {
                    setError(context.getString(R.string.cloud_library_connect_message))
                }
                CloudLibraryPlaybackResult.NotPlayable -> {
                    setError(context.getString(R.string.cloud_library_no_playable_files))
                }
                is CloudLibraryPlaybackResult.Failed -> {
                    setError(result.message ?: context.getString(R.string.cloud_library_play_failed))
                }
            }
        }
    }

    suspend fun launchCloudPlaybackExternally(
        info: CloudLibraryPlaybackInfo,
        activityContext: Context
    ): Boolean {
        val filename = info.filename ?: info.file.name
        val metadata = ExternalPlaybackMetadata(
            contentId = info.item.stableKey,
            contentType = "cloud",
            contentName = info.item.name,
            poster = null,
            backdrop = null,
            logo = null,
            videoId = "${info.item.stableKey}:${info.file.stableKey}",
            season = 1,
            episode = info.sequenceIndex + 1,
            episodeTitle = filename,
            year = null,
            profileId = profileManager.activeProfileId.value
        )
        val launched = runCatching {
            externalPlaybackTracker.launchPlayer(
                metadata = metadata,
                url = info.url,
                title = filename,
                headers = null,
                cloudSessionToken = info.sessionToken,
                context = activityContext
            )
        }.getOrDefault(false)
        if (!launched) setError(context.getString(R.string.cloud_library_play_failed))
        return launched
    }

    suspend fun getPlayerPreference(): PlayerPreference =
        playerSettingsDataStore.playerSettings.first().playerPreference

    fun onRefresh() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            setTransientMessage(context.getString(R.string.library_syncing_library))
            runCatching {
                libraryRepository.refreshNow()
                setTransientMessage(context.getString(R.string.library_synced))
            }.onFailure { error ->
                setError(error.message ?: context.getString(R.string.library_error_refresh_failed))
            }
        }
    }

    fun onOpenManageLists() {
        val current = _uiState.value
        if (current.listManagement == null || !current.isTrackingAuthenticated) return
        listManagementContext = ListManagementContext(profileManager.activeProfileId.value, current.sourceMode)
        _uiState.update {
            it.copy(
                showManageDialog = true,
                manageSelectedListKey = it.manageSelectedListKey
                    ?: it.listTabs.firstOrNull { tab -> tab.type == LibraryListTab.Type.PERSONAL }?.key
            )
        }
    }

    fun onCloseManageLists() {
        listManagementContext = null
        _uiState.update { it.copy(showManageDialog = false, listEditorState = null, pendingOperation = false, errorMessage = null) }
    }

    fun onSelectManageList(listKey: String) {
        if (_uiState.value.pendingOperation) return
        _uiState.update { it.copy(manageSelectedListKey = listKey) }
    }

    fun onStartCreateList() {
        if (!isListManagementCurrent()) return
        _uiState.update {
            it.copy(listEditorState = LibraryListEditorState(mode = LibraryListEditorState.Mode.CREATE), errorMessage = null)
        }
    }

    fun onStartEditList() {
        if (!isListManagementCurrent()) return
        val selected = selectedManagePersonalList() ?: return
        _uiState.update {
            it.copy(
                listEditorState = LibraryListEditorState(
                    mode = LibraryListEditorState.Mode.EDIT,
                    listId = selected.key,
                    name = selected.title,
                    description = selected.description.orEmpty(),
                    privacy = selected.privacy ?: LibraryListPrivacy.PRIVATE
                ),
                errorMessage = null
            )
        }
    }

    fun onUpdateEditorName(value: String) = updateListEditor { copy(name = value) }

    fun onUpdateEditorDescription(value: String) {
        if (_uiState.value.listManagement?.supportsDescription == true) updateListEditor { copy(description = value) }
    }

    fun onUpdateEditorPrivacy(value: LibraryListPrivacy) {
        if (value in _uiState.value.listManagement?.privacyOptions.orEmpty()) updateListEditor { copy(privacy = value) }
    }

    private fun updateListEditor(update: LibraryListEditorState.() -> LibraryListEditorState) {
        if (!isListManagementCurrent() || _uiState.value.pendingOperation) return
        _uiState.update { current -> current.copy(listEditorState = current.listEditorState?.update()) }
    }

    fun onCancelEditor() {
        _uiState.update { it.copy(listEditorState = null, errorMessage = null) }
    }

    fun onSubmitEditor() {
        val editor = _uiState.value.listEditorState ?: return
        val name = editor.name.trim()
        if (name.isBlank()) {
            setError(context.getString(R.string.library_error_list_name_required))
            return
        }
        val message = if (editor.mode == LibraryListEditorState.Mode.CREATE) R.string.library_list_created else R.string.library_list_updated
        runListOperation(message, R.string.library_error_save_list_failed) { source ->
            val description = editor.description.trim().takeIf { _uiState.value.listManagement?.supportsDescription == true && it.isNotBlank() }
            when (editor.mode) {
                LibraryListEditorState.Mode.CREATE -> libraryRepository.createPersonalList(name, description, editor.privacy, source)
                LibraryListEditorState.Mode.EDIT -> libraryRepository.updatePersonalList(
                    requireNotNull(editor.listId), name, description, editor.privacy, source
                )
            }
        }
    }

    fun onDeleteSelectedList() {
        val key = selectedManagePersonalList()?.key ?: return
        runListOperation(R.string.library_list_deleted, R.string.library_error_delete_list_failed) { source ->
            libraryRepository.deletePersonalList(key, source)
        }
    }

    fun onMoveSelectedListUp() = reorderSelectedList(moveUp = true)

    fun onMoveSelectedListDown() = reorderSelectedList(moveUp = false)

    fun onClearTransientMessage() {
        _uiState.update { it.copy(transientMessage = null) }
    }

    private fun isListManagementCurrent(expected: ListManagementContext? = listManagementContext): Boolean =
        expected != null && expected == listManagementContext && expected.profileId == profileManager.activeProfileId.value &&
            expected.source == _uiState.value.sourceMode && _uiState.value.showManageDialog &&
            _uiState.value.isTrackingAuthenticated && _uiState.value.listManagement != null

    private fun runListOperation(successMessage: Int, errorMessage: Int, action: suspend (LibrarySourceMode) -> Unit) {
        if (!isListManagementCurrent() || _uiState.value.pendingOperation) return
        val operationContext = requireNotNull(listManagementContext)
        _uiState.update { it.copy(pendingOperation = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                if (!isListManagementCurrent(operationContext)) return@launch
                action(operationContext.source)
                if (isListManagementCurrent(operationContext)) {
                    _uiState.update { it.copy(listEditorState = null) }
                    setTransientMessage(context.getString(successMessage))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (isListManagementCurrent(operationContext)) setError(error.message ?: context.getString(errorMessage))
            } finally {
                if (operationContext == listManagementContext) _uiState.update { it.copy(pendingOperation = false) }
            }
        }
    }

    private fun observeLibraryData() {
        val selectedProviderAuthenticated = libraryRepository.sourceMode.flatMapLatest { sourceMode ->
            sourceMode.providerId
                ?.let { providerId -> trackingProviderRegistry.provider(providerId)?.isAuthenticated }
                ?: flowOf(true)
        }
        viewModelScope.launch {
            combine(
                libraryRepository.sourceMode,
                libraryRepository.isSyncing,
                libraryRepository.libraryItems,
                libraryRepository.listTabs,
                libraryPreferences.sortOption,
                authManager.authState,
                selectedProviderAuthenticated,
                libraryPreferences.lastSelectedList,
                libraryPreferences.lastSelectedType
            ) { args ->
                val sourceMode = args[0] as LibrarySourceMode
                val isSyncing = args[1] as Boolean
                @Suppress("UNCHECKED_CAST")
                val items = args[2] as List<LibraryEntry>
                @Suppress("UNCHECKED_CAST")
                val listTabs = args[3] as List<LibraryListTab>
                val persistedSortKey = args[4] as String?
                val authState = args[5] as AuthState
                val isTrackingAuthenticated = args[6] as Boolean
                val persistedListKey = args[7] as String?
                val persistedTypeKey = args[8] as String?
                DataBundle(
                    sourceMode = sourceMode,
                    isSyncing = isSyncing,
                    items = items,
                    listTabs = listTabs,
                    persistedSortKey = persistedSortKey,
                    authState = authState,
                    isTrackingAuthenticated = isTrackingAuthenticated,
                    persistedListKey = persistedListKey,
                    persistedTypeKey = persistedTypeKey
                )
            }.collectLatest { bundle ->
                val (sourceMode, isSyncing, items, listTabs, persistedSortKey, authState, isTrackingAuthenticated, persistedListKey, persistedTypeKey) = bundle
                if (_uiState.value.sourceMode != sourceMode || !isTrackingAuthenticated) onCloseManageLists()
                _uiState.update { current ->
                    val nextSelectedList = when {
                        sourceMode.providerId != null && isTrackingAuthenticated -> {
                            current.selectedListKey
                                ?.takeIf { key -> listTabs.any { it.key == key } }
                                ?: persistedListKey?.takeIf { key -> listTabs.any { it.key == key } }
                                ?: listTabs.firstOrNull()?.key
                        }
                        else -> null
                    }

                    val nextManageSelected = current.manageSelectedListKey
                        ?.takeIf { key ->
                            listTabs.any { tab ->
                                tab.key == key && tab.type == LibraryListTab.Type.PERSONAL
                            }
                        }
                        ?: listTabs.firstOrNull { it.type == LibraryListTab.Type.PERSONAL }?.key

                    val nextSelectedType = current.selectedTypeTab
                        ?: persistedTypeKey?.let { key ->
                            LibraryTypeTab(key = if (key == LibraryTypeTab.ALL_KEY) key else normalizeLibraryTypeKey(key), label = "")
                        }
                        ?: LibraryTypeTab.All.copy(label = context.getString(R.string.library_type_all))
                    val sortOptions = if (sourceMode.providerId != null && isTrackingAuthenticated) {
                        LibrarySortOption.TrackingOptions
                    } else {
                        LibrarySortOption.LocalOptions
                    }
                    val modeDefault = if (sourceMode.providerId != null && isTrackingAuthenticated) LibrarySortOption.DEFAULT else LibrarySortOption.ADDED_DESC
                    val persistedSort = persistedSortKey?.let { key ->
                        LibrarySortOption.entries.find { it.key == key }
                    }
                    val sessionSort = selectedSortOverride?.takeIf { it.first == profileManager.activeProfileId.value }?.second
                    val nextSelectedSort = (sessionSort ?: persistedSort ?: current.selectedSortOption)
                        .takeIf { it in sortOptions }
                        ?: modeDefault

                    val isNuvioAccount = sourceMode == LibrarySourceMode.LOCAL && authState is AuthState.FullAccount

                    val updated = current.copy(
                        sourceMode = sourceMode,
                        listManagement = sourceMode.providerId?.let(trackingProviderRegistry::provider)?.listManager?.capabilities,
                        allItems = items,
                        listTabs = listTabs,
                        availableSortOptions = sortOptions,
                        selectedTypeTab = nextSelectedType,
                        selectedListKey = nextSelectedList,
                        selectedSortOption = nextSelectedSort,
                        manageSelectedListKey = nextManageSelected,
                        isNuvioAccount = isNuvioAccount,
                        isTrackingAuthenticated = isTrackingAuthenticated,
                        isSyncing = isSyncing,
                        isLoading = isSyncing && items.isEmpty()
                    )
                    updated.withVisibleItems().withVisibleCloudItems()
                }
            }
        }
    }

    private fun observeLayoutPreferences() {
        viewModelScope.launch {
            combine(
                layoutPreferenceDataStore.posterCardWidthDp,
                layoutPreferenceDataStore.posterCardCornerRadiusDp
            ) { widthDp, cornerRadiusDp ->
                widthDp to cornerRadiusDp
            }.collectLatest { (widthDp, cornerRadiusDp) ->
                _uiState.update { current ->
                    if (current.posterCardWidthDp == widthDp &&
                        current.posterCardCornerRadiusDp == cornerRadiusDp
                    ) {
                        current
                    } else {
                        current.copy(
                            posterCardWidthDp = widthDp,
                            posterCardCornerRadiusDp = cornerRadiusDp
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            layoutPreferenceDataStore.customPosterUrlPattern
                .distinctUntilChanged()
                .collectLatest { pattern ->
                    _uiState.update { current ->
                        if (current.customPosterUrlPattern == pattern) current
                        else current.copy(customPosterUrlPattern = pattern).withVisibleItems()
                    }
                }
        }
    }

    private fun observeCloudLibrarySettings() {
        viewModelScope.launch {
            debridSettingsDataStore.settings
                .map { settings ->
                    CloudLibrarySettingsSnapshot(
                        enabled = settings.cloudLibraryEnabled,
                        connectionKeys = DebridProviders.configuredServices(settings)
                            .filter { credential -> credential.provider.supports(DebridProviderCapability.CloudLibrary) }
                            .map { credential -> "${credential.provider.id}:${credential.apiKey}" }
                    )
                }
                .distinctUntilChanged()
                .collectLatest { snapshot ->
                    if (!snapshot.enabled) {
                        cloudRefreshJob?.cancel()
                        _uiState.update { state ->
                            state.copy(
                                cloudLibrary = CloudLibraryUiState(isLoaded = true, isEnabled = false),
                                visibleCloudItems = emptyList(),
                                availableCloudProviders = emptyList(),
                                availableCloudTypes = emptyList(),
                                selectedCloudProviderId = null,
                                selectedCloudType = null,
                                resolvingCloudFileKey = null,
                                cloudLibrarySettingsVersion = state.cloudLibrarySettingsVersion + 1L
                            )
                        }
                    } else if (snapshot.connectionKeys.isEmpty()) {
                        cloudRefreshJob?.cancel()
                        _uiState.update { state ->
                            state.copy(
                                cloudLibrary = CloudLibraryUiState(isLoaded = true, isEnabled = true),
                                visibleCloudItems = emptyList(),
                                availableCloudProviders = emptyList(),
                                availableCloudTypes = emptyList(),
                                selectedCloudProviderId = null,
                                selectedCloudType = null,
                                resolvingCloudFileKey = null,
                                cloudLibrarySettingsVersion = state.cloudLibrarySettingsVersion + 1L
                            )
                        }
                    } else {
                        cloudRefreshJob?.cancel()
                        _uiState.update { state ->
                            state.copy(
                                cloudLibrary = CloudLibraryUiState(isLoaded = false, isEnabled = true),
                                visibleCloudItems = emptyList(),
                                availableCloudProviders = emptyList(),
                                availableCloudTypes = emptyList(),
                                selectedCloudProviderId = null,
                                selectedCloudType = null,
                                resolvingCloudFileKey = null,
                                cloudLibrarySettingsVersion = state.cloudLibrarySettingsVersion + 1L
                            )
                        }
                    }
                }
        }
    }

    private data class DataBundle(
        val sourceMode: LibrarySourceMode,
        val isSyncing: Boolean,
        val items: List<LibraryEntry>,
        val listTabs: List<LibraryListTab>,
        val persistedSortKey: String?,
        val authState: AuthState,
        val isTrackingAuthenticated: Boolean,
        val persistedListKey: String? = null,
        val persistedTypeKey: String? = null
    )

    private data class CloudLibrarySettingsSnapshot(
        val enabled: Boolean,
        val connectionKeys: List<String>
    )

    private fun reorderSelectedList(moveUp: Boolean) {
        val state = _uiState.value
        if (state.listManagement?.supportsReordering != true) return
        val personalTabs = state.listTabs.filter { it.type == LibraryListTab.Type.PERSONAL }
        val selectedIndex = personalTabs.indexOfFirst { it.key == state.manageSelectedListKey }
        if (selectedIndex < 0) return
        val targetIndex = if (moveUp) selectedIndex - 1 else selectedIndex + 1
        if (targetIndex !in personalTabs.indices) return
        val reordered = personalTabs.toMutableList().apply { add(targetIndex, removeAt(selectedIndex)) }
        runListOperation(R.string.library_list_order_updated, R.string.library_error_reorder_lists_failed) { source ->
            libraryRepository.reorderPersonalLists(reordered.map { it.key }, source)
        }
    }

    private fun selectedManagePersonalList(): LibraryListTab? {
        val state = _uiState.value
        val selectedKey = state.manageSelectedListKey ?: return null
        return state.listTabs.firstOrNull { it.key == selectedKey && it.type == LibraryListTab.Type.PERSONAL }
    }

    private fun setError(message: String) {
        _uiState.update { it.copy(errorMessage = message, transientMessage = message) }
        messageClearJob?.cancel()
        messageClearJob = viewModelScope.launch {
            delay(2800)
            _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun setTransientMessage(message: String) {
        _uiState.update { it.copy(transientMessage = message, errorMessage = null) }
        messageClearJob?.cancel()
        messageClearJob = viewModelScope.launch {
            delay(2200)
            _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun prettifyTypeLabel(key: String): String {
        return key
            .replace('_', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { token ->
                token.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
            .ifBlank { context.getString(R.string.type_unknown) }
    }

    private fun LibraryEntry.extractYear(): String? =
        releaseInfo?.let { YEAR_REGEX.find(it)?.value }

    private fun LibraryUiState.withVisibleItems(): LibraryUiState {
        // Games bookmarked locally come in with the extra types, not with the titles.
        // RCTV Control, Light: movies and shows only.
        val titleItems = allItems.filterNot { it.isLibraryExtra() }.filter { entry ->
            !lightPlan || entry.libraryTypeKey().let { it == LIBRARY_TYPE_MOVIE || it == LIBRARY_TYPE_SHOW }
        }
        val listFiltered = if (sourceMode.providerId != null) {
            val listKey = selectedListKey ?: ""
            titleItems.filter { entry -> entry.listKeys.contains(listKey) }
        } else {
            titleItems
        }

        // Step 2: Type filter. Teams, leagues, events and custom channels aren't in any list, and
        // have no genres, years or watched state to filter by.
        // RCTV Control, Light: only All, Movies and Shows can be chosen.
        // RCTV Cloud DVR: DVR only for an account that records (not on Light).
        val dvrShown = dvrEnabled && !lightPlan
        val selectedTypeKey = selectedTypeTab?.key?.takeUnless { key ->
            (lightPlan && key != LibraryTypeTab.ALL_KEY && key != LIBRARY_TYPE_MOVIE && key != LIBRARY_TYPE_SHOW) ||
                (key == LIBRARY_TYPE_DVR && !dvrShown)
        }
        // RCTV Cloud DVR: DVR shows its own rows (no titles; no genres, years or watched state).
        val extraSelected = selectedTypeKey != null && (selectedTypeKey in LIBRARY_EXTRA_TYPES || selectedTypeKey == LIBRARY_TYPE_DVR)
        // The IMDb watchlist and rated series: titles of their own, not the Library's.
        val imdbSelected = selectedTypeKey in LIBRARY_IMDB_TYPES
        val typeFiltered = when {
            extraSelected -> extraItems.filter { it.type == selectedTypeKey }
            // RCTV: its movies or its TV shows (Title Type).
            selectedTypeKey == LIBRARY_TYPE_IMDB_LIST -> imdbItems.filter { selectedTitleType.matches(it) }
            selectedTypeKey == LIBRARY_TYPE_IMDB_TV_RATED -> imdbRatedSeries
            else -> listFiltered.filter { entry ->
                selectedTypeKey == null ||
                    selectedTypeKey == LibraryTypeTab.ALL_KEY ||
                    entry.libraryTypeKey() == selectedTypeKey
            }
        }

        // Step 3: Genre filter
        val genreFiltered = if (selectedGenre != null && !extraSelected) {
            typeFiltered.filter { entry ->
                entry.genres.any { it.equals(selectedGenre, ignoreCase = true) }
            }
        } else {
            typeFiltered
        }

        // Step 4: Year filter
        val yearFiltered = if (selectedYear != null && !extraSelected) {
            genreFiltered.filter { entry -> entry.extractYear() == selectedYear }
        } else {
            genreFiltered
        }

        // Step 5: Watched status filter
        val watchedFiltered = if (extraSelected) yearFiltered else when (selectedWatchedFilter) {
            LibraryWatchedFilter.ALL -> yearFiltered
            LibraryWatchedFilter.WATCHED -> yearFiltered.filter { entry ->
                val isMovie = entry.type.equals("movie", ignoreCase = true)
                if (isMovie) watchedMovieIds.contains(entry.id)
                else watchedSeriesIds.contains(entry.id)
            }
            LibraryWatchedFilter.UNWATCHED -> yearFiltered.filter { entry ->
                val isMovie = entry.type.equals("movie", ignoreCase = true)
                if (isMovie) !watchedMovieIds.contains(entry.id)
                else !watchedSeriesIds.contains(entry.id)
            }
        }

        // Faceted counts — each filter counts items matching all OTHER active filters

        // Genre counts: from typeFiltered (after list+type), applying year filter but NOT genre filter
        val itemsForGenreCounts = if (selectedYear != null) {
            typeFiltered.filter { it.extractYear() == selectedYear }
        } else {
            typeFiltered
        }
        val genreCounts = mutableMapOf<String, Int>()
        itemsForGenreCounts.forEach { entry ->
            entry.genres.forEach { genre ->
                val normalized = genre.trim()
                if (normalized.isNotBlank()) {
                    genreCounts[normalized] = (genreCounts[normalized] ?: 0) + 1
                }
            }
        }
        val genreOptions = if (extraSelected) emptyList() else genreCounts.entries
            .sortedBy { it.key.lowercase(Locale.ROOT) }
            .map { (genre, count) -> FilterOption(key = genre, label = genre, count = count) }

        // Year counts: from typeFiltered (after list+type), applying genre filter but NOT year filter
        val itemsForYearCounts = if (selectedGenre != null) {
            typeFiltered.filter { entry ->
                entry.genres.any { it.equals(selectedGenre, ignoreCase = true) }
            }
        } else {
            typeFiltered
        }
        val yearCounts = mutableMapOf<String, Int>()
        itemsForYearCounts.forEach { entry ->
            val year = entry.extractYear() ?: return@forEach
            yearCounts[year] = (yearCounts[year] ?: 0) + 1
        }
        val yearOptions = if (extraSelected) emptyList() else yearCounts.entries
            .sortedByDescending { it.key }
            .map { (year, count) -> FilterOption(key = year, label = year, count = count) }

        // Type tab counts: from listFiltered, applying genre+year filters
        val itemsForTypeCounts = listFiltered.filter { entry ->
            val genreMatch = selectedGenre == null || entry.genres.any { it.equals(selectedGenre, ignoreCase = true) }
            val yearMatch = selectedYear == null || entry.extractYear() == selectedYear
            genreMatch && yearMatch
        }

        // Step 6: Sort
        val addedOrder = providerAddedOrder?.takeIf {
            !imdbSelected && it.source == sourceMode && it.listKey == selectedListKey && it.sortOption == selectedSortOption
        }?.comparator()
        val sorted = when (selectedSortOption) {
            // The IMDb List's own order is the watchlist's.
            LibrarySortOption.DEFAULT -> if (sourceMode.providerId != null && !imdbSelected) {
                watchedFiltered.sortedWith(
                    compareBy<LibraryEntry> { it.listRanks[selectedListKey] ?: it.traktRank ?: Int.MAX_VALUE }
                        .thenByDescending { it.listedAt }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.ifBlank { it.id } }
                        .thenBy { it.id }
                )
            } else {
                watchedFiltered
            }
            LibrarySortOption.ADDED_DESC -> watchedFiltered.sortedWith(
                addedOrder ?: compareByDescending<LibraryEntry> { it.listedAt }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.ifBlank { it.id } }
                    .thenBy { it.id }
            )
            LibrarySortOption.ADDED_ASC -> watchedFiltered.sortedWith(
                addedOrder ?: compareBy<LibraryEntry> { it.listedAt }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.ifBlank { it.id } }
                    .thenBy { it.id }
            )
            LibrarySortOption.TITLE_ASC -> watchedFiltered.sortedWith(
                compareBy<LibraryEntry> { titleSortKey(it.name.ifBlank { it.id }) }
                    .thenBy { it.id }
            )
            LibrarySortOption.TITLE_DESC -> watchedFiltered.sortedWith(
                compareByDescending<LibraryEntry> { titleSortKey(it.name.ifBlank { it.id }) }
                    .thenBy { it.id }
            )
        }

        // Rebuild type tabs with counts
        fun List<LibraryEntry>.countMatching() = count { entry ->
            (selectedGenre == null || entry.genres.any { it.equals(selectedGenre, ignoreCase = true) }) &&
                (selectedYear == null || entry.extractYear() == selectedYear)
        }
        val imdbCounts = if (imdbConnected && !lightPlan) {
            mapOf(
                LIBRARY_TYPE_IMDB_LIST to imdbItems.countMatching(),
                LIBRARY_TYPE_IMDB_TV_RATED to imdbRatedSeries.countMatching()
            )
        } else {
            emptyMap()
        }
        // RCTV Cloud DVR (owner): ON NOW (being recorded now) and DVR COMPLETED, newest first.
        val dvrOnNowCards = if (dvrShown) {
            dvrRecordings.filter { it.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING }
                .sortedByDescending { it.startMs }
                .map { dvrCardOf(it) }
        } else {
            emptyList()
        }
        val dvrCompletedCards = if (dvrShown) {
            dvrRecordings.filter { it.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDED }
                .sortedByDescending { it.endMs }
                .map { dvrCardOf(it) }
        } else {
            emptyList()
        }
        // RCTV (owner, 23 Dec 2026): what will be recorded, in DVR's Scheduled row (not Events).
        val dvrScheduledCards = if (dvrShown) {
            com.nuvio.tv.data.dvr.DvrShows.scheduled(dvrRecordings).map { dvrCardOf(it) }
        } else {
            emptyList()
        }
        val dvrShowCards = if (dvrShown) {
            com.nuvio.tv.data.dvr.DvrShows.completed(dvrRecordings).map { show ->
                LibraryDvrShow(show = show, cards = show.recordings.map { dvrCardOf(it) })
            }
        } else {
            emptyList()
        }
        val typeTabsWithCounts = buildTypeTabsWithCounts(
            listFiltered, itemsForTypeCounts, extraItems, imdbCounts,
            dvrCount = if (dvrShown) dvrScheduledCards.size + dvrOnNowCards.size + dvrCompletedCards.size else null
        )

        // RCTV: the IMDb List's Title Type choices, each counting the list's titles of the genre
        // and year chosen.
        val titleTypeOptions = if (selectedTypeKey == LIBRARY_TYPE_IMDB_LIST) {
            val matching = imdbItems.filter { entry ->
                (selectedGenre == null || entry.genres.any { it.equals(selectedGenre, ignoreCase = true) }) &&
                    (selectedYear == null || entry.extractYear() == selectedYear)
            }
            LibraryTitleType.entries.map { titleType ->
                FilterOption(key = titleType.key, label = titleType.key, count = matching.count { titleType.matches(it) })
            }
        } else {
            emptyList()
        }

        // Validate selections — clear if no longer valid (kept while an extra type is shown, for
        // when the titles come back)
        val validGenre = if (extraSelected) selectedGenre else selectedGenre?.takeIf { g -> genreOptions.any { it.key.equals(g, ignoreCase = true) } }
        val validYear = if (extraSelected) selectedYear else selectedYear?.takeIf { y -> yearOptions.any { it.key == y } }

        return copy(
            visibleItems = sorted.withCustomPosterUrls(customPosterUrlPattern),
            availableTypeTabs = typeTabsWithCounts,
            // RCTV Control, Light: a type Light doesn't have (chosen before) goes back to All.
            selectedTypeTab = if (selectedTypeTab != null && selectedTypeKey == null) {
                typeTabsWithCounts.firstOrNull() ?: selectedTypeTab
            } else {
                selectedTypeTab
            },
            availableGenres = genreOptions,
            availableYears = yearOptions,
            availableTitleTypes = titleTypeOptions,
            selectedGenre = validGenre,
            selectedYear = validYear,
            dvrOnNow = dvrOnNowCards,
            dvrScheduled = dvrScheduledCards,
            dvrCompleted = dvrCompletedCards,
            dvrShows = dvrShowCards
        )
    }

    /**
     * RCTV Cloud DVR: a recording's card: a game this profile saved keeps its teams' logos;
     * anything else, its picture (or its channel's logo).
     */
    private fun LibraryUiState.dvrCardOf(rec: com.nuvio.tv.data.dvr.DvrRecording): LibraryDvrCard {
        // The profile's own item for it (linked under another id), else the recording's.
        val key = extraRecordings.entries.firstOrNull { it.value.id == rec.id }?.key ?: "$LIBRARY_TYPE_EVENT:${rec.eventKey}"
        val itemId = key.removePrefix("$LIBRARY_TYPE_EVENT:")
        val art = rec.imageUrl ?: rec.channelLogo
        val entry = extraItems.firstOrNull { it.type == LIBRARY_TYPE_EVENT && it.id == itemId }
            ?: extraEntry(
                id = rec.eventKey, type = LIBRARY_TYPE_EVENT, name = rec.title,
                description = rec.channelName.takeIf { it.isNotBlank() }, genre = null, art = art, addedAt = rec.startMs
            )
        val event = extraEvents[key] ?: SportsEvent(
            id = rec.eventKey, name = rec.title, sportName = null, leagueId = null,
            leagueName = rec.channelName, homeTeamId = null, homeTeamName = rec.title, homeTeamBadgeUrl = art,
            awayTeamId = null, awayTeamName = "", awayTeamBadgeUrl = null, homeScore = null, awayScore = null,
            startTimeMs = rec.startMs, venue = null,
            status = if (rec.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDED) SportsEventStatus.FINISHED else SportsEventStatus.LIVE
        )
        return LibraryDvrCard(
            recording = rec,
            entry = entry,
            logos = extraLogos[key]?.takeIf { it.isNotEmpty() } ?: listOfNotNull(art),
            event = event
        )
    }

    private fun LibraryUiState.withVisibleCloudItems(): LibraryUiState {
        val allCloudItems = cloudLibrary.items
        val providerFiltered = if (selectedCloudProviderId != null) {
            allCloudItems.filter { it.providerId == selectedCloudProviderId }
        } else {
            allCloudItems
        }
        val typeFiltered = if (selectedCloudType != null) {
            providerFiltered.filter { it.type == selectedCloudType }
        } else {
            providerFiltered
        }
        // Matches the item name or any of its file names, so a release title or a filename both work.
        val query = cloudSearchQuery.trim()
        val visible = if (query.isEmpty()) {
            typeFiltered
        } else {
            typeFiltered.filter { item ->
                item.name.contains(query, ignoreCase = true) ||
                    item.files.any { file -> file.name.contains(query, ignoreCase = true) }
            }
        }
        // RCTV: the services aren't named: "Account 1", "Account 2".
        val providerCounts = allCloudItems
            .groupBy { it.providerId }
            .entries
            .sortedBy { it.key }
            .mapIndexed { index, (providerId, items) ->
                FilterOption(key = providerId, label = context.getString(R.string.cloud_library_account_n, index + 1), count = items.size)
            }
        val typeCounts = providerFiltered
            .groupBy { it.type }
            .map { (type, items) -> FilterOption(key = type.name, label = cloudTypeLabel(type), count = items.size) }
            .sortedBy { option -> CloudLibraryItemType.valueOf(option.key).ordinal }
        val validProvider = selectedCloudProviderId?.takeIf { providerId -> providerCounts.any { it.key == providerId } }
        val validType = selectedCloudType?.takeIf { type -> typeCounts.any { it.key == type.name } }
        return copy(
            visibleCloudItems = visible,
            availableCloudProviders = providerCounts,
            availableCloudTypes = typeCounts,
            selectedCloudProviderId = validProvider,
            selectedCloudType = validType
        )
    }

    private fun cloudTypeLabel(type: CloudLibraryItemType): String =
        when (type) {
            CloudLibraryItemType.Torrent -> context.getString(R.string.cloud_library_type_torrents)
            CloudLibraryItemType.Usenet -> context.getString(R.string.cloud_library_type_usenet)
            CloudLibraryItemType.WebDownload -> context.getString(R.string.cloud_library_type_web)
            CloudLibraryItemType.File -> context.getString(R.string.cloud_library_type_files)
        }

    /**
     * The Type menu: All, Movies, Shows (and any other type the titles have, like anime), then
     * Sports Teams, Sports Leagues, Events and Custom Channels - always there, even when empty.
     */
    private fun buildTypeTabsWithCounts(
        allTypeItems: List<LibraryEntry>,
        filteredItems: List<LibraryEntry>,
        extraItems: List<LibraryEntry>,
        /** How many titles each IMDb type has (empty: no IMDb account, no IMDb types). */
        imdbCounts: Map<String, Int>,
        /** RCTV Cloud DVR: how many recordings DVR has (null: the account doesn't record, no DVR). */
        dvrCount: Int? = null
    ): List<LibraryTypeTab> {
        val countByType = mutableMapOf<String, Int>()
        filteredItems.forEach { entry ->
            val key = entry.libraryTypeKey()
            countByType[key] = (countByType[key] ?: 0) + 1
        }
        extraItems.forEach { entry ->
            countByType[entry.type] = (countByType[entry.type] ?: 0) + 1
        }
        val otherTitleTypes = allTypeItems
            .map { it.libraryTypeKey() }
            .distinct()
            .filter { it != LIBRARY_TYPE_MOVIE && it != LIBRARY_TYPE_SHOW && it !in LIBRARY_EXTRA_TYPES }
            .sorted()
        countByType.putAll(imdbCounts)
        val imdbKeys = listOf(LIBRARY_TYPE_IMDB_LIST, LIBRARY_TYPE_IMDB_TV_RATED).filter { it in imdbCounts }
        val keys = if (lightPlan) {
            listOf(LIBRARY_TYPE_MOVIE, LIBRARY_TYPE_SHOW)
        } else {
            listOf(LIBRARY_TYPE_MOVIE, LIBRARY_TYPE_SHOW) + otherTitleTypes + imdbKeys + LIBRARY_EXTRA_TYPE_ORDER
        }
        val allTab = LibraryTypeTab(key = LibraryTypeTab.ALL_KEY, label = "${context.getString(R.string.library_type_all)} (${filteredItems.size})")
        // RCTV Cloud DVR (owner): DVR last, for an account that records.
        val dvrTab = dvrCount?.let { count ->
            LibraryTypeTab(key = LIBRARY_TYPE_DVR, label = "${context.getString(R.string.library_type_dvr)} ($count)")
        }
        return listOf(allTab) + keys.map { key ->
            LibraryTypeTab(key = key, label = "${prettifyTypeLabel(key)} (${countByType[key] ?: 0})")
        } + listOfNotNull(dvrTab)
    }

    // ── The IMDb watchlist ──

    private fun observeImdbList() {
        // RCTV Control, Light: no IMDb.
        if (!lightPlan) imdbSync.syncIfStale()
        viewModelScope.launch {
            combine(imdbSync.account, imdbSync.watchlistLinked, imdbSync.ratedSeriesLinked) { account, watchlist, ratedSeries ->
                ImdbLibraryLists(
                    connected = account.isConnected,
                    syncing = account.isSyncing,
                    error = account.error,
                    watchlist = watchlist.mapNotNull(::imdbEntryOf),
                    ratedSeries = ratedSeries.mapNotNull(::imdbEntryOf)
                )
            }.collectLatest { lists ->
                _uiState.update { current ->
                    current.copy(
                        imdbConnected = lists.connected,
                        imdbSyncing = lists.syncing,
                        imdbError = lists.error,
                        imdbItems = if (lists.connected) lists.watchlist else emptyList(),
                        imdbRatedSeries = if (lists.connected) lists.ratedSeries else emptyList()
                    ).withVisibleItems()
                }
            }
        }
    }

    /** RCTV: the IMDb List's sync button: the watchlist and rated series read from IMDb again now. */
    fun syncImdbList() {
        if (_uiState.value.imdbSyncing) return
        viewModelScope.launch {
            runCatching { imdbSync.sync(force = true) }
        }
    }

    private class ImdbLibraryLists(
        val connected: Boolean,
        val syncing: Boolean,
        val error: com.nuvio.tv.data.remote.imdb.ImdbException.Reason?,
        val watchlist: List<LibraryEntry>,
        val ratedSeries: List<LibraryEntry>
    )

    /**
     * An IMDb list's title as a Library title: its TMDB movie or show (the app's one catalog), so
     * its poster, backdrop, page and cast are TMDB's. IMDb only says it's on the list.
     */
    private fun imdbEntryOf(linked: com.nuvio.tv.data.imdb.ImdbLinkedTitle): LibraryEntry? {
        val title = linked.imdb
        val tmdb = linked.tmdb
        if (title.isEpisode || title.titleType == "videoGame") return null
        val poster = tmdb.posterPath?.let { "https://image.tmdb.org/t/p/w342$it" }
        return LibraryEntry(
            id = tmdb.contentId,
            type = if (tmdb.isSeries) LIBRARY_TYPE_SHOW else LIBRARY_TYPE_MOVIE,
            name = tmdb.name ?: title.name,
            poster = poster,
            posterShape = PosterShape.POSTER,
            background = tmdb.backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" },
            logo = null,
            description = null,
            releaseInfo = (tmdb.year ?: title.year)?.toString(),
            imdbRating = title.imdbRating,
            genres = title.genres,
            addonBaseUrl = null,
            listedAt = title.addedAtMs,
            imdbId = title.id,
            tmdbId = tmdb.tmdbId,
            rawPosterUrl = poster
        )
    }

    // ── Sports teams, leagues, events and custom channels ──

    private var libraryTeams: Map<String, SportsTeam> = emptyMap()
    private var libraryLeagues: Map<String, SportsLeague> = emptyMap()
    private var libraryEvents: Map<String, SportsEvent> = emptyMap()

    private fun observeLibraryExtras() {
        viewModelScope.launch {
            // Sports Teams are "My Teams", Sports Leagues "My Sports" (as on the Sports page).
            // RCTV: by team and league (the same number is another team in another league).
            val myTeams = combine(sportsLibraryStore.teams, sportsPreferences.favoriteTeamIds) { teams, ids ->
                teams.filter { ids.hasTeam(it.team) }.distinctBy { SportsTeamKey.of(it.team) }
            }
            combine(
                myTeams,
                sportsLibraryStore.leagues,
                sportsLibraryStore.eventDetails,
                libraryPreferences.libraryItems,
                liveTvDataStore.customChannels
            ) { teams, leagues, eventDetails, saved, channels ->
                libraryTeams = teams.associate { SportsTeamKey.of(it.team) to it.team }
                libraryLeagues = leagues.associate { it.league.id to it.league }
                libraryEvents = eventDetails
                val items = mutableListOf<LibraryEntry>()
                val logos = mutableMapOf<String, List<String>>()
                val events = mutableMapOf<String, SportsEvent>()
                teams.forEach { (team, addedAt) ->
                    val teamKey = SportsTeamKey.of(team)
                    items += extraEntry(
                        id = teamKey, type = LIBRARY_TYPE_SPORTS_TEAM, name = team.name,
                        description = team.leagueName, genre = team.sportName, art = team.badgeUrl, addedAt = addedAt
                    )
                    logos["$LIBRARY_TYPE_SPORTS_TEAM:$teamKey"] = listOfNotNull(team.badgeUrl)
                }
                leagues.forEach { (league, addedAt) ->
                    items += extraEntry(
                        id = league.id, type = LIBRARY_TYPE_SPORTS_LEAGUE, name = league.name,
                        description = league.sportName, genre = league.sportName, art = league.badgeUrl, addedAt = addedAt
                    )
                    logos["$LIBRARY_TYPE_SPORTS_LEAGUE:${league.id}"] = listOfNotNull(league.badgeUrl)
                }
                saved.filter { it.type.equals(LIBRARY_TYPE_EVENT, ignoreCase = true) }.forEach { item ->
                    val event = eventDetails[item.id]
                    items += extraEntry(
                        // RCTV (owner, 1 Jan 2027): a game by its two teams (saved before as "LAL @ NO").
                        id = item.id, type = LIBRARY_TYPE_EVENT,
                        name = event?.let(com.nuvio.tv.domain.model.GameTitle::of)?.takeIf { it.isNotBlank() } ?: item.name,
                        description = item.description, genre = item.genres.firstOrNull(),
                        art = item.background, addedAt = item.addedAt
                    )
                    val badges: List<String> = if (event != null) {
                        listOfNotNull(event.homeTeamBadgeUrl, event.awayTeamBadgeUrl)
                    } else {
                        emptyList()
                    }
                    logos["$LIBRARY_TYPE_EVENT:${item.id}"] = badges.ifEmpty { listOfNotNull(item.background) }
                    if (event != null) events["$LIBRARY_TYPE_EVENT:${item.id}"] = event.withStatusNow()
                }
                channels.forEach { channel ->
                    items += extraEntry(
                        id = channel.id, type = LIBRARY_TYPE_CUSTOM_CHANNEL, name = channel.name,
                        description = null, genre = null, art = channel.logoUrl, addedAt = 0L
                    )
                    logos["$LIBRARY_TYPE_CUSTOM_CHANNEL:${channel.id}"] = listOfNotNull(channel.logoUrl)
                }
                Triple(items.toList(), logos.toMap(), events.toMap())
            }.combine(
                cloudDvr?.recordings ?: flowOf(emptyList<com.nuvio.tv.data.dvr.DvrRecording>())
            ) { extras, recordings ->
                withRecordings(extras, recordings)
            }.combine(
                rctvAccess?.state?.map { isLightPlan(it.plan) }?.distinctUntilChanged() ?: flowOf(false)
            ) { extras, light ->
                lightPlan = light
                if (light) LibraryExtras() else extras
            }.collectLatest { extras ->
                _uiState.update { current ->
                    current.copy(
                        extraItems = extras.items,
                        extraLogos = extras.logos,
                        extraEvents = extras.events,
                        extraRecordings = extras.recordings
                    ).withVisibleItems()
                }
            }
        }
        // RCTV Cloud DVR: the recordings' state kept current while the Library is around (every
        // minute while one is coming up or being recorded, else every 5 minutes).
        val dvr = cloudDvr ?: return
        // RCTV Cloud DVR (owner): the Type menu's DVR (On Now, DVR Completed).
        viewModelScope.launch {
            combine(dvr.enabled, dvr.recordings) { enabled, recordings -> enabled to recordings }
                .collectLatest { (enabled, recordings) ->
                    _uiState.update { current ->
                        current.copy(dvrEnabled = enabled, dvrRecordings = recordings).withVisibleItems()
                    }
                }
        }
        viewModelScope.launch {
            dvr.refresh(force = true)
            while (true) {
                val busy = dvr.recordings.value.any {
                    it.status == com.nuvio.tv.data.dvr.DvrStatus.SCHEDULED || it.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING
                }
                delay(if (busy) DVR_REFRESH_BUSY_MS else DVR_REFRESH_IDLE_MS)
                if (dvr.enabled.value) dvr.refresh()
            }
        }
    }

    /** The Library's extra items (teams, leagues, events, channels) with what the card needs. */
    private data class LibraryExtras(
        val items: List<LibraryEntry> = emptyList(),
        val logos: Map<String, List<String>> = emptyMap(),
        val events: Map<String, SportsEvent> = emptyMap(),
        val recordings: Map<String, com.nuvio.tv.data.dvr.DvrRecording> = emptyMap()
    )

    /**
     * RCTV Cloud DVR: each event's recording. RCTV (owner, 23 Dec 2026: "en Events solamente… una pelea
     * de boxeo o algo separado… no son eventos, son recordings. Y esos recordings tienen que estar en
     * DVR"): the account's other recordings are only in DVR (not added to Events any more), and a show
     * this profile added from the Guide (news, a program recorded with its next airings) is in DVR as
     * a show, not in Events; one game, a fight or a one-time special stays.
     */
    private fun withRecordings(
        extras: Triple<List<LibraryEntry>, Map<String, List<String>>, Map<String, SportsEvent>>,
        recordings: List<com.nuvio.tv.data.dvr.DvrRecording>
    ): LibraryExtras {
        val (items, logos, events) = extras
        if (recordings.isEmpty()) return LibraryExtras(items, logos, events)
        val allItems = items.toMutableList()
        val allLogos = logos.toMutableMap()
        val allEvents = events.toMutableMap()
        val byKey = mutableMapOf<String, com.nuvio.tv.data.dvr.DvrRecording>()
        val present = items.filter { it.type == LIBRARY_TYPE_EVENT }.map { it.id }.toSet()
        val profileId = profileManager.activeProfileId.value
        recordings.forEach { rec ->
            // RCTV (owner: "que todo esté linkeado"): the profile's own item for it, whichever screen
            // or profile added the recording: the same id, the one it asked for, or the same game.
            val itemId = when {
                rec.eventKey in present -> rec.eventKey
                else -> present.firstOrNull { id ->
                    "$LIBRARY_TYPE_EVENT:$id" !in byKey && (
                        cloudDvr?.linkedKeyOf(profileId, id) == rec.eventKey ||
                            (events["$LIBRARY_TYPE_EVENT:$id"]?.takeUnless {
                                com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.isProgramEventId(id)
                            }?.let { game ->
                                cloudDvr != null && com.nuvio.tv.data.dvr.DvrLinks.forGame(listOf(rec), game, cloudDvr.gameScore) != null
                            } == true)
                        )
                }
            }
            if (itemId != null) {
                byKey.putIfAbsent("$LIBRARY_TYPE_EVENT:$itemId", rec)
            }
        }
        val shows = com.nuvio.tv.data.dvr.DvrShows.showOrigins(recordings)
        if (shows.isNotEmpty()) {
            allItems.removeAll {
                it.type == LIBRARY_TYPE_EVENT && it.id in shows && !com.nuvio.tv.data.dvr.DvrShows.isOneTimeSpecial(it.genres)
            }
        }
        return LibraryExtras(allItems, allLogos, allEvents, byKey)
    }

    /**
     * RCTV Cloud DVR (owner): DVR's choices: "Start from beginning" ([fromBeginning]) or "Resume from
     * last watch" (where this profile left it; when it didn't watch it, from the start). From the
     * cloud, never IPTV.
     */
    fun playDvr(recording: com.nuvio.tv.data.dvr.DvrRecording, fromBeginning: Boolean, onRoute: (String) -> Unit) {
        val dvr = cloudDvr ?: return
        val resumeMs = if (fromBeginning) null else dvr.resumeMs(recording)
        viewModelScope.launch {
            val route = com.nuvio.tv.ui.screens.player.dvrPlayRoute(recording, resumeMs, guideLoader?.guide?.value) { dvr.playUrl(it) }
            if (route == null) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, context.getString(R.string.dvr_play_failed), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            onRoute(route)
        }
    }

    /** RCTV (owner: "Resume from last watch"): where this profile left [recording], when it watched it. */
    fun dvrResumeMs(recording: com.nuvio.tv.data.dvr.DvrRecording): Long? = cloudDvr?.resumeMs(recording)

    /** RCTV (owner, 17 Dec): how much of [recording] this profile watched (0..1); null: not watched. */
    fun dvrWatched(recording: com.nuvio.tv.data.dvr.DvrRecording): Float? = cloudDvr?.watchedFraction(recording)

    /** RCTV (owner, 17 Dec): the show's next new episode to be recorded (its page says when). */
    fun dvrNextEpisode(show: LibraryDvrShow): com.nuvio.tv.data.dvr.DvrRecording? {
        if (!show.show.isGroup) return null
        val now = System.currentTimeMillis()
        return cloudDvr?.recordings?.value
            ?.filter { rec ->
                com.nuvio.tv.data.dvr.DvrShows.keyOf(rec) == show.show.key &&
                    rec.status == com.nuvio.tv.data.dvr.DvrStatus.SCHEDULED && rec.startMs > now
            }
            ?.minByOrNull { it.startMs }
    }

    /**
     * RCTV (owner, 17 Dec): the Library item this profile added the show with (its page's check
     * stops it); null when another profile added it.
     */
    fun dvrShowOrigin(show: LibraryDvrShow): String? {
        show.cards.firstNotNullOfOrNull { it.recording.ruleOrigin }?.let { return it }
        return cloudDvr?.recordings?.value
            ?.firstOrNull { com.nuvio.tv.data.dvr.DvrShows.keyOf(it) == show.show.key && it.ruleOrigin != null }
            ?.ruleOrigin
    }

    /** RCTV (owner, 17 Dec): the show leaves this profile's Library: its next episodes aren't recorded. */
    fun stopDvrShow(origin: String) {
        viewModelScope.launch {
            // As the Library's own removal of an event (its details go too).
            libraryPreferences.removeItem(itemId = origin, itemType = LIBRARY_TYPE_EVENT)
            sportsLibraryStore.forgetEvent(origin)
        }
    }

    /**
     * RCTV Cloud DVR (owner): ON NOW's "Watch Live": its channel live, as the Guide plays it. A game
     * this profile saved plays the way a live game from the Library does ([onPlayLiveGame]); the
     * rest, the Guide's channel it's recorded from.
     */
    fun watchDvrLive(
        card: LibraryDvrCard,
        onRoute: (String) -> Unit,
        onPlayLiveGame: (SportsEvent) -> Unit
    ) {
        val rec = card.recording
        val now = System.currentTimeMillis()
        val savedGame = listOf(card.entry.id, rec.eventKey).distinct()
            .filterNot { com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.isProgramEventId(it) }
            .firstNotNullOfOrNull { id -> libraryEvents[id]?.withStatusNow()?.takeIf { it.isLiveAt(now) } }
        if (savedGame != null) {
            onPlayLiveGame(savedGame)
            return
        }
        viewModelScope.launch {
            val guide = guideLoader?.guide?.value?.takeUnless { it.isPreview }
            val channels = guide?.channels.orEmpty()
            val channelIds = listOfNotNull(
                com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.channelIdOf(card.entry.id),
                com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.channelIdOf(rec.eventKey)
            )
            val wanted = (listOfNotNull(rec.channelUsed, rec.channelName) + rec.channelNames)
                .map { plainChannelName(it) }
                .filter { it.isNotEmpty() }
            val channel = channels.firstOrNull { it.id in channelIds }
                ?: wanted.firstNotNullOfOrNull { name -> channels.firstOrNull { plainChannelName(it.name) == name } }
            val loader = guideLoader
            if (channel == null || loader == null) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, context.getString(R.string.library_dvr_channel_not_found), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            val sources = runCatching { liveTvDataStore.sources.first() }.getOrDefault(emptyList()).filter { it.enabled }
            val url = loader.resolvePlaybackUrl(channel, sources)
            onRoute(
                Screen.Player.createRoute(
                    streamUrl = url,
                    title = channel.name,
                    contentType = "live",
                    contentName = channel.name,
                    logo = channel.logoUrl
                )
            )
        }
    }

    /** A channel's name to compare ("FOX 5 New York" and "fox 5 new york" are the same). */
    private fun plainChannelName(name: String): String =
        name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /**
     * RCTV Cloud DVR (owner): an event in the Library being recorded or recorded: its card for the
     * choice (Watch Live or Start from beginning; Play or Start from beginning).
     */
    fun dvrCardFor(entry: LibraryEntry): LibraryDvrCard? {
        val rec = playableRecordingOf(entry) ?: return null
        val state = _uiState.value
        val key = "$LIBRARY_TYPE_EVENT:${entry.id}"
        val art = rec.imageUrl ?: rec.channelLogo
        return LibraryDvrCard(
            recording = rec,
            entry = entry,
            logos = state.extraLogos[key]?.takeIf { it.isNotEmpty() } ?: listOfNotNull(art),
            event = state.extraEvents[key] ?: state.dvrCardOf(rec).event
        )
    }

    /** RCTV Cloud DVR: the event's recording, when it can be watched (being recorded, or recorded). */
    fun playableRecordingOf(entry: LibraryEntry): com.nuvio.tv.data.dvr.DvrRecording? {
        if (entry.type != LIBRARY_TYPE_EVENT) return null
        return _uiState.value.extraRecordings["$LIBRARY_TYPE_EVENT:${entry.id}"]?.takeIf { it.playable }
    }

    /**
     * RCTV Cloud DVR: plays the event's recording from its start (while it's still being recorded
     * too). It plays from the account's cloud, never from an IPTV connection.
     */
    fun playRecording(entry: LibraryEntry, onRoute: (String) -> Unit) {
        val recording = playableRecordingOf(entry) ?: return
        val dvr = cloudDvr ?: return
        // RCTV (owner, 16 Dec: "todo el mismo player"): on its channel in the live TV player, where
        // this profile left it; the recordings' player only when its channel isn't in the Guide.
        // RCTV (owner, 17 Dec): the recording itself at once, never the channel live first.
        val resumeMs = dvr.resumeMs(recording)
        viewModelScope.launch {
            val route = com.nuvio.tv.ui.screens.player.dvrPlayRoute(recording, resumeMs, guideLoader?.guide?.value) { dvr.playUrl(it) }
            if (route == null) {
                com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, context.getString(R.string.dvr_play_failed), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            onRoute(route)
        }
    }

    private fun extraEntry(
        id: String,
        type: String,
        name: String,
        description: String?,
        genre: String?,
        art: String?,
        addedAt: Long
    ) = LibraryEntry(
        id = id,
        type = type,
        name = name,
        poster = null,
        posterShape = PosterShape.LANDSCAPE,
        background = art,
        logo = art,
        description = description,
        releaseInfo = null,
        imdbRating = null,
        genres = listOfNotNull(genre),
        addonBaseUrl = null,
        listedAt = addedAt
    )

    /**
     * Where an extra item opens: a channel its page (as from the Guide), a league its page, a team
     * its league's page, a game its page.
     */
    fun extraRoute(entry: LibraryEntry): String? = when (entry.type) {
        LIBRARY_TYPE_CUSTOM_CHANNEL -> Screen.ChannelProfile.createRoute(entry.id)
        LIBRARY_TYPE_SPORTS_LEAGUE -> {
            val league = libraryLeagues[entry.id]
            Screen.SportsLeagueDetail.createRoute(
                leagueId = entry.id,
                leagueName = league?.name ?: entry.name,
                sportName = league?.sportName.orEmpty(),
                badgeUrl = league?.badgeUrl
            )
        }
        LIBRARY_TYPE_SPORTS_TEAM -> {
            val team = libraryTeams[entry.id]
            val leagueId = team?.leagueId
            if (team != null && leagueId != null) {
                // The team's own page.
                Screen.SportsTeamDetail.createRoute(
                    leagueId = leagueId,
                    teamId = team.id,
                    name = team.name,
                    badgeUrl = team.badgeUrl,
                    color = team.color
                )
            } else {
                Screen.SportsTeams.route
            }
        }
        LIBRARY_TYPE_EVENT -> {
            // A program saved from the Guide (not a game ESPN has): its channel's page.
            val guideChannelId = com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.channelIdOf(entry.id)
            if (guideChannelId != null) {
                Screen.ChannelProfile.createRoute(guideChannelId)
            } else {
                gameRoute(libraryEvents[entry.id]?.withStatusNow() ?: eventFromEntry(entry))
            }
        }
        else -> null
    }

    /**
     * Takes the item out of the Library: a team out of "My Teams", a league out of "My Sports", a
     * channel out of the Guide's Custom list.
     */
    fun removeExtra(entry: LibraryEntry) {
        viewModelScope.launch {
            when (entry.type) {
                LIBRARY_TYPE_CUSTOM_CHANNEL -> {
                    if (entry.id in liveTvDataStore.customChannelIds.value) liveTvDataStore.toggleCustomChannel(entry.id)
                }
                LIBRARY_TYPE_SPORTS_TEAM -> {
                    // entry.id is the team with its league ([SportsTeamKey]).
                    val saved = sportsPreferences.favoriteTeamIds.value
                    if (entry.id in saved || SportsTeamKey.teamIdOf(entry.id) in saved) sportsPreferences.toggleFavoriteTeam(entry.id)
                }
                LIBRARY_TYPE_SPORTS_LEAGUE -> sportsLibraryStore.removeLeague(entry.id)
                LIBRARY_TYPE_EVENT -> {
                    libraryPreferences.removeItem(itemId = entry.id, itemType = LIBRARY_TYPE_EVENT)
                    sportsLibraryStore.forgetEvent(entry.id)
                }
            }
        }
    }

    /** A saved game that's live now (it plays on its channel instead of opening its page). */
    fun liveGameOf(entry: LibraryEntry): SportsEvent? {
        if (entry.type != LIBRARY_TYPE_EVENT) return null
        if (com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.isProgramEventId(entry.id)) return null
        val event = libraryEvents[entry.id]?.withStatusNow() ?: return null
        return event.takeIf { it.isLiveAt(System.currentTimeMillis()) }
    }

    /** A game saved a while ago that should be over by now shows as finished. */
    private fun SportsEvent.withStatusNow(): SportsEvent {
        val start = startTimeMs ?: return this
        val over = System.currentTimeMillis() > start + GAME_OVER_AFTER_MS
        return if (over && status != SportsEventStatus.FINISHED) copy(status = SportsEventStatus.FINISHED) else this
    }

    /** A game bookmarked before its details were kept: what its Library item says ("Home vs Away • League"). */
    private fun eventFromEntry(entry: LibraryEntry): SportsEvent {
        val matchup = entry.description?.substringBefore(" • ").orEmpty()
        val league = entry.description?.substringAfter(" • ", "")?.takeIf { it.isNotBlank() }
        val home = matchup.substringBefore(" vs ", "").ifBlank { entry.name }
        val away = matchup.substringAfter(" vs ", "")
        val parsed = EspnSportsClient.parseEventId(entry.id)
        return SportsEvent(
            id = entry.id,
            name = entry.name,
            sportName = entry.genres.firstOrNull(),
            leagueId = parsed?.let { "${it.sportPath}:${it.leaguePath}" },
            leagueName = league,
            homeTeamId = null,
            homeTeamName = home,
            homeTeamBadgeUrl = entry.background,
            awayTeamId = null,
            awayTeamName = away,
            awayTeamBadgeUrl = null,
            homeScore = null,
            awayScore = null,
            startTimeMs = null,
            venue = null,
            status = SportsEventStatus.UPCOMING
        )
    }

    private fun gameRoute(event: SportsEvent): String = Screen.SportsGameDetail.createRoute(
        eventId = event.id,
        name = event.name,
        sportName = event.sportName,
        leagueId = event.leagueId,
        leagueName = event.leagueName,
        homeTeamId = event.homeTeamId,
        homeTeamName = event.homeTeamName,
        homeTeamBadgeUrl = event.homeTeamBadgeUrl,
        homeScore = event.homeScore,
        awayTeamId = event.awayTeamId,
        awayTeamName = event.awayTeamName,
        awayTeamBadgeUrl = event.awayTeamBadgeUrl,
        awayScore = event.awayScore,
        startTimeMs = event.startTimeMs,
        venue = event.venue,
        status = event.status.name,
        statusDetail = event.statusDetail
    )

    private companion object {
        /** A game is taken as over this long after it started. */
        const val GAME_OVER_AFTER_MS = 4L * 60 * 60 * 1000
        /** RCTV Cloud DVR: how often the recordings' state is asked (one coming up or recording / none). */
        // RCTV (owner, 22 Dec 2026: the website's free calls): every 3 minutes, like the rest of the app.
        const val DVR_REFRESH_BUSY_MS = 180_000L
        const val DVR_REFRESH_IDLE_MS = 5L * 60 * 1000
    }
}

// Strip leading English articles ("The", "A", "An") when sorting by title, so
// "The Walking Dead" sorts under W and not T. Matches how streaming services
// and most media libraries order titles alphabetically.
private val LEADING_ARTICLE_REGEX = Regex("^(the|an|a)\\s+", RegexOption.IGNORE_CASE)

private fun titleSortKey(title: String): String =
    title.trim().replace(LEADING_ARTICLE_REGEX, "").lowercase(Locale.ROOT)

/** RCTV Control: Light shows movies and series only. */
private fun isLightPlan(plan: com.nuvio.tv.core.rctvcontrol.RctvPlan?): Boolean =
    plan == com.nuvio.tv.core.rctvcontrol.RctvPlan.LIGHT
