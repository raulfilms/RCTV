package com.nuvio.tv.data.imdb

import com.nuvio.tv.data.local.SecretPreferences
import android.content.Context
import android.util.Log
import android.widget.Toast
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.TitleKind
import com.nuvio.tv.domain.model.WatchProgress
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.imdb.ImdbException
import com.nuvio.tv.data.remote.imdb.ImdbGraphqlClient
import com.nuvio.tv.data.remote.imdb.ImdbTitle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ImdbSync"

/** The IMDb account linked to the profile, and how its last sync went. */
data class ImdbAccount(
    /** What the user typed (their id or profile link). */
    val input: String = "",
    /** "ur12345678"; null when no account is linked. */
    val userId: String? = null,
    val nickname: String? = null,
    val lastSyncMs: Long = 0L,
    /** Why the last sync missed something (the watchlist is private...); null when it all came in. */
    val error: ImdbException.Reason? = null,
    val watchlistCount: Int = 0,
    val ratedCount: Int = 0,
    /** Series rated on IMDb (the Library's "IMDb TV Rated"). */
    val ratedSeriesCount: Int = 0,
    val isSyncing: Boolean = false,
    /** Signed in to IMDb on this profile: what's watched in the app is marked watched on IMDb. */
    val isSignedIn: Boolean = false,
    /** The IMDb sign-in stopped working (signed out on IMDb, or it expired): sign in again. */
    val signInExpired: Boolean = false
) {
    val isConnected: Boolean get() = userId != null
}

/**
 * An IMDb title as the app shows it: its movie or series on TMDB (the app's one catalog), with
 * TMDB's name and artwork. Its page, cast and everything else come from TMDB too.
 */
data class TmdbLink(
    val isSeries: Boolean,
    val tmdbId: Int,
    val name: String?,
    val posterPath: String?,
    val backdropPath: String?,
    val year: Int?,
    /** The TMDB language the name was asked in. */
    val language: String
) {
    /** The app's id for it ("tmdb:603"). */
    val contentId: String get() = "tmdb:$tmdbId"
}

/** A title of an IMDb list, and its TMDB title. */
data class ImdbLinkedTitle(val imdb: ImdbTitle, val tmdb: TmdbLink)

