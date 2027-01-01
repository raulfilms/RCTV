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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    /** RCTV (owner, 23 Dec 2026): what will be recorded (not in Events), on top, the soonest first. */
    scheduled: List<LibraryDvrCard> = emptyList(),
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
    if (onNow.isEmpty() && shows.isEmpty() && scheduled.isEmpty()) {
        item(key = "dvr_empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyScreenState(
                title = stringResource(R.string.library_dvr_empty_title),
                subtitle = stringResource(R.string.library_dvr_empty_subtitle),
                icon = Icons.Default.FiberManualRecord
            )
        }
        return
    }
    if (scheduled.isNotEmpty()) {
        item(key = "dvr_scheduled_header", span = { GridItemSpan(maxLineSpan) }) {
            DvrSectionHeader(title = stringResource(R.string.library_dvr_scheduled), live = false)
        }
        items(scheduled, key = { "dvr_scheduled_${it.recording.id}" }) { card ->
            DvrCard(card, cardWidth, cardHeight, cornerRadius, onCardClick)
        }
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
    // RCTV (owner, 17 Dec: "todo lo que yo grabe tiene que haber foto aquí… como YouTube TV"): the
    // show's picture, and under it when it was recorded and its name. A game keeps its teams' badges.
    if (card.logos.size < 2) {
        val recording = card.recording
        val onNow = recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING
        DvrYtvCard(
            recording = recording,
            // RCTV (owner, 1 Jan 2027): a game by its two teams.
            title = com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recording) ?: card.entry.name,
            caption = when {
                onNow -> stringResource(R.string.library_dvr_recording_now)
                // RCTV (owner, 23 Dec 2026): Scheduled: when it records.
                recording.status == com.nuvio.tv.data.dvr.DvrStatus.SCHEDULED -> dvrWhen(recording.startMs)
                else -> stringResource(R.string.library_dvr_recorded_ago, dvrAgo(dvrFinishedAt(recording)))
            },
            live = onNow,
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
    // RCTV (owner, 17 Dec, as YouTube TV): a show's tile with its picture, and under it "New 3 hours
    // ago · 2 recorded" and its name. A team keeps its badge.
    if (newest.logos.size < 2) {
        DvrYtvCard(
            recording = newest.recording,
            title = show.show.title,
            caption = stringResource(R.string.library_dvr_new_ago, dvrAgo(dvrFinishedAt(newest.recording))) +
                " · " + recordedCount(show.cards.size),
            live = false,
            width = width,
            height = height,
            cornerRadius = cornerRadius,
            focusRequester = focusRequester,
            onClick = { onShowClick(show) },
            pictureUrl = newest.recording.ruleImage ?: newest.recording.imageUrl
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

/** The program a recording is of (its show's name, its times, its picture), to find its picture. */
internal fun dvrProgramOf(
    recording: com.nuvio.tv.data.dvr.DvrRecording,
    pictureUrl: String? = null
): com.nuvio.tv.domain.model.EpgProgram =
    com.nuvio.tv.domain.model.EpgProgram(
        channelId = recording.channelName,
        title = recording.ruleTitle.takeIf { it.isNotBlank() && recording.ruleId != null } ?: recording.title,
        startMs = recording.startMs,
        endMs = recording.endMs,
        subtitle = recording.subtitle.takeIf { it.isNotBlank() },
        imageUrl = pictureUrl ?: recording.imageUrl ?: recording.ruleImage
    )

/**
 * RCTV (owner, 17 Dec: "coje los backdrops de Schedules Direct"; "hay programas que no tienen
 * thumbnail… en Schedule Direct hay thumbnails para esos programas"): a recording's picture, never its
 * channel's logo: its own (the show's, then the airing's), then Schedules Direct's with the show's
 * title (on the Master: the Guide's picture for a show of that name, then its series' picture), then
 * TMDB's. A picture that doesn't load ([DvrPictureFailures]) gives way to the next one.
 */
@Composable
internal fun rememberDvrPicture(recording: com.nuvio.tv.data.dvr.DvrRecording, pictureUrl: String? = null): String? {
    val own = listOf(pictureUrl, recording.ruleImage, recording.imageUrl)
        .filter { !it.isNullOrBlank() && it.startsWith("https://") && it != recording.channelLogo }
        .filterNotNull()
    val context = LocalContext.current
    val guideLoader = androidx.compose.runtime.remember(context) {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, com.nuvio.tv.ui.components.DvrEntryPoint::class.java)
            .guideLoader()
    }
    val guideSd by androidx.compose.runtime.produceState<String?>(null, recording.title) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            DvrGuidePictures.of(guideLoader.guide.value, recording.title)
        }
    }
    val program = androidx.compose.runtime.remember(recording.id) { dvrProgramOf(recording).copy(imageUrl = null) }
    val tmdb = com.nuvio.tv.ui.components.rememberProgramPicture(program)
    return (own + listOfNotNull(guideSd, recording.sdImage, tmdb)).firstOrNull { DvrPictureFailures.ok(it) }
}

/** RCTV: the DVR's pictures that didn't load this session (one the VPS doesn't have yet): the next one is shown. */
internal object DvrPictureFailures {
    private val failed = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    fun failed(url: String?) {
        if (url != null) failed[url] = true
    }

    fun ok(url: String?): Boolean = url != null && failed[url] != true
}

/**
 * RCTV (owner, 17 Dec): the Master's Guide pictures from Schedules Direct, by the show's name: a
 * recording of a show the Guide has (it airs again) gets that picture, which the VPS already has.
 * Read once for each Guide (off the main thread).
 */
internal object DvrGuidePictures {
    @Volatile private var source: Map<String, List<com.nuvio.tv.domain.model.EpgProgram>>? = null
    @Volatile private var byTitle: Map<String, String> = emptyMap()

    fun of(guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?, title: String): String? {
        val epg = guide?.takeUnless { it.isPreview }?.epgByChannel?.takeIf { it.isNotEmpty() } ?: return null
        if (source !== epg) {
            synchronized(this) {
                if (source !== epg) {
                    val out = HashMap<String, String>()
                    for (programs in epg.values) {
                        for (program in programs) {
                            val url = com.nuvio.tv.data.livetv.ProgramArtProvider.scheduleDirectOf(program) ?: continue
                            out.putIfAbsent(keyOf(program.title), url)
                        }
                    }
                    byTitle = out
                    source = epg
                }
            }
        }
        return byTitle[keyOf(title)]
    }

    private fun keyOf(title: String): String =
        com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(title).lowercase(java.util.Locale.ROOT)
}

/** When it finished being recorded (its scheduled end while it's still recording). */
internal fun dvrFinishedAt(recording: com.nuvio.tv.data.dvr.DvrRecording): Long = recording.endedAtMs ?: recording.endMs

/** "Wed 8:00 PM" (a recording to come), in the TV's language. */
internal fun dvrWhen(timeMs: Long): String =
    java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.getDefault()).format(java.util.Date(timeMs))

