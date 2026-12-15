package com.nuvio.tv.ui.screens.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * RCTV Skip Ads (owner: "el modo que va a salir la aplicación va a ser manual. Después se puede
 * poner automático en los settings"): Settings › Playback › Skip Ads, for finished recordings.
 * Manual (the start): a Skip Ad button shows during each ad break. Automatic: each break is skipped
 * by itself, with a few seconds to go back to it. Kept on this TV.
 */
object SkipAdsSetting {
    private const val PREFS = "rctv_dvr_player"
    private const val KEY = "skip_ads_automatic"

    private val state = MutableStateFlow(false)
    @Volatile private var loaded = false

    /** Automatic (true) or Manual (false), for Settings. */
    fun state(context: Context): StateFlow<Boolean> {
        load(context)
        return state.asStateFlow()
    }

    fun isAutomatic(context: Context): Boolean {
        load(context)
        return state.value
    }

    fun set(context: Context, automatic: Boolean) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, automatic).apply()
        }
        loaded = true
        state.value = automatic
    }

    private fun load(context: Context) {
        if (loaded) return
        state.value = runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        }.getOrDefault(false)
        loaded = true
    }
}
