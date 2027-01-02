package com.nuvio.tv.domain.model

/**
 * RCTV (owner, Jan 2 2027: the movie "A Few Good Men" showed a soap's episodes): TMDB numbers its
 * movies and its series apart, so the same number is a movie AND a series that have nothing to do with
 * each other ("tmdb:881"). The number alone never says which title it is: it goes with its kind.
 */
object TitleKind {
    const val MOVIE = "movie"
    const val SERIES = "series"

    /** [MOVIE] or [SERIES], however it's written; null for anything else ("channel", "other"...). */
    fun of(type: String?): String? = when (type?.trim()?.lowercase()) {
        "movie", "film" -> MOVIE
        "series", "tv", "show", "tvshow" -> SERIES
        else -> null
    }

    /** An id that only says which title it is together with its kind (a TMDB number). */
    fun isSharedNumber(id: String?): Boolean = id?.trim()?.startsWith("tmdb:", ignoreCase = true) == true

    /** [id] so that it's one title only: a TMDB number with its kind ("movie|tmdb:881"), any other as it is. */
    fun key(id: String, type: String?): String =
        if (isSharedNumber(id)) "${of(type) ?: type.orEmpty()}|$id" else id

    /**
     * Whether [answer] is a title of the other kind than the one asked for ([askedType]): a show when
     * a movie was asked for (it says so, or it comes with numbered episodes), or a movie when a show
     * was. False when what was asked for is neither.
     */
    fun isOtherKind(askedType: String?, answer: Meta): Boolean {
        val asked = of(askedType) ?: return false
        val answered = of(answer.rawType) ?: of(answer.type.toApiString(answer.rawType))
        val episodes = answer.videos.asSequence()
            .filter { it.season != null && it.episode != null }
            .map { it.season to it.episode }
            .distinct()
            .take(2)
            .count()
        return if (asked == MOVIE) answered == SERIES || episodes >= 2 else answered == MOVIE && episodes == 0
    }

    /** An id of the public catalogs (IMDb, TMDB), not one of a server's own. */
    internal fun isCatalogId(id: String): Boolean = isSharedNumber(id) || IMDB_ID.containsMatchIn(id)

    private val IMDB_ID = Regex("^tt\\d+")
}

/** RCTV: what makes this card one title only (see [TitleKind.key]). */
val MetaPreview.titleKey: String get() = TitleKind.key(id, apiType)

/**
 * RCTV (owner): whether the title's page lists episodes. A movie never does, whatever came with it;
 * only a server's own things that aren't on IMDb or TMDB (a folder of videos) keep their list.
 */
val Meta.hasEpisodes: Boolean
    get() = type == ContentType.SERIES ||
        (videos.isNotEmpty() && !(TitleKind.of(rawType) == TitleKind.MOVIE && TitleKind.isCatalogId(id)))

/**
 * RCTV (owner): the title as its page shows it, opened as [openedType] with [openedId]: a movie comes
 * without episodes, so Play opens the movie itself (only a video with its own links to play is kept).
 */
fun Meta.openedAs(openedType: String, openedId: String): Meta {
    if (videos.isEmpty() || TitleKind.of(openedType) != TitleKind.MOVIE) return this
    // Listed somewhere as a movie, but it is a show (its IMDb id says so).
    if (TitleKind.of(rawType) != TitleKind.MOVIE) return this
    if (!TitleKind.isCatalogId(id) && !TitleKind.isCatalogId(openedId)) return this
    val own = videos.firstOrNull { it.id == behaviorHints?.defaultVideoId && it.streams.isNotEmpty() }
        ?: videos.firstOrNull { it.streams.isNotEmpty() }
    return copy(videos = listOfNotNull(own))
}
