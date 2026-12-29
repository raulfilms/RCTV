package com.nuvio.tv.data.livetv

import com.nuvio.tv.core.util.FastText
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.core.tracking.providerId
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.data.remote.api.TmdbEpisode
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LibraryEntryInput
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.MetaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** An episode of a series on TMDB: the one a guide program is airing. */
data class LiveEpisode(
    val season: Int,
    val episode: Int,
    val name: String?,
    val overview: String?,
    val still: String?,
    val airDate: String?
)

/** A season of a series on TMDB. */
data class LiveSeason(val number: Int, val name: String?, val episodeCount: Int)

/** A guide program's movie or series on TMDB (with the episode airing, when it could be told). */
data class LiveProgramMatch(
    val isMovie: Boolean,
    val tmdbId: Int,
    val name: String,
    val year: Int?,
    val poster: String?,
    val backdrop: String?,
    val overview: String?,
    val rating: Float?,
    val genres: List<String>,
    val episode: LiveEpisode? = null
) {
    val itemId: String get() = "tmdb:$tmdbId"
    val itemType: String get() = if (isMovie) "movie" else "series"
}

/** What adding a program to the library came to. */
enum class LiveLibraryResult { ADDED, ALREADY_IN_LIBRARY, ADDED_SERIES_INSTEAD, NOT_FOUND, FAILED }

/**
 * Links what's on in the Live TV guide to TMDB (the movie, or the series and the episode airing) and
 * puts it in the library, so it opens like any other title.
 */
