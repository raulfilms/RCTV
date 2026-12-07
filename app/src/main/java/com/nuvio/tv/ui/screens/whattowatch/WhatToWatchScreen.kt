package com.nuvio.tv.ui.screens.whattowatch

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.AppleTvType
import com.nuvio.tv.ui.components.tileFocusBorder
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * RCTV (owner): the "What to Watch?" page: a start page (a mood, or the roulette), the roulette's
 * filters, the spin and its pick. Its own page with its own look; nothing else in the app uses it.
 */

private val PageBackground = Color(0xFF06070B)
private val GlowBlue = Color(0xFF2F5BFF)
private val GlowPurple = Color(0xFF8B4DFF)
private val GlowRed = Color(0xFFFF3B5C)
private val GlowAmber = Color(0xFFFFB02E)
private val WheelDark = Color(0xFF161B2C)
private val TextPrimary = Color.White
private val TextSecondary = Color.White.copy(alpha = 0.68f)
private val TextTertiary = Color.White.copy(alpha = 0.46f)
private val GlassFill = Color.White.copy(alpha = 0.08f)
private val GlassEdge = Color.White.copy(alpha = 0.15f)
private val ChipSelected = Color(0xFF3563FF)
private val ChipSelectedFocused = Color(0xFF5B82FF)
private val StarGold = Color(0xFFFFC94A)
private val AccentBrush = Brush.horizontalGradient(listOf(GlowBlue, GlowPurple, GlowRed))
private val PillShape = RoundedCornerShape(percent = 50)

private fun wtwStyle(
    size: TextUnit,
    weight: FontWeight = FontWeight.Medium,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified
) = TextStyle(
    fontFamily = AppleTvType.Family,
    fontSize = size,
    fontWeight = weight,
    letterSpacing = letterSpacing,
    lineHeight = lineHeight
)

@Composable
fun WhatToWatchScreen(
    onPlay: (itemId: String, itemType: String) -> Unit,
    /** RCTV (owner): the picked title's details page. */
    onOpenDetails: (itemId: String, itemType: String) -> Unit,
    viewModel: WhatToWatchViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val myListIds by viewModel.myListIds.collectAsState()

    // Back steps back through the page (result → filters → start); on the start page it leaves.
    BackHandler(enabled = state.stage != WtwStage.START) { viewModel.back() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBackground)
            .drawBehind {
                // A blue glow on the left, a red one on the right.
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(GlowBlue.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width * 0.06f, size.height * 0.55f),
                        radius = size.width * 0.55f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(GlowRed.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.96f, size.height * 0.42f),
                        radius = size.width * 0.50f
                    )
                )
            }
    ) {
        Crossfade(targetState = state.stage, label = "wtwStage") { stage ->
            when (stage) {
                WtwStage.START -> StartStage(
                    strip = state.stripBackdrops,
                    onSpin = viewModel::openTune,
                    onQuick = viewModel::spinQuick
                )
                WtwStage.TUNE -> TuneStage(
                    filters = state.filters,
                    onMood = viewModel::toggleMood,
                    onGenre = viewModel::toggleGenre,
                    onFormat = viewModel::toggleFormat,
                    onLanguage = viewModel::toggleLanguage,
                    onSpin = viewModel::spinWithFilters,
                    onSkip = viewModel::spinRandom
                )
                WtwStage.SPINNING -> SpinningStage(moodRes = state.spinMoodRes)
                WtwStage.RESULT -> {
                    val pick = state.pick
                    if (pick != null) {
                        ResultStage(
                            pick = pick,
                            moodRes = state.spinMoodRes,
                            inMyList = pick.itemId in myListIds,
                            onPlay = { onPlay(pick.itemId, pick.itemType) },
                            onDetails = { onOpenDetails(pick.itemId, pick.itemType) },
                            onSpinAgain = viewModel::spinAgain,
                            onMyList = viewModel::toggleMyList
                        )
                    }
                }
                WtwStage.EMPTY -> EmptyStage(
                    onSpinRandom = viewModel::spinRandom,
                    onChangeFilters = viewModel::openTune
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------- start

@Composable
private fun StartStage(
    strip: List<String>,
    onSpin: () -> Unit,
    onQuick: (WtwQuickMood) -> Unit
) {
    val spinFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { spinFocus.focusSoon() }

    Box(modifier = Modifier.fillMaxSize()) {
        BackdropStrip(
            urls = strip,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 48.dp, end = 48.dp, top = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RouletteWheel(size = 64.dp)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.wtw_start_title),
                style = wtwStyle(36.sp, FontWeight.Bold),
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.wtw_start_subtitle),
                style = wtwStyle(15.sp, FontWeight.Normal, lineHeight = 21.sp),
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 580.dp)
            )
            Spacer(modifier = Modifier.height(22.dp))
            PrimaryButton(
                text = stringResource(R.string.wtw_spin_roulette),
                icon = Icons.Default.Casino,
                onClick = onSpin,
                modifier = Modifier.focusRequester(spinFocus)
            )
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.wtw_or_pick_mood).uppercase(Locale.getDefault()),
                style = wtwStyle(11.5.sp, FontWeight.SemiBold, letterSpacing = 1.6.sp),
                color = TextTertiary
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.widthIn(max = 760.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = 4
            ) {
                WtwQuickMood.entries.forEach { quick ->
                    WtwChip(
                        text = stringResource(quick.labelRes),
                        emoji = quick.emoji,
                        selected = false,
                        onClick = { onQuick(quick) }
                    )
                }
            }
        }
    }
}

