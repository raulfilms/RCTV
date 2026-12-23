package com.nuvio.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.dvr.CloudDvr
import com.nuvio.tv.data.dvr.DvrLinks
import com.nuvio.tv.data.dvr.DvrRecording
import com.nuvio.tv.data.dvr.DvrStatus
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/*
 * RCTV Cloud DVR (owner: "que todo esté linkeado… si se está grabando el juego, salga en todos
 * lados que se está grabando"): the account's recordings for any screen, found the same way
 * everywhere ([DvrLinks]), and their mark: a red "● REC" while it's being recorded, "DVR" once
 * it's recorded.
 */

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DvrEntryPoint {
    fun cloudDvr(): CloudDvr
    fun showBells(): com.nuvio.tv.data.dvr.DvrShowBells
    /** RCTV (owner, 17 Dec): the Guide (its Schedules Direct pictures for the DVR). */
    fun guideLoader(): com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
    /** RCTV (owner, 18 Dec): a series' DVR button. */
    fun libraryShows(): com.nuvio.tv.data.dvr.DvrLibraryShows
    /** RCTV Key Plays (owner, 23 Dec 2026): a recorded game's key plays. */
    fun keyPlays(): com.nuvio.tv.core.player.DvrKeyPlaysLoader
}

/**
 * RCTV Key Plays (owner, 23 Dec 2026): [recording]'s key plays (a recorded game of a sport that has
 * them), asked for once it shows; null while they're asked for, or when it has none (yet).
 */
@Composable
fun rememberDvrKeyPlays(recording: DvrRecording?): com.nuvio.tv.data.dvr.DvrKeyPlays? {
    val context = LocalContext.current
    val keyPlays = androidx.compose.runtime.produceState<com.nuvio.tv.data.dvr.DvrKeyPlays?>(null, recording?.id) {
        val rec = recording ?: return@produceState
        if (!com.nuvio.tv.data.dvr.KeyPlaysFeature.ENABLED || !rec.playable || rec.espnEventId.isNullOrBlank()) return@produceState
        if (!com.nuvio.tv.data.dvr.DvrKeyPlays.isSportWithKeyPlays(rec.espnLeague)) return@produceState
        val entry = dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, DvrEntryPoint::class.java)
        entry.keyPlays().cached(rec.id)?.let { value = it }
        val url = entry.cloudDvr().playUrl(rec) ?: return@produceState
        value = entry.keyPlays().keyPlays(rec.id, url)?.takeIf { it.plays.isNotEmpty() }
    }
    return keyPlays.value
}

/** RCTV (owner, 17 Dec): the DVR show pages' bells. */
@Composable
fun rememberDvrShowBells(): com.nuvio.tv.data.dvr.DvrShowBells {
    val context = LocalContext.current
    return remember(context) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, DvrEntryPoint::class.java).showBells()
    }
}

@Composable
fun rememberCloudDvr(): CloudDvr {
    val context = LocalContext.current
    return remember(context) {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, DvrEntryPoint::class.java)
            .cloudDvr()
    }
}

/**
 * The account's recordings that can be watched (being recorded, or recorded), kept current: asked
 * for again at most every 15 seconds, only for an account that records.
 */
@Composable
fun rememberPlayableRecordings(refresh: Boolean = true): List<DvrRecording> {
    val dvr = rememberCloudDvr()
    if (refresh) LaunchedEffect(dvr) { if (dvr.enabled.value) dvr.refresh() }
    val recordings by dvr.recordings.collectAsState()
    return remember(recordings) { recordings.filter { it.playable } }
}

/** A game's recording, being recorded or recorded, wherever the game shows. */
@Composable
fun rememberGameRecording(game: SportsEvent): DvrRecording? {
    val dvr = rememberCloudDvr()
    val recordings = rememberPlayableRecordings()
    return remember(recordings, game.id, game.startTimeMs, game.homeTeamName, game.awayTeamName) {
        if (recordings.isEmpty()) null else DvrLinks.forGame(recordings, game, dvr.gameScore)
    }
}

/** A Guide program's recording, being recorded or recorded, wherever the program shows. */
@Composable
fun rememberProgramRecording(channel: LiveTvChannel, program: EpgProgram?): DvrRecording? {
    val dvr = rememberCloudDvr()
    val recordings = rememberPlayableRecordings()
    return remember(recordings, channel.id, program?.startMs, program?.title) {
        if (recordings.isEmpty() || program == null) null else DvrLinks.forProgram(recordings, channel, program, dvr.gameScore)
    }
}

/**
 * The recording's mark: a red "● REC" while it's being recorded, "DVR" once it's recorded; and
 * beside it a gold "★ PRIORITY" when it's recorded with priority (a backup version beside it).
 */
@Composable
fun DvrMark(
    recording: DvrRecording,
    fontSize: TextUnit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier
) {
    val recordingNow = recording.status == DvrStatus.RECORDING
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (recordingNow) "● " + stringResource(R.string.dvr_badge_recording) else stringResource(R.string.dvr_mark),
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(DvrMarkRed)
                .padding(horizontal = horizontalPadding, vertical = 1.dp)
        )
        if (recording.priority) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.dvr_priority_mark),
                color = Color.Black,
                fontSize = fontSize,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(DvrPriorityGold)
                    .padding(horizontal = horizontalPadding, vertical = 1.dp)
            )
        }
    }
}

private val DvrMarkRed = Color(0xFFE50914)
private val DvrPriorityGold = Color(0xFFFFC107)
