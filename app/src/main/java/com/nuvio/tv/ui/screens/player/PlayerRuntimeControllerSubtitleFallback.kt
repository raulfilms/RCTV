package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.core.bugreport.BugReportLog
import com.nuvio.tv.domain.model.Subtitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * RCTV (owner: an NCIS episode on the Shield played with no subtitles, and he had to pick one from
 * Open Subtitles by hand). Three things, nothing else about subtitles changes:
 *
 * 1. Once the video has started, if no subtitle is on yet (the choice waited for the video, which was
 *    going on from where it was left), the preferred language is looked for again.
 * 2. A subtitle the app put on by itself that can't be shown (its file didn't download, or has no
 *    lines) gives way to the next one of its language, a few at most. One chosen by hand is left.
 * 3. Each step goes to the bug report's list ([BugReportLog], which the TV never cuts): which one
 *    went on and how, its lines, what failed. Never an address.
 */

/** After the first frame, the second look for the preferred subtitle. */
private const val SUBTITLE_RETRY_AFTER_START_MS = 3_000L
private const val SUBTITLE_RETRY_LOOKS = 3
/** Files of a language tried in a row when the one put on can't be shown. */
private const val MAX_SUBTITLE_FALLBACKS = 4
/** Waited before the next file (a site that refused one often refuses the next right away). */
private const val SUBTITLE_FALLBACK_WAIT_MS = 1_500L

/** One subtitle step for the bug report. */
internal fun noteSubtitleStep(text: String) {
    BugReportLog.event("subtitles", text)
}

/** "OpenSubtitles v3 · en" (never its address). */
internal fun Subtitle.reportName(): String = "${addonName.ifBlank { "addon" }} · $lang"

/** A short reason from an error, without any address in it. */
internal fun Throwable.reportReason(): String =
    (message ?: javaClass.simpleName).substringBefore("http").trim().take(80).ifBlank { javaClass.simpleName }

/** The subtitle is going on: put on by the app ([byApp]) or chosen by hand. */
internal fun PlayerRuntimeController.noteSubtitleGoingOn(subtitle: Subtitle, byApp: Boolean) {
    appChosenSubtitleKey = if (byApp) addonSubtitleKey(subtitle) else null
    noteSubtitleStep("on: ${subtitle.reportName()} (${if (byApp) "by the app" else "by hand"})")
}

/** 1. Once the video has started: the preferred subtitle again, when none is on yet. */
internal fun PlayerRuntimeController.retryPreferredSubtitleAfterStart() {
    if (isLiveTvPlayback) return
    subtitleRetryAfterStartJob?.cancel()
    val stream = currentStreamUrl
    subtitleRetryAfterStartJob = scope.launch {
        // A few looks (the video can be buffering at the first one): until one is on.
        repeat(SUBTITLE_RETRY_LOOKS) {
            delay(SUBTITLE_RETRY_AFTER_START_MS)
            if (currentStreamUrl != stream) return@launch
            val state = _uiState.value
            if (state.selectedAddonSubtitle != null || state.selectedSubtitleTrackIndex >= 0) return@launch
            // Turned off or chosen by hand (now or remembered): left as it is.
            if (isUserExplicitSubtitleSelection || subtitleDisabledByPersistedPreference) return@launch
            if (rememberedTrackPreference?.subtitle == PlayerRuntimeController.RememberedSubtitleSelection.Disabled) return@launch
            if (subtitleLanguageTargets().isEmpty()) return@launch
            // Still coming: they're looked at as soon as they're in, as always.
            if (state.isLoadingAddonSubtitles) return@launch
            noteSubtitleStep("none on after the start (${state.addonSubtitles.size} found): looked for again")
            tryAutoSelectPreferredSubtitleFromAvailableTracks()
        }
    }
}

/**
 * 2. [subtitle] couldn't be shown ([why]). Put on by the app: the next of its language that hasn't
 * failed goes on (after a moment). Chosen by hand: left, only noted.
 */
internal fun PlayerRuntimeController.onAddonSubtitleNotShown(subtitle: Subtitle, why: String) {
    val key = addonSubtitleKey(subtitle)
    noteSubtitleStep("couldn't show ${subtitle.reportName()}: $why")
    if (failedSubtitleStream != currentStreamUrl) {
        failedSubtitleStream = currentStreamUrl
        failedSubtitleKeys.clear()
    }
    failedSubtitleKeys += key
    if (appChosenSubtitleKey != key) return
    if (failedSubtitleKeys.size > MAX_SUBTITLE_FALLBACKS) {
        noteSubtitleStep("gave up after ${failedSubtitleKeys.size} files of ${subtitle.lang}")
        return
    }
    val stream = currentStreamUrl
    val next = _uiState.value.addonSubtitles.firstOrNull { other ->
        PlayerSubtitleUtils.matchesLanguageCode(other.lang, subtitle.lang) &&
            addonSubtitleKey(other) !in failedSubtitleKeys
    }
    if (next == null) {
        noteSubtitleStep("no other ${subtitle.lang} file to try")
        return
    }
    // Apart from the subtitle's own work (putting the next one on stops that).
    scope.launch {
        delay(SUBTITLE_FALLBACK_WAIT_MS)
        if (currentStreamUrl != stream) return@launch
        // Something else went on meanwhile (by hand, off, or another one): left.
        if (appChosenSubtitleKey != key) return@launch
        val state = _uiState.value
        if (state.selectedSubtitleTrackIndex >= 0) return@launch
        val now = state.selectedAddonSubtitle
        if (now != null && addonSubtitleKey(now) != key) return@launch
        noteSubtitleStep("trying the next ${subtitle.lang} file")
        noteSubtitleGoingOn(next, byApp = true)
        selectAddonSubtitle(next)
    }
}
