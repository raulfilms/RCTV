@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.tv.material3.ExperimentalTvMaterial3Api::class
)

package com.nuvio.tv.ui.components

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.ui.theme.rctvGlow
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.util.StableList
import com.nuvio.tv.ui.util.localizedContentType
import com.nuvio.tv.ui.util.localizedGenreLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.style.TextAlign
import com.nuvio.tv.domain.model.StreamingService
import com.nuvio.tv.domain.model.MetaPreview as AppleMetaPreview
import com.nuvio.tv.domain.model.PLACEHOLDER_IMAGE_URL
import com.nuvio.tv.ui.util.rememberLongPressKeyTracker
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextAlign as AppleTextAlign
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource

/*
 * Pieces of the Apple TV (tvOS 26) style home screen:
 *  - AppleHeroCarousel: full-bleed featured carousel with logo, meta line,
 *    two-line description, glass Play / + / i buttons, a "next" chevron and
 *    glass page dots.
 *  - AppleAmbientBackdrop: the soft blurred wash of the featured artwork that
 *    sits behind the rows once the hero scrolls away.
 *  - AppleRowTitle and the shared measurements used by the rows.
 */

/** Left edge shared by the hero text and every row (the sheet's safe-x margin). */
val AppleTvContentStart: Dp = AppleTvSpacing.SafeX

/** Space between cards in a row (the sheet's grid gap). */
val AppleTvCardSpacing: Dp = AppleTvSpacing.GridGap

/** How much a focused card or button grows (the sheet's focus-scale). */
const val AppleTvFocusScale: Float = 1.1f

/** Shadow under a focused card (the sheet's shadow-focus: black 55 %, 24 dp soft). */
@OptIn(ExperimentalTvMaterial3Api::class)
val AppleTvFocusGlow: Glow = Glow(elevationColor = Color.Black.copy(alpha = 0.55f), elevation = 24.dp)

val AppleTvTextShadow: Shadow = Shadow(
    color = Color.Black.copy(alpha = 0.45f),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f
)

private const val HERO_AUTO_ADVANCE_MS = 9_000L
private val HeroPillShape = AppleTvRadius.Pill
// Unfocused buttons and pills: the app's contrast color (#53597E).
private val GlassFill = AppleTvColors.Contrast
private val OnWhite = AppleTvColors.FocusLabel

/** Row header ("Continue Watching", "Top 10 …"). */
@Composable
fun AppleRowTitle(
    text: String,
    modifier: Modifier = Modifier,
    contentStart: Dp = AppleTvContentStart,
    /** Space between the name and the row's cards. */
    bottomGap: Dp = 10.dp,
    /** Bold names with more room around them (the streaming hubs, like Disney+). */
    bold: Boolean = false
) {
    Text(
        text = text,
        color = AppleTvColors.Label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = AppleTvType.Headline.copy(
            shadow = AppleTvTextShadow,
            fontWeight = if (bold) FontWeight.Bold else AppleTvType.Headline.fontWeight,
            letterSpacing = if (bold) 0.2.sp else AppleTvType.Headline.letterSpacing
        ),
        modifier = modifier.padding(start = contentStart, end = contentStart, bottom = bottomGap)
    )
}

/** False while the Apple TV style home is scrolled down: the "‹ Home" pill hides then, like tvOS. */
object AppleHomeChrome {
    val showSectionPill = mutableStateOf(true)

    // Home and Movies & TV show the same page; only the one on screen now drives the pill,
    // so the page that is leaving can't switch it back on while the new one is scrolled down.
    private var owner: Any? = null

    fun report(page: Any, atTop: Boolean) {
        owner = page
        showSectionPill.value = atTop
    }

    fun release(page: Any) {
        if (owner === page) {
            owner = null
            showSectionPill.value = true
        }
    }
}

/**
 * The page background behind the rows: the app's solid #17161B. At the top of the
 * home page the featured artwork covers it and fades into it; it shows as soon as the
 * rows scroll up. [imageUrl] is kept for callers but doesn't tint the background.
 */
@Composable
fun AppleAmbientBackdrop(
    @Suppress("UNUSED_PARAMETER") imageUrl: String?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(AppleTvColors.Background))
}