/** "3 hours ago", in the TV's language. */
internal fun dvrAgo(timeMs: Long): String =
    android.text.format.DateUtils.getRelativeTimeSpanString(
        timeMs.coerceAtMost(System.currentTimeMillis()),
        System.currentTimeMillis(),
        android.text.format.DateUtils.MINUTE_IN_MILLIS
    ).toString()

/**
 * The show's picture, its channel's logo without one. RCTV (owner, 17 Dec: "coje los backdrops de
 * Schedules Direct"): the recording's own first (on the Master, Schedules Direct's with the show's
 * title, as YouTube TV), else TMDB's.
 */
@Composable
private fun DvrPicture(
    recording: com.nuvio.tv.data.dvr.DvrRecording,
    pictureUrl: String?,
    showLogo: Boolean = true
) {
    val picture = rememberDvrPicture(recording, pictureUrl)
    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
        if (picture != null) {
            coil3.compose.AsyncImage(
                model = picture,
                onError = { DvrPictureFailures.failed(picture) },
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (showLogo && recording.channelLogo != null) {
                coil3.compose.AsyncImage(
                    model = recording.channelLogo,
                    contentDescription = recording.channelName,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).width(44.dp).height(22.dp)
                )
            }
        } else if (recording.channelLogo != null) {
            coil3.compose.AsyncImage(
                model = recording.channelLogo,
                contentDescription = recording.channelName,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.45f).height(52.dp)
            )
        }
    }
}

