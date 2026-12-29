package com.nuvio.tv.core.rctvcontrol

import com.nuvio.tv.core.plugin.PluginManager
import com.nuvio.tv.core.profile.ProfileManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV Control (owner, 29 Dec 2026: "los plugins los pongo yo en el website"): the account's plugins,
 * only from the website. While the website sets them, the TV keeps exactly its plugin repositories
 * (every other one goes, also when the account has none) with only the plugins turned on there; new
 * plugins a repository brings stay off until they're turned on on the website. Before the website
 * sets them (an older server), the TV keeps its own. Links are never logged.
 */
@Singleton
class RctvManagedPlugins @Inject constructor(
    private val managed: RctvManagedServices,
    private val profileManager: ProfileManager,
    private val pluginManager: PluginManager
) {
    /** The website sets the account's plugins (the TV's own Plugins screen isn't offered then). */
    val setByWebsite: Flow<Boolean> = managed.services.map { it.plugins != null }.distinctUntilChanged()

    /** Keeps the TV's plugins as the website says while the app is open (run it from the screen's lifecycle). */
    suspend fun run() {
        combine(
            managed.services.map { it.plugins }.distinctUntilChanged(),
            profileManager.activeProfileId
        ) { plugins, profileId -> plugins to profileId }
            .collectLatest { (plugins, _) ->
                if (plugins == null) return@collectLatest
                try {
                    pluginManager.applyAccountPlugins(plugins)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Tried again the next time the website's plugins or the profile change.
                }
            }
    }
}