/**
 * Apple TV style featured carousel.
 *
 * @param heroHeight height of the hero slot in the list (the rows start below it).
 * @param imageHeight height of the artwork, normally the full screen, so it keeps
 *   showing behind the first row until the user scrolls.
 * @param scrollFraction 0 when the page is at the top, 1 once the hero has scrolled
 *   away; read only while drawing, so scrolling never recomposes the hero.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AppleHeroCarousel(
    items: StableList<MetaPreview>,
    heroHeight: Dp,
    imageHeight: Dp,
    scrollFraction: () -> Float,
    onPlay: (MetaPreview) -> Unit,
    onDetails: (MetaPreview) -> Unit,
    onToggleLibrary: (MetaPreview) -> Unit,
    isInLibrary: (MetaPreview) -> Boolean,
    modifier: Modifier = Modifier,
    playFocusRequester: FocusRequester? = null,
    initialActiveIndex: Int = 0,
    onItemFocus: (MetaPreview) -> Unit = {},
    onActiveItemChanged: (MetaPreview) -> Unit = {},
    /** RCTV: the (+) Library button, for the slides that are titles (Home's live ones and banners have none). */
    showLibraryButton: (MetaPreview) -> Boolean = { true }
) {
    if (items.isEmpty()) return

    val currentOnItemFocus by rememberUpdatedState(onItemFocus)
    val currentOnActiveItemChanged by rememberUpdatedState(onActiveItemChanged)
    val currentScrollFraction by rememberUpdatedState(scrollFraction)

    var activeIndex by remember {
        mutableIntStateOf(initialActiveIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    }
    val safeIndex = activeIndex.coerceIn(0, items.size - 1)
    val activeItem = items[safeIndex]
    var isFocused by remember { mutableStateOf(false) }
    val internalPlayRequester = remember { FocusRequester() }
    val playRequester = playFocusRequester ?: internalPlayRequester

    fun showNext() {
        if (items.size > 1) activeIndex = (safeIndex + 1) % items.size
    }

    LaunchedEffect(safeIndex, isFocused) {
        if (isFocused) items.getOrNull(safeIndex)?.let { currentOnItemFocus(it) }
    }
    LaunchedEffect(safeIndex, items) {
        items.getOrNull(safeIndex)?.let { currentOnActiveItemChanged(it) }
    }
    // RCTV: a slideshow. It moves on to the next title on its own every few seconds, also while
    // focus is on its buttons; each press of the remote on the hero (or a change of slide) starts
    // the wait over, so it never changes under the viewer while they're choosing. Only while the
    // hero is on screen.
    var lastInteraction by remember { mutableIntStateOf(0) }
    LaunchedEffect(safeIndex, lastInteraction, items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(HERO_AUTO_ADVANCE_MS)
            if (currentScrollFraction() < 0.5f) {
                activeIndex = (safeIndex + 1) % items.size
                return@LaunchedEffect
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .onFocusChanged { isFocused = it.hasFocus }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) lastInteraction++
                false
            }
    ) {
        AppleHeroArtwork(
            items = items,
            activeIndex = safeIndex,
            heroHeight = heroHeight,
            imageHeight = imageHeight,
            scrollFraction = scrollFraction
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = AppleTvContentStart, end = AppleTvContentStart, bottom = 34.dp)
        ) {
            Crossfade(
                targetState = safeIndex,
                animationSpec = tween(durationMillis = 350),
                label = "appleHeroInfo"
            ) { index ->
                items.getOrNull(index)?.let { AppleHeroInfo(item = it) }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // The buttons stay put while the slides change, so focus never jumps.
            Row(
                modifier = Modifier
                    .focusRestorer { playRequester }
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(AppleTvSpacing.Space3),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppleGlassButton(
                    onClick = { onPlay(activeItem) },
                    shape = HeroPillShape,
                    minWidth = 116.dp,
                    modifier = Modifier
                        .focusRequester(playRequester)
                        .height(38.dp)
                ) { color ->
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(AppleTvSpacing.Space1))
                        Text(
                            text = stringResource(R.string.hero_play),
                            color = color,
                            style = AppleTvType.Callout,
                            maxLines = 1
                        )
                    }
                }
                if (showLibraryButton(activeItem)) {
                    AppleGlassIconButton(
                        icon = if (isInLibrary(activeItem)) Icons.Filled.Check else Icons.Filled.Add,
                        onClick = { onToggleLibrary(activeItem) }
                    )
                }
                AppleGlassIconButton(
                    icon = Icons.Outlined.Info,
                    onClick = { onDetails(activeItem) }
                )
                if (items.size > 1) {
                    AppleGlassIconButton(
                        icon = Icons.Filled.ChevronRight,
                        onClick = { showNext() },
                        bare = true,
                        modifier = Modifier.onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                showNext()
                                true
                            } else {
                                false
                            }
                        }
                    )
                }
            }
        }

        if (items.size > 1) {
            AppleHeroPageDots(
                count = items.size,
                activeIndex = safeIndex,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun AppleHeroArtwork(
    items: StableList<MetaPreview>,
    activeIndex: Int,
    heroHeight: Dp,
    imageHeight: Dp,
    scrollFraction: () -> Float
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val requestWidthPx = remember(configuration.screenWidthDp, density) {
        with(density) { configuration.screenWidthDp.dp.roundToPx() }.coerceAtLeast(1)
    }
    val requestHeightPx = remember(imageHeight, density) {
        with(density) { imageHeight.roundToPx() }.coerceAtLeast(1)
    }
    val heroFraction = (heroHeight / imageHeight).coerceIn(0.1f, 1f)

    // Taller than its slot: the artwork keeps running behind the first row.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top, unbounded = true)
            .height(imageHeight)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Soft shade at the left and bottom so the text and buttons read well.
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.55f),
                            0.35f to Color.Black.copy(alpha = 0.28f),
                            0.6f to Color.Transparent
                        )
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.45f)
                        )
                    )
                )
                // Fade the artwork out: at the top of the page it fades near the
                // bottom of the screen; once scrolled it ends with the hero slot.
                val f = scrollFraction().coerceIn(0f, 1f)
                val fadeEnd = size.height * (1f + (heroFraction - 1f) * f)
                // Short fade: at the top the artwork runs to the bottom of the screen; once
                // scrolled it ends in a clean edge over the gray, as on Apple TV.
                val fadeLength = size.height * 0.04f
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startY = fadeEnd - fadeLength,
                        endY = fadeEnd
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        Crossfade(
            targetState = activeIndex,
            animationSpec = tween(durationMillis = 600),
            modifier = Modifier.fillMaxSize(),
            label = "appleHeroArtwork"
        ) { index ->
            val item = items.getOrNull(index) ?: return@Crossfade
            val url = item.backdropUrl
            val model = remember(context, url, requestWidthPx, requestHeightPx) {
                ImageRequest.Builder(context)
                    .data(url)
                    .size(width = requestWidthPx, height = requestHeightPx)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun AppleHeroInfo(item: MetaPreview) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val logoRequestWidthPx = remember(density) { with(density) { 300.dp.roundToPx() } }
    val logoRequestHeightPx = remember(density) { with(density) { 90.dp.roundToPx() } }
    val logoModel = remember(context, item.logo, logoRequestWidthPx, logoRequestHeightPx) {
        item.logo?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(width = logoRequestWidthPx, height = logoRequestHeightPx)
                .crossfade(true)
                .build()
        }
    }
    var logoFailed by remember(item.logo) { mutableStateOf(false) }
    val metaText = remember(context, item.apiType, item.genres) {
        buildList {
            localizedContentType(context, item.apiType).takeIf { it.isNotBlank() }?.let { add(it) }
            item.genres
                .filter { it.isNotBlank() }
                .take(2)
                .forEach { add(localizedGenreLabel(context, it)) }
        }.joinToString(separator = " · ")
    }
    val ageRating = item.ageRating?.trim()?.takeIf { it.isNotBlank() }

    Column(modifier = Modifier.widthIn(max = 400.dp)) {
        if (logoModel != null && !logoFailed) {
            AsyncImage(
                model = logoModel,
                contentDescription = item.name,
                onError = { logoFailed = true },
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                modifier = Modifier
                    .height(84.dp)
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
            )
        } else {
            Text(
                text = item.name,
                color = AppleTvColors.Label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = AppleTvType.Title2.copy(shadow = AppleTvTextShadow)
            )
        }

        if (metaText.isNotBlank() || ageRating != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        color = AppleTvColors.LabelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AppleTvType.Caption2.copy(shadow = AppleTvTextShadow),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (ageRating != null) {
                    if (metaText.isNotBlank()) Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .border(
                                border = BorderStroke(1.dp, AppleTvColors.LabelSecondary),
                                shape = RoundedCornerShape(3.dp)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = ageRating,
                            color = AppleTvColors.LabelSecondary,
                            style = AppleTvType.Caption2,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        item.description?.takeIf { it.isNotBlank() }?.let { description ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                color = AppleTvColors.LabelSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = AppleTvType.Body.copy(shadow = AppleTvTextShadow)
            )
        }
    }
}

@Composable
private fun AppleHeroPageDots(
    count: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(HeroPillShape)
            .background(AppleTvColors.ContrastGlass)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val active = index == activeIndex
            val width by animateDpAsState(
                targetValue = if (active) 16.dp else 5.dp,
                animationSpec = tween(durationMillis = 250),
                label = "appleHeroDotWidth"
            )
            Box(
                modifier = Modifier
                    .size(width = width, height = 5.dp)
                    .clip(HeroPillShape)
                    .background(if (active) Color.White else Color.White.copy(alpha = 0.45f))
            )
        }
    }
}

