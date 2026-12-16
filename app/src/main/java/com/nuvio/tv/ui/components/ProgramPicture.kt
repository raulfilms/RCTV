package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.data.livetv.ProgramArtProvider
import com.nuvio.tv.domain.model.EpgProgram
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ProgramArtEntryPoint {
    fun programArt(): ProgramArtProvider
}

/**
 * RCTV (owner: "quiero que se vea como YouTube TV"): a live program's picture on Home's cards. The
 * Master's Schedules Direct picture (with the show's title) as it comes in its guide; any other
 * account's, TMDB's (a backdrop with the title on it, else its backdrop), looked up once the card
 * shows; else the guide's own picture (null: none, the card shows the channel's logo).
 */
@Composable
fun rememberProgramPicture(program: EpgProgram?): String? {
    if (program == null) return null
    ProgramArtProvider.scheduleDirectOf(program)?.let { return it }
    val context = LocalContext.current
    val provider = remember(context) {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, ProgramArtEntryPoint::class.java)
            .programArt()
    }
    val key = program.title + "|" + program.startMs
    var art by remember(key) { mutableStateOf(provider.cached(program)) }
    LaunchedEffect(key) {
        if (art == null) {
            // Not while the row flies past: only a card that stays a moment is looked up.
            delay(PICTURE_LOOKUP_DELAY_MS)
            art = provider.programArt(program)
        }
    }
    val tmdb = art?.takeIf { it.hasArt }
    return tmdb?.titledBackdrop ?: tmdb?.backdrop ?: program.imageUrl?.takeIf { it.isNotBlank() }
}

private const val PICTURE_LOOKUP_DELAY_MS = 200L
