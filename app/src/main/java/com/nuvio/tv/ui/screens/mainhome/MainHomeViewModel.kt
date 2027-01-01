package com.nuvio.tv.ui.screens.mainhome

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.rctvcontrol.RctvBanner
import com.nuvio.tv.core.rctvcontrol.RctvCollection
import com.nuvio.tv.core.rctvcontrol.RctvHomeBanners
import com.nuvio.tv.core.rctvcontrol.RctvPublicFiles
import com.nuvio.tv.data.discover.DiscoverCategory
import com.nuvio.tv.data.discover.TmdbDiscoverRepository
import com.nuvio.tv.data.livetv.LiveTvPlayerSession
import com.nuvio.tv.data.local.LiveTvDataStore
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import com.nuvio.tv.ui.screens.livetv.GuideBrowse
import com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot
import com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
import com.nuvio.tv.ui.screens.search.SportsSearchIndex
import com.nuvio.tv.ui.screens.sports.isLiveAt
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One card of "Live Now": a game on now, or a channel and what's on it. */
@Immutable
/**
 * RCTV (owner): what opens when the app comes back after being left on a channel: the channel
 * live, or (its show was being recorded) the recording from the minute it was left.
 */
sealed class HomeResume {
    data class Live(val channel: LiveTvChannel) : HomeResume()
    data class Recording(val route: String) : HomeResume()
}

sealed class LiveNowCard {
    abstract val key: String

    data class Game(val event: SportsEvent) : LiveNowCard() {
        override val key get() = "game_${event.id}"
    }

    data class Channel(val channel: LiveTvChannel, val program: EpgProgram?) : LiveNowCard() {
        override val key get() = "channel_${channel.id}"
    }
}

/**
 * RCTV (owner, the DVR as YouTube TV's): a show that aired on one of the profile's channels and
 * that the IPTV provider recorded, to watch from its start; [art] is the guide's picture of it.
 */
@Immutable
data class CatchUpCard(
    val channel: LiveTvChannel,
    val program: com.nuvio.tv.domain.model.LiveCatchUpProgram,
    val art: String?
) {
    val key: String get() = "catchup_${channel.id}_${program.startMs}"
}

/** RCTV (owner, like YouTube TV's Home): a Guide category's channels and what's on each right now. */
@Immutable
data class LiveCategoryRow(val category: GuideBrowse, val cards: List<LiveNowCard.Channel>)

/** One slide of the banner at the top: something on now, a title, or a website banner. */
@Immutable
sealed class HeroSlide {
    abstract val key: String

    data class Live(val card: LiveNowCard) : HeroSlide() {
        override val key get() = "live_${card.key}"
    }

    data class Title(val item: MetaPreview) : HeroSlide() {
        override val key get() = "title_${item.id}"
    }

    data class Banner(val banner: RctvBanner) : HeroSlide() {
        override val key get() = "banner_${banner.id}"
    }
}

@Immutable
data class MainHomeUiState(
    val hero: List<HeroSlide> = emptyList(),
    val liveNow: List<LiveNowCard> = emptyList(),
    val recommended: List<MetaPreview> = emptyList(),
    val trending: List<MetaPreview> = emptyList(),
    val recentlyAdded: List<MetaPreview> = emptyList(),
    val favoriteNetworks: List<LiveNowCard.Channel> = emptyList(),
    /** RCTV (owner, the DVR): recorded shows from the channels this profile watches, newest first. */
    val catchUp: List<CatchUpCard> = emptyList(),
    /** RCTV: a row per Guide category with its channels live now (Entertainment, News, Sports...). */
    val liveCategories: List<LiveCategoryRow> = emptyList(),
    val popular: List<MetaPreview> = emptyList(),
    val featuredCollection: RctvCollection? = null,
    /** The website's banners for this Home, by the row they go after ([MainHomeRows]). */
    val banners: Map<String, List<RctvBanner>> = emptyMap(),
    val withLiveTv: Boolean = true
)

