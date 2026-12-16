package com.nuvio.tv.data.dvr

/**
 * RCTV (owner: "Si está live, te dice primero watch live, después te dice resume from last watch y
 * después te dice start from beginning. Si no está live y ya la estabas viendo, te dice resume from
 * last watch y abajo dice start from beginning"): the ways to begin watching, in the order offered.
 */
enum class BeginOption { WATCH_LIVE, RESUME, START_OVER }

/**
 * RCTV Cloud DVR: when "Resume from last watch" is offered, and the choices around it. A profile
 * "watched" a recording when it got more than a minute into it, and not to its last 2 minutes
 * (watched to the end counts as not watched: it plays from the beginning again).
 */
object DvrResume {
    /** Less than this into it: as if it wasn't watched. */
    const val MIN_WATCHED_MS = 60_000L

    /** This close to the end (or to live, while it's still recording): as if it wasn't watched. */
    const val END_MARGIN_MS = 120_000L

    /**
     * Where this profile left [recording] (ms from its first second), when it's worth offering;
     * null otherwise. [saved]: what DvrProgressStore keeps (position, duration).
     */
    fun resumeMs(saved: Pair<Long, Long>?, recording: DvrRecording, nowMs: Long): Long? {
        val position = saved?.first ?: return null
        // A minute of the show itself (the recorder starts 5 minutes early).
        val showStart = (recording.startMs - recording.recordedFromMs).coerceAtLeast(0L)
        if (position < showStart + MIN_WATCHED_MS) return null
        val length = if (recording.status == DvrStatus.RECORDING) {
            nowMs - recording.recordedFromMs
        } else {
            lengthOf(recording, saved.second)
        }
        if (length > 0L && position > length - END_MARGIN_MS) return null
        return position
    }

    /** A finished recording's length: its own, else the player's, else its times. */
    fun lengthOf(recording: DvrRecording, savedDurationMs: Long = 0L): Long = when {
        recording.durationSeconds > 0L -> recording.durationSeconds * 1000L
        savedDurationMs > 0L -> savedDurationMs
        else -> ((recording.endedAtMs ?: recording.endMs) - recording.recordedFromMs).coerceAtLeast(0L)
    }

    /**
     * The choices, in order. [live]: it's on now (Watch Live first); [resume]: this profile watched
     * it; [startOver]: it can be played from its start (a recording, or the provider's catch-up).
     */
    fun options(live: Boolean, resume: Boolean, startOver: Boolean): List<BeginOption> = buildList {
        if (live) add(BeginOption.WATCH_LIVE)
        if (resume) add(BeginOption.RESUME)
        if (startOver || !live) add(BeginOption.START_OVER)
    }

    /**
     * Nothing to ask: one choice only (live with nothing to start over from: live; a recording
     * not watched: from its beginning). That choice, or null when the person is asked.
     */
    fun only(options: List<BeginOption>): BeginOption? = options.singleOrNull()
}
