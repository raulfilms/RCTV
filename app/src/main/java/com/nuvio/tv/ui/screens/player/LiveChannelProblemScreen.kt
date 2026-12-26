package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.RctvBackground
import com.nuvio.tv.ui.theme.RctvCornerLogo
import com.nuvio.tv.ui.theme.RctvDesign

/** His warning circle's amber. */
private val WarningAmber = Color(0xFFF5A623)

/**
 * RCTV redesign (owner, 26 Dec 2026): a live channel that isn't working (not found, no video, not
 * loading, after RCTV's own tries): his "There's a problem with this channel." on the app's
 * background, the RCTV logo top right. No button: Back leaves the player, as on any error (the
 * player's own Back), and another channel is chosen from there.
 */
@Composable
internal fun LiveChannelProblemScreen(modifier: Modifier = Modifier) {
    // The screen holds the remote (nothing hidden behind it reacts); Back goes on to the player.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { event -> event.key != Key.Back && event.key != Key.Escape }
            .focusable()
    ) {
        RctvBackground()
        RctvCornerLogo(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 50.dp, end = 60.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 80.dp)
                .widthIn(max = 640.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(WarningAmber, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "!",
                    color = Color.White,
                    fontFamily = RctvDesign.TitleFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp
                )
            }
            Spacer(modifier = Modifier.height(26.dp))
            Text(
                text = stringResource(R.string.rctv_channel_problem_title),
                color = Color.White,
                fontFamily = RctvDesign.TitleFont,
                fontWeight = FontWeight.Bold,
                fontSize = 23.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.rctv_channel_problem_body),
                color = RctvDesign.TextMuted,
                fontFamily = RctvDesign.BodyFont,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
