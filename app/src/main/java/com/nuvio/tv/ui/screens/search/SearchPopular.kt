package com.nuvio.tv.ui.screens.search

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.discover.DiscoverCategory
import com.nuvio.tv.data.discover.TmdbDiscoverRepository
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.TmdbCollectionMediaType
import com.nuvio.tv.ui.components.AppleLandscapeCard
import com.nuvio.tv.ui.screens.livetv.GuideBrowse
import com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot
import com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
import com.nuvio.tv.ui.screens.mainhome.LiveCard
import com.nuvio.tv.ui.screens.mainhome.LiveNowCard
import com.nuvio.tv.ui.screens.sports.isLiveAt
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * RCTV redesign (owner's Search page): Popular Searches. Each one, picked, shows its popular things
 * below as thumbnails, as Home's rows do: the sports and games on now, popular movies, series and
 * documentaries (TMDB), and the News and Kids & Family channels on now (the Guide's categories).
 */
enum class PopularSearch(@StringRes val label: Int, val live: Boolean) {
    LIVE_SPORTS(R.string.rctv_search_popular_live_sports, true),
    MOVIES(R.string.rctv_search_popular_movies, false),
    TV_SHOWS(R.string.rctv_search_popular_tv_shows, false),
    DOCUMENTARIES(R.string.rctv_search_popular_documentaries, false),
    NEWS(R.string.rctv_search_popular_news, true),
    KIDS_FAMILY(R.string.rctv_search_popular_kids_family, true)
}

/** A thumbnail of the row: a title (its page opens) or something on now (it plays). */
sealed class PopularCard {
    abstract val key: String

    data class Title(val item: MetaPreview) : PopularCard() {
        override val key get() = "title_${item.id}"
    }

    data class Live(val card: LiveNowCard) : PopularCard() {
        override val key get() = "live_${card.key}"
    }
}

@HiltViewModel
class SearchPopularViewModel @Inject constructor(
    private val tmdb: TmdbDiscoverRepository,
    private val guideLoader: LiveTvGuideLoader,
    private val sportsIndex: SportsSearchIndex,
    profileManager: com.nuvio.tv.core.profile.ProfileManager,
    rctvAccess: com.nuvio.tv.core.rctvcontrol.RctvAccessManager
) : ViewModel() {
    /** A Kids profile gets no Popular Searches (TMDB's popular titles aren't for kids). */
    val kidsProfile: StateFlow<Boolean> = profileManager.kidsProfileActive

    /** Light (movies and series only): no live ones. */
    val searches: List<PopularSearch> =
        if (rctvAccess.state.value.plan == com.nuvio.tv.core.rctvcontrol.RctvPlan.LIGHT) {
            PopularSearch.entries.filter { !it.live }
        } else {
            PopularSearch.entries
        }

    private val _selected = MutableStateFlow(searches.first())
    val selected: StateFlow<PopularSearch> = _selected.asStateFlow()

    private val titles = MutableStateFlow<Map<PopularSearch, List<MetaPreview>>>(emptyMap())
    private val loading = HashSet<PopularSearch>()

    /** Every minute: what's on changes. */
    private val minute = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(MINUTE_MS)
        }
    }

    val cards: StateFlow<List<PopularCard>> = combine(
        _selected, titles, guideLoader.guide, sportsIndex.state, minute
    ) { search, loaded, guide, sports, now ->
        when (search) {
            PopularSearch.MOVIES, PopularSearch.TV_SHOWS, PopularSearch.DOCUMENTARIES ->
                loaded[search].orEmpty().map { PopularCard.Title(it) }
            PopularSearch.LIVE_SPORTS -> {
                val games = sports.games.map { it.event }
                    .filter { it.isLiveAt(now) }
                    .sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
                    .take(MAX_GAMES)
                    .map { PopularCard.Live(LiveNowCard.Game(it)) }
                games + channelsOn(guide, listOf(GuideBrowse.SPORTS), now)
            }
            PopularSearch.NEWS -> channelsOn(guide, listOf(GuideBrowse.NEWS_INFO, GuideBrowse.NEWS), now)
            PopularSearch.KIDS_FAMILY -> channelsOn(guide, listOf(GuideBrowse.FAMILY_KIDS, GuideBrowse.KIDS), now)
        }.distinctBy { it.key }.take(ROW_SIZE)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        sportsIndex.ensure()
        loadTitles(_selected.value)
    }

    fun select(search: PopularSearch) {
        if (_selected.value == search) return
        _selected.value = search
        loadTitles(search)
    }

    private fun loadTitles(search: PopularSearch) {
        if (search.live || titles.value.containsKey(search) || !loading.add(search)) return
        viewModelScope.launch {
            try {
                val language = tmdb.language()
                val list = when (search) {
                    PopularSearch.MOVIES -> page(TmdbCollectionMediaType.MOVIE, null, language)
                    PopularSearch.TV_SHOWS -> page(TmdbCollectionMediaType.TV, null, language)
                    else -> coroutineScope {
                        val movies = async { page(TmdbCollectionMediaType.MOVIE, DOCUMENTARY_GENRE, language) }
                        val series = async { page(TmdbCollectionMediaType.TV, DOCUMENTARY_GENRE, language) }
                        interleave(movies.await(), series.await())
                    }
                }
                titles.update { it + (search to list.take(ROW_SIZE)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing this time: picked again later, it tries again.
            } finally {
                loading.remove(search)
            }
        }
    }

    private suspend fun page(type: TmdbCollectionMediaType, genre: Int?, language: String): List<MetaPreview> =
        runCatching { tmdb.page(type, DiscoverCategory.POPULAR, genre, null, 1, language).items }
            .getOrDefault(emptyList())
            .filter { it.background != null }

    private fun interleave(a: List<MetaPreview>, b: List<MetaPreview>): List<MetaPreview> = buildList {
        for (i in 0 until maxOf(a.size, b.size)) {
            a.getOrNull(i)?.let(::add)
            b.getOrNull(i)?.let(::add)
        }
    }.distinctBy { it.id }

    /** The [categories]' channels, the ones with something on now first (in the Guide's order). */
    private fun channelsOn(guide: LiveGuideSnapshot?, categories: List<GuideBrowse>, now: Long): List<PopularCard> {
        val usable = guide?.takeIf { !it.isPreview && it.channels.isNotEmpty() } ?: return emptyList()
        val onNow = ArrayList<PopularCard>(ROW_SIZE)
        val others = ArrayList<PopularCard>(ROW_SIZE)
        for (channel in usable.channels) {
            val inCategory = usable.channelCategories[channel.id].orEmpty().any { it in categories }
            if (!inCategory) continue
            val program = usable.epgByChannel[channel.epgChannelId ?: channel.id]?.firstOrNull { it.startMs <= now && it.endMs > now }
            val card = PopularCard.Live(LiveNowCard.Channel(channel, program))
            if (program != null) {
                onNow += card
                if (onNow.size == ROW_SIZE) break
            } else if (others.size < ROW_SIZE) {
                others += card
            }
        }
        return onNow + others
    }

    private companion object {
        const val ROW_SIZE = 20
        const val MAX_GAMES = 8
        const val MINUTE_MS = 60_000L
        /** TMDB's Documentary genre (movies and series alike). */
        const val DOCUMENTARY_GENRE = 99
    }
}

/**
 * RCTV redesign (owner's Search page): "Popular Searches", its pills (the remote on one picks it)
 * and below them that one's thumbnails.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun PopularSearchesSection(
    onOpenTitle: (MetaPreview) -> Unit,
    onOpenLive: (LiveNowCard) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchPopularViewModel = hiltViewModel()
) {
    val kids by viewModel.kidsProfile.collectAsState()
    if (kids) return
    val selected by viewModel.selected.collectAsState()
    val cards by viewModel.cards.collectAsState()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.rctv_search_popular_title),
            color = Color.White,
            fontFamily = RctvDesign.TitleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            modifier = Modifier.padding(start = SEARCH_PAGE_START, bottom = 12.dp)
        )
        Row(
            modifier = Modifier.padding(start = SEARCH_PAGE_START, end = SEARCH_PAGE_START),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            viewModel.searches.forEach { search ->
                PopularPill(
                    text = stringResource(search.label),
                    selected = search == selected,
                    onFocused = { viewModel.select(search) }
                )
            }
        }
        if (cards.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.padding(top = 14.dp),
                contentPadding = PaddingValues(horizontal = SEARCH_PAGE_START, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(cards, key = { it.key }) { card ->
                    when (card) {
                        is PopularCard.Title -> AppleLandscapeCard(item = card.item, onClick = { onOpenTitle(card.item) })
                        is PopularCard.Live -> LiveCard(card = card.card, modifier = Modifier, onClick = { onOpenLive(card.card) }, channelLogo = true)
                    }
                }
            }
        }
    }
}

/** His pill: glass, the picked one with a royal edge, royal with a glow under the remote. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PopularPill(text: String, selected: Boolean, onFocused: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onFocused,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) RctvDesign.Royal.copy(alpha = 0.18f) else RctvDesign.Glass.copy(alpha = 0.85f),
            focusedContainerColor = RctvDesign.Royal,
            pressedContainerColor = RctvDesign.Royal,
            contentColor = if (selected) Color.White else RctvDesign.TextSoft,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) RctvDesign.Royal else RctvDesign.GlassBorder),
                shape = shape
            ),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = Modifier
            .height(34.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .rctvGlow(focused, 17.dp)
    ) {
        Box(modifier = Modifier.fillMaxHeight().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(text = text, fontFamily = RctvDesign.BodyFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
        }
    }
}

/** RCTV redesign: the Search page's left and right margin (his design). */
internal val SEARCH_PAGE_START = 60.dp
