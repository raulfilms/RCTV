package com.nuvio.tv.core.rctvcontrol

import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.livetv.LiveProgramLibrary
import com.nuvio.tv.data.local.LiveTvDataStore
import com.nuvio.tv.domain.model.LiveTvSource
import com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot
import com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
import com.nuvio.tv.ui.screens.search.SportsSearchIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV, "Creating Your Experience": what loads behind that screen as the app opens, besides Home's
 * own rows: the Live TV channels and their guide, and the sports (teams and games) Search and the
 * banners find. Only what the profile can see: Live TV and sports with Full; no sports on Kids.
 * When the screen goes, what's loaded is there at once (the guide stays loaded; the sports kept on
 * the TV for next time).
 *
 * RCTV (owner): the screen waits for the guide's programs too (the games find their channel in
 * them), then looks up on TMDB what's on now and next on the first channels of the Guide (their
 * pictures and pages open at once); better a longer bar than waiting inside the app. The first time
 * the programs can take a few minutes on a Mi Box; after that they're kept on the TV and show at
 * once (refreshed behind when old).
 */
@Singleton
class RctvExperiencePreparer @Inject constructor(
    private val access: RctvAccessManager,
    private val profileManager: ProfileManager,
    private val liveTvDataStore: LiveTvDataStore,
    private val guideLoader: LiveTvGuideLoader,
    private val sportsIndex: SportsSearchIndex,
    private val programLibrary: LiveProgramLibrary,
    private val networkLinker: RctvNetworkLinker
) {
    /**
     * Starts the loads and returns when they're all done, telling [onProgress] how far they are
     * (0 to 1) as they go. Cancelling it stops only the waiting: the loads go on. RCTV, [refresh]
     * ("Update Your Experience"): the channels and guide and the games are loaded again now, and
     * it waits for the new ones (the ones loaded keep showing meanwhile).
     */
    suspend fun prepare(refresh: Boolean = false, onProgress: (Float) -> Unit) {
        val full = access.state.value.plan == RctvPlan.FULL
        val kids = profileManager.kidsProfileActive.value
        val sources: List<LiveTvSource> = if (!full) {
            emptyList()
        } else {
            val saved = liveTvDataStore.sources.value.takeIf { it.isNotEmpty() }
                // Just opened: the account's IPTV login may still be on its way from storage.
                ?: withTimeoutOrNull(sourcesWaitMs()) { liveTvDataStore.sources.first { it.isNotEmpty() } }
                ?: emptyList()
            saved.filter { it.enabled }
        }
        val withGuide = sources.isNotEmpty()
        val key = guideLoader.keyOf(sources)
        if (withGuide) guideLoader.ensure(sources, force = refresh)
        val withSports = full && !kids
        if (withSports) {
            if (refresh) sportsIndex.refreshGames() else sportsIndex.ensure()
        }

        val startedAt = System.currentTimeMillis()
        var channelsAt = 0L
        var titlesDone = !withGuide
        var titles: kotlinx.coroutines.Deferred<Unit>? = null
        var networksLinked = !withGuide
        // RCTV (owner): channels that didn't load (the provider didn't answer) are asked again a few
        // times before the screen gives up on them: the app never opens without its channels.
        var channelRetries = 0
        var retriedAt = 0L
        coroutineScope {
            try {
                while (true) {
                    val now = System.currentTimeMillis()
                    val guide = guideLoader.guide.value?.takeIf { it.key == key }
                    // Ready when they're there: an old guide refreshing behind still shows what it had.
                    // An update: the new channels (they come before their programs), then the new programs.
                    val reloading = refresh && guideLoader.isReloading
                    val channelsFailed = withGuide && guide != null && !guide.isLoading && guide.channels.isEmpty()
                    if (channelsFailed && channelRetries < CHANNEL_RETRIES && now - retriedAt >= CHANNEL_RETRY_EVERY_MS) {
                        channelRetries++
                        retriedAt = now
                        guideLoader.ensure(sources, force = true)
                    }
                    val channelsReady = !withGuide ||
                        (guide != null && (!guide.isLoading || guide.channels.isNotEmpty()) && (!reloading || guide.isEpgLoading) &&
                            !(channelsFailed && channelRetries < CHANNEL_RETRIES))
                    if (channelsReady && channelsAt == 0L) channelsAt = now
                    // RCTV (owner): the networks picked on "Customize your experience" find their
                    // channels in the Guide now, into the profile's Favorite Networks.
                    if (!networksLinked && guide != null && guide.channels.isNotEmpty() && !reloading) {
                        networksLinked = true
                        try {
                            networkLinker.linkPending(profileManager.activeProfileId.value, guide)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                    val programsReady = !withGuide ||
                        (guide != null && channelsReady && (!guide.isEpgLoading || guide.epgByChannel.isNotEmpty()) && !reloading)
                    // The programs' TMDB titles, once the programs are in.
                    if (programsReady && withGuide && titles == null && guide != null) {
                        titles = async { lookUpTitles(guide) }
                    }
                    if (titles?.isCompleted == true) titlesDone = true
                    // The games come in a league at a time: ready when they all have.
                    // (Never more than SPORTS_MAX_MS: a league that doesn't answer doesn't hold the rest.)
                    val sportsReady = !withSports || !sportsIndex.isLoading || now - startedAt > SPORTS_MAX_MS
                    // The programs have no steps to count: their part creeps up while they come.
                    val programs = when {
                        programsReady -> 1f
                        channelsAt == 0L -> 0f
                        else -> ((now - channelsAt) / PROGRAMS_EXPECTED_MS.toFloat()).coerceAtMost(0.9f)
                    }
                    val titlesPart = when {
                        titlesDone -> 1f
                        titles == null -> 0f
                        else -> 0.5f
                    }
                    val parts = listOf(if (channelsReady) 1f else 0f, programs, if (sportsReady) 1f else 0f, titlesPart)
                    onProgress(parts.sum() / parts.size)
                    if (channelsReady && programsReady && sportsReady && titlesDone) return@coroutineScope
                    delay(CHECK_EVERY_MS)
                }
            } finally {
                titles?.cancel()
            }
        }
    }

    /**
     * What's on now and next on the Guide's first channels, looked up on TMDB (kept by
     * [LiveProgramLibrary]: the Guide's pictures and the program's page then need no wait). RCTV:
     * a series on now also gets its episode found (its page opens with it, no "Looking for TMDB").
     * At most [TITLES_MAX_MS]; what TMDB doesn't answer for is simply asked again in the Guide.
     */
    private suspend fun lookUpTitles(guide: LiveGuideSnapshot) {
        val now = System.currentTimeMillis()
        val programs = guide.channels.asSequence()
            .take(TITLE_CHANNELS)
            .flatMap { channel ->
                guide.epgByChannel[channel.epgChannelId ?: channel.id].orEmpty().asSequence()
                    .filter { it.endMs > now }
                    .take(2)
            }
            // What's on now first (the episodes looked up are those).
            .sortedBy { if (it.startMs <= now) 0 else 1 }
            .distinctBy { LiveProgramLibrary.cleanTitle(it.title).lowercase(java.util.Locale.ROOT) }
            .toList()
        if (programs.isEmpty()) return
        val gate = Semaphore(TITLES_AT_ONCE)
        kotlinx.coroutines.withTimeoutOrNull(TITLES_MAX_MS) {
            coroutineScope {
                programs.map { program ->
                    async {
                        gate.withPermit {
                            try {
                                val found = programLibrary.findTitle(program)
                                if (found != null && !found.isMovie && program.startMs <= now) programLibrary.match(program)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    /**
     * RCTV (owner, as YouTube TV: "when it opens, it's already updated"): as the app opens with a
     * channel list older than an hour, it's read again behind "Creating Your Experience", once Home
     * and the rest are in (never at the same time as Home: the app closed by itself once reading an
     * old list while Home loaded). The channels are waited for, at most [OPEN_REFRESH_MAX_MS] (a
     * slow provider: the app opens with the list kept on the TV and the read goes on behind); the
     * programs come after, the ones kept showing meanwhile. Not while something plays.
     */
    suspend fun refreshOldChannels() {
        if (access.state.value.plan != RctvPlan.FULL) return
        if (com.nuvio.tv.core.recommendations.TvRecommendationManager.isPlaybackActive.value) return
        val sources = liveTvDataStore.sources.value.filter { it.enabled }
        val startedAt = System.currentTimeMillis()
        if (!guideLoader.refreshNow(sources, onlyIfOld = true)) return
        withTimeoutOrNull(OPEN_REFRESH_MAX_MS) { guideLoader.channelsReadAt.first { it >= startedAt } }
    }

    /**
     * The screen is gone: the sports still loading stop until Search needs them (what's in stays),
     * as they would when Search closes. The guide keeps loading: the Guide and Home read it.
     */
    fun finish() {
        sportsIndex.pause()
    }

    /**
     * RCTV (owner): a Full account always has its IPTV set on the website: when the TV doesn't have
     * it yet (just installed, or its data cleared), it's on its way from the website and is waited
     * for, so the screen never opens the app without the channels.
     */
    private fun sourcesWaitMs(): Long = when {
        liveTvDataStore.managedByAccount -> ACCOUNT_SOURCES_WAIT_MS
        access.watchSyncActive -> ACCOUNT_SOURCES_FIRST_WAIT_MS
        else -> SOURCES_WAIT_MS
    }

    companion object {
        /**
         * The longest the screen waits for everything (then the app opens and the rest keeps
         * loading). RCTV (owner): only a safety net; it waits for everything, even the first load
         * after the app is installed or its cache cleared (a few minutes on a Mi Box). Was 3 min:
         * that first load could take longer and the app opened without its channels and programs.
         */
        const val MAX_WAIT_MS = 600_000L

        /** About how long the programs take once the channels are in (the bar's pace while they load). */
        private const val PROGRAMS_EXPECTED_MS = 150_000L

        /** Channels that didn't load are asked again this many times, this far apart. */
        private const val CHANNEL_RETRIES = 3
        private const val CHANNEL_RETRY_EVERY_MS = 5_000L

        /** The Guide's first channels whose programs are looked up on TMDB. */
        private const val TITLE_CHANNELS = 40
        private const val TITLES_AT_ONCE = 4
        private const val TITLES_MAX_MS = 30_000L

        /** The longest the screen waits for the sports (a league that doesn't answer doesn't hold the rest). */
        private const val SPORTS_MAX_MS = 180_000L
        private const val SOURCES_WAIT_MS = 5_000L

        /**
         * With the account's IPTV set on the website, its source is there for sure, only still on
         * its way as the app opens (on a busy Mi Box that took longer than the old 1.5 s, and the
         * Networks page didn't show): waited for longer.
         */
        private const val ACCOUNT_SOURCES_WAIT_MS = 15_000L

        /** An activated account whose IPTV hasn't reached this TV yet (installed again, data cleared). */
        private const val ACCOUNT_SOURCES_FIRST_WAIT_MS = 60_000L
        private const val CHECK_EVERY_MS = 200L

        /** The longest the opening waits for an old channel list read again (then it goes on behind). */
        const val OPEN_REFRESH_MAX_MS = 20_000L
    }
}
