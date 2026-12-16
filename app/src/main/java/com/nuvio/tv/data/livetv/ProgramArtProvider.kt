package com.nuvio.tv.data.livetv

import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.ui.screens.livetv.GuideProgramArt
import kotlinx.coroutines.CancellationException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A guide program's picture, the same on every screen (the Guide, Home, details).
 *
 * RCTV (owner: "para la mía me utiliza Schedules Direct… todas las otras cuentas que no sean la
 * master van a tener lo de TMDB"):
 * - The Master account's guide brings each show's picture with its title from Schedules Direct (the
 *   recorder's artwork.py, a dvr-art link): that one first, as YouTube TV shows it.
 * - Every other account: TMDB's (its movie or series by its exact name), a backdrop that already has
 *   the title on it, else the backdrop with the title's logo. Then the guide's own picture.
 */
@Singleton
class ProgramArtProvider @Inject constructor(
    private val liveProgramLibrary: LiveProgramLibrary,
    private val titleArtService: com.nuvio.tv.core.tmdb.TmdbTitleArtService
) {
    /** Each program title's TMDB artwork, once looked up (by its cleaned title). */
    private val cache = ConcurrentHashMap<String, GuideProgramArt>()

    private fun keyOf(program: EpgProgram): String =
        LiveProgramLibrary.cleanTitle(program.title).lowercase(Locale.ROOT) + "|" +
            (program.categories + listOfNotNull(program.category)).any {
                "movie" in it.lowercase(Locale.ROOT) || "film" in it.lowercase(Locale.ROOT)
            }

    /** The program's TMDB artwork if it was already looked up ([GuideProgramArt.NONE]: none); null if not yet. */
    fun cached(program: EpgProgram): GuideProgramArt? = cache[keyOf(program)]

    /**
     * The program's TMDB artwork: its movie or series (by its exact name), with the backdrop, the
     * title card and the logo the rest of the app uses. [GuideProgramArt.NONE] when TMDB has none.
     */
    suspend fun programArt(program: EpgProgram): GuideProgramArt {
        val key = keyOf(program)
        cache[key]?.let { return it }
        val match = try {
            liveProgramLibrary.findTitle(program)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // TMDB couldn't be reached: the guide's own picture for now, and it's asked again later.
            return GuideProgramArt.NONE
        } ?: return GuideProgramArt.NONE.also { cache[key] = it }
        val preview = com.nuvio.tv.domain.model.MetaPreview(
            id = match.itemId,
            type = if (match.isMovie) com.nuvio.tv.domain.model.ContentType.MOVIE else com.nuvio.tv.domain.model.ContentType.SERIES,
            name = match.name,
            poster = match.poster,
            posterShape = com.nuvio.tv.domain.model.PosterShape.LANDSCAPE,
            background = match.backdrop,
            logo = null,
            description = null,
            releaseInfo = null,
            imdbRating = null,
            genres = emptyList()
        )
        val titleArt = try {
            titleArtService.artFor(preview)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val art = GuideProgramArt(
            name = match.name,
            backdrop = match.backdrop,
            titledBackdrop = titleArt?.titledBackdrop,
            logo = titleArt?.logo
        )
        // TMDB's images couldn't be reached: the backdrop shows now, and the logo is asked for again later.
        if (titleArt != null) cache[key] = art
        return art
    }

    companion object {
        /** The Master's Schedules Direct picture (with the show's title) that its guide brings. */
        fun isScheduleDirect(url: String?): Boolean =
            url != null && url.startsWith("https://") && "/functions/v1/dvr-art?" in url

        /** The program's Schedules Direct picture, when its guide brings one (only the Master's does). */
        fun scheduleDirectOf(program: EpgProgram?): String? = program?.imageUrl?.takeIf { isScheduleDirect(it) }
    }
}
