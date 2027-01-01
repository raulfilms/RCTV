package com.nuvio.tv.ui.screens.livetv

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.BitmapImage
import com.nuvio.tv.ui.util.withReadablePixels
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.request.crossfade
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.components.AppleFilterMenuButton
import com.nuvio.tv.ui.components.AppleFilterOption
import com.nuvio.tv.ui.components.AppleFilterSection
import com.nuvio.tv.ui.components.AppleGlassButton
import com.nuvio.tv.ui.components.AppleTvColors
import com.nuvio.tv.ui.components.AppleTvRadius
import com.nuvio.tv.ui.components.AppleTvSpacing
import com.nuvio.tv.ui.components.AppleTvType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.nuvio.tv.ui.components.tileFocusBorder
import com.nuvio.tv.ui.theme.RctvBackground
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow

/*
 * Timeline guide (EPG grid): the times across the top with a red "Now" marker and line,
 * channel logos down the left, each channel's programs as blocks sized by their length,
 * and a panel on the right with the focused program. Left/right moves between programs
 * (the timeline slides along), up/down between channels at the same time.
 */

// 4 dp per minute: an hour is 240 dp, a half-hour show 120 dp.
private val MinuteWidth = 4.dp
// RCTV redesign (owner's guide, 27 Dec 2026): his sizes (mockup px / 1.4): each program and logo its
// own rounded glass tile, a little apart.
private val RowHeight = 50.dp
private val RowSpacing = 7.dp
private val ChannelColumnWidth = 86.dp
private val ColumnGap = 8.dp
private val BlockGap = 6.dp
private val RulerHeight = 30.dp
private val PreviewWidth = 226.dp
private val GuideSideMargin = 48.dp
private val TileRadius = 8.dp
private val BlockShape = RoundedCornerShape(TileRadius)
private val GridShape = RoundedCornerShape(TileRadius)
private val PanelShape = RoundedCornerShape(12.dp)
/** RCTV redesign: how far a focused tile's royal glow reaches past it. */
private val FocusRingRoom = 8.dp
private val GlowSpread = 6.dp

private const val SLOT_MS = 30L * 60_000L
private const val MINUTE_MS = 60_000L
/** How long focus rests on a program before it's looked up ahead (see onProgramFocusSettled). */
private const val FOCUS_SETTLE_MS = 800L

// The app background (#17161B) with the contrast color (#2B2F37) on the programs and logos:
// what's on now a step lighter, the focused one lighter still with a white edge.
private val GuideBackground = AppleTvColors.Background
// RCTV redesign (owner's guide): midnight glass tiles with a thin edge; the focused one royal.
private val BlockFill = RctvDesign.Glass.copy(alpha = 0.86f)
private val BlockFillAiring = RctvDesign.Glass.copy(alpha = 0.86f)
private val BlockFocused = Color(0xFF1B3366)
private val LogoTileFill = RctvDesign.Glass.copy(alpha = 0.86f)
private val TileEdge = RctvDesign.GlassBorder
// A focused logo grows a little (it fits in the gaps around it).
private const val LogoFocusScale = 1.05f
// Bright red for the "Now" line; a deeper red behind white badge text so it reads (5:1).
private val NowLine = Color(0xFFE5303A)
private val BadgeRed = Color(0xFFD42A20)
private val GuideText = Color.White

private const val SECTION_LISTS = "lists"
private const val SECTION_CATEGORIES = "categories"
private const val SECTION_COUNTRY = "country"
private const val SECTION_24_7_TYPE = "type_24_7"
private val CustomStar = Color(0xFFFFD60A)

/** "1:00 – 2:00 PM" (the AM/PM once when both times share it), or "13:00 – 14:00". */
private fun formatTimeRange(format: java.text.DateFormat, startMs: Long, endMs: Long): String {
    val start = format.format(Date(startMs))
    val end = format.format(Date(endMs))
    val suffix = start.takeLastWhile { !it.isDigit() }
    val shortStart = if (suffix.isNotBlank() && end.endsWith(suffix)) start.dropLast(suffix.length) else start
    return "$shortStart – $end"
}

private fun floorToSlot(timeMs: Long): Long = timeMs - Math.floorMod(timeMs, SLOT_MS)
private fun ceilToSlot(timeMs: Long): Long = floorToSlot(timeMs + SLOT_MS - 1)

private fun blockKey(channel: LiveTvChannel, program: EpgProgram?): String =
    "${channel.id}|${program?.startMs ?: "empty"}"

private fun logoKey(channel: LiveTvChannel): String = "${channel.id}|logo"


/** "🏈🎓 [NCAAF] College Football [NEW]" -> "[NCAAF] College Football": badges say new/live instead. */
internal fun cleanProgramTitle(raw: String): String {
    // RCTV (Phase 2, F4): without a regex (it ran for every program the grid drew).
    val withoutTags = com.nuvio.tv.core.util.GuideText.withoutNewLiveTags(raw).trim()
    var index = 0
    while (index < withoutTags.length) {
        val codePoint = withoutTags.codePointAt(index)
        if (Character.isLetterOrDigit(codePoint) || codePoint == '['.code || codePoint == '('.code ||
            codePoint == '"'.code || codePoint == '¡'.code || codePoint == '¿'.code
        ) {
            break
        }
        index += Character.charCount(codePoint)
    }
    return withoutTags.substring(index).trim().ifBlank { raw.trim() }
}

