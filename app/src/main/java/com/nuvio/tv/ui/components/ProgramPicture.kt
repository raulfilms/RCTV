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
 * RCTV (owner: "las fotos de los shows, las series y las películas son TMDB… hay muchas fotos que la
 * pones TMDB, hay muchas que la pones Schedule Direct"): a live program's picture on Home's cards.
 * TMDB's first, whenever TMDB has the show, series or movie (a backdrop with the title on it, else its
 * backdrop), looked up once the card shows. When TMDB has none, the guide's own picture: on the
 * Master's guide that's Schedules Direct's (with the show's title). Null while TMDB is asked, or when
 * there's nothing: the card shows the channel's logo.
 */
@Composable
fun rememberProgramPicture(program: EpgProgram?): String? {
    if (program == null) return null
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
    val found = art ?: return null
    val tmdb = found.takeIf { it.hasArt }
    return tmdb?.titledBackdrop ?: tmdb?.backdrop ?: program.imageUrl?.takeIf { it.isNotBlank() }
}

private const val PICTURE_LOOKUP_DELAY_MS = 200L
