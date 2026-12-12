package com.nuvio.tv.ui.screens.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/*
 * RCTV Cloud DVR (owner): a game the account recorded (or is recording) can be watched whole from
 * its page (Watch DVR, beside Watch Recap), and its cards say so: "Recap · DVR" on a team's games,
 * a small DVR mark on the league's and Sports' game cards.
 */

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SportsDvrEntryPoint {
    fun cloudDvr(): CloudDvr
}

@Composable
private fun rememberCloudDvr(): CloudDvr {
    val context = LocalContext.current
    return remember(context) {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, SportsDvrEntryPoint::class.java)
            .cloudDvr()
    }
}

/**
 * Whether the game ([eventId], its Library id) has a recording that can be watched: being
 * recorded or recorded. The account's recordings are asked for again at most every 15 seconds.
 */
@Composable
internal fun rememberGameRecorded(eventId: String): Boolean {
    val dvr = rememberCloudDvr()
    LaunchedEffect(dvr) { if (dvr.enabled.value) dvr.refresh() }
    val recordings by dvr.recordings.collectAsState()
    return remember(recordings, eventId) { recordings.any { it.eventKey == eventId && it.playable } }
}

/** The small red DVR mark on a recorded game's card. */
@Composable
internal fun DvrMark(fontSize: TextUnit, horizontalPadding: Dp, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.sports_dvr_mark),
        color = Color.White,
        fontSize = fontSize,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(DvrRed)
            .padding(horizontal = horizontalPadding, vertical = 1.dp)
    )
}

private val DvrRed = Color(0xFFE50914)