/**
 * The start page's row of backdrops along the bottom: decoration only, never focused. A new mix
 * each visit, and it changes to other titles every few seconds.
 */
@Composable
private fun BackdropStrip(urls: List<String>, modifier: Modifier = Modifier) {
    if (urls.isEmpty()) return
    val context = LocalContext.current
    val sets = remember(urls) {
        urls.chunked(STRIP_SET).filter { it.size == STRIP_SET }.ifEmpty { listOf(urls) }
    }
    var shownSet by remember(sets) { mutableStateOf(0) }
    LaunchedEffect(sets) {
        if (sets.size < 2) return@LaunchedEffect
        while (true) {
            delay(STRIP_CHANGE_MS)
            shownSet = (shownSet + 1) % sets.size
        }
    }
    Box(
        modifier = modifier
            .height(104.dp)
            .clipToBounds()
            .drawWithContent {
                drawContent()
                // Fades into the page at the top and at both sides.
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to PageBackground,
                        0.55f to PageBackground.copy(alpha = 0.35f),
                        1f to PageBackground.copy(alpha = 0.15f)
                    )
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to PageBackground,
                        0.18f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1f to PageBackground
                    )
                )
            }
    ) {
        Crossfade(
            targetState = shownSet,
            animationSpec = tween(durationMillis = 1_200),
            label = "wtwStrip",
            modifier = Modifier.fillMaxSize()
        ) { setIndex ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                .padding(top = 8.dp)
                .alpha(0.75f),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sets[setIndex.coerceIn(0, sets.lastIndex)].forEach { url ->
                val request = remember(url) {
                    ImageRequest.Builder(context).data(url).size(352, 198).crossfade(true).build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(176.dp)
                        .height(99.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassFill)
                )
            }
        }
        }
    }
}

/** How many backdrops the start page's row shows at a time, and how often it changes. */
private const val STRIP_SET = 8
private const val STRIP_CHANGE_MS = 8_000L

// ---------------------------------------------------------------------------------- tune

