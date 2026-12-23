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
         * Catching up from the real time [fromMs] (where the person left the game, or its beginning):
         * the first play that ends after it. Null: no play after it.
         */
        fun from(recordingId: String, moments: List<KeyPlayMoment>, fromMs: Long): KeyPlaysRun? {
            val at = moments.indexOfFirst { it.endAtMs > fromMs + 500L }
            return if (at >= 0) KeyPlaysRun(recordingId, moments, at) else null
        }
    }
}
