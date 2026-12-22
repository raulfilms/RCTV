package com.nuvio.tv.data.repository

import com.nuvio.tv.core.network.forLog
import kotlinx.coroutines.withTimeoutOrNull
import com.nuvio.tv.core.smartscraper.SmartScraperEnvironment
import android.content.Context
import android.util.Log
import com.nuvio.tv.R
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.network.safeApiCall
import com.nuvio.tv.core.debrid.DebridStreamPresentation
import com.nuvio.tv.core.debrid.LocalDebridAvailabilityService
import com.nuvio.tv.core.plugin.PluginManager
import com.nuvio.tv.core.plugin.resolvePluginSeasonEpisode
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.DebridSettingsDataStore
import com.nuvio.tv.data.mapper.toDomain
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.DebridSettings
import com.nuvio.tv.domain.model.LocalScraperResult
import com.nuvio.tv.domain.model.PluginRepository
import com.nuvio.tv.domain.model.ProxyHeaders
import com.nuvio.tv.domain.model.ScraperInfo
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.core.streams.supportsStreamResource
import com.nuvio.tv.domain.model.enabledAddons
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.StreamRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.security.MessageDigest
import javax.inject.Inject

private const val TAG = "StreamRepositoryImpl"

// RCTV: the app's last-resort source: shown as the app's own; how long the others get first.
private const val LAST_RESORT_NAME = "RCTV"
private const val LAST_RESORT_HEAD_START_MS = 1_500L
/** RCTV (owner): how long the IPTV's own catalog is waited for at the end (its first list can take a while). */
private const val IPTV_VOD_WAIT_MS = 20_000L
private val LAST_RESORT_SOURCE_NAME =
    Regex("(?i)\\b(play\\s*-?\\s*imdb|vid\\s*easy|vid\\s*link|vid\\s*src(\\.me)?|vid\\s*king)\\b")

class StreamRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AddonApi,
    private val addonRepository: AddonRepository,
    private val pluginManager: PluginManager,
    private val profileManager: ProfileManager,
    private val debridSettingsDataStore: DebridSettingsDataStore,
    private val tmdbService: TmdbService,
    private val debridStreamPresentation: DebridStreamPresentation,
    private val localDebridAvailabilityService: LocalDebridAvailabilityService,
    /** RCTV (owner): the IPTV's own movies and series, the very last option. */
    private val xtreamVod: com.nuvio.tv.data.remote.xtream.XtreamVodSource,
    private val cloudTitleSources: com.nuvio.tv.core.cloud.CloudTitleSources
) : StreamRepository {
    private val streamSearchSessions = StreamSearchSessionCache()
    private val localPluginSearchPaused = MutableStateFlow(false)

    override fun setLocalPluginSearchPaused(paused: Boolean) {
        localPluginSearchPaused.value = paused
    }

    private enum class StreamFailureKind {
        MISSING,
        REQUEST_FAILED
    }

    private data class StreamAttemptFailure(
        val addonName: String,
        val kind: StreamFailureKind,
        val detail: String
    )

    private data class StreamSourceConfigurationSnapshot(
        val profileId: Int,
        val addons: List<Addon>,
        val pluginsEnabled: Boolean,
        val enabledScrapers: List<ScraperInfo>,
        val groupPluginsByRepository: Boolean,
        val pluginRepositories: List<PluginRepository>,
        val debridSettings: DebridSettings
    )

    override fun getStreamsFromAllAddons(
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        forceRefresh: Boolean
    ): Flow<NetworkResult<List<AddonStreams>>> = flow {
        val sourceConfiguration = captureSourceConfiguration()
        val requestKey = StreamSearchRequestKey(
            profileId = sourceConfiguration.profileId,
            type = type.lowercase(),
            videoId = videoId,
            season = season,
            episode = episode,
            sourceConfiguration = buildSourceConfigurationKey(
                addons = sourceConfiguration.addons,
                pluginsEnabled = sourceConfiguration.pluginsEnabled,
                enabledScrapers = sourceConfiguration.enabledScrapers,
                groupPluginsByRepository = sourceConfiguration.groupPluginsByRepository,
                pluginRepositories = sourceConfiguration.pluginRepositories,
                debridPresentationConfiguration = sourceConfiguration.debridSettings
                    .withoutRawCredentials()
                    .toString()
            )
        )

        emitAll(
            streamSearchSessions.observe(
                key = requestKey,
                forceRefresh = forceRefresh
            ) {
                fetchStreamsFromAllSources(
                    type = type,
                    videoId = videoId,
                    season = season,
                    episode = episode,
                    addons = sourceConfiguration.addons,
                    debridSettings = sourceConfiguration.debridSettings,
                    hasCompatiblePlugins = sourceConfiguration.pluginsEnabled &&
                        sourceConfiguration.enabledScrapers.any { scraper -> scraper.supportsType(type) }
                )
            }
        )
    }

    private suspend fun captureSourceConfiguration(): StreamSourceConfigurationSnapshot {
        while (true) {
            val profileId = profileManager.activeProfileId.value
            val addons = addonRepository.getInstalledAddons().first().enabledAddons()
            val pluginsEnabled = pluginManager.pluginsEnabled.first()
            val enabledScrapers = if (pluginsEnabled) pluginManager.enabledScrapers.first() else emptyList()
            val groupPluginsByRepository = pluginsEnabled && pluginManager.groupStreamsByRepository.first()
            val pluginRepositories = if (groupPluginsByRepository) pluginManager.repositories.first() else emptyList()
            val debridSettings = debridSettingsDataStore.settings.first()

            if (profileManager.activeProfileId.value != profileId) continue

            return StreamSourceConfigurationSnapshot(
                profileId = profileId,
                addons = addons,
                pluginsEnabled = pluginsEnabled,
                enabledScrapers = enabledScrapers,
                groupPluginsByRepository = groupPluginsByRepository,
                pluginRepositories = pluginRepositories,
                debridSettings = debridSettings
            )
        }
    }

    /**
     * RCTV: [videoId] as the servers that only take IMDb ids ask for it, when it's a TMDB id
     * ("tmdb:188166" → "tt2359024", "tmdb:1399:1:2" → "tt0944947:1:2"); null when it isn't one, or
     * TMDB doesn't know its IMDb id (or can't be reached).
     */
    private suspend fun imdbFormOf(type: String, videoId: String): String? {
        if (!videoId.startsWith("tmdb:", ignoreCase = true)) return null
        val rest = videoId.substring("tmdb:".length)
        val tmdbId = rest.substringBefore(':').toIntOrNull() ?: return null
        val tail = rest.substringAfter(':', "")
        val imdb = try {
            tmdbService.tmdbToImdb(tmdbId, type)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }?.takeIf { it.startsWith("tt") } ?: return null
        return if (tail.isBlank()) imdb else "$imdb:$tail"
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun fetchStreamsFromAllSources(
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        addons: List<Addon>,
        debridSettings: DebridSettings,
        hasCompatiblePlugins: Boolean
    ): Flow<NetworkResult<List<AddonStreams>>> = flow {
        emit(NetworkResult.Loading)

        try {
            // Filter addons that support streams for this type and id. RCTV (owner: "Blue Ruin" found
            // only the last-resort sources): a title known by its TMDB id ("tmdb:188166", from the
            // TMDB rows) is asked of the servers that only take IMDb ids (Torrentio, AIO Stream...)
            // by its IMDb id ("tt2359024"; an episode "tt…:1:2").
            val imdbVideoId = imdbFormOf(type, videoId)
            val addonRequests = addons.mapNotNull { addon ->
                when {
                    addon.supportsStreamResource(type, videoId) -> addon to videoId
                    imdbVideoId != null && addon.supportsStreamResource(type, imdbVideoId) -> addon to imdbVideoId
                    else -> null
                }
            }
            val streamAddons = addonRequests.map { it.first }

            val attemptedAddonNames = streamAddons.map { it.displayName }
            val attemptedFailures = java.util.Collections.synchronizedList(
                mutableListOf<StreamAttemptFailure>()
            )

            // Accumulate results as they arrive
            val accumulatedResults = mutableListOf<AddonStreams>()

            coroutineScope {
                // Channel to receive results as they complete
                val resultChannel = Channel<AddonStreams>(Channel.UNLIMITED)
                
                // Track number of pending jobs (RCTV: the account's debrid clouds too).
                val totalJobs = streamAddons.size + 2
                val completedJobs = java.util.concurrent.atomic.AtomicInteger(0)

                // RCTV (owner): the app's last-resort sources, for when nothing else finds the title.
                // If nothing has come in a moment they start alongside the others, so what they find
                // is ready the instant the others all end empty; once anything is found, they stop.
                val foundStreams = java.util.concurrent.atomic.AtomicBoolean(false)
                val lastResortChannel = Channel<AddonStreams>(Channel.UNLIMITED)
                val lastResort = launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    try {
                        findLastResortStreams(type, videoId, season, episode) { lastResortChannel.send(it) }
                    } finally {
                        lastResortChannel.close()
                    }
                }
                // RCTV (owner): the IPTV's own movies and series: the very last option of all (after the
                // servers, the plugins and the app's last-resort sources); looked up early so it's ready.
                xtreamVod.refreshIfStale()
                val iptvVod = async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    findIptvVodStreams(type, videoId, season, episode)
                }
                val lastResortHeadStart = launch {
                    kotlinx.coroutines.delay(LAST_RESORT_HEAD_START_MS)
                    if (!foundStreams.get()) {
                        lastResort.start()
                        iptvVod.start()
                    }
                }

                // RCTV (owner, 22 Dec: "si está en mi nube de Real-Debrid, TorBox o Premiumize, RCTV tiene
                // que encontrarlo"): the title among the account's cloud files, beside the servers.
                launch {
                    try {
                        val found = findCloudStreams(type, videoId, season, episode)
                        if (found.isNotEmpty()) {
                            resultChannel.send(
                                AddonStreams(
                                    addonName = com.nuvio.tv.core.cloud.CloudTitleSources.SOURCE_NAME,
                                    addonLogo = null,
                                    streams = found
                                )
                            )
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.w(TAG, "Cloud search failed: ${e.javaClass.simpleName}")
                    } finally {
                        if (completedJobs.incrementAndGet() >= totalJobs) {
                            resultChannel.close()
                        }
                    }
                }

                // Launch addon jobs
                addonRequests.forEach { (addon, addonVideoId) ->
                    launch {
                        val startedAtMs = System.currentTimeMillis()
                        try {
                            // RCTV: each addon has its own time limit (Smart Scraper's), so a slow
                            // one never holds the others' results; how each does is learned.
                            val timeoutMs = SmartScraperEnvironment.config.providerTimeoutSeconds * 1_000L
                            val streamsResult = withTimeoutOrNull(timeoutMs) {
                                getStreamsFromAddon(addon, type, addonVideoId)
                            } ?: NetworkResult.Error(
                                context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_timeout)
                            )
                            SmartScraperEnvironment.recordProviderResponse(
                                provider = addon.displayName,
                                responseMs = System.currentTimeMillis() - startedAtMs,
                                ok = streamsResult is NetworkResult.Success
                            )
                            when (streamsResult) {
                                is NetworkResult.Success -> {
                                    if (streamsResult.data.isNotEmpty()) {
                                        val namedStreams = streamsResult.data.map {
                                            it.copy(addonName = addon.displayName, addonLogo = addon.logo)
                                        }
                                        resultChannel.send(
                                            AddonStreams(
                                                addonName = addon.displayName,
                                                addonLogo = addon.logo,
                                                streams = namedStreams
                                            )
                                        )
                                    } else {
                                        // Stream endpoint returned empty - try inline
                                        // streams from meta response as fallback.
                                        val inlineStreams = fetchInlineStreamsFromMeta(
                                            addon, type, videoId
                                        )
                                        if (inlineStreams.isNotEmpty()) {
                                            resultChannel.send(
                                                AddonStreams(
                                                    addonName = addon.displayName,
                                                    addonLogo = addon.logo,
                                                    streams = inlineStreams
                                                )
                                            )
                                        } else {
                                            attemptedFailures += buildMissingStreamFailure(addon)
                                        }
                                    }
                                }
                                is NetworkResult.Error -> {
                                    attemptedFailures += buildAddonFailure(addon, streamsResult)
                                }
                                NetworkResult.Loading -> Unit
                            }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            Log.e(TAG, "Addon ${addon.name} failed: ${e.message}")
                            SmartScraperEnvironment.recordProviderResponse(addon.displayName, null, ok = false)
                            attemptedFailures += StreamAttemptFailure(
                                addonName = addon.displayName,
                                kind = StreamFailureKind.REQUEST_FAILED,
                                detail = e.message ?: context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_request_failed)
                            )
                        } finally {
                            if (completedJobs.incrementAndGet() >= totalJobs) {
                                resultChannel.close()
                            }
                        }
                    }
                }

                launch {
                    try {
                        if (!hasCompatiblePlugins) return@launch

                        val tmdbId = tmdbService.ensureTmdbId(videoId, type)
                        Log.d(TAG, "Video ID: $videoId -> TMDB ID: $tmdbId (type: $type)")
                        val pluginRequest = buildPluginRequest(tmdbId, type, videoId)
                            ?: return@launch
                        val (pluginSeason, pluginEpisode) = resolvePluginSeasonEpisode(
                            videoId = videoId,
                            season = season,
                            episode = episode
                        )
                        localPluginSearchPaused
                            .transformLatest { paused ->
                                if (!paused) {
                                    streamLocalPlugins(
                                        pluginId = pluginRequest.id,
                                        mediaType = pluginRequest.mediaType,
                                        pluginSource = pluginRequest.source,
                                        season = pluginSeason,
                                        episode = pluginEpisode,
                                        resultChannel = resultChannel
                                    )
                                    emit(Unit)
                                }
                            }
                            .first()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.e(TAG, "Plugin execution failed: ${e.message}")
                    } finally {
                        if (completedJobs.incrementAndGet() >= totalJobs) {
                            resultChannel.close()
                        }
                    }
                }

                // Emit results as they arrive
                for (result in resultChannel) {
                    val checkingResult = localDebridAvailabilityService.markChecking(listOf(result)).firstOrNull() ?: result
                    val checkedResult = localDebridAvailabilityService.annotateCachedAvailability(listOf(checkingResult)).firstOrNull() ?: checkingResult
                    mergePresentedResult(accumulatedResults, checkedResult, debridSettings)
                    // RCTV (owner, 18 Dec): only a link that plays now stops them (see [playsNow]).
                    if (checkedResult.streams.any { playsNow(it) } && foundStreams.compareAndSet(false, true)) {
                        lastResortHeadStart.cancel()
                        lastResort.cancel()
                        iptvVod.cancel()
                    }
                    emit(NetworkResult.Success(accumulatedResults.toList()))
                    Log.d(TAG, "Emitted ${accumulatedResults.size} addon(s), latest: ${checkedResult.addonName} with ${checkedResult.streams.size} streams")
                }

                // RCTV: nothing found anywhere: the last-resort sources' streams (often already in),
                // each source's as it finds them.
                lastResortHeadStart.cancel()
                if (!foundStreams.get()) {
                    lastResort.start()
                    for (fallback in lastResortChannel) {
                        mergePresentedResult(accumulatedResults, fallback, debridSettings)
                        emit(NetworkResult.Success(accumulatedResults.toList()))
                        Log.d(TAG, "Emitted ${fallback.streams.size} last-resort streams")
                    }
                } else {
                    lastResort.cancel()
                }
                // RCTV (owner): still nothing anywhere: the IPTV's own version, when it has the title.
                if (accumulatedResults.none { result -> result.streams.any { playsNow(it) } }) {
                    iptvVod.start()
                    val vod = kotlinx.coroutines.withTimeoutOrNull(IPTV_VOD_WAIT_MS) { iptvVod.await() }
                    if (vod != null) {
                        mergePresentedResult(accumulatedResults, vod, debridSettings)
                        emit(NetworkResult.Success(accumulatedResults.toList()))
                        Log.d(TAG, "Emitted ${vod.streams.size} IPTV catalog stream(s)")
                    }
                }
                iptvVod.cancel()
            }

            // Emit final result (even if empty)
            if (accumulatedResults.isEmpty()) {
                val errorMessage = buildAggregateFailureMessage(
                    type = type,
                    id = videoId,
                    attemptedAddonNames = attemptedAddonNames,
                    failures = attemptedFailures.toList()
                )
                if (errorMessage != null) {
                    emit(NetworkResult.Error(errorMessage))
                } else {
                    emit(NetworkResult.Success(emptyList()))
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Failed to fetch streams: ${e.message}", e)
            emit(NetworkResult.Error(e.message ?: context.getString(com.nuvio.tv.R.string.stream_error_fetch_failed)))
        }
    }

    private fun buildSourceConfigurationKey(
        addons: List<Addon>,
        pluginsEnabled: Boolean,
        enabledScrapers: List<ScraperInfo>,
        groupPluginsByRepository: Boolean,
        pluginRepositories: List<PluginRepository>,
        debridPresentationConfiguration: String
    ): String = buildString {
        append("addons:")
        addons.forEach { addon ->
            append("|addon:").append(addon)
        }
        append("plugins:").append(pluginsEnabled)
        append("|grouped:").append(groupPluginsByRepository)
        enabledScrapers.forEach { scraper ->
            append("|scraper:").append(scraper)
        }
        if (groupPluginsByRepository) {
            pluginRepositories.forEach { repository ->
                append("|repo:").append(repository)
            }
        }
        append("|debrid:").append(debridPresentationConfiguration)
    }.sha256()

    private fun DebridSettings.withoutRawCredentials(): DebridSettings = copy(
        torboxApiKey = torboxApiKey.sha256(),
        premiumizeApiKey = premiumizeApiKey.sha256(),
        realDebridApiKey = realDebridApiKey.sha256()
    )

    private fun String.sha256(): String =
        MessageDigest.getInstance("SHA-256")
            .digest(toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }

    /**
     * RCTV (owner, 22 Dec 2026): the movie or episode among the account's debrid cloud files
     * ([com.nuvio.tv.core.cloud.CloudTitleSources]), found by its TMDB names and year.
     */
    private suspend fun findCloudStreams(type: String, videoId: String, season: Int?, episode: Int?): List<Stream> {
        val mediaType = when (type.lowercase()) {
            "movie" -> "movie"
            "series", "show", "tv" -> "tv"
            else -> return emptyList()
        }
        if (!cloudTitleSources.hasAnyCloud()) return emptyList()
        val tmdbId = tmdbService.ensureTmdbId(videoId, type) ?: return emptyList()
        val titles = tmdbService.titleNames(tmdbId, mediaType) ?: return emptyList()
        val (cloudSeason, cloudEpisode) = if (mediaType == "tv") {
            resolvePluginSeasonEpisode(videoId = videoId, season = season, episode = episode)
        } else {
            null to null
        }
        if (mediaType == "tv" && (cloudSeason == null || cloudEpisode == null)) return emptyList()
        return cloudTitleSources.find(
            com.nuvio.tv.core.cloud.CloudTitleMatcher.Wanted(titles.names, titles.year, cloudSeason, cloudEpisode)
        )
    }

    /**
     * RCTV (owner, 18 Dec: "Carnival Eats… yo antes buscaba esa serie y me salían links"): a link that
     * can play now. A server's link its debrid service still has to fetch ("⏳ Waiting", "[TB
     * download]") or an entry with no video (a server's "report a problem") isn't one: with only those,
     * the app's last-resort sources and the IPTV's own catalog still look for the title (before, any
     * link at all stopped them, and nothing could play).
     */
    private fun playsNow(stream: Stream): Boolean {
        val source = try {
            com.nuvio.tv.core.smartscraper.SourceProviderAdapters.normalize(stream)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return stream.getStreamUrl() != null
        }
        return source.isPlayable && source.cache != com.nuvio.tv.core.smartscraper.CacheState.UNCACHED
    }

    /**
     * RCTV (owner): the app's built-in last-resort sources (full build only), for a movie or a
     * series episode: each source's streams to [onFound] as it finds them. Shown under the app's
     * own name: never the sources'.
     */
    private suspend fun findLastResortStreams(
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        onFound: suspend (AddonStreams) -> Unit
    ) {
        try {
            val mediaType = when (type.lowercase()) {
                "movie" -> "movie"
                "series", "show" -> "tv"
                else -> return
            }
            val tmdbId = tmdbService.ensureTmdbId(videoId, type) ?: return
            val (pluginSeason, pluginEpisode) = resolvePluginSeasonEpisode(
                videoId = videoId,
                season = season,
                episode = episode
            )
            if (mediaType == "tv" && (pluginSeason == null || pluginEpisode == null)) return
            pluginManager.rctvLastResortStreaming(
                tmdbId = tmdbId,
                mediaType = mediaType,
                season = pluginSeason,
                episode = pluginEpisode
            ).collect { results ->
                val streams = results.map { it.toLastResortStream() }
                if (streams.isNotEmpty()) {
                    onFound(AddonStreams(addonName = LAST_RESORT_NAME, addonLogo = null, streams = streams))
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Last-resort search failed: ${e.javaClass.simpleName}")
        }
    }

    /**
     * RCTV (owner): the movie or episode in the IPTV's own catalog (see [com.nuvio.tv.data.remote.xtream.XtreamVodSource]),
     * shown under the app's own name; null when the IPTV doesn't have it (or there's no IPTV).
     */
    private suspend fun findIptvVodStreams(type: String, videoId: String, season: Int?, episode: Int?): AddonStreams? {
        return try {
            val tmdbId = tmdbService.ensureTmdbId(videoId, type)
            val imdbId = videoId.substringBefore(':').takeIf { it.startsWith("tt") }
            val (vodSeason, vodEpisode) = resolvePluginSeasonEpisode(videoId = videoId, season = season, episode = episode)
            val hits = xtreamVod.find(type, tmdbId, imdbId, vodSeason, vodEpisode)
            if (hits.isEmpty()) return null
            val unknown = context.getString(com.nuvio.tv.R.string.stream_quality_unknown)
            val episodeTag = if (vodSeason != null && vodEpisode != null && !type.equals("movie", true)) {
                " S%02dE%02d".format(vodSeason, vodEpisode)
            } else ""
            val streams = hits.map { hit ->
                Stream(
                    name = "$LAST_RESORT_NAME - ${hit.quality ?: unknown}",
                    title = (hit.label + episodeTag).trim().ifBlank { hit.quality ?: unknown },
                    description = null,
                    url = hit.url,
                    ytId = null,
                    infoHash = null,
                    fileIdx = null,
                    externalUrl = null,
                    behaviorHints = null,
                    addonName = LAST_RESORT_NAME,
                    addonLogo = null,
                    quality = hit.quality,
                    qualityValue = parseQualityValue(hit.quality)
                )
            }
            AddonStreams(addonName = LAST_RESORT_NAME, addonLogo = null, streams = streams)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "IPTV catalog search failed: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun LocalScraperResult.toLastResortStream(): Stream {
        val quality = quality?.withoutSourceName()?.takeIf { it.isNotBlank() }
        val qualityLabel = quality ?: context.getString(com.nuvio.tv.R.string.stream_quality_unknown)
        val cleanTitle = title.withoutSourceName().takeIf { it.isNotBlank() }
        return Stream(
            name = "$LAST_RESORT_NAME - $qualityLabel",
            title = cleanTitle ?: qualityLabel,
            url = url,
            addonName = LAST_RESORT_NAME,
            addonLogo = null,
            description = listOfNotNull(
                size?.takeIf { it.isNotBlank() },
                language?.withoutSourceName()?.takeIf { it.isNotBlank() }
            ).joinToString(" • ").takeIf { it.isNotBlank() },
            behaviorHints = headers?.let { headers ->
                StreamBehaviorHints(
                    notWebReady = null,
                    bingeGroup = null,
                    countryWhitelist = null,
                    proxyHeaders = ProxyHeaders(request = headers, response = null)
                )
            },
            infoHash = null,
            fileIdx = null,
            ytId = null,
            externalUrl = null,
            quality = quality,
            qualityValue = parseQualityValue(quality),
            subtitles = subtitles
        )
    }

    /** The source's own name never shows (it puts it in its titles). */
    private fun String.withoutSourceName(): String =
        replace(LAST_RESORT_SOURCE_NAME, "")
            .replace(Regex("[\\p{So}\\uFE0F]"), " ")
            .replace(Regex("\\[\\s*]|\\(\\s*\\)"), " ")
            .replace(Regex("\\s*\\|\\s*(\\|\\s*)+"), " | ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .trim('|', '-', '•', ' ')

    private data class PluginRequest(
        val id: String,
        val mediaType: String,
        val source: String
    )

    private fun buildPluginRequest(tmdbId: String?, type: String, videoId: String): PluginRequest? {
        if (tmdbId != null) {
            return PluginRequest(
                id = tmdbId,
                mediaType = normalizeTmdbPluginType(type),
                source = "TMDB"
            )
        }

        if (!videoId.canRunLocalPlugins()) return null

        return PluginRequest(
            id = if (videoId.startsWith("kitsu:", ignoreCase = true)) {
                cleanKitsuPluginId(videoId)
            } else {
                videoId
            },
            mediaType = type.lowercase(),
            source = videoId.substringBefore(":").uppercase()
        )
    }

    private fun normalizeTmdbPluginType(type: String): String {
        return when (type.lowercase()) {
            "series", "tv", "show" -> "tv"
            else -> type.lowercase()
        }
    }

    private fun cleanKitsuPluginId(videoId: String): String {
        val parts = videoId.split(":")
        return if (parts.size > 2 && parts.last().toIntOrNull() != null) {
            parts.dropLast(1).joinToString(":")
        } else {
            videoId
        }
    }

    private suspend fun mergePresentedResult(
        accumulatedResults: MutableList<AddonStreams>,
        result: AddonStreams,
        debridSettings: DebridSettings
    ) {
        val existingIndex = accumulatedResults.indexOfFirst { it.addonName == result.addonName }
        if (existingIndex >= 0) {
            val existing = accumulatedResults[existingIndex]
            val merged = existing.copy(
                streams = mergeStreams(existing.streams, result.streams)
            )
            accumulatedResults[existingIndex] = presentStreams(merged, debridSettings)
        } else {
            accumulatedResults.add(presentStreams(result, debridSettings))
        }
    }

    private fun presentStreams(result: AddonStreams, debridSettings: DebridSettings): AddonStreams {
        return debridStreamPresentation.apply(
            groups = listOf(result),
            settings = debridSettings,
            includeBadgeMatches = false
        ).firstOrNull() ?: result
    }

    private fun mergeStreams(existing: List<Stream>, incoming: List<Stream>): List<Stream> {
        val streamsByKey = LinkedHashMap<String, Stream>()
        existing.forEach { stream -> streamsByKey[stream.dedupKey()] = stream }
        incoming.forEach { stream -> streamsByKey[stream.dedupKey()] = stream }
        return streamsByKey.values.toList()
    }

    /**
     * Stream local plugin results - each scraper sends results individually
     */
    private fun String.canRunLocalPlugins(): Boolean {
        return startsWith("kitsu:", ignoreCase = true) ||
            startsWith("anilist:", ignoreCase = true) ||
            startsWith("mal:", ignoreCase = true)
    }

    private suspend fun streamLocalPlugins(
        pluginId: String,
        mediaType: String,
        pluginSource: String,
        season: Int?,
        episode: Int?,
        resultChannel: Channel<AddonStreams>
    ) {
        // Check if plugins are enabled
        if (!pluginManager.pluginsEnabled.first()) {
            Log.d(TAG, "Plugins are disabled")
            return
        }

        Log.d(TAG, "Streaming plugins for $pluginSource: $pluginId, type: $mediaType")

        try {
            val groupByRepository = pluginManager.groupStreamsByRepository.first()
            // RCTV: always read, so each stream knows its repository (Auto Stream orders by it).
            val repositoriesById = pluginManager.repositories.first().associateBy { it.id }

            // Collect streaming results from each scraper
            pluginManager.executeScrapersStreaming(
                tmdbId = pluginId,
                mediaType = mediaType,
                season = season,
                episode = episode
            ).collect { (scraper, results) ->
                if (results.isNotEmpty()) {
                    val addonName = scraper.pluginAddonName(groupByRepository, repositoriesById)
                    val addonStreams = AddonStreams(
                        addonName = addonName,
                        addonLogo = null,
                        streams = results.map { result ->
                            result.toPluginStream(scraper, addonName)
                                .copy(pluginRepository = repositoriesById[scraper.repositoryId]?.name?.takeIf { it.isNotBlank() } ?: scraper.name)
                        }
                    )
                    resultChannel.send(addonStreams)
                    Log.d(TAG, "Streamed ${results.size} results from ${scraper.name}")
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Failed to stream plugins: ${e.message}", e)
        }
    }

    private fun ScraperInfo.pluginAddonName(
        groupByRepository: Boolean,
        repositoriesById: Map<String, PluginRepository>
    ): String {
        if (!groupByRepository) return name
        return repositoriesById[repositoryId]?.name?.takeIf { it.isNotBlank() } ?: name
    }

    private fun LocalScraperResult.toPluginStream(scraper: ScraperInfo, addonName: String): Stream {
        val baseTitle = title.takeIf { it.isNotBlank() }
        val baseName = name?.takeIf { it.isNotBlank() }
        val quality = quality?.takeIf { it.isNotBlank() }
        val qualityLabel = quality ?: context.getString(com.nuvio.tv.R.string.stream_quality_unknown)
        val displayName = buildString {
            append(baseName ?: baseTitle ?: scraper.name)
            if (!toString().contains(qualityLabel)) {
                append(" - ").append(qualityLabel)
            }
        }.takeIf { it.isNotBlank() }
        val displayTitle = (baseTitle ?: baseName ?: scraper.name).takeIf { it.isNotBlank() }

        return Stream(
            name = displayName,
            title = displayTitle,
            url = url,
            addonName = addonName,
            addonLogo = null,
            description = buildDescription(this),
            behaviorHints = headers?.let { headers ->
                StreamBehaviorHints(
                    notWebReady = null,
                    bingeGroup = null,
                    countryWhitelist = null,
                    proxyHeaders = ProxyHeaders(request = headers, response = null)
                )
            },
            infoHash = infoHash,
            fileIdx = null,
            ytId = null,
            externalUrl = null,
            quality = quality,
            qualityValue = parseQualityValue(quality),
            subtitles = subtitles
        )
    }

    private fun Stream.dedupKey(): String {
        val base = infoHash?.lowercase()?.let { hash -> "$hash:${fileIdx ?: ""}" }
            ?: clientResolve?.infoHash?.lowercase()?.let { hash -> "$hash:${clientResolve.fileIdx}" }
            ?: url
            ?: externalUrl
            ?: ytId
            ?: "${addonName}:${name}:${title}"
        val nameSuffix = if (base == url) {
            val discriminator = name?.takeIf { it.isNotBlank() }
            if (discriminator != null) "|$discriminator" else ""
        } else ""
        return "$base$nameSuffix"
    }

    /**
     * Build a description string from scraper result
     */
    private fun buildDescription(result: com.nuvio.tv.domain.model.LocalScraperResult): String? {
        // Quality is shown in the stream name — only show size/language in description
        val parts = mutableListOf<String>()
        result.size?.let { parts.add(it) }
        result.language?.let { parts.add(it) }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else null
    }

    private fun parseQualityValue(quality: String?): Int {
        if (quality == null) return -1
        val lower = quality.lowercase()
        return when {
            lower.contains("4k") || lower.contains("2160") -> 2160
            lower.contains("1080") -> 1080
            lower.contains("800") -> 800
            lower.contains("720") -> 720
            lower.contains("480") -> 480
            lower.contains("360") -> 360
            else -> -1
        }
    }

    override suspend fun getStreamsFromAddon(
        addon: Addon,
        type: String,
        videoId: String
    ): NetworkResult<List<Stream>> {
        val cleanBaseUrl = addon.baseUrl.trimEnd('/')
        val queryStart = cleanBaseUrl.indexOf('?')
        val basePath = if (queryStart >= 0) cleanBaseUrl.substring(0, queryStart).trimEnd('/') else cleanBaseUrl
        val baseQuery = if (queryStart >= 0) cleanBaseUrl.substring(queryStart) else ""
        val encodedType = encodePathSegment(type)
        val encodedVideoId = encodePathSegment(videoId)
        val streamUrl = "$basePath/stream/$encodedType/$encodedVideoId.json$baseQuery"
        Log.d(TAG, "Fetching streams type=$type videoId=$videoId url=${streamUrl.forLog()}")

        // Display info comes from the installed addon the caller already holds. Calling
        // addonRepository.fetchAddon() here caused an unconditional manifest GET ahead of every
        // queried addon's stream request: fetchAddon is the low-level fetch that does not consult
        // the cache, so this sidestepped the manifest-cache policy in AddonRepositoryImpl.
        val addonName = addon.displayName
        val addonLogo = addon.logo

        return when (val result = safeApiCall(context) { api.getStreams(streamUrl) }) {
            is NetworkResult.Success -> {
                val streams = (result.data.streams?.map {
                    it.toDomain(addonName, addonLogo)
                } ?: emptyList())
                    // RCTV (owner): Multi Bridge, only its Latino links.
                    .let { com.nuvio.tv.core.smartscraper.MultiBridge.latinoOnly(addon.id, addonName, it) }
                Log.d(TAG, "Streams success addon=$addonName count=${streams.size} url=${streamUrl.forLog()}")
                NetworkResult.Success(streams)
            }
            is NetworkResult.Error -> {
                Log.w(
                    TAG,
                    "Streams failed addon=$addonName code=${result.code} message=${result.message} url=$streamUrl"
                )
                result
            }
            NetworkResult.Loading -> NetworkResult.Loading
        }
    }

    /**
     * Fetch meta for the given content and extract inline streams from the
     * matching video entry.  Returns an empty list when the addon doesn't
     * support meta or the video has no inline streams.
     */
    private suspend fun fetchInlineStreamsFromMeta(
        addon: Addon,
        type: String,
        videoId: String
    ): List<Stream> {
        // For inline streams the meta is fetched using the content-level ID
        // (everything before the video-specific suffix).  For "other" type
        // the videoId IS the content ID; for series it is contentId:S:E.
        // Video ID formats:
        //   tt1234567:1:5      → metaId = tt1234567
        //   mal:63375:1:5      → metaId = mal:63375
        //   kitsu:12345:2      → metaId = kitsu:12345
        // Strategy: drop up to 2 trailing numeric segments (season, episode)
        // but never reduce below 2 segments for prefixed IDs (mal:X, kitsu:X).
        val metaId = run {
            val parts = videoId.split(":")
            if (parts.size <= 1) return@run videoId
            // Count trailing numeric segments
            val trailingNumericCount = parts.reversed().takeWhile { it.toIntOrNull() != null }.size
            // Keep at least 2 segments for prefixed IDs (e.g. "mal:63375"),
            // or 1 segment for IMDB-style IDs (e.g. "tt1234567")
            val firstSegment = parts.first()
            val minSegments = if (firstSegment.startsWith("tt") || firstSegment.toIntOrNull() != null) 1 else 2
            val segmentsToDrop = trailingNumericCount.coerceAtMost((parts.size - minSegments).coerceAtLeast(0))
            if (segmentsToDrop > 0) {
                parts.dropLast(segmentsToDrop).joinToString(":")
            } else {
                videoId
            }
        }
        val cleanBaseUrl = addon.baseUrl.trimEnd('/')
        val queryStart = cleanBaseUrl.indexOf('?')
        val basePath = if (queryStart >= 0) cleanBaseUrl.substring(0, queryStart).trimEnd('/') else cleanBaseUrl
        val baseQuery = if (queryStart >= 0) cleanBaseUrl.substring(queryStart) else ""
        val encodedType = encodePathSegment(type)
        val encodedMetaId = encodePathSegment(metaId)
        val metaUrl = "$basePath/meta/$encodedType/$encodedMetaId.json$baseQuery"
        Log.d(TAG, "Fetching inline streams via meta type=$type metaId=$metaId videoId=$videoId url=${metaUrl.forLog()}")
        return try {
            when (val result = safeApiCall(context) { api.getMeta(metaUrl) }) {
                is NetworkResult.Success -> {
                    val metaDto = result.data.meta ?: return emptyList()
                    val matchingVideo = metaDto.videos?.firstOrNull { it.id == videoId }
                    val streams = (matchingVideo?.streams
                        ?.mapNotNull { it.toDomain(addon.displayName, addon.logo) }
                        ?: emptyList())
                        .let { com.nuvio.tv.core.smartscraper.MultiBridge.latinoOnly(addon.id, addon.displayName, it) }
                    Log.d(TAG, "Inline streams from meta: addon=${addon.displayName} videoId=$videoId found=${streams.size}")
                    streams
                }
                else -> emptyList()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Failed to fetch inline streams from meta for ${addon.displayName}: ${e.message}")
            emptyList()
        }
    }

    private fun buildMissingStreamFailure(addon: Addon): StreamAttemptFailure {
        return StreamAttemptFailure(
            addonName = addon.displayName,
            kind = StreamFailureKind.MISSING,
            detail = context.getString(com.nuvio.tv.R.string.stream_error_detail_no_streams_for_id)
        )
    }

    private fun buildAddonFailure(addon: Addon, error: NetworkResult.Error): StreamAttemptFailure {
        if (error.code == 404 || error.message.equals("Not Found", ignoreCase = true)) {
            return buildMissingStreamFailure(addon)
        }
        val normalizedReason = when {
            error.message.contains("Unable to resolve host", ignoreCase = true) ->
                context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_unreachable)
            error.message.contains("Failed to connect", ignoreCase = true) ->
                context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_connection_failed)
            error.message.contains("timeout", ignoreCase = true) ->
                context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_timeout)
            error.message.contains("CLEARTEXT communication", ignoreCase = true) ->
                context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_cleartext_blocked)
            error.message.isBlank() ->
                context.getString(com.nuvio.tv.R.string.stream_error_detail_addon_request_failed)
            else -> error.message.replaceFirstChar { char ->
                if (char.isLowerCase()) char.titlecase() else char.toString()
            }
        }
        val httpSuffix = error.code?.let { " (HTTP $it)" } ?: ""
        return StreamAttemptFailure(
            addonName = addon.displayName,
            kind = StreamFailureKind.REQUEST_FAILED,
            detail = "$normalizedReason$httpSuffix"
        )
    }

    private fun buildAggregateFailureMessage(
        type: String,
        id: String,
        attemptedAddonNames: List<String>,
        failures: List<StreamAttemptFailure>
    ): String? {
        // RCTV: never which addons were asked, nor the ids: that there are none, or that they couldn't load.
        if (attemptedAddonNames.isEmpty()) return context.getString(R.string.error_streams_none)
        val missingOnly = failures.isNotEmpty() && failures.all { it.kind == StreamFailureKind.MISSING }
        return if (failures.isEmpty() || missingOnly) {
            context.getString(R.string.error_streams_none)
        } else {
            context.getString(R.string.error_streams_failed)
        }
    }

    private fun encodePathSegment(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