@Composable
private fun TuneStage(
    filters: WtwFilters,
    onMood: (WtwMood) -> Unit,
    onGenre: (WtwGenre) -> Unit,
    onFormat: (WtwFormat) -> Unit,
    onLanguage: (WtwLanguage) -> Unit,
    onSpin: () -> Unit,
    onSkip: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.focusSoon() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 48.dp, end = 48.dp, top = 26.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RouletteWheel(size = 34.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.wtw_tune_title),
                style = wtwStyle(30.sp, FontWeight.Bold),
                color = TextPrimary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.wtw_tune_subtitle),
            style = wtwStyle(15.sp, FontWeight.Normal),
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))

        Column(
            modifier = Modifier
                .widthIn(max = 864.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                .padding(horizontal = 24.dp, vertical = 6.dp)
        ) {
            TuneSection(number = 1, title = R.string.wtw_section_mood) {
                WtwMood.entries.forEachIndexed { index, mood ->
                    WtwChip(
                        text = stringResource(mood.labelRes),
                        selected = filters.mood == mood,
                        onClick = { onMood(mood) },
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                    )
                }
            }
            SectionDivider()
            TuneSection(number = 2, title = R.string.wtw_section_genres) {
                WtwGenre.entries.forEach { genre ->
                    WtwChip(
                        text = stringResource(genre.labelRes),
                        selected = genre in filters.genres,
                        onClick = { onGenre(genre) }
                    )
                }
            }
            SectionDivider()
            TuneSection(number = 3, title = R.string.wtw_section_format) {
                WtwFormat.entries.forEach { format ->
                    WtwChip(
                        text = stringResource(format.labelRes),
                        emoji = format.emoji,
                        selected = filters.format == format,
                        onClick = { onFormat(format) }
                    )
                }
            }
            SectionDivider()
            TuneSection(number = 4, title = R.string.wtw_section_language) {
                WtwLanguage.entries.forEach { language ->
                    WtwChip(
                        text = stringResource(language.labelRes),
                        emoji = language.emoji,
                        selected = filters.language == language,
                        onClick = { onLanguage(language) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            val count = filters.count
            PrimaryButton(
                text = when (count) {
                    0 -> stringResource(R.string.wtw_spin_roulette)
                    1 -> stringResource(R.string.wtw_spin_with_one)
                    else -> stringResource(R.string.wtw_spin_with_many, count)
                },
                icon = Icons.Default.Casino,
                onClick = onSpin
            )
            GlassButton(
                text = stringResource(R.string.wtw_skip_random),
                icon = Icons.Default.Shuffle,
                onClick = onSkip,
                subtle = true
            )
        }
    }
}

@Composable
private fun TuneSection(
    number: Int,
    @StringRes title: Int,
    chips: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.width(190.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(AccentBrush),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = number.toString(),
                    style = wtwStyle(12.sp, FontWeight.Bold),
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(title).uppercase(Locale.getDefault()),
                style = wtwStyle(11.5.sp, FontWeight.SemiBold, letterSpacing = 1.2.sp, lineHeight = 15.sp),
                color = TextSecondary,
                maxLines = 2,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            chips()
        }
    }
}

@Composable
private fun SectionDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.07f))
    )
}

// ---------------------------------------------------------------------------------- spin

@Composable
private fun SpinningStage(@StringRes moodRes: Int?) {
    // Holds the focus while the roulette turns (nothing on this screen is pressed).
    val holder = remember { FocusRequester() }
    LaunchedEffect(Unit) { holder.focusSoon() }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RouletteWheel(
            size = 140.dp,
            spinning = true,
            modifier = Modifier
                .focusRequester(holder)
                .focusable()
        )
        Spacer(modifier = Modifier.height(26.dp))
        Text(
            text = stringResource(R.string.wtw_spinning),
            style = wtwStyle(28.sp, FontWeight.Bold),
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.wtw_spinning_subtitle),
            style = wtwStyle(15.sp, FontWeight.Normal),
            color = TextSecondary
        )
        if (moodRes != null) {
            Spacer(modifier = Modifier.height(16.dp))
            MatchPill(text = stringResource(moodRes).uppercase(Locale.getDefault()))
        }
    }
}

