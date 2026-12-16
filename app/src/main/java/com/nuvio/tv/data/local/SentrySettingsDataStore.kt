package com.nuvio.tv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sentrySettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sentry_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

@Singleton
class SentrySettingsDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val dataStore = context.sentrySettingsDataStore
    private val enabledKey = booleanPreferencesKey("enabled")

    /**
     * RCTV (owner: "cualquier error ... me llega a mí, todo el tiempo"): errors always go to Sentry;
     * the switch to turn it off was removed from Settings, and one turned off before is on again.
     */
    val enabled: Flow<Boolean> = dataStore.data.map { true }

    suspend fun isEnabled(): Boolean {
        return enabled.first()
    }

    suspend fun setEnabled(value: Boolean) {
        dataStore.edit { prefs ->
            prefs[enabledKey] = value
        }
    }
}
