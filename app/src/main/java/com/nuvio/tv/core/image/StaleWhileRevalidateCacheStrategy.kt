package com.nuvio.tv.core.image

import android.util.Log
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.request.Options
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Stale-while-revalidate [CacheStrategy]:
 * - Fresh cache -> use it.
 * - Stale cache -> serve immediately, revalidate in background.
 * - No cache -> normal network fetch.
 *
 * On background 200 (new image), evicts memory cache and notifies
 * [ImageInvalidationBus] so visible composables reload in-place.
 *
 * RCTV (owner, 1 Jan 2027: "los logos que salgan inmediatamente"): a 200 with the same image isn't a
 * new one. Sites that don't answer "not changed" (ESPN's logos, most channel logos) had theirs thrown
 * away every time they were looked at again, so the next page waited for them on the network. Now
 * it's only dropped when it really changed, and the sports logos aren't asked about again for days.
 */
@OptIn(ExperimentalCoilApi::class)
class StaleWhileRevalidateCacheStrategy(
    private val revalidationClient: () -> OkHttpClient,
    private val imageLoaderProvider: () -> ImageLoader,
) : CacheStrategy {

    companion object {
        private const val TAG = "NuvioSWR"
        private const val REVALIDATION_COOLDOWN_MS = 10L * 60 * 1000 // 10 min
        private val revalidatingUrls = ConcurrentHashMap.newKeySet<String>()
        private val revalidatedAt = ConcurrentHashMap<String, Long>()

        /** RCTV: sports logos and photos hardly ever change: asked about again after this long. */
        internal const val LASTING_MS = 14L * 24 * 60 * 60 * 1000
        /** Up to this big, an image is compared whole; a bigger one of the same size is the same. */
        internal const val COMPARE_MAX_BYTES = 256L * 1024

        /** An image that stays as it is once it's on the TV: ESPN's, and the ones shrunk by rctv-imagenes. */
        internal fun isLasting(url: String): Boolean =
            url.startsWith("https://a.espncdn.com/") || url.startsWith(com.nuvio.tv.core.network.RctvServers.IMAGES + "/")

        /** [fresh] (an answer's image, null when it's too big to read) is the one kept, [keptSize] bytes long. */
        internal fun isSameImage(freshSize: Long, keptSize: Long, fresh: () -> ByteArray?, kept: () -> ByteArray?): Boolean {
            if (keptSize <= 0L || (freshSize >= 0L && freshSize != keptSize)) return false
            if (freshSize > COMPARE_MAX_BYTES) return true
            val bytes = fresh() ?: return false
            return bytes.size.toLong() == keptSize && kept()?.contentEquals(bytes) == true
        }
    }

    private val revalidationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val delegate = CacheControlCacheStrategy()

    override suspend fun read(
        cacheResponse: NetworkResponse,
        networkRequest: NetworkRequest,
        options: Options,
    ): CacheStrategy.ReadResult {
        val delegateResult = delegate.read(cacheResponse, networkRequest, options)
        if (delegateResult.response != null) return delegateResult

        val url = networkRequest.url
        val lastRevalidated = revalidatedAt[url]
        val now = System.currentTimeMillis()
        if (isLasting(url) && now - cacheResponse.responseMillis in 0L..LASTING_MS) {
            return CacheStrategy.ReadResult(cacheResponse)
        }
        if (lastRevalidated == null || (now - lastRevalidated) > REVALIDATION_COOLDOWN_MS) {
            scheduleBackgroundRevalidation(url, cacheResponse)
        }
        return CacheStrategy.ReadResult(cacheResponse)
    }

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult {
        return delegate.write(cacheResponse, networkRequest, networkResponse, options)
    }

    private fun scheduleBackgroundRevalidation(url: String, cachedResponse: NetworkResponse) {
        if (!revalidatingUrls.add(url)) return

        revalidationScope.launch {
            try {
                val client = revalidationClient()
                val requestBuilder = Request.Builder().url(url)
                cachedResponse.headers["etag"]?.let {
                    requestBuilder.addHeader("If-None-Match", it)
                }
                cachedResponse.headers["last-modified"]?.let {
                    requestBuilder.addHeader("If-Modified-Since", it)
                }

                val response = client.newCall(requestBuilder.build()).execute()
                try {
                    when (response.code) {
                        304 -> { /* unchanged */ }
                        in 200..299 -> if (!isTheOneKept(url, response)) {
                            evictFromDiskCache(url)
                            ImageInvalidationBus.notifyInvalidated(url)
                        }
                        else -> Log.w(TAG, "Revalidation ${response.code}: ${url.take(80)}")
                    }
                } finally {
                    response.close()
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    Log.w(TAG, "Revalidation error: ${url.take(80)} - ${e.message}")
                }
            } finally {
                revalidatingUrls.remove(url)
                revalidatedAt[url] = System.currentTimeMillis()
            }
        }
    }

    /** RCTV: the answer is the same image the TV already has. */
    private fun isTheOneKept(url: String, response: okhttp3.Response): Boolean = try {
        val diskCache = imageLoaderProvider().diskCache
        val body = response.body
        if (diskCache == null || body == null) false else diskCache.openSnapshot(url)?.use { kept ->
            isSameImage(
                freshSize = body.contentLength(),
                keptSize = diskCache.fileSystem.metadataOrNull(kept.data)?.size ?: 0L,
                fresh = {
                    val source = body.source()
                    // One byte more than the most compared says it's bigger.
                    if (source.request(COMPARE_MAX_BYTES + 1)) null else source.readByteArray()
                },
                kept = { diskCache.fileSystem.read(kept.data) { readByteArray() } }
            )
        } ?: false
    } catch (e: Exception) {
        false
    }

    private fun evictFromMemoryCache(url: String) {
        try {
            val memoryCache = imageLoaderProvider().memoryCache ?: return
            memoryCache.keys
                .filter { it.key.contains(url) }
                .forEach { memoryCache.remove(it) }
        } catch (_: Exception) { }
    }

    private fun evictFromDiskCache(url: String) {
        try {
            val diskCache = imageLoaderProvider().diskCache ?: return
            diskCache.openSnapshot(url)?.use { diskCache.remove(url) }
        } catch (_: Exception) { }
    }

}
