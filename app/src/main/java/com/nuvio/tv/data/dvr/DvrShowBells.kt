package com.nuvio.tv.data.dvr

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV (owner, 17 Dec, the DVR as YouTube TV's): a show page's bell. With it on, the profile is
 * reminded at the top 10, 5 and 2 minutes before the show's next new episode starts (as the games
 * of its Library); the 2 minutes one offers Watch. Kept on this TV, per profile, by the show's rule.
 */
@Singleton
class DvrShowBells @Inject constructor(
    @ApplicationContext context: Context,
    private val profileManager: ProfileManager
) {
    private val prefs = context.getSharedPreferences("rctv_dvr_show_bells", Context.MODE_PRIVATE)
    private val _changes = MutableStateFlow(0)
    /** Goes up each time a bell is turned on or off. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    private fun key(): String = "profile_" + profileManager.activeProfileId.value

    /** The shows (their rules) whose bell is on for the profile on now. */
    fun rules(): Set<String> = prefs.getStringSet(key(), emptySet()).orEmpty()

    fun isOn(ruleId: String): Boolean = ruleId in rules()

    fun toggle(ruleId: String) {
        val now = rules().toMutableSet()
        if (!now.add(ruleId)) now.remove(ruleId)
        prefs.edit().putStringSet(key(), now).apply()
        _changes.value = _changes.value + 1
    }
}
