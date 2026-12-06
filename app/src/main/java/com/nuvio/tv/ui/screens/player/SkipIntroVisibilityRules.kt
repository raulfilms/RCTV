package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval

internal const val SKIP_INTRO_AUTO_HIDE_TIMEOUT_MS = 10_000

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

/** RCTV: a runtime as metadata writes it ("155 min", "2h 35m", "2h", "155") in minutes; null if none. */
internal fun runtimeMinutesOf(text: String?): Int? {
    if (text.isNullOrBlank()) return null
    val hours = Regex("""(\d+)\s*h""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull()
    val minutes = Regex("""(\d+)\s*m""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull()
    if (hours != null) return hours * 60 + (minutes ?: 0)
    return minutes ?: Regex("""\d+""").find(text)?.value?.toIntOrNull()
}

internal fun nextActiveSkipInterval(
    intervals: List<SkipInterval>,
    positionMs: Long,
): SkipInterval? = findActiveSkipInterval(intervals, positionMs)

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
