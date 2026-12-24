package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.DvrKeyPlay
import com.nuvio.tv.data.dvr.DvrKeyPlays

/**
 * RCTV Key Plays (owner, 23 Dec 2026): a key play as a stretch of the channel's timeline (the real
 * times the live TV player plays a recording by: its first second is [recordedFromMs]).
 */
data class KeyPlayMoment(val play: DvrKeyPlay, val startAtMs: Long, val endAtMs: Long)

/** RCTV Key Plays: a recorded game's key plays, for the live TV player. */
data class LiveGameKeyPlays(
    val recordingId: String,
    /** The game is still being recorded (more plays will come; done catching up = live). */
    val recording: Boolean,
    val keyPlays: DvrKeyPlays,
    val moments: List<KeyPlayMoment>
)

/**
 * RCTV Key Plays (owner, 23 Dec 2026: "Catch up with key plays… key play 1, key play 2, key play 3…
 * hasta que el juego esté en vivo, bam, live"): catching up plays [index] of [moments] (all the game's
 * key plays so far), then the next, until there's none after: then live (the game still on) or the
 * end (a finished game). New plays the recorder finds meanwhile come in at the end ([withMoments]):
 * the run goes on through them. Pure: tested in LiveKeyPlaysTest.
 */
data class KeyPlaysRun(val recordingId: String, val moments: List<KeyPlayMoment>, val index: Int) {
    val current: KeyPlayMoment? get() = moments.getOrNull(index)

    /** "11 of 38 key plays": this one's number among all of the game's so far. */
    val number: Int get() = index + 1
    val total: Int get() = moments.size

    /** The plays as the recorder has them now (more, or placed again): the same play goes on playing. */
    fun withMoments(fresh: List<KeyPlayMoment>): KeyPlaysRun {
        if (fresh.isEmpty()) return this
        val id = current?.play?.id
        val at = fresh.indexOfFirst { it.play.id == id }.takeIf { it >= 0 } ?: index.coerceAtMost(fresh.size - 1)
        return copy(moments = fresh, index = at)
    }

    fun next(): KeyPlaysRun? = if (index + 1 < moments.size) copy(index = index + 1) else null

    fun previous(): KeyPlaysRun = copy(index = (index - 1).coerceAtLeast(0))

    sealed interface Step {
        /** Keep playing this play. */
        data object Keep : Step
        /** Play this one now (from its start). */
        data class Play(val run: KeyPlaysRun) : Step
        /** No play after: live (the game still on) or the end. */
        data object Done : Step
    }

    /** What to do with the player at the real time [positionMs] it plays. */
    fun step(positionMs: Long): Step {
        val playing = current ?: return Step.Done
        return when {
            // Moved far ahead by hand: from the play there.
            positionMs > playing.endAtMs + MOVED_MS ->
                from(recordingId, moments, positionMs)?.let { Step.Play(it) } ?: Step.Done
            // This play is over: the next one, or done.
            positionMs >= playing.endAtMs - END_SLACK_MS ->
                next()?.let { Step.Play(it) } ?: Step.Done
            else -> Step.Keep
        }
    }

