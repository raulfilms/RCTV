package com.nuvio.tv.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * RCTV (owner: Julio's TV off, the box left on, still counted as watching): "Are you still
 * watching?" over any screen. Any button press answers yes; no answer in 60 seconds is no.
 */
object StillWatching {
    internal var asking by mutableStateOf(false)
    private var answer: CompletableDeferred<Unit>? = null

    /** Asks; true when someone pressed a button within the minute. */
    suspend fun ask(): Boolean {
        val waiting = CompletableDeferred<Unit>()
        answer = waiting
        asking = true
        val yes = withTimeoutOrNull(ANSWER_MS) { waiting.await() } != null
        asking = false
        answer = null
        return yes
    }

    /** A button was pressed. */
    fun answered() {
        answer?.complete(Unit)
    }

    internal const val ANSWER_MS = 60_000L
}

@Composable
fun StillWatchingHost() {
    if (!StillWatching.asking) return
    var secondsLeft by remember { mutableIntStateOf((StillWatching.ANSWER_MS / 1000).toInt()) }
    val yes = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(12) {
            withFrameNanos { }
            if (runCatching { yes.requestFocus() }.getOrDefault(false)) return@repeat
        }
    }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft--
        }
    }
    NuvioDialog(
        onDismiss = { StillWatching.answered() },
        title = stringResource(R.string.still_watching_title),
        subtitle = stringResource(R.string.still_watching_countdown, secondsLeft)
    ) {
        Button(
            onClick = { StillWatching.answered() },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(yes),
            colors = ButtonDefaults.colors(
                containerColor = NuvioTheme.colors.BackgroundCard,
                contentColor = NuvioTheme.colors.TextPrimary
            )
        ) {
            Text(stringResource(R.string.still_watching_continue))
        }
    }
}
