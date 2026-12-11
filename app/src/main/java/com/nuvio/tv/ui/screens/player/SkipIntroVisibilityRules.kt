package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval

internal const val SKIP_INTRO_AUTO_HIDE_TIMEOUT_MS = 10_000

/**
 * RCTV (owner: "si el intro es corto, como Doc… no lo skipees"): an intro shorter than this (a title
 * card) gets no Skip Intro. 10 s, not 15: Young Sheldon's intro is 15–17 s by the closer sources.
 */
internal const val MIN_INTRO_SKIP_SEC = 10.0

/**
 * RCTV (owner: "que no corte nunca el programa"): a skip lands this much before the intro's (or the
 * recap's) end, exactly there (never on a keyframe after it): the times are to the second.
 */
internal const val SKIP_LANDING_MARGIN_SEC = 0.5

/** RCTV: what's left of an intro once moved off the lines spoken in it, at the least (else no Skip). */
private const val MIN_FITTED_INTRO_SEC = 6.0

/** RCTV: the stretch with nobody talking covers at least this share of the intro (else it can't tell). */
private const val FITTED_FREE_SHARE = 0.6

/** RCTV: a spoken line only this far into the intro's times is their rounding, not the episode. */
private const val SPOKEN_EDGE_SEC = 0.5

/** RCTV: the Skip shows this long after the last line said before the intro. */
private const val AFTER_LINE_SEC = 0.3

internal fun isIntroSkipType(type: String): Boolean = type.trim().lowercase() in INTRO_SKIP_TYPES

private val INTRO_SKIP_TYPES = setOf("intro", "op", "mixed-op", "opening")

/**
 * RCTV (owner: "le da skip intro y se corta parte del episodio y va al intro, o todavía está el
 * intro… como Disney, Hulu, Netflix: que no corte nunca el programa"): the intro's and the recap's
 * times as they fit this file. Their end is where the skip lands ([SKIP_LANDING_MARGIN_SEC] before
 * it). An intro shorter than [MIN_INTRO_SKIP_SEC] (a title card) gets none.
 *
 * The times are some release's of the episode; this file can be another (a longer cold open, a logo
 * more). [spokenLinesSec], when an external subtitle synced to this file's audio is on, says where
 * someone talks in it (seconds, sorted): an intro whose times take in lines said on one side of a
 * long quiet stretch is moved off them (the Skip shows after the cold open's last line; it lands
 * before act one's first), so nothing said is ever skipped. Lines all through it (a theme's lyrics,
 * a narration) leave its times as they are.
 */
internal fun skipIntervalsForThisFile(
    intervals: List<SkipInterval>,
    spokenLinesSec: List<ClosedFloatingPointRange<Double>>?
): List<SkipInterval> = intervals.mapNotNull { interval ->
    when {
        isIntroSkipType(interval.type) -> {
            if (interval.endTime - interval.startTime < MIN_INTRO_SKIP_SEC) return@mapNotNull null
            val (start, end) = spokenLinesSec
                ?.let { introOffSpokenLines(interval.startTime, interval.endTime, it) }
                ?: (interval.startTime to interval.endTime)
            val landing = end - SKIP_LANDING_MARGIN_SEC
            if (landing - start < MIN_FITTED_INTRO_SEC) null else interval.copy(startTime = start, endTime = landing)
        }
        interval.type.trim().lowercase() == "recap" -> {
            val landing = interval.endTime - SKIP_LANDING_MARGIN_SEC
            if (landing - interval.startTime < 1.0) null else interval.copy(endTime = landing)
        }
        else -> interval
    }
}

/** [start]..[end] moved off the lines said at one side of it; null when it can't tell (left as it is). */
private fun introOffSpokenLines(
    start: Double,
    end: Double,
    lines: List<ClosedFloatingPointRange<Double>>
): Pair<Double, Double>? {
    val inside = lines.filter { it.endInclusive > start + SPOKEN_EDGE_SEC && it.start < end - SPOKEN_EDGE_SEC }
    if (inside.isEmpty()) return null
    // The longest stretch of the intro's times with nobody talking.
    var freeStart = start
    var freeEnd = start
    var cursor = start
    for (line in inside.sortedBy { it.start }) {
        val gapEnd = line.start.coerceIn(start, end)
        if (gapEnd - cursor > freeEnd - freeStart) {
            freeStart = cursor
            freeEnd = gapEnd
        }
        cursor = maxOf(cursor, line.endInclusive.coerceIn(start, end))
    }
    if (end - cursor > freeEnd - freeStart) {
        freeStart = cursor
        freeEnd = end
    }
    val length = end - start
    if (freeEnd - freeStart < maxOf(MIN_FITTED_INTRO_SEC, FITTED_FREE_SHARE * length)) return null
    val allBefore = inside.all { it.endInclusive <= freeStart + 0.01 }
    val allAfter = inside.all { it.start >= freeEnd - 0.01 }
    return when {
        // The cold open's last lines: this file's intro starts later; the Skip shows once they're said.
        allBefore -> (freeStart + AFTER_LINE_SEC) to end
        // Act one's first lines: this file's intro ends sooner; the skip lands before them.
        allAfter -> start to freeEnd
        else -> null
    }
}

internal fun findActiveSkipInterval(
    intervals: List<SkipInterval>,
    positionMs: Long,
): SkipInterval? {
    if (intervals.isEmpty()) return null
    val positionSec = positionMs / 1000.0
    return intervals.find { interval ->
        interval.type != "post-credits" &&
            positionSec >= interval.startTime && positionSec < interval.endTime
    }
}

