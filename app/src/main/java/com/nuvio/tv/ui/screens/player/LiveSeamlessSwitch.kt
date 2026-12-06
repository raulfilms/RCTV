package com.nuvio.tv.ui.screens.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * RCTV (owner): "Cambio sin pausa" in Settings. On, a live channel that stops getting video while
 * the picture still has some saved opens a fresh connection behind it and moves to it when the
 * saved video runs out ([LiveHandover]). Off (the start): the channels play exactly as before.
 */
object LiveSeamlessSwitch {
    private const val PREFS = "rctv_live_tv"
    private const val KEY = "seamless_switch"

    private val state = MutableStateFlow(false)
    @Volatile private var loaded = false

    /** The switch, for Settings. */
    fun state(context: Context): StateFlow<Boolean> {
        load(context)
        return state.asStateFlow()
    }

    fun isOn(context: Context): Boolean {
        load(context)
        return state.value
    }

    fun set(context: Context, on: Boolean) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
        }
        loaded = true
        state.value = on
    }

    private fun load(context: Context) {
        if (loaded) return
        state.value = runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        }.getOrDefault(false)
        loaded = true
    }
}
