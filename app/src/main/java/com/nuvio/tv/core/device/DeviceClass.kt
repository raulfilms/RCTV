package com.nuvio.tv.core.device

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.os.Build

/**
 * RCTV (owner, 16 Dec, after Arleen's and his TCL TVs closed the app): what kind of Android TV this is.
 *
 * - A streaming box (Mi Box, Shield, onn, Chromecast, Fire TV) keeps everything as it is.
 * - A TV set with little memory (TCL and the like: about 3 GB or less) keeps a lighter Live TV guide
 *   (owner: "solamente en televisores TCL o televisores con pocas memorias ... las cajitas ... todo se
 *   guarda como está").
 * - A TV whose video is decoded by Realtek's chip (Arleen's TCL) can't draw a playing video inside a
 *   page: the Now Playing bar stayed black there, and its picture closed the app (the TV's graphics
 *   driver failed reading the chip's frames, Sentry RCTV-TV-V).
 */
object DeviceClass {

    private const val LOW_MEMORY_BYTES = 3_300_000_000L

    private val boxMakers = setOf("nvidia", "amazon")
    private val boxModels = listOf(
        Regex("mi ?box"), Regex("shield"), Regex("\\bonn\\b"), Regex("chromecast"),
        Regex("google tv streamer"), Regex("^aft"), Regex("fire ?tv")
    )

    /** A streaming box, by its maker and model (pure). */
    fun isStreamingBox(manufacturer: String?, model: String?, device: String?): Boolean {
        val maker = manufacturer.orEmpty().trim().lowercase()
        if (maker in boxMakers || maker == "onn" || maker == "onn.") return true
        val names = listOf(model, device).map { it.orEmpty().trim().lowercase() }
        return names.any { name -> name.isNotEmpty() && boxModels.any { it.containsMatchIn(name) } }
    }

    /** A TV set (not a box) with about 3 GB of memory or less (pure). */
    fun isLowMemoryTv(manufacturer: String?, model: String?, device: String?, totalMemoryBytes: Long): Boolean =
        !isStreamingBox(manufacturer, model, device) && totalMemoryBytes in 1..LOW_MEMORY_BYTES

    @Volatile private var lowMemoryTv: Boolean? = null
    @Volatile private var realtekVideo: Boolean? = null

    /** This TV is a TV set with little memory (TCL and the like); a box never is. */
    fun isLowMemoryTv(context: Context): Boolean = lowMemoryTv ?: runCatching {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        isLowMemoryTv(Build.MANUFACTURER, Build.MODEL, Build.DEVICE, info.totalMem)
    }.getOrDefault(false).also { lowMemoryTv = it }

    /** A playing video can be drawn inside a page (the Now Playing bar): false on Realtek's video chip. */
    fun drawsVideoInPages(): Boolean = !(realtekVideo ?: runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.startsWith("video/") } &&
                info.name.lowercase().let { it.startsWith("omx.realtek") || it.startsWith("omx.rtk") || it.startsWith("c2.rtk") }
        }
    }.getOrDefault(false).also { realtekVideo = it })
}
