package com.nuvio.tv.data.dvr

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * RCTV Cloud DVR: where each profile stopped watching each recording (recordings are the
 * account's; how far each profile got is its own). Kept on this TV and, since 22 Dec 2026 (owner:
 * recordings in Continue Watching "en todos los TVs", like series and movies), with the account too:
 * each change waits here as pending until [CloudDvr] sends it, and what the account's other TVs
 * saved comes back through [mergeFromAccount]. A recording is gone in 4 days, and its progress with it.
 */
class DvrProgressStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Where a profile left a recording, and when (this TV's clock, or the account's for another TV's). */
    data class Entry(val recordingId: String, val positionMs: Long, val durationMs: Long, val savedAtMs: Long)

    /** A change not sent to the account yet: where it was left, or cleared ([entry] null). */
    data class Pending(val recordingId: String, val entry: Entry?, val markedAt: Long)

    /** (position, duration) in ms, or null. */
    fun load(profileId: Int, recordingId: String): Pair<Long, Long>? =
        entry(profileId, recordingId)?.let { it.positionMs to it.durationMs }

    fun entry(profileId: Int, recordingId: String): Entry? =
        parse(recordingId, prefs.getString(key(profileId, recordingId), null))

    /** Every recording this profile has a place in. */
    fun entries(profileId: Int): List<Entry> {
        val prefix = keyPrefix(profileId)
        return prefs.all.mapNotNull { (k, v) ->
            if (!k.startsWith(prefix)) null else parse(k.removePrefix(prefix), v as? String)
        }
    }

    fun save(profileId: Int, recordingId: String, positionMs: Long, durationMs: Long) {
        val editor = prefs.edit()
        val finished = durationMs > 0 && positionMs >= durationMs - FINISHED_MARGIN_MS
        if (finished || positionMs < 1_000) {
            editor.remove(key(profileId, recordingId))
        } else {
            editor.putString(key(profileId, recordingId), "$positionMs,$durationMs,${System.currentTimeMillis()}")
        }
        editor.putLong(pendingKey(profileId, recordingId), System.currentTimeMillis())
        // Old ones (the recording was deleted after 4 days) don't pile up.
        val cutoff = System.currentTimeMillis() - KEEP_MS
        prefs.all.forEach { (k, v) ->
            if (k.startsWith(PENDING_PREFIX)) {
                if (((v as? Long) ?: 0L) < cutoff) editor.remove(k)
                return@forEach
            }
            val savedAt = (v as? String)?.split(',')?.getOrNull(2)?.toLongOrNull() ?: return@forEach
            if (savedAt < cutoff) editor.remove(k)
        }
        editor.apply()
        changed()
    }

    /** Taken off Continue Watching: as if it wasn't watched (here, and on the account's other TVs). */
    fun clear(profileId: Int, recordingId: String) {
        prefs.edit()
            .remove(key(profileId, recordingId))
            .putLong(pendingKey(profileId, recordingId), System.currentTimeMillis())
            .apply()
        changed()
    }

    /** What this profile changed that the account doesn't have yet. */
    fun pending(profileId: Int): List<Pending> {
        startSync(profileId)
        val prefix = pendingPrefix(profileId)
        return prefs.all.mapNotNull { (k, v) ->
            if (!k.startsWith(prefix)) return@mapNotNull null
            val id = k.removePrefix(prefix)
            Pending(id, entry(profileId, id), (v as? Long) ?: 0L)
        }
    }

    /** These went to the account: no longer pending (unless changed again meanwhile). */
    fun sent(profileId: Int, sent: List<Pending>) {
        val editor = prefs.edit()
        sent.forEach { p ->
            if (prefs.getLong(pendingKey(profileId, p.recordingId), -1L) == p.markedAt) {
                editor.remove(pendingKey(profileId, p.recordingId))
            }
        }
        editor.apply()
    }

    /**
     * What the account has for this profile (every TV's): taken where it's newer, and what the
     * account no longer has (finished or taken off on another TV, or the recording deleted) is
     * dropped here too. This TV's changes not sent yet stay as they are.
     */
    fun mergeFromAccount(profileId: Int, account: List<Entry>) {
        startSync(profileId)
        val pendingIds = pending(profileId).map { it.recordingId }.toSet()
        val local = entries(profileId).associateBy { it.recordingId }
        val result = DvrProgressMerge.merge(local, pendingIds, account.associateBy { it.recordingId })
        if (result.write.isEmpty() && result.remove.isEmpty()) return
        val editor = prefs.edit()
        result.write.forEach { e ->
            editor.putString(key(profileId, e.recordingId), "${e.positionMs},${e.durationMs},${e.savedAtMs}")
        }
        result.remove.forEach { id -> editor.remove(key(profileId, id)) }
        editor.apply()
        changed()
    }

    /**
     * The first time a profile syncs on this TV, what it already watched here goes to the account
     * (else the first merge would drop it as "not on the account").
     */
    private fun startSync(profileId: Int) {
        val flag = SYNC_STARTED + profileId
        if (prefs.getBoolean(flag, false)) return
        val editor = prefs.edit()
        val now = System.currentTimeMillis()
        val prefix = keyPrefix(profileId)
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { k ->
            editor.putLong(pendingKey(profileId, k.removePrefix(prefix)), now)
        }
        editor.putBoolean(flag, true).apply()
    }

    private fun parse(recordingId: String, raw: String?): Entry? {
        val parts = raw?.split(',') ?: return null
        val position = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val duration = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val savedAt = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        return Entry(recordingId, position, duration, savedAt)
    }

    private fun key(profileId: Int, recordingId: String) = "${keyPrefix(profileId)}$recordingId"
    private fun keyPrefix(profileId: Int) = "p$profileId:"
    private fun pendingKey(profileId: Int, recordingId: String) = "${pendingPrefix(profileId)}$recordingId"
    private fun pendingPrefix(profileId: Int) = "${PENDING_PREFIX}p$profileId:"

    companion object {
        private const val PREFS = "rctv_dvr_progress"
        private const val FINISHED_MARGIN_MS = 60_000L
        private const val KEEP_MS = 7L * 24 * 60 * 60 * 1000
        private const val PENDING_PREFIX = "x:"
        private const val SYNC_STARTED = "sync_started_p"

        private val _changes = MutableStateFlow(0)

        /** Bumps whenever any profile's places change (this TV's or the account's): for the Home. */
        val changes: StateFlow<Int> = _changes.asStateFlow()

        private fun changed() {
            _changes.value = _changes.value + 1
        }
    }
}

/** RCTV: how this TV's places and the account's come together (kept apart to be tested). */
object DvrProgressMerge {
    data class Result(val write: List<DvrProgressStore.Entry>, val remove: List<String>)

    /**
     * [local]: this TV's; [pendingIds]: this TV's changes not sent yet (they win); [account]: the
     * account's. The account's is written here when this TV has none, or an older different one;
     * what the account doesn't have (and isn't pending here) is removed.
     */
    fun merge(
        local: Map<String, DvrProgressStore.Entry>,
        pendingIds: Set<String>,
        account: Map<String, DvrProgressStore.Entry>
    ): Result {
        val write = account.values.filter { theirs ->
            if (theirs.recordingId in pendingIds) return@filter false
            val mine = local[theirs.recordingId] ?: return@filter true
            theirs.savedAtMs > mine.savedAtMs &&
                (theirs.positionMs != mine.positionMs || theirs.durationMs != mine.durationMs)
        }
        val remove = local.keys.filter { it !in account && it !in pendingIds }
        return Result(write, remove)
    }
}
