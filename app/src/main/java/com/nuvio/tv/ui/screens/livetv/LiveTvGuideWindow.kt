package com.nuvio.tv.ui.screens.livetv

import android.content.Context
import com.nuvio.tv.core.device.DeviceClass

/**
 * RCTV (owner, 16 Dec: "que la guía automáticamente en televisores guarde menos ... solamente en
 * televisores TCL o televisores con pocas memorias ... las cajitas Mi Box, Shield, onn, todo se guarda
 * como está"): how far ahead the Live TV guide keeps programs. 36 hours on boxes and everything
 * else; 12 hours on a TV set with little memory, where some 150,000 programs for 36 hours closed
 * the app (Arleen's and the owner's TCL, 16 Dec).
 */
object LiveTvGuideWindow {
    const val AHEAD_MS = 36L * 60 * 60 * 1000
    const val LOW_MEMORY_TV_AHEAD_MS = 12L * 60 * 60 * 1000

    fun aheadMs(context: Context): Long =
        if (DeviceClass.isLowMemoryTv(context)) LOW_MEMORY_TV_AHEAD_MS else AHEAD_MS
}
