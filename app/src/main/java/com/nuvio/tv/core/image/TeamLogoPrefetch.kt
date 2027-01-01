package com.nuvio.tv.core.image

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.nuvio.tv.core.network.RctvServers
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/**
 * RCTV (owner, 1 Jan 2027: "los logos que salgan inmediatamente"): the logos of the teams of the
 * account's recorded games and of the day's games, brought to the TV's own storage ahead, one at a
 * time, while Home rests: when a game shows, they're already there. Each once per launch at most,
 * and none that's already kept.
 */
object TeamLogoPrefetch {

    private val done = ConcurrentHashMap.newKeySet<String>()

    suspend fun load(context: Context, urls: List<String>) {
        val loader = SingletonImageLoader.get(context)
        for (url in urls.distinct()) {
            if (done.size >= MAX_PER_LAUNCH || !done.add(url)) continue
            val address = RctvServers.shrunkImage(url, RctvServers.LOGO_SIDE, RctvServers.LOGO_SIDE) ?: url
            val kept = runCatching { loader.diskCache?.openSnapshot(address)?.use { true } }.getOrNull() == true
            if (kept) continue
            loader.execute(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(RctvServers.LOGO_SIDE)
                    // Only to the TV's storage: not kept in memory until something shows it.
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build()
            )
            delay(BETWEEN_MS)
        }
    }

    private const val MAX_PER_LAUNCH = 150
    private const val BETWEEN_MS = 60L
}
