package com.nuvio.tv.core.cloud

import android.util.Log
import com.nuvio.tv.core.debrid.DebridProviders
import com.nuvio.tv.data.local.DebridSettingsDataStore
import com.nuvio.tv.data.remote.api.RealDebridApi
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * RCTV (owner, 22 Dec 2026: "si el contenido existe en mi nube de Real-Debrid, TorBox o Premiumize,
 * RCTV tiene que encontrarlo, escoger el archivo correcto y ponerlo"): the movie or episode among the
 * files the account already has in its debrid clouds, as a source ready to play, beside the servers'.
 *
 * Each service on its own (one that fails or is slow never stops the others): its list is read again
 * when it's more than [LIST_KEEP_MS] old (something just added is found without restarting the app),
 * the files are matched by [CloudTitleMatcher], and only the best one of each service gets its playing
 * address. Shown under the app's own name, never the service's.
 */
@Singleton
class CloudTitleSources @Inject constructor(
    private val dataStore: DebridSettingsDataStore,
    private val torbox: TorboxCloudLibraryProviderApi,
    private val premiumize: PremiumizeCloudLibraryProviderApi,
    private val realDebridApi: RealDebridApi
) {
    private class Kept<T>(val atMs: Long, val value: T)

    private val torboxLists = ConcurrentHashMap<String, Kept<List<CloudLibraryItem>>>()
    private val premiumizeLists = ConcurrentHashMap<String, Kept<List<CloudLibraryItem>>>()
    private val realDebridLists = ConcurrentHashMap<String, Kept<List<RealDebridTorrent>>>()

    private data class RealDebridTorrent(val id: String, val name: String)

    private data class Found(val name: String, val sizeBytes: Long?, val url: String)

    /** The account has a debrid service whose cloud can be looked in. */
    suspend fun hasAnyCloud(): Boolean {
        val settings = dataStore.settings.first()
        return listOf(DebridProviders.TORBOX_ID, DebridProviders.PREMIUMIZE_ID, DebridProviders.REAL_DEBRID_ID)
            .any { settings.apiKeyFor(it).isNotBlank() }
    }

    /** The wanted movie or episode in the account's clouds (empty: none has it). */
    suspend fun find(wanted: CloudTitleMatcher.Wanted): List<Stream> {
        if (wanted.keys.isEmpty()) return emptyList()
        val settings = dataStore.settings.first()
        val torboxKey = settings.apiKeyFor(DebridProviders.TORBOX_ID).trim()
        val premiumizeKey = settings.apiKeyFor(DebridProviders.PREMIUMIZE_ID).trim()
        val realDebridKey = settings.apiKeyFor(DebridProviders.REAL_DEBRID_ID).trim()
        val found = coroutineScope {
            listOf(
                async { if (torboxKey.isBlank()) null else safely("TB") { fromTorbox(torboxKey, wanted) } },
                async { if (premiumizeKey.isBlank()) null else safely("PM") { fromPremiumize(premiumizeKey, wanted) } },
                async { if (realDebridKey.isBlank()) null else safely("RD") { fromRealDebrid(realDebridKey, wanted) } }
            ).awaitAll()
        }.filterNotNull()
        return found.distinctBy { it.url }.map { it.toStream() }
    }

    private suspend fun safely(service: String, block: suspend () -> Found?): Found? = try {
        withTimeoutOrNull(SERVICE_WAIT_MS) { block() }.also {
            if (it == null) Log.i(TAG, "$service: nothing in the cloud for this title")
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.w(TAG, "$service: the cloud couldn't be read (${e.javaClass.simpleName})")
        null
    }

    // ------------------------------------------------------------------ TorBox and Premiumize

    private suspend fun fromTorbox(key: String, wanted: CloudTitleMatcher.Wanted): Found? {
        val items = kept(torboxLists, key) { torbox.listItems(key).getOrThrow() }
        val (item, file) = best(items, wanted) ?: return null
        val played = torbox.resolvePlayback(key, item, file) as? CloudLibraryPlaybackResult.Success ?: return null
        return Found(played.filename ?: file.name, played.videoSizeBytes ?: file.sizeBytes, played.url)
    }

    private suspend fun fromPremiumize(key: String, wanted: CloudTitleMatcher.Wanted): Found? {
        val items = kept(premiumizeLists, key) { premiumize.listItems(key).getOrThrow() }
        val (item, file) = best(items, wanted) ?: return null
        val played = premiumize.resolvePlayback(key, item, file) as? CloudLibraryPlaybackResult.Success ?: return null
        return Found(played.filename ?: file.name, played.videoSizeBytes ?: file.sizeBytes, played.url)
    }

    /** The biggest of the files that are the wanted one (the best copy, never a sample). */
    private fun best(items: List<CloudLibraryItem>, wanted: CloudTitleMatcher.Wanted): Pair<CloudLibraryItem, CloudLibraryFile>? =
        items.asSequence()
            .filter { CloudTitleMatcher.mayHold(it.name, wanted) || it.files.any { f -> CloudTitleMatcher.isTheOne(it.name, f.name, wanted) } }
            .flatMap { item -> item.playableFiles.asSequence().filter { CloudTitleMatcher.isTheOne(item.name, it.name, wanted) }.map { item to it } }
            .maxByOrNull { (_, file) -> file.sizeBytes ?: 0L }

    // ------------------------------------------------------------------ Real-Debrid

    private suspend fun fromRealDebrid(key: String, wanted: CloudTitleMatcher.Wanted): Found? {
        val authorization = "Bearer $key"
        val torrents = kept(realDebridLists, key) {
            val response = realDebridApi.listTorrents(authorization)
            if (response.code() == 204) return@kept emptyList()
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code()}")
            response.body().orEmpty()
                .filter { it.status.equals("downloaded", ignoreCase = true) && !it.id.isNullOrBlank() }
                .map { RealDebridTorrent(it.id!!, it.filename.orEmpty()) }
        }
        // Only the torrents named for the title are opened (a few at most).
        val named = torrents.filter { CloudTitleMatcher.mayHold(it.name, wanted) || CloudTitleMatcher.isTheOne(it.name, it.name, wanted) }
            .take(MAX_REAL_DEBRID_OPENED)
        var best: Triple<String, String, Long?>? = null // link, file name, size
        for (torrent in named) {
            val info = realDebridApi.getTorrentInfo(authorization, torrent.id).body() ?: continue
            val links = info.links.orEmpty()
            // A torrent's links are its chosen files', in order.
            info.files.orEmpty().filter { it.selected == 1 }.forEachIndexed { index, file ->
                val link = links.getOrNull(index) ?: return@forEachIndexed
                val path = file.path.orEmpty().trimStart('/')
                if (CloudTitleMatcher.isTheOne(info.filename ?: torrent.name, path, wanted) &&
                    (file.bytes ?: 0L) > (best?.third ?: -1L)
                ) {
                    best = Triple(link, file.displayName(), file.bytes)
                }
            }
        }
        val (link, name, size) = best ?: return null
        val unrestricted = realDebridApi.unrestrictLink(authorization, link).body() ?: return null
        val url = unrestricted.download?.takeIf { it.isNotBlank() } ?: return null
        return Found(unrestricted.filename ?: name, unrestricted.filesize ?: size, url)
    }

    // ------------------------------------------------------------------ shared

    private suspend fun <T> kept(
        lists: ConcurrentHashMap<String, Kept<T>>,
        key: String,
        read: suspend () -> T
    ): T {
        val id = fingerprint(key)
        val now = System.currentTimeMillis()
        lists[id]?.takeIf { now - it.atMs < LIST_KEEP_MS }?.let { return it.value }
        return read().also { lists[id] = Kept(now, it) }
    }

    /** The service's key is never kept as is (not even in memory as a map's key). */
    private fun fingerprint(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun Found.toStream(): Stream {
        val quality = qualityOf(name)
        return Stream(
            // "⚡": ready at once (the Smart Scraper reads it as cached).
            name = "$SOURCE_NAME ⚡ ${quality ?: ""}".trim(),
            title = name,
            description = sizeBytes?.takeIf { it > 0 }?.let { "%.2f GB".format(it / 1_073_741_824.0) },
            url = url,
            ytId = null,
            infoHash = null,
            fileIdx = null,
            externalUrl = null,
            behaviorHints = StreamBehaviorHints(
                notWebReady = null,
                bingeGroup = null,
                countryWhitelist = null,
                proxyHeaders = null,
                videoSize = sizeBytes,
                filename = name
            ),
            addonName = SOURCE_NAME,
            addonLogo = null,
            quality = quality,
            qualityValue = when (quality) {
                "4K" -> 2160
                "1080p" -> 1080
                "720p" -> 720
                "480p" -> 480
                else -> -1
            }
        )
    }

    private fun qualityOf(name: String): String? {
        val text = CloudTitleMatcher.key(name)
        return when {
            Regex("\\b(2160p|4k|uhd)\\b").containsMatchIn(text) -> "4K"
            Regex("\\b1080p\\b").containsMatchIn(text) -> "1080p"
            Regex("\\b720p\\b").containsMatchIn(text) -> "720p"
            Regex("\\b(480p|576p|sd)\\b").containsMatchIn(text) -> "480p"
            else -> null
        }
    }

    companion object {
        /** The app's own name: the services' are never shown. */
        const val SOURCE_NAME = "RCTV"
        private const val TAG = "CloudTitleSources"
        private const val LIST_KEEP_MS = 90_000L
        private const val SERVICE_WAIT_MS = 8_000L
        private const val MAX_REAL_DEBRID_OPENED = 4
    }
}
