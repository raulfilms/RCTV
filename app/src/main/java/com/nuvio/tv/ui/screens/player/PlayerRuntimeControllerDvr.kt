package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.CloudDvr
import com.nuvio.tv.data.dvr.DvrProgressStore
import com.nuvio.tv.domain.model.WatchProgress

/**
 * RCTV Cloud DVR: a recording plays like a video, with where each profile stopped kept on this TV
 * (recordings are the account's; how far each profile got is its own). It never goes to the movies'
 * and series' watch history (a recording is deleted after 4 days); since 22 Dec 2026 where it was left
 * goes to the account through [com.nuvio.tv.data.dvr.CloudDvr], for Home's Continue Watching.
 */
internal val PlayerRuntimeController.isDvrPlayback: Boolean
    get() = contentType.equals(CloudDvr.PLAYER_CONTENT_TYPE, ignoreCase = true)

/** The recording's id (the player's video id is "dvr:<id>"). */
internal fun PlayerRuntimeController.dvrRecordingId(): String? {
    val video = currentVideoId ?: return null
    if (!video.startsWith(DVR_VIDEO_PREFIX)) return null
    return video.removePrefix(DVR_VIDEO_PREFIX).takeIf { it.isNotBlank() }
}

internal fun PlayerRuntimeController.saveDvrProgress(positionMs: Long, durationMs: Long) {
    val id = dvrRecordingId() ?: return
    DvrProgressStore(context).save(profileId, id, positionMs, durationMs)
}

internal fun PlayerRuntimeController.loadDvrResumeProgress(): WatchProgress? {
    val id = dvrRecordingId() ?: return null
    val (position, duration) = DvrProgressStore(context).load(profileId, id) ?: return null
    if (position < 1_000L) return null
    return WatchProgress(
        contentId = DVR_VIDEO_PREFIX + id,
        contentType = CloudDvr.PLAYER_CONTENT_TYPE,
        name = contentName ?: title,
        poster = null,
        backdrop = null,
        logo = null,
        videoId = DVR_VIDEO_PREFIX + id,
        season = null,
        episode = null,
        episodeTitle = null,
        position = position,
        duration = duration,
        lastWatched = System.currentTimeMillis(),
        // A recording still growing has no final length yet: resumed wherever it was left.
        progressPercent = if (duration <= 0L) 5f else null
    )
}

private const val DVR_VIDEO_PREFIX = "dvr:"
