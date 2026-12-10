package com.nuvio.tv.core.rctvcontrol

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV (owner's design), "Customize your experience": the profiles of this TV that already went
 * through it (finished or skipped), so it shows only the first time a profile opens on the TV.
 * A profile created or deleted here starts over ([forget]).
 *
 * RCTV (owner): Finish counts for the profile everywhere (it follows the account, so another TV of
 * the account doesn't show it again); Skip for now counts only on this TV, so the profile's owner
 * still gets it the first time it opens on their own TV.
 */
@Singleton
class RctvCustomizeStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    private val _done = MutableStateFlow<Set<Int>?>(null)

    /** The profiles that went through it; null until read from the TV (a moment after the app opens). */
    val done: StateFlow<Set<Int>?> = _done.asStateFlow()

    /** Finished on this TV since the app opened (right even before it's written). */
    private val finishedNow = MutableStateFlow<Set<Int>>(emptySet())

    init {
        scope.launch {
            val saved = synchronized(lock) { read(KEY_DONE) + read(KEY_SKIPPED) }
            _done.update { (it ?: emptySet()) + saved }
        }
    }

    /** The profile finished it (here, or on another TV of the account): not shown again anywhere. */
    fun markDone(profileId: Int) {
        finishedNow.update { it + profileId }
        _done.update { (it ?: emptySet()) + profileId }
        scope.launch { synchronized(lock) { write(KEY_DONE, read(KEY_DONE) + profileId) } }
    }

    /** Skip for now: not shown again on this TV only (it doesn't go to the account). */
    fun markSkipped(profileId: Int) {
        _done.update { (it ?: emptySet()) + profileId }
        scope.launch { synchronized(lock) { write(KEY_SKIPPED, read(KEY_SKIPPED) + profileId) } }
    }

    /**
     * The profile finished it (read from the TV itself): what follows the account. A skip on this
     * TV isn't counted, so it still shows on the profile's other TVs.
     */
    fun isDone(profileId: Int): Boolean =
        profileId in finishedNow.value || synchronized(lock) { profileId in read(KEY_DONE) }

    /** A new profile in this place (or the old one deleted): it shows again the first time it opens. */
    fun forget(profileId: Int) {
        finishedNow.update { it - profileId }
        _done.update { it?.minus(profileId) }
        scope.launch {
            synchronized(lock) {
                write(KEY_DONE, read(KEY_DONE) - profileId)
                write(KEY_SKIPPED, read(KEY_SKIPPED) - profileId)
            }
        }
    }

    /**
     * RCTV (owner): the networks [profileId] picked on the Networks page (their keys), waiting for
     * "Creating Your Experience" to find each one's channel in the Guide.
     */
    fun pendingNetworks(profileId: Int): List<String> = synchronized(lock) {
        prefs.getString(networksKey(profileId), null)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
    }

    /** Keeps [keys] for [profileId] until they're linked (empty: nothing waiting). */
    fun setPendingNetworks(profileId: Int, keys: List<String>) {
        synchronized(lock) {
            val editor = prefs.edit()
            if (keys.isEmpty()) editor.remove(networksKey(profileId)) else editor.putString(networksKey(profileId), keys.joinToString(","))
            editor.apply()
        }
    }

    private fun networksKey(profileId: Int) = "$KEY_NETWORKS_PREFIX$profileId"

    private fun read(key: String): Set<Int> =
        prefs.getStringSet(key, null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()

    private fun write(key: String, ids: Set<Int>) {
        prefs.edit().putStringSet(key, ids.mapTo(HashSet()) { it.toString() }).apply()
    }

    private companion object {
        const val PREFS_NAME = "rctv_customize"
        /** Finished (or, before Skip stayed on its TV, skipped): follows the account. */
        const val KEY_DONE = "done_profiles"
        /** Skipped on this TV only. */
        const val KEY_SKIPPED = "skipped_profiles"
        const val KEY_NETWORKS_PREFIX = "networks_"
    }
}