/**
 * RCTV Cloud DVR (owner, 17 Dec: "que se vea todo bien bonito así, en los DVR" — YouTube TV's): a
 * recording or a show in the DVR: its picture, and under it a line (when it was recorded) and its
 * name, large. Without a picture, the channel's logo in the middle.
 */
@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
private fun DvrYtvCard(
    recording: com.nuvio.tv.data.dvr.DvrRecording,
    title: String,
    caption: String,
    live: Boolean,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    pictureUrl: String? = null
) {
    val shape = androidx.compose.runtime.remember(cornerRadius) {
        androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
    }
    androidx.compose.foundation.layout.Column(modifier = Modifier.width(width)) {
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
                DvrPicture(recording, pictureUrl)
                if (live) {
                    Text(
                        text = "● " + stringResource(R.string.dvr_badge_recording),
                        color = DvrLiveRed,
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
            }
        }
        Text(
            text = caption,
            color = if (live) DvrLiveRed else Color.White.copy(alpha = 0.78f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            text = title,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
        )
    }
}

/**
 * RCTV Cloud DVR (owner, 17 Dec: "cuando tú le des el DVR salga como la segunda foto… el nombre arriba
 * del show, o el logo del show si hay logo… al lado que el nuevo episodio viene tal día, y abajo salga
 * los episodios que están grabados… tú le das el episodio y ya" — YouTube TV's show page): the show's
 * channel and how many it has, its logo (TMDB's) or name; its next new episode beside it; ✓ (in this
 * profile's Library: pressed, its next episodes aren't recorded) and the bell (reminded before its new
 * episodes); then its recordings, newest first: the show's picture, how long, how much was watched,
 * "FOX News Channel · Recorded 3 hours ago" and "Dec 16 · Jesse Watters Primetime". No months (they're
 * kept 4 days).
 */
@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
internal fun DvrShowPage(
    show: LibraryDvrShow,
    nextEpisode: com.nuvio.tv.data.dvr.DvrRecording?,
    inLibrary: Boolean,
    bellOn: Boolean,
    watched: (com.nuvio.tv.data.dvr.DvrRecording) -> Float?,
    onCheck: () -> Unit,
    onBell: () -> Unit,
    onEpisodeClick: (LibraryDvrCard) -> Unit,
    onDismiss: () -> Unit
) {
    val newest = show.cards.first().recording
    val showProgram = androidx.compose.runtime.remember(show.show.key) {
        dvrProgramOf(newest, newest.ruleImage ?: newest.imageUrl).copy(title = show.show.title)
    }
    val context = LocalContext.current
    val artProvider = androidx.compose.runtime.remember(context) {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, com.nuvio.tv.ui.components.ProgramArtEntryPoint::class.java)
            .programArt()
    }
    var showLogo by androidx.compose.runtime.remember(show.show.key) {
        androidx.compose.runtime.mutableStateOf(artProvider.cached(showProgram)?.logo)
    }
    var logoFailed by androidx.compose.runtime.remember(show.show.key) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(show.show.key) {
        if (showLogo == null) {
            showLogo = runCatching { artProvider.programArt(showProgram).logo }.getOrNull()
        }
    }
    val firstEpisode = androidx.compose.runtime.remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(show.show.key) {
        repeat(12) {
            androidx.compose.runtime.withFrameNanos { }
            if (runCatching { firstEpisode.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF2A333C), Color(0xFF151A20)))
                )
                .padding(start = 56.dp, end = 56.dp, top = 40.dp)
        ) {
            androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = listOf(newest.channelName, recordedCount(show.cards.size)).filter { it.isNotBlank() }.joinToString(" · "),
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val logo = showLogo
                        if (logo != null && !logoFailed) {
                            coil3.compose.AsyncImage(
                                model = logo,
                                contentDescription = show.show.title,
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                onError = { logoFailed = true },
                                modifier = Modifier.height(72.dp).width(420.dp)
                            )
                        } else {
                            Text(
                                text = show.show.title,
                                color = Color.White,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (nextEpisode != null) {
                        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.library_dvr_new_episode),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = dvrEpisodeWhen(nextEpisode.startMs),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DvrRoundButton(
                        icon = if (inLibrary) androidx.compose.material.icons.Icons.Default.Check else androidx.compose.material.icons.Icons.Default.Add,
                        onClick = onCheck
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    DvrRoundButton(
                        icon = if (bellOn) androidx.compose.material.icons.Icons.Default.NotificationsActive
                        else androidx.compose.material.icons.Icons.Default.NotificationsNone,
                        onClick = onBell
                    )
                }
                Spacer(modifier = Modifier.height(30.dp))
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(22.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 56.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    itemsIndexedRow(show.cards) { index, card ->
                        DvrEpisodeCard(
                            card = card,
                            showProgram = showProgram,
                            watched = watched(card.recording),
                            focusRequester = if (index == 0) firstEpisode else null,
                            onClick = { onEpisodeClick(card) }
                        )
                    }
                }
            }
        }
    }
}