// ---------------------------------------------------------------------------------- result

@Composable
private fun ResultStage(
    pick: WtwPick,
    @StringRes moodRes: Int?,
    inMyList: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onSpinAgain: () -> Unit,
    onMyList: () -> Unit
) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(pick.tmdbId) { playFocus.focusSoon() }

    val moodName = moodRes?.let { stringResource(it) }
    Box(modifier = Modifier.fillMaxSize()) {
        ConfettiBurst(seed = pick.tmdbId, modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val pillLabel = stringResource(R.string.wtw_match_pill)
            val hintMood = stringResource(R.string.wtw_back_hint_mood)
            val hintFilters = stringResource(R.string.wtw_back_hint_filters)
            MatchPill(
                text = buildString {
                    append("✨ ")
                    append(pillLabel.uppercase(Locale.getDefault()))
                    if (moodName != null) {
                        append(" • ")
                        append(moodName.uppercase(Locale.getDefault()))
                    }
                    append(" ✨")
                }
            )
            Spacer(modifier = Modifier.height(20.dp))
            ResultCard(
                pick = pick,
                moodName = moodName,
                inMyList = inMyList,
                onPlay = onPlay,
                onDetails = onDetails,
                onSpinAgain = onSpinAgain,
                onMyList = onMyList,
                playFocus = playFocus,
                modifier = Modifier
                    .width(790.dp)
                    .height(366.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = buildAnnotatedString {
                    if (moodName != null) {
                        append(hintMood)
                        append(" ")
                        withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.SemiBold)) {
                            append(moodName)
                        }
                    } else {
                        append(hintFilters)
                    }
                },
                style = wtwStyle(13.sp, FontWeight.Normal),
                color = TextTertiary
            )
        }
    }
}

@Composable
private fun ResultCard(
    pick: WtwPick,
    moodName: String?,
    inMyList: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onSpinAgain: () -> Unit,
    onMyList: () -> Unit,
    playFocus: FocusRequester,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier.drawBehind {
            // A soft blue-to-red glow around the card (layered, no blur needed).
            val glowBrush = Brush.horizontalGradient(listOf(GlowBlue, GlowPurple, GlowRed))
            for (step in 1..6) {
                val grow = step * 4.dp.toPx()
                drawRoundRect(
                    brush = glowBrush,
                    topLeft = Offset(-grow, -grow),
                    size = Size(size.width + grow * 2, size.height + grow * 2),
                    cornerRadius = CornerRadius(22.dp.toPx() + grow),
                    alpha = 0.06f
                )
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
                .background(Color(0xFF0C0E14))
                .border(1.5.dp, AccentBrush, cardShape)
        ) {
            val backdrop = remember(pick.backdrop) {
                ImageRequest.Builder(context).data(pick.backdrop).size(1280, 720).crossfade(true).build()
            }
            AsyncImage(
                model = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.92f),
                            0.5f to Color.Black.copy(alpha = 0.62f),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.80f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 32.dp, end = 32.dp)
                    .width(480.dp)
            ) {
                val matchText = stringResource(R.string.wtw_match_percent, pick.matchPercent)
                val pickText = if (moodName != null) {
                    stringResource(R.string.wtw_pick_named, moodName)
                } else {
                    stringResource(R.string.wtw_pick_random)
                }
                MatchBadge(text = "$matchText • $pickText")
                Spacer(modifier = Modifier.height(12.dp))
                TitleArt(pick = pick)
                Spacer(modifier = Modifier.height(10.dp))
                MetaLine(pick = pick)
                if (!pick.overview.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = pick.overview,
                        style = wtwStyle(13.5.sp, FontWeight.Normal, lineHeight = 19.sp),
                        color = TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                // Four buttons are wider than the text above them: the row may go past it (the card has room).
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.wtw_play_now),
                        icon = Icons.Default.PlayArrow,
                        onClick = onPlay,
                        modifier = Modifier.focusRequester(playFocus)
                    )
                    GlassButton(
                        text = stringResource(R.string.wtw_spin_again),
                        icon = Icons.Default.Refresh,
                        onClick = onSpinAgain
                    )
                    // RCTV (owner): the title's details page, before My List.
                    GlassButton(
                        text = stringResource(R.string.wtw_details),
                        icon = Icons.Default.Info,
                        onClick = onDetails
                    )
                    GlassButton(
                        text = stringResource(if (inMyList) R.string.wtw_in_my_list else R.string.wtw_my_list),
                        icon = if (inMyList) Icons.Default.Check else Icons.Default.Add,
                        onClick = onMyList
                    )
                }
            }
        }
    }
}

