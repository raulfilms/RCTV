package com.nuvio.tv.data.dvr

import org.json.JSONObject

/**
 * RCTV Cloud DVR (owner: "si hay un programa que está grabado, me vas a poner el thumbnail como el
 * Seekr que tenemos en las películas"): a recording's timeline pictures, made by the account's
 * recorder while it records (recorder pictures.py) and given by `dvr-play` with the recording's own
 * permission (its play address + "&pictures=1"). One picture every [everyMs] of the recording, laid
 * [cols] by [rows] on each sheet, row by row; [count] are made so far ([done]: the recording ended).
 */
data class DvrPictureSet(
    val everyMs: Long,
    val width: Int,
    val height: Int,
    val cols: Int,
    val rows: Int,
    val count: Int,
    val done: Boolean,
    val sheets: List<String>,
    val loadedAtMs: Long
) {
    private val perSheet: Int get() = cols * rows

    /**
     * The picture nearest [positionMs] of the recording (ms from its first second, as its player
     * counts), or null when that moment has none yet (still being recorded and not made yet).
     */
    fun tileAt(positionMs: Long): DvrPictureTile? {
        if (count <= 0) return null
        val nearest = (positionMs.coerceAtLeast(0L) + everyMs / 2) / everyMs
        // Past the last one made: the last one, only when it's the moment right after it.
        val index = when {
            nearest < count -> nearest.toInt()
            nearest == count.toLong() -> count - 1
            else -> return null
        }
        val sheet = index / perSheet
        val place = index % perSheet
        val url = sheets.getOrNull(sheet) ?: return null
        return DvrPictureTile(
            index = index,
            sheet = sheet,
            sheetUrl = url,
            x = (place % cols) * width,
            y = (place / cols) * height,
            w = width,
            h = height
        )
    }

    /** Still being recorded and [positionMs] is past what's made: asking again may have it now. */
    fun isBehind(positionMs: Long): Boolean = !done && tileAt(positionMs) == null

    companion object {
        /** The sheets' addresses are signed for 12 hours: the list is asked for again well before. */
        const val KEEP_MS = 6L * 60 * 60 * 1000

        /** `dvr-play`'s answer, checked (sizes the recorder makes, https sheets only); null otherwise. */
        fun parse(text: String?, nowMs: Long): DvrPictureSet? = runCatching {
            val o = JSONObject(text.orEmpty())
            fun whole(key: String, min: Int, max: Int): Int? =
                o.opt(key).let { it as? Number }?.takeIf { it.toDouble() == it.toInt().toDouble() }?.toInt()
                    ?.takeIf { it in min..max }
            val every = whole("every", 1, 600) ?: return null
            val width = whole("w", 16, 1920) ?: return null
            val height = whole("h", 16, 1080) ?: return null
            val cols = whole("cols", 1, 20) ?: return null
            val rows = whole("rows", 1, 20) ?: return null
            val count = whole("count", 0, 20000) ?: return null
            val array = o.optJSONArray("sheets") ?: return null
            val sheets = (0 until array.length()).map { array.optString(it) }
            if (sheets.any { !it.startsWith("https://") }) return null
            if (sheets.size < (count + cols * rows - 1) / (cols * rows)) return null
            DvrPictureSet(
                everyMs = every * 1000L,
                width = width,
                height = height,
                cols = cols,
                rows = rows,
                count = count,
                done = o.optBoolean("done", false),
                sheets = sheets,
                loadedAtMs = nowMs
            )
        }.getOrNull()

        /** The pictures' address for a recording's play address (`…/dvr-play?t=…`); null for any other. */
        fun addressFor(playUrl: String?): String? =
            playUrl?.takeIf { it.startsWith("https://") && "/dvr-play?t=" in it && "&pictures=" !in it }
                ?.let { "$it&pictures=1" }
    }
}

/** Where one picture is: a [w]×[h] tile at [x],[y] of sheet [sheet]. */
data class DvrPictureTile(
    val index: Int,
    val sheet: Int,
    val sheetUrl: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int
)