@Composable
internal fun LiveTvTimelineGuide(
    uiState: LiveTvUiState,
    topInset: Dp,
    onSetBrowse: (GuideBrowse) -> Unit,
    onSetCountry: (String?) -> Unit,
    onToggleCustom: (LiveTvChannel) -> Unit,
    onShowChannels: () -> Unit,
    onAddIptv: (() -> Unit)?,
    onProgramClick: (LiveTvChannel, EpgProgram?) -> Unit,
    /** RCTV: the 24/7 type picked in the 24/7 category. */
    onSet24x7Type: (String?) -> Unit = {},
    /** A channel's logo was chosen. */
    onChannelClick: (LiveTvChannel) -> Unit,
    /**
     * Select held on what's on now: a movie goes straight into the library; a series asks whether to
     * add the episode or the whole series. Null: holding Select on it adds the channel to Custom.
     */
    onLiveProgramLongClick: ((LiveTvChannel, EpgProgram) -> Unit)? = null,
    /** Where to put focus when the guide shows again (after a channel page or the player). */
    returnFocus: GuideReturnFocus? = null,
    onReturnFocusUsed: () -> Unit = {},
    /** The focused program's TMDB artwork, if already looked up (see [programArt]). */
    cachedProgramArt: (EpgProgram) -> GuideProgramArt? = { null },
    /** Looks up the focused program's TMDB artwork (backdrop, title card, logo). */
    programArt: suspend (EpgProgram) -> GuideProgramArt = { GuideProgramArt.NONE },
    /** A program's details are open over the guide (they hold focus; it comes back when they close). */
    detailsOpen: Boolean = false,
    /**
     * RCTV: focus rested on a program a moment (its movie or episode, and its sources, are looked up
     * ahead, so choosing it can offer "Watch From Beginning" at once).
     */
    onProgramFocusSettled: (EpgProgram) -> Unit = {},
    /** RCTV: the channel just left plays behind the Guide: it shows through (more at the top). */
    translucent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val nowMs = uiState.nowMs
    val nowMinute = nowMs / MINUTE_MS

    fun programsOf(channel: LiveTvChannel): List<EpgProgram> =
        channel.epgChannelId?.let { uiState.epgByChannel[it] }.orEmpty()

    // First menu (Live Now, A to Z, Custom or a category) and the country filter.
    val channels = remember(
        uiState.channels,
        uiState.channelCategories,
        uiState.curatedGuide,
        uiState.guideBrowse,
        uiState.guideCountry,
        uiState.guide24x7Type,
        uiState.customChannelIds
    ) {
        // A channel listed twice (a source with it in two groups) is shown once: two rows with
        // one key would bring the guide down.
        val distinct = uiState.channels.distinctBy { it.id }
        val inCountry = if (uiState.curatedGuide) {
            // RCTV (owner's channel list): the United States and Puerto Rico; International has
            // the other countries, all or the one picked.
            if (uiState.guideBrowse == GuideBrowse.INTERNATIONAL) {
                distinct.filter {
                    it.guideCategory == GuideBrowse.INTERNATIONAL.name &&
                        (uiState.guideCountry == null || it.country == uiState.guideCountry)
                }
            } else {
                distinct.filter { it.guideCategory != GuideBrowse.INTERNATIONAL.name }
            }
        } else {
            distinct.filter { uiState.guideCountry == null || it.country == uiState.guideCountry }
        }
        when (val browse = uiState.guideBrowse) {
            GuideBrowse.LIVE_NOW -> inCountry
            GuideBrowse.A_TO_Z -> {
                // Each name's sort key worked out once (not twice per comparison): thousands of channels.
                val collator = java.text.Collator.getInstance(Locale.getDefault())
                inCountry.map { it to collator.getCollationKey(it.name) }
                    .sortedBy { it.second }
                    .map { it.first }
            }
            // RCTV (owner): every channel the person favorited, whatever its country (International's too).
            GuideBrowse.CUSTOM -> distinct.filter { it.id in uiState.customChannelIds }
            // RCTV: 24/7 channels, of the type picked when one is.
            GuideBrowse.CHANNELS_24_7 -> inCountry.filter { channel ->
                browse in uiState.channelCategories[channel.id].orEmpty() &&
                    (uiState.guide24x7Type == null || LiveTvGuideCategories.type24x7(channel) == uiState.guide24x7Type)
            }
            else -> inCountry.filter { browse in uiState.channelCategories[it.id].orEmpty() }
        }
    }
    // Read by the rows' long press: only this, so a new state (the clock, details opening) doesn't
    // hand every row new actions and redraw it.
    val customChannelIds = uiState.customChannelIds
    val countryCounts = remember(uiState.channels, uiState.curatedGuide) {
        // RCTV (owner's channel list): only International's countries (never the US or Puerto Rico).
        uiState.channels
            .asSequence()
            .filter { !uiState.curatedGuide || it.guideCategory == GuideBrowse.INTERNATIONAL.name }
            .mapNotNull { it.country }
            .groupingBy { it }
            .eachCount()
    }

    // Visible time window.
    var viewStartMs by remember { mutableLongStateOf(floorToSlot(System.currentTimeMillis())) }
    var timelineWidthPx by remember { mutableIntStateOf(0) }
    val timelineWidth = with(density) { timelineWidthPx.toDp() }
    val spanMs = if (timelineWidthPx > 0) {
        (timelineWidth.value / MinuteWidth.value * MINUTE_MS).toLong()
    } else {
        2 * 60 * MINUTE_MS
    }
    val viewEndMs = viewStartMs + spanMs
    val minViewStartMs = floorToSlot(nowMs) - SLOT_MS

    // Focus: which block has it, the time up/down aims at, and focus moves we asked for.
    // None of it is read while the guide is drawn (only by the remote's keys and the panels that
    // show it), so moving through the guide redraws the blocks focus leaves and lands on and the
    // panel on the right, not the whole guide on every press.
    val listState = rememberLazyListState()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val requesterFor: (String) -> FocusRequester = remember { { key -> requesters.getOrPut(key) { FocusRequester() } } }
    val guideMenuBridge = com.nuvio.tv.ui.components.LocalAppMenuBridge.current
    var focusedRow by remember { mutableIntStateOf(-1) }
    var focusedStart by remember { mutableLongStateOf(Long.MIN_VALUE) }
    // True while a channel logo (left column) has focus rather than a program.
    var focusedOnLogo by remember { mutableStateOf(false) }
    var anchorMs by remember { mutableLongStateOf(nowMs) }
    var pendingKey by remember { mutableStateOf<String?>(null) }
    val previewChannelState = remember { mutableStateOf<LiveTvChannel?>(null) }
    val previewProgramState = remember { mutableStateOf<EpgProgram?>(null) }
    var previewChannel by previewChannelState
    var previewProgram by previewProgramState
    // The focus moves asked for (the latest wins), carried out after the next frames.
    val focusMoves = remember { kotlinx.coroutines.channels.Channel<Pair<String, Int>>(kotlinx.coroutines.channels.Channel.CONFLATED) }

    fun focusBlock(row: Int, program: EpgProgram?) {
        val channel = channels.getOrNull(row) ?: return
        val key = blockKey(channel, program)
        pendingKey = key
        focusMoves.trySend(key to row)
    }

    fun focusLogo(row: Int) {
        val channel = channels.getOrNull(row) ?: return
        val key = logoKey(channel)
        pendingKey = key
        focusMoves.trySend(key to row)
    }

    // RCTV: a program focused for a moment (not each one focus passes over) is looked up ahead.
    val onFocusSettled by androidx.compose.runtime.rememberUpdatedState(onProgramFocusSettled)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { previewProgramState.value }
            .collectLatest { program ->
                if (program == null) return@collectLatest
                kotlinx.coroutines.delay(FOCUS_SETTLE_MS)
                onFocusSettled(program)
            }
    }

    LaunchedEffect(focusMoves) {
        for ((target, row) in focusMoves) {
            for (attempt in 0 until 12) {
                withFrameNanos { }
                val requester = requesters[target]
                if (requester != null && runCatching { requester.requestFocus() }.getOrDefault(false)) break
                // The row isn't laid out yet: bring it on screen first.
                if (attempt == 2 && listState.layoutInfo.visibleItemsInfo.none { it.index == row }) {
                    runCatching { listState.scrollToItem((row - 2).coerceAtLeast(0)) }
                }
            }
        }
    }

    // Opening the guide: focus what's on now on the first channel. Coming back from a channel's
    // page (or the player), focus that channel again: its logo, or what's on now.
    LaunchedEffect(channels.isNotEmpty()) {
        if (channels.isEmpty()) return@LaunchedEffect
        // Back from a title's page to a program's details: they keep focus (see below for after).
        if (detailsOpen) return@LaunchedEffect
        val returnRow = returnFocus?.let { target -> channels.indexOfFirst { it.id == target.channelId } } ?: -1
        val row = returnRow.coerceAtLeast(0)
        val channel = channels[row]
        val current = programsOf(channel).firstOrNull { it.isAiringAt(nowMs) }
        previewChannel = channel
        previewProgram = current
        if (returnFocus != null) onReturnFocusUsed()
        if (returnRow >= 0) {
            runCatching { listState.scrollToItem((row - 2).coerceAtLeast(0)) }
            if (returnFocus?.onLogo == true) focusLogo(row) else focusBlock(row, current)
        } else {
            focusBlock(0, current)
        }
    }

    // A program's details closed: focus goes back to that program (or to what's on now on its
    // channel, when the guide was rebuilt meanwhile, after a title's page).
    var detailsWereOpen by remember { mutableStateOf(detailsOpen) }
    LaunchedEffect(detailsOpen) {
        if (detailsOpen) {
            detailsWereOpen = true
            return@LaunchedEffect
        }
        if (!detailsWereOpen || channels.isEmpty()) return@LaunchedEffect
        detailsWereOpen = false
        val returnRow = returnFocus?.let { target -> channels.indexOfFirst { it.id == target.channelId } } ?: -1
        val row = focusedRow.takeIf { it in channels.indices } ?: returnRow.takeIf { it >= 0 } ?: 0
        val programs = programsOf(channels[row])
        val program = programs.firstOrNull { it.startMs == focusedStart } ?: programs.firstOrNull { it.isAiringAt(nowMs) }
        if (returnFocus != null) onReturnFocusUsed()
        if (focusedRow !in channels.indices) runCatching { listState.scrollToItem((row - 2).coerceAtLeast(0)) }
        focusBlock(row, program)
    }

    // Back down the guide (or later in time): first back to the top, on the first channel's show
    // on now; from there Back is the app's (the menu, then Home). Only while the grid has focus.
    val backScope = androidx.compose.runtime.rememberCoroutineScope()
    // Only when it turns on or off: not on every focus move.
    val backEnabled by remember(channels, detailsOpen, nowMinute) {
        androidx.compose.runtime.derivedStateOf {
            channels.isNotEmpty() && !detailsOpen &&
                (focusedRow > 0 || (focusedRow == 0 && (focusedOnLogo.not() && viewStartMs > floorToSlot(nowMs))))
        }
    }
    BackHandler(enabled = backEnabled) {
        viewStartMs = floorToSlot(System.currentTimeMillis())
        anchorMs = nowMs
        backScope.launch { runCatching { listState.scrollToItem(0) } }
        focusBlock(0, programsOf(channels[0]).firstOrNull { it.isAiringAt(nowMs) })
    }

    fun onDirection(key: Key): Boolean {
        val row = focusedRow
        if (row !in channels.indices) return false
        if (focusedOnLogo) {
            return when (key) {
                // Right: into the grid, on what's on now (or the first program shown).
                Key.DirectionRight -> {
                    val programs = programsOf(channels[row])
                    val at = if (nowMs in viewStartMs until viewEndMs) nowMs else viewStartMs
                    val target = programs.firstOrNull { it.startMs <= at && it.endMs > at }
                        ?: programs.firstOrNull { it.endMs > viewStartMs && it.startMs < viewEndMs }
                    anchorMs = maxOf(target?.startMs ?: viewStartMs, viewStartMs)
                    focusBlock(row, target)
                    true
                }
                // Up and down: logo to logo.
                Key.DirectionDown, Key.DirectionUp -> {
                    val target = if (key == Key.DirectionDown) row + 1 else row - 1
                    if (target !in channels.indices) {
                        // Up from the first channel goes to the filters above.
                        key == Key.DirectionDown
                    } else {
                        focusLogo(target)
                        true
                    }
                }
                // Left: on to the menu (RCTV, owner: always the menu, never a filter above).
                Key.DirectionLeft -> guideMenuBridge?.openIfAvailable() ?: false
                else -> false
            }
        }
        val programs = programsOf(channels[row])
        val index = programs.indexOfFirst { it.startMs == focusedStart }
        return when (key) {
            Key.DirectionRight -> {
                val next = if (index >= 0) programs.getOrNull(index + 1) else programs.firstOrNull { it.startMs >= viewEndMs }
                if (next != null) {
                    val spanSlots = (spanMs / SLOT_MS).coerceAtLeast(1) * SLOT_MS
                    if (next.startMs >= viewEndMs - 20 * MINUTE_MS || next.endMs > viewEndMs) {
                        // Slide just enough to show it whole (or start it at the left if it's long).
                        viewStartMs = maxOf(viewStartMs, minOf(floorToSlot(next.startMs), ceilToSlot(next.endMs) - spanSlots))
                    }
                    anchorMs = maxOf(next.startMs, viewStartMs)
                    focusBlock(row, next)
                }
                true
            }
            Key.DirectionLeft -> {
                val previous = if (index > 0) programs[index - 1] else if (index < 0) programs.lastOrNull { it.endMs <= viewStartMs } else null
                if (previous == null || previous.endMs <= minViewStartMs) {
                    // Nothing earlier: slide back to the start, then on to the channel's logo.
                    if (viewStartMs > minViewStartMs) {
                        viewStartMs = maxOf(minViewStartMs, viewStartMs - SLOT_MS)
                    } else {
                        focusLogo(row)
                    }
                    true
                } else {
                    if (previous.startMs < viewStartMs) {
                        viewStartMs = maxOf(minViewStartMs, floorToSlot(previous.startMs))
                    }
                    anchorMs = maxOf(previous.startMs, viewStartMs)
                    focusBlock(row, previous)
                    true
                }
            }
            Key.DirectionDown, Key.DirectionUp -> {
                val target = if (key == Key.DirectionDown) row + 1 else row - 1
                if (target !in channels.indices) {
                    // Up from the first channel goes to the filters above.
                    key == Key.DirectionDown
                } else {
                    val targetPrograms = programsOf(channels[target])
                    val program = targetPrograms.firstOrNull { it.startMs <= anchorMs && it.endMs > anchorMs }
                        ?: targetPrograms.firstOrNull { it.endMs > viewStartMs && it.startMs < viewEndMs }
                    focusBlock(target, program)
                    true
                }
            }
            else -> false
        }
    }

    val timeFormat = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    // Kept from one redraw to the next, so the rows see the same function and aren't redrawn for it.
    val timeRange: (EpgProgram) -> String = remember(timeFormat) {
        { program -> formatTimeRange(timeFormat, program.startMs, program.endMs) }
    }

    val liveLabel = stringResource(R.string.livetv_guide_live_badge)
    val nowLabel = stringResource(R.string.livetv_guide_now)
    // RCTV: while the programs are still on their way, the rows say so (not "No information").
    val noInfoLabel = stringResource(
        if (uiState.isEpgLoading && !uiState.hasEpg) R.string.livetv_guide_loading_info else R.string.livetv_guide_no_info
    )

    // RCTV redesign (owner): the app's background; with a channel playing behind, that channel
    // still shows through (owner's choice).
    Box(modifier = modifier.fillMaxSize()) {
    if (translucent) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(GuideBackground.copy(alpha = 0.55f), GuideBackground.copy(alpha = 0.88f))
                    )
                )
        )
    } else {
        RctvBackground()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = GuideSideMargin, end = GuideSideMargin, top = topInset)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GuideHeader(
                uiState = uiState,
                countryCounts = countryCounts,
                onSetBrowse = onSetBrowse,
                onSetCountry = onSetCountry,
                onShowChannels = onShowChannels,
                onAddIptv = onAddIptv,
                onSet24x7Type = onSet24x7Type
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxSize()) {
                // Ruler + grid.
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TimeRuler(
                            viewStartMs = viewStartMs,
                            viewEndMs = viewEndMs,
                            nowMs = nowMs,
                            nowLabel = nowLabel,
                            timeFormat = timeFormat,
                            onTimelineWidth = { timelineWidthPx = it }
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (channels.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(
                                        when {
                                            uiState.guideBrowse == GuideBrowse.CUSTOM -> R.string.livetv_guide_custom_empty
                                            uiState.guideBrowse.isCategory -> R.string.livetv_guide_category_empty
                                            else -> R.string.livetv_no_channels_match
                                        }
                                    ),
                                    style = AppleTvType.Body,
                                    color = AppleTvColors.LabelSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 40.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(RowSpacing),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onFocusChanged { if (!it.hasFocus) focusedRow = -1 }
                                    .onPreviewKeyEvent { event ->
                                        if (event.type != KeyEventType.KeyDown) false else onDirection(event.key)
                                    }
                            ) {
                                itemsIndexed(channels, key = { _, channel -> channel.id }) { rowIndex, channel ->
                                    GuideRow(
                                        // RCTV (owner): the focused row draws above the others, so
                                        // its white ring shows whole (the row below covered it).
                                        modifier = Modifier.zIndex(if (rowIndex == focusedRow) 1f else 0f),
                                        channel = channel,
                                        isCustom = channel.id in customChannelIds,
                                        programs = programsOf(channel),
                                        viewStartMs = viewStartMs,
                                        viewEndMs = viewEndMs,
                                        nowMs = nowMs,
                                        liveLabel = liveLabel,
                                        noInfoLabel = noInfoLabel,
                                        requesterFor = requesterFor,
                                        onBlockFocused = { program ->
                                            val key = blockKey(channel, program)
                                            // Our own moves keep the time up/down aims at; others reset it.
                                            if (key != pendingKey) {
                                                anchorMs = maxOf(program?.startMs ?: viewStartMs, viewStartMs)
                                            }
                                            pendingKey = null
                                            focusedRow = rowIndex
                                            focusedOnLogo = false
                                            focusedStart = program?.startMs ?: Long.MIN_VALUE
                                            previewChannel = channel
                                            previewProgram = program
                                        },
                                        onBlockClick = { program -> onProgramClick(channel, program) },
                                        onLogoFocused = {
                                            pendingKey = null
                                            focusedRow = rowIndex
                                            focusedOnLogo = true
                                            focusedStart = Long.MIN_VALUE
                                            // The panel on the right shows the channel and what's on now.
                                            previewChannel = channel
                                            previewProgram = programsOf(channel).firstOrNull { it.isAiringAt(nowMs) }
                                        },
                                        onLogoClick = { onChannelClick(channel) },
                                        onProgramLongClick = { program ->
                                            if (onLiveProgramLongClick != null && program.isAiringAt(System.currentTimeMillis())) {
                                                onLiveProgramLongClick(channel, program)
                                                true
                                            } else {
                                                false
                                            }
                                        },
                                        onBlockLongClick = {
                                            val added = channel.id !in customChannelIds
                                            onToggleCustom(channel)
                                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                                                context,
                                                context.getString(
                                                    if (added) R.string.livetv_guide_custom_added else R.string.livetv_guide_custom_removed,
                                                    channel.name
                                                ),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // The red "Now" line across every channel.
                    if (nowMs in viewStartMs until viewEndMs && channels.isNotEmpty()) {
                        val lineX = ChannelColumnWidth + ColumnGap + MinuteWidth * ((nowMs - viewStartMs) / MINUTE_MS.toFloat())
                        Box(
                            modifier = Modifier
                                .offset(x = lineX - 1.dp)
                                .padding(top = RulerHeight - 4.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(NowLine)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(19.dp))

                GuidePreviewPanel(
                    // Read in the panel only: a focus move redraws the panel, not the guide.
                    channelState = previewChannelState,
                    programState = previewProgramState,
                    cachedProgramArt = cachedProgramArt,
                    programArt = programArt,
                    nowMs = nowMs,
                    liveLabel = liveLabel,
                    nowLabel = nowLabel,
                    timeRange = timeRange,
                    modifier = Modifier
                        .width(PreviewWidth)
                        .fillMaxHeight()
                )
            }
        }
    }
    }
}

@Composable
private fun GuideHeader(
    uiState: LiveTvUiState,
    countryCounts: Map<String, Int>,
    onSetBrowse: (GuideBrowse) -> Unit,
    onSetCountry: (String?) -> Unit,
    onShowChannels: () -> Unit,
    onAddIptv: (() -> Unit)?,
    onSet24x7Type: (String?) -> Unit
) {
    val context = LocalContext.current
    // RCTV (owner's rule): in the 24/7 category, a second button with its types ("Sitcom", "Anime").
    val typeTitle = stringResource(R.string.livetv_guide_24_7_type)
    val allTypes = stringResource(R.string.livetv_guide_24_7_all)
    val typeSection = remember(uiState.channels, uiState.guideCountry, uiState.guide24x7Type, uiState.guideBrowse, allTypes, typeTitle) {
        if (uiState.guideBrowse != GuideBrowse.CHANNELS_24_7) {
            null
        } else {
            val counts = uiState.channels
                .asSequence()
                .filter { uiState.guideCountry == null || it.country == uiState.guideCountry }
                .mapNotNull { LiveTvGuideCategories.type24x7(it) }
                .groupingBy { it }
                .eachCount()
            AppleFilterSection(
                key = SECTION_24_7_TYPE,
                title = typeTitle,
                options = listOf(AppleFilterOption(allTypes, null)) +
                    counts.entries.sortedBy { it.key }.map { (type, count) -> AppleFilterOption(type, type, count) },
                selectedValue = uiState.guide24x7Type
            )
        }
    }
    val countryTitle = stringResource(R.string.livetv_guide_country)
    val allCountries = stringResource(R.string.livetv_guide_all_countries)
    val categoriesTitle = stringResource(R.string.livetv_guide_categories)

    // Live Now / A to Z / Custom, then the categories, each with its number of channels.
    val browseSections = remember(
        uiState.guideBrowse,
        uiState.curatedGuide,
        uiState.channels,
        uiState.channelCategories,
        uiState.customChannelIds,
        categoriesTitle,
        context
    ) {
        val categoryCounts = HashMap<GuideBrowse, Int>()
        uiState.channels.forEach { channel ->
            uiState.channelCategories[channel.id]?.forEach { categoryCounts[it] = (categoryCounts[it] ?: 0) + 1 }
        }
        val customCount = uiState.channels.count { it.id in uiState.customChannelIds }
        fun option(browse: GuideBrowse, count: Int?) =
            AppleFilterOption(context.getString(browse.labelRes), browse.name, count)
        listOf(
            AppleFilterSection(
                key = SECTION_LISTS,
                title = "",
                options = listOf(
                    option(GuideBrowse.LIVE_NOW, null),
                    option(GuideBrowse.A_TO_Z, null),
                    option(GuideBrowse.CUSTOM, customCount)
                ),
                selectedValue = uiState.guideBrowse.name
            ),
            AppleFilterSection(
                key = SECTION_CATEGORIES,
                title = categoriesTitle,
                options = if (uiState.curatedGuide) {
                    // RCTV (owner's guide): his categories in his order, each one that has channels
                    // (leagues, games, events, PPV and local stations are Sports' own, inside).
                    GuideBrowse.CURATED_CATEGORIES.filter { (categoryCounts[it] ?: 0) > 0 }
                } else {
                    GuideBrowse.entries
                        .filter { it.isCategory && it !in GuideBrowse.CURATED_ONLY }
                        // Latino and Puerto Rico only when there are some.
                        .filterNot { (it == GuideBrowse.LATINO || it == GuideBrowse.PUERTO_RICO) && (categoryCounts[it] ?: 0) == 0 }
                }.map { option(it, categoryCounts[it] ?: 0) },
                selectedValue = uiState.guideBrowse.name
            )
        )
    }
    val countrySection = remember(countryCounts, uiState.guideCountry, allCountries, countryTitle) {
        AppleFilterSection(
            key = SECTION_COUNTRY,
            title = countryTitle,
            options = listOf(AppleFilterOption(allCountries, null)) +
                countryCounts.entries
                    .map { (code, count) -> AppleFilterOption(LiveTvCountry.displayName(code), code, count) }
                    .sortedBy { it.label },
            selectedValue = uiState.guideCountry
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // RCTV redesign (owner's guide): "Live TV" in the title font, then his glass pill.
        Text(
            text = stringResource(R.string.livetv_guide_header),
            fontFamily = RctvDesign.TitleFont,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
            fontSize = 23.sp,
            color = GuideText,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(17.dp))
        AppleFilterMenuButton(
            rctvStyle = true,
            label = stringResource(uiState.guideBrowse.labelRes),
            sections = browseSections,
            hasActiveFilter = false,
            clearLabel = "",
            onSelect = { _, option ->
                option.value
                    ?.let { value -> GuideBrowse.entries.firstOrNull { it.name == value } }
                    ?.let(onSetBrowse)
            },
            onClearAll = {},
            leadingIcon = null,
            closeOnSelect = true
        )
        // RCTV (owner's channel list): the United States and Puerto Rico always; the country
        // button only in International (its other countries).
        if (!uiState.curatedGuide || uiState.guideBrowse == GuideBrowse.INTERNATIONAL) {
            Spacer(modifier = Modifier.width(10.dp))
            AppleFilterMenuButton(
                rctvStyle = true,
                label = uiState.guideCountry?.let { LiveTvCountry.displayName(it) } ?: countryTitle,
                sections = listOf(countrySection),
                hasActiveFilter = false,
                clearLabel = "",
                onSelect = { _, option -> onSetCountry(option.value) },
                onClearAll = {},
                leadingIcon = null,
                closeOnSelect = true
            )
        }
        if (typeSection != null) {
            Spacer(modifier = Modifier.width(10.dp))
            AppleFilterMenuButton(
                rctvStyle = true,
                label = uiState.guide24x7Type ?: typeTitle,
                sections = listOf(typeSection),
                hasActiveFilter = false,
                clearLabel = "",
                onSelect = { _, option -> onSet24x7Type(option.value) },
                onClearAll = {},
                leadingIcon = null,
                closeOnSelect = true
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        // RCTV (owner): no "Manage sources" or "Channels" on the Guide (the IPTV is the account's,
        // set on the website; a channel's logo opens its profile). Only the sample guide, with no
        // IPTV at all, offers to add one.
        if (onAddIptv != null && uiState.isPreviewGuide) {
            GuidePillButton(
                label = stringResource(R.string.livetv_preview_add_iptv),
                onClick = onAddIptv
            )
        }
    }
}

@Composable
private fun GuidePillButton(label: String, onClick: () -> Unit, showGridIcon: Boolean = false) {
    AppleGlassButton(
        onClick = onClick,
        shape = AppleTvRadius.Pill,
        modifier = Modifier.height(40.dp)
    ) { color ->
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showGridIcon) {
                Icon(
                    imageVector = Icons.Filled.GridView,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(AppleTvSpacing.Space1 + 2.dp))
            }
            Text(text = label, color = color, style = AppleTvType.Callout, maxLines = 1)
        }
    }
}

/** Date over the logos, then the half-hour marks and the red "Now" pill. */
@Composable
private fun TimeRuler(
    viewStartMs: Long,
    viewEndMs: Long,
    nowMs: Long,
    nowLabel: String,
    timeFormat: java.text.DateFormat,
    onTimelineWidth: (Int) -> Unit
) {
    val todayLabel = stringResource(R.string.livetv_guide_today)
    val dateText = remember(viewStartMs / (60 * MINUTE_MS), todayLabel) {
        val view = Calendar.getInstance().apply { timeInMillis = viewStartMs }
        val today = Calendar.getInstance()
        val isToday = view.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            view.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        // "Today, Oct 10" or "Sun, Oct 11": short enough for the logo column.
        val skeleton = if (isToday) "MMMd" else "EEEMMMd"
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
        val formatted = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(viewStartMs))
        if (isToday) "$todayLabel, $formatted" else formatted
    }
    val density = LocalDensity.current
    val nowX = MinuteWidth * ((nowMs - viewStartMs) / MINUTE_MS.toFloat())
    val nowVisible = nowMs in viewStartMs until viewEndMs

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RulerHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dateText,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            fontSize = 12.sp,
            color = GuideText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(ChannelColumnWidth)
        )
        Spacer(modifier = Modifier.width(ColumnGap))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clipToBounds()
                .onSizeChanged { onTimelineWidth(it.width) },
            contentAlignment = Alignment.CenterStart
        ) {
            var slot = floorToSlot(viewStartMs)
            while (slot < viewEndMs) {
                val x = MinuteWidth * ((slot - viewStartMs) / MINUTE_MS.toFloat())
                // Leave room for the "Now" pill.
                val clearOfNow = !nowVisible || (x - nowX).value !in -72f..22f
                if (slot >= viewStartMs && clearOfNow) {
                    Text(
                        text = timeFormat.format(Date(slot)),
                        fontFamily = RctvDesign.BodyFont,
                        fontSize = 12.sp,
                        color = RctvDesign.TextSoft,
                        maxLines = 1,
                        modifier = Modifier.offset(x = x + 4.dp)
                    )
                }
                slot += SLOT_MS
            }
            if (nowVisible) {
                val nowXPx = with(density) { nowX.roundToPx() }
                Text(
                    text = nowLabel.uppercase(Locale.getDefault()),
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val x = (nowXPx - placeable.width / 2)
                                    .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
                                placeable.place(x, (constraints.maxHeight - placeable.height) / 2)
                            }
                        }
                        .clip(RoundedCornerShape(7.dp))
                        .background(NowLine)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun GuideRow(
    channel: LiveTvChannel,
    isCustom: Boolean,
    programs: List<EpgProgram>,
    viewStartMs: Long,
    viewEndMs: Long,
    nowMs: Long,
    liveLabel: String,
    noInfoLabel: String,
    requesterFor: (String) -> FocusRequester,
    onBlockFocused: (EpgProgram?) -> Unit,
    onBlockClick: (EpgProgram?) -> Unit,
    onLogoFocused: () -> Unit,
    onLogoClick: () -> Unit,
    /** Select held on a program: true when that was handled (what's on now: add it to the library). */
    onProgramLongClick: (EpgProgram) -> Boolean,
    onBlockLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(RowHeight)
    ) {
        ChannelLogoTile(
            channel = channel,
            isCustom = isCustom,
            focusRequester = requesterFor(logoKey(channel)),
            onFocused = onLogoFocused,
            onClick = onLogoClick,
            // Press and hold, like on a program: add to (or take out of) Custom.
            onLongClick = onBlockLongClick,
            modifier = Modifier
                .width(ChannelColumnWidth)
                .fillMaxHeight()
        )
        Spacer(modifier = Modifier.width(ColumnGap))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // Its own edges, plus room for a focused program's white ring.
                .drawWithContent {
                    val ring = FocusRingRoom.toPx()
                    clipRect(left = -ring, top = -ring, right = size.width + ring, bottom = size.height + ring) {
                        this@drawWithContent.drawContent()
                    }
                }
        ) {
            val visible = programs.filter { it.endMs > viewStartMs && it.startMs < viewEndMs }
            // RCTV Cloud DVR (owner: "salga en todos lados que se está grabando"): each program's
            // recording, whichever screen or profile added it.
            val dvr = com.nuvio.tv.ui.components.rememberCloudDvr()
            val dvrRecordings = com.nuvio.tv.ui.components.rememberPlayableRecordings(refresh = false)
            if (visible.isEmpty()) {
                GuideBlock(
                    title = noInfoLabel,
                    isAiring = false,
                    isLive = false,
                    liveLabel = liveLabel,
                    compact = false,
                    focusRequester = requesterFor(blockKey(channel, null)),
                    onFocused = { onBlockFocused(null) },
                    onClick = { onBlockClick(null) },
                    onLongClick = onBlockLongClick,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                visible.forEach { program ->
                    androidx.compose.runtime.key(program.startMs) {
                        // Worked out once per program, not each time the guide slides.
                        // RCTV (owner, 1 Jan 2027): a game by its two teams, not "NBA Basketball".
                        val game = com.nuvio.tv.ui.screens.sports.rememberGameName(program, channel)
                        val title = game ?: remember(program.title) { cleanProgramTitle(program.title) }
                        val dvrRecording = remember(dvrRecordings, channel.id, program.startMs, program.title) {
                            if (dvrRecordings.isEmpty()) null
                            else com.nuvio.tv.data.dvr.DvrLinks.forProgram(dvrRecordings, channel, program, dvr.gameScore)
                        }
                        val left = maxOf(program.startMs, viewStartMs)
                        val right = minOf(program.endMs, viewEndMs)
                        val x = MinuteWidth * ((left - viewStartMs) / MINUTE_MS.toFloat())
                        val width = (MinuteWidth * ((right - left) / MINUTE_MS.toFloat()) - BlockGap).coerceAtLeast(2.dp)
                        GuideBlock(
                            title = title,
                            // RCTV (owner): recorded by the provider: it can be watched from the start.
                            catchUp = channel.archiveDays > 0 && program.startMs <= nowMs &&
                                program.startMs >= nowMs - channel.archiveDays * 24L * 60 * 60 * 1000,
                            isAiring = program.isAiringAt(nowMs),
                            isLive = program.isLive,
                            liveLabel = liveLabel,
                            dvrRecording = dvrRecording,
                            compact = width < 64.dp,
                            twoLines = game != null,
                            focusRequester = requesterFor(blockKey(channel, program)),
                            onFocused = { onBlockFocused(program) },
                            onClick = { onBlockClick(program) },
                            // What's on now: add it to the library; anything else: Custom, as before.
                            onLongClick = { if (!onProgramLongClick(program)) onBlockLongClick() },
                            modifier = Modifier
                                .offset(x = x)
                                .width(width)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideBlock(
    title: String,
    /** RCTV (owner): the catch-up mark beside the name (the provider recorded it). */
    catchUp: Boolean = false,
    isAiring: Boolean,
    isLive: Boolean,
    liveLabel: String,
    /** RCTV Cloud DVR: its recording: "● REC" while it's recorded, "DVR" once it's recorded. */
    dvrRecording: com.nuvio.tv.data.dvr.DvrRecording? = null,
    compact: Boolean,
    /** RCTV: a game's name (two teams): on two lines when it doesn't fit on one. */
    twoLines: Boolean = false,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        // Press and hold: what's on now goes to the library (a movie right away; a series asks
        // episode or series); anything else adds the channel to (or takes it out of) Custom.
        onLongClick = onLongClick,
        modifier = modifier
            // RCTV (owner): the focused one draws above its neighbors (glow whole).
            .zIndex(if (focused) 1f else 0f)
            .rctvGlow(focused, TileRadius, spread = GlowSpread)
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            },
        shape = ClickableSurfaceDefaults.shape(GridShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isAiring) BlockFillAiring else BlockFill,
            contentColor = GuideText,
            focusedContainerColor = BlockFocused,
            focusedContentColor = GuideText
        ),
        // RCTV redesign (owner's guide): a thin glass edge; royal when focused.
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, TileEdge), shape = GridShape),
            focusedBorder = Border(BorderStroke(2.dp, RctvDesign.Royal), shape = GridShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 6.dp else 11.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (catchUp && !compact) {
                    androidx.tv.material3.Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = androidx.compose.ui.res.stringResource(com.nuvio.tv.R.string.player_live_catch_up),
                        tint = GuideText,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = title,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    fontSize = 13.5.sp,
                    color = GuideText,
                    // RCTV: two lines, so both teams of a game read.
                    maxLines = if (twoLines) 2 else 1,
                    lineHeight = 17.sp,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (dvrRecording != null && !compact) {
                    Spacer(modifier = Modifier.width(6.dp))
                    com.nuvio.tv.ui.components.DvrMark(dvrRecording, fontSize = 11.sp, horizontalPadding = 6.dp)
                }
                if (isLive && isAiring && !compact) {
                    Spacer(modifier = Modifier.width(6.dp))
                    LiveBadge(text = liveLabel)
                }
            }
            // RCTV (owner, as YouTube TV): only the name; the times are in the panel on the right.
        }
    }
}

@Composable
private fun LiveBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        fontFamily = RctvDesign.BodyFont,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        fontSize = 10.sp,
        color = Color.White,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(BadgeRed)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

/**
 * Channel logo on a tile, no name; it can be selected like a program (lighter with a white
 * edge and a little bigger when focused). Dark one-color logos (meant for light backgrounds,
 * like many guide feeds' logos) are drawn white so they read on the tile.
 */
@Composable
private fun ChannelLogoTile(
    channel: LiveTvChannel,
    isCustom: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val url = channel.logoUrl?.takeIf { it.isNotBlank() }
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            // RCTV (owner): a focused logo (a little bigger, with its ring) draws above the
            // programs beside it, whole.
            .zIndex(if (focused) 1f else 0f)
            .rctvGlow(focused, TileRadius, spread = GlowSpread)
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            },
        shape = ClickableSurfaceDefaults.shape(GridShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LogoTileFill,
            contentColor = GuideText,
            focusedContainerColor = BlockFocused,
            focusedContentColor = GuideText
        ),
        // RCTV redesign (owner's guide): the same glass edge as the programs; royal when focused.
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, TileEdge), shape = GridShape),
            focusedBorder = Border(BorderStroke(2.dp, RctvDesign.Royal), shape = GridShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LogoFocusScale)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (url == null) {
                // Logos only in the guide: a plain TV mark when a channel has none.
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = channel.name,
                    tint = AppleTvColors.LabelOnContrast.copy(alpha = 0.5f),
                    modifier = Modifier.size(22.dp)
                )
            } else {
                val context = LocalContext.current
                // A dark one-color logo is made white as it loads (off the main thread, kept in
                // the image cache): nothing to work out or redraw while the guide scrolls.
                val request = remember(url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(240, 120)
                        .transformations(GuideLogoWhitening)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
            if (isCustom) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = CustomStar,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(11.dp)
                )
            }
        }
    }
}