/**
 * Button (capsule or circle): the app's contrast color with white content when idle, solid
 * white with black content when focused, growing with a soft shadow (the tvOS focus look).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AppleGlassButton(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    /** Narrowest the button gets; its content is centered inside. */
    minWidth: Dp = 0.dp,
    bare: Boolean = false,
    content: @Composable (contentColor: Color) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val contentColor by animateColorAsState(
        targetValue = if (focused) OnWhite else Color.White,
        animationSpec = tween(durationMillis = 150),
        label = "appleGlassButtonContent"
    )
    Card(
        onClick = onClick,
        modifier = modifier.onFocusChanged { focused = it.isFocused || it.hasFocus },
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(
            containerColor = if (bare) Color.Transparent else GlassFill,
            focusedContainerColor = Color.White
        ),
        border = CardDefaults.border(border = Border.None, focusedBorder = Border.None),
        scale = CardDefaults.scale(focusedScale = AppleTvFocusScale),
        glow = CardDefaults.glow(focusedGlow = AppleTvFocusGlow)
    ) {
        // At least as wide as the button (minWidth), so the icon or label is centered both ways.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(min = minWidth),
            contentAlignment = Alignment.Center
        ) {
            content(contentColor)
        }
    }
}

/** RCTV redesign (owner's guide pill): midnight glass with a thin edge; royal with a glow when focused. */
@Composable
private fun RctvGlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (contentColor: Color) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Card(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .rctvGlow(focused, 17.dp, spread = 6.dp),
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(
            containerColor = com.nuvio.tv.ui.theme.RctvDesign.Glass.copy(alpha = 0.86f),
            focusedContainerColor = com.nuvio.tv.ui.theme.RctvDesign.Royal
        ),
        border = CardDefaults.border(
            border = Border(androidx.compose.foundation.BorderStroke(1.dp, com.nuvio.tv.ui.theme.RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(androidx.compose.foundation.BorderStroke(1.5.dp, com.nuvio.tv.ui.theme.RctvDesign.RoyalLight), shape = shape)
        ),
        scale = CardDefaults.scale(focusedScale = 1f)
    ) {
        Box(modifier = Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
            content(Color.White)
        }
    }
}

@Composable
internal fun AppleGlassIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bare: Boolean = false
) {
    AppleGlassButton(
        onClick = onClick,
        shape = CircleShape,
        bare = bare,
        minWidth = 38.dp,
        modifier = modifier.size(38.dp)
    ) { color ->
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(if (bare) 26.dp else 20.dp)
        )
    }
}