/** LazyRow's itemsIndexed, keyed by the recording. */
private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedRow(
    cards: List<LibraryDvrCard>,
    content: @Composable (Int, LibraryDvrCard) -> Unit
) {
    items(cards.size, key = { "dvr_episode_" + cards[it].recording.id }) { index -> content(index, cards[index]) }
}

/** An episode on the show page: its picture, how long, how much was watched, and under it its channel, when, and its day and name. */
@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
private fun DvrEpisodeCard(
    card: LibraryDvrCard,
    showProgram: com.nuvio.tv.domain.model.EpgProgram,
    watched: Float?,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    val recording = card.recording
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val onNow = recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING
    androidx.compose.foundation.layout.Column(modifier = Modifier.width(EPISODE_WIDTH)) {
        androidx.tv.material3.Card(
            onClick = onClick,
            onLongClick = onClick,
            modifier = Modifier
                .size(width = EPISODE_WIDTH, height = EPISODE_HEIGHT)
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
                // The show's picture for every episode (the owner: the episode's own later).
                DvrPicture(recording, showProgram.imageUrl, showLogo = false)
                val label = when {
                    onNow -> "● " + stringResource(R.string.dvr_badge_recording)
                    watched != null && watched >= WATCHED_AT -> stringResource(R.string.library_dvr_watched)
                    else -> dvrLength(recording)
                }
                if (label != null) {
                    Text(
                        text = label,
                        color = if (onNow) DvrLiveRed else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp, bottom = 12.dp)
                            .background(Color(0xCC000000), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                if (watched != null) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(watched.coerceIn(0.02f, 1f))
                                .background(DvrLiveRed)
                        )
                    }
                }
            }
        }
        Text(
            text = listOf(
                recording.channelName,
                if (onNow) stringResource(R.string.library_dvr_recording_now)
                else stringResource(R.string.library_dvr_recorded_ago, dvrAgo(dvrFinishedAt(recording)))
            ).filter { it.isNotBlank() }.joinToString(" · "),
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            // RCTV (owner, 1 Jan 2027): a game by its two teams, never by its day and network.
            text = com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recording)
                ?: (java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(recording.startMs)) +
                    " · " + (recording.subtitle.takeIf { it.isNotBlank() } ?: showProgram.title)),
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** A round button on the show page (✓, the bell): white when focused. */
@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
private fun DvrRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = Modifier.size(54.dp),
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.18f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1.08f)
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.tv.material3.Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(26.dp))
        }
    }
}

/** "1:01:00" (how long it was recorded); null when it isn't known yet. */
private fun dvrLength(recording: com.nuvio.tv.data.dvr.DvrRecording): String? {
    val seconds = recording.durationSeconds.takeIf { it > 0L }
        ?: ((recording.endedAtMs ?: return null) - (recording.startedAtMs ?: recording.startMs)).div(1000L).takeIf { it > 0L }
        ?: return null
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "Thu, Dec 17 · 7:00 PM". */
private fun dvrEpisodeWhen(startMs: Long): String {
    val day = java.text.SimpleDateFormat("EEE, MMM d", java.util.Locale.getDefault()).format(java.util.Date(startMs))
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(startMs))
    return "$day · $time"
}

private val EPISODE_WIDTH = 300.dp
private val EPISODE_HEIGHT = 169.dp
/** Watched this much: "WATCHED". */
private const val WATCHED_AT = 0.95f