/** A dark one-color logo (meant for light backgrounds) turned white for the dark tiles; others as they are. */
internal object GuideLogoWhitening : coil3.transform.Transformation() {
    override val cacheKey: String = "guide_logo_white_v1"

    override suspend fun transform(input: Bitmap, size: coil3.size.Size): Bitmap {
        // RCTV (MEM-01): readable pixels even if Coil ever hands a hardware bitmap.
        val readable = input.withReadablePixels()
        if (!runCatching { isDarkOneColorLogo(readable) }.getOrDefault(false)) {
            if (readable !== input) readable.recycle()
            return input
        }
        return runCatching {
            val output = Bitmap.createBitmap(readable.width, readable.height, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(output).drawBitmap(
                readable,
                0f,
                0f,
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = android.graphics.PorterDuffColorFilter(
                        android.graphics.Color.WHITE,
                        android.graphics.PorterDuff.Mode.SRC_IN
                    )
                }
            )
            if (readable !== input) readable.recycle()
            output
        }.getOrDefault(input)
    }
}

/**
 * True for a logo that is mostly see-through with dark, even-toned marks (navy, black or gray
 * lettering): white keeps it readable on a dark tile. Two-tone or bright logos stay as they are.
 */
private fun isDarkOneColorLogo(bitmap: Bitmap): Boolean {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return false
    val step = maxOf(1, minOf(width, height) / 24)
    var total = 0
    var clear = 0
    var sum = 0.0
    var sumSquares = 0.0
    var y = 0
    while (y < height) {
        var x = 0
        while (x < width) {
            val pixel = bitmap.getPixel(x, y)
            total++
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 40) {
                clear++
            } else {
                val r = ((pixel ushr 16) and 0xFF) / 255.0
                val g = ((pixel ushr 8) and 0xFF) / 255.0
                val b = (pixel and 0xFF) / 255.0
                val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
                sum += luminance
                sumSquares += luminance * luminance
            }
            x += step
        }
        y += step
    }
    val opaque = total - clear
    if (opaque <= 0 || clear < total * 0.2) return false
    val mean = sum / opaque
    val variance = (sumSquares / opaque) - mean * mean
    return mean < 0.32 && variance < 0.02
}

