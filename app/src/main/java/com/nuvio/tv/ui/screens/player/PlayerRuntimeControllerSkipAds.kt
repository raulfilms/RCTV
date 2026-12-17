package com.nuvio.tv.ui.screens.player

import androidx.media3.exoplayer.SeekParameters
import com.nuvio.tv.data.dvr.DvrAdBreaks
import com.nuvio.tv.data.repository.SkipInterval
import kotlinx.coroutines.flow.update

/**
 * RCTV Skip Ads (see [SkipAdsRules]): a finished recording, in the recordings' player or (RCTV,
 * owner, 16 Dec: "todo el mismo player") in the live TV player; never live nor in a recording still
 * being recorded (its breaks aren't found until it's finished).
 */
internal fun PlayerRuntimeController.syncDvrAdIntervals() {
    val id = adRecordingId()
    if (id == null) {
        // Live again after the account's recording: its breaks go with it.
        if (isLiveTvPlayback && skipIntervals.isNotEmpty()) skipIntervals = emptyList()
        return
    }
    val wanted = SkipAdsRules.withGoBack(DvrAdBreaks.of(id), adGoBack)
    if (skipIntervals != wanted) skipIntervals = wanted
}

/** The account's recording playing, whose ad breaks Skip Ads uses (null: none plays). */
internal fun PlayerRuntimeController.adRecordingId(): String? = when {
    isDvrPlayback -> dvrRecordingId()
    isLiveTvPlayback && liveCloudRecordingPlayback -> liveCloudRecordingId
    else -> null
}

/** Automatic: [ad] skipped as it starts, then "Ad skipped · Go back" for a few seconds. */
internal fun PlayerRuntimeController.skipAdByItself(ad: SkipInterval) {
    skipInterval(ad)
    adGoBackToSec = ad.startTime
    adGoBack = SkipAdsRules.goBackAfter(ad)
    syncDvrAdIntervals()
}

/** "Go back": to the start of the break just skipped; it isn't skipped again by itself. */
internal fun PlayerRuntimeController.goBackToSkippedAd(): Boolean {
    val toMs = (adGoBackToSec * 1000).toLong()
    adGoBack = null
    syncDvrAdIntervals()
    seekPlaybackTo(toMs, SeekParameters.EXACT, exactOnMpv = true)
    scheduleProgressSyncAfterSeek()
    _uiState.update { it.copy(activeSkipInterval = null, skipIntervalDismissed = true) }
    return true
}
