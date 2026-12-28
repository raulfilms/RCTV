package com.nuvio.tv.data.dvr

import org.json.JSONObject

/**
 * RCTV Key Plays (owner, 23 Dec 2026: "los key plays van a hacer lo mismo que YouTube TV, igualito"):
 * the plays that matter in a game the account recorded, as moments of that recording. The recorder
 * writes them while the game records (every half minute, "que se vaya siempre updating") and `dvr-play`
 * gives them with the recording's own permission (its play address + "&keyplays=1"). Only games in the
 * DVR have them (they come from the recording: no other connection), and they go with it (4 days).
 *
 * Each play is a whole stretch of the recording ([startSec]..[endSec] from its first second), never
 * cut (owner: "si es un touchdown, tiene que salir el touchdown completo").
 */
data class DvrKeyPlays(
    val eventId: String,
    val league: String,
    /** The recording is over and these are all of them. */
    val final: Boolean,
    /**
     * Placed with the delay the recorder measured after the game (its ad breaks). Until then a final
     * game's plays sit where the delay guessed while it recorded put them (owner, 27 Dec 2026: "sale
     * una jugada y no es la que es"), so they are asked again ([AFTER_GAME_REFRESH_MS]).
     */
    val measured: Boolean,
    /** When the recorder wrote them (Unix ms; 0 when it doesn't say). */
    val updatedAtMs: Long,
    val plays: List<DvrKeyPlay>,
    val teams: Map<String, DvrKeyPlayTeam>,
    val loadedAtMs: Long
) {
    /**
     * Whether these should be asked again now: while the game records, every [REFRESH_MS]; once it's
     * over, every [AFTER_GAME_REFRESH_MS] until the recorder has placed them again with the measured
     * delay (or [AFTER_GAME_WAIT_MS] passed); after that, kept.
     */
    fun staleAt(nowMs: Long): Boolean {
        val age = nowMs - loadedAtMs
        if (!final) return age >= REFRESH_MS
        if (measured) return false
        val written = if (updatedAtMs > 0) updatedAtMs else loadedAtMs
        return age >= AFTER_GAME_REFRESH_MS && nowMs - written < AFTER_GAME_WAIT_MS
    }

    /** The play playing at [positionSec] of the recording, or null (between plays). */
    fun playAt(positionSec: Double): DvrKeyPlay? = plays.firstOrNull { positionSec >= it.startSec && positionSec < it.endSec }

    /** The first play that ends after [positionSec]: where catching up from there starts. */
    fun firstFrom(positionSec: Double): Int? = plays.indexOfFirst { it.endSec > positionSec + 0.5 }.takeIf { it >= 0 }

    companion object {
        const val FORMAT = 1
        /** Asked again this often while the game is still being recorded. */
        const val REFRESH_MS = 30_000L
        /** A final game not yet measured: asked again this often... */
        const val AFTER_GAME_REFRESH_MS = 2L * 60 * 1000
        /** ...for this long after the recorder last wrote them (the measuring is done well within it). */
        const val AFTER_GAME_WAIT_MS = 6L * 60 * 60 * 1000
        /** Sports the recorder makes key plays for (owner: never UFC or boxing). */
        private val SPORTS = setOf("football", "basketball", "hockey", "baseball", "soccer")

        fun isSportWithKeyPlays(league: String?): Boolean = league?.substringBefore('/')?.lowercase() in SPORTS

        /** `dvr-play`'s answer, checked; null when it isn't the recorder's. */
        fun parse(text: String?, nowMs: Long): DvrKeyPlays? = runCatching {
            val o = JSONObject(text.orEmpty())
            if (o.optInt("v", -1) != FORMAT) return null
            val array = o.optJSONArray("plays") ?: return null
            val plays = ArrayList<DvrKeyPlay>(array.length())
            for (i in 0 until array.length()) {
                val p = array.optJSONObject(i) ?: continue
                val start = p.optDouble("start", Double.NaN)
                val end = p.optDouble("end", Double.NaN)
                if (start.isNaN() || end.isNaN() || start < 0 || end <= start || end - start > MAX_PLAY_SEC) continue
                val athlete = p.optJSONObject("athlete")?.let { a ->
                    DvrKeyPlayAthlete(
                        id = a.optString("id"),
                        name = a.optString("name").take(80),
                        photoUrl = a.optString("photo").takeIf { it.startsWith("https://") }
                    ).takeIf { it.name.isNotBlank() }
                }
                plays += DvrKeyPlay(
                    id = p.optString("id").ifBlank { "$i" },
                    kind = p.optString("kind"),
                    text = p.optString("text").take(300),
                    period = p.optInt("period", 0),
                    periodText = p.optString("periodText").take(30),
                    clock = p.optString("clock").take(12),
                    teamId = p.optString("team"),
                    awayScore = p.optInt("away", -1),
                    homeScore = p.optInt("home", -1),
                    startSec = start,
                    endSec = end,
                    athlete = athlete
                )
            }
            plays.sortBy { it.startSec }
            val teams = HashMap<String, DvrKeyPlayTeam>()
            o.optJSONObject("teams")?.let { t ->
                t.keys().forEach { id ->
                    val team = t.optJSONObject(id) ?: return@forEach
                    teams[id] = DvrKeyPlayTeam(
                        id = id,
                        abbreviation = team.optString("abbr").take(8),
                        name = team.optString("name").take(80),
                        logoUrl = team.optString("logo").takeIf { it.startsWith("https://") },
                        home = team.optBoolean("home", false),
                        color = team.optString("color").takeIf { c -> c.length == 6 && c.all { it in HEX } }
                    )
                }
            }
            DvrKeyPlays(
                eventId = o.optString("event"),
                league = o.optString("league"),
                final = o.optBoolean("final", false),
                measured = o.optBoolean("measured", false),
                updatedAtMs = o.optDouble("updated", 0.0).takeIf { !it.isNaN() && it > 0 }?.let { (it * 1000).toLong() } ?: 0L,
                plays = plays,
                teams = teams,
                loadedAtMs = nowMs
            )
        }.getOrNull()

        /** The key plays' address for a recording's play address (`…/dvr-play?t=…`); null for any other. */
        fun addressFor(playUrl: String?): String? =
            playUrl?.takeIf { it.startsWith("https://") && "/dvr-play?t=" in it && "&keyplays=" !in it && "&pictures=" !in it }
                ?.let { "$it&keyplays=1" }

        /** A play never runs longer than this (the recorder's longest is under a minute). */
        private const val MAX_PLAY_SEC = 180.0
        private const val HEX = "0123456789abcdefABCDEF"
    }
}

