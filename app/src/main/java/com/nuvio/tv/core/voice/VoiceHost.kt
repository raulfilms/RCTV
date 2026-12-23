package com.nuvio.tv.core.voice

import android.Manifest
import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.navigation.NavHostController
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.navigation.Screen

private const val MIC_PERMISSION_REQUEST = 4711

/**
 * RCTV (owner, 23 Dec 2026): what the remote's microphone asked for, done (MainActivity draws it over
 * every screen, only when [VoiceControl.ENABLED]); and the bubble at the bottom with what was heard.
 * Anything opened takes the place of a player that was playing (never two at once).
 */
@Composable
fun VoiceHost(navController: NavHostController, controller: VoiceController, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val go: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(Screen.Player.route) { inclusive = true }
            launchSingleTop = true
        }
    }
    val playChannel: (LiveTvChannel) -> Unit = { channel ->
        go(
            Screen.Player.createRoute(
                streamUrl = channel.streamUrl,
                title = channel.name,
                contentType = "live",
                contentName = channel.name,
                logo = channel.logoUrl
            )
        )
    }
    // A live game as Sports plays it: its channel, and "Start from beginning" when it's being recorded.
    val openGame = com.nuvio.tv.ui.screens.sports.rememberSportsGameOpener(
        onOpenGamePage = { event -> go(com.nuvio.tv.ui.navigation.gameDetailRoute(event)) },
        onPlayChannel = playChannel,
        onOpenRoute = go
    )
    LaunchedEffect(controller) {
        controller.actions.collect { action ->
            when (action) {
                is VoiceAction.OpenRoute -> go(action.route)
                is VoiceAction.PlayChannel -> playChannel(action.channel)
                is VoiceAction.PlayGame -> openGame(action.event)
                VoiceAction.AskMicPermission -> (context as? Activity)?.let {
                    ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.RECORD_AUDIO), MIC_PERMISSION_REQUEST)
                }
            }
        }
    }
    val bubble by controller.bubble.collectAsState()
    VoiceBubbleView(bubble, modifier)
}

/** Small, at the bottom: "Listening…", then what was heard and what happened. */
@Composable
private fun VoiceBubbleView(current: VoiceBubble?, modifier: Modifier) {
    // The last one stays drawn while it fades out.
    val last = remember { mutableStateOf<VoiceBubble?>(null) }
    if (current != null) last.value = current
    val bubble = last.value
    AnimatedVisibility(visible = current != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Row(
            modifier = Modifier
                .padding(bottom = 40.dp)
                .widthIn(max = 640.dp)
                .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = null,
                tint = if (bubble is VoiceBubble.Listening) Color(0xFFFF3B30) else Color.White,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                when (bubble) {
                    VoiceBubble.Listening -> Text(
                        text = stringResource(R.string.voice_listening),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    is VoiceBubble.Heard -> {
                        if (bubble.text.isNotBlank()) {
                            Text(
                                text = "\u201C${bubble.text}\u201D",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        bubble.message?.let {
                            Text(text = it, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    null -> Unit
                }
            }
        }
    }
}
