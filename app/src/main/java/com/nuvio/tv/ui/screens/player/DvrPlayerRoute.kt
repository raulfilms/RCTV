package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.CloudDvr
import com.nuvio.tv.data.dvr.DvrRecording
import com.nuvio.tv.ui.navigation.Screen

/**
 * RCTV Cloud DVR: the player's route for a recording (its playlist from the website, a few hours'
 * permission). [fromBeginning]: "Start from beginning"; otherwise it resumes where this profile left it.
 */
fun dvrPlayerRoute(recording: DvrRecording, playlistUrl: String, fromBeginning: Boolean): String =
    Screen.Player.createRoute(
        streamUrl = playlistUrl,
        title = recording.title,
        contentType = CloudDvr.PLAYER_CONTENT_TYPE,
        contentName = recording.title,
        backdrop = recording.imageUrl,
        logo = recording.channelLogo,
        videoId = "dvr:${recording.id}",
        // The address has no extension: this says it's an HLS playlist.
        filename = "recording.m3u8",
        startFromBeginning = fromBeginning
    )

/**
 * RCTV Cloud DVR (owner: "no quiero el player de las películas… el mismo player que tenga el canal en
 * vivo; para atrás o para adelante hasta llegar live"): a recording plays on its channel in the live
 * TV player, from [fromMs] (its start when not given): back and forward through the recording, and
 * forward (or Go Live) to the channel live. RCTV (owner, 16 Dec: "quiero que todo sea el mismo
 * player… como YouTube TV"): a finished recording too, not only one still being recorded. Null when
 * it can't be watched yet or its channel isn't in the Guide: then the recordings' player plays it.
 */
fun dvrLiveRoute(
    recording: DvrRecording,
    guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
    fromMs: Long? = null
): String? {
    if (!recording.playable) return null
    val snapshot = guide?.takeUnless { it.isPreview } ?: return null
    val channel = com.nuvio.tv.data.dvr.DvrLinks.channelOf(recording, snapshot.channels, snapshot.allChannels) ?: return null
    val start = (fromMs ?: recording.startMs).coerceAtLeast(recording.recordedFromMs)
    LiveDvrHandoff.set(channel.id, start, recording.id)
    return Screen.Player.createRoute(
        streamUrl = channel.streamUrl,
        title = channel.name,
        contentType = "live",
        contentName = channel.name,
        logo = channel.logoUrl
    )
}

/**
 * RCTV (owner, 17 Dec 2026: "no me pongas el canal, yo quiero ver lo que está grabado… en el mismo
 * player que tiene Live TV… que salga rápido, ya está grabado"): the recording plays at once from its
 * own playlist, from [fromMs] (its start when not given), on its channel in the live TV player
 * ([LiveDvrHandoff.open]): never the channel live first, and without waiting for the Guide (a Guide
 * still loading, or slower than a minute, used to leave the channel live). Null when it can't be
 * watched yet, its channel isn't in the Guide, or its playlist couldn't be had.
 */
suspend fun dvrOpenRoute(
    recording: DvrRecording,
    guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
    fromMs: Long?,
    playUrl: suspend (DvrRecording) -> String?
): String? {
    if (!recording.playable) return null
    val snapshot = guide ?: return null
    val channel = com.nuvio.tv.data.dvr.DvrLinks.channelOf(recording, snapshot.channels, snapshot.allChannels) ?: return null
    val url = playUrl(recording)?.takeIf { it.isNotBlank() } ?: return null
    val from = (fromMs ?: recording.startMs).coerceAtLeast(recording.recordedFromMs)
    val until = when {
        recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING -> Long.MAX_VALUE
        recording.durationSeconds > 0L -> recording.recordedFromMs + recording.durationSeconds * 1000L
        else -> recording.endedAtMs ?: recording.endMs
    }
    LiveDvrHandoff.open(
        channel,
        LiveDvrStart(
            url = url,
            startPositionMs = recording.positionAt(from),
            segmentStartMs = recording.recordedFromMs,
            segmentEndMs = until,
            cloud = true,
            recordingId = recording.id
        ),
        recording
    )
    return Screen.Player.createRoute(
        streamUrl = url,
        title = channel.name,
        contentType = "live",
        contentName = channel.name,
        logo = channel.logoUrl,
        // The address has no extension: this says it's an HLS playlist.
        filename = "recording.m3u8"
    )
}

/**
 * RCTV (owner: "Resume from last watch"): a recording from where this profile left it ([resumeMs],
 * ms into it) or, null, from its beginning, on its channel in the live TV player ([dvrOpenRoute]);
 * the recordings' player only when its channel isn't in the Guide. Null when its playlist couldn't be had.
 */
suspend fun dvrPlayRoute(
    recording: DvrRecording,
    resumeMs: Long?,
    guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
    playUrl: suspend (DvrRecording) -> String?
): String? {
    dvrOpenRoute(recording, guide, resumeMs?.let { recording.recordedFromMs + it }, playUrl)?.let { return it }
    val url = playUrl(recording) ?: return null
    return dvrPlayerRoute(recording, url, fromBeginning = resumeMs == null)
}
