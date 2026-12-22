package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.nuvio.tv.data.dvr.BeginOption
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem

/**
 * RCTV (owner: "las películas… si la película ya la estabas viendo, te va a decir resume from last
 * watch o start from beginning"): Continue Watching's card. A movie or episode in progress asks
 * first, in the panel on the right: Resume from last watch, or Start from beginning. The next
 * episode (not started yet), a row with no "Start from beginning" ([onStartFromBeginning] null) or
 * a title that can't be played (its own message) goes on as before. Returns the card's click.
 */
@Composable
fun continueWatchingClick(
    onItemClick: (ContinueWatchingItem) -> Unit,
    onStartFromBeginning: ((ContinueWatchingItem) -> Unit)?
): (ContinueWatchingItem) -> Unit {
    val availability = LocalPlaybackAvailability.current
    var asking by remember { mutableStateOf<ContinueWatchingItem?>(null) }
    val resume by rememberUpdatedState(onItemClick)
    val fromBeginning by rememberUpdatedState(onStartFromBeginning)
    val playback by rememberUpdatedState(availability)
    asking?.let { item ->
        BeginWatchingPanel(
            options = RESUME_OR_START_OVER,
            onChoose = { option ->
                asking = null
                if (option == BeginOption.START_OVER) fromBeginning?.invoke(item) else resume(item)
            },
            onDismiss = { asking = null }
        )
    }
    return remember {
        { item: ContinueWatchingItem ->
            // A recording (Home's) asks in Home's own panel (Watch Live while it's on).
            if (item is ContinueWatchingItem.InProgress && !item.isRecording() && fromBeginning != null && playback.canStream(item)) {
                asking = item
            } else {
                resume(item)
            }
        }
    }
}

private val RESUME_OR_START_OVER = listOf(BeginOption.RESUME, BeginOption.START_OVER)

/** RCTV: what a recording's card in Continue Watching carries as its id ("dvr:" + the recording's). */
const val DVR_CONTINUE_PREFIX = "dvr:"

/**
 * RCTV (owner, 22 Dec 2026): an account's recording (a show or a game) in Home's Continue Watching,
 * not a movie or an episode.
 */
fun ContinueWatchingItem.isRecording(): Boolean =
    this is ContinueWatchingItem.InProgress &&
        progress.contentType == com.nuvio.tv.data.dvr.CloudDvr.PLAYER_CONTENT_TYPE &&
        progress.contentId.startsWith(DVR_CONTINUE_PREFIX)

/** The recording's id of a recording's card, else null. */
fun ContinueWatchingItem.recordingId(): String? =
    if (isRecording()) (this as ContinueWatchingItem.InProgress).progress.contentId.removePrefix(DVR_CONTINUE_PREFIX) else null