/**
 * The user's IMDb watchlist and ratings, kept on the device for each profile and asked again
 * every half hour or so. Each profile links its own IMDb account (or none): another profile never
 * sees this one's watchlist, ratings or sign-in.
 * - every IMDb title is linked to its TMDB title, which is what the app shows (one catalog);
 * - every movie they rated on IMDb shows as watched (by its TMDB id, and its IMDb id for titles
 *   still under it); rated series aren't watched, they're the Library's "IMDb TV Rated";
 * - the watchlist is the Library's "IMDb List", apart from the app's own library;
 * - signed in to IMDb (in the app, on the profile), a movie watched to the end in the app is
 *   marked watched on IMDb. Nothing else is ever written to IMDb.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class ImdbSyncService @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val client: ImdbGraphqlClient,
    private val tmdbApi: TmdbApi,
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager,
    private val tmdbSettingsDataStore: com.nuvio.tv.data.local.TmdbSettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val mappingMutex = Mutex()
    private val markMutex = Mutex()
    /** When each movie was last tried on IMDb ("profile|tt…"): a movie playing to its end saves often. */
    private val markAttempts = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val syncing = MutableStateFlow(false)

    /** IMDb id → its TMDB title (shared by every profile: a title's ids don't change). */
    private val tmdbLinkPrefs = appContext.getSharedPreferences("imdb_tmdb_links", Context.MODE_PRIVATE)
    private val tmdbLinks = MutableStateFlow(readTmdbLinks())

    private fun store(profileId: Int) = factory.get(profileId, FEATURE)

    /** RCTV (SEC-03): the IMDb session's cookies, kept sealed. */
    private val secrets = SecretPreferences(FEATURE, listOf(cookiesKey))

    private class Stored(
        val input: String = "",
        val userId: String? = null,
        val nickname: String? = null,
        val lastSyncMs: Long = 0L,
        val error: ImdbException.Reason? = null,
        val watchlist: List<ImdbTitle> = emptyList(),
        val ratedMovieIds: Set<String> = emptySet(),
        val ratedCount: Int = 0,
        val ratedSeries: List<ImdbTitle> = emptyList(),
        /** The IMDb sign-in's cookies (only this profile's). */
        val cookies: String? = null,
        val signInExpired: Boolean = false,
        /** Movies the app marked watched on IMDb already. */
        val markedWatched: Set<String> = emptySet(),
        /** Movies watched in the app that IMDb hasn't got yet. */
        val pendingWatched: Set<String> = emptySet()
    )

    private val stored: StateFlow<Stored> = profileManager.activeProfileId
        // Switching profiles starts from nothing, so the last profile's lists never show for this one.
        .flatMapLatest { profileId -> store(profileId).data.map { secrets.sealInBackground(profileId, it) { store(profileId) }; readStored(it) }.onStart { emit(Stored()) } }
        .stateIn(scope, SharingStarted.Eagerly, Stored())

    val account: StateFlow<ImdbAccount> = combine(stored, syncing) { data, isSyncing -> accountOf(data, isSyncing) }
        .stateIn(scope, SharingStarted.Eagerly, ImdbAccount())

    private fun accountOf(data: Stored, isSyncing: Boolean) = ImdbAccount(
        input = data.input,
        userId = data.userId,
        nickname = data.nickname,
        lastSyncMs = data.lastSyncMs,
        error = data.error,
        watchlistCount = data.watchlist.size,
        ratedCount = data.ratedCount,
        ratedSeriesCount = data.ratedSeries.size,
        isSyncing = isSyncing,
        isSignedIn = data.userId != null && ImdbGraphqlClient.isSignedIn(data.cookies),
        signInExpired = data.signInExpired
    )

    /** The IMDb watchlist, in its own order (empty with no account linked). */
    val watchlist: StateFlow<List<ImdbTitle>> = stored.map { it.watchlist }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The series rated on IMDb, newest rating first (empty with no account linked). */
    val ratedSeries: StateFlow<List<ImdbTitle>> = stored.map { it.ratedSeries }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The movies rated on IMDb: their IMDb ids ("tt…") and TMDB ids ("tmdb:…"). */
    val watchedMovieKeys: StateFlow<Set<String>> = combine(stored, tmdbLinks) { data, links ->
        if (data.ratedMovieIds.isEmpty()) {
            emptySet()
        } else {
            buildSet {
                data.ratedMovieIds.forEach { imdbId ->
                    add(imdbId)
                    links[imdbId]?.takeIf { !it.isSeries }?.let { add(it.contentId) }
                }
            }
        }
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** The IMDb watchlist as TMDB titles (one that TMDB doesn't have isn't shown). */
    val watchlistLinked: StateFlow<List<ImdbLinkedTitle>> = combine(watchlist, tmdbLinks) { titles, links -> linked(titles, links) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The series rated on IMDb as TMDB series. */
    val ratedSeriesLinked: StateFlow<List<ImdbLinkedTitle>> = combine(ratedSeries, tmdbLinks) { titles, links -> linked(titles, links) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private fun linked(titles: List<ImdbTitle>, links: Map<String, TmdbLink>): List<ImdbLinkedTitle> =
        titles.mapNotNull { title -> links[title.id]?.let { ImdbLinkedTitle(title, it) } }
            .distinctBy { it.tmdb.isSeries to it.tmdb.tmdbId }

    init {
        // Each profile has its own IMDb account (or none): switching profiles brings its own lists up to date.
        scope.launch {
            profileManager.activeProfileId.collect { syncIfStale() }
        }
    }

    /** [watchedMovieKeys], asking IMDb again first when the last sync is old. */
    fun observeWatchedMovieKeys(): Flow<Set<String>> = watchedMovieKeys.onStart { syncIfStale() }

    /** Asks IMDb again (in the background) when it was last asked a while ago. */
    fun syncIfStale() {
        scope.launch {
            runCatching { sync(force = false) }
            // Movies watched here that IMDb hasn't got yet (before signing in, or IMDb was down).
            runCatching { markPending(profileManager.activeProfileId.value) }
            // Titles kept from before (or named in another language) get their TMDB titles too.
            runCatching { linkStoredTitles() }
        }
    }

    private suspend fun linkStoredTitles() {
        val data = readStored(store(profileManager.activeProfileId.value).data.first())
        if (data.userId == null) return
        val titles = buildList {
            data.ratedMovieIds.forEach { add(it to false) }
            data.ratedSeries.forEach { add(it.id to true) }
            data.watchlist.forEach { add(it.id to it.isSeries) }
        }
        if (titles.isNotEmpty()) mappingMutex.withLock { linkToTmdb(titles) }
    }

    /**
     * Links the account the user typed ("ur12345678", "p.abc…", or their profile link) and reads
     * its watchlist and ratings. Fails with [ImdbException] when it isn't an IMDb account.
     */
    suspend fun connect(input: String): Result<ImdbAccount> {
        val profile = try {
            client.profileFor(input)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val profileId = profileManager.activeProfileId.value
        store(profileId).edit { prefs ->
            if (prefs[userIdKey] != profile.userId) {
                prefs.remove(watchlistKey)
                prefs.remove(ratedKey)
                prefs.remove(ratedCountKey)
                prefs.remove(ratedSeriesKey)
                prefs.remove(nicknameKey)
                prefs.remove(markedKey)
                prefs.remove(pendingKey)
                // A sign-in belongs to the account it was made for.
                prefs.remove(cookiesKey)
                prefs.remove(signInExpiredKey)
            }
            prefs[inputKey] = input.trim()
            prefs[userIdKey] = profile.userId
            profile.nickname?.let { prefs[nicknameKey] = it }
            prefs.remove(lastSyncKey)
            prefs.remove(errorKey)
        }
        val synced = sync(force = true)
        return synced.map { accountOf(readStored(store(profileId).data.first()), isSyncing = false) }
    }

    /**
     * Signed in to IMDb (in the app's IMDb page): keeps the sign-in for this profile only, and
     * links its account ([profileKey]: the "ur…" or "p.…" id its profile page showed; null: the
     * account already linked).
     */
    suspend fun connectSignedIn(cookies: String, profileKey: String?): Result<ImdbAccount> {
        val profileId = profileManager.activeProfileId.value
        val linkedId = readStored(store(profileId).data.first()).userId
        val userId = if (profileKey != null) {
            val profile = try {
                client.profileFor(profileKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Result.failure(e)
            }
            if (profile.userId != linkedId) {
                connect(profile.userId).onFailure { return Result.failure(it) }
            }
            profile.userId
        } else {
            linkedId ?: return Result.failure(ImdbException(ImdbException.Reason.NOT_FOUND, "No IMDb account found for the sign-in"))
        }
        store(profileId).edit { prefs ->
            if (prefs[userIdKey] != userId) return@edit
            prefs[cookiesKey] = secrets.seal(cookiesKey, cookies)
            prefs.remove(signInExpiredKey)
        }
        signInHintShown.remove(profileId)
        val synced = sync(force = true)
        // The movies watched here before signing in go to IMDb now.
        scope.launch { runCatching { markPending(profileId) } }
        return synced.map { accountOf(readStored(store(profileId).data.first()), isSyncing = false) }
    }

    /** Forgets the IMDb sign-in (the account stays linked: its lists still come in). */
    suspend fun signOut() {
        store(profileManager.activeProfileId.value).edit { prefs ->
            prefs.remove(cookiesKey)
            prefs.remove(signInExpiredKey)
        }
    }

    /**
     * A movie was watched to the end in the app (or marked watched there): on [profileId]'s IMDb
     * account, if it's signed in, it's marked watched too (unless IMDb has it rated, or the app
     * marked it already). Episodes aren't (IMDb marks titles, not episodes).
     */
    fun onWatchedInApp(profileId: Int, progress: WatchProgress) {
        if (progress.season != null || progress.episode != null) return
        if (!progress.contentType.equals("movie", ignoreCase = true)) return
        scope.launch {
            markMutex.withLock {
                val data = readStored(store(profileId).data.first())
                // No IMDb account on this profile: nothing to mark.
                if (data.userId == null) return@withLock
                val imdbId = imdbIdOf(progress)
                if (imdbId == null) {
                    Log.w(TAG, "No IMDb id for ${progress.contentId}")
                    return@withLock
                }
                if (imdbId in data.ratedMovieIds || imdbId in data.markedWatched) return@withLock
                val cookies = data.cookies
                if (data.signInExpired || !ImdbGraphqlClient.isSignedIn(cookies)) {
                    // Not signed in (or the sign-in expired): kept for when it is, and said how.
                    addPending(profileId, imdbId)
                    if (signInHintShown.add(profileId)) {
                        toast(
                            appContext.getString(
                                if (data.signInExpired) R.string.imdb_error_signed_out else R.string.imdb_mark_needs_sign_in
                            )
                        )
                    }
                    return@withLock
                }
                val attemptKey = "$profileId|$imdbId"
                val now = System.currentTimeMillis()
                if (now - (markAttempts[attemptKey] ?: 0L) < MARK_RETRY_MS) return@withLock
                markAttempts[attemptKey] = now
                when (markOnImdb(profileId, imdbId, cookies.orEmpty())) {
                    MarkResult.MARKED ->
                        toast(appContext.getString(R.string.imdb_marked_watched_toast, progress.name.ifBlank { imdbId }))
                    MarkResult.SIGNED_OUT -> {
                        addPending(profileId, imdbId)
                        toast(appContext.getString(R.string.imdb_error_signed_out))
                    }
                    MarkResult.FAILED -> {
                        // IMDb or the network didn't answer: tried again on the next sync.
                        addPending(profileId, imdbId)
                        toast(appContext.getString(R.string.imdb_mark_failed, progress.name.ifBlank { imdbId }))
                    }
                }
            }
        }
    }

    private enum class MarkResult { MARKED, SIGNED_OUT, FAILED }

    /** The profiles told this run that marking on IMDb needs signing in (said once). */
    private val signInHintShown = java.util.Collections.synchronizedSet(HashSet<Int>())

    /** Marks [imdbId] watched on IMDb; kept as marked (and off the pending ones) when IMDb takes it. */
    private suspend fun markOnImdb(profileId: Int, imdbId: String, cookies: String): MarkResult {
        val marked = try {
            client.markWatched(imdbId, cookies)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ImdbException) {
            Log.w(TAG, "Couldn't mark $imdbId watched on IMDb: ${e.reason} ${e.message}")
            if (e.reason == ImdbException.Reason.SIGNED_OUT || e.reason == ImdbException.Reason.PRIVATE) {
                store(profileId).edit { it[signInExpiredKey] = System.currentTimeMillis() }
                return MarkResult.SIGNED_OUT
            }
            return MarkResult.FAILED
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't mark $imdbId watched on IMDb: ${e.message}")
            return MarkResult.FAILED
        }
        if (!marked) {
            Log.w(TAG, "IMDb didn't mark $imdbId watched")
            return MarkResult.FAILED
        }
        store(profileId).edit { prefs ->
            prefs[markedKey] = JSONArray((readIds(prefs[markedKey]) + imdbId).toList()).toString()
            prefs[pendingKey] = JSONArray((readIds(prefs[pendingKey]) - imdbId).toList()).toString()
        }
        return MarkResult.MARKED
    }

    /** RCTV redesign: how taking a title off the IMDb watchlist went. */
    enum class RemoveResult { REMOVED, SIGNED_OUT, FAILED }

    /**
     * RCTV redesign (owner: the movie page's "✓ IMDb", "la quita del IMDb list"): takes the title
     * (any of its [ids]: its IMDb id, or the app's id of its TMDB title) off the profile's IMDb
     * watchlist. Only signed in (as marking watched); once IMDb takes it, the list here drops it at
     * once (the page shows "+ Library" again). Nothing changes here when IMDb doesn't take it.
     */
    suspend fun removeFromWatchlist(ids: Collection<String?>, type: String?): RemoveResult {
        val profileId = profileManager.activeProfileId.value
        val data = readStored(store(profileId).data.first())
        if (data.userId == null || data.signInExpired || !ImdbGraphqlClient.isSignedIn(data.cookies)) return RemoveResult.SIGNED_OUT
        val known = ids.filterNotNull().filter { it.isNotBlank() }
        val imdbId = known.firstOrNull { it.startsWith("tt") }
            // A TMDB number is a movie and a series: the one of this title's kind.
            ?: watchlistLinked.value.firstOrNull {
                val kind = if (it.tmdb.isSeries) TitleKind.SERIES else TitleKind.MOVIE
                it.tmdb.contentId in known && (TitleKind.of(type) ?: kind) == kind
            }?.imdb?.id
            ?: return RemoveResult.FAILED
        val removed = try {
            client.removeFromWatchlist(imdbId, data.cookies.orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ImdbException) {
            Log.w(TAG, "Couldn't take $imdbId off the IMDb watchlist: ${e.reason} ${e.message}")
            if (e.reason == ImdbException.Reason.SIGNED_OUT || e.reason == ImdbException.Reason.PRIVATE) {
                store(profileId).edit { it[signInExpiredKey] = System.currentTimeMillis() }
                return RemoveResult.SIGNED_OUT
            }
            return RemoveResult.FAILED
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't take $imdbId off the IMDb watchlist: ${e.message}")
            return RemoveResult.FAILED
        }
        if (!removed) return RemoveResult.FAILED
        store(profileId).edit { prefs ->
            val kept = readTitles(prefs[watchlistKey]).filterNot { it.id == imdbId }
            prefs[watchlistKey] = JSONArray().apply { kept.forEach { put(titleJson(it)) } }.toString()
        }
        return RemoveResult.REMOVED
    }

    private suspend fun addPending(profileId: Int, imdbId: String) {
        store(profileId).edit { prefs ->
            val pending = readIds(prefs[pendingKey]) + imdbId
            prefs[pendingKey] = JSONArray(pending.toList().takeLast(MAX_PENDING)).toString()
        }
    }

    /**
     * The movies watched in the app that IMDb hasn't got yet (marked before signing in, or while
     * IMDb didn't answer): marked now, when the profile is signed in.
     */
    private suspend fun markPending(profileId: Int) = markMutex.withLock {
        val data = readStored(store(profileId).data.first())
        if (data.userId == null || data.signInExpired || !ImdbGraphqlClient.isSignedIn(data.cookies)) return@withLock
        val pending = data.pendingWatched - data.markedWatched - data.ratedMovieIds
        if (pending.isEmpty()) {
            if (data.pendingWatched.isNotEmpty()) store(profileId).edit { it.remove(pendingKey) }
            return@withLock
        }
        var marked = 0
        for (imdbId in pending.take(MAX_PENDING_PER_RUN)) {
            when (markOnImdb(profileId, imdbId, data.cookies.orEmpty())) {
                MarkResult.MARKED -> marked++
                MarkResult.SIGNED_OUT -> break
                MarkResult.FAILED -> Unit
            }
        }
        if (marked > 0) {
            toast(appContext.resources.getQuantityString(R.plurals.imdb_marked_pending_toast, marked, marked))
        }
    }

    /** The movie's IMDb id: its own id, or the IMDb id of its TMDB id. */
    private suspend fun imdbIdOf(progress: WatchProgress): String? {
        listOf(progress.contentId, progress.videoId).forEach { id ->
            IMDB_ID.find(id)?.takeIf { it.range.first == 0 }?.let { return it.value }
        }
        val tmdbId = progress.contentId.takeIf { it.startsWith("tmdb:") }
            ?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()
            ?: return null
        tmdbLinks.value.entries.firstOrNull { !it.value.isSeries && it.value.tmdbId == tmdbId }?.let { return it.key }
        return try {
            tmdbApi.getMovieExternalIds(tmdbId, BuildConfig.TMDB_API_KEY).body()?.imdbId?.takeIf { IMDB_ID.matches(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun toast(text: String) = withContext(Dispatchers.Main) {
        com.nuvio.tv.core.diagnostics.RctvToast.makeText(appContext, text, Toast.LENGTH_LONG).show()
    }

    /** Unlinks the account: its watchlist and ratings leave the app. */
    suspend fun disconnect() {
        store(profileManager.activeProfileId.value).edit { it.clear() }
    }

    /** Reads the watchlist and the ratings again (only when they're old, unless [force]). */
    suspend fun sync(force: Boolean): Result<Unit> = syncMutex.withLock {
        val profileId = profileManager.activeProfileId.value
        val current = readStored(store(profileId).data.first())
        val userId = current.userId ?: return Result.success(Unit)
        val now = System.currentTimeMillis()
        if (!force && current.lastSyncMs > 0 && now - current.lastSyncMs < STALE_MS) return Result.success(Unit)
        syncing.value = true
        try {
            val ratings = attempt { client.ratedTitles(userId) }
            // Signed in, the watchlist comes in even when it's private on IMDb.
            val signedInCookies = current.cookies?.takeIf { !current.signInExpired && ImdbGraphqlClient.isSignedIn(it) }
            var signInFailed = false
            var watchlist = attempt { client.watchlist(userId, signedInCookies) }
            if (signedInCookies != null && (watchlist.exceptionOrNull() as? ImdbException)?.reason == ImdbException.Reason.SIGNED_OUT) {
                signInFailed = true
                watchlist = attempt { client.watchlist(userId) }
            }
            val ratedSeries = ratings.getOrNull()?.filter { it.isSeries && !it.isEpisode }?.sortedByDescending { it.addedAtMs }
            val ratedMovies = ratings.getOrNull()?.filter(::countsAsWatchedMovie)?.map { it.id }?.toSet()
            val error = listOf(watchlist.exceptionOrNull(), ratings.exceptionOrNull())
                .firstNotNullOfOrNull { (it as? ImdbException)?.reason ?: it?.let { ImdbException.Reason.FAILED } }
            // Saved to the profile it was read for (even if another profile is on by now), and only
            // while that profile still has this account.
            store(profileId).edit { prefs ->
                if (prefs[userIdKey] != userId) return@edit
                ratings.getOrNull()?.let { rated ->
                    prefs[ratedKey] = JSONArray(ratedMovies.orEmpty().toList()).toString()
                    prefs[ratedCountKey] = rated.size.toLong()
                    prefs[ratedSeriesKey] = JSONArray().apply { ratedSeries.orEmpty().forEach { put(titleJson(it)) } }.toString()
                }
                if (signInFailed) prefs[signInExpiredKey] = now
                watchlist.getOrNull()?.let { (titles, owner) ->
                    prefs[watchlistKey] = JSONArray().apply { titles.forEach { put(titleJson(it)) } }.toString()
                    if (prefs[nicknameKey].isNullOrBlank() && owner != null) prefs[nicknameKey] = owner
                }
                prefs[lastSyncKey] = now
                if (error != null) prefs[errorKey] = error.name else prefs.remove(errorKey)
            }
            // Their TMDB titles meanwhile (a first sync can have hundreds to look up).
            val toLink = buildList {
                ratedMovies?.forEach { add(it to false) }
                ratedSeries?.forEach { add(it.id to true) }
                watchlist.getOrNull()?.first?.forEach { add(it.id to it.isSeries) }
            }
            if (toLink.isNotEmpty()) scope.launch { mappingMutex.withLock { linkToTmdb(toLink) } }
            if (ratings.isFailure && watchlist.isFailure) {
                Result.failure(watchlist.exceptionOrNull() ?: ImdbException(ImdbException.Reason.FAILED, "IMDb sync failed"))
            } else {
                Result.success(Unit)
            }
        } finally {
            syncing.value = false
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "IMDb sync step failed: ${e.message}")
        Result.failure(e)
    }

    /** Rated movies (and TV movies, shorts, specials): not series, episodes or games. */
    private fun countsAsWatchedMovie(title: ImdbTitle): Boolean =
        !title.isSeries && !title.isEpisode && title.titleType !in NOT_MOVIES

    /**
     * Finds the TMDB title of each IMDb title ([imdbId] to whether IMDb calls it a series) not
     * linked yet, or linked in another language: kept for good; "TMDB has none" for two weeks.
     */
    private suspend fun linkToTmdb(titles: List<Pair<String, Boolean>>) {
        val now = System.currentTimeMillis()
        val language = runCatching { tmdbSettingsDataStore.settings.value.language }.getOrNull()?.ifBlank { null } ?: "en"
        val links = tmdbLinks.value
        val pending = titles.distinctBy { it.first }.filter { (imdbId, _) ->
            val link = links[imdbId]
            if (link != null) return@filter link.language != language
            val none = tmdbLinkPrefs.getString(imdbId, null)?.takeIf { it.startsWith(NONE_PREFIX) } ?: return@filter true
            now - (none.removePrefix(NONE_PREFIX).toLongOrNull() ?: 0L) > NONE_RETRY_MS
        }
        if (pending.isEmpty()) return
        val limiter = Semaphore(TMDB_LOOKUPS_AT_ONCE)
        pending.chunked(TMDB_BATCH).forEach { batch ->
            val found = coroutineScope {
                batch.map { (imdbId, isSeries) ->
                    async { limiter.withPermit { imdbId to tmdbLinkOf(imdbId, isSeries, language) } }
                }.awaitAll()
            }
            val editor = tmdbLinkPrefs.edit()
            found.forEach { (imdbId, lookup) ->
                when (lookup) {
                    is TmdbLookup.Found -> editor.putString(imdbId, linkJson(lookup.link).toString())
                    TmdbLookup.None -> editor.putString(imdbId, "$NONE_PREFIX$now")
                    // TMDB couldn't be asked: asked again next sync.
                    TmdbLookup.Failed -> Unit
                }
            }
            editor.apply()
            tmdbLinks.update { current ->
                current + found.mapNotNull { (imdbId, lookup) -> (lookup as? TmdbLookup.Found)?.let { imdbId to it.link } }
            }
        }
    }

    private sealed interface TmdbLookup {
        data class Found(val link: TmdbLink) : TmdbLookup
        data object None : TmdbLookup
        data object Failed : TmdbLookup
    }

    /**
     * The TMDB title of an IMDb title: its movie, or its series ([isSeries]), else whichever TMDB
     * has. [TmdbLookup.None]: TMDB has none; [TmdbLookup.Failed]: TMDB couldn't be asked.
     */
    private suspend fun tmdbLinkOf(imdbId: String, isSeries: Boolean, language: String): TmdbLookup = try {
        val response = tmdbApi.findByExternalId(
            externalId = imdbId,
            apiKey = BuildConfig.TMDB_API_KEY,
            externalSource = "imdb_id",
            language = language
        )
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            TmdbLookup.Failed
        } else {
            val movie = body.movieResults?.firstOrNull()
            val series = body.tvResults?.firstOrNull()
            val (result, asSeries) = when {
                isSeries && series != null -> series to true
                !isSeries && movie != null -> movie to false
                movie != null -> movie to false
                series != null -> series to true
                else -> null to false
            }
            if (result == null) {
                TmdbLookup.None
            } else {
                TmdbLookup.Found(
                    TmdbLink(
                        isSeries = asSeries,
                        tmdbId = result.id,
                        name = (if (asSeries) result.name else result.title)?.takeIf { it.isNotBlank() } ?: result.title ?: result.name,
                        posterPath = result.posterPath?.takeIf { it.isNotBlank() },
                        backdropPath = result.backdropPath?.takeIf { it.isNotBlank() },
                        year = (if (asSeries) result.firstAirDate else result.releaseDate)?.take(4)?.toIntOrNull(),
                        language = language
                    )
                )
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        TmdbLookup.Failed
    }

    private fun readTmdbLinks(): Map<String, TmdbLink> =
        tmdbLinkPrefs.all.mapNotNull { (imdbId, value) ->
            val json = (value as? String)?.takeIf { it.startsWith("{") } ?: return@mapNotNull null
            val obj = runCatching { JSONObject(json) }.getOrNull() ?: return@mapNotNull null
            val tmdbId = obj.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            imdbId to TmdbLink(
                isSeries = obj.optBoolean("s"),
                tmdbId = tmdbId,
                name = obj.optString("n").takeIf { it.isNotBlank() },
                posterPath = obj.optString("p").takeIf { it.startsWith("/") },
                backdropPath = obj.optString("b").takeIf { it.startsWith("/") },
                year = obj.optInt("y").takeIf { it > 0 },
                language = obj.optString("l").ifBlank { "en" }
            )
        }.toMap()

    private fun linkJson(link: TmdbLink): JSONObject = JSONObject()
        .put("s", link.isSeries)
        .put("id", link.tmdbId)
        .putOpt("n", link.name)
        .putOpt("p", link.posterPath)
        .putOpt("b", link.backdropPath)
        .putOpt("y", link.year)
        .put("l", link.language)

    private fun readStored(prefs: Preferences): Stored {
        val userId = prefs[userIdKey]?.takeIf { it.isNotBlank() } ?: return Stored(input = prefs[inputKey].orEmpty())
        return Stored(
            input = prefs[inputKey].orEmpty(),
            userId = userId,
            nickname = prefs[nicknameKey]?.takeIf { it.isNotBlank() },
            lastSyncMs = prefs[lastSyncKey] ?: 0L,
            error = prefs[errorKey]?.let { name -> ImdbException.Reason.entries.firstOrNull { it.name == name } },
            watchlist = readTitles(prefs[watchlistKey]),
            ratedMovieIds = readIds(prefs[ratedKey]),
            ratedCount = (prefs[ratedCountKey] ?: 0L).toInt(),
            ratedSeries = readTitles(prefs[ratedSeriesKey]),
            cookies = secrets.read(prefs, cookiesKey)?.takeIf { it.isNotBlank() },
            signInExpired = (prefs[signInExpiredKey] ?: 0L) > 0L,
            markedWatched = readIds(prefs[markedKey]),
            pendingWatched = readIds(prefs[pendingKey])
        )
    }

    private fun readIds(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptySet()
        return (0 until array.length()).mapNotNull { array.optString(it).takeIf { id -> id.startsWith("tt") } }.toSet()
    }

    private fun readTitles(json: String?): List<ImdbTitle> {
        if (json.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val id = obj.optString("id").takeIf { it.startsWith("tt") } ?: return@mapNotNull null
            val genres = obj.optJSONArray("genres")
            ImdbTitle(
                id = id,
                name = obj.optString("name").ifBlank { id },
                titleType = obj.optString("type"),
                isSeries = obj.optBoolean("series"),
                isEpisode = obj.optBoolean("episode"),
                year = obj.optInt("year").takeIf { it > 0 },
                posterUrl = obj.optString("poster").takeIf { it.startsWith("http") },
                genres = if (genres == null) emptyList() else (0 until genres.length()).mapNotNull { genres.optString(it).takeIf(String::isNotBlank) },
                imdbRating = obj.optDouble("rating").takeIf { !it.isNaN() && it > 0 }?.toFloat(),
                addedAtMs = obj.optLong("added")
            )
        }
    }

    private fun titleJson(title: ImdbTitle): JSONObject = JSONObject()
        .put("id", title.id)
        .put("name", title.name)
        .put("type", title.titleType)
        .put("series", title.isSeries)
        .put("episode", title.isEpisode)
        .putOpt("year", title.year)
        .putOpt("poster", title.posterUrl)
        .put("genres", JSONArray(title.genres))
        .putOpt("rating", title.imdbRating?.toDouble())
        .put("added", title.addedAtMs)

    private companion object {
        const val FEATURE = "imdb_sync"
        /** Asked again after this long. */
        const val STALE_MS = 30L * 60 * 1000
        const val NONE_PREFIX = "none|"
        const val NONE_RETRY_MS = 14L * 24 * 60 * 60 * 1000
        const val TMDB_LOOKUPS_AT_ONCE = 6
        const val TMDB_BATCH = 40
        /** A movie IMDb didn't take is tried again after this long. */
        const val MARK_RETRY_MS = 2L * 60 * 1000
        val NOT_MOVIES = setOf("videoGame", "podcastSeries", "podcastEpisode", "tvSeries", "tvMiniSeries", "tvEpisode")

        val inputKey = stringPreferencesKey("imdb_input")
        val userIdKey = stringPreferencesKey("imdb_user_id")
        val nicknameKey = stringPreferencesKey("imdb_nickname")
        val lastSyncKey = longPreferencesKey("imdb_last_sync_ms")
        val errorKey = stringPreferencesKey("imdb_last_error")
        val watchlistKey = stringPreferencesKey("imdb_watchlist_json")
        val ratedKey = stringPreferencesKey("imdb_rated_movies_json")
        val ratedCountKey = longPreferencesKey("imdb_rated_count")
        val ratedSeriesKey = stringPreferencesKey("imdb_rated_series_json")
        val cookiesKey = stringPreferencesKey("imdb_sign_in_cookies")
        val signInExpiredKey = longPreferencesKey("imdb_sign_in_expired_ms")
        val markedKey = stringPreferencesKey("imdb_marked_watched_json")
        val pendingKey = stringPreferencesKey("imdb_pending_watched_json")
        /** Movies kept for IMDb at most, and marked in one go. */
        const val MAX_PENDING = 200
        const val MAX_PENDING_PER_RUN = 25
        val IMDB_ID = Regex("tt\\d{5,10}")
    }
}

/** RCTV redesign: the IMDb sync for a page's button (the movie page's "✓ IMDb"). */
@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface ImdbSyncEntryPoint {
    fun imdbSync(): ImdbSyncService
}
