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
 * RCTV (owner: "las fotos de los shows, las series y las películas son TMDB… hay muchas fotos que la
 * pones TMDB, hay muchas que la pones Schedule Direct"):
 * - TMDB's first, whenever TMDB has the show, series or movie (by its exact name): a backdrop that
 *   already has the title on it, else the backdrop with the title's logo.
 * - When TMDB has none (most newscasts and many shows), the guide's own picture: the Master account's
 *   guide brings Schedules Direct's, with the show's title (the recorder's artwork.py, a dvr-art link);
 *   other accounts', their IPTV guide's.
 * - RCTV (owner, 28 Dec 2026: "todos los talk shows de noticias que lo coja Schedule Direct... muchas
 *   veces estos shows no están en TMDB"): a news or political show (The Five, Outnumbered) that brings
 *   its Schedules Direct picture never takes TMDB's: TMDB matched other shows of the same name.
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
    fun cached(program: EpgProgram): GuideProgramArt? =
        if (schedulesDirectNews(program)) GuideProgramArt.NONE else cache[keyOf(program)]

    /**
     * The program's TMDB artwork: its movie or series (by its exact name), with the backdrop, the
     * title card and the logo the rest of the app uses. [GuideProgramArt.NONE] when TMDB has none.
     */
    suspend fun programArt(program: EpgProgram): GuideProgramArt {
        if (schedulesDirectNews(program)) return GuideProgramArt.NONE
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

        /** What the guide calls news and political shows (Schedules Direct's genres). */
        private val NEWS_GENRES = listOf("news", "politic", "public affairs")

        /** A news or political show (by its guide genres). */
        fun isNewsShow(program: EpgProgram): Boolean =
            (program.categories + listOfNotNull(program.category)).any { genre ->
                val g = genre.lowercase(Locale.ROOT)
                NEWS_GENRES.any { it in g }
            }

        /** A news or political show with its Schedules Direct picture: that picture, never TMDB's. */
        fun schedulesDirectNews(program: EpgProgram): Boolean =
            scheduleDirectOf(program) != null && isNewsShow(program)
    }
}
