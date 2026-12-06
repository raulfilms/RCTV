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
