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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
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
 * RCTV Cloud DVR (owner): the Library's DVR (in the Type menu), the account's recordings: every
 * profile sees them, whoever added them (owner: "el DVR es mutuo de la cuenta"); only the profile
 * that added a show or team can stop it, from its own Library. ON NOW on top, what's being recorded
 * while it's on (choosing one: Watch Live or Start from beginning); under it, DVR COMPLETED by show
 * (owner: "van a DVR, van a ver The Five. Y aprieta The Five, entra con los episodios grabados"): a
 * show's tile (news, a TV show, a team) opens its recordings, newest first ([openedShow]); one event
 * added by itself plays from its card. They're kept 4 days.
 */
internal fun LazyGridScope.libraryDvrItems(
    onNow: List<LibraryDvrCard>,
    shows: List<LibraryDvrShow>,
    openedShow: LibraryDvrShow?,
    cardWidth: Dp,
    cardHeight: Dp,
    cornerRadius: Dp,
    onCardClick: (LibraryDvrCard) -> Unit,
    onShowClick: (LibraryDvrShow) -> Unit,
    /** The first recording of the show just opened (focused when it opens). */
    openedFocus: FocusRequester,
    /** The tile of the show just closed (focused again when it closes). */
    returnFocus: FocusRequester,
    returnKey: String?
) {
    if (openedShow != null) {
        item(key = "dvr_show_header", span = { GridItemSpan(maxLineSpan) }) {
            DvrSectionHeader(
                title = openedShow.show.title,
                live = false,
                detail = recordedCount(openedShow.cards.size)
            )
        }
        itemsIndexed(openedShow.cards, key = { _, card -> "dvr_show_${card.recording.id}" }) { index, card ->
            DvrCard(card, cardWidth, cardHeight, cornerRadius, onCardClick, if (index == 0) openedFocus else null)
        }
        return
    }
    if (onNow.isEmpty() && shows.isEmpty()) {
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
    if (shows.isEmpty()) {
        item(key = "dvr_completed_empty", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = stringResource(R.string.library_dvr_completed_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = NuvioTheme.colors.TextSecondary
            )
        }
    } else {
        items(shows, key = { "dvr_completed_${it.show.key}" }) { show ->
            val focus = if (show.show.key == returnKey) returnFocus else null
            val single = show.cards.singleOrNull()
            if (!show.show.isGroup && single != null) {
                DvrCard(single, cardWidth, cardHeight, cornerRadius, onCardClick, focus)
            } else {
                DvrShowCard(show, cardWidth, cardHeight, cornerRadius, onShowClick, focus)
            }
        }
    }
}

/** A DVR row's title: ON NOW with a red dot (it's live), DVR COMPLETED. */
@Composable
private fun DvrSectionHeader(title: String, live: Boolean, detail: String? = null) {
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
        if (detail != null) {
            Text(
                text = "  ·  $detail",
                style = MaterialTheme.typography.titleMedium,
                color = NuvioTheme.colors.TextSecondary
            )
        }
    }
}

@Composable
private fun DvrCard(
    card: LibraryDvrCard,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    onCardClick: (LibraryDvrCard) -> Unit,
    focusRequester: FocusRequester? = null
) {
    LibraryExtraCard(
        entry = card.entry,
        logos = card.logos,
        event = card.event,
        recording = card.recording,
        width = width,
        height = height,
        cornerRadius = cornerRadius,
        focusRequester = focusRequester,
        onFocused = {},
        onClick = { onCardClick(card) },
        onLongPress = {}
    )
}

/** "5 recorded". */
@Composable
private fun recordedCount(count: Int): String =
    LocalContext.current.resources.getQuantityString(R.plurals.library_dvr_recorded_count, count, count)

/** A show's tile (news, a TV show, a team): its picture, its name and how many recordings it has. */
@Composable
private fun DvrShowCard(
    show: LibraryDvrShow,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    onShowClick: (LibraryDvrShow) -> Unit,
    focusRequester: FocusRequester?
) {
    val newest = show.cards.first()
    LibraryExtraCard(
        entry = newest.entry.copy(name = show.show.title),
        logos = listOfNotNull(show.show.imageUrl).ifEmpty { newest.logos },
        caption = recordedCount(show.cards.size),
        width = width,
        height = height,
        cornerRadius = cornerRadius,
        focusRequester = focusRequester,
        onFocused = {},
        onClick = { onShowClick(show) },
        onLongPress = {}
    )
}

private val DvrLiveRed = Color(0xFFFF453A)
