package com.nuvio.tv.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * RCTV Cloud DVR (owner, like YouTube TV): a recording's choices. While it's being recorded:
 * Watch Live, Resume from last watch (when this profile watched it) and Start from beginning; once
 * recorded: Resume from last watch and Start from beginning. Focus starts on the first one.
 */
@Composable
fun DvrChoiceDialog(
    title: String,
    subtitle: String?,
    firstLabel: String,
    onFirst: () -> Unit,
    secondLabel: String,
    onSecond: () -> Unit,
    onDismiss: () -> Unit,
    /** A choice between the two (Resume from last watch, after Watch Live); none when null. */
    middleLabel: String? = null,
    onMiddle: () -> Unit = {}
) {
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(12) {
            withFrameNanos { }
            if (runCatching { firstRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    NuvioDialog(
        onDismiss = onDismiss,
        title = title,
        subtitle = subtitle
    ) {
        Button(
            onClick = onFirst,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(firstRequester),
            colors = ButtonDefaults.colors(
                containerColor = NuvioTheme.colors.BackgroundCard,
                contentColor = NuvioTheme.colors.TextPrimary
            )
        ) {
            Text(firstLabel)
        }
        if (middleLabel != null) {
            Button(
                onClick = onMiddle,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) {
                Text(middleLabel)
            }
        }
        Button(
            onClick = onSecond,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.colors(
                containerColor = NuvioTheme.colors.BackgroundCard,
                contentColor = NuvioTheme.colors.TextPrimary
            )
        ) {
            Text(secondLabel)
        }
    }
}
