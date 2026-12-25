package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

private const val DELIMITER = "\u0001"

/** Per-profile "My Sports" / "My Teams" favorites for the Sports screen. */
@Singleton
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SportsPreferencesDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        private const val FEATURE = "sports"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun store(profileId: Int = profileManager.activeProfileId.value) =
        factory.get(profileId, FEATURE)

    private val favoriteSportsKey = stringPreferencesKey("sports_favorite_sports")
    private val favoriteTeamIdsKey = stringPreferencesKey("sports_favorite_team_ids")
    /** RCTV redesign (owner: "Notify Me" on a team's page): the teams whose games this profile is told of. */
    private val notifyTeamKeysKey = stringPreferencesKey("sports_notify_team_keys")

    val favoriteSports: StateFlow<Set<String>> = profileManager.activeProfileId.flatMapLatest { pid ->
        factory.get(pid, FEATURE).data.map { prefs -> prefs[favoriteSportsKey]?.toSet() ?: emptySet() }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    val favoriteTeamIds: StateFlow<Set<String>> = profileManager.activeProfileId.flatMapLatest { pid ->
        factory.get(pid, FEATURE).data.map { prefs -> prefs[favoriteTeamIdsKey]?.toSet() ?: emptySet() }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /**
     * RCTV redesign (owner, team page "Notify Me"): the teams ("football:nfl/18", the league always:
     * [com.nuvio.tv.ui.screens.sports.TeamGameAlerts.keyOf]) whose games show a notice on the TV 15
     * minutes before they start and when they start.
     */
    val notifyTeamKeys: StateFlow<Set<String>> = profileManager.activeProfileId.flatMapLatest { pid ->
        factory.get(pid, FEATURE).data.map { prefs -> prefs[notifyTeamKeysKey]?.toSet() ?: emptySet() }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    suspend fun toggleNotifyTeam(teamKey: String) {
        store().edit { prefs ->
            val current = prefs[notifyTeamKeysKey]?.toSet() ?: emptySet()
            prefs[notifyTeamKeysKey] = (if (teamKey in current) current - teamKey else current + teamKey).serialize()
        }
    }

    /**
     * RCTV: [profileId]'s My Teams as its store has them now (not a list still loading); null when
     * the store can't be read.
     */
    suspend fun favoriteTeamIdsOf(profileId: Int): Set<String>? = runCatching {
        factory.get(profileId, FEATURE).data.first()[favoriteTeamIdsKey]?.toSet() ?: emptySet()
    }.getOrNull()

    private fun String.toSet(): Set<String> = split(DELIMITER).filter { it.isNotBlank() }.toSet()
    private fun Set<String>.serialize(): String = joinToString(DELIMITER)

    suspend fun toggleFavoriteSport(sportName: String) {
        store().edit { prefs ->
            val current = prefs[favoriteSportsKey]?.toSet() ?: emptySet()
            val updated = if (sportName in current) current - sportName else current + sportName
            prefs[favoriteSportsKey] = updated.serialize()
        }
    }

    /**
     * A team in or out of "My Teams". [teamKey] is the team with its league
     * ([com.nuvio.tv.domain.model.SportsTeamKey]): a number alone is a different team in another league.
     */
    suspend fun toggleFavoriteTeam(teamKey: String) {
        store().edit { prefs ->
            val current = prefs[favoriteTeamIdsKey]?.toSet() ?: emptySet()
            // Saved before teams had their league: the number alone counts as this team too.
            val legacy = com.nuvio.tv.domain.model.SportsTeamKey.teamIdOf(teamKey)
            val isFavorite = teamKey in current || legacy in current
            val updated = if (isFavorite) current - teamKey - legacy else current + teamKey
            prefs[favoriteTeamIdsKey] = updated.serialize()
        }
    }

    /** "My Teams" saved with the number alone, named with their league ([resolved]: number to key). */
    suspend fun qualifyLegacyTeams(resolved: Map<String, String>) {
        if (resolved.isEmpty()) return
        store().edit { prefs ->
            val current = prefs[favoriteTeamIdsKey]?.toSet() ?: emptySet()
            val updated = current.map { resolved[it] ?: it }.toSet()
            if (updated != current) prefs[favoriteTeamIdsKey] = updated.serialize()
        }
    }

    suspend fun setFavoriteSports(sports: Set<String>) {
        store().edit { prefs -> prefs[favoriteSportsKey] = sports.serialize() }
    }

    suspend fun setFavoriteTeams(teamIds: Set<String>) {
        store().edit { prefs -> prefs[favoriteTeamIdsKey] = teamIds.serialize() }
    }
}
