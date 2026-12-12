package com.nuvio.tv.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.EmptyScreenState
import com.nuvio.tv.ui.theme.NuvioTheme

/*
 * RCTV Cloud DVR (owner): the Library's DVR (in the Type menu): ON NOW on top, what's being
 * recorded while it's on (choosing one: Watch Live or Start from beginning); under it, DVR
 * COMPLETED, everything recorded (Play or Start from beginning). The account's recordings: every
 * profile sees them. They're kept 4 days.
 */

internal fun LazyGridScope.libraryDvrItems(
    onNow: List<LibraryDvrCard>,
    completed: List<LibraryDvrCard>,
    cardWidth: Dp,
    cardHeight: Dp,
    cornerRadius: Dp,
    onCardClick: (LibraryDvrCard) -> Unit
) {
    if (onNow.isEmpty() && completed.isEmpty()) {
        item(key = "dvr_empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyScreenState(
                title = stringResource(R.string.library_dvr_empty_title),
                subtitle = stringResource(R.string.library_dvr_empty_subtitle),
                icon = Icons.Default.FiberManualRecord
            )
        }
        return
    }
    if (onNow.isNotEmpty()) {
        item(key = "dvr_on_now_header", span = { GridItemSpan(maxLineSpan) }) {
            DvrSectionHeader(title = stringResource(R.string.library_dvr_on_now), live = true)
        }
        items(onNow, key = { "dvr_on_now_${it.recording.id}" }) { card ->
            DvrCard(card, cardWidth, cardHeight, cornerRadius, onCardClick)
        }
    }
    item(key = "dvr_completed_header", span = { GridItemSpan(maxLineSpan) }) {
        DvrSectionHeader(title = stringResource(R.string.library_dvr_completed), live = false)
    }
    if (completed.isEmpty()) {
        item(key = "dvr_completed_empty", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = stringResource(R.string.library_dvr_completed_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = NuvioTheme.colors.TextSecondary
            )
        }
    } else {
        items(completed, key = { "dvr_completed_${it.recording.id}" }) { card ->
            DvrCard(card, cardWidth, cardHeight, cornerRadius, onCardClick)
        }
    }
}

/** A DVR row's title: ON NOW with a red dot (it's live), DVR COMPLETED. */
@Composable
private fun DvrSectionHeader(title: String, live: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        if (live) {
            Spacer(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(DvrLiveRed)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleLarge,
            color = NuvioTheme.colors.TextPrimary,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
    }
}

@Composable
private fun DvrCard(
    card: LibraryDvrCard,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    onCardClick: (LibraryDvrCard) -> Unit
) {
    LibraryExtraCard(
        entry = card.entry,
        logos = card.logos,
        event = card.event,
        recording = card.recording,
        width = width,
        height = height,
        cornerRadius = cornerRadius,
        focusRequester = null,
        onFocused = {},
        onClick = { onCardClick(card) },
        onLongPress = {}
    )
}

private val DvrLiveRed = Color(0xFFFF453A)
