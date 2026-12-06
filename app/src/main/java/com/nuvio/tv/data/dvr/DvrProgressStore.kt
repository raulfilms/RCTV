package com.nuvio.tv.data.dvr

import android.content.Context

/**
 * RCTV Cloud DVR: where each profile stopped watching each recording (recordings are the
 * account's; how far each profile got is its own). Kept on this TV only, and never in Continue
 * Watching: a recording is gone in 4 days.
 */
class DvrProgressStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** (position, duration) in ms, or null. */
    fun load(profileId: Int, recordingId: String): Pair<Long, Long>? {
        val raw = prefs.getString(key(profileId, recordingId), null) ?: return null
        val parts = raw.split(',')
        val position = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val duration = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        return position to duration
    }

    fun save(profileId: Int, recordingId: String, positionMs: Long, durationMs: Long) {
        val editor = prefs.edit()
        val finished = durationMs > 0 && positionMs >= durationMs - FINISHED_MARGIN_MS
        if (finished || positionMs < 1_000) {
            editor.remove(key(profileId, recordingId))
        } else {
            editor.putString(key(profileId, recordingId), "$positionMs,$durationMs,${System.currentTimeMillis()}")
        }
        // Old ones (the recording was deleted after 4 days) don't pile up.
        val cutoff = System.currentTimeMillis() - KEEP_MS
        prefs.all.forEach { (k, v) ->
            val savedAt = (v as? String)?.split(',')?.getOrNull(2)?.toLongOrNull() ?: return@forEach
            if (savedAt < cutoff) editor.remove(k)
        }
        editor.apply()
    }

    private fun key(profileId: Int, recordingId: String) = "p$profileId:$recordingId"

    private companion object {
        const val PREFS = "rctv_dvr_progress"
        const val FINISHED_MARGIN_MS = 60_000L
        const val KEEP_MS = 7L * 24 * 60 * 60 * 1000
    }
}