/** The title's logo, or its name when it has none (or the logo can't be loaded). */
@Composable
private fun TitleArt(pick: WtwPick) {
    val context = LocalContext.current
    var logoFailed by remember(pick.logo) { mutableStateOf(false) }
    if (pick.logo != null && !logoFailed) {
        val request = remember(pick.logo) {
            ImageRequest.Builder(context).data(pick.logo).size(680, 160).crossfade(true).build()
        }
        Box(
            modifier = Modifier
                .width(340.dp)
                .height(76.dp)
        ) {
            AsyncImage(
                model = request,
                contentDescription = pick.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                onError = { logoFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Text(
            text = pick.title,
            style = wtwStyle(34.sp, FontWeight.Bold, lineHeight = 38.sp),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Year • age rating • runtime (or seasons) • genres • ★ rating. */
@Composable
private fun MetaLine(pick: WtwPick) {
    val runtime = when {
        pick.isTv && pick.seasons != null ->
            if (pick.seasons == 1) stringResource(R.string.wtw_seasons_one)
            else stringResource(R.string.wtw_seasons_many, pick.seasons)
        pick.runtimeMinutes != null -> {
            val hours = pick.runtimeMinutes / 60
            val minutes = pick.runtimeMinutes % 60
            when {
                hours == 0 -> stringResource(R.string.wtw_runtime_minutes, minutes)
                minutes == 0 -> stringResource(R.string.wtw_runtime_hours, hours)
                else -> stringResource(R.string.wtw_runtime_hours_minutes, hours, minutes)
            }
        }
        else -> null
    }
    // Two genres when they're short ("Action / Comedy"), else the first.
    val genres = pick.genres.take(2)
        .let { if (it.joinToString(" / ").length > 26) it.take(1) else it }
        .joinToString(" / ")
        .ifBlank { null }
    val parts = listOfNotNull(pick.year, pick.certification, runtime, genres)
    Row(verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { index, part ->
            if (index > 0) MetaDot()
            if (part == genres) {
                // The genres give way first when the line is full.
                Text(
                    text = part,
                    style = wtwStyle(13.5.sp, FontWeight.Medium),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            } else if (part == pick.certification) {
                Box(
                    modifier = Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(text = part, style = wtwStyle(11.5.sp, FontWeight.SemiBold), color = TextPrimary)
                }
            } else {
                Text(
                    text = part,
                    style = wtwStyle(13.5.sp, FontWeight.Medium),
                    color = TextPrimary,
                    maxLines = 1
                )
            }
        }
        if (pick.rating != null) {
            if (parts.isNotEmpty()) MetaDot()
            Text(text = "★", style = wtwStyle(13.5.sp, FontWeight.Bold), color = StarGold)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = String.format(Locale.US, "%.1f", pick.rating),
                style = wtwStyle(13.5.sp, FontWeight.SemiBold),
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun MetaDot() {
    Text(
        text = "•",
        style = wtwStyle(13.5.sp),
        color = TextTertiary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun MatchBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.horizontalGradient(listOf(GlowBlue.copy(alpha = 0.9f), GlowPurple.copy(alpha = 0.9f))))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(text = text, style = wtwStyle(12.5.sp, FontWeight.Bold), color = Color.White, maxLines = 1)
    }
}

@Composable
private fun MatchPill(text: String) {
    Box(
        modifier = Modifier
            .clip(PillShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, AccentBrush, PillShape)
            .padding(horizontal = 18.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            style = wtwStyle(12.5.sp, FontWeight.SemiBold, letterSpacing = 1.8.sp),
            color = TextPrimary,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------------------- nothing found

@Composable
private fun EmptyStage(onSpinRandom: () -> Unit, onChangeFilters: () -> Unit) {
    val spinFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { spinFocus.focusSoon() }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RouletteWheel(size = 72.dp)
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.wtw_empty_title),
            style = wtwStyle(26.sp, FontWeight.Bold),
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.wtw_empty_body),
            style = wtwStyle(15.sp, FontWeight.Normal),
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PrimaryButton(
                text = stringResource(R.string.wtw_spin_random),
                icon = Icons.Default.Shuffle,
                onClick = onSpinRandom,
                modifier = Modifier.focusRequester(spinFocus)
            )
            GlassButton(
                text = stringResource(R.string.wtw_change_filters),
                icon = Icons.Default.Casino,
                onClick = onChangeFilters
            )
        }
    }
}

// ---------------------------------------------------------------------------------- pieces

/** The roulette: colored wedges, a gradient rim, a hub and the pointer on top. */
@Composable
private fun RouletteWheel(size: Dp, modifier: Modifier = Modifier, spinning: Boolean = false) {
    val turning: State<Float>? = if (spinning) {
        val transition = rememberInfiniteTransition(label = "wtwWheel")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
            label = "wtwWheelTurn"
        )
    } else {
        null
    }
    val wedges = remember {
        listOf(GlowBlue, WheelDark, GlowPurple, WheelDark, GlowRed, WheelDark, GlowAmber, WheelDark)
    }
    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val wheel = radius * 0.80f
        rotate(turning?.value ?: 0f) {
            val sweep = 360f / wedges.size
            wedges.forEachIndexed { index, color ->
                drawArc(
                    color = color,
                    startAngle = index * sweep,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = Offset(center.x - wheel, center.y - wheel),
                    size = Size(wheel * 2, wheel * 2)
                )
            }
            wedges.indices.forEach { index ->
                val angle = (index * sweep) * (PI / 180.0)
                drawLine(
                    color = PageBackground,
                    start = center,
                    end = Offset(
                        center.x + (cos(angle) * wheel).toFloat(),
                        center.y + (sin(angle) * wheel).toFloat()
                    ),
                    strokeWidth = radius * 0.035f
                )
            }
        }
        drawCircle(
            brush = Brush.sweepGradient(listOf(GlowBlue, GlowPurple, GlowRed, GlowAmber, GlowBlue)),
            radius = radius * 0.89f,
            style = Stroke(width = radius * 0.13f)
        )
        drawCircle(color = Color.White, radius = radius * 0.17f)
        drawCircle(color = PageBackground, radius = radius * 0.07f)
        val pointer = Path().apply {
            moveTo(center.x - radius * 0.15f, 0f)
            lineTo(center.x + radius * 0.15f, 0f)
            lineTo(center.x, radius * 0.30f)
            close()
        }
        drawPath(pointer, Color.White)
    }
}

/** A burst of confetti falling over the result once, then gone. */
@Composable
private fun ConfettiBurst(seed: Int, modifier: Modifier = Modifier) {
    val progress = remember(seed) { Animatable(0f) }
    LaunchedEffect(seed) {
        progress.animateTo(1f, animationSpec = tween(durationMillis = 2_800, easing = LinearEasing))
    }
    val pieces = remember(seed) {
        val random = Random(seed)
        val colors = listOf(GlowBlue, GlowPurple, GlowRed, GlowAmber, Color(0xFF3DDC97), Color.White)
        List(70) {
            ConfettiPiece(
                x = random.nextFloat(),
                start = random.nextFloat() * 0.35f,
                fall = 0.7f + random.nextFloat() * 0.5f,
                sway = 0.01f + random.nextFloat() * 0.03f,
                phase = random.nextFloat() * 6.28f,
                spin = 180f + random.nextFloat() * 540f,
                color = colors[random.nextInt(colors.size)],
                round = random.nextInt(4) == 0
            )
        }
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val w = this.size.width
        val h = this.size.height
        val pieceW = 6.dp.toPx()
        val pieceH = 11.dp.toPx()
        pieces.forEach { piece ->
            val t = ((p - piece.start) / (1f - piece.start)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val x = piece.x * w + sin(piece.phase + t * 9f) * piece.sway * w
            val y = -pieceH + t * piece.fall * h
            val alpha = if (t < 0.75f) 1f else ((1f - t) / 0.25f).coerceIn(0f, 1f)
            if (piece.round) {
                drawCircle(color = piece.color, radius = pieceW * 0.55f, center = Offset(x, y), alpha = alpha)
            } else {
                rotate(degrees = piece.spin * t, pivot = Offset(x, y)) {
                    drawRect(
                        color = piece.color,
                        topLeft = Offset(x - pieceW / 2f, y - pieceH / 2f),
                        size = Size(pieceW, pieceH),
                        alpha = alpha
                    )
                }
            }
        }
    }
}

private class ConfettiPiece(
    val x: Float,
    val start: Float,
    val fall: Float,
    val sway: Float,
    val phase: Float,
    val spin: Float,
    val color: Color,
    val round: Boolean
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun WtwChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emoji: String? = null
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = ClickableSurfaceDefaults.shape(PillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) ChipSelected else GlassFill,
            contentColor = Color.White,
            focusedContainerColor = if (selected) ChipSelectedFocused else Color.White,
            focusedContentColor = if (selected) Color.White else Color.Black,
            pressedContainerColor = if (selected) ChipSelectedFocused else Color.White,
            pressedContentColor = if (selected) Color.White else Color.Black
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, if (selected) ChipSelectedFocused else GlassEdge),
                shape = PillShape
            ),
            focusedBorder = tileFocusBorder(PillShape),
            pressedBorder = tileFocusBorder(PillShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (emoji != null) {
                Text(text = emoji, style = wtwStyle(14.sp))
            }
            Text(
                text = text,
                style = wtwStyle(14.sp, if (selected) FontWeight.SemiBold else FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

/** The white button (Spin the Roulette, Play Now...). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PrimaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = ClickableSurfaceDefaults.shape(PillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.92f),
            contentColor = Color.Black,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Color.White,
            pressedContentColor = Color.Black
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = tileFocusBorder(PillShape),
            pressedBorder = tileFocusBorder(PillShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f)
    ) {
        ButtonContent(text = text, icon = icon, weight = FontWeight.Bold)
    }
}

/** The glass buttons (Spin Again, + My List, Skip & Spin Random). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun GlassButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtle: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = ClickableSurfaceDefaults.shape(PillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (subtle) Color.Transparent else Color.White.copy(alpha = 0.14f),
            contentColor = if (subtle) TextSecondary else Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Color.White,
            pressedContentColor = Color.Black
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (subtle) Border.None else Border(BorderStroke(1.dp, GlassEdge), shape = PillShape),
            focusedBorder = tileFocusBorder(PillShape),
            pressedBorder = tileFocusBorder(PillShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f)
    ) {
        ButtonContent(text = text, icon = icon, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector, weight: FontWeight) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .padding(start = 18.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(text = text, style = wtwStyle(15.sp, weight), maxLines = 1)
    }
}

/** Focus [this] as soon as it's on screen (a stage change can take a frame or two). */
private suspend fun FocusRequester.focusSoon() {
    repeat(6) {
        if (runCatching { requestFocus() }.isSuccess) return
        delay(32)
    }
}
