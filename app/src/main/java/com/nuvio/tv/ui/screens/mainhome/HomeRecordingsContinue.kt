package com.nuvio.tv.ui.screens.mainhome

import com.nuvio.tv.data.dvr.CloudDvr
import com.nuvio.tv.data.dvr.DvrContinue
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.components.DVR_CONTINUE_PREFIX
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem

/**
 * RCTV (owner, 22 Dec 2026: "en el continue watching del home… también shows y deportes que están
 * grabados, que se están viendo"): a recording this profile started and didn't finish, as a Continue
 * Watching card: its show's name (a series' own), its episode's name or a game's channel under it,
 * where it was left and how much is left. [picture]: the recording's (as the DVR shows it).
 */
internal fun dvrContinueItem(item: DvrContinue, picture: String?): ContinueWatchingItem.InProgress {
    val recording = item.recording
    // RCTV (owner, 1 Jan 2027): a game by its two teams, not by the team it's recorded for.
    val title = com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recording)
        ?: recording.ruleTitle.takeIf { it.isNotBlank() && recording.ruleId != null } ?: recording.title
    return ContinueWatchingItem.InProgress(
        progress = WatchProgress(
            contentId = DVR_CONTINUE_PREFIX + recording.id,
            contentType = CloudDvr.PLAYER_CONTENT_TYPE,
            name = title,
            poster = picture,
            backdrop = picture,
            logo = null,
            videoId = DVR_CONTINUE_PREFIX + recording.id,
            season = null,
            episode = null,
            episodeTitle = recording.subtitle.takeIf { it.isNotBlank() && it != title },
            position = item.resumeMs,
            duration = item.lengthMs,
            lastWatched = item.watchedAtMs
        )
    )
}

/**
 * RCTV (owner: "mezclado por fecha"): the recordings among the row's series and movies by when each
 * was last watched (newest first); the row's own order stays as it is.
 */
internal fun mergeContinueWatching(
    items: List<ContinueWatchingItem>,
    recordings: List<ContinueWatchingItem.InProgress>
): List<ContinueWatchingItem> {
    if (recordings.isEmpty()) return items
    val sorted = recordings.sortedByDescending { it.progress.lastWatched }
    val out = ArrayList<ContinueWatchingItem>(items.size + sorted.size)
    var next = 0
    for (item in items) {
        val at = lastWatchedOf(item)
        while (next < sorted.size && sorted[next].progress.lastWatched > at) out += sorted[next++]
        out += item
    }
    while (next < sorted.size) out += sorted[next++]
    return out
}

private fun lastWatchedOf(item: ContinueWatchingItem): Long = when (item) {
    is ContinueWatchingItem.InProgress -> item.progress.lastWatched
    is ContinueWatchingItem.NextUp -> item.info.lastWatched
}