    companion object {
        /** A play ends this much early (the player's position moves in steps). */
        const val END_SLACK_MS = 250L
        private const val MOVED_MS = 5_000L

        /** All of the game's key plays as moments of the channel's timeline. */
        fun moments(keyPlays: DvrKeyPlays, recordedFromMs: Long): List<KeyPlayMoment> =
            keyPlays.plays.map { play ->
                KeyPlayMoment(
                    play = play,
                    startAtMs = recordedFromMs + (play.startSec * 1000).toLong(),
                    endAtMs = recordedFromMs + (play.endSec * 1000).toLong()
                )
            }

        /**
         * Where catching up from the real time [fromMs] starts (the first play after it, from its
         * start), for a recording whose first second is [recordedFromMs]; null: no play after it.
         */
        fun startAt(keyPlays: DvrKeyPlays, recordedFromMs: Long, fromMs: Long): Long? =
            from("", moments(keyPlays, recordedFromMs), fromMs)?.current?.startAtMs

        /** The player is at [current]'s moment (it got there after being sent: it may still be loading). */
        fun reached(moment: KeyPlayMoment, positionMs: Long): Boolean =
            positionMs >= moment.startAtMs - REACH_SLACK_MS && positionMs < moment.endAtMs

        private const val REACH_SLACK_MS = 3_000L

        /**
         * Catching up from the real time [fromMs] (where the person left the game, or its beginning):
         * the first play that ends after it. Null: no play after it.
         */
        fun from(recordingId: String, moments: List<KeyPlayMoment>, fromMs: Long): KeyPlaysRun? {
            val at = moments.indexOfFirst { it.endAtMs > fromMs + 500L }
            return if (at >= 0) KeyPlaysRun(recordingId, moments, at) else null
        }
    }
}

/**
 * RCTV Key Plays: "catch up through key plays" chosen outside the player (Sports, Library, Home, the
 * game's page): the recording opens at that play ([com.nuvio.tv.ui.screens.player.dvrOpenRoute]) and
 * the player goes on through the plays. Taken once, by that recording, within a minute.
 */
object LiveKeyPlaysHandoff {
    private class Pending(val recordingId: String, val startAtMs: Long, val atNanos: Long)

    @Volatile private var pending: Pending? = null

    fun request(recordingId: String, startAtMs: Long) {
        pending = Pending(recordingId, startAtMs, System.nanoTime())
    }

    /** The play's real time [recordingId] opens on, when catching up was chosen for it (taken once). */
    fun take(recordingId: String): Long? {
        val chosen = pending ?: return null
        if (System.nanoTime() - chosen.atNanos > MAX_AGE_NANOS) {
            pending = null
            return null
        }
        if (chosen.recordingId != recordingId) return null
        pending = null
        return chosen.startAtMs
    }

    private const val MAX_AGE_NANOS = 60_000_000_000L
}

/**
 * RCTV Key Plays tab (owner, 23 Dec 2026, his photos of YouTube TV: "cada Keyplay sigue subiendo y se
 * sigue viendo"): a recorded game's plays as the game center shows them. Like YouTube TV, a play stays
 * hidden until it has played on this TV (owner: always hidden until seen); the ones seen are listed,
 * the newest on top, and the rest counted ("9 hidden key plays").
 */
data class KeyPlaysTabState(
    val hidden: Int,
    /** Seen, the newest first. */
    val seen: List<KeyPlayMoment>,
    /** Where catching up starts: the first play not seen yet. */
    val firstHiddenAtMs: Long?
) {
    companion object {
        fun of(moments: List<KeyPlayMoment>, seenIds: Set<String>): KeyPlaysTabState {
            val (seen, hidden) = moments.partition { it.play.id in seenIds }
            return KeyPlaysTabState(
                hidden = hidden.size,
                seen = seen.sortedByDescending { it.startAtMs },
                firstHiddenAtMs = hidden.minOfOrNull { it.startAtMs }
            )
        }

        /** The plays playing at the real time [positionMs] (a play is seen once it has played here). */
        fun playingAt(moments: List<KeyPlayMoment>, positionMs: Long): List<String> =
            moments.filter { positionMs >= it.startAtMs && positionMs < it.endAtMs }.map { it.play.id }
    }
}

/** The plays each recorded game has played on this TV (while the app runs). */
object KeyPlaysSeen {
    private val seen = HashMap<String, MutableSet<String>>()

    /** True when one of [playIds] wasn't seen before. */
    @Synchronized
    fun mark(recordingId: String, playIds: Collection<String>): Boolean =
        playIds.isNotEmpty() && seen.getOrPut(recordingId) { HashSet() }.addAll(playIds)

    @Synchronized
    fun of(recordingId: String): Set<String> = seen[recordingId]?.toSet().orEmpty()
}
