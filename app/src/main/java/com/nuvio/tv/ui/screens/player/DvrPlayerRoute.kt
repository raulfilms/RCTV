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
 * RCTV (owner: "Resume from last watch"): a recording from where this profile left it ([resumeMs],
 * ms into it) or, null, from its beginning. Still being recorded: on its channel in the live TV
 * player (back and forward, and forward to live); recorded (or its channel isn't in the Guide): in
 * the recordings' player. Null when its playlist couldn't be had.
 */
suspend fun dvrPlayRoute(
    recording: DvrRecording,
    resumeMs: Long?,
    guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
    playUrl: suspend (DvrRecording) -> String?
): String? {
    dvrLiveRoute(recording, guide, resumeMs?.let { recording.recordedFromMs + it })?.let { return it }
    val url = playUrl(recording) ?: return null
    return dvrPlayerRoute(recording, url, fromBeginning = resumeMs == null)
}
