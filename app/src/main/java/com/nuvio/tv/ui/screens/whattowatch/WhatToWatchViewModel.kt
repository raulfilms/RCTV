package com.nuvio.tv.ui.screens.whattowatch

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.core.tmdb.TmdbTitleArtService
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.TitleKind
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.LibraryEntryInput
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * RCTV (owner): the "What to Watch?" page. A roulette that picks one movie or series nobody in this
 * profile has watched, started or saved to the library: English-language titles, or Spanish-language
 * ones (Spain or Latin America); never any other language.
 */
enum class WtwStage { START, TUNE, SPINNING, RESULT, EMPTY }

/** TMDB genre ids a choice asks for: movies and series number some genres differently. */
private class GenreSet(val movie: String?, val tv: String?) {
    fun ids(isTv: Boolean): Set<Int> =
        (if (isTv) tv else movie).orEmpty().split('|', ',').mapNotNull { it.trim().toIntOrNull() }.toSet()
}

/** The Tune page's "What's your mood?". */
enum class WtwMood(
    @StringRes val labelRes: Int,
    internal val movieGenres: String,
    internal val tvGenres: String,
    internal val movieWithout: String,
    internal val tvWithout: String,
    internal val minVote: Double? = null
) {
    CHILL_COZY(R.string.wtw_mood_chill, "35|10751|10749|16", "35|10751|16", "27,53,80,10752", "80,9648,10768"),
    EDGE_OF_SEAT(R.string.wtw_mood_edge, "53|28|27|9648", "9648|80|10759", "35,10751,16,10749", "35,10751,16"),
    GOOD_LAUGH(R.string.wtw_mood_laugh, "35", "35", "27", ""),
    MIND_BENDING(R.string.wtw_mood_mind, "878|9648", "10765|9648", "10751,16", "10751,16", minVote = 6.8),
    EMOTIONAL(R.string.wtw_mood_emotional, "18|10749", "18", "27,28", "10759")
}

/** The start page's quick moods: one press and it spins. */
enum class WtwQuickMood(
    @StringRes val labelRes: Int,
    val emoji: String,
    internal val movies: Boolean,
    internal val series: Boolean,
    internal val movieGenres: String?,
    internal val tvGenres: String?,
    internal val movieWithout: String = "",
    internal val tvWithout: String = "",
    internal val minVote: Double? = null
) {
    SOLO_CHILL(R.string.wtw_quick_solo, "🍿", true, true, "35|12|14|16|10751", "35|10751|16|10765", "27", ""),
    DATE_NIGHT(R.string.wtw_quick_date, "💕", true, false, "10749|35", null, "27,16,10751", "", minVote = 6.4),
    UNDER_30(R.string.wtw_quick_under30, "⏱", false, true, null, "35|16", "", ""),
    TURN_BRAIN_OFF(R.string.wtw_quick_brain_off, "🧠", true, true, "28|35|12", "35|10759|10764", "99,36,10752", "99", minVote = 5.8),
    MIND_BENDING(R.string.wtw_quick_mind, "🤯", true, true, "878|9648", "10765|9648", "10751,16", "10751,16", minVote = 6.8),
    WEEKEND_BINGE(R.string.wtw_quick_binge, "🔋", false, true, null, null, "", "", minVote = 7.5),
    /**
     * Little-known titles: well rated, but by few people (no documentaries, TV movies, reality,
     * soaps or kids' shows).
     */
    HIDDEN_GEMS(R.string.wtw_quick_gems, "💎", true, true, null, null, "99,10770", "10762,10764,10766")
}

/** The Tune page's genres (up to two). */
enum class WtwGenre(@StringRes val labelRes: Int, internal val movie: String, internal val tv: String) {
    SCI_FI(R.string.wtw_genre_scifi, "878", "10765"),
    THRILLER(R.string.wtw_genre_thriller, "53", "9648|80"),
    COMEDY(R.string.wtw_genre_comedy, "35", "35"),
    DRAMA(R.string.wtw_genre_drama, "18", "18"),
    DOCUMENTARY(R.string.wtw_genre_documentary, "99", "99"),
    ACTION(R.string.wtw_genre_action, "28", "10759")
}

