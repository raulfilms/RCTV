package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * RCTV (owner: "ese mismo error me lo manden"): an error shown on screen goes to Sentry once each
 * time it appears ([com.nuvio.tv.core.diagnostics.ScreenErrors]), with the same words.
 */
@Composable
fun ReportShownError(where: String, text: String?, details: Map<String, String> = emptyMap()) {
    if (text.isNullOrBlank()) return
    LaunchedEffect(where, text) {
        com.nuvio.tv.core.diagnostics.ScreenErrors.shown(where, text, details)
    }
}