/**
 * "Streaming Services" row: one tile per service, the app's contrast color with the service's
 * logo centered on it. Selecting a tile opens that service's page.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AppleStreamingServicesRow(
    /** Row name above the tiles; null for none (the Disney+ page's brand tiles). */
    title: String?,
    services: List<StreamingService>,
    onServiceClick: (StreamingService) -> Unit,
    modifier: Modifier = Modifier,
    rowFocusRequester: FocusRequester? = null,
    initialFocusIndex: Int = -1,
    onItemFocused: (Int) -> Unit = {},
    /** Left margin of the first tile (and where a focused tile stops). */
    contentStart: Dp = AppleTvContentStart
) {
    if (services.isEmpty()) return

    val itemRequesters = remember(services.size) { List(services.size) { FocusRequester() } }
    var lastFocusedIndex by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    // Coming back from a service page: put focus back on the tile that was opened.
    LaunchedEffect(initialFocusIndex, services.size) {
        val target = initialFocusIndex
        if (target !in services.indices) return@LaunchedEffect
        runCatching { listState.scrollToItem(target) }
        repeat(4) {
            withFrameNanos { }
            val focused = runCatching { itemRequesters[target].requestFocus(); true }.getOrDefault(false)
            if (focused) return@LaunchedEffect
        }
    }

    // Keep the focused tile at the row's left edge, like the other rows.
    val density = LocalDensity.current
    val parentSpec = LocalBringIntoViewSpec.current
    val startPx = with(density) { contentStart.toPx() }
    val horizontalSpec = remember(parentSpec, startPx) {
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : BringIntoViewSpec {
            override val scrollAnimationSpec: AnimationSpec<Float> = parentSpec.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val childSize = kotlin.math.abs(size)
                val space = containerSize - startPx
                val leading = if (childSize <= containerSize && space < childSize) containerSize - childSize else startPx
                return offset - leading
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) AppleRowTitle(text = title)
        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalSpec) {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (rowFocusRequester != null) Modifier.focusRequester(rowFocusRequester) else Modifier)
                    .focusRestorer { itemRequesters.getOrNull(lastFocusedIndex) ?: FocusRequester.Default }
                    .focusGroup(),
                contentPadding = PaddingValues(start = contentStart, end = contentStart),
                horizontalArrangement = Arrangement.spacedBy(AppleTvCardSpacing)
            ) {
                itemsIndexed(
                    items = services,
                    key = { _, service -> "streaming_service_${service.key}" }
                ) { index, service ->
                    AppleStreamingServiceTile(
                        service = service,
                        onClick = { onServiceClick(service) },
                        modifier = Modifier
                            .focusRequester(itemRequesters[index])
                            .onFocusChanged {
                                if (it.isFocused) {
                                    lastFocusedIndex = index
                                    onItemFocused(index)
                                }
                            }
                    )
                }
            }
        }
    }
}