/** The Tune page's format: a quick movie is under an hour and a half, a movie that or longer. */
enum class WtwFormat(@StringRes val labelRes: Int, val emoji: String) {
    QUICK_MOVIE(R.string.wtw_format_quick, "⚡"),
    MOVIE(R.string.wtw_format_movie, "🎬"),
    TV_SHOWS(R.string.wtw_format_tv, "📺")
}

/** The Tune page's language: the title's own language (English, or Spanish from anywhere). */
enum class WtwLanguage(@StringRes val labelRes: Int, val emoji: String) {
    ENGLISH(R.string.wtw_lang_english, "🇺🇸"),
    SPANISH(R.string.wtw_lang_spanish, "🇪🇸"),
    BOTH(R.string.wtw_lang_both, "🌐")
}

data class WtwFilters(
    val mood: WtwMood? = null,
    val genres: List<WtwGenre> = emptyList(),
    val format: WtwFormat? = null,
    val language: WtwLanguage? = null
) {
    val count: Int
        get() = (if (mood != null) 1 else 0) + genres.size + (if (format != null) 1 else 0) +
            (if (language != null) 1 else 0)
}

/** The roulette's pick, ready for the result card. */
data class WtwPick(
    val tmdbId: Int,
    val isTv: Boolean,
    /** The id the rest of the app uses for it (its IMDb id when TMDB has one). */
    val itemId: String,
    val imdbId: String?,
    val title: String,
    val logo: String?,
    val backdrop: String,
    val poster: String?,
    val year: String?,
    val certification: String?,
    val runtimeMinutes: Int?,
    val seasons: Int?,
    val genres: List<String>,
    val rating: Double?,
    val overview: String?,
    val matchPercent: Int
) {
    val itemType: String get() = if (isTv) "series" else "movie"
}

data class WhatToWatchUiState(
    val stage: WtwStage = WtwStage.START,
    val filters: WtwFilters = WtwFilters(),
    /** The mood the current spin was for (the start page's quick mood or the Tune page's mood). */
    @StringRes val spinMoodRes: Int? = null,
    val pick: WtwPick? = null,
    /** Where Back goes from the spin, the result or "nothing found". */
    val returnStage: WtwStage = WtwStage.START,
    /** The start page's decorative row of backdrops. */
    val stripBackdrops: List<String> = emptyList()
)