/**
 * A program's TMDB artwork, drawn like the app's landscape cards: a backdrop that already carries
 * the title as is; otherwise the backdrop, shaded at the bottom, with the title's logo (or name).
 */
@Composable
private fun GuideTmdbArt(art: GuideProgramArt) {
    var titledFailed by remember(art.titledBackdrop) { mutableStateOf(false) }
    val useTitled = art.titledBackdrop != null && !titledFailed
    val image = if (useTitled) art.titledBackdrop else art.backdrop ?: art.titledBackdrop
    var logoFailed by remember(art.logo) { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = image,
            contentDescription = art.name,
            contentScale = ContentScale.Crop,
            onError = { if (useTitled) titledFailed = true },
            modifier = Modifier.fillMaxSize()
        )
        if (!useTitled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.45f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, end = 10.dp, bottom = 9.dp)
            ) {
                if (art.logo != null && !logoFailed) {
                    AsyncImage(
                        model = art.logo,
                        contentDescription = art.name,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        onError = { logoFailed = true },
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(max = PreviewWidth * 0.7f)
                    )
                } else {
                    Text(
                        text = art.name,
                        color = AppleTvColors.Label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AppleTvType.Caption1.copy(shadow = com.nuvio.tv.ui.components.AppleTvTextShadow)
                    )
                }
            }
        }
    }
}

