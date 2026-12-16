package com.nuvio.tv.core.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nuvio.tv.data.dvr.DvrPictureSet
import com.nuvio.tv.data.dvr.DvrPictureTile
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What a recording's timeline has at a moment: its picture, or none yet; [available] false: no pictures at all. */
data class DvrPictureAnswer(val image: ImageBitmap?, val available: Boolean)

/**
 * RCTV Cloud DVR (owner: "el thumbnail como el Seekr que tenemos en las películas"): the picture of a
 * moment of the account's recording, for the window over the timeline (the live TV player while it
 * records, the recordings' player once it ended). The recorder makes them as it records (one every
 * 10 seconds, 30 to a sheet); `dvr-play` gives their signed addresses with the recording's own
 * permission. As Seekr's: only that tile of its sheet is read, a few sheets and pictures are kept
 * (about 4 MB at most), and nothing is logged (the play address carries the recording's permission).
 */
@Singleton
class DvrPictureLoader @Inject constructor(okHttpClient: OkHttpClient) {

    private class Sheet(val bytes: ByteArray, val countWhenRead: Int)

    private val http = okHttpClient.newBuilder().callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS).build()

    private val sets = HashMap<String, DvrPictureSet>()
    /** When each recording's list was last asked for (whatever it answered). */
    private val askedAt = HashMap<String, Long>()
    /** Recordings that have no pictures (made before the recorder had them): asked again after a while. */
    private val noneUntil = HashMap<String, Long>()
    private val sheets = object : LinkedHashMap<String, Sheet>(MAX_SHEETS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Sheet>?): Boolean = size > MAX_SHEETS
    }
    private val tiles = object : LinkedHashMap<String, ImageBitmap>(MAX_TILES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > MAX_TILES
    }
    private val lock = Any()

    /**
     * The picture at [positionMs] of the recording [recordingId] (played from [playUrl], its
     * `dvr-play` address). Never throws.
     */
    suspend fun pictureAt(recordingId: String, playUrl: String, positionMs: Long): DvrPictureAnswer =
        withContext(Dispatchers.IO) {
            try {
                val set = currentSet(recordingId, playUrl, positionMs)
                    ?: return@withContext DvrPictureAnswer(null, available = !isNone(recordingId))
                if (set.count <= 0 && set.done) return@withContext DvrPictureAnswer(null, available = false)
                val tile = set.tileAt(positionMs) ?: return@withContext DvrPictureAnswer(null, available = true)
                DvrPictureAnswer(picture(recordingId, set, tile), available = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DvrPictureAnswer(null, available = true)
            }
        }

    /** Recording [recordingId] was found to have no pictures (lately). */
    fun isNone(recordingId: String): Boolean = synchronized(lock) {
        (noneUntil[recordingId] ?: 0L) > System.currentTimeMillis()
    }

    private fun currentSet(recordingId: String, playUrl: String, positionMs: Long): DvrPictureSet? {
        val now = System.currentTimeMillis()
        val (known, asked, none) = synchronized(lock) {
            Triple(sets[recordingId], askedAt[recordingId] ?: 0L, (noneUntil[recordingId] ?: 0L) > now)
        }
        if (none) return null
        val stale = known == null || now - known.loadedAtMs > DvrPictureSet.KEEP_MS ||
            (known.isBehind(positionMs) && now - asked > BEHIND_RETRY_MS)
        if (!stale || now - asked < MIN_ASK_MS) return known
        val address = DvrPictureSet.addressFor(playUrl) ?: return known
        synchronized(lock) { askedAt[recordingId] = now }
        val request = Request.Builder().url(address).get().build()
        val fresh: DvrPictureSet? = http.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> {
                    val text = response.body?.let { body ->
                        if (body.contentLength() > MAX_LIST_BYTES) null else body.string().takeIf { it.length <= MAX_LIST_BYTES }
                    }
                    DvrPictureSet.parse(text, now)
                }
                // Not there: a recording from before the recorder made pictures (or none made yet).
                response.code == 404 -> {
                    if (known == null) synchronized(lock) { noneUntil[recordingId] = now + NONE_RETRY_MS }
                    null
                }
                else -> null
            }
        }
        if (fresh != null) synchronized(lock) { sets[recordingId] = fresh }
        return fresh ?: known
    }

    private fun picture(recordingId: String, set: DvrPictureSet, tile: DvrPictureTile): ImageBitmap? {
        val tileKey = "$recordingId#${tile.index}"
        synchronized(lock) { tiles[tileKey] }?.let { return it }
        val sheetKey = "$recordingId#${tile.sheet}"
        // A sheet read while it was still being filled doesn't have the pictures made after.
        val sheet = synchronized(lock) { sheets[sheetKey] }?.takeIf { tile.index < it.countWhenRead }
            ?: download(tile.sheetUrl)?.let { Sheet(it, set.count) }?.also { read -> synchronized(lock) { sheets[sheetKey] = read } }
            ?: return null
        if (tile.index >= sheet.countWhenRead) return null
        val picture = decodeTile(sheet.bytes, tile)?.asImageBitmap() ?: return null
        synchronized(lock) { tiles[tileKey] = picture }
        return picture
    }

    private fun decodeTile(bytes: ByteArray, tile: DvrPictureTile): Bitmap? {
        val decoder = if (Build.VERSION.SDK_INT >= 31) {
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
        } ?: return null
        return try {
            val right = (tile.x + tile.w).coerceAtMost(decoder.width)
            val bottom = (tile.y + tile.h).coerceAtMost(decoder.height)
            if (tile.x < 0 || tile.y < 0 || right <= tile.x || bottom <= tile.y) return null
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            decoder.decodeRegion(Rect(tile.x, tile.y, right, bottom), options)
        } finally {
            decoder.recycle()
        }
    }

    /** A signed sheet's bytes (no key goes with it), at most [MAX_SHEET_BYTES]; null when it can't be read. */
    private fun download(url: String): ByteArray? {
        val request = Request.Builder().url(url).get().build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            if (body.contentLength() > MAX_SHEET_BYTES) return null
            val source = body.source()
            if (source.request(MAX_SHEET_BYTES + 1)) return null
            return source.readByteArray()
        }
    }

    /** The player closed: the pictures are let go (the lists stay, they're small). */
    fun trim() {
        synchronized(lock) {
            sheets.clear()
            tiles.clear()
        }
    }

    private companion object {
        const val CALL_TIMEOUT_S = 12L
        const val MAX_SHEETS = 4
        const val MAX_TILES = 32
        const val MAX_LIST_BYTES = 256 * 1024
        const val MAX_SHEET_BYTES = 4L * 1024 * 1024
        /** A list is never asked for more often than this. */
        const val MIN_ASK_MS = 5_000L
        /** Still being recorded and moved past what's made: its list is asked for again after this. */
        const val BEHIND_RETRY_MS = 30_000L
        /** A recording without pictures isn't asked about again for this long. */
        const val NONE_RETRY_MS = 2L * 60 * 1000
    }
}

/** RCTV Cloud DVR: the recordings' pictures for the player's preview window (which isn't made by Hilt). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface DvrPictureEntryPoint {
    fun dvrPictureLoader(): DvrPictureLoader
}