/** One key play: what happened ([kind]: "touchdown", "three", "goal"…, [text]: ESPN's words), when in the game, who. */
data class DvrKeyPlay(
    val id: String,
    val kind: String,
    val text: String,
    val period: Int,
    val periodText: String,
    val clock: String,
    val teamId: String,
    /** The score right after it (-1: unknown); shown only when the profile shows scores. */
    val awayScore: Int,
    val homeScore: Int,
    val startSec: Double,
    val endSec: Double,
    val athlete: DvrKeyPlayAthlete?
) {
    val lengthMs: Long get() = ((endSec - startSec) * 1000).toLong()
}

data class DvrKeyPlayAthlete(val id: String, val name: String, val photoUrl: String?)

data class DvrKeyPlayTeam(
    val id: String,
    val abbreviation: String,
    val name: String,
    val logoUrl: String?,
    val home: Boolean,
    /** "e31837" (recorder 1.11.1 on), for the game's card. */
    val color: String? = null
)

/**
 * RCTV Key Plays (owner, 23 Dec 2026): shown in the app (the choice, the game's panel like YouTube
 * TV's, the plays in the player). On from Beta 1.19.3 (owner, 5:28 PM: "activa para esta beta lo de
 * los keyplays"); only accounts with Cloud DVR have recordings, so only they see it.
 */
object KeyPlaysFeature {
    const val ENABLED = true
}