/** How long focus has to rest on a program before its TMDB artwork is looked up. */
private const val PREVIEW_ART_DELAY_MS = 250L

/**
 * The focused program: artwork, live/now badge, title, times and description. The artwork is the
 * program's movie or series from TMDB, as everywhere else in the app (a title card, or a backdrop
 * with the title's logo); the guide's own picture (or the channel's logo) when TMDB has none.
 */
@Composable
private fun GuidePreviewPanel(
    channelState: androidx.compose.runtime.State<LiveTvChannel?>,
    programState: androidx.compose.runtime.State<EpgProgram?>,
    cachedProgramArt: (EpgProgram) -> GuideProgramArt?,
    programArt: suspend (EpgProgram) -> GuideProgramArt,
    nowMs: Long,
    liveLabel: String,
    nowLabel: String,
    timeRange: (EpgProgram) -> String,
    modifier: Modifier = Modifier
) {
    val channel = channelState.value
    val program = programState.value
    val nowLiveLabel = stringResource(R.string.rctv_guide_now_live)
    // RCTV redesign (owner's guide): one glass card: the picture on top, then what's on.
    Column(modifier = modifier.padding(top = RulerHeight + 8.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PanelShape)
                .background(RctvDesign.Glass.copy(alpha = 0.92f))
                .border(1.dp, TileEdge, PanelShape)
        ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(RctvDesign.Midnight),
            contentAlignment = Alignment.Center
        ) {
            // The program's TMDB artwork: null while it's being looked up.
            val artKey = program?.let { "${it.channelId}|${it.startMs}|${it.title}" }
            var tmdbArt by remember(artKey) { mutableStateOf(program?.let(cachedProgramArt)) }
            LaunchedEffect(artKey) {
                val focused = program ?: return@LaunchedEffect
                if (tmdbArt != null) return@LaunchedEffect
                // Moving through the guide: only the program focus rests on is looked up.
                kotlinx.coroutines.delay(PREVIEW_ART_DELAY_MS)
                tmdbArt = programArt(focused)
            }
            val art = tmdbArt
            val channelLogo: @Composable () -> Unit = {
                if (!channel?.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = com.nuvio.tv.core.network.RctvServers.channelLogo(channel?.logoUrl),
                        contentDescription = channel?.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp)
                    )
                }
            }
            when {
                // On TMDB: its title card, or its backdrop with the title's logo, like every row.
                art != null && art.hasArt -> GuideTmdbArt(art = art)
                // Being looked up: the channel's logo meanwhile.
                program != null && art == null -> channelLogo()
                // Not on TMDB (a newscast, a game...): the guide's own picture (the Master's: Schedules
                // Direct's, with the show's title).
                !program?.imageUrl.isNullOrBlank() -> AsyncImage(
                    model = program?.imageUrl,
                    contentDescription = program?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                else -> channelLogo()
            }
            if (program != null && program.isAiringAt(nowMs)) {
                // RCTV redesign (owner's guide): "NOW LIVE" on what's on now.
                LiveBadge(
                    text = nowLiveLabel,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )
            }
        }

        Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
        if (program != null) {
            // RCTV (owner, 1 Jan 2027): a game by its two teams; the guide's own name for it below.
            val game = com.nuvio.tv.ui.screens.sports.rememberGameName(program, channel)
            Text(
                text = game ?: cleanProgramTitle(program.title),
                fontFamily = RctvDesign.TitleFont,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                color = GuideText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = listOfNotNull(timeRange(program), program.category).joinToString(" \u2022 "),
                fontFamily = RctvDesign.BodyFont,
                fontSize = 12.sp,
                color = RctvDesign.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (program.isAiringAt(nowMs)) {
                // Owner: the bar of how far the program is stays.
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TileEdge)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(program.progressAt(nowMs))
                            .fillMaxHeight()
                            .background(RctvDesign.Royal)
                    )
                }
            }
            (if (game != null) cleanProgramTitle(program.title).takeIf { it != game } else program.subtitle)?.takeIf { it.isNotBlank() }?.let { subtitle ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = subtitle,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = GuideText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            program.description?.takeIf { it.isNotBlank() }?.let { description ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = description,
                    fontFamily = RctvDesign.BodyFont,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = RctvDesign.TextSoft,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
            channel?.let {
                // Owner: only the channel's name (the provider's numbers aren't the channels' own).
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = it.name,
                    fontFamily = RctvDesign.BodyFont,
                    fontSize = 11.5.sp,
                    color = RctvDesign.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (channel != null) {
            Text(
                text = channel.name,
                fontFamily = RctvDesign.TitleFont,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 17.sp,
                color = GuideText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        }
        }
    }
}
