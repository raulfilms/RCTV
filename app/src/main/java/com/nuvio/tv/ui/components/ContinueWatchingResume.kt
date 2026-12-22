package com.nuvio.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.data.dvr.BeginOption
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.livetv.TitleChoicePanel
import com.nuvio.tv.ui.util.localizeEpisodeTitle

/**
 * RCTV (owner: "las películas… si la película ya la estabas viendo, te va a decir resume from last
 * watch o start from beginning"): Continue Watching's card. A movie or episode in progress asks
 * first, in the panel on the right (the Guide's): Resume from last watch, or Watch From Beginning. The next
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
        // RCTV (owner, 22 Dec 2026, with a photo of the Guide's panel: "que sea igual que el live guide"):
        // the title's backdrop with its logo, its episode and genres, how much is left, its
        // description, then Resume from last watch / Watch From Beginning.
        val context = LocalContext.current
        val progress = (item as? ContinueWatchingItem.InProgress)?.progress
        val meta = progress?.let { playback.knownMeta(it.contentType, it.contentId) }
        val strResume = stringResource(R.string.cw_resume)
        val strPercent = stringResource(R.string.cw_percent_watched)
        val strHoursMin = stringResource(R.string.cw_hours_min_remaining)
        val strMin = stringResource(R.string.cw_min_remaining)
        val inProgress = item as? ContinueWatchingItem.InProgress
        val details = remember(item, meta) {
            val episode = progress?.let { p ->
                val season = p.season
                val number = p.episode
                val name = p.episodeTitle?.localizeEpisodeTitle(context)?.trim()?.takeIf { it.isNotEmpty() }
                when {
                    season == null || number == null -> null
                    name != null -> context.getString(R.string.cw_season_episode_title, season, number, name)
                    else -> context.getString(R.string.cw_season_episode, season, number)
                }
            }
            val genres = (inProgress?.genres?.takeIf { it.isNotEmpty() } ?: meta?.genres.orEmpty()).take(2)
            val year = if (episode == null) (inProgress?.releaseInfo ?: meta?.releaseInfo)?.takeIf { it.isNotBlank() } else null
            (listOfNotNull(episode, year) + genres).joinToString(" · ")
        }
        val left = progress?.let { formatContinueWatchingProgressLabel(it, strResume, strPercent, strHoursMin, strMin) }
        TitleChoicePanel(
            name = progress?.name.orEmpty(),
            backdrop = inProgress?.customLandscapePoster ?: progress?.backdrop ?: inProgress?.episodeThumbnail ?: progress?.poster,
            logo = progress?.logo,
            detailsLine = details,
            infoLine = left,
            description = inProgress?.episodeDescription?.takeIf { it.isNotBlank() } ?: meta?.description,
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