/**
 * RCTV (owner: Gladiator's 2:50:56 cut showed "Skip to Post-Credits" at 2:28:51, the shorter cut's
 * credits): a movie's credit times are some release's. They're used only when they fit this file:
 * they end with it, or what follows them is a post-credits scene's length (and the file is about
 * TMDB's runtime). Credits running past its end, or far more after them than a scene, are another
 * cut's.
 */
internal fun movieSkipTimesFit(
    intervals: List<SkipInterval>,
    durationMs: Long,
    referenceRuntimeMinutes: Int?
): Boolean {
    if (durationMs <= 0L) return false
    val credits = intervals.filter { it.type == "movie-credits" }
    if (credits.isEmpty()) return true
    val lastEndSec = (credits + intervals.filter { it.type == "post-credits" }).maxOf { it.endTime }
    val afterSec = durationMs / 1000.0 - lastEndSec
    if (afterSec < -MOVIE_CUT_END_TOLERANCE_SEC) return false
    if (afterSec <= MOVIE_CUT_END_TOLERANCE_SEC) return true
    if (afterSec > MOVIE_MAX_AFTER_CREDITS_SEC) return false
    val runtime = referenceRuntimeMinutes?.takeIf { it > 0 } ?: return true
    return kotlin.math.abs(durationMs / 60_000.0 - runtime) <= MOVIE_CUT_RUNTIME_TOLERANCE_MIN
}

private const val MOVIE_CUT_END_TOLERANCE_SEC = 120.0
private const val MOVIE_MAX_AFTER_CREDITS_SEC = 8 * 60.0
private const val MOVIE_CUT_RUNTIME_TOLERANCE_MIN = 4.0

// A runtime as metadata writes it ("155 min", "2h 35m") in minutes: runtimeMinutesOf, in
// PlayerRuntimeControllerAutoStream.kt (the same package; one function, never two with the same name).

internal fun nextActiveSkipInterval(
    intervals: List<SkipInterval>,
    positionMs: Long,
): SkipInterval? = findActiveSkipInterval(intervals, positionMs)

/**
 * RCTV (owner: "que me empiece el skip intro segundos antes de empezar el intro, le doy ahí y
 * rápidamente… empieza al final del intro"): Skip Intro shows this long before the intro starts.
 */
internal const val SKIP_INTRO_SHOW_BEFORE_SEC = 3.0

/**
 * The interval whose button shows at [positionMs]: as [nextActiveSkipInterval], and an intro from
 * [SKIP_INTRO_SHOW_BEFORE_SEC] before its start. (Auto-skip still waits for its start.)
 */
internal fun skipIntervalShownAt(
    intervals: List<SkipInterval>,
    positionMs: Long,
): SkipInterval? {
    nextActiveSkipInterval(intervals, positionMs)?.let { return it }
    val positionSec = positionMs / 1000.0
    return intervals.find { interval ->
        isIntroSkipType(interval.type) &&
            positionSec >= interval.startTime - SKIP_INTRO_SHOW_BEFORE_SEC &&
            positionSec < interval.startTime
    }
}

internal fun SkipInterval.followingPostCreditsScene(
    intervals: List<SkipInterval>,
    durationMs: Long,
): SkipInterval? {
    if (type != "movie-credits" && type !in PlayerNextEpisodeRules.OUTRO_SEGMENT_TYPES) return null
    // Explicit post-credits scene from IntroDb
    val explicit = intervals.filter {
        it.type == "post-credits" && it.startTime.isFinite() && it.endTime.isFinite() &&
            it.startTime >= endTime && it.endTime > it.startTime &&
            // A different release can end before the submitted scene does; its start is still playable.
            (durationMs <= 0L || it.startTime * 1000.0 < durationMs)
    }.minByOrNull { it.startTime }
    if (explicit != null) return explicit
    // Heuristic: significant content after credits/outro suggests a post-credits scene.
    if (durationMs > 0L) {
        val creditsEndMs = (endTime * 1000.0).toLong()
        val gapMs = durationMs - creditsEndMs
        if (gapMs > PlayerNextEpisodeRules.POST_OUTRO_AUTOPLAY_GAP_MS) {
            return SkipInterval(
                startTime = endTime,
                endTime = durationMs / 1000.0,
                type = "post-credits",
                provider = "heuristic"
            )
        }
    }
    return null
}

internal fun isSkipIntroButtonVisible(
    hasActiveInterval: Boolean,
    dismissed: Boolean,
    controlsVisible: Boolean,
    autoHidden: Boolean,
): Boolean {
    val shouldShow = hasActiveInterval && (!dismissed || controlsVisible)
    return shouldShow && (!autoHidden || controlsVisible)
}

/**
 * Whether the Skip Intro button may accept D-pad focus.
 *
 * While the subtitle selection overlay is open, Skip Intro stays on screen but
 * must not be focusable — otherwise DPAD_DOWN past the last language/track card
 * escapes the overlay onto Skip Intro (#2874).
 */
internal fun isSkipIntroCanFocus(
    subtitleOverlayVisible: Boolean,
): Boolean = !subtitleOverlayVisible

internal fun skipIntroAutoHideRemainingMs(
    progress: Float,
    totalTimeoutMs: Int = SKIP_INTRO_AUTO_HIDE_TIMEOUT_MS,
): Int = ((1f - progress.coerceIn(0f, 1f)) * totalTimeoutMs).toInt().coerceAtLeast(1)
