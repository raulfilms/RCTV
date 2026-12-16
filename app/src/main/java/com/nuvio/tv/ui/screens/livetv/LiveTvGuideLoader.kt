package com.nuvio.tv.ui.screens.livetv

import com.nuvio.tv.core.network.isTlsCertificateFailure
import android.content.Context
import com.nuvio.tv.data.local.LiveTvDataStore
import com.nuvio.tv.data.remote.stalker.StalkerClient
import com.nuvio.tv.data.remote.xtream.XtreamClient
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.LiveTvConnection
import com.nuvio.tv.domain.model.LiveTvSource
import com.nuvio.tv.ui.util.M3uPlaylistParser
import com.nuvio.tv.ui.util.XmltvGuide
import com.nuvio.tv.ui.util.XmltvParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * The Guide's channels and programs as loaded for a set of sources (or the sample guide), shared
 * by every screen that shows them (the Guide, a channel's page, the Live TV player).
 */
data class LiveGuideSnapshot(
    /** Which sources this is for (see [LiveTvGuideLoader.keyOf]). */
    val key: String,
    /** The built-in sample guide (no IPTV source added). */
    val isPreview: Boolean,
    /** Loading with nothing to show yet. */
    val isLoading: Boolean,
    /** The channels are in; their programs are still loading. */
    val isEpgLoading: Boolean = false,
    val channels: List<LiveTvChannel> = emptyList(),
    val groups: List<String> = emptyList(),
    val epgByChannel: Map<String, List<EpgProgram>> = emptyMap(),
    val channelCategories: Map<String, Set<GuideBrowse>> = emptyMap(),
    /** Why nothing (or not everything) could load. */
    val error: String? = null,
    /** When it was loaded (0 while loading for the first time). */
    val loadedAtMs: Long = 0L,
    /**
     * RCTV (owner's channel list): channels not in the Guide: leagues, game passes and events
     * (Sports finds games and fights in them) and the other versions of the Guide's channels.
     */
    val hiddenChannels: List<LiveTvChannel> = emptyList(),
    /** RCTV: sorted by the owner's channel list (US and Puerto Rico; other countries in International). */
    val curated: Boolean = false
) {
    /** The Guide's channels and the leagues' and events' (not the versions): what Sports looks through. */
    val allChannels: List<LiveTvChannel>
        get() = if (hiddenChannels.isEmpty()) channels else channels + hiddenChannels.filter { it.versionOf == null }
}

/**
 * Loads the Guide once for the whole app and keeps it: opening the Guide or a channel's page (from
 * Home's Top Channels, say) shows what's loaded right away instead of downloading and reading the
 * playlists and the guide again each time. It's loaded in the background shortly after the app
 * starts ([prewarm]), refreshed in the background once it's a couple of hours old, and loaded again
 * when the sources change or on Retry. The last guide loaded is also kept on the device, so after
 * the app restarts it shows at once while the new one loads.
 */
@Singleton
class LiveTvGuideLoader @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val liveTvDataStore: LiveTvDataStore,
    private val xtreamClient: XtreamClient,
    private val stalkerClient: StalkerClient,
    @Named("addon") private val okHttpClient: OkHttpClient,
    /** RCTV, Kids profiles: only family and kids channels. */
    private val kidsGate: com.nuvio.tv.core.kids.KidsContentGate,
    /** RCTV (owner): the account (only the Master gets its own guide, [AccountGuide]). */
    private val accessManager: dagger.Lazy<com.nuvio.tv.core.rctvcontrol.RctvAccessManager>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _guide = MutableStateFlow<LiveGuideSnapshot?>(null)

    /** RCTV (owner, Master account only): his own server's guide for his table's channels. */
    private val accountGuide by lazy { AccountGuide(appContext, okHttpClient) { accessManager.get() } }

    /**
     * The guide last loaded (or loading), for the sources in its [LiveGuideSnapshot.key]. On a Kids
     * profile only its family and kids channels are in it (the Guide, a channel's page, the player's
     * channel up / down, Search, Home's Top Channels all read it).
     */
    val guide: StateFlow<LiveGuideSnapshot?> = kotlinx.coroutines.flow.combine(_guide, kidsGate.active) { g, kids ->
        if (kids) g?.kidsOnly() else g
    }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)

    init {
        // RCTV (MEM-09): the guide's size and state in the session notes (counts only).
        com.nuvio.tv.core.diagnostics.SessionTrail.guideProbe = {
            _guide.value?.let { g ->
                val programs = g.epgByChannel.values.sumOf { it.size }
                val state = when {
                    g.isLoading || g.isEpgLoading -> "loading"
                    g.loadedAtMs > 0 -> "loaded ${(System.currentTimeMillis() - g.loadedAtMs) / 60_000} min ago"
                    else -> "not loaded"
                }
                "${g.channels.size} channels, $programs programs, $state"
            }
        }
    }

    private val keepingFresh = java.util.concurrent.atomic.AtomicBoolean(false)

    /** RCTV (bug reports): the sources last asked for (their kind and site only go in a report). */
    @Volatile private var reportSources: List<LiveTvSource> = emptyList()

    init {
        // RCTV (bug reports): how the channels and the guide stand ("live_tv" in a report).
        com.nuvio.tv.core.bugreport.BugReportProbes.register("live_tv", this) { reportJson() }
    }

    /** Counts, times, kinds and sites only: never an address, a login or a MAC. */
    private fun reportJson(): org.json.JSONObject {
        val now = System.currentTimeMillis()
        val guide = _guide.value
        return org.json.JSONObject().apply {
            put("reloading", isReloading)
            put("sources", org.json.JSONArray().apply {
                reportSources.forEach { source ->
                    put(org.json.JSONObject().apply {
                        put("enabled", source.enabled)
                        when (val connection = source.connection) {
                            is LiveTvConnection.Xtream -> {
                                put("type", "xtream")
                                put("site", siteOf(connection.serverUrl))
                                put("own_guide_address", connection.epgUrl != null)
                            }
                            is LiveTvConnection.M3u -> {
                                put("type", "m3u")
                                put("site", siteOf(connection.playlistUrl))
                                put("guide_address", connection.epgUrl != null)
                            }
                            is LiveTvConnection.Stalker -> {
                                put("type", "stalker")
                                put("site", siteOf(connection.portalUrl))
                            }
                        }
                    })
                }
            })
            if (guide == null) {
                put("guide", "not loaded yet")
            } else {
                put("guide", org.json.JSONObject().apply {
                    put("sample_guide", guide.isPreview)
                    put("loading", guide.isLoading)
                    put("programs_loading", guide.isEpgLoading)
                    put("channels", guide.channels.size)
                    put("hidden_channels", guide.hiddenChannels.size)
                    put("groups", guide.groups.size)
                    put("channels_with_programs", guide.epgByChannel.size)
                    put("programs", guide.epgByChannel.values.sumOf { it.size })
                    put("sorted_by_owner_list", guide.curated)
                    // RCTV (owner, Master): how many channels show his own server's guide.
                    put("own_guide_channels", guide.channels.count { it.epgChannelId?.let { key -> AccountGuide.isOwnKey(key) } == true })
                    if (guide.loadedAtMs > 0L) {
                        put("loaded_minutes_ago", (now - guide.loadedAtMs) / 60_000)
                        put("stale", guide.isStale())
                    }
                    guide.error?.let { put("error", com.nuvio.tv.core.bugreport.BugReportRedactor.redact(it).take(300)) }
                })
            }
        }
    }

    private fun siteOf(address: String): String =
        runCatching { java.net.URI(address.trim()).host }.getOrNull() ?: "unknown"

    private var loadJob: Job? = null
    private var loadKey: String? = null

    /** Stalker sessions by source id, so loads and playback don't handshake with a portal every time. */
    private val stalkerSessions = ConcurrentHashMap<String, StalkerClient.Session>()

    /** Which sources a guide is for: the sample guide when there are none. */
    fun keyOf(sources: List<LiveTvSource>): String =
        if (sources.isEmpty()) PREVIEW_KEY else sources.joinToString("|") { "${it.id}#${it.connection.hashCode()}" }

    /** Loads the guide of the saved sources in the background, a moment after the app starts. */
    fun prewarm() {
        scope.launch {
            delay(PREWARM_DELAY_MS)
            val sources = try {
                liveTvDataStore.sources.first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            ensure(sources.filter { it.enabled })
            keepFresh()
        }
    }

    /**
     * RCTV (owner): the IPTV channels and guide read again on their own every few hours
     * ([REFRESH_AFTER_MS]: the provider's new event channels and programs), with nothing pressed:
     * only while the app is on screen and no video plays (reading a big guide takes a TV box's
     * processor for a while); the one loaded keeps showing meanwhile.
     */
    private suspend fun keepFresh() {
        // Once for the app (the screen that starts it can be made again).
        if (!keepingFresh.compareAndSet(false, true)) return
        while (true) {
            waitForNextLook()
            com.nuvio.tv.core.runtime.AppForeground.awaitForeground()
            val current = _guide.value ?: continue
            if (current.isPreview || !current.isUsable()) continue
            val sources = try {
                liveTvDataStore.sources.first().filter { it.enabled }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            if (sources.isEmpty() || keyOf(sources) != current.key) continue
            // RCTV (owner): nothing is asked of the provider while a channel or a video plays (its
            // server keeps all it has for the picture: no extra calls beside the stream), nor while
            // it's paused or up in the Now Playing banner (a big list read could make it stutter).
            if (com.nuvio.tv.core.recommendations.TvRecommendationManager.isPlaybackActive.value) continue
            if (com.nuvio.tv.core.playback.PlaybackSession.hasPlayer) continue
            // RCTV (owner): a game or an event the provider just added (a fight, a PPV): the guide
            // is read again for it, without waiting for the hour (its small list of event channels
            // is asked each time; never the whole list).
            if (providerAddedEvents(sources)) newEventsWaiting = true
            if (!current.isStale() && !newEventsWaiting) continue
            newEventsWaiting = false
            ensure(sources, force = true)
        }
    }

    /**
     * RCTV (owner): until the next look at the list: [KEEP_FRESH_CHECK_MS], or a moment after a
     * channel or a video is left (the player closed, and not up in the Now Playing banner), or
     * after the app comes back on screen: an old list is read again then, not up to ten minutes later.
     */
    private suspend fun waitForNextLook() {
        var waitedMs = 0L
        var hadPlayer = com.nuvio.tv.core.playback.PlaybackSession.hasPlayer
        var wasOnScreen = com.nuvio.tv.core.runtime.AppForeground.isForeground.value
        while (waitedMs < KEEP_FRESH_CHECK_MS) {
            delay(LEFT_PLAYER_CHECK_MS)
            waitedMs += LEFT_PLAYER_CHECK_MS
            val hasPlayer = com.nuvio.tv.core.playback.PlaybackSession.hasPlayer ||
                com.nuvio.tv.core.recommendations.TvRecommendationManager.isPlaybackActive.value
            val onScreen = com.nuvio.tv.core.runtime.AppForeground.isForeground.value
            if (hadPlayer && !hasPlayer) return
            if (!wasOnScreen && onScreen) return
            hadPlayer = hasPlayer
            wasOnScreen = onScreen
        }
    }

    /** RCTV: each Xtream source's event channels as last seen (to know when the provider adds one). */
    private val knownEventChannels = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /** RCTV: the provider added a game or an event; the guide is read again as soon as nothing plays. */
    @Volatile private var newEventsWaiting = false

    /** Whether any Xtream source has event channels it didn't have the last time it was asked. */
    private fun providerAddedEvents(sources: List<LiveTvSource>): Boolean {
        var added = false
        sources.forEach { source ->
            val connection = source.connection as? LiveTvConnection.Xtream ?: return@forEach
            val now = xtreamClient.eventChannelIds(connection) ?: return@forEach
            val before = knownEventChannels.put(source.id, now)
            if (before != null && (now - before).isNotEmpty()) added = true
        }
        return added
    }

    /**
     * Makes sure the guide for [sources] (the sample guide when empty) is loaded: nothing to do when
     * it's there and recent; loaded when there's none (or it failed); refreshed in the background,
     * still showing, once it's old; loaded again when [force]d (Retry).
     */
    fun ensure(sources: List<LiveTvSource>, force: Boolean = false) {
        reportSources = sources
        val key = keyOf(sources)
        synchronized(lock) {
            val current = _guide.value?.takeIf { it.key == key }
            val running = loadJob?.isActive == true && loadKey == key
            if (!force) {
                if (running) return
                if (current != null && current.isUsable() && !current.isStale()) return
                // RCTV: an old guide isn't read again while a video plays (a big guide takes a TV
                // box's processor and memory for a while, and the picture could stutter): it's
                // refreshed the next time it's asked for after that; the one loaded keeps showing.
                if (current != null && current.isUsable() &&
                    com.nuvio.tv.core.recommendations.TvRecommendationManager.isPlaybackActive.value
                ) return
            }
            loadJob?.cancel()
            loadKey = key
            val fromDevice = !force && (current == null || !current.isUsable())
            if (current == null || !current.isUsable()) {
                _guide.value = LiveGuideSnapshot(key = key, isPreview = sources.isEmpty(), isLoading = true)
            }
            loadJob = scope.launch {
                if (fromDevice) {
                    // The guide kept on the device shows at once; it's loaded again only when old.
                    val saved = com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-read") { readSaved(key) }
                    if (saved != null) {
                        // RCTV: kept without its programs (the app closed before they came): they're
                        // on their way now, and the Guide says so.
                        publish(key, if (saved.isStale() && saved.epgByChannel.isEmpty()) saved.copy(isEpgLoading = true) else saved)
                        if (!saved.isStale()) return@launch
                        // RCTV (owner: the app closed by itself as it opened, its guide 13 hours old):
                        // an old guide isn't read again as the app opens, while Home loads too, but a
                        // minute later; and not then if a channel or a video is playing (it's read
                        // again once nothing plays). Without its programs, it's read now.
                        if (saved.epgByChannel.isNotEmpty()) {
                            startupWait = true
                            try {
                                delay(STARTUP_REFRESH_DELAY_MS)
                            } finally {
                                startupWait = false
                            }
                            if (com.nuvio.tv.core.recommendations.TvRecommendationManager.isPlaybackActive.value) return@launch
                        }
                    }
                }
                if (sources.isEmpty()) loadPreview(key) else loadSources(key, sources)
            }
        }
    }

    /**
     * RCTV (owner: a game took long to open): makes sure there's a guide for [sources] without
     * reading an old one again now (a channel is about to play: it's read again once nothing plays).
     */
    fun ensureLoaded(sources: List<LiveTvSource>) {
        val current = _guide.value?.takeIf { it.key == keyOf(sources) }
        if (current != null && current.isUsable()) return
        ensure(sources)
    }

    /** RCTV ("Update Your Experience"): the guide is being loaded right now. */
    val isReloading: Boolean
        get() = synchronized(lock) { loadJob?.isActive == true }

    /** RCTV: the load in place is only waiting out the app's first minute (nothing read yet). */
    @Volatile private var startupWait = false

    private val _channelsReadAt = MutableStateFlow(0L)

    /**
     * RCTV (owner): when the provider's channel list was last read (its channels in, or the read
     * failed and the ones loaded stayed), on the wall clock. Waited for by an update that needs them.
     */
    val channelsReadAt: StateFlow<Long> = _channelsReadAt.asStateFlow()

    /**
     * RCTV (owner): [sources]' channel list read again now (the old one keeps showing meanwhile;
     * the programs come after the channels): as the app opens with an old list ([onlyIfOld]), or
     * when every version of a channel failed (the provider may have changed it). A read already
     * under way is the one (unless it's only waiting out the app's first minute). False: nothing
     * to read ([onlyIfOld] and the list is recent, or no sources).
     */
    fun refreshNow(sources: List<LiveTvSource>, onlyIfOld: Boolean): Boolean {
        if (sources.isEmpty()) return false
        synchronized(lock) {
            val key = keyOf(sources)
            val current = _guide.value?.takeIf { it.key == key }
            if (onlyIfOld && (current == null || !current.isUsable() || !current.isStale())) return false
            if (loadJob?.isActive == true && loadKey == key && !startupWait) return true
        }
        ensure(sources, force = true)
        return true
    }

    /**
     * RCTV (Sports: a game not found): [sources]' guide is loaded and over its refresh age, the
     * same test [refreshNow]'s onlyIfOld makes (nothing is read here).
     */
    fun isOld(sources: List<LiveTvSource>): Boolean {
        if (sources.isEmpty()) return false
        val current = _guide.value?.takeIf { it.key == keyOf(sources) } ?: return false
        return current.isUsable() && current.isStale()
    }

    /** Forgets the Stalker sessions (the sources were disconnected). */
    fun clearSessions() {
        stalkerSessions.clear()
    }

    /**
     * A channel's playable address right before it plays: a Stalker portal hands out short-lived
     * ones (the channel holds the portal's token); any other channel's own address as it is.
     */
    suspend fun resolvePlaybackUrl(channel: LiveTvChannel, sources: List<LiveTvSource>): String {
        val sourceId = channel.sourceId ?: return channel.streamUrl
        val connection = sources.firstOrNull { it.id == sourceId }?.connection
        if (connection !is LiveTvConnection.Stalker) return channel.streamUrl
        return withContext(Dispatchers.IO) {
            runCatching {
                val session = stalkerSessions.getOrPut(sourceId) { stalkerClient.authenticate(connection) }
                stalkerClient.resolveStreamUrl(session, channel.streamUrl) ?: channel.streamUrl
            }.getOrDefault(channel.streamUrl)
        }
    }

    private fun LiveGuideSnapshot.isUsable(): Boolean = !isLoading && channels.isNotEmpty()

    private fun LiveGuideSnapshot.isStale(): Boolean =
        System.currentTimeMillis() - loadedAtMs > REFRESH_AFTER_MS

    /** Publishes [snapshot] unless another load took over meanwhile. */
    private fun publish(key: String, snapshot: LiveGuideSnapshot) {
        synchronized(lock) {
            if (loadKey == key) {
                _guide.value = snapshot
                // RCTV: the player turns to a channel's other version when the one playing fails.
                LiveTvChannelVersions.update(snapshot.channels, snapshot.hiddenChannels)
            }
        }
        // RCTV (Phase 2, F11): Search's index of an older guide isn't kept beside this one.
        if (snapshot.channels.isNotEmpty()) {
            com.nuvio.tv.ui.screens.search.GuideSearchCache.forgetOtherThan(snapshot.channels, snapshot.epgByChannel)
        }
    }

    // ------------------------------------------------------------------ The sample guide

    /**
     * The sample guide, for trying the Guide without an IPTV account: channels, logos and programs
     * all come from a public XMLTV feed ([PREVIEW_EPG_URL]).
     */
    private suspend fun loadPreview(key: String) {
        val nowMs = System.currentTimeMillis()
        val job = coroutineContext[Job]
        ChannelLogoLibrary.ensureReady(appContext)
        val result = runCatching {
            val request = Request.Builder().url(PREVIEW_EPG_URL).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty response")
                com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-epg") { XmltvParser.parseStream(
                    input = body.byteStream(),
                    fromMs = nowMs - EPG_WINDOW_PAST_MS,
                    toMs = nowMs + LiveTvGuideWindow.aheadMs(appContext),
                    includeChannels = true,
                    shouldContinue = { job?.isActive != false }
                ) }
            }
        }
        if (job?.isActive == false) return
        result
            .onSuccess { guide ->
                val snapshot = previewSnapshot(key, guide)
                publish(key, snapshot)
                if (snapshot.channels.isNotEmpty()) com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-save") { save(snapshot) }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                val current = _guide.value?.takeIf { it.key == key && it.channels.isNotEmpty() }
                publish(
                    key,
                    current?.copy(isLoading = false)
                        ?: LiveGuideSnapshot(
                            key = key,
                            isPreview = true,
                            isLoading = false,
                            error = error.message ?: error.javaClass.simpleName
                        )
                )
            }
    }

    private fun previewSnapshot(key: String, guide: XmltvGuide): LiveGuideSnapshot {
        val epg = guide.programs
            .groupBy { "$PREVIEW_SOURCE_ID:${it.channelId}" }
            .mapValues { (_, list) -> list.sortedBy { it.startMs } }
        val channels = guide.channels.map { channel ->
            val id = "$PREVIEW_SOURCE_ID:${channel.id}"
            // "US - FOX News Detroit" -> "FOX News Detroit": the country tag adds nothing here.
            val name = LiveTvViewModel.stripCountryTag(channel.displayName)
            LiveTvChannel(
                id = id,
                name = name,
                streamUrl = "",
                // The app's logo when it has one for this channel, else the guide's own.
                logoUrl = ChannelLogoLibrary.logoUriFor(name, channel.number) ?: channel.iconUrl,
                epgChannelId = id,
                // The sample feed is EPGTalk's US guide.
                country = "US",
                number = channel.number
            )
        }
        // Keep the feed's lineup order; drop channels with nothing in the guide's window, and the
        // sample feed's adult-only channels.
        val withPrograms = channels.filter { channel ->
            val programs = epg[channel.id]
            !programs.isNullOrEmpty() && !LiveTvGuideCategories.isAdultChannel(programs)
        }
        val shown = withPrograms.ifEmpty { channels }
        return LiveGuideSnapshot(
            key = key,
            isPreview = true,
            isLoading = false,
            channels = shown,
            epgByChannel = epg,
            channelCategories = categorize(shown, epg),
            error = if (channels.isEmpty()) "No channels found in the sample guide." else null,
            loadedAtMs = System.currentTimeMillis()
        )
    }

    // ------------------------------------------------------------------ IPTV sources

    /** Every enabled source's channels (a source that fails doesn't blank out the others), then their programs. */
    private suspend fun loadSources(key: String, sources: List<LiveTvSource>) {
        // RCTV (owner: the app closed by itself while its guide was read again): of the guide
        // loaded, only what's on now and next stays while the new one loads (the Guide still shows
        // what's on); the rest is let go first: never two whole guides in memory at once.
        val previous = _guide.value?.takeIf { it.key == key && it.channels.isNotEmpty() }
            ?.let { loaded -> nowAndNextOnly(loaded).also { if (it !== loaded) publish(key, it) } }
        ChannelLogoLibrary.ensureReady(appContext)
        val results = sources.map { source -> source to loadSourceChannels(source) }
        val loadedChannels = results.flatMap { (_, result) -> result.getOrDefault(emptyList()) }
        // RCTV (owner's channel list): his US and Puerto Rico channels, the other countries, and
        // the leagues and events kept for Sports; null for any other provider's playlist.
        LiveTvCuratedGuide.ensureLoaded(appContext)
        val curated = com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-channels") {
            LiveTvCuratedGuide.apply(loadedChannels)
        }
        val withLogo: (LiveTvChannel) -> LiveTvChannel = { channel ->
            // Country for the Guide's filter: the list's, the playlist's own, or guessed from group/name.
            val country = channel.country.takeIf { curated != null } ?: LiveTvCountry.of(channel)
            // US channels get the app's own logo when it has one (they're made for dark screens);
            // RCTV (owner): one the channel list gave it already (its own pick) stays.
            val bundledLogo = if (channel.logoUrl?.startsWith("file://") == true) {
                null
            } else if (country == null || country == "US") {
                ChannelLogoLibrary.logoUriFor(LiveTvViewModel.stripCountryTag(channel.name), channel.number)
            } else {
                null
            }
            channel.copy(country = country, logoUrl = bundledLogo ?: channel.logoUrl)
        }
        val listedChannels = (curated?.visible ?: loadedChannels.filterNot(::isHidden)).map(withLogo)
        val listedHidden = curated?.hidden.orEmpty().map(withLogo)
        // RCTV (owner, Master account only): his table's channels by their names in the IPTV.
        var accountKeys = AccountGuide.keysById(loadedChannels, accountGuide.names())
        // The programs already loaded stay while the new ones come.
        val keptEpg: Map<String, List<EpgProgram>> = previous?.epgByChannel.orEmpty()
        // RCTV (owner, Master): his own guide's programs loaded last time stay meanwhile.
        val (channels, hiddenChannels) = AccountGuide.point(listedChannels, listedHidden, accountKeys, keptEpg)
        val failures = results.mapNotNull { (source, result) -> result.exceptionOrNull()?.let { source.name to it } }
        if (channels.isEmpty() && previous != null) {
            // A refresh that failed: what was loaded stays.
            publish(key, previous.copy(isLoading = false, isEpgLoading = false))
            _channelsReadAt.value = System.currentTimeMillis()
            return
        }
        // RCTV: never which IPTV source (or server) it was: that the channels couldn't load.
        val error = when {
            // RCTV (RCTV-AUD-021): the provider's certificate didn't check out (settings kept).
            channels.isEmpty() && failures.isNotEmpty() && failures.all { (_, failure) -> failure.isTlsCertificateFailure() } ->
                appContext.getString(com.nuvio.tv.R.string.livetv_channels_certificate_invalid)
            channels.isEmpty() && failures.isNotEmpty() ->
                reasonOf(failures.first().second)
                    ?.let { appContext.getString(com.nuvio.tv.R.string.livetv_channels_load_failed_because, it) }
                    ?: appContext.getString(com.nuvio.tv.R.string.livetv_channels_load_failed)
            channels.isEmpty() -> appContext.getString(com.nuvio.tv.R.string.livetv_channels_none)
            failures.isNotEmpty() -> appContext.getString(com.nuvio.tv.R.string.livetv_channels_some_failed)
            else -> null
        }
        // RCTV (owner): Puerto Rico's channels keep San Juan's programs loaded last time meanwhile.
        val shownChannels = PuertoRicoOtaGuide.pointAtStations(channels, keptEpg)
        val withChannels = LiveGuideSnapshot(
            key = key,
            isPreview = false,
            isLoading = false,
            isEpgLoading = channels.isNotEmpty(),
            channels = shownChannels,
            groups = channels.mapNotNull { it.groupTitle }.distinct().sorted(),
            epgByChannel = keptEpg,
            channelCategories = categorize(shownChannels, keptEpg),
            error = error,
            loadedAtMs = previous?.loadedAtMs ?: System.currentTimeMillis(),
            hiddenChannels = hiddenChannels,
            curated = curated != null
        )
        publish(key, withChannels)
        _channelsReadAt.value = System.currentTimeMillis()
        if (channels.isEmpty()) return
        // RCTV: the channels are kept on the TV right away, not only once the programs are in (a
        // provider's guide can take minutes, and the app may close first): next time they show at
        // once. Kept as old, so that time they load again in the background, programs and all.
        com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-save") { save(withChannels.copy(loadedAtMs = 0L)) }

        // The programs are a nice-to-have on top of the channels: none (or a failed load) never
        // blocks watching.
        // Each source's guide only for its own channels (their guide id, or their id when the
        // playlist gives none: both are looked up).
        // RCTV (owner's channel list): only the Guide's channels and the leagues' and events'
        // (Sports reads their programs): not the versions, nor what the list leaves out.
        val kept: Set<String>? = curated?.let { applied ->
            (applied.visible.asSequence() + applied.hidden.asSequence().filter { it.versionOf == null })
                .mapTo(HashSet()) { it.id }
        }
        val merged = HashMap<String, List<EpgProgram>>()
        for ((source, result) in results) {
            val prefix = "${source.id}:"
            val wanted = HashSet<String>()
            result.getOrNull()?.forEach { channel ->
                if (kept != null && channel.id !in kept) return@forEach
                channel.epgChannelId?.removePrefix(prefix)?.let(wanted::add)
                wanted += channel.id.removePrefix(prefix)
            }
            merged += loadSourceEpg(source, wanted)
        }
        val providerEpg: Map<String, List<EpgProgram>> = merged.ifEmpty { keptEpg }
        // RCTV (owner: "lo que no está en Schedule Direct sigue con el EPG de la IPTV"): on his Master
        // account, his table's channels get his own server's guide (any other account: nothing);
        // the channels it has no programs for now keep the provider's. If it can't be read now, the
        // one loaded last time stays.
        val accountRead = try {
            accountGuide.load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        if (accountRead.isNotEmpty()) accountKeys = AccountGuide.keysById(loadedChannels, accountGuide.names())
        val accountUsed = accountKeys.values.toHashSet()
        val accountEpg = accountRead.ifEmpty { keptEpg.filterKeys { AccountGuide.isOwnKey(it) } }
            .filterKeys { it in accountUsed }
        val (ownChannels, ownHidden) = AccountGuide.point(listedChannels, listedHidden, accountKeys, accountEpg)
        // RCTV (owner): Puerto Rico's channels the provider has no programs for get San Juan's TV
        // guide; if it can't be read now, the one loaded last time stays.
        val sanJuan = try {
            PuertoRicoOtaGuide.programsFor(okHttpClient, ownChannels, providerEpg + accountEpg)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        val epg: Map<String, List<EpgProgram>> = when {
            sanJuan.isNotEmpty() -> providerEpg + accountEpg + sanJuan
            else -> providerEpg + accountEpg + keptEpg.filterKeys(PuertoRicoOtaGuide::isOwnKey)
        }
        val guideChannels = PuertoRicoOtaGuide.pointAtStations(ownChannels, epg)
        val loaded = withChannels.copy(
            isEpgLoading = false,
            channels = guideChannels,
            hiddenChannels = ownHidden,
            epgByChannel = epg,
            channelCategories = categorize(guideChannels, epg),
            loadedAtMs = System.currentTimeMillis()
        )
        publish(key, loaded)
        if (coroutineContext[Job]?.isActive != false) com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-save") { save(loaded) }
    }

    /**
     * RCTV: why a source's channels didn't load, in a few words (never its server or login), or null
     * when there's nothing more useful to say than that they didn't.
     */
    private fun reasonOf(failure: Throwable): String? {
        val message = failure.message.orEmpty()
        return when {
            failure is OutOfMemoryError -> appContext.getString(com.nuvio.tv.R.string.livetv_reason_memory)
            failure is java.net.UnknownHostException -> appContext.getString(com.nuvio.tv.R.string.livetv_reason_no_server)
            failure is java.net.ConnectException || failure is java.net.SocketTimeoutException ||
                failure is java.net.NoRouteToHostException ->
                appContext.getString(com.nuvio.tv.R.string.livetv_reason_unreachable)
            message == "Invalid Xtream credentials" -> appContext.getString(com.nuvio.tv.R.string.livetv_reason_login)
            Regex("^HTTP \\d{3}$").matches(message) -> appContext.getString(com.nuvio.tv.R.string.livetv_reason_http, message)
            failure is XtreamClient.XtreamException -> appContext.getString(com.nuvio.tv.R.string.livetv_reason_unexpected)
            else -> null
        }
    }

    /**
     * RCTV (owner's choice): a provider's groups the app never shows (streaming services' copies:
     * Netflix, Prime, Disney+, Sky Store, OnePlay, Samsung TV Plus...), by name, any case or spacing.
     */
    private val hiddenGroups = setOf(
        "SkyMix Series", "Sky Store Premiere", "OnePlay Cinema", "OnePlay Adventure", "BBCiplayer Series",
        "Hulu Originals", "Amazon Prime Video", "Apple TV+ Series", "Disney+ Series", "Netflix Series",
        "Netflix Movies", "Peacock Original", "Paramount+ Original", "SkyMix Docs", "OnePlay Anime",
        "OnePlay Kids International", "Samsung TV Plus", "España | Netflix Series", "España | MoviStar+ Series",
        "España | MoviStar+ Estrenos", "España | Netflix Estrenos",
        "USA | Tubi", "USA | MAX", "USA | Paramount +", "HBOMax Original"
    ).mapTo(HashSet(), ::groupKey)

    private fun groupKey(group: String): String =
        group.lowercase(java.util.Locale.ROOT).filterNot { it.isWhitespace() }

    private fun isHidden(channel: LiveTvChannel): Boolean =
        channel.groupTitle?.let { groupKey(it) in hiddenGroups } == true

    /** One source's channels; never throws (a failing source just adds nothing). */
    private suspend fun loadSourceChannels(source: LiveTvSource): Result<List<LiveTvChannel>> = runCatching {
        val rawChannels: List<LiveTvChannel> = when (val connection = source.connection) {
            is LiveTvConnection.M3u -> {
                val request = Request.Builder().url(connection.playlistUrl).build()
                // Read as it downloads (a provider's full playlist can be tens of megabytes).
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body ?: error("Empty response")
                    com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-channels") { M3uPlaylistParser.parse(body.charStream()) }
                }
            }
            is LiveTvConnection.Xtream -> com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-channels") { xtreamClient.fetchChannels(connection) }
            is LiveTvConnection.Stalker -> {
                val session = stalkerSessions.getOrPut(source.id) { stalkerClient.authenticate(connection) }
                stalkerClient.fetchChannels(session)
            }
        }
        // Ids prefixed with the source's, so channels from several playlists/accounts never collide,
        // and each tagged with its source (for its playable address and its programs).
        rawChannels.map { channel ->
            channel.copy(
                id = "${source.id}:${channel.id}",
                epgChannelId = channel.epgChannelId?.let { "${source.id}:$it" },
                sourceId = source.id
            )
        }
    }.onFailure { if (it is CancellationException) throw it }

    /**
     * One source's programs, by prefixed channel id (a Stalker portal's guide isn't read yet).
     * Only for [wantedIds] (the guide ids of the source's own channels, unprefixed) and the guide's
     * window: a provider's guide often lists thousands of channels and a week of programs, and
     * keeping all of it is what made the Guide slow and the app close for lack of memory. Read as
     * it downloads (never held whole as text).
     */
    private suspend fun loadSourceEpg(source: LiveTvSource, wantedIds: Set<String>): Map<String, List<EpgProgram>> {
        val connection = source.connection
        if (wantedIds.isEmpty()) return emptyMap()
        val job = coroutineContext[Job]
        val nowMs = System.currentTimeMillis()
        val read: (java.io.InputStream) -> List<EpgProgram> = { input -> com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-epg") {
            XmltvParser.parseStream(
                input = input,
                fromMs = nowMs - EPG_WINDOW_PAST_MS,
                toMs = nowMs + LiveTvGuideWindow.aheadMs(appContext),
                includeChannels = false,
                shouldContinue = { job?.isActive != false },
                keepChannel = { it in wantedIds }
            ).programs
        } }
        return runCatching {
            val programs: List<EpgProgram> = when (connection) {
                // RCTV Control: the guide set on the website for the account first; the provider's own
                // when it has none, can't be read, or has nothing for these channels.
                is LiveTvConnection.Xtream -> connection.epgUrl
                    ?.let { url ->
                        try {
                            downloadXmltv(url, read).takeIf { it.isNotEmpty() }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }
                    ?: xtreamClient.streamXmltv(connection, read)
                is LiveTvConnection.M3u -> downloadXmltv(connection.epgUrl ?: return emptyMap(), read)
                is LiveTvConnection.Stalker -> return emptyMap()
            }
            // Stopped part way (another load took over): what was read is incomplete.
            coroutineContext.ensureActive()
            programs
                .groupBy { "${source.id}:${it.channelId}" }
                .mapValues { (_, list) -> list.sortedBy { it.startMs } }
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyMap())
    }

    /** An XMLTV guide at [url] (gzip-aware too: an .xml.gz guide). The address is never logged. */
    private fun <T> downloadXmltv(url: String, read: (java.io.InputStream) -> T): T {
        val request = Request.Builder().url(url).build()
        return okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            read(response.body?.byteStream() ?: error("Empty response"))
        }
    }

    /**
     * RCTV: [guide] with only its programs on now and in the next few hours ([OLD_PROGRAMS_KEPT_MS]),
     * while a new guide loads; [guide] itself when it has nothing more.
     */
    private fun nowAndNextOnly(guide: LiveGuideSnapshot): LiveGuideSnapshot {
        val now = System.currentTimeMillis()
        val until = now + OLD_PROGRAMS_KEPT_MS
        var dropped = false
        val kept = HashMap<String, List<EpgProgram>>(guide.epgByChannel.size)
        guide.epgByChannel.forEach { (channelId, programs) ->
            val onNow = programs.filter { it.endMs > now && it.startMs < until }
            if (onNow.size != programs.size) dropped = true
            if (onNow.isNotEmpty()) kept[channelId] = onNow
        }
        return if (dropped) guide.copy(epgByChannel = kept) else guide
    }

    // ------------------------------------------------------------------ Kept on the device

    private val savedFile: File get() = File(appContext.cacheDir, SAVED_FILE)

    /**
     * Keeps [snapshot] on the device (channels and programs, without what has already ended), so the
     * Guide shows at once after the app restarts. Written to a new file then swapped in, so a guide
     * half written is never read.
     */
    private fun save(snapshot: LiveGuideSnapshot) {
        val cutoff = System.currentTimeMillis() - EPG_WINDOW_PAST_MS
        // RCTV (owner): a TV with little memory keeps only its hours ahead (LiveTvGuideWindow).
        val until = System.currentTimeMillis() + LiveTvGuideWindow.aheadMs(appContext)
        val temp = File(appContext.cacheDir, "$SAVED_FILE.tmp")
        try {
            DataOutputStream(BufferedOutputStream(temp.outputStream(), 64 * 1024)).use { out ->
                out.writeInt(SAVED_VERSION)
                out.writeText(snapshot.key)
                out.writeBoolean(snapshot.isPreview)
                out.writeLong(snapshot.loadedAtMs)
                out.writeOptional(snapshot.error)
                out.writeBoolean(snapshot.curated)
                out.writeChannels(snapshot.channels)
                out.writeChannels(snapshot.hiddenChannels)
                out.writeInt(snapshot.groups.size)
                snapshot.groups.forEach { out.writeText(it) }
                val epg = snapshot.epgByChannel.mapValues { (_, list) -> list.filter { it.endMs > cutoff && it.startMs < until } }
                    .filterValues { it.isNotEmpty() }
                out.writeInt(epg.size)
                epg.forEach { (channelId, programs) ->
                    out.writeText(channelId)
                    out.writeInt(programs.size)
                    programs.forEach { program ->
                        out.writeText(program.channelId)
                        out.writeText(program.title)
                        out.writeOptional(program.description)
                        out.writeOptional(program.category)
                        out.writeLong(program.startMs)
                        out.writeLong(program.endMs)
                        out.writeOptional(program.subtitle)
                        out.writeOptional(program.imageUrl)
                        out.writeBoolean(program.isLive)
                        out.writeBoolean(program.isNew)
                        out.writeInt(program.categories.size)
                        program.categories.forEach { out.writeText(it) }
                        out.writeInt(program.seasonNumber)
                        out.writeInt(program.episodeNumber)
                        out.writeInt(program.originalAirDay)
                    }
                }
            }
            if (!temp.renameTo(savedFile)) {
                savedFile.delete()
                temp.renameTo(savedFile)
            }
        } catch (e: Exception) {
            // Not kept this time: the guide loads from the sources next time.
            temp.delete()
        }
    }

    /** The guide kept on the device for [key], or null (none, another source's, or unreadable). */
    private fun readSaved(key: String): LiveGuideSnapshot? {
        val file = savedFile
        if (!file.exists()) return null
        return try {
            DataInputStream(BufferedInputStream(file.inputStream(), 64 * 1024)).use { input ->
                if (input.readInt() != SAVED_VERSION) {
                    // An older kind (it may hold a provider's whole guide): not read, not kept.
                    file.delete()
                    return null
                }
                if (input.readText() != key) return null
                val isPreview = input.readBoolean()
                val loadedAtMs = input.readLong()
                val error = input.readOptional()
                val curated = input.readBoolean()
                val channels = input.readChannels()
                val hiddenChannels = input.readChannels()
                val groups = List(input.readInt()) { input.readText() }
                val epg = HashMap<String, List<EpgProgram>>()
                // A show airs many times, and categories repeat: one copy of each text.
                val sharedTexts = HashMap<String, String>()
                fun shared(text: String): String = sharedTexts.getOrPut(text) { text }
                // RCTV (owner: the app closed by itself as it opened, its guide 13 hours old): an old
                // guide is about to be read again: of its programs, only what's on now and next is
                // kept (the Guide still shows what's on); never the whole old guide beside the new.
                val nowMs = System.currentTimeMillis()
                val onlyNowAndNext = nowMs - loadedAtMs > REFRESH_AFTER_MS
                val keptUntilMs = nowMs + OLD_PROGRAMS_KEPT_MS
                repeat(input.readInt()) {
                    val channelId = input.readText()
                    val count = input.readInt()
                    val programs = ArrayList<EpgProgram>(if (onlyNowAndNext) minOf(count, 4) else count)
                    repeat(count) {
                        val programChannelId = input.readText()
                        val title = input.readText()
                        val description = input.readOptional()
                        val category = input.readOptional()
                        val startMs = input.readLong()
                        val endMs = input.readLong()
                        val subtitle = input.readOptional()
                        val imageUrl = input.readOptional()
                        val isLive = input.readBoolean()
                        val isNew = input.readBoolean()
                        val categories = List(input.readInt()) { input.readText() }
                        val seasonNumber = input.readInt()
                        val episodeNumber = input.readInt()
                        val originalAirDay = input.readInt()
                        if (onlyNowAndNext && (endMs <= nowMs || startMs >= keptUntilMs)) return@repeat
                        programs += EpgProgram(
                            channelId = shared(programChannelId),
                            title = shared(title),
                            description = description,
                            category = category?.let(::shared),
                            startMs = startMs,
                            endMs = endMs,
                            subtitle = subtitle,
                            imageUrl = imageUrl,
                            isLive = isLive,
                            isNew = isNew,
                            categories = categories.map(::shared),
                            seasonNumber = seasonNumber,
                            episodeNumber = episodeNumber,
                            originalAirDay = originalAirDay
                        )
                    }
                    if (programs.isNotEmpty()) epg[channelId] = programs
                }
                if (channels.isEmpty()) return null
                LiveGuideSnapshot(
                    key = key,
                    isPreview = isPreview,
                    isLoading = false,
                    channels = channels,
                    groups = groups,
                    epgByChannel = epg,
                    channelCategories = categorize(channels, epg),
                    error = error,
                    loadedAtMs = loadedAtMs,
                    hiddenChannels = hiddenChannels,
                    curated = curated
                )
            }
        } catch (e: Exception) {
            file.delete()
            null
        }
    }

    private fun DataOutputStream.writeChannels(channels: List<LiveTvChannel>) {
        writeInt(channels.size)
        channels.forEach { channel ->
            writeText(channel.id)
            writeText(channel.name)
            writeText(channel.streamUrl)
            writeOptional(channel.logoUrl)
            writeOptional(channel.groupTitle)
            writeOptional(channel.epgChannelId)
            writeOptional(channel.sourceId)
            writeOptional(channel.country)
            writeOptional(channel.number)
            writeOptional(channel.guideCategory)
            writeOptional(channel.versionOf)
            writeInt(channel.archiveDays)
        }
    }

    private fun DataInputStream.readChannels(): List<LiveTvChannel> = List(readInt()) {
        LiveTvChannel(
            id = readText(),
            name = readText(),
            streamUrl = readText(),
            logoUrl = readOptional(),
            groupTitle = readOptional(),
            epgChannelId = readOptional(),
            sourceId = readOptional(),
            country = readOptional(),
            number = readOptional(),
            guideCategory = readOptional(),
            versionOf = readOptional(),
            archiveDays = readInt().coerceIn(0, 30)
        )
    }

    private fun DataOutputStream.writeText(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataOutputStream.writeOptional(value: String?) {
        writeBoolean(value != null)
        if (value != null) writeText(value)
    }

    private fun DataInputStream.readText(): String {
        val size = readInt()
        require(size in 0..MAX_SAVED_TEXT_BYTES) { "Bad text size $size" }
        val bytes = ByteArray(size)
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataInputStream.readOptional(): String? = if (readBoolean()) readText() else null

    /** Sorts every channel into the Guide's categories from its programs, name and group. */
    private fun categorize(channels: List<LiveTvChannel>, epg: Map<String, List<EpgProgram>>): Map<String, Set<GuideBrowse>> =
        LiveTvGuideCategories.classify(channels) { channel ->
            channel.epgChannelId?.let { epg[it] }.orEmpty()
        }

    companion object {
        /** Public US guide (EPGTalk) used for the sample guide. */
        const val PREVIEW_EPG_URL = "https://raw.githubusercontent.com/acidjesuz/EPGTalk/master/US_guide.xml.gz"
        private const val PREVIEW_SOURCE_ID = "preview"
        private const val PREVIEW_KEY = "preview"
        /** Programs kept per load: from 2 hours ago to 36 hours ahead. */
        private const val EPG_WINDOW_PAST_MS = 2L * 60 * 60 * 1000
        /**
         * A guide this old is loaded again in the background (the one loaded still shows). RCTV:
         * every hour (owner: the provider's new games and events during the day; it was 3, 6 and 2
         * before), and sooner when the provider adds an event: never while a video plays (reading
         * the provider's huge guide could slow the TV).
         */
        private const val REFRESH_AFTER_MS = 60L * 60 * 1000
        /** How often the app checks whether the guide is due ([keepFresh]). */
        private const val KEEP_FRESH_CHECK_MS = 10L * 60 * 1000
        /** RCTV: how often it looks whether a channel or a video was just left (the list read soon after). */
        private const val LEFT_PLAYER_CHECK_MS = 15_000L
        /** How long after the app starts the guide starts loading (Home first). */
        private const val PREWARM_DELAY_MS = 1_500L
        /** RCTV (owner): how long after the app opens an old guide kept on the TV is read again. */
        private const val STARTUP_REFRESH_DELAY_MS = 60_000L
        /** RCTV (owner): of an old guide being read again, the programs kept meanwhile: on now and the next hours. */
        private const val OLD_PROGRAMS_KEPT_MS = 4L * 60 * 60 * 1000
        /** The guide kept on the device (in the app's cache, so the system can clear it). */
        private const val SAVED_FILE = "live_tv_guide.bin"
        /**
         * 2: only the playlist's own channels' programs are kept (1 kept the provider's whole guide).
         * 3: RCTV, the owner's channel list (each channel's category and versions, and the channels
         * kept out of the Guide).
         * 4: RCTV, each program's episode numbers and the day it first aired (its episode on TMDB).
         * 5: RCTV, the owner's new guide (14-nov-2026: his categories, no 24/7, local stations inside):
         *    a guide kept with the earlier list is loaded again.
         */
        // RCTV: 6 keeps each channel's catch-up days.
        // RCTV: 7, the Guide's new Puerto Rico category (a guide kept with the earlier one is loaded again).
        private const val SAVED_VERSION = 7
        private const val MAX_SAVED_TEXT_BYTES = 1_000_000
    }
}

/**
 * RCTV, Kids profiles: the guide with only its family and kids channels (the Guide's Kids category:
 * their programs or their names, see [LiveTvGuideCategories]).
 */
internal fun LiveGuideSnapshot.kidsOnly(): LiveGuideSnapshot {
    // RCTV: the owner's Family & Kids category, or (another provider's guide) the Kids one.
    val kept = channels.filter { channel ->
        val categories = channelCategories[channel.id].orEmpty()
        GuideBrowse.KIDS in categories || GuideBrowse.FAMILY_KIDS in categories
    }
    val ids = kept.mapTo(HashSet()) { it.id }
    val guideIds = kept.mapNotNullTo(HashSet(ids)) { it.epgChannelId }
    return copy(
        channels = kept,
        groups = groups.filter { group -> kept.any { it.groupTitle == group } },
        epgByChannel = epgByChannel.filterKeys { it in guideIds },
        channelCategories = channelCategories.filterKeys { it in ids },
        // Only the kept channels' other versions: no leagues or events on a Kids profile.
        hiddenChannels = hiddenChannels.filter { it.versionOf in ids }
    )
}
