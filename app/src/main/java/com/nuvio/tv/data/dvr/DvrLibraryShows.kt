package com.nuvio.tv.data.dvr

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.livetv.LiveProgramLibrary
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.ui.screens.livetv.LiveEventLibrary
import com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot
import com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV (owner, 17 Dec 2026: "yo añadí Jesse Watters y no se grabó nada… cualquier cosa que sea un talk
 * show, un news show, deportes, cualquier cosa que yo añada a la librería, automáticamente se graba lo
 * nuevo, como YouTube TV"): a TV show added to the Library from anywhere (its page, a row, Search), not
 * only from the Guide, is recorded every time it airs new, as the Guide's Add to Library does.
 *
 * A show the Library has as a series (TMDB names news and talk shows series: Jesse Watters Primetime)
 * that is a TV show by the Guide's own words or its genres ([DvrRules.isTvShow], the Guide's rule) is
 * looked for in the Guide by its name; its next airing goes to the Library's Events, as from the Guide
 * ([LiveEventLibrary.addProgram]): that records it and follows the show (new episodes only). A real
 * series (NCIS, a reality show) and a movie aren't recorded: they stay in the Library as always.
 * A show not in the Guide yet is looked for again when the Guide changes. Each show once per profile
 * (taking it out of the Library and adding it again does it again).
 */
@Singleton
class DvrLibraryShows @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val guideLoader: LiveTvGuideLoader,
    private val liveEventLibrary: LiveEventLibrary,
    private val cloudDvr: CloudDvr,
    private val profileManager: ProfileManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    @Volatile private var started = false

    @OptIn(FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(
                libraryRepository.libraryItems,
                guideLoader.guide,
                cloudDvr.enabled,
                profileManager.activeProfileId
            ) { items, guide, enabled, profile -> Quad(items, guide, enabled, profile) }
                .debounce(DEBOUNCE_MS)
                .collect { (items, guide, enabled, profile) ->
                    try {
                        reconcile(items, guide, enabled, profile)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w(TAG, "Library shows: ${e.javaClass.simpleName}")
                    }
                }
        }
    }

    private suspend fun reconcile(items: List<LibraryEntry>, guide: LiveGuideSnapshot?, enabled: Boolean, profile: Int) {
        val key = "$KEY_DONE$profile"
        val done = prefs.getStringSet(key, emptySet()).orEmpty()
        val inLibrary = items.filter { it.type.equals("series", true) || it.type.equals("tv", true) }
        // A show taken out of the Library: done with; added again, it's looked at again.
        val kept = done.filterTo(HashSet()) { id -> inLibrary.any { it.id == id } }
        if (kept.size != done.size) prefs.edit().putStringSet(key, kept).apply()
        if (!enabled) return
        val snapshot = guide?.takeIf { !it.isPreview && !it.isLoading && !it.isEpgLoading && it.epgByChannel.isNotEmpty() } ?: return
        // Only what may be a TV show by its own genres (a drama or a comedy isn't looked for at all).
        val pending = inLibrary.filter {
            it.id !in kept && keyOf(it.name).length >= 3 &&
                (it.genres.isEmpty() || DvrRules.isTvShow(it.name, it.genres, it.genres))
        }
        if (pending.isEmpty()) return
        val airings = nextAirings(snapshot, pending.map { keyOf(it.name) }.toSet(), System.currentTimeMillis())
        for (entry in pending) {
            val (channel, program) = airings[keyOf(entry.name)] ?: continue
            val categories = program.categories + listOfNotNull(program.category)
            if (!DvrRules.isTvShow(program.title, categories, entry.genres)) {
                // The Guide says it's a series: never looked for again (it stays in the Library as always).
                kept += entry.id
                prefs.edit().putStringSet(key, HashSet(kept)).apply()
                continue
            }
            val result = liveEventLibrary.addProgram(channel, program)
            if (result != com.nuvio.tv.ui.screens.livetv.LiveEventResult.FAILED) {
                kept += entry.id
                prefs.edit().putStringSet(key, HashSet(kept)).apply()
                android.util.Log.i(TAG, "Library show recorded from the Guide: ${program.title}")
            }
        }
    }

    /**
     * Each wanted show's next airing in the Guide (a new one first), on a channel the Guide shows. The
     * Guide is read once, and only programs whose name holds a wanted one are looked at closely.
     */
    private fun nextAirings(guide: LiveGuideSnapshot, wanted: Set<String>, now: Long): Map<String, Pair<LiveTvChannel, EpgProgram>> {
        val channels = guide.channels.associateBy { it.epgChannelId ?: it.id }
        val found = HashMap<String, MutableList<Pair<LiveTvChannel, EpgProgram>>>()
        for ((channelId, programs) in guide.epgByChannel) {
            val channel = channels[channelId] ?: continue
            for (program in programs) {
                if (program.endMs <= now) continue
                val title = program.title
                if (wanted.none { title.contains(it, ignoreCase = true) }) continue
                val key = keyOf(title)
                if (key in wanted) found.getOrPut(key) { ArrayList() } += channel to program
            }
        }
        return found.mapValues { (_, list) ->
            list.filter { it.second.isNew }.minByOrNull { it.second.startMs } ?: list.minBy { it.second.startMs }
        }
    }

    private fun keyOf(title: String): String = LiveProgramLibrary.cleanTitle(title).lowercase(Locale.ROOT).trim()

    private data class Quad(val items: List<LibraryEntry>, val guide: LiveGuideSnapshot?, val enabled: Boolean, val profile: Int)

    private companion object {
        const val TAG = "DvrLibraryShows"
        const val PREFS = "rctv_dvr_library_shows"
        const val KEY_DONE = "done_"
        const val DEBOUNCE_MS = 5_000L
    }
}