/**
 * RCTV (owner): the whole app's Home: what's on Live TV and in Sports now, Continue Watching (Movies
 * & TV's own), TMDB's trending, newest and most popular movies and series, the profile's favorite
 * channels, a featured collection and the website's banners for it. Movies & TV keeps the Home that
 * was (its rows of movies and series).
 */
@HiltViewModel
class MainHomeViewModel @Inject constructor(
    private val guideLoader: LiveTvGuideLoader,
    private val liveTvDataStore: LiveTvDataStore,
    private val sportsIndex: SportsSearchIndex,
    private val tmdb: TmdbDiscoverRepository,
    private val publicFiles: RctvPublicFiles,
    private val homeBanners: RctvHomeBanners,
    private val playerSession: LiveTvPlayerSession,
    private val experienceUpdater: com.nuvio.tv.core.rctvcontrol.RctvExperienceUpdater,
    private val titleArtService: com.nuvio.tv.core.tmdb.TmdbTitleArtService,
    /** RCTV (owner, the DVR): the IPTV provider's recordings of the profile's channels. */
    private val xtreamClient: com.nuvio.tv.data.remote.xtream.XtreamClient,
    /** RCTV Cloud DVR: the channel left while its show was being recorded opens on that minute of it. */
    private val cloudDvr: com.nuvio.tv.data.dvr.CloudDvr,
    private val profileManager: com.nuvio.tv.core.profile.ProfileManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context
) : ViewModel() {
    /** RCTV Cloud DVR: a Kids profile's Home has no recordings row (Kids see only kids' things). */
    val kidsProfile: kotlinx.coroutines.flow.StateFlow<Boolean> = profileManager.kidsProfileActive


    /**
     * RCTV (owner): the title art of Home's title cards (TMDB's backdrop with the title on it, or
     * the title's logo over the backdrop), as on Movies & TV. Not for live channels.
     */
    val titleArt: com.nuvio.tv.domain.repository.TitleArtResolver get() = titleArtService

    private val _uiState = MutableStateFlow(MainHomeUiState())

    /** RCTV (owner): Home is on screen (not under the player, nor the app in the background). */
    private val shown = MutableStateFlow(false)

    fun setShown(onScreen: Boolean) {
        // RCTV (owner, 22 Dec 2026: recordings in Continue Watching on every TV): Home coming on
        // screen reads the account's recordings again, and where this profile left them (at most
        // every 15 seconds).
        // Only an account that records (the others never ask).
        if (onScreen && !shown.value && cloudDvr.enabled.value) viewModelScope.launch { runCatching { cloudDvr.refresh() } }
        shown.value = onScreen
    }
    val uiState: StateFlow<MainHomeUiState> = _uiState.asStateFlow()

    private var recommendedFor: String? = null

    // Before init: its collectors can run at once and use them.
    private var heroBanners: List<RctvBanner> = emptyList()
    private var heroTitles: List<MetaPreview> = emptyList()

    init {
        viewModelScope.launch { loadTitles() }
        viewModelScope.launch {
            val sources = runCatching { liveTvDataStore.sources.first() }.getOrDefault(emptyList()).filter { it.enabled }
            if (sources.isNotEmpty()) guideLoader.ensure(sources)
            _uiState.update { it.copy(withLiveTv = sources.isNotEmpty()) }
        }
        // Live Now, Favorite Networks and the banner: again every minute (what's on changes).
        // RCTV (owner, smoothness): worked out away from the screen's thread, and only while Home is
        // on screen (once at first, so it's ready): never beside a channel or a movie playing.
        viewModelScope.launch {
            var liveWorkedOut = false
            combine(guideLoader.guide, liveTvDataStore.customChannelIds, sportsIndex.state, shown) { guide, favorites, sports, onScreen ->
                LiveInputs(guide, favorites, sports.games.map { it.event }, onScreen)
            }.collectLatest { inputs ->
                if (!inputs.onScreen && liveWorkedOut) return@collectLatest
                while (isActive) {
                    refreshLive(inputs.guide, inputs.favorites, inputs.games)
                    liveWorkedOut = true
                    if (!inputs.onScreen) break
                    delay(MINUTE_MS)
                }
            }
        }
        // RCTV (owner, 1 Jan 2027: "los logos que salgan inmediatamente"): the logos of the recorded
        // games' teams and of the day's games, brought to the TV while Home rests on screen.
        viewModelScope.launch {
            combine(cloudDvr.recordings, sportsIndex.state, shown) { recordings, sports, onScreen -> Triple(recordings, sports, onScreen) }
                .collectLatest { (recordings, sports, onScreen) ->
                    if (!onScreen) return@collectLatest
                    delay(LOGOS_AFTER_MS)
                    val urls = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { logosAhead(recordings, sports.games.map { it.event }, System.currentTimeMillis()) }
                    com.nuvio.tv.core.image.TeamLogoPrefetch.load(appContext, urls)
                }
        }
        viewModelScope.launch {
            combine(homeBanners.visible, publicFiles.collections) { banners, collections -> banners to collections }
                .collect { (banners, collections) ->
                    val featured = collections.firstOrNull { it.items.isNotEmpty() }
                    val mine = banners.filter { it.afterRow.startsWith(MainHomeRows.PREFIX) }
                    _uiState.update { state ->
                        state.copy(
                            featuredCollection = featured,
                            banners = mine.filter { it.afterRow != MainHomeRows.HERO }.groupBy { it.afterRow }
                        ).withHero(mine.filter { it.afterRow == MainHomeRows.HERO })
                    }
                }
        }
        // RCTV (owner, the DVR): Catch Up: what the profile's recorded channels aired (the channels
        // watched last, then the favorites), asked again every few minutes.
        // Only while Home is on screen (never while a channel or a movie plays), a moment after it
        // shows, and not again for the same channels until it's due.
        viewModelScope.launch {
            var loadedAtMs = 0L
            var loadedFor: Set<String>? = null
            combine(guideLoader.guide, liveTvDataStore.recentChannelIds, liveTvDataStore.customChannelIds) { guide, recent, favorites ->
                catchUpChannels(guide, recent, favorites)
            }
                .distinctUntilChanged { a, b -> a.map { it.id }.toSet() == b.map { it.id }.toSet() }
                .combine(shown) { channels, onScreen -> channels.takeIf { onScreen } }
                .collectLatest { channels ->
                    if (channels == null) return@collectLatest
                    val ids = channels.map { it.id }.toSet()
                    val sinceLoadMs = System.currentTimeMillis() - loadedAtMs
                    delay(
                        if (ids != loadedFor || sinceLoadMs !in 0 until CATCH_UP_REFRESH_MS) CATCH_UP_SETTLE_MS
                        else CATCH_UP_REFRESH_MS - sinceLoadMs
                    )
                    while (isActive) {
                        loadCatchUp(channels)
                        loadedAtMs = System.currentTimeMillis()
                        loadedFor = ids
                        delay(CATCH_UP_REFRESH_MS)
                    }
                }
        }
        sportsIndex.ensure()
        // RCTV ("Update Your Experience"): TMDB's rows asked again.
        viewModelScope.launch {
            experienceUpdater.updates.drop(1).collect { loadTitles() }
        }
    }

    /** "Recommended for You": like the title watched last ([contentId]); TMDB's best rated when there's none. */
    fun recommendFor(contentId: String?, isSeries: Boolean) {
        val key = contentId ?: ""
        if (key == recommendedFor) return
        recommendedFor = key
        viewModelScope.launch {
            val language = tmdb.language()
            val liked = if (contentId != null) {
                runCatching { tmdb.recommendationsFor(contentId, isSeries, language) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val list = liked.ifEmpty { both(DiscoverCategory.TOP_RATED, language) }
            _uiState.update { it.copy(recommended = list.take(ROW_SIZE)) }
        }
    }

    /**
     * RCTV (owner): the channel the app was left playing (the Home button, the TV turned off), to
     * play again as the app opens: once per app start, within [RESUME_MAX_AGE_MS], when the Guide
     * still has it. Nothing is kept running for it while the app is closed.
     */
    suspend fun resumeTarget(): HomeResume? {
        if (resumeAsked) return null
        resumeAsked = true
        val resume = runCatching { liveTvDataStore.takeResume(RESUME_MAX_AGE_MS) }.getOrNull() ?: return null
        val guide = kotlinx.coroutines.withTimeoutOrNull(RESUME_GUIDE_WAIT_MS) {
            guideLoader.guide.first { it != null && !it.isPreview && it.channels.isNotEmpty() }
        } ?: return null
        val channel = guide.channels.firstOrNull { it.id == resume.channelId } ?: return null
        // RCTV (owner: "si se está grabando, se recuerde hasta el momento… o el minuto"): its show
        // was being recorded when the app was left: that recording, from that minute.
        runCatching { recordingResume(channel, guide, resume.leftAtMs) }.getOrNull()?.let { return it }
        return HomeResume.Live(playable(channel))
    }

    /** The channel's show at [leftAtMs], when the account recorded it: its player, from that minute. */
    private suspend fun recordingResume(
        channel: LiveTvChannel,
        guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot,
        leftAtMs: Long?
    ): HomeResume.Recording? {
        if (leftAtMs == null || !cloudDvr.enabled.value) return null
        cloudDvr.refresh(force = true)
        val program = guide.epgByChannel[channel.epgChannelId ?: channel.id].orEmpty()
            .firstOrNull { it.isAiringAt(leftAtMs) } ?: return null
        val recording = cloudDvr.playableRecordingFor(channel, program) ?: return null
        // Left before the recorder started (it starts 5 minutes early): live instead.
        if (leftAtMs < recording.recordedFromMs) return null
        val position = recording.positionAt(leftAtMs - RESUME_RECORDING_BACK_MS)
        // Back in the recording in the live TV player, where it was left (RCTV, owner, 22 Dec: always
        // that player, never the movies').
        return com.nuvio.tv.ui.screens.player.dvrOpenRoute(recording, guide, recording.recordedFromMs + position) { cloudDvr.playUrl(it) }
            ?.let { HomeResume.Recording(it) }
    }

    /**
     * RCTV (owner: "Resume from last watch"): a recording from where this profile left it
     * ([resumeMs]) or from its start: on its channel in the live TV player while it's still being
     * recorded, else in the recordings' player. Null when its playlist couldn't be had.
     */
    /**
     * RCTV (owner, 22 Dec 2026: recordings in Continue Watching, "Watch Live" first while it's still
     * on): the recording's channel in the Guide, when the Guide has it.
     */
    fun liveChannelOf(recording: com.nuvio.tv.data.dvr.DvrRecording): LiveTvChannel? =
        guideLoader.guide.value?.takeUnless { it.isPreview }
            ?.let { com.nuvio.tv.data.dvr.DvrLinks.channelOf(recording, it.channels, it.allChannels) }

    suspend fun dvrPlayRoute(recording: com.nuvio.tv.data.dvr.DvrRecording, resumeMs: Long?): String? =
        com.nuvio.tv.ui.screens.player.dvrPlayRoute(recording, resumeMs, guideLoader.guide.value) { cloudDvr.playUrl(it) }

    /** A channel ready to play (some providers hand out its address only when asked). */
    suspend fun playable(channel: LiveTvChannel): LiveTvChannel {
        val sources = runCatching { liveTvDataStore.sources.first() }.getOrDefault(emptyList()).filter { it.enabled }
        // The player's Networks row: the Guide's channels.
        guideLoader.guide.value?.takeIf { !it.isPreview && it.channels.isNotEmpty() }?.let { guide ->
            if (playerSession.guide.value.channels.isEmpty()) {
                playerSession.publish(
                    LiveTvPlayerSession.Guide(
                        channels = guide.channels,
                        epgByChannel = guide.epgByChannel,
                        customChannelIds = liveTvDataStore.customChannelIds.value
                    )
                )
            }
        }
        return runCatching { channel.copy(streamUrl = guideLoader.resolvePlaybackUrl(channel, sources)) }.getOrDefault(channel)
    }

    /** The recorded channels Catch Up looks at: the ones watched last, the favorites, else the Guide's first. */
    private fun catchUpChannels(
        guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
        recent: List<String>,
        favorites: Set<String>
    ): List<LiveTvChannel> {
        val recorded = guide?.takeIf { !it.isPreview }?.channels?.filter { it.archiveDays > 0 }.orEmpty()
        if (recorded.isEmpty()) return emptyList()
        val byId = recorded.associateBy { it.id }
        val mine = (recent + favorites).mapNotNull { byId[it] }.distinctBy { it.id }
        return mine.ifEmpty { recorded }.take(CATCH_UP_CHANNELS)
    }

    private suspend fun loadCatchUp(channels: List<LiveTvChannel>) {
        if (channels.isEmpty()) {
            _uiState.update { it.copy(catchUp = emptyList()) }
            return
        }
        val now = System.currentTimeMillis()
        val guide = guideLoader.guide.value
        // One channel at a time: never a burst of downloads beside what plays.
        val cards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            channels.flatMap { channel ->
                if (!isActive) throw CancellationException()
                run {
                    val recorded = try {
                        xtreamClient.fetchCatchUp(channel, now)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Never the address (it carries the account's login): only what kind of failure.
                        android.util.Log.w("MainHomeVM", "Catch-up list failed: ${e.javaClass.simpleName}")
                        emptyList()
                    }
                    val programs = channel.epgChannelId?.let { guide?.epgByChannel?.get(it) }.orEmpty()
                    recorded.filter { it.endMs <= now }.take(CATCH_UP_PER_CHANNEL).map { program ->
                        CatchUpCard(
                            channel = channel,
                            program = program,
                            art = programs.firstOrNull { it.startMs == program.startMs }?.imageUrl
                        )
                    }
                }
            }
        }
        _uiState.update { state ->
            state.copy(catchUp = cards.sortedByDescending { it.program.endMs }.distinctBy { it.key }.take(ROW_SIZE))
        }
    }

    private suspend fun loadTitles() {
        try {
            val language = tmdb.language()
            coroutineScope {
                val trending = async { both(DiscoverCategory.TRENDING, language) }
                val recent = async { both(DiscoverCategory.NEW, language) }
                val popular = async { both(DiscoverCategory.POPULAR, language) }
                val trendingList = trending.await()
                _uiState.update { it.copy(trending = trendingList.take(ROW_SIZE)).withHero(null, trendingList) }
                _uiState.update { it.copy(recentlyAdded = recent.await().take(ROW_SIZE), popular = popular.await().take(ROW_SIZE)) }
                // The banner's titles with their logos (as Movies & TV's banner shows them).
                val withLogos = titleArtService.withLogos(trendingList.take(HERO_TITLES))
                _uiState.update { it.withHero(null, withLogos + trendingList.drop(HERO_TITLES)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The rows stay out; the rest of Home shows.
        }
    }

    /** Movies and series of [category], one of each in turn, the ones with a picture. */
    private suspend fun both(category: DiscoverCategory, language: String): List<MetaPreview> = coroutineScope {
        val movies = async { runCatching { tmdb.page(TmdbCollectionMediaType.MOVIE, category, null, null, 1, language).items }.getOrDefault(emptyList()) }
        val series = async { runCatching { tmdb.page(TmdbCollectionMediaType.TV, category, null, null, 1, language).items }.getOrDefault(emptyList()) }
        val m = movies.await().filter { it.background != null }
        val s = series.await().filter { it.background != null }
        buildList {
            for (i in 0 until maxOf(m.size, s.size)) {
                m.getOrNull(i)?.let(::add)
                s.getOrNull(i)?.let(::add)
            }
        }.distinctBy { it.id }
    }

    private class LiveInputs(
        val guide: LiveGuideSnapshot?,
        val favorites: Set<String>,
        val games: List<SportsEvent>,
        val onScreen: Boolean
    )

    private class LiveRows(
        val liveNow: List<LiveNowCard>,
        val favoriteNetworks: List<LiveNowCard.Channel>,
        val liveCategories: List<LiveCategoryRow>
    )

    /** The logos to have ahead: the recorded games' teams, then the games on now or in the next hours. */
    private fun logosAhead(recordings: List<com.nuvio.tv.data.dvr.DvrRecording>, games: List<SportsEvent>, now: Long): List<String> {
        val recorded = recordings.filter { !it.espnEventId.isNullOrBlank() }.flatMap { recording ->
            val (home, away) = com.nuvio.tv.data.dvr.DvrLinks.teamsOf(recording)
            listOf(home, away).mapNotNull { com.nuvio.tv.data.sports.TeamDirectory.find(recording.espnLeague, it)?.badgeUrl }
        }
        val today = games.asSequence()
            .filter { game -> game.isLiveAt(now) || (game.startTimeMs ?: 0L) - now in 0L..LOGOS_HOURS_AHEAD_MS }
            .sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
            .take(LOGOS_GAMES)
            .flatMap { sequenceOf(it.awayTeamBadgeUrl, it.homeTeamBadgeUrl) }
            .filterNotNull()
        return (recorded + today).filter { it.startsWith("https://") }.distinct()
    }

    private suspend fun refreshLive(guide: LiveGuideSnapshot?, favorites: Set<String>, games: List<SportsEvent>) {
        val rows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            liveRowsOf(guide, favorites, games)
        }
        _uiState.update { state ->
            state.copy(
                liveNow = rows.liveNow,
                favoriteNetworks = rows.favoriteNetworks,
                liveCategories = rows.liveCategories
            ).withHero(null, null)
        }
    }

    private fun liveRowsOf(guide: LiveGuideSnapshot?, favorites: Set<String>, games: List<SportsEvent>): LiveRows {
        val now = System.currentTimeMillis()
        val liveGames = games.filter { it.isLiveAt(now) }.sortedBy { it.startTimeMs ?: Long.MAX_VALUE }.take(MAX_GAMES)
        val usable = guide?.takeIf { !it.isPreview && it.channels.isNotEmpty() }
        fun cardOf(channel: LiveTvChannel) = LiveNowCard.Channel(
            channel,
            usable?.epgByChannel?.get(channel.epgChannelId ?: channel.id)?.firstOrNull { it.startMs <= now && it.endMs > now }
        )
        val favoriteCards = usable?.channels.orEmpty().filter { it.id in favorites }.map(::cardOf)
        // The Guide's first channels (ABC, NBC, FOX, CBS and CW lead it).
        val networks = usable?.channels.orEmpty().take(TOP_NETWORKS).filter { it.id !in favorites }.map(::cardOf)
        val liveNow = (liveGames.map { LiveNowCard.Game(it) } + favoriteCards + networks)
            .distinctBy { it.key }
            .take(ROW_SIZE)
        val liveCategories = usable?.let { snapshot ->
            liveCategoryRows(snapshot) { channel -> cardOf(channel) }
        }.orEmpty()
        return LiveRows(liveNow, favoriteCards.take(ROW_SIZE), liveCategories)
    }

    /**
     * RCTV (owner, like YouTube TV's Home): each Guide category's channels, the ones with something
     * on now first (in the Guide's order), at most [ROW_SIZE] a row. The owner's categories with his
     * list; another provider's guide, the usual ones. A Kids profile's guide has only its own.
     */
    private fun liveCategoryRows(
        guide: LiveGuideSnapshot,
        cardOf: (LiveTvChannel) -> LiveNowCard.Channel
    ): List<LiveCategoryRow> {
        val categories = if (guide.curated) {
            // RCTV (owner): Puerto Rico is a Guide category only (no row of its own on Home).
            GuideBrowse.CURATED_CATEGORIES.filter { it != GuideBrowse.INTERNATIONAL && it != GuideBrowse.PUERTO_RICO }
        } else {
            OTHER_PROVIDER_CATEGORIES
        }
        return categories.mapNotNull { category ->
            // The ones with something on first (in the Guide's order), then the others: it stops
            // once the row is full of channels with something on.
            val onNow = ArrayList<LiveNowCard.Channel>(ROW_SIZE)
            val others = ArrayList<LiveNowCard.Channel>(ROW_SIZE)
            for (channel in guide.channels) {
                if (category !in guide.channelCategories[channel.id].orEmpty()) continue
                val card = cardOf(channel)
                if (card.program != null) {
                    onNow += card
                    if (onNow.size == ROW_SIZE) break
                } else if (others.size < ROW_SIZE) {
                    others += card
                }
            }
            val cards = (onNow + others).take(ROW_SIZE)
            cards.takeIf { it.isNotEmpty() }?.let { LiveCategoryRow(category, it) }
        }
    }

    /**
     * The banner at the top: the website's banners for it first, then what's on now (games first)
     * and TMDB's trending titles, mixed, at most [HERO_SIZE].
     */
    private fun MainHomeUiState.withHero(banners: List<RctvBanner>?, titles: List<MetaPreview>? = null): MainHomeUiState {
        if (banners != null) heroBanners = banners
        if (titles != null) heroTitles = titles
        val live = liveNow.take(3).map { HeroSlide.Live(it) }
        val featured = heroTitles.take(HERO_TITLES).map { HeroSlide.Title(it) }
        val mixed = buildList {
            addAll(heroBanners.map { HeroSlide.Banner(it) })
            for (i in 0 until maxOf(live.size, featured.size)) {
                live.getOrNull(i)?.let(::add)
                featured.getOrNull(i)?.let(::add)
            }
        }.distinctBy { it.key }.take(HERO_SIZE)
        return copy(hero = mixed)
    }

    private companion object {
        /** Asked once per app start (not every time Home shows). */
        @Volatile var resumeAsked = false
        const val RESUME_MAX_AGE_MS = 12L * 60 * 60 * 1000
        /** A few seconds before the minute it was left, so nothing is missed. */
        const val RESUME_RECORDING_BACK_MS = 10_000L
        const val RESUME_GUIDE_WAIT_MS = 10_000L

        const val MINUTE_MS = 60_000L
        const val ROW_SIZE = 20
        /** The games' logos ahead: Home shown this long, the games of the next hours, and how many. */
        const val LOGOS_AFTER_MS = 5_000L
        const val LOGOS_HOURS_AHEAD_MS = 12L * 60 * MINUTE_MS
        const val LOGOS_GAMES = 40
        /** Catch Up: how many channels it looks at, how many shows from each, and how often. */
        const val CATCH_UP_CHANNELS = 6
        const val CATCH_UP_PER_CHANNEL = 4
        const val CATCH_UP_REFRESH_MS = 10 * MINUTE_MS
        /** Home shown this long before Catch Up is asked for (what was opened goes first). */
        const val CATCH_UP_SETTLE_MS = 4_000L
        /** Another provider's guide: its usual categories with a live row each. */
        val OTHER_PROVIDER_CATEGORIES = listOf(
            GuideBrowse.NEWS, GuideBrowse.SPORTS, GuideBrowse.TV_SHOWS, GuideBrowse.MOVIES, GuideBrowse.KIDS, GuideBrowse.LATINO
        )
        const val MAX_GAMES = 8
        const val TOP_NETWORKS = 5
        const val HERO_SIZE = 8
        /** Titles in the banner (with live channels and the website's banners). */
        const val HERO_TITLES = 4
    }
}

/** The new Home's rows, as the website's banners name the row they go after. */
object MainHomeRows {
    const val PREFIX = "main_"
    const val HERO = "main_hero"
    const val LIVE_NOW = "main_live_now"
    const val CONTINUE_WATCHING = "main_continue_watching"
    /** RCTV Cloud DVR (owner): the account's newest recordings, one per show, on every profile (not Kids). */
    const val RECENTLY_RECORDED = "main_recently_recorded"
    /** RCTV (owner, the DVR): recorded shows from the profile's channels. */
    const val CATCH_UP = "main_catch_up"
    const val RECOMMENDED = "main_recommended"
    const val CATEGORIES = "main_categories"
    const val TRENDING = "main_trending"
    const val RECENTLY_ADDED = "main_recently_added"
    const val FAVORITE_NETWORKS = "main_favorite_networks"
    const val POPULAR = "main_popular"
    const val FEATURED_COLLECTION = "main_featured_collection"
}