/** Streaming service tiles: the sheet's 5-column width, 16:9. */
private val AppleStreamingTileWidth: Dp = AppleTvSpacing.Col5
private val AppleStreamingTileHeight: Dp = AppleTvSpacing.Col5 * (9f / 16f)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun AppleStreamingServiceTile(
    service: StreamingService,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = remember { RoundedCornerShape(AppleTvRadius.Poster) }
    // Every tile in the app's contrast color (#2B2F37), the logo centered on it. The bundled logos
    // are drawn for dark tiles: black lettering was made white, brand colors kept. A full-bleed tile
    // (e.g. discovery+ Originals) is just its picture, edge to edge.

    Card(
        onClick = onClick,
        modifier = modifier.size(width = AppleStreamingTileWidth, height = AppleStreamingTileHeight),
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(
            containerColor = AppleTvColors.Contrast,
            focusedContainerColor = AppleTvColors.ContrastHigh
        ),
        // RCTV: the white outline every tile has while focused (see TileFocus.kt).
        border = tileCardBorder(shape),
        scale = CardDefaults.scale(focusedScale = AppleTvFocusScale),
        glow = CardDefaults.glow(focusedGlow = AppleTvFocusGlow)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .then(if (service.fullBleed) Modifier else Modifier.padding(horizontal = 18.dp, vertical = 18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = service.logoRes),
                contentDescription = service.name,
                contentScale = if (service.fullBleed) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * "See All" card at the end of an Apple TV style row: poster sized glass card with an
 * arrow and a label; white with dark content when focused.
 */
@Composable
fun AppleSeeAllCard(
    label: String,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val contentColor by animateColorAsState(
        targetValue = if (focused) OnWhite else Color.White,
        animationSpec = tween(durationMillis = 150),
        label = "appleSeeAllContent"
    )
    val badgeColor by animateColorAsState(
        targetValue = if (focused) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.18f),
        animationSpec = tween(durationMillis = 150),
        label = "appleSeeAllBadge"
    )
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    Card(
        onClick = onClick,
        modifier = modifier
            .size(width = width, height = height)
            .onFocusChanged { focused = it.isFocused || it.hasFocus },
        shape = CardDefaults.shape(shape = shape),
        // The app's contrast color, white when focused.
        colors = CardDefaults.colors(
            containerColor = AppleTvColors.Contrast,
            focusedContainerColor = AppleTvColors.FocusFill
        ),
        // RCTV: the white outline every tile has while focused (see TileFocus.kt).
        border = tileCardBorder(shape),
        scale = CardDefaults.scale(focusedScale = AppleTvFocusScale),
        glow = CardDefaults.glow(focusedGlow = AppleTvFocusGlow)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = label,
                color = contentColor,
                style = AppleTvType.Callout,
                textAlign = AppleTextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/** One choice in the filter menu. [value] null means "all"; [count] is how many titles match it. */
@androidx.compose.runtime.Immutable
data class AppleFilterOption(val label: String, val value: String?, val count: Int? = null)

/** A titled group of choices in the filter menu (Type, Genre, Year). [options] starts with the "All" row. */
@androidx.compose.runtime.Immutable
data class AppleFilterSection(
    val key: String,
    val title: String,
    val options: List<AppleFilterOption>,
    val selectedValue: String?
)

private val AppleMenuFill = AppleTvColors.Contrast
private val AppleMenuDividerColor = AppleTvColors.DividerOnContrast

/**
 * Glass pill for the top right of a See All page ("Filters  v", or the active choices such
 * as "Action · 2024"). Opens one dark tvOS-style menu with every section together (Type,
 * Genre, Year), each with an "All" row and how many titles match each choice. Picking a row
 * applies right away and keeps the menu open, so several filters can be set in one visit;
 * the menu closes with Back or with "Clear Filters".
 */
@Composable
fun AppleFilterMenuButton(
    label: String,
    sections: List<AppleFilterSection>,
    hasActiveFilter: Boolean,
    clearLabel: String,
    onSelect: (sectionKey: String, option: AppleFilterOption) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    /** Icon before the label; null for a plain "Label ⌄" pill. */
    leadingIcon: ImageVector? = Icons.Filled.Tune,
    /** Close the menu once a row is picked (single-choice menus). */
    closeOnSelect: Boolean = false,
    /** Called each time the menu opens (e.g. to look up its counts). */
    onExpand: () -> Unit = {},
    /** Puts focus on the pill from elsewhere (e.g. Right at the end of a See All grid's row). */
    buttonFocusRequester: FocusRequester? = null,
    /** RCTV redesign: the owner's glass pill (royal when focused) instead of the white one. */
    rctvStyle: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    val firstRowRequester = remember { FocusRequester() }
    val pill: @Composable (Modifier, @Composable (Color) -> Unit) -> Unit = { pillModifier, pillContent ->
        val toggle = {
            expanded = !expanded
            if (expanded) onExpand()
        }
        if (rctvStyle) {
            RctvGlassPill(onClick = toggle, modifier = pillModifier, content = pillContent)
        } else {
            AppleGlassButton(onClick = toggle, shape = HeroPillShape, minWidth = 140.dp, modifier = pillModifier, content = pillContent)
        }
    }

    // Opening the menu puts focus on its first row.
    LaunchedEffect(expanded) {
        if (!expanded) return@LaunchedEffect
        repeat(8) {
            withFrameNanos { }
            if (runCatching { firstRowRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }

    Box(modifier = modifier) {
        pill(
            Modifier
                .height(if (rctvStyle) 34.dp else 40.dp)
                .then(if (buttonFocusRequester != null) Modifier.focusRequester(buttonFocusRequester) else Modifier)
        ) { color ->
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = label,
                    color = color,
                    style = if (rctvStyle) {
                        androidx.compose.ui.text.TextStyle(
                            fontFamily = com.nuvio.tv.ui.theme.RctvDesign.BodyFont,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    } else {
                        AppleTvType.Callout
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .widthIn(min = 260.dp, max = 300.dp)
                .heightIn(max = 420.dp),
            // Solid menu in the contrast color (no colored edge), so the white names read clearly.
            shape = RoundedCornerShape(AppleTvRadius.Panel),
            containerColor = AppleMenuFill,
            tonalElevation = 0.dp,
            shadowElevation = 16.dp
        ) {
            sections.forEachIndexed { sectionIndex, section ->
                if (sectionIndex > 0) AppleFilterMenuDivider()
                if (section.title.isNotBlank()) {
                    Text(
                        text = section.title,
                        color = AppleTvColors.LabelOnContrast,
                        style = AppleTvType.Caption1,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 4.dp)
                    )
                }
                section.options.forEachIndexed { optionIndex, option ->
                    androidx.compose.runtime.key(section.key, option.value) {
                        AppleFilterMenuRow(
                            label = option.label,
                            count = option.count,
                            isSelected = option.value == section.selectedValue,
                            focusRequester = if (sectionIndex == 0 && optionIndex == 0) firstRowRequester else null,
                            onClick = {
                                onSelect(section.key, option)
                                if (closeOnSelect) expanded = false
                            }
                        )
                    }
                }
            }
            if (hasActiveFilter) {
                AppleFilterMenuDivider()
                AppleFilterMenuRow(
                    label = clearLabel,
                    leadingIcon = Icons.Filled.Close,
                    onClick = {
                        onClearAll()
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun AppleFilterMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(1.dp)
            .background(AppleMenuDividerColor)
    )
}

/** One row of the filter menu: check mark when chosen, name, count on the right; white pill on focus. */
@Composable
private fun AppleFilterMenuRow(
    label: String,
    onClick: () -> Unit,
    isSelected: Boolean = false,
    count: Int? = null,
    leadingIcon: ImageVector? = null,
    focusRequester: FocusRequester? = null
) {
    var rowFocused by remember { mutableStateOf(false) }
    val textColor = if (rowFocused) OnWhite else AppleTvColors.Label
    val countColor = if (rowFocused) OnWhite.copy(alpha = 0.6f) else AppleTvColors.LabelOnContrast
    DropdownMenuItem(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(HeroPillShape)
            .background(if (rowFocused) Color.White else Color.Transparent)
            .onFocusChanged { rowFocused = it.isFocused || it.hasFocus },
        leadingIcon = {
            Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                val icon = leadingIcon ?: if (isSelected) Icons.Filled.Check else null
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = textColor,
                    style = AppleTvType.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (count != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = count.toString(),
                        color = countColor,
                        style = AppleTvType.Caption1,
                        maxLines = 1
                    )
                }
            }
        },
        onClick = onClick,
        colors = MenuDefaults.itemColors(
            textColor = textColor,
            leadingIconColor = textColor,
            trailingIconColor = textColor
        )
    )
}

/** Size of the horizontal (16:9) cards used by landscape rows. */
val AppleLandscapeCardWidth: Dp = AppleTvSpacing.Col4
val AppleLandscapeCardHeight: Dp = AppleTvSpacing.Col4 * (9f / 16f)

/**
 * How long a card waits for its title art before showing the plain artwork meanwhile. Short, so cards
 * never look slow; art already looked up (most cards after the first visit) shows at once.
 */
private const val TITLE_ART_WAIT_MS = 300L

/** Room kept at a card's bottom-right for its flag, so the title never runs under it. */
private val FlagCornerReserve = 10.dp + CountryFlagHeight * 2.4f + 8.dp

/**
 * Horizontal 16:9 card for landscape rows (e.g. Popular Series): wide artwork,
 * title logo (or the name) at the bottom left, optional rank number; grows with a
 * soft shadow when focused, like every other card.
 *
 * On screens that provide [LocalTitleArtResolver], the card looks up its title art as it appears:
 * TMDB's backdrop with the title already on it (shown as is, like Disney+), or else the title logo
 * over the plain backdrop, or else the name.
 */
@Composable
fun AppleLandscapeCard(
    item: AppleMetaPreview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = AppleLandscapeCardWidth,
    height: Dp = AppleLandscapeCardHeight,
    cornerRadius: Dp = AppleTvRadius.Poster,
    rankNumber: Int? = null,
    isWatched: Boolean = false,
    focusRequester: FocusRequester? = null,
    onFocus: (AppleMetaPreview) -> Unit = {},
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val isPlaceholder = item.poster == PLACEHOLDER_IMAGE_URL

    // Title art, when the screen looks it up (see LocalTitleArtResolver).
    val titleArt = LocalTitleArtResolver.current
    var resolvedItem by remember(item, titleArt) { mutableStateOf(titleArt?.cached(item)) }
    var waitedForArt by remember(item, titleArt) { mutableStateOf(false) }
    LaunchedEffect(item, titleArt) {
        if (titleArt == null || isPlaceholder || resolvedItem != null) return@LaunchedEffect
        val wait = launch {
            delay(TITLE_ART_WAIT_MS)
            waitedForArt = true
        }
        resolvedItem = try {
            titleArt.resolve(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            item
        }
        wait.cancel()
    }
    val artPending = titleArt != null && !isPlaceholder && resolvedItem == null
    val shown = resolvedItem ?: item
    // A backdrop that already carries the title is shown as is, with nothing laid over it. If it
    // doesn't load, the plain backdrop with the logo (or name) over it takes its place.
    var titledArtFailed by remember(shown.landscapePoster) { mutableStateOf(false) }
    val useTitledArt = shown.landscapeHasTitle && !titledArtFailed
    val showTitleOverlay = !artPending && !useTitledArt

    val imageUrl = when {
        useTitledArt -> shown.landscapePoster
        shown.landscapeHasTitle -> null
        else -> shown.landscapePoster
    }?.takeIf { it.isNotBlank() }
        ?: shown.background?.takeIf { it.isNotBlank() }
        ?: shown.poster
    val widthPx = remember(width, density) { with(density) { width.roundToPx() }.coerceAtLeast(1) }
    val heightPx = remember(height, density) { with(density) { height.roundToPx() }.coerceAtLeast(1) }
    val imageModel = remember(context, imageUrl, widthPx, heightPx) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(width = widthPx, height = heightPx)
            .crossfade(true)
            .build()
    }
    val logoModel = remember(context, shown.logo, widthPx) {
        shown.logo?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(width = widthPx, height = with(density) { 40.dp.roundToPx() })
                .crossfade(true)
                .build()
        }
    }
    var logoFailed by remember(shown.logo) { mutableStateOf(false) }
    val flagCountry = shown.flagCountry?.takeIf { it.isNotBlank() }
    var longPressTriggered by remember { mutableStateOf(false) }
    val longPressKeyTracker = rememberLongPressKeyTracker()

    Card(
        onClick = {
            if (longPressTriggered) longPressTriggered = false else onClick()
        },
        modifier = modifier
            .size(width = width, height = height)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { if (it.isFocused) onFocus(item) }
            .onPreviewKeyEvent { event ->
                if (onLongPress == null) return@onPreviewKeyEvent false
                val native = event.nativeKeyEvent
                if (native.action == android.view.KeyEvent.ACTION_DOWN &&
                    native.keyCode == android.view.KeyEvent.KEYCODE_MENU
                ) {
                    longPressTriggered = true
                    onLongPress()
                    return@onPreviewKeyEvent true
                }
                if (longPressKeyTracker.handle(native, ::isAppleSelectKey) {
                        longPressTriggered = true
                        onLongPress()
                    }
                ) {
                    if (native.action == android.view.KeyEvent.ACTION_UP) longPressTriggered = false
                    return@onPreviewKeyEvent true
                }
                if (native.action == android.view.KeyEvent.ACTION_UP && longPressTriggered &&
                    (isAppleSelectKey(native.keyCode) || native.keyCode == android.view.KeyEvent.KEYCODE_MENU)
                ) {
                    longPressTriggered = false
                    return@onPreviewKeyEvent true
                }
                false
            },
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(
            containerColor = AppleTvColors.Surface2,
            focusedContainerColor = AppleTvColors.Surface2
        ),
        // RCTV: the white outline every tile has while focused (see TileFocus.kt).
        border = tileCardBorder(shape),
        scale = CardDefaults.scale(focusedScale = AppleTvFocusScale),
        glow = CardDefaults.glow(focusedGlow = AppleTvFocusGlow)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
        ) {
            // While the title art is being looked up, hold the plain artwork back a moment so the
            // card doesn't flash one picture and then another.
            if (!isPlaceholder && !imageUrl.isNullOrBlank() && (!artPending || waitedForArt)) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    onError = { if (useTitledArt) titledArtFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (!isPlaceholder && showTitleOverlay) {
                // Shade the lower part so the title reads on any artwork.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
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
                        // The flag's corner stays clear (International Spotlight).
                        .padding(start = 10.dp, end = if (flagCountry != null) FlagCornerReserve else 10.dp, bottom = 9.dp)
                ) {
                    if (logoModel != null && !logoFailed) {
                        AsyncImage(
                            model = logoModel,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.BottomStart,
                            onError = { logoFailed = true },
                            modifier = Modifier
                                .height(32.dp)
                                .widthIn(max = width * 0.6f)
                        )
                    } else {
                        Text(
                            // The name the title art gives it (a row may show its English or
                            // Spanish title), else its own.
                            text = shown.name,
                            color = AppleTvColors.Label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = AppleTvType.Caption1.copy(shadow = AppleTvTextShadow)
                        )
                    }
                }
            }
            // Its country's flag, bottom-right (International Spotlight).
            if (!isPlaceholder && flagCountry != null) {
                CountryFlag(
                    countryCode = flagCountry,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 8.dp)
                )
            }
            if (rankNumber != null) {
                Text(
                    text = rankNumber.toString(),
                    color = Color.White,
                    fontSize = 38.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Black,
                    style = TextStyle(
                        fontFamily = AppleTvType.Family,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.6f),
                            offset = Offset(0f, 2f),
                            blurRadius = 12f
                        )
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp)
                )
            }
            item.badge?.let { badge ->
                TitleBadge(
                    text = badge,
                    upcoming = item.badgeUpcoming,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 8.dp)
                )
            }
            // RCTV: watched (blue eye), in the Library (black check), in the IMDb watchlist (yellow check).
            TitleStatusBadges(
                item = item,
                watched = isWatched,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 8.dp, top = 8.dp)
            )
        }
    }
}

private fun isAppleSelectKey(keyCode: Int): Boolean =
    keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