@HiltViewModel
class WhatToWatchViewModel @Inject constructor(
    private val tmdbApi: TmdbApi,
    private val libraryRepository: LibraryRepository,
    private val watchProgressRepository: WatchProgressRepository,
    private val tmdbSettingsDataStore: TmdbSettingsDataStore,
    private val titleArtService: TmdbTitleArtService,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val apiKey get() = BuildConfig.TMDB_API_KEY

    private val _state = MutableStateFlow(WhatToWatchUiState())
    val state: StateFlow<WhatToWatchUiState> = _state.asStateFlow()

    /** The library's ids, so "+ My List" shows whether the pick is in it. */
    val myListIds: StateFlow<Set<String>> = libraryRepository.libraryItems
        .map { items -> items.map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private var spinJob: Job? = null
    private var lastSpin: SpinRequest? = null

    /** How many result pages each search has (so a random page is never past the end). */
    private val pagesBySearch = ConcurrentHashMap<String, Int>()

    private data class SpinRequest(
        val filters: WtwFilters,
        val quick: WtwQuickMood?,
        val source: WtwStage
    )

    private class Exclusions(val ids: Set<String>, val names: Set<String>)

    init {
        loadStrip()
        viewModelScope.launch(Dispatchers.IO) { loadShown() }
    }

    // ------------------------------------------------------------------ page actions

    fun openTune() = _state.update { it.copy(stage = WtwStage.TUNE) }

    fun toggleMood(mood: WtwMood) = _state.update {
        it.copy(filters = it.filters.copy(mood = if (it.filters.mood == mood) null else mood))
    }

    fun toggleGenre(genre: WtwGenre) = _state.update {
        val current = it.filters.genres
        val next = when {
            genre in current -> current - genre
            // Up to two: a third replaces the first one picked.
            current.size >= MAX_GENRES -> current.drop(1) + genre
            else -> current + genre
        }
        it.copy(filters = it.filters.copy(genres = next))
    }

    fun toggleFormat(format: WtwFormat) = _state.update {
        it.copy(filters = it.filters.copy(format = if (it.filters.format == format) null else format))
    }

    fun toggleLanguage(language: WtwLanguage) = _state.update {
        it.copy(filters = it.filters.copy(language = if (it.filters.language == language) null else language))
    }

    /** Start page, a quick mood: spin right away. */
    fun spinQuick(quick: WtwQuickMood) = spin(SpinRequest(WtwFilters(), quick, WtwStage.START))

    /** Tune page: spin with the chosen filters. */
    fun spinWithFilters() = spin(SpinRequest(_state.value.filters, null, WtwStage.TUNE))

    /** Tune page's "Skip & Spin Random" (and "nothing found"'s Spin Random): no filters at all. */
    fun spinRandom() {
        val current = _state.value
        val source = when (current.stage) {
            WtwStage.TUNE -> WtwStage.TUNE
            WtwStage.RESULT, WtwStage.EMPTY, WtwStage.SPINNING -> current.returnStage
            WtwStage.START -> WtwStage.START
        }
        spin(SpinRequest(WtwFilters(), null, source))
    }

    /** The result's Spin Again: the same mood and filters, a new title. */
    fun spinAgain() {
        val request = lastSpin ?: SpinRequest(WtwFilters(), null, WtwStage.START)
        spin(request)
    }

    /** Back: from the result (or the spin, or "nothing found") to where the spin started; Tune to start. */
    fun back(): Boolean {
        val current = _state.value
        return when (current.stage) {
            WtwStage.START -> false
            WtwStage.TUNE -> {
                _state.update { it.copy(stage = WtwStage.START) }
                true
            }
            WtwStage.SPINNING, WtwStage.RESULT, WtwStage.EMPTY -> {
                spinJob?.cancel()
                _state.update { it.copy(stage = current.returnStage) }
                true
            }
        }
    }

    fun toggleMyList() {
        val pick = _state.value.pick ?: return
        viewModelScope.launch {
            try {
                libraryRepository.toggleDefault(
                    LibraryEntryInput(
                        itemId = pick.itemId,
                        itemType = pick.itemType,
                        title = pick.title,
                        year = pick.year?.toIntOrNull(),
                        imdbId = pick.imdbId,
                        tmdbId = pick.tmdbId,
                        poster = pick.poster,
                        background = pick.backdrop,
                        logo = pick.logo,
                        description = pick.overview,
                        releaseInfo = pick.year,
                        imdbRating = pick.rating?.toFloat(),
                        genres = pick.genres
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "My List: ${e.message}")
            }
        }
    }

    // ------------------------------------------------------------------ the spin

    private fun spin(request: SpinRequest) {
        spinJob?.cancel()
        lastSpin = request
        val moodRes = request.quick?.labelRes ?: request.filters.mood?.labelRes
        _state.update {
            // The last pick stays while the roulette turns (it fades out with the result).
            it.copy(stage = WtwStage.SPINNING, spinMoodRes = moodRes, returnStage = request.source)
        }
        spinJob = viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            val pick = try {
                findPick(request.filters, request.quick, allowShown = false)
                    ?: findPick(request.filters, request.quick, allowShown = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Spin: ${e.message}")
                null
            }
            // The roulette turns for a moment even when TMDB answers at once.
            val left = MIN_SPIN_MS - (SystemClock.elapsedRealtime() - started)
            if (left > 0) delay(left)
            if (pick != null) rememberShown(shownKey(pick.isTv, pick.tmdbId))
            _state.update {
                it.copy(stage = if (pick != null) WtwStage.RESULT else WtwStage.EMPTY, pick = pick)
            }
        }
    }

    private suspend fun findPick(
        filters: WtwFilters,
        quick: WtwQuickMood?,
        allowShown: Boolean
    ): WtwPick? = withContext(Dispatchers.IO) {
        val language = tmdbLanguage()
        val excluded = exclusions()
        val kinds = kindsFor(filters, quick)
        val languages = languagesFor(filters)
        repeat(MAX_ATTEMPTS) { attempt ->
            val isTv = kinds.random()
            val original = if (languages.size == 1) languages[0] else if (Random.nextFloat() < ENGLISH_SHARE) "en" else "es"
            val results = discover(isTv, original, filters, quick, language, wide = attempt < WIDE_ATTEMPTS)
                ?: return@repeat
            val without = withoutIds(isTv, filters, quick)
            val candidates = results.filter { accept(it, isTv, original, without, excluded, allowShown) }
            // A mood and genres together: the genres are asked for, the mood picks among them.
            val moodIds = filters.mood?.let { GenreSet(it.movieGenres, it.tvGenres).ids(isTv) }.orEmpty()
            val preferred = if (filters.genres.isNotEmpty() && moodIds.isNotEmpty()) {
                candidates.filter { r -> r.genreIds.orEmpty().any { it in moodIds } }.ifEmpty { candidates }
            } else {
                candidates
            }
            for (candidate in preferred.shuffled().take(CHECKS_PER_PAGE)) {
                val pick = build(candidate, isTv, original, language, filters, quick, excluded)
                if (pick != null) return@withContext pick
            }
        }
        null
    }

    /** true for a series, false for a movie: the kinds of title this spin may land on. */
    private fun kindsFor(filters: WtwFilters, quick: WtwQuickMood?): List<Boolean> = when {
        filters.format == WtwFormat.TV_SHOWS -> listOf(true)
        filters.format == WtwFormat.QUICK_MOVIE || filters.format == WtwFormat.MOVIE -> listOf(false)
        quick != null -> buildList {
            if (quick.movies) add(false)
            if (quick.series) add(true)
        }.ifEmpty { listOf(false, true) }
        else -> listOf(false, true)
    }

    private fun languagesFor(filters: WtwFilters): List<String> = when (filters.language) {
        WtwLanguage.ENGLISH -> listOf("en")
        WtwLanguage.SPANISH -> listOf("es")
        WtwLanguage.BOTH, null -> listOf("en", "es")
    }

    private fun withGenres(isTv: Boolean, filters: WtwFilters, quick: WtwQuickMood?): String? {
        if (filters.genres.isNotEmpty()) {
            return filters.genres.joinToString("|") { if (isTv) it.tv else it.movie }
        }
        filters.mood?.let { return if (isTv) it.tvGenres else it.movieGenres }
        return quick?.let { if (isTv) it.tvGenres else it.movieGenres }
    }

    private fun withoutIds(isTv: Boolean, filters: WtwFilters, quick: WtwQuickMood?): Set<Int> {
        val fromMood = filters.mood?.let { GenreSet(it.movieWithout, it.tvWithout).ids(isTv) }.orEmpty() +
            quick?.let { GenreSet(it.movieWithout, it.tvWithout).ids(isTv) }.orEmpty()
        // A genre the viewer picked is never left out because of the mood.
        val picked = filters.genres.flatMap { g -> GenreSet(g.movie, g.tv).ids(isTv) }.toSet()
        // News and talk shows are no roulette picks.
        val always = if (isTv) setOf(GENRE_NEWS, GENRE_TALK) else emptySet()
        return (fromMood - picked) + always
    }

    /**
     * One page of TMDB's catalog for this spin: anywhere in it (any page, in a random order, often
     * within a random decade), so every spin can land on any title that fits, not only the
     * popular ones. [wide] = false keeps to the plain catalog (no decade) when the narrow tries
     * found nothing.
     */
    private suspend fun discover(
        isTv: Boolean,
        original: String,
        filters: WtwFilters,
        quick: WtwQuickMood?,
        language: String,
        wide: Boolean
    ): List<TmdbDiscoverResult>? {
        val genres = withGenres(isTv, filters, quick)
        val without = withoutIds(isTv, filters, quick).sorted().joinToString(",").ifBlank { null }
        val binge = quick == WtwQuickMood.WEEKEND_BINGE
        val gem = quick == WtwQuickMood.HIDDEN_GEMS
        val english = original == "en"
        // Enough votes that the rating means something; the rest of the catalog is in.
        val votes = when {
            gem && isTv -> if (english) 40 else 15
            gem -> if (english) 80 else 25
            isTv && binge -> if (english) 400 else 60
            isTv -> if (english) 80 else 15
            else -> if (english) 150 else 30
        }
        // Hidden gems: few people rated them (the well-known ones have thousands of votes).
        val maxVotes = when {
            !gem -> null
            isTv -> if (english) 600 else 200
            else -> if (english) 1_500 else 400
        }
        val minVote = when {
            gem -> if (isTv) 7.4 else 7.0
            else -> filters.mood?.minVote ?: quick?.minVote ?: if (english) 6.3 else 6.0
        }
        val runtimeGte = when (filters.format) {
            WtwFormat.QUICK_MOVIE -> QUICK_MOVIE_MIN_MINUTES
            WtwFormat.MOVIE -> MOVIE_MIN_MINUTES
            else -> null
        }
        val runtimeLte = if (filters.format == WtwFormat.QUICK_MOVIE) MOVIE_MIN_MINUTES - 1 else null
        val today = LocalDate.now()
        val sort = randomSort(isTv)
        val decade = if (wide) randomDecade(english, today.year) else null
        val from = decade?.let { "$it-01-01" }
        val until = decade
            ?.let { LocalDate.of(it + 9, 12, 31) }
            ?.takeIf { it.isBefore(today) }
            ?.toString()
            ?: today.toString()
        val searchKey = listOf(isTv, original, genres, without, votes, maxVotes, minVote, runtimeGte, runtimeLte, sort, decade)
            .joinToString("/")

        suspend fun fetch(number: Int) = safe {
            if (isTv) {
                tmdbApi.discoverTv(
                    apiKey = apiKey,
                    language = language,
                    page = number,
                    sortBy = sort,
                    firstAirDateGte = from,
                    firstAirDateLte = until,
                    voteCountGte = votes,
                    voteCountLte = maxVotes,
                    withGenres = genres,
                    voteAverageGte = minVote,
                    withOriginalLanguage = original,
                    withoutGenres = without
                )
            } else {
                tmdbApi.discoverMovies(
                    apiKey = apiKey,
                    language = language,
                    page = number,
                    sortBy = sort,
                    releaseDateGte = from,
                    releaseDateLte = until,
                    voteCountGte = votes,
                    voteCountLte = maxVotes,
                    withGenres = genres,
                    voteAverageGte = minVote,
                    withOriginalLanguage = original,
                    withoutGenres = without,
                    withRuntimeGte = runtimeGte,
                    withRuntimeLte = runtimeLte,
                    includeVideo = false
                )
            }
        }?.takeIf { it.isSuccessful }?.body()

        val known = pagesBySearch[searchKey]
        if (known != null) return fetch(Random.nextInt(1, known + 1))?.results.orEmpty()
        // First time for this search: page 1 says how far it goes, then a page anywhere in it.
        val first = fetch(1) ?: return null
        val total = (first.totalPages ?: 1).coerceIn(1, MAX_PAGE)
        pagesBySearch[searchKey] = total
        if (total == 1) return first.results.orEmpty()
        val page = Random.nextInt(1, total + 1)
        if (page == 1) return first.results.orEmpty()
        return (fetch(page) ?: first).results.orEmpty()
    }

    /** A random order to go through the catalog in (with a random page, any title can come up). */
    private fun randomSort(isTv: Boolean): String {
        val roll = Random.nextInt(100)
        return when {
            roll < 35 -> "popularity.desc"
            roll < 55 -> "vote_average.desc"
            roll < 75 -> "vote_count.desc"
            roll < 90 -> if (isTv) "first_air_date.desc" else "primary_release_date.desc"
            else -> if (isTv) "popularity.asc" else "revenue.desc"
        }
    }

    /** Half the spins look inside one decade (more of them recent ones); null = any year. */
    private fun randomDecade(english: Boolean, thisYear: Int): Int? {
        if (Random.nextBoolean()) return null
        val currentDecade = thisYear / 10 * 10
        val roll = Random.nextInt(100)
        val back = when {
            roll < 30 -> 0
            roll < 55 -> 1
            roll < 75 -> 2
            roll < 88 -> 3
            roll < 96 || !english -> 4
            else -> 5
        }
        return currentDecade - back * 10
    }

    private fun accept(
        result: TmdbDiscoverResult,
        isTv: Boolean,
        original: String,
        without: Set<Int>,
        excluded: Exclusions,
        allowShown: Boolean
    ): Boolean {
        if (result.backdropPath.isNullOrBlank()) return false
        if (!result.originalLanguage.equals(original, ignoreCase = true)) return false
        // Many Spanish titles have no English summary on TMDB: they still count.
        if (original == "en" && result.overview.isNullOrBlank()) return false
        if (result.genreIds.orEmpty().any { it in without }) return false
        if (!allowShown && wasShown(shownKey(isTv, result.id))) return false
        if (TitleKind.key("tmdb:${result.id}", if (isTv) TitleKind.SERIES else TitleKind.MOVIE) in excluded.ids) return false
        val names = listOfNotNull(result.title, result.name, result.originalTitle, result.originalName)
            .map(::normalized).filter { it.isNotEmpty() }
        return names.none { it in excluded.names }
    }

    private suspend fun build(
        result: TmdbDiscoverResult,
        isTv: Boolean,
        original: String,
        language: String,
        filters: WtwFilters,
        quick: WtwQuickMood?,
        excluded: Exclusions
    ): WtwPick? = coroutineScope {
        val id = result.id
        val detailsCall = async {
            safe { if (isTv) tmdbApi.getTvDetails(id, apiKey, language) else tmdbApi.getMovieDetails(id, apiKey, language) }
                ?.takeIf { it.isSuccessful }?.body()
        }
        val externalCall = async {
            safe { if (isTv) tmdbApi.getTvExternalIds(id, apiKey) else tmdbApi.getMovieExternalIds(id, apiKey) }
                ?.takeIf { it.isSuccessful }?.body()
        }
        val certificationCall = async { certification(id, isTv, original) }

        val imdbId = externalCall.await()?.imdbId?.takeIf { it.startsWith("tt") }
        // Watched, started or saved under its IMDb id.
        if (imdbId != null && imdbId in excluded.ids) return@coroutineScope null
        val details = detailsCall.await()

        val runtime = if (isTv) {
            details?.episodeRunTime.orEmpty().filter { it > 0 }.minOrNull()
        } else {
            details?.runtime?.takeIf { it > 0 }
        }
        when {
            filters.format == WtwFormat.QUICK_MOVIE && runtime != null && runtime >= MOVIE_MIN_MINUTES -> return@coroutineScope null
            filters.format == WtwFormat.MOVIE && runtime != null && runtime < MOVIE_MIN_MINUTES -> return@coroutineScope null
            quick == WtwQuickMood.UNDER_30 && runtime != null && runtime > UNDER_30_MAX_EPISODE_MINUTES -> return@coroutineScope null
        }

        val title = (if (isTv) details?.name ?: result.name else details?.title ?: result.title)
            ?.takeIf { it.isNotBlank() }
            ?: result.originalTitle ?: result.originalName ?: return@coroutineScope null
        val date = if (isTv) details?.firstAirDate ?: result.firstAirDate else details?.releaseDate ?: result.releaseDate
        val rating = (details?.voteAverage ?: result.voteAverage)?.takeIf { it > 0.0 }
        val genreNames = details?.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }
        val backdrop = imageUrl(details?.backdropPath ?: result.backdropPath, "w1280") ?: return@coroutineScope null
        // The TMDB backdrop and the TMDB logo, the same ones every title has in the rest of the app.
        val logo = titleLogo(id, isTv, title, backdrop)

        WtwPick(
            tmdbId = id,
            isTv = isTv,
            itemId = imdbId ?: "tmdb:$id",
            imdbId = imdbId,
            title = title,
            logo = logo,
            backdrop = backdrop,
            poster = imageUrl(details?.posterPath ?: result.posterPath, "w500"),
            year = date?.take(4)?.takeIf { it.length == 4 },
            certification = certificationCall.await(),
            runtimeMinutes = runtime,
            seasons = if (isTv) details?.numberOfSeasons?.takeIf { it > 0 } else null,
            genres = genreNames,
            rating = rating,
            overview = (details?.overview ?: result.overview)?.takeIf { it.isNotBlank() },
            matchPercent = matchPercent(rating, result, isTv, filters, quick)
        )
    }

    /** A friendly "how well it fits": the title's rating plus each filter it matches. */
    private fun matchPercent(
        rating: Double?,
        result: TmdbDiscoverResult,
        isTv: Boolean,
        filters: WtwFilters,
        quick: WtwQuickMood?
    ): Int {
        val ids = result.genreIds.orEmpty().toSet()
        var score = 74 + (((rating ?: 6.5) - 6.0) * 7).roundToInt()
        filters.mood?.let { if (GenreSet(it.movieGenres, it.tvGenres).ids(isTv).any { g -> g in ids }) score += 3 }
        quick?.let { if (GenreSet(it.movieGenres, it.tvGenres).ids(isTv).any { g -> g in ids }) score += 3 }
        filters.genres.forEach { g -> if (GenreSet(g.movie, g.tv).ids(isTv).any { it in ids }) score += 3 }
        if (filters.format != null) score += 2
        if (filters.language != null) score += 2
        score += Random.nextInt(0, 4)
        return score.coerceIn(72, 99)
    }

    /** The age rating (US first; a Spanish-language title's own country's when the US has none). */
    private suspend fun certification(id: Int, isTv: Boolean, original: String): String? {
        val order = if (original == "es") listOf("US", "ES", "MX") else listOf("US", "GB")
        return if (isTv) {
            val ratings = safe { tmdbApi.getTvContentRatings(id, apiKey) }?.takeIf { it.isSuccessful }?.body()?.results.orEmpty()
            order.firstNotNullOfOrNull { country ->
                ratings.firstOrNull { it.iso31661 == country }?.rating?.trim()?.takeIf { it.isNotEmpty() }
            }
        } else {
            val dates = safe { tmdbApi.getMovieReleaseDates(id, apiKey) }?.takeIf { it.isSuccessful }?.body()?.results.orEmpty()
            order.firstNotNullOfOrNull { country ->
                dates.firstOrNull { it.iso31661 == country }?.releaseDates.orEmpty()
                    .firstNotNullOfOrNull { it.certification?.trim()?.takeIf { c -> c.isNotEmpty() } }
            }
        }
    }

    /** The title's logo as the rest of the app has it (TmdbTitleArtService: English, then Spanish). */
    private suspend fun titleLogo(id: Int, isTv: Boolean, title: String, backdrop: String): String? = safe {
        titleArtService.artFor(
            MetaPreview(
                id = "tmdb:$id",
                type = if (isTv) ContentType.SERIES else ContentType.MOVIE,
                rawType = if (isTv) "series" else "movie",
                name = title,
                poster = null,
                posterShape = PosterShape.LANDSCAPE,
                background = backdrop,
                logo = null,
                description = null,
                releaseInfo = null,
                imdbRating = null,
                genres = emptyList()
            )
        )?.logo
    }

    // ------------------------------------------------------------------ what's left out

    /** Everything watched, started or in the library (by id, and by name for other ids). */
    private suspend fun exclusions(): Exclusions {
        val library = withTimeoutOrNull(EXCLUSIONS_TIMEOUT_MS) { libraryRepository.libraryItems.first() }.orEmpty()
        val progress = withTimeoutOrNull(EXCLUSIONS_TIMEOUT_MS) { watchProgressRepository.allProgress.first() }.orEmpty()
        val watched = withTimeoutOrNull(EXCLUSIONS_TIMEOUT_MS) { watchProgressRepository.watchedItems.first() }.orEmpty()
        val ids = HashSet<String>()
        val names = HashSet<String>()
        library.forEach { entry ->
            ids += TitleKind.key(entry.id, entry.type)
            entry.imdbId?.let { ids += it }
            entry.tmdbId?.let { ids += TitleKind.key("tmdb:$it", entry.type) }
            names += normalized(entry.name)
        }
        progress.forEach { ids += TitleKind.key(it.contentId, it.contentType); names += normalized(it.name) }
        watched.forEach { ids += TitleKind.key(it.contentId, it.contentType); names += normalized(it.title) }
        names.remove("")
        return Exclusions(ids, names)
    }

    // ------------------------------------------------------------------ start page backdrops

    private fun loadStrip() {
        viewModelScope.launch(Dispatchers.IO) {
            val language = tmdbLanguage()
            val today = LocalDate.now().toString()
            // A different page each time, English and Spanish, movies and series.
            fun page() = Random.nextInt(1, STRIP_PAGES + 1)
            val calls = listOf("en", "es").flatMap { original ->
                listOf(
                    async {
                        safe {
                            tmdbApi.discoverMovies(
                                apiKey = apiKey, language = language, page = page(), sortBy = "popularity.desc",
                                releaseDateLte = today, voteCountGte = if (original == "en") 300 else 60,
                                withOriginalLanguage = original, includeVideo = false
                            )
                        }?.takeIf { it.isSuccessful }?.body()?.results.orEmpty()
                    },
                    async {
                        safe {
                            tmdbApi.discoverTv(
                                apiKey = apiKey, language = language, page = page(), sortBy = "popularity.desc",
                                firstAirDateLte = today, voteCountGte = if (original == "en") 200 else 30,
                                withOriginalLanguage = original, withoutGenres = "$GENRE_NEWS,$GENRE_TALK"
                            )
                        }?.takeIf { it.isSuccessful }?.body()?.results.orEmpty()
                    }
                )
            }
            val urls = calls.flatMap { it.await() }
                .shuffled()
                .mapNotNull { imageUrl(it.backdropPath, "w780") }
                .distinct()
                .take(STRIP_SIZE)
            _state.update { it.copy(stripBackdrops = urls) }
        }
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun tmdbLanguage(): String =
        runCatching { tmdbSettingsDataStore.settings.first().language }.getOrNull()?.ifBlank { null } ?: "en"

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "TMDB: ${e.javaClass.simpleName}")
        null
    }

    private fun shownKey(isTv: Boolean, id: Int) = "${if (isTv) "tv" else "movie"}:$id"

    private fun wasShown(key: String): Boolean = synchronized(recentlyShown) { key in recentlyShown }

    private fun rememberShown(key: String) {
        val saved = synchronized(recentlyShown) {
            recentlyShown.remove(key)
            recentlyShown.add(key)
            while (recentlyShown.size > MAX_REMEMBERED) recentlyShown.remove(recentlyShown.first())
            recentlyShown.joinToString(",")
        }
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(PREF_SHOWN, saved).apply()
        } catch (e: Exception) {
            Log.w(TAG, "Shown: ${e.javaClass.simpleName}")
        }
    }

    /** The titles shown before (also on earlier days), read once per app run. */
    private fun loadShown() {
        if (shownLoaded) return
        val saved = try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PREF_SHOWN, null)
        } catch (e: Exception) {
            null
        }
        synchronized(recentlyShown) {
            if (shownLoaded) return
            val earlier = saved?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            // Earlier ones first, this run's after them (newest last).
            val thisRun = recentlyShown.toList()
            recentlyShown.clear()
            (earlier + thisRun).forEach { recentlyShown.remove(it); recentlyShown.add(it) }
            while (recentlyShown.size > MAX_REMEMBERED) recentlyShown.remove(recentlyShown.first())
            shownLoaded = true
        }
    }

    private fun imageUrl(path: String?, size: String): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }

    private fun normalized(name: String?): String {
        if (name.isNullOrBlank()) return ""
        val plain = Normalizer.normalize(name, Normalizer.Form.NFD).replace(DIACRITICS, "")
        return plain.lowercase(Locale.ROOT).replace(NOT_ALPHANUMERIC, "")
    }

    companion object {
        private const val TAG = "WhatToWatch"
        private const val IMAGE_BASE = "https://image.tmdb.org/t/p/"
        private const val MAX_GENRES = 2
        private const val MAX_ATTEMPTS = 6
        private const val CHECKS_PER_PAGE = 3
        /** TMDB's last page of any search. */
        private const val MAX_PAGE = 500
        /** Tries that may look inside one decade (the last ones look at every year). */
        private const val WIDE_ATTEMPTS = 4
        private const val ENGLISH_SHARE = 0.75f
        private const val MIN_SPIN_MS = 1_200L
        private const val EXCLUSIONS_TIMEOUT_MS = 3_000L
        private const val QUICK_MOVIE_MIN_MINUTES = 40
        private const val MOVIE_MIN_MINUTES = 90
        private const val UNDER_30_MAX_EPISODE_MINUTES = 35
        private const val STRIP_SIZE = 32
        private const val STRIP_PAGES = 20
        private const val MAX_REMEMBERED = 3_000
        private const val PREFS = "rctv_what_to_watch"
        private const val PREF_SHOWN = "shown"

        /**
         * Picks already shown (kept across app runs), so the roulette always brings a title it
         * hasn't shown before.
         */
        private val recentlyShown = LinkedHashSet<String>()
        @Volatile
        private var shownLoaded = false
        private const val GENRE_NEWS = 10763
        private const val GENRE_TALK = 10767
        private val DIACRITICS = Regex("\\p{Mn}+")
        private val NOT_ALPHANUMERIC = Regex("[^a-z0-9]")
    }
}
