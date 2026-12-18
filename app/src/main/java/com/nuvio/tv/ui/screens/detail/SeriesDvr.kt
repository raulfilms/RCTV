package com.nuvio.tv.ui.screens.detail

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.ui.components.DvrEntryPoint
import kotlinx.coroutines.launch

/**
 * RCTV (owner, 18 Dec 2026: "necesito que los shows o las series tengan… un botón al lado de Add to
 * Library que ponga DVR, y si le doy ahí, pues esa serie se graba"): a series' DVR button. [isOn]: its
 * new episodes are recorded ([com.nuvio.tv.data.dvr.DvrLibraryShows.toggleDvr]).
 */
class SeriesDvrState(val isOn: Boolean, val toggle: () -> Unit)

/** The DVR button of [meta] when it's a series and the account records (else null: no button). */
@Composable
fun rememberSeriesDvr(meta: Meta): SeriesDvrState? {
    val context = LocalContext.current
    val entry = remember(context) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, DvrEntryPoint::class.java)
    }
    val enabled by entry.cloudDvr().enabled.collectAsState()
    val isOn by remember(meta.id) { entry.libraryShows().isDvr(meta.id) }.collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    val isSeries = meta.apiType.equals("series", ignoreCase = true) || meta.apiType.equals("tv", ignoreCase = true)
    if (!isSeries || !enabled || meta.name.isBlank()) return null
    return SeriesDvrState(isOn) {
        scope.launch {
            val on = entry.libraryShows().toggleDvr(meta.id, meta.name)
            com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                context,
                context.getString(if (on) R.string.detail_dvr_on else R.string.detail_dvr_off, meta.name),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
