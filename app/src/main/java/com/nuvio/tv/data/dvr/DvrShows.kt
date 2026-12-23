package com.nuvio.tv.data.dvr

/**
 * RCTV Cloud DVR (owner: "el DVR es mutuo de la cuenta… van a DVR, van a ver The Five. Y aprieta The
 * Five, entra con los episodios grabados"): the account's recordings by show. Every profile sees all of
 * them (whoever added them); only the profile that added a show or team can stop it, from its own
 * Library.
 *
 * A show is what one rule records (news, a TV show, a team's games): one tile, its recordings inside,
 * newest first. A recording of no rule (one game, one special) is a show of its own.
 */
data class DvrShow(
    val key: String,
    val title: String,
    val imageUrl: String?,
    /** Newest first. */
    val recordings: List<DvrRecording>
) {
    /** A show of its own recordings (a rule), not one event added by itself. */
    val isGroup: Boolean get() = key.startsWith(RULE_PREFIX)

    companion object {
        const val RULE_PREFIX = "rule:"
        const val RECORDING_PREFIX = "rec:"
    }
}

object DvrShows {

    /** The finished recordings ([DvrStatus.RECORDED]) by show, the show with the newest one first. */
    fun completed(recordings: List<DvrRecording>): List<DvrShow> =
        of(recordings.filter { it.status == DvrStatus.RECORDED })

    /** [recordings] by show (their rule, else each by itself), the show with the newest one first. */
    fun of(recordings: List<DvrRecording>): List<DvrShow> =
        recordings
            .groupBy { keyOf(it) }
            .map { (key, list) ->
                val newestFirst = list.sortedWith(compareByDescending<DvrRecording> { finishedAt(it) }.thenByDescending { it.startMs })
                val newest = newestFirst.first()
                DvrShow(
                    key = key,
                    title = newest.ruleTitle.takeIf { it.isNotBlank() && newest.ruleId != null } ?: newest.title,
                    imageUrl = newest.ruleImage ?: newest.imageUrl ?: newest.channelLogo,
                    recordings = newestFirst
                )
            }
            .sortedByDescending { finishedAt(it.recordings.first()) }

    /** RCTV (owner: suggestions on every profile's Home): each show's newest finished recording, newest first. */
    fun latest(recordings: List<DvrRecording>, max: Int): List<DvrRecording> =
        completed(recordings).take(max).map { it.recordings.first() }

    /**
     * RCTV (owner, 23 Dec 2026: "si estoy grabando Jesse Watters… es un show… tiene que estar en DVR…
     * no tiene que estar en Events"): this profile's Library items a show was added with (their
     * [DvrRecording.ruleOrigin]): a Guide program added to the Library records it and its next airings
     * (a news or show rule), so it's a show. One game or a fight has no rule: it stays in Events, and
     * so does a one-time special ([isOneTimeSpecial]).
     */
    fun showOrigins(recordings: List<DvrRecording>): Set<String> =
        recordings
            .filter { it.ruleId != null && (it.ruleKind == "news" || it.ruleKind == "event") && it.status != DvrStatus.FAILED }
            .mapNotNull { it.ruleOrigin }
            .toSet()

    /**
     * RCTV (owner, 23 Dec 2026: Events is "una pelea de boxeo… o algo separado de un show", and one-time
     * specials): the Guide's category says it's a one-time thing (a special, an awards show, a parade, a
     * concert...).
     */
    fun isOneTimeSpecial(categories: List<String>): Boolean =
        categories.any { category ->
            val words = category.lowercase(java.util.Locale.ROOT)
            SPECIAL_WORDS.any { it in words }
        }

    private val SPECIAL_WORDS = listOf(
        "special", "awards", "parade", "concert", "pageant", "telethon", "ceremony", "festival",
        "especial", "premios", "desfile", "concierto", "gala"
    )

    /** RCTV (owner, 23 Dec 2026): DVR's Scheduled row: what will be recorded, the soonest first. */
    fun scheduled(recordings: List<DvrRecording>): List<DvrRecording> =
        recordings.filter { it.status == DvrStatus.SCHEDULED }.sortedBy { it.startMs }

    fun keyOf(recording: DvrRecording): String =
        recording.ruleId?.let { DvrShow.RULE_PREFIX + it } ?: (DvrShow.RECORDING_PREFIX + recording.id)

    private fun finishedAt(recording: DvrRecording): Long = recording.endedAtMs ?: recording.endMs
}
