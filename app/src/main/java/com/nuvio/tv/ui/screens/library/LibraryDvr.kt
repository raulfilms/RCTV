package com.nuvio.tv.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.focus.focusRequester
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
    // RCTV (owner, 17 Dec: "todo lo que yo grabe tiene que haber foto aquí"): the show's picture, as
    // Home's Recently Recorded. A game keeps its teams' badges.
    if (card.logos.size < 2) {
        DvrPictureCard(
            recording = card.recording,
            title = card.entry.name,
            badge = dvrPictureBadge(card.recording.status),
            badgeRed = card.recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING,
            caption = dvrAiredLabel(card.recording.startMs),
            width = width,
            height = height,
            cornerRadius = cornerRadius,
            focusRequester = focusRequester,
            onClick = { onCardClick(card) }
        )
        return
    }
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
    // RCTV (owner, 17 Dec): a show's tile with its picture, its name and "2 recorded". A team keeps
    // its badge.
    if (newest.logos.size < 2) {
        DvrPictureCard(
            recording = newest.recording,
            title = show.show.title,
            badge = null,
            badgeRed = false,
            caption = recordedCount(show.cards.size),
            width = width,
            height = height,
            cornerRadius = cornerRadius,
            focusRequester = focusRequester,
            onClick = { onShowClick(show) },
            pictureUrl = show.show.imageUrl
        )
        return
    }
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

/**
 * RCTV Cloud DVR (owner, 17 Dec): a recording or a show in the DVR with its picture (TMDB's first,
 * else the recording's own, on the Master Schedules Direct's with the show's title), its channel's
 * logo on it, and its name and when it aired (or how many) under it, a little larger. Without a
 * picture, the channel's logo in the middle.
 */
@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
private fun DvrPictureCard(
    recording: com.nuvio.tv.data.dvr.DvrRecording,
    title: String,
    badge: String?,
    badgeRed: Boolean,
    caption: String,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    pictureUrl: String? = null
) {
    val program = androidx.compose.runtime.remember(recording.id) {
        com.nuvio.tv.domain.model.EpgProgram(
            channelId = recording.channelName,
            title = recording.ruleTitle.takeIf { it.isNotBlank() && recording.ruleId != null } ?: recording.title,
            startMs = recording.startMs,
            endMs = recording.endMs,
            imageUrl = pictureUrl ?: recording.imageUrl ?: recording.ruleImage
        )
    }
    val picture = com.nuvio.tv.ui.components.rememberProgramPicture(program)
    val shape = androidx.compose.runtime.remember(cornerRadius) {
        androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
    }
    androidx.tv.material3.Card(
        onClick = onClick,
        onLongClick = onClick,
        modifier = Modifier
            .size(width = width, height = height)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        shape = androidx.tv.material3.CardDefaults.shape(shape = shape),
        colors = androidx.tv.material3.CardDefaults.colors(
            containerColor = com.nuvio.tv.ui.components.AppleTvColors.Contrast,
            focusedContainerColor = com.nuvio.tv.ui.components.AppleTvColors.ContrastHigh
        ),
        border = com.nuvio.tv.ui.components.tileCardBorder(shape),
        scale = androidx.tv.material3.CardDefaults.scale(focusedScale = com.nuvio.tv.ui.components.AppleTvFocusScale),
        glow = androidx.tv.material3.CardDefaults.glow(focusedGlow = com.nuvio.tv.ui.components.AppleTvFocusGlow)
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize().clip(shape)) {
            if (picture != null) {
                coil3.compose.AsyncImage(
                    model = picture,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (recording.channelLogo != null) {
                    coil3.compose.AsyncImage(
                        model = recording.channelLogo,
                        contentDescription = recording.channelName,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp).width(48.dp).height(24.dp)
                    )
                }
            } else if (recording.channelLogo != null) {
                coil3.compose.AsyncImage(
                    model = recording.channelLogo,
                    contentDescription = recording.channelName,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.45f).height(52.dp).padding(bottom = 30.dp)
                )
            }
            // The words stay readable on any picture.
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.62f)
                    .align(Alignment.BottomCenter)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xE6000000))
                        )
                    )
            )
            if (badge != null) {
                Text(
                    text = badge,
                    color = if (badgeRed) DvrLiveRed else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color(0xCC000000), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = caption,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** "Recorded", or "● REC" while it's still being recorded. */
@Composable
private fun dvrPictureBadge(status: com.nuvio.tv.data.dvr.DvrStatus): String? = when (status) {
    com.nuvio.tv.data.dvr.DvrStatus.RECORDING -> "● " + stringResource(R.string.dvr_badge_recording)
    com.nuvio.tv.data.dvr.DvrStatus.RECORDED -> stringResource(R.string.dvr_badge_recorded)
    else -> null
}

/** "Wed, Dec 16, 7:00 PM". */
private fun dvrAiredLabel(startMs: Long): String {
    val day = java.text.SimpleDateFormat("EEE, MMM d", java.util.Locale.getDefault()).format(java.util.Date(startMs))
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(startMs))
    return "$day, $time"
}