@Singleton
class LiveProgramLibrary @Inject constructor(
    private val tmdbApi: TmdbApi,
    private val tmdbSettingsDataStore: TmdbSettingsDataStore,
    private val libraryRepository: LibraryRepository,
    private val tmdbService: TmdbService,
    private val metaRepository: MetaRepository
) {
    private val apiKey get() = BuildConfig.TMDB_API_KEY
    private val limiter = Semaphore(4)

    private data class Optional<T>(val value: T?)
    private val matchCache = ConcurrentHashMap<String, Optional<LiveProgramMatch>>()
    private val seasonCache = ConcurrentHashMap<String, List<TmdbEpisode>>()

    private suspend fun language(): String =
        runCatching { tmdbSettingsDataStore.settings.first().language }.getOrNull()?.ifBlank { null } ?: "en"

    /**
     * The program's title on TMDB, matched by its exact name (so a game or a newscast finds nothing),
     * and for a series the episode airing: by its name in the guide, else by its air date. Null when
     * TMDB has no such title. Throws when TMDB can't be reached.
     */
    suspend fun match(program: EpgProgram): LiveProgramMatch? = withContext(Dispatchers.IO) {
        val language = language()
        val key = "${program.title}|${program.subtitle}|${program.description?.hashCode() ?: 0}|${program.startMs / DAY_MS}|" +
            "${program.seasonNumber}.${program.episodeNumber}.${program.originalAirDay}|$language"
        matchCache[key]?.let { return@withContext it.value }

        // RCTV: the title as the guide found it already (kept): TMDB isn't searched twice for it.
        val found = findTitle(program)
        var failed = false
        val match = if (found != null && !found.isMovie) {
            // RCTV: the episode named in the title ("Series : Episode") is the episode's name.
            val episodeProgram = if (program.subtitle.isNullOrBlank()) {
                episodePartOf(cleanTitle(program.title))?.let { program.copy(subtitle = it) } ?: program
            } else {
                program
            }
            found.copy(episode = runCatching { findEpisode(found.tmdbId, episodeProgram, language) }
                .onFailure { if (it is CancellationException) throw it; failed = true }
                .getOrNull())
        } else {
            found
        }
        // RCTV: TMDB not reached for the episode: asked again next time (not kept as "no episode").
        if (!failed) matchCache[key] = Optional(match)
        match
    }

    /**
     * The program's movie or series on TMDB, by its exact name, without looking for the episode:
     * what the guide shows its artwork from. Null when TMDB has no such title, when the title is a
     * generic one ("News", "Paid Programming"). Throws when TMDB can't be reached (nothing is
     * remembered then, so it's asked again next time).
     */
    suspend fun findTitle(program: EpgProgram, retryNow: Boolean = false): LiveProgramMatch? = withContext(Dispatchers.IO) {
        val rawTitle = cleanTitle(program.title)
        val year = TRAILING_YEAR.find(rawTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val title = rawTitle.replace(TRAILING_YEAR, "").trim()
        if (title.length < 2 || normalize(title) in GENERIC_TITLES) return@withContext null
        val looksLikeMovie = program.categoryWords().any { "movie" in it || "film" in it }
        // RCTV: what the guide says of it picks among the titles of its name (see bestTitle).
        val key = "${normalize(title)}|$year|$looksLikeMovie|${program.subtitle}|${program.description?.hashCode() ?: 0}"
        titleCache[key]?.let { return@withContext it.value }
        // TMDB didn't answer for this title a moment ago: not asked again for every focus or open
        // (it's asked again in a minute; nothing is remembered as "not on TMDB").
        // ([retryNow]: the player asking again for what's on, a few times, on its own.)
        if (!retryNow) failedTitles[key]?.let { failedAt ->
            if (System.currentTimeMillis() - failedAt < FAILED_RETRY_MS) throw java.io.IOException("TMDB unavailable for now")
        }
        val language = language()
        val found = try {
            // RCTV (owner: "Naked and Afraid : Enter the Queen" wasn't found): guides that put the
            // episode in the title ("Series : Episode", "Series - Episode") are looked up by the
            // series' part when the whole title isn't a title on TMDB.
            bestTitle(program, title, year, language)
                ?: seriesPartOf(title)?.let { part -> bestTitle(program, part, year, language) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failedTitles[key] = System.currentTimeMillis()
            throw e
        }
        failedTitles.remove(key)
        // Not on TMDB is remembered too: the same program isn't searched again.
        titleCache[key] = Optional(found)
        found
    }

    private val titleCache = ConcurrentHashMap<String, Optional<LiveProgramMatch>>()
    private val failedTitles = ConcurrentHashMap<String, Long>()
    private val seasonsCache = ConcurrentHashMap<String, List<LiveSeason>>()

    /**
     * A series' seasons on TMDB, in order (specials last). Throws when TMDB can't be reached.
     */
    suspend fun seasons(tvId: Int): List<LiveSeason> = withContext(Dispatchers.IO) {
        val language = language()
        val key = "$tvId:$language"
        seasonsCache[key]?.let { return@withContext it }
        val details = limiter.withPermit {
            val response = tmdbApi.getTvDetails(tvId, apiKey, language)
            if (!response.isSuccessful) throw java.io.IOException("TMDB details HTTP ${response.code()}")
            response.body()
        }
        val seasons = details?.seasons.orEmpty()
            .mapNotNull { season ->
                val number = season.seasonNumber ?: return@mapNotNull null
                LiveSeason(number = number, name = season.name?.takeIf { it.isNotBlank() }, episodeCount = season.episodeCount ?: 0)
            }
            .filter { it.episodeCount > 0 }
            .sortedBy { if (it.number == 0) Int.MAX_VALUE else it.number }
        if (seasons.isNotEmpty()) seasonsCache[key] = seasons
        seasons
    }

    /** A season's episodes on TMDB (empty when TMDB can't be reached). */
    suspend fun episodes(tvId: Int, season: Int): List<LiveEpisode> = withContext(Dispatchers.IO) {
        seasonEpisodes(tvId, season, language()).mapNotNull { it.toLiveEpisode(season) }
    }

    /**
     * Whether the movie or the series is in the library: under the id its page keeps it under (its
     * IMDb id), or under the "tmdb:" id the guide used to save it with.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun isInLibrary(match: LiveProgramMatch): Flow<Boolean> =
        flow { emit(libraryId(match)) }
            .flatMapLatest { id ->
                if (id == match.itemId) {
                    libraryRepository.isInLibrary(id, match.itemType)
                } else {
                    combine(
                        libraryRepository.isInLibrary(id, match.itemType),
                        libraryRepository.isInLibrary(match.itemId, match.itemType)
                    ) { canonical, legacy -> canonical || legacy }
                }
            }
            .distinctUntilChanged()

    /**
     * Adds the movie or the series to the library as the same title its page adds (its IMDb id and
     * the catalog's artwork), so it's one entry wherever it's added from. Nothing is taken out if
     * it's already there.
     */
    suspend fun addTitle(match: LiveProgramMatch): LiveLibraryResult {
        val id = libraryId(match)
        if (id != match.itemId) {
            // Saved by the guide before under its "tmdb:" id: it becomes the title's own entry.
            val legacyInLibrary = runCatching { libraryRepository.isInLibrary(match.itemId, match.itemType).first() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(false)
            if (legacyInLibrary) {
                mergeGuideEntries()
                return LiveLibraryResult.ALREADY_IN_LIBRARY
            }
        }
        return add(catalogInput(id, match.itemType, fallback = match.toInput(id)))
    }

    /**
     * RCTV (owner, 28 Dec 2026: the player's "Stop and Remove from Library"): the series (or movie)
     * out of the library, under each id it may be kept under. False when it couldn't be taken out
     * (a tracking service asks to confirm it on its page).
     */
    suspend fun removeTitle(match: LiveProgramMatch): Boolean = try {
        var removed = true
        for (id in listOf(libraryId(match), match.itemId).distinct()) {
            if (!libraryRepository.isInLibrary(id, match.itemType).first()) continue
            val result = libraryRepository.toggleDefault(match.toInput(id))
            if (result.requiresRemovalConfirmation) removed = false
        }
        removed
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /** The id the series' page (and its DVR button) keeps it under. */
    suspend fun seriesId(match: LiveProgramMatch): String = libraryId(match)

    /**
     * The id the rest of the app keeps a title under (its page, the catalogs, the library): its IMDb
     * id, else "tmdb:<id>" when TMDB doesn't know it (or can't be reached).
     */
    private suspend fun libraryId(match: LiveProgramMatch): String =
        imdbIdFor(match.tmdbId, match.itemType) ?: match.itemId

    /** The title's IMDb id (what the sources are asked by); null when TMDB doesn't know it. */
    suspend fun imdbId(match: LiveProgramMatch): String? = imdbIdFor(match.tmdbId, match.itemType)

    /**
     * RCTV (owner, 23 Dec 2026, voice: "pon Home Alone 2", "play John Wick", "pon Young Sheldon"):
     * the movie or series said out loud, as TMDB has it ([com.nuvio.tv.core.voice.VoiceTitles]);
     * when none is named so (its name in Spanish, say), TMDB's own best known result. Null when TMDB
     * has nothing for it. Throws when TMDB can't be reached.
     */
    suspend fun findSpokenTitle(spoken: String): LiveProgramMatch? = withContext(Dispatchers.IO) {
        val query = spoken.trim()
        if (query.length < 2) return@withContext null
        val language = language()
        val (movies, series) = coroutineScope {
            val m = async { limiter.withPermit { tmdbApi.searchMovies(apiKey, query, language) } }
            val t = async { limiter.withPermit { tmdbApi.searchTv(apiKey, query, language) } }
            m.await() to t.await()
        }
        if (!movies.isSuccessful && !series.isSuccessful) throw java.io.IOException("TMDB search HTTP ${movies.code()}")
        val all = movies.body()?.results.orEmpty().take(SPOKEN_RESULTS).map { it to false } +
            series.body()?.results.orEmpty().take(SPOKEN_RESULTS).map { it to true }
        if (all.isEmpty()) return@withContext null
        val index = com.nuvio.tv.core.voice.VoiceTitles.best(
            query,
            all.map { (result, isTv) ->
                com.nuvio.tv.core.voice.VoiceTitles.Candidate(
                    title = if (isTv) result.name else result.title,
                    originalTitle = if (isTv) result.originalName else result.originalTitle,
                    votes = result.voteCount ?: 0
                )
            }
        )
        val (result, isTv) = if (index != null) {
            all[index]
        } else {
            // Not named so in this language: TMDB's first of each, the best known, if it's known at all.
            listOfNotNull(all.firstOrNull { !it.second }, all.firstOrNull { it.second })
                .maxByOrNull { it.first.voteCount ?: 0 }
                ?.takeIf { (it.first.voteCount ?: 0) >= SPOKEN_MIN_VOTES }
                ?: return@withContext null
        }
        result.toMatch(isMovie = !isTv, genres = genreNames(isTv, result.genreIds.orEmpty(), language))
    }

    private val imdbIds = ConcurrentHashMap<String, String>()

    private suspend fun imdbIdFor(tmdbId: Int, type: String): String? {
        val key = "$type:$tmdbId"
        imdbIds[key]?.let { return it }
        val imdb = withTimeoutOrNull(IMDB_LOOKUP_TIMEOUT_MS) {
            try {
                tmdbService.tmdbToImdb(tmdbId, type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }?.takeIf { it.startsWith("tt") }
        if (imdb != null) imdbIds[key] = imdb
        return imdb
    }

    /**
     * The library entry for [id] as its page makes it: the catalog's name and artwork (poster, logo,
     * backdrop), else [fallback] (TMDB's) when no catalog has it.
     */
    private suspend fun catalogInput(id: String, type: String, fallback: LibraryEntryInput): LibraryEntryInput {
        val meta = catalogMeta(id, type) ?: return fallback
        val year = FOUR_DIGITS.find(meta.releaseInfo ?: "")?.groupValues?.getOrNull(1)?.toIntOrNull()
        return LibraryEntryInput(
            itemId = id,
            itemType = type,
            title = meta.name.ifBlank { fallback.title },
            year = year ?: fallback.year,
            imdbId = id.takeIf { it.startsWith("tt") },
            tmdbId = fallback.tmdbId,
            poster = meta.poster ?: fallback.poster,
            posterShape = meta.posterShape,
            background = meta.background ?: fallback.background,
            logo = meta.logo,
            description = meta.description ?: fallback.description,
            releaseInfo = meta.releaseInfo ?: fallback.releaseInfo,
            imdbRating = meta.imdbRating ?: fallback.imdbRating,
            genres = meta.genres.ifEmpty { fallback.genres }
        )
    }

    private suspend fun catalogMeta(id: String, type: String): Meta? {
        if (!id.startsWith("tt")) return null
        return withTimeoutOrNull(CATALOG_LOOKUP_TIMEOUT_MS) {
            try {
                when (val result = metaRepository.getMetaFromAllAddons(type = type, id = id).first { it !is NetworkResult.Loading }) {
                    is NetworkResult.Success -> result.data
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    private val mergeMutex = Mutex()

    /**
     * The movies and series the guide saved under their "tmdb:" id become the titles' own entries
     * (their IMDb id, as their page saves them): one entry per title. When the title's own entry is
     * there too, the guide's copy just goes. Only the app's own library (a Trakt, Simkl or MDBList
     * library keeps its titles by their ids already).
     */
    suspend fun mergeGuideEntries() {
        if (!mergeMutex.tryLock()) return
        try {
            if (libraryRepository.sourceMode.first().providerId != null) return
            val items = libraryRepository.libraryItems.first()
            val legacy = items.filter { entry ->
                LEGACY_TITLE_ID.matches(entry.id) &&
                    (entry.type.equals("movie", ignoreCase = true) || entry.type.equals("series", ignoreCase = true))
            }
            for (entry in legacy) {
                val type = entry.type.lowercase(Locale.ROOT)
                val tmdbId = entry.id.substringAfter(':').toIntOrNull() ?: continue
                val imdb = imdbIdFor(tmdbId, type) ?: continue
                // (Toggling adds what isn't there and takes out what is: each is checked right before.)
                if (!libraryRepository.isInLibrary(imdb, type).first()) {
                    libraryRepository.toggleDefault(catalogInput(imdb, type, fallback = entry.toInput(imdb, type, tmdbId)))
                }
                if (libraryRepository.isInLibrary(imdb, type).first() &&
                    libraryRepository.isInLibrary(entry.id, entry.type).first()
                ) {
                    libraryRepository.toggleDefault(LibraryEntryInput(itemId = entry.id, itemType = entry.type, title = entry.name))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Tried again next time.
        } finally {
            mergeMutex.unlock()
        }
    }

    private fun LibraryEntry.toInput(id: String, type: String, tmdbId: Int) = LibraryEntryInput(
        itemId = id,
        itemType = type,
        title = name,
        year = FOUR_DIGITS.find(releaseInfo ?: "")?.groupValues?.getOrNull(1)?.toIntOrNull(),
        imdbId = id,
        tmdbId = tmdbId,
        poster = poster,
        posterShape = posterShape,
        background = background,
        logo = logo,
        description = description,
        releaseInfo = releaseInfo,
        imdbRating = imdbRating,
        genres = genres
    )

    /**
     * Adds the episode airing. A library synced with Trakt, Simkl or MDBList keeps whole series, so
     * the series goes in instead there.
     */
    suspend fun addEpisode(match: LiveProgramMatch): LiveLibraryResult {
        val episode = match.episode ?: return LiveLibraryResult.NOT_FOUND
        val syncedProvider = runCatching { libraryRepository.sourceMode.first().providerId }.getOrNull()
        if (syncedProvider != null) {
            val id = libraryId(match)
            return when (val result = add(catalogInput(id, match.itemType, fallback = match.toInput(id)))) {
                LiveLibraryResult.ADDED -> LiveLibraryResult.ADDED_SERIES_INSTEAD
                else -> result
            }
        }
        return add(match.toEpisodeInput(episode))
    }

    private suspend fun add(input: LibraryEntryInput): LiveLibraryResult = try {
        if (libraryRepository.isInLibrary(input.itemId, input.itemType).first()) {
            LiveLibraryResult.ALREADY_IN_LIBRARY
        } else {
            val result = libraryRepository.toggleDefault(input)
            if (result.requiresRemovalConfirmation) LiveLibraryResult.FAILED else LiveLibraryResult.ADDED
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LiveLibraryResult.FAILED
    }

    // ------------------------------------------------------------------ TMDB

    /**
     * RCTV (owner's rule): of the movies and series named [title] (of [year] when the title says it),
     * the one this program is, by what the guide says of it (LiveTitleClues): a movie or an episode,
     * a year it mentions, its description against each title's summary, a cast member it names.
     * Not the most popular of the name: "Dead Heat" with Kiefer Sutherland isn't the 1988 one.
     */
    private suspend fun bestTitle(program: EpgProgram, title: String, year: Int?, language: String): LiveProgramMatch? {
        // RCTV: the movies and the series of its name asked at once (not one after the other).
        val all = coroutineScope {
            val movies = async { candidates(title, year, isTv = false, language) }
            val series = async { candidates(title, year, isTv = true, language) }
            movies.await().map { it to false } + series.await().map { it to true }
        }
        if (all.isEmpty()) return null
        val chosen = if (all.size == 1) {
            all.single()
        } else {
            val clues = LiveTitleClues.of(
                program.title, program.subtitle, program.description, program.categoryWords(), program.startMs, program.endMs
            )
            fun scoreOf(result: TmdbDiscoverResult, isTv: Boolean, cast: List<String>?) = clues.score(
                isTv = isTv,
                year = (if (isTv) result.firstAirDate else result.releaseDate)?.take(4)?.toIntOrNull(),
                overview = result.overview,
                voteCount = result.voteCount,
                cast = cast
            )
            var scored = all.map { (result, isTv) -> Triple(result, isTv, scoreOf(result, isTv, null)) }
                .sortedByDescending { it.third }
            if (clues.names.isNotEmpty() && scored[0].third - scored[1].third < LiveTitleClues.CLEAR_LEAD) {
                val looked = coroutineScope {
                    scored.take(MAX_CAST_LOOKUPS).map { (result, isTv, _) ->
                        async { Triple(result, isTv, scoreOf(result, isTv, castOf(result.id, isTv))) }
                    }.awaitAll()
                }
                scored = (looked + scored.drop(MAX_CAST_LOOKUPS)).sortedByDescending { it.third }
            }
            scored.first().let { it.first to it.second }
        }
        val (result, isTv) = chosen
        return result.toMatch(isMovie = !isTv, genres = genreNames(isTv, result.genreIds.orEmpty(), language))
    }

    private val searchCache = ConcurrentHashMap<String, List<TmdbDiscoverResult>>()
    private val castCache = ConcurrentHashMap<String, List<String>>()

    /** The movies (or series) named exactly [title]; throws when TMDB can't be reached. */
    private suspend fun candidates(title: String, year: Int?, isTv: Boolean, language: String): List<TmdbDiscoverResult> {
        val key = "${if (isTv) "tv" else "movie"}|${normalize(title)}|$year|$language"
        searchCache[key]?.let { return it }
        val results = limiter.withPermit {
            val response = if (isTv) {
                tmdbApi.searchTv(apiKey, title, language, firstAirDateYear = year)
            } else {
                tmdbApi.searchMovies(apiKey, title, language, primaryReleaseYear = year)
            }
            if (!response.isSuccessful) throw java.io.IOException("TMDB search HTTP ${response.code()}")
            response.body()?.results.orEmpty()
        }
        val wanted = normalize(title)
        val exact = results.filter { result ->
            normalize(result.title ?: result.name ?: "") == wanted ||
                normalize(result.originalTitle ?: result.originalName ?: "") == wanted
        }.ifEmpty {
            // RCTV (owner: "The Expendables 4" is "Expend4bles" on TMDB): none named so, but TMDB
            // found it by another of its names: the first few results' other titles are checked.
            val names = setOf(wanted, wanted.removePrefix("the"))
            results.take(MAX_ALT_TITLE_LOOKUPS).filter { result ->
                otherTitlesOf(result.id, isTv).any { other -> normalize(other).let { it in names || it.removePrefix("the") in names } }
            }
        }
        searchCache[key] = exact
        return exact
    }

    private val otherTitlesCache = ConcurrentHashMap<String, List<String>>()

    /** RCTV: a title's other names on TMDB (working titles, other countries'); empty when it can't tell. */
    private suspend fun otherTitlesOf(tmdbId: Int, isTv: Boolean): List<String> {
        val key = "${if (isTv) "tv" else "movie"}:$tmdbId"
        otherTitlesCache[key]?.let { return it }
        val titles = runCatching {
            limiter.withPermit {
                val body = (if (isTv) tmdbApi.getTvAlternativeTitles(tmdbId, apiKey) else tmdbApi.getMovieAlternativeTitles(tmdbId, apiKey))
                    .body()
                (body?.movieTitles ?: body?.tvTitles).orEmpty().mapNotNull { it.title?.takeIf(String::isNotBlank) }
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return emptyList()
        otherTitlesCache[key] = titles
        return titles
    }

    /** A title's cast, as LiveTitleClues compares names; empty when TMDB can't tell. */
    private suspend fun castOf(tmdbId: Int, isTv: Boolean): List<String> {
        val key = "${if (isTv) "tv" else "movie"}:$tmdbId"
        castCache[key]?.let { return it }
        val cast = runCatching {
            limiter.withPermit {
                (if (isTv) tmdbApi.getTvCredits(tmdbId, apiKey) else tmdbApi.getMovieCredits(tmdbId, apiKey))
                    .body()?.cast.orEmpty()
            }.take(MAX_CAST_NAMES).mapNotNull { it.name?.let(LiveTitleClues::normalizeName) }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull() ?: return emptyList()
        castCache[key] = cast
        return cast
    }

    private suspend fun genreNames(isTv: Boolean, ids: List<Int>, language: String): List<String> {
        if (ids.isEmpty()) return emptyList()
        val key = "${if (isTv) "tv" else "movie"}:$language"
        val map = genreCache[key] ?: runCatching {
            val response = if (isTv) tmdbApi.getTvGenres(apiKey, language) else tmdbApi.getMovieGenres(apiKey, language)
            response.body()?.genres.orEmpty().associate { it.id to it.name }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull().orEmpty().also {
            if (it.isNotEmpty()) genreCache[key] = it
        }
        return ids.mapNotNull { map[it] }
    }

    private val genreCache = ConcurrentHashMap<String, Map<Int, String>>()

    /**
     * The episode a series' airing is: the guide's own numbers, else (a rerun) the episode that first
     * aired the day the guide says, else the one whose name is the guide's episode title (any season,
     * newest first; in English too), else one that first aired the day of the airing (a new episode).
     */
    private suspend fun findEpisode(tvId: Int, program: EpgProgram, language: String): LiveEpisode? {
        val shape = tvShape(tvId, language) ?: return null
        val seasons = shape.numberOfSeasons
        if (seasons <= 0) return null
        val newestFirst = (seasons downTo 1).toList()
        suspend fun numbered(season: Int, number: Int): LiveEpisode? =
            seasonEpisodes(tvId, season, language).firstOrNull { it.episodeNumber == number }?.toLiveEpisode(season)
        // The guide's own numbers: its episode-num (RCTV), else its text ("(S1, ep 8)", "S01E08").
        val numbers = if (program.seasonNumber > 0 && program.episodeNumber > 0) {
            program.seasonNumber to program.episodeNumber
        } else {
            episodeNumbersOf(program)
        }
        // RCTV: guides without an episode title often start the description with it ("The Space
        // Rock: Trouble follows Henry..."): looked up by that name the same way. RCTV (owner, The
        // Office): a guide's title can carry its numbers too ("S07 E27 Search Committee").
        val subtitle = (program.subtitle ?: episodeTitleOf(program.description))
            ?.let(::cleanTitle)?.let(::withoutEpisodeNumbers)?.takeIf { it.isNotBlank() }
        val wanted = subtitle?.let(::nameKeys)
        // RCTV (owner, The Office): the channel's numbers can be a streamer's, not TMDB's (its season
        // 7 counts 27 episodes, TMDB's 26): the numbered episode counts when its name agrees (or the
        // guide names none); else the name is looked up first and it's the last resort.
        var numberedFallback: LiveEpisode? = null
        if (numbers != null && numbers.first in 1..seasons) {
            val hit = seasonEpisodes(tvId, numbers.first, language).firstOrNull { it.episodeNumber == numbers.second }
            if (hit != null) {
                if (wanted == null || sameName(hit.name, wanted)) return hit.toLiveEpisode(numbers.first)
                numberedFallback = hit.toLiveEpisode(numbers.first)
            }
        }
        // RCTV: the day it first aired (the guide's "previously shown"): that day's episode, in the
        // season airing then (a rerun of any season, in one or two requests).
        if (program.originalAirDay > 0) {
            byAirDay(tvId, shape, program.originalAirDay.toLong(), language, recentSeasons = null)?.let { return it }
        }
        // By name: several seasons at a time, newest first, stopping at the first match. RCTV: in
        // English too (the guide's names are English) when the app's TMDB language is another.
        if (wanted != null) {
            val languages = if (language.startsWith("en")) listOf(language) else listOf(language, ENGLISH)
            for (batch in newestFirst.take(MAX_SEASONS).chunked(SEASONS_AT_ONCE)) {
                for (named in languages) {
                    val loaded = coroutineScope {
                        batch.map { season -> async { season to seasonEpisodes(tvId, season, named) } }.awaitAll()
                    }
                    for ((season, episodes) in loaded) {
                        val hits = episodes.filter { sameName(it.name, wanted) }
                        // RCTV (owner): a two-part episode TMDB also has whole ("Search Committee",
                        // "(1)", "(2)"): the one nearest the guide's number, else the first.
                        val guideNumber = numbers?.takeIf { it.first == season }?.second
                        val hit = (if (guideNumber != null) {
                            hits.minByOrNull { kotlin.math.abs((it.episodeNumber ?: 9_999) - guideNumber) }
                        } else {
                            hits.firstOrNull()
                        }) ?: continue
                        val number = hit.episodeNumber ?: continue
                        return if (named == language) hit.toLiveEpisode(season) else numbered(season, number) ?: hit.toLiveEpisode(season)
                    }
                }
            }
        }
        numberedFallback?.let { return it }
        // By date: a new episode first airs the day it's on (the last two seasons are enough).
        val airDay = Instant.ofEpochMilli(program.startMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        return byAirDay(tvId, shape, airDay, language, recentSeasons = newestFirst.take(2))
    }

    /** A series' number of seasons and the day each began (kept: asked once per series). */
    private class TvShape(val numberOfSeasons: Int, val seasonStarts: List<Pair<Int, Long?>>)
    private val shapeCache = ConcurrentHashMap<String, TvShape>()

    private suspend fun tvShape(tvId: Int, language: String): TvShape? {
        val key = "$tvId:$language"
        shapeCache[key]?.let { return it }
        val details = limiter.withPermit { tmdbApi.getTvDetails(tvId, apiKey, language).body() } ?: return null
        val shape = TvShape(
            numberOfSeasons = details.numberOfSeasons ?: 0,
            seasonStarts = details.seasons.orEmpty()
                .mapNotNull { season -> season.seasonNumber?.takeIf { it >= 1 }?.let { it to epochDayOrNull(season.airDate) } }
                .sortedBy { it.first }
        )
        if (shape.numberOfSeasons > 0) shapeCache[key] = shape
        return shape
    }

    /**
     * The episode that first aired on [day] (the day itself first, then the one before or after: the
     * guide's day and TMDB's can differ by a time zone): in [recentSeasons], or (null) the season
     * airing then and the one before it.
     */
    private suspend fun byAirDay(tvId: Int, shape: TvShape, day: Long, language: String, recentSeasons: List<Int>?): LiveEpisode? {
        val seasons = recentSeasons ?: shape.seasonStarts
            .filter { (_, start) -> start != null && start <= day + 1 }
            .map { it.first }
            .takeLast(2)
            .reversed()
        if (seasons.isEmpty()) return null
        val loaded = seasons.map { season -> season to seasonEpisodes(tvId, season, language) }
        for (gap in 0..1) {
            for ((season, episodes) in loaded) {
                episodes.firstOrNull { episode ->
                    val aired = epochDayOrNull(episode.airDate) ?: return@firstOrNull false
                    kotlin.math.abs(aired - day) == gap.toLong()
                }?.let { return it.toLiveEpisode(season) }
            }
        }
        return null
    }

    private suspend fun seasonEpisodes(tvId: Int, season: Int, language: String): List<TmdbEpisode> {
        val key = "$tvId:$season:$language"
        seasonCache[key]?.let { return it }
        val episodes = limiter.withPermit {
            runCatching { tmdbApi.getTvSeasonDetails(tvId, season, apiKey, language).body()?.episodes.orEmpty() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
        }
        if (episodes.isNotEmpty()) seasonCache[key] = episodes
        return episodes
    }

    private fun TmdbEpisode.toLiveEpisode(season: Int): LiveEpisode? {
        val number = episodeNumber ?: return null
        return LiveEpisode(
            season = season,
            episode = number,
            name = name?.takeIf { it.isNotBlank() },
            overview = overview?.takeIf { it.isNotBlank() },
            still = image(stillPath, "w780"),
            airDate = airDate
        )
    }

    private fun TmdbDiscoverResult.toMatch(isMovie: Boolean, genres: List<String>): LiveProgramMatch? {
        val name = (title ?: this.name ?: originalTitle ?: originalName)?.takeIf { it.isNotBlank() } ?: return null
        val date = if (isMovie) releaseDate else firstAirDate
        return LiveProgramMatch(
            isMovie = isMovie,
            tmdbId = id,
            name = name,
            year = date?.take(4)?.toIntOrNull(),
            poster = image(posterPath, "w500"),
            backdrop = image(backdropPath, "w1280"),
            overview = overview?.takeIf { it.isNotBlank() },
            rating = voteAverage?.toFloat()?.takeIf { it > 0f },
            genres = genres
        )
    }

    private fun LiveProgramMatch.toInput(id: String = itemId) = LibraryEntryInput(
        itemId = id,
        itemType = itemType,
        title = name,
        year = year,
        imdbId = id.takeIf { it.startsWith("tt") },
        tmdbId = tmdbId,
        poster = poster,
        posterShape = PosterShape.POSTER,
        background = backdrop,
        description = overview,
        releaseInfo = year?.toString(),
        imdbRating = rating,
        genres = genres
    )

    /**
     * An episode in the library: its own entry ("tmdb:<series>:<season>:<episode>", type "episode"),
     * with the series' poster; it opens the series on that episode.
     */
    private fun LiveProgramMatch.toEpisodeInput(episode: LiveEpisode) = LibraryEntryInput(
        itemId = "tmdb:$tmdbId:${episode.season}:${episode.episode}",
        itemType = EPISODE_TYPE,
        title = buildString {
            append(name).append(" · S").append(episode.season).append(" E").append(episode.episode)
            episode.name?.let { append(" · ").append(it) }
        },
        year = episode.airDate?.take(4)?.toIntOrNull() ?: year,
        tmdbId = tmdbId,
        poster = poster,
        posterShape = PosterShape.POSTER,
        background = episode.still ?: backdrop,
        description = episode.overview ?: overview,
        releaseInfo = episode.airDate?.take(4) ?: year?.toString(),
        imdbRating = rating,
        genres = genres
    )

    private fun image(path: String?, size: String): String? =
        path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/$size$it" }

    private fun EpgProgram.categoryWords(): List<String> =
        (categories + listOfNotNull(category)).map { it.lowercase(Locale.ROOT) }

    companion object {
        /** RCTV: titles of the same name whose cast is looked up when the guide names someone. */
        private const val MAX_CAST_LOOKUPS = 3
        /** RCTV: how many search results have their other names checked when none is named so. */
        private const val MAX_ALT_TITLE_LOOKUPS = 3
        private const val MAX_CAST_NAMES = 20

        /** The library type of an episode saved from the guide. */
        const val EPISODE_TYPE = "episode"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        /** After TMDB failed for a title, it isn't asked about it again for this long. */
        private const val FAILED_RETRY_MS = 60L * 1000
        private const val IMDB_LOOKUP_TIMEOUT_MS = 6_000L
        private const val CATALOG_LOOKUP_TIMEOUT_MS = 8_000L
        /** A movie or series the guide saved before it used the titles' own ids. */
        private val LEGACY_TITLE_ID = Regex("""^tmdb:\d+$""")
        /** A year in a release date ("2014-05-01"). */
        private val FOUR_DIGITS = Regex("(\\d{4})")
        /** Seasons looked through for an episode's name. */
        private const val MAX_SEASONS = 40
        /** RCTV: seasons asked for at once when looking an episode up by name (4 at a time go out). */
        private const val SEASONS_AT_ONCE = 8
        private const val ENGLISH = "en-US"
        /** RCTV: "(1)", "Part 1", "Pt. 1", "Part One": the same part of a two-part episode. */
        private val PART = Regex("""(?i)\(\s*(\d{1,2})\s*\)|\bpart\s+(\d{1,2}|one|two|three|four|i{1,3}|iv)\b|\bpt\.?\s*(\d{1,2})\b""")
        private val PART_WORDS = mapOf("one" to "1", "two" to "2", "three" to "3", "four" to "4", "i" to "1", "ii" to "2", "iii" to "3", "iv" to "4")

        private fun epochDayOrNull(date: String?): Long? =
            date?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)).toEpochDay() }.getOrNull() }

        /** RCTV: the ways an episode's name is written: as it is, and with its part, "&" and "The" told one way. */
        internal fun nameKeys(name: String): Set<String> {
            val parts = PART.replace(name) { found ->
                val number = found.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.lowercase(Locale.ROOT).orEmpty()
                " part" + (PART_WORDS[number] ?: number) + " "
            }
            val simpler = normalize(parts.replace("&", " and ")).removePrefix("the")
            return setOf(normalize(name), simpler).filter { it.isNotEmpty() }.toSet()
        }

        /** RCTV: an episode's [name] is the guide's ([wanted] its [nameKeys]): the same, or a long one starting the other. */
        internal fun sameName(name: String?, wanted: Set<String>): Boolean {
            val keys = nameKeys(name ?: return false)
            if (keys.any { it in wanted }) return true
            return keys.any { key ->
                wanted.any { want -> key.length >= 8 && want.length >= 8 && (key.startsWith(want) || want.startsWith(key)) }
            }
        }
        private val TRAILING_YEAR = Regex("""\s*\((\d{4})\)\s*$""")

        /** Guide titles that aren't a show's name (TMDB could have something by that name). */
        private val GENERIC_TITLES = setOf(
            "news", "localnews", "thenews", "movie", "themovie", "film", "paidprogramming", "paidprogram",
            "infomercial", "programming", "tba", "tobeannounced", "signoff", "offair", "weather",
            "sports", "noinformation", "noprogram", "nodata", "specialprogramming"
        )
        private val BRACKET_TAGS = Regex("""\s*\[\s*(new|live)\s*]""", RegexOption.IGNORE_CASE)

        /** RCTV: a season and episode written in a guide ("(S1, ep 8)", "S01E08", "Season 2, Episode 5"). */
        private val EPISODE_NUMBERS = listOf(
            Regex("""(?i)\bS(\d{1,2})\s*[,.]?\s*E(?:p(?:isode)?)?\.?\s*(\d{1,3})\b"""),
            Regex("""(?i)\bseason\s+(\d{1,2})\s*[,.]?\s*episode\s+(\d{1,3})\b""")
        )

        /** RCTV: words a description can start with that aren't an episode's name ("New: ..."). */
        private val NOT_EPISODE_NAMES = setOf(
            "new", "live", "premiere", "series premiere", "season premiere", "season finale",
            "series finale", "finale", "breaking", "replay", "encore", "special", "rerun", "repeat"
        )

        /** RCTV: the season and episode the guide gives for [program], if it gives them. */
        /** RCTV: an episode's name without the numbers a guide put in it ("S07 E27 Search Committee"). */
        internal fun withoutEpisodeNumbers(name: String): String {
            val bare = EPISODE_NUMBERS.fold(name) { text, pattern -> pattern.replace(text, " ") }
            return bare.replace(EMPTY_BRACKETS, " ")
                .trim { it.isWhitespace() || it in NUMBER_LEFTOVERS }
                .replace(SPACES, " ")
        }
        private const val NUMBER_LEFTOVERS = "-–—:·|,.()[]#"
        private val EMPTY_BRACKETS = Regex("""\(\s*\)|\[\s*]""")
        private val SPACES = Regex("""\s{2,}""")

        fun episodeNumbersOf(program: EpgProgram): Pair<Int, Int>? {
            for (text in listOfNotNull(program.subtitle, program.description, program.title)) {
                for (pattern in EPISODE_NUMBERS) {
                    val found = pattern.find(text) ?: continue
                    val season = found.groupValues[1].toIntOrNull() ?: continue
                    val episode = found.groupValues[2].toIntOrNull() ?: continue
                    if (season >= 1 && episode >= 1) return season to episode
                }
            }
            return null
        }

        /** RCTV: where a guide's title puts its episode after the series ("Series : Episode"). */
        private val TITLE_SEPARATORS = listOf(" : ", ": ", " - ", " – ", " — ")

        private fun splitTitle(title: String): Pair<String, String>? {
            val (index, separator) = TITLE_SEPARATORS
                .mapNotNull { separator -> title.indexOf(separator).takeIf { it >= 0 }?.let { it to separator } }
                .minByOrNull { it.first } ?: return null
            val series = title.substring(0, index).trim()
            val episode = title.substring(index + separator.length).trim()
            if (series.length < 2 || episode.isEmpty() || normalize(series) in GENERIC_TITLES) return null
            return series to episode
        }

        /** "Naked and Afraid : Enter the Queen" -> "Naked and Afraid"; null without such a separator. */
        fun seriesPartOf(title: String): String? = splitTitle(title)?.first

        /** "Naked and Afraid : Enter the Queen" -> "Enter the Queen"; null without such a separator. */
        fun episodePartOf(title: String): String? = splitTitle(title)?.second

        /** RCTV: "The Space Rock: Trouble follows Henry..." -> "The Space Rock"; null when it doesn't start so. */
        fun episodeTitleOf(description: String?): String? {
            val text = description?.trim() ?: return null
            val colon = text.indexOf(": ")
            if (colon !in 2..80) return null
            val name = text.substring(0, colon).trim()
            if (name.lowercase(Locale.ROOT) in NOT_EPISODE_NAMES || name.none { it.isLetter() }) return null
            return name
        }

        /** A guide title without its badges and leading symbols ("🏈 Show [NEW]" -> "Show"). */
        fun cleanTitle(raw: String): String {
            val withoutTags = raw.replace(BRACKET_TAGS, "").trim()
            var index = 0
            while (index < withoutTags.length) {
                val codePoint = withoutTags.codePointAt(index)
                if (Character.isLetterOrDigit(codePoint) || codePoint == '['.code || codePoint == '('.code ||
                    codePoint == '"'.code || codePoint == '¡'.code || codePoint == '¿'.code
                ) {
                    break
                }
                index += Character.charCount(codePoint)
            }
            return withoutTags.substring(index).trim().ifBlank { raw.trim() }
        }

        /** RCTV (MEM-07): without regular expressions (it runs for the guide's programs; see [FastText]). */
        /** RCTV (voice): TMDB's results looked at for a title said out loud, and how known a guess must be. */
        private const val SPOKEN_RESULTS = 10
        private const val SPOKEN_MIN_VOTES = 50
        private fun normalize(value: String): String = FastText.asciiCompact(value)

        /**
         * "tmdb:1399:2:5" (an episode saved from the guide) -> the series "tmdb:1399", season 2,
         * episode 5; null for any other id.
         */
        fun parseEpisodeId(itemId: String): Triple<String, Int, Int>? {
            val match = Regex("""^(tmdb:\d+):(\d+):(\d+)$""").find(itemId) ?: return null
            val (series, season, episode) = match.destructured
            return Triple(series, season.toInt(), episode.toInt())
        }
    }
}
