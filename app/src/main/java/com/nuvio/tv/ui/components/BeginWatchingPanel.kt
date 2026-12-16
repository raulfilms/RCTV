package com.nuvio.tv.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.dvr.BeginOption

/**
 * RCTV (owner: "necesito que haga esto en los canales y programas grabados o en vivo del home", with a
 * photo of YouTube TV): a panel on the right, over Home, that asks "How would you like to begin
 * watching?". Home stays seen beside it. Focus starts on the first choice; Back closes it.
 *
 * RCTV (owner: "Resume from last watch"): the choices, in order: Watch Live (it's on now), Resume
 * from last watch (this profile watched it), Start from beginning (its recording, the provider's
 * catch-up, or the movie or episode from its start).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun BeginWatchingPanel(
    options: List<BeginOption>,
    onChoose: (BeginOption) -> Unit,
    onDismiss: () -> Unit
) {
    val firstRequester = remember { FocusRequester() }
    // The OK that opened it is let go here: it must not choose for the person.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repeat(12) {
            withFrameNanos { }
            if (runCatching { firstRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // Home beside it stays as it is (barely dimmed), as on YouTube TV.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0.15f) }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.34f)
                    .background(PanelColor)
                    .padding(horizontal = 32.dp, vertical = 40.dp)
                    .onPreviewKeyEvent { event ->
                        val native = event.nativeKeyEvent
                        val select = native.keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                            native.keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
                            native.keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                        if (select) {
                            if (native.action == AndroidKeyEvent.ACTION_DOWN && native.repeatCount == 0) ready = true
                            if (!ready) return@onPreviewKeyEvent true
                        }
                        false
                    },
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = stringResource(R.string.begin_watching_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color.White
                )
                Spacer(Modifier.height(28.dp))
                options.forEachIndexed { index, option ->
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    Choice(
                        icon = when (option) {
                            BeginOption.WATCH_LIVE -> Icons.Default.Sensors
                            BeginOption.RESUME -> Icons.Default.PlayArrow
                            BeginOption.START_OVER -> Icons.Default.SkipPrevious
                        },
                        label = stringResource(
                            when (option) {
                                BeginOption.WATCH_LIVE -> R.string.begin_watching_join_live
                                BeginOption.RESUME -> R.string.begin_watching_resume
                                BeginOption.START_OVER -> R.string.dvr_start_from_beginning
                            }
                        ),
                        onClick = { onChoose(option) },
                        modifier = if (index == 0) Modifier.focusRequester(firstRequester) else Modifier
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Choice(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = FocusedText,
            pressedContainerColor = Color.White,
            pressedContentColor = FocusedText
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private val PanelColor = Color(0xF2404B5B)
private val FocusedText = Color(0xFF16181D)
