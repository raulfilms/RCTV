package com.nuvio.tv.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.dvr.DvrPriorityHolder
import com.nuvio.tv.data.dvr.DvrPriorityResult
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/*
 * RCTV Cloud DVR ★ PRIORITY (owner): beside "Add to Library" (a game's page, the Guide and a channel's
 * page, Sports, leagues and teams). A recording with priority is recorded twice at once (a main
 * version and a backup); when the main one fails, the backup goes on from the same moment. At most 2
 * at a time per account: a third one asks, in the middle of the screen, which of the 2 gives it up
 * ("No thanks": it's recorded normally).
 */

/** What a ★ PRIORITY button shows and does. */
class DvrPriorityState(val on: Boolean, val busy: Boolean, val toggle: () -> Unit)

/** A ★ PRIORITY asked for while 2 others have it at that time: the dialog's question. */
private class PendingPriority(
    val title: String,
    val holders: List<DvrPriorityHolder>,
    val ask: suspend (replaceId: String) -> DvrPriorityResult
)

private object DvrPriorityPrompt {
    var pending by mutableStateOf<PendingPriority?>(null)
}

// The website is asked even when the screen that asked closes meanwhile (a menu closes at once).
private val PriorityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/**
 * The ★ PRIORITY button's state for an event, or null when it isn't shown (the account doesn't
 * record, or the event is over). Pressing it on an event not in the Library yet adds it first
 * ([addToLibrary]), then gives it priority.
 */
@Composable
fun rememberDvrPriority(
    eventKey: String?,
    title: String,
    recordable: Boolean,
    inLibrary: Boolean,
    addToLibrary: () -> Unit,
    game: SportsEvent? = null,
    channel: LiveTvChannel? = null,
    program: EpgProgram? = null
): DvrPriorityState? {
    val dvr = rememberCloudDvr()
    val enabled by dvr.enabled.collectAsState()
    val recordings by dvr.recordings.collectAsState()
    var busy by remember(eventKey) { mutableStateOf(false) }
    val context = LocalContext.current.applicationContext
    if (!enabled || !recordable || eventKey.isNullOrBlank()) return null
    val current = remember(recordings, eventKey, game?.id, channel?.id, program?.startMs) {
        dvr.activeRecordingFor(eventKey, game, channel, program)
    }
    val on = current?.priority == true
    return DvrPriorityState(on = on, busy = busy, toggle = toggle@{
        if (busy) return@toggle
        busy = true
        if (!on && !inLibrary) addToLibrary()
        PriorityScope.launch {
            try {
                val result = dvr.setPriority(eventKey, !on, game = game, channel = channel, program = program)
                handle(context, title, result) { replaceId ->
                    dvr.setPriority(eventKey, true, replaceId = replaceId, game = game, channel = channel, program = program)
                }
            } finally {
                busy = false
            }
        }
    })
}

private fun handle(
    context: android.content.Context,
    title: String,
    result: DvrPriorityResult,
    askAgain: suspend (String) -> DvrPriorityResult
) {
    val message = when (result) {
        is DvrPriorityResult.Done -> if (result.on) R.string.dvr_priority_on else R.string.dvr_priority_off
        is DvrPriorityResult.Conflict -> {
            if (result.holders.isEmpty()) {
                R.string.dvr_priority_failed
            } else {
                DvrPriorityPrompt.pending = PendingPriority(title, result.holders, askAgain)
                null
            }
        }
        DvrPriorityResult.NotRecording -> R.string.dvr_priority_not_recording
        DvrPriorityResult.Failed -> R.string.dvr_priority_failed
    }
    if (message != null) com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

/** The button's words: "Prioritize", or "Priority on" (with a ★ before them, for a button without an icon). */
@Composable
fun dvrPriorityLabel(state: DvrPriorityState, star: Boolean = false): String {
    val words = stringResource(if (state.on) R.string.dvr_priority_button_on else R.string.dvr_priority_button)
    return if (star) "★ $words" else words
}

/**
 * The question for a third ★ PRIORITY (once, over every screen): "Record … with priority?", the 2
 * that have it (choosing one takes it from that one and gives it to this one), and "No thanks"
 * (this one is recorded normally).
 */
@Composable
fun DvrPriorityDialogHost() {
    val pending = DvrPriorityPrompt.pending ?: return
    val context = LocalContext.current.applicationContext
    var busy by remember(pending) { mutableStateOf(false) }
    val firstRequester = remember(pending) { FocusRequester() }
    LaunchedEffect(pending) {
        repeat(12) {
            withFrameNanos { }
            if (runCatching { firstRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    val dismiss = { DvrPriorityPrompt.pending = null }
    NuvioDialog(
        onDismiss = dismiss,
        title = stringResource(R.string.dvr_priority_conflict_title, pending.title),
        subtitle = stringResource(R.string.dvr_priority_conflict_subtitle)
    ) {
        pending.holders.forEachIndexed { index, holder ->
            Button(
                onClick = click@{
                    if (busy) return@click
                    busy = true
                    PriorityScope.launch {
                        val result = pending.ask(holder.id)
                        DvrPriorityPrompt.pending = null
                        handle(context, pending.title, result, pending.ask)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (index == 0) Modifier.focusRequester(firstRequester) else Modifier),
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) {
                Text(
                    if (holder.channelName.isBlank()) holder.title
                    else stringResource(R.string.dvr_priority_holder, holder.title, holder.channelName),
                    maxLines = 1
                )
            }
        }
        Button(
            onClick = dismiss,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.colors(
                containerColor = NuvioTheme.colors.BackgroundCard,
                contentColor = NuvioTheme.colors.TextPrimary
            )
        ) {
            Text(stringResource(R.string.dvr_priority_no_thanks))
        }
    }
}
