package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.ui.theme.NuvioMotion

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import com.nuvio.tv.domain.model.MetaCompany
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow
import coil3.compose.AsyncImage
import androidx.compose.ui.res.stringResource
import android.util.Log
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MDBListRatings
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.NextToWatch
import com.nuvio.tv.ui.components.ImdbRatingSourceLabel
import com.nuvio.tv.ui.components.MDBListRatingsRow
import com.nuvio.tv.ui.components.SynopsisDescription
import com.nuvio.tv.ui.theme.NuvioTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.FiberDvr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.painter.Painter
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.allowHardware
import com.nuvio.tv.ui.util.localizedGenreLabel
import com.nuvio.tv.ui.util.rememberLongPressKeyTracker
import java.util.Locale

private const val MAX_VISIBLE_HERO_GENRES = 6

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HeroContentSection(
    meta: Meta,
    nextEpisode: Video?,
    nextToWatch: NextToWatch?,
    onPlayClick: () -> Unit,
    isPlayEnabled: Boolean = true,
    onPlayLongPress: (() -> Unit)? = null,
    isInLibrary: Boolean,
    onToggleLibrary: () -> Unit,
    onLibraryLongPress: () -> Unit,
    isMovieWatched: Boolean,
    isMovieWatchedPending: Boolean,
    onToggleMovieWatched: () -> Unit,
    trailerAvailable: Boolean = false,
    onTrailerClick: () -> Unit = {},
    hideLogoDuringTrailer: Boolean = false,
    mdbListRatings: MDBListRatings? = null,
    hideMetaInfoImdb: Boolean = false,
    tmdbRating: Float? = null,
    showFullReleaseDate: Boolean = true,
    isTrailerPlaying: Boolean = false,
    playButtonFocusRequester: FocusRequester? = null,
    restorePlayFocusToken: Int = 0,
    onHeroActionFocused: () -> Unit = {},
    onPlayFocusRestored: () -> Unit = {},
    onShowFullDescription: () -> Unit = {},
    /** RCTV (owner, 18 Dec): a series' DVR button next to Add to Library (null: none). */
    seriesDvr: SeriesDvrState? = null
) {
    val context = LocalContext.current
    val isSeriesApi = remember(meta.apiType) {
        meta.apiType.equals("series", ignoreCase = true) || meta.apiType.equals("tv", ignoreCase = true)
    }
    val logoModel = remember(context, meta.logo) {
        meta.logo?.let { logo ->
            ImageRequest.Builder(context)
                .data(logo)
                .crossfade(true)
                .build()
        }
    }
    var logoLoadFailed by remember(meta.logo) { mutableStateOf(false) }
    val shouldShowLogo =
        !meta.logo.isNullOrBlank() &&
            !logoLoadFailed &&
            !(isTrailerPlaying && hideLogoDuringTrailer)
    val libraryAddPainter = rememberRawSvgPainter(
        context = context,
        rawRes = com.nuvio.tv.R.raw.library_add_plus
    )
    val trailerPainter = rememberRawSvgPainter(
        context = context,
        rawRes = com.nuvio.tv.R.raw.trailer_play_button
    )
    // The studio (or, for a series, the network) that made the title, shown small above its logo
    // like Disney+'s "Disney · Pixar".
    val brandCompanies = remember(meta.productionCompanies, meta.networks, isSeriesApi) {
        heroBrandCompanies(meta, isSeriesApi)
    }
    // Up from the buttons goes to the description above them (when it's long enough to open).
    val descriptionFocusRequester = remember { FocusRequester() }
    var isDescriptionTruncated by remember(meta.description) { mutableStateOf(false) }
    val buttonsUpTarget = if (isDescriptionTruncated && !meta.description.isNullOrBlank()) {
        descriptionFocusRequester
    } else {
        FocusRequester.Cancel
    }

    // Animate logo properties for trailer mode
    val logoHeight by animateDpAsState(
        targetValue = if (isTrailerPlaying) 60.dp else 96.dp,
        animationSpec = tween(600),
        label = "logoHeight"
    )
    val logoBottomPadding by animateDpAsState(
        targetValue = if (isTrailerPlaying) NuvioTheme.spacing.xl else NuvioTheme.spacing.md,
        animationSpec = tween(600),
        label = "logoPadding"
    )
    val logoMaxWidth by animateFloatAsState(
        targetValue = if (isTrailerPlaying) 0.25f else 0.36f,
        animationSpec = tween(600),
        label = "logoWidth"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(HERO_HEIGHT),
        verticalArrangement = Arrangement.Bottom
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = tween(600)
                )
                .padding(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.lg),
            verticalArrangement = Arrangement.Bottom
        ) {
            // RCTV redesign (owner's movie page): its two main actors above the title, in capitals
            // (hidden while the trailer plays). The studios' logos used to be here.
            val castLine = remember(meta.cast, meta.castMembers) {
                meta.cast.ifEmpty { meta.castMembers.map { it.name } }
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(HERO_CAST_NAMES)
                    .joinToString("  •  ") { it.uppercase(Locale.getDefault()) }
            }
            AnimatedVisibility(
                visible = !isTrailerPlaying && castLine.isNotBlank(),
                enter = fadeIn(tween(NuvioMotion.tokens.durations.overlay)),
                exit = fadeOut(tween(NuvioMotion.tokens.durations.overlay))
            ) {
                Text(
                    text = castLine,
                    fontFamily = RctvDesign.TitleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.5.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = NuvioTheme.spacing.sm)
                )
            }

            // Logo/Title — always visible during trailer, animates size
            if (shouldShowLogo) {
                AsyncImage(
                    model = logoModel,
                    contentDescription = meta.name,
                    onError = { logoLoadFailed = true },
                    modifier = Modifier
                        .height(logoHeight)
                        .fillMaxWidth(logoMaxWidth)
                        .padding(bottom = logoBottomPadding),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart
                )
            } else {
                // Text title hides entirely during trailer
                AnimatedVisibility(
                    visible = !isTrailerPlaying,
                    enter = fadeIn(tween(NuvioMotion.tokens.durations.overlay)),
                    exit = fadeOut(tween(NuvioMotion.tokens.durations.overlay))
                ) {
                    Text(
                        text = meta.name,
                        style = MaterialTheme.typography.displayMedium,
                        color = NuvioTheme.colors.TextPrimary,
                        modifier = Modifier.padding(bottom = NuvioTheme.spacing.sm)
                    )
                }
            }

            // Everything below the logo fades out during trailer
            AnimatedVisibility(
                visible = isTrailerPlaying && !hideLogoDuringTrailer,
                enter = fadeIn(tween(600)),
                exit = fadeOut(tween(300))
            ) {
                Text(
                    text = stringResource(R.string.hero_press_back_trailer),
                    style = MaterialTheme.typography.labelMedium,
                    color = NuvioTheme.colors.TextTertiary,
                    modifier = Modifier.padding(bottom = NuvioTheme.spacing.sm)
                )
            }

            // Everything below the logo fades out during trailer
            AnimatedVisibility(
                visible = !isTrailerPlaying,
                enter = fadeIn(tween(NuvioMotion.tokens.durations.overlay)),
                exit = fadeOut(tween(NuvioMotion.tokens.durations.overlay))
            ) {
                Column {
                    // RCTV redesign (owner's movie page): one line, PG-13 • 2024 • Action, Comedy,
                    // Romance • 2h 6m • IMDb 6.8 (no ratings row, no quality: Auto Stream picks the
                    // source only at Play).
                    HeroInfoLine(
                        meta = meta,
                        hideImdbRating = hideMetaInfoImdb,
                        tmdbRating = tmdbRating
                    )

                    meta.description?.takeIf { it.isNotBlank() }?.let { description ->
                        Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
                        SynopsisDescription(
                            description = description,
                            onShowFullDescription = onShowFullDescription,
                            maxLines = HERO_DESCRIPTION_MAX_LINES,
                            focusRequester = descriptionFocusRequester,
                            upFocusRequester = FocusRequester.Cancel,
                            downFocusRequester = playButtonFocusRequester,
                            onFocused = onHeroActionFocused,
                            onTruncationChanged = { isDescriptionTruncated = it },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontFamily = RctvDesign.BodyFont,
                                fontWeight = FontWeight.Normal,
                                fontSize = 14.5.sp,
                                lineHeight = 21.sp
                            ),
                            textColor = RctvDesign.TextSoft,
                            modifier = Modifier.fillMaxWidth(0.45f)
                        )
                    }

                    Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))

                    // RCTV redesign (owner's movie page): Play and Trailer, then Library (and the
                    // eye when it was watched; a series' DVR), in his button style.
                    val libraryFocusRequester = remember { FocusRequester() }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayButton(
                            text = if (isPlayEnabled) nextToWatch?.displayText else stringResource(R.string.playback_unavailable),
                            enabled = isPlayEnabled,
                            onClick = onPlayClick,
                            onLongPress = onPlayLongPress,
                            focusRequester = playButtonFocusRequester,
                            upFocusRequester = buttonsUpTarget,
                            restoreFocusToken = restorePlayFocusToken,
                            onFocusRestored = {
                                onHeroActionFocused()
                                onPlayFocusRestored()
                            }
                        )
                        if (trailerAvailable) {
                            HeroPillButton(
                                text = stringResource(R.string.rctv_hero_trailer),
                                icon = Icons.Default.PlayArrow,
                                onClick = onTrailerClick,
                                upFocusRequester = buttonsUpTarget,
                                onFocused = onHeroActionFocused
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // RCTV redesign (owner): "+ Library"; "✓ Library" in the app's Library; in the
                        // IMDb list (in the Library too or not) a yellow check and "IMDb", and choosing
                        // it takes it off the IMDb list (then "+ Library" or "✓ Library" again).
                        val inImdbList = com.nuvio.tv.ui.components.LocalTitleStatus.current.inImdbList(meta.apiType, meta.id, meta.imdbId)
                        val imdbContext = LocalContext.current
                        val imdbScope = rememberCoroutineScope()
                        var removingFromImdb by remember { mutableStateOf(false) }
                        HeroPillButton(
                            text = stringResource(if (inImdbList) R.string.rctv_hero_imdb else R.string.rctv_hero_library),
                            icon = if (isInLibrary || inImdbList) Icons.Default.Check else Icons.Default.Add,
                            iconTint = if (inImdbList) ImdbYellow else null,
                            onClick = {
                                if (!inImdbList) {
                                    onToggleLibrary()
                                } else if (!removingFromImdb) {
                                    removingFromImdb = true
                                    imdbScope.launch {
                                        val result = try {
                                            dagger.hilt.android.EntryPointAccessors
                                                .fromApplication(imdbContext.applicationContext, com.nuvio.tv.data.imdb.ImdbSyncEntryPoint::class.java)
                                                .imdbSync()
                                                .removeFromWatchlist(listOf(meta.imdbId, meta.id), meta.apiType)
                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            com.nuvio.tv.data.imdb.ImdbSyncService.RemoveResult.FAILED
                                        }
                                        removingFromImdb = false
                                        val message = when (result) {
                                            com.nuvio.tv.data.imdb.ImdbSyncService.RemoveResult.REMOVED -> null
                                            com.nuvio.tv.data.imdb.ImdbSyncService.RemoveResult.SIGNED_OUT -> R.string.rctv_hero_imdb_sign_in
                                            com.nuvio.tv.data.imdb.ImdbSyncService.RemoveResult.FAILED -> R.string.rctv_hero_imdb_failed
                                        }
                                        if (message != null) {
                                            com.nuvio.tv.core.diagnostics.RctvToast.makeText(
                                                imdbContext, message, android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                            },
                            onLongPress = onLibraryLongPress,
                            focusRequester = libraryFocusRequester,
                            onFocused = onHeroActionFocused
                        )

                        // RCTV redesign (owner: "el ojito de visto, si se vio. Si no, nada"): only a
                        // watched movie shows it; choosing it marks it unwatched and it goes away.
                        if (meta.apiType == "movie" && isMovieWatched) {
                            HeroPillButton(
                                text = stringResource(R.string.rctv_hero_watched),
                                icon = Icons.Default.Visibility,
                                onClick = {
                                    onToggleMovieWatched()
                                    runCatching { libraryFocusRequester.requestFocus() }
                                },
                                enabled = !isMovieWatchedPending,
                                onFocused = onHeroActionFocused
                            )
                        }

                        // RCTV (owner, 18 Dec: "un botón al lado de Add to Library que ponga DVR"): on
                        // (red), the series' new episodes are recorded. RCTV redesign (owner's series
                        // page): "Record Series", and red "Recording Series" while it records.
                        if (seriesDvr != null) {
                            HeroPillButton(
                                text = stringResource(
                                    if (seriesDvr.isOn) R.string.rctv_hero_recording_series else R.string.rctv_hero_record_series
                                ),
                                icon = Icons.Default.RadioButtonChecked,
                                onClick = seriesDvr.toggle,
                                selectedContainerColor = if (seriesDvr.isOn) Color(0xFFE50914) else null,
                                selectedContentColor = Color.White,
                                onFocused = onHeroActionFocused
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The hero's height: the tabs (Suggested, Extras, Details) peek in below it, as on Disney+. */
internal val HERO_HEIGHT = 480.dp

/** How many lines of the description the hero shows (the rest opens on click). */
private const val HERO_DESCRIPTION_MAX_LINES = 4

/** IMDb's yellow, for its check on the movie page. */
private val ImdbYellow = Color(0xFFF5C518)

/** RCTV redesign: how many actors above the title. */
private const val HERO_CAST_NAMES = 2
private const val HERO_INFO_GENRES = 3

/** RCTV redesign (owner's movie page): PG-13 • 2024 • Action, Comedy, Romance • 2h 6m • IMDb 6.8. */
@Composable
private fun HeroInfoLine(meta: Meta, hideImdbRating: Boolean, tmdbRating: Float?) {
    val context = LocalContext.current
    val text = remember(meta.ageRating, meta.releaseInfo, meta.genres, meta.runtime, meta.imdbRating, hideImdbRating, tmdbRating) {
        val imdb = meta.imdbRating?.takeIf { !hideImdbRating && it > 0f }
        listOfNotNull(
            meta.ageRating?.trim()?.takeIf { it.isNotBlank() },
            formatYearRange(meta.releaseInfo),
            meta.genres.take(HERO_INFO_GENRES).joinToString(", ") { localizedGenreLabel(context, it) }.takeIf { it.isNotBlank() },
            meta.runtime?.let { formatRuntime(it) },
            imdb?.let { "IMDb " + String.format(Locale.US, "%.1f", it) }
                ?: tmdbRating?.takeIf { it > 0f }?.let { "TMDB " + String.format(Locale.US, "%.1f", it) }
        ).joinToString("  •  ")
    }
    if (text.isBlank()) return
    Text(
        text = text,
        fontFamily = RctvDesign.BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        color = RctvDesign.TextSoft,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * RCTV redesign (owner's button style): a pill of midnight glass with a thin border, royal blue with
 * a glow when the remote is on it; [selectedContainerColor] for a state (IMDb's yellow, DVR's red).
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun HeroPillButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    enabled: Boolean = true,
    selectedContainerColor: Color? = null,
    selectedContentColor: Color = Color.White,
    /** The icon's own color (IMDb's yellow check); else the text's. */
    iconTint: Color? = null,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester = FocusRequester.Default,
    onFocused: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    val longPressKeyTracker = rememberLongPressKeyTracker()
    val shape = RoundedCornerShape(8.dp)
    val container = selectedContainerColor ?: RctvDesign.Midnight.copy(alpha = 0.72f)
    val content = if (selectedContainerColor != null) selectedContentColor else Color.White
    Surface(
        onClick = {
            if (longPressTriggered) longPressTriggered = false else onClick()
        },
        enabled = enabled,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = selectedContainerColor ?: RctvDesign.Royal,
            pressedContainerColor = selectedContainerColor ?: RctvDesign.Royal,
            contentColor = content,
            focusedContentColor = content,
            pressedContentColor = content
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = Modifier
            .height(36.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (onLongPress != null && native.action == AndroidKeyEvent.ACTION_DOWN &&
                    native.keyCode == AndroidKeyEvent.KEYCODE_MENU
                ) {
                    longPressTriggered = true
                    onLongPress()
                    return@onPreviewKeyEvent true
                }
                if (onLongPress != null &&
                    longPressKeyTracker.handle(native, ::isSelectKey) {
                        longPressTriggered = true
                        onLongPress()
                    }
                ) {
                    if (native.action == AndroidKeyEvent.ACTION_UP) longPressTriggered = false
                    return@onPreviewKeyEvent true
                }
                if (native.action == AndroidKeyEvent.ACTION_UP && longPressTriggered && isSelectOrMenuKey(native.keyCode)) {
                    longPressTriggered = false
                    return@onPreviewKeyEvent true
                }
                false
            }
            .focusProperties { up = upFocusRequester }
            .rctvGlow(focused, 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxHeight().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (iconTint != null) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(17.dp))
            } else {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(17.dp))
            }
            Text(
                text = text,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1
            )
        }
    }
}

/** At most this many studio logos above the title (Disney · Pixar). */
private const val MAX_HERO_BRAND_LOGOS = 2

/**
 * Who made the title, for the small logos above its own: a series' network (HBO, Netflix...) when
 * TMDB has one, else the production companies, those with a logo first. Up to two.
 */
private fun heroBrandCompanies(meta: Meta, isSeries: Boolean): List<MetaCompany> {
    val primary = if (isSeries && meta.networks.isNotEmpty()) meta.networks else meta.productionCompanies
    val withLogo = primary.filter { !it.logo.isNullOrBlank() }
    return if (withLogo.isNotEmpty()) withLogo.take(MAX_HERO_BRAND_LOGOS) else primary.take(1)
}

/**
 * The studios' logos side by side, in white like Disney+'s "Disney · Pixar" (TMDB's logos are
 * single-color marks on a transparent background, so they're tinted white to show on the backdrop).
 * A studio without a logo shows its name in small capitals.
 */
@Composable
private fun HeroBrandLogos(
    companies: List<MetaCompany>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        companies.forEachIndexed { index, company ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(NuvioTheme.spacing.hairline)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.45f))
                )
            }
            var logoFailed by remember(company.logo) { mutableStateOf(false) }
            // RCTV (owner: some titles showed white boxes above their name): a logo TMDB keeps on a
            // solid background (no see-through around the mark) turns into a white box once tinted:
            // it's checked before it shows, and such a studio shows its name instead.
            var logoChecked by remember(company.logo) { mutableStateOf(false) }
            val logoModel = remember(context, company.logo) {
                company.logo?.takeIf { it.isNotBlank() }?.let { logo ->
                    ImageRequest.Builder(context)
                        .data(logo)
                        .crossfade(true)
                        // Its pixels are read (a hardware picture's can't be): a small logo.
                        .allowHardware(false)
                        .build()
                }
            }
            if (logoModel != null && !logoFailed) {
                AsyncImage(
                    model = logoModel,
                    contentDescription = company.name,
                    onError = { logoFailed = true },
                    onSuccess = { state ->
                        val bitmap = (state.result.image as? coil3.BitmapImage)?.bitmap
                        if (bitmap != null && isSolidBox(bitmap)) logoFailed = true else logoChecked = true
                    },
                    colorFilter = ColorFilter.tint(Color.White),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(HERO_BRAND_LOGO_HEIGHT)
                        .widthIn(max = HERO_BRAND_LOGO_MAX_WIDTH)
                        .graphicsLayer { alpha = if (logoChecked) 1f else 0f }
                )
            } else {
                Text(
                    text = company.name.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp)
                )
            }
        }
    }
}

/**
 * RCTV: a logo with no see-through around its mark (a solid background): tinted white it would be a
 * white box. Read on a grid of points: nearly all of them solid, or the picture has no
 * transparency at all.
 */
private fun isSolidBox(bitmap: android.graphics.Bitmap): Boolean = runCatching {
    if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE) return@runCatching false
    if (!bitmap.hasAlpha()) return@runCatching true
    val width = bitmap.width
    val height = bitmap.height
    if (width < 2 || height < 2) return@runCatching false
    var solid = 0
    var total = 0
    for (row in 0..SOLID_GRID_ROWS) {
        for (column in 0..SOLID_GRID_COLUMNS) {
            val x = (width - 1) * column / SOLID_GRID_COLUMNS
            val y = (height - 1) * row / SOLID_GRID_ROWS
            total++
            if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) >= SOLID_ALPHA) solid++
        }
    }
    solid >= total * SOLID_SHARE
}.getOrDefault(false)

private const val SOLID_GRID_ROWS = 8
private const val SOLID_GRID_COLUMNS = 16
private const val SOLID_ALPHA = 200
private const val SOLID_SHARE = 0.9

// Kept small so it sits above the title's logo without competing with it.
private val HERO_BRAND_LOGO_HEIGHT = 20.dp
private val HERO_BRAND_LOGO_MAX_WIDTH = 110.dp

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun PlayButton(
    text: String?,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester = FocusRequester.Cancel,
    restoreFocusToken: Int = 0,
    onFocusRestored: () -> Unit = {}
) {
    var longPressTriggered by remember { mutableStateOf(false) }
    val longPressKeyTracker = rememberLongPressKeyTracker()
    var playFocused by remember { mutableStateOf(false) }

    LaunchedEffect(restoreFocusToken) {
        if (restoreFocusToken > 0 && focusRequester != null) {
            focusRequester.requestFocusAfterFrames()
        }
    }
    val context = LocalContext.current
    val playPainter = rememberRawSvgPainter(
        context = context,
        rawRes = com.nuvio.tv.R.raw.ic_player_play
    )

    Button(
        enabled = enabled,
        onClick = {
            if (longPressTriggered) {
                longPressTriggered = false
            } else {
                onClick()
            }
        },
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                playFocused = it.isFocused
                if (it.isFocused) {
                    onFocusRestored()
                }
            }
            .rctvGlow(playFocused, 8.dp)
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (enabled && onLongPress != null && native.action == AndroidKeyEvent.ACTION_DOWN) {
                    if (native.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
                        longPressTriggered = true
                        onLongPress()
                        return@onPreviewKeyEvent true
                    }
                }
                if (enabled && onLongPress != null &&
                    longPressKeyTracker.handle(native, ::isSelectKey) {
                        longPressTriggered = true
                        onLongPress()
                    }
                ) {
                    if (native.action == AndroidKeyEvent.ACTION_UP) {
                        longPressTriggered = false
                    }
                    return@onPreviewKeyEvent true
                }

                if (native.action == AndroidKeyEvent.ACTION_UP && longPressTriggered) {
                    if (isSelectOrMenuKey(native.keyCode)) {
                        longPressTriggered = false
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .focusProperties { up = upFocusRequester },
        // RCTV redesign (owner's button style): royal blue, brighter with a glow on focus.
        colors = ButtonDefaults.colors(
            containerColor = RctvDesign.RoyalDeep,
            focusedContainerColor = RctvDesign.Royal,
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        shape = ButtonDefaults.shape(
            shape = RoundedCornerShape(8.dp)
        ),
        border = ButtonDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.Royal), shape = RoundedCornerShape(8.dp)),
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, RctvDesign.RoyalLight),
                shape = RoundedCornerShape(8.dp)
            )
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
            modifier = Modifier.animateContentSize(
                animationSpec = tween(
                    durationMillis = NuvioMotion.tokens.durations.fast,
                    easing = NuvioMotion.tokens.easings.standard
                )
            )
        ) {
            Icon(
                painter = playPainter,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            AnimatedVisibility(
                visible = text != null,
                enter = fadeIn(animationSpec = tween(NuvioMotion.tokens.durations.fast)),
                exit = fadeOut(animationSpec = tween(NuvioMotion.tokens.durations.quick))
            ) {
                Text(
                    text = text ?: "",
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun ActionIconButtonPainter(
    painter: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    upFocusRequester: FocusRequester = FocusRequester.Cancel,
    onFocused: () -> Unit = {},
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(NuvioTheme.spacing.xxxl)
            .onFocusChanged { state ->
                if (state.isFocused) onFocused()
            }
            .focusProperties { up = upFocusRequester },
        colors = IconButtonDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.Secondary,
            contentColor = NuvioTheme.colors.TextPrimary,
            focusedContentColor = NuvioTheme.colors.OnSecondary
        ),
        border = IconButtonDefaults.border(
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = CircleShape
            )
        ),
        shape = IconButtonDefaults.shape(
            shape = CircleShape
        )
    ) {
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun ActionIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    painter: Painter? = null,
    contentDescription: String,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    selectedContainerColor: Color = Color(0xFF7CFF9B),
    selectedContentColor: Color = Color.Black,
    upFocusRequester: FocusRequester = FocusRequester.Cancel,
    onFocused: () -> Unit = {}
) {
    var longPressTriggered by remember { mutableStateOf(false) }
    val longPressKeyTracker = rememberLongPressKeyTracker()

    IconButton(
        onClick = {
            if (longPressTriggered) {
                longPressTriggered = false
            } else {
                onClick()
            }
        },
        enabled = enabled,
        modifier = Modifier
            .size(NuvioTheme.spacing.xxxl)
            .onFocusChanged { state ->
                if (state.isFocused) onFocused()
            }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (onLongPress != null && native.action == AndroidKeyEvent.ACTION_DOWN) {
                    if (native.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
                        longPressTriggered = true
                        onLongPress()
                        return@onPreviewKeyEvent true
                    }
                }
                if (onLongPress != null &&
                    longPressKeyTracker.handle(native, ::isSelectKey) {
                        longPressTriggered = true
                        onLongPress()
                    }
                ) {
                    if (native.action == AndroidKeyEvent.ACTION_UP) {
                        longPressTriggered = false
                    }
                    return@onPreviewKeyEvent true
                }

                if (native.action == AndroidKeyEvent.ACTION_UP && longPressTriggered) {
                    if (isSelectOrMenuKey(native.keyCode)) {
                        longPressTriggered = false
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .focusProperties { up = upFocusRequester },
        colors = IconButtonDefaults.colors(
            containerColor = if (selected) selectedContainerColor else NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.Secondary,
            contentColor = if (selected) selectedContentColor else NuvioTheme.colors.TextPrimary,
            focusedContentColor = NuvioTheme.colors.OnSecondary
        ),
        border = IconButtonDefaults.border(
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = CircleShape
            )
        ),
        shape = IconButtonDefaults.shape(
            shape = CircleShape
        )
    ) {
        when {
            painter != null -> Icon(
                painter = painter,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp)
            )
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(NuvioTheme.spacing.xl)
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MetaInfoRow(
    meta: Meta,
    hideImdbRating: Boolean,
    showFullReleaseDate: Boolean = true,
    tmdbRating: Float? = null
) {
    val context = LocalContext.current
    val genresText = remember(meta.genres) {
        meta.genres
            .take(MAX_VISIBLE_HERO_GENRES)
            .joinToString(" • ") { localizedGenreLabel(context, it) }
    }
    val runtimeText = remember(meta.runtime) { meta.runtime?.let { formatRuntime(it) } }
    val yearText = remember(meta.releaseInfo, meta.released, meta.type, showFullReleaseDate) {
        if (showFullReleaseDate && meta.type == ContentType.MOVIE) {
            meta.released
                ?.let { runCatching { java.time.OffsetDateTime.parse(it).toLocalDate() }.getOrNull() }
                ?.let { val locale = java.util.Locale.getDefault(); java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMMy"), locale).format(java.util.Date(it.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())) }
                ?: formatYearRange(meta.releaseInfo)
        } else {
            formatYearRange(meta.releaseInfo)
        }
    }
    val imdbRating = if (hideImdbRating) null else meta.imdbRating
    val reserveImdbRatingHeight = meta.imdbRating != null
    val shouldShowImdbRating = imdbRating != null
    val shouldShowTmdbRating = tmdbRating != null
    val tmdbModel = remember(context) {
        ImageRequest.Builder(context)
            .data(com.nuvio.tv.R.raw.mdblist_tmdb)
            .build()
    }
    val ageRatingBadge = remember(meta.ageRating) {
        meta.ageRating?.trim()?.takeIf { it.isNotBlank() }
    }
    val isSeries = meta.type == ContentType.SERIES || meta.type == ContentType.TV
    val strStatusEnded = stringResource(if (isSeries) R.string.series_status_ended else R.string.movie_status_ended)
    val strStatusContinuing = stringResource(if (isSeries) R.string.series_status_continuing else R.string.movie_status_continuing)
    val strStatusCurrent = stringResource(if (isSeries) R.string.series_status_current else R.string.movie_status_current)
    val strStatusCancelled = stringResource(if (isSeries) R.string.series_status_cancelled else R.string.movie_status_cancelled)
    val strStatusReleased = stringResource(if (isSeries) R.string.series_status_released else R.string.movie_status_released)
    val strStatusPlanned = stringResource(if (isSeries) R.string.series_status_planned else R.string.movie_status_planned)
    val strStatusRumored = stringResource(if (isSeries) R.string.series_status_rumored else R.string.movie_status_rumored)
    val strStatusInProduction = stringResource(if (isSeries) R.string.series_status_in_production else R.string.movie_status_in_production)
    val strStatusPostProduction = stringResource(if (isSeries) R.string.series_status_post_production else R.string.movie_status_post_production)
    val statusBadge = remember(meta.status, isSeries) {
        when (meta.status?.trim()?.lowercase()) {
            "ended" -> strStatusEnded.uppercase()
            "continuing", "returning series" -> strStatusContinuing.uppercase()
            "current" -> strStatusCurrent.uppercase()
            "cancelled", "canceled" -> strStatusCancelled.uppercase()
            "released" -> strStatusReleased.uppercase()
            "planned" -> strStatusPlanned.uppercase()
            "rumored" -> strStatusRumored.uppercase()
            "in production" -> strStatusInProduction.uppercase()
            "post production" -> strStatusPostProduction.uppercase()
            else -> meta.status?.trim()?.takeIf { it.isNotBlank() }?.uppercase()
        }
    }
    Log.d("HeroBadge", "name=${meta.name} ageRating=${meta.ageRating} status=${meta.status} ageRatingBadge=$ageRatingBadge statusBadge=$statusBadge")
    val secondaryItems = remember(runtimeText, meta.country, meta.language) {
        buildList<String> {
            runtimeText?.takeIf { it.isNotBlank() }?.let { add(it) }
            meta.country?.trim()?.takeIf { it.isNotBlank() }?.let { add(normalizeCountryLabel(it)) }
            meta.language?.trim()?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
        }
    }

    // A movie's "Released" says nothing; other statuses (In Production, Ended...) still show.
    val visibleStatusBadge = statusBadge?.takeIf { !meta.status.equals("released", ignoreCase = true) }
    val hasPrimaryRow = ageRatingBadge != null || visibleStatusBadge != null || secondaryItems.isNotEmpty()
    val hasSecondaryRow = meta.genres.isNotEmpty() || yearText != null || shouldShowImdbRating || shouldShowTmdbRating

    Column(verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
        // First row, as on Disney+: rating (PG-13, R...) • runtime • country • language
        if (hasPrimaryRow) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (ageRatingBadge != null && visibleStatusBadge != null) {
                    CombinedMetaBadge(
                        leftText = ageRatingBadge,
                        leftColor = NuvioTheme.colors.TextPrimary,
                        rightText = visibleStatusBadge,
                        rightColor = NuvioTheme.colors.TextPrimary
                    )
                } else {
                    ageRatingBadge?.let { badge ->
                        HeroMetaBadge(text = badge, contentColor = NuvioTheme.colors.TextPrimary)
                    }
                    visibleStatusBadge?.let { badge ->
                        HeroMetaBadge(
                            text = badge,
                            contentColor = NuvioTheme.colors.TextPrimary
                        )
                    }
                }
                if ((ageRatingBadge != null || visibleStatusBadge != null) && secondaryItems.isNotEmpty()) {
                    MetaInfoDivider()
                }
                secondaryItems.forEachIndexed { index, value ->
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelLarge,
                        color = NuvioTheme.colors.TextPrimary
                    )
                    if (index < secondaryItems.lastIndex) {
                        MetaInfoDivider()
                    }
                }
            }
        }

        // Second row, smaller: genres • release date • ratings (IMDb, TMDB)
        if (hasSecondaryRow) {
            Row(
                modifier = if (reserveImdbRatingHeight) Modifier.height(26.dp) else Modifier,
                horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (meta.genres.isNotEmpty()) {
                    Text(
                        text = genresText,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelMedium,
                        color = NuvioTheme.extendedColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (yearText != null || shouldShowImdbRating || shouldShowTmdbRating) {
                        MetaInfoDivider()
                    }
                }

                yearText?.let { year ->
                    Text(
                        text = year,
                        style = MaterialTheme.typography.labelMedium,
                        color = NuvioTheme.extendedColors.textSecondary
                    )
                    if (shouldShowImdbRating || shouldShowTmdbRating) {
                        MetaInfoDivider()
                    }
                }

                imdbRating?.let { rating ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
                    ) {
                        ImdbRatingSourceLabel(
                            logoModifier = Modifier.size(26.dp),
                            textStyle = MaterialTheme.typography.labelMedium,
                            textColor = NuvioTheme.extendedColors.textSecondary
                        )
                        val ratingText = remember(rating) { String.format("%.1f", rating) }
                        Text(
                            text = ratingText,
                            style = MaterialTheme.typography.labelMedium,
                            color = NuvioTheme.extendedColors.textSecondary
                        )
                    }
                    if (shouldShowTmdbRating) {
                        MetaInfoDivider()
                    }
                }

                tmdbRating?.let { rating ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
                    ) {
                        AsyncImage(
                            model = tmdbModel,
                            contentDescription = null,
                            modifier = Modifier.size(NuvioTheme.spacing.lg),
                            contentScale = ContentScale.Fit
                        )
                        val ratingText = remember(rating) { (rating * 10).toInt().toString() }
                        Text(
                            text = ratingText,
                            style = MaterialTheme.typography.labelMedium,
                            color = NuvioTheme.extendedColors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetaBadge(
    text: String,
    contentColor: Color = NuvioTheme.colors.TextSecondary
) {
    Box(
        modifier = Modifier
            .border(
                border = BorderStroke(NuvioTheme.spacing.hairline, contentColor.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = NuvioTheme.spacing.sm, vertical = NuvioTheme.spacing.xs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun CombinedMetaBadge(
    leftText: String,
    leftColor: Color = NuvioTheme.colors.TextSecondary,
    rightText: String,
    rightColor: Color = NuvioTheme.colors.TextPrimary
) {
    val dividerColor = leftColor.copy(alpha = 0.55f)
    Row(
        modifier = Modifier
            .border(
                border = BorderStroke(NuvioTheme.spacing.hairline, dividerColor),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = NuvioTheme.spacing.sm, vertical = NuvioTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        Text(
            text = leftText,
            style = MaterialTheme.typography.labelMedium,
            color = leftColor,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(NuvioTheme.spacing.hairline)
                .height(NuvioTheme.spacing.md)
                .background(dividerColor)
        )
        Text(
            text = rightText,
            style = MaterialTheme.typography.labelMedium,
            color = rightColor,
            maxLines = 1
        )
    }
}

private fun normalizeCountryLabel(raw: String): String {
    val displayLocale = Locale.getDefault()
    return raw
        .split(",")
        .joinToString(", ") { part ->
            val code = part.trim()
            if (code.length == 2 && code.all { it in 'A'..'Z' || it in 'a'..'z' }) {
                Locale("", code).getDisplayCountry(displayLocale).takeIf { it.isNotBlank() } ?: code
            } else {
                code
            }
        }
}

private fun isSelectKey(keyCode: Int): Boolean {
    return keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
}

private fun isSelectOrMenuKey(keyCode: Int): Boolean {
    return isSelectKey(keyCode) || keyCode == AndroidKeyEvent.KEYCODE_MENU
}


private fun formatYearRange(releaseInfo: String?): String? {
    if (releaseInfo.isNullOrBlank()) return null
    return releaseInfo.trim()
}

/**
 * Null when the runtime is zero or unparseable-as-positive.
 *
 * TMDB answers with runtime 0, not null, for a title whose length it does not know yet, so
 * every branch below could reach the end with a total of zero and render a literal "0m" in the
 * metadata row. The caller already drops a null.
 */
private fun formatRuntime(runtime: String): String? {
    val trimmed = runtime.trim()
    // Already in "Xh Ym" or "Xh" format
    if (trimmed.contains('h') || trimmed.contains('m')) {
        val hours = RUNTIME_HOURS.find(trimmed)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = RUNTIME_MINUTES.find(trimmed)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val total = hours * 60 + mins
        if (total > 0) return if (total >= 60) {
            val h = total / 60; val m = total % 60
            if (m > 0) "${h}h ${m}m" else "${h}h"
        } else "${total}m"
    }
    // "H:MM" or "HH:MM" format
    if (trimmed.contains(':')) {
        val parts = trimmed.split(':')
        val hours = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val mins = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val total = hours * 60 + mins
        if (total > 0) return if (total >= 60) {
            val m = total % 60
            if (m > 0) "${hours}h ${m}m" else "${hours}h"
        } else "${total}m"
    }
    // Plain number (minutes)
    val minutes = trimmed.filter { it.isDigit() }.toIntOrNull() ?: return runtime
    if (minutes <= 0) return null
    return if (minutes >= 60) {
        val hours = minutes / 60
        val mins = minutes % 60
        if (mins > 0) "${hours}h ${mins}m" else "${hours}h"
    } else {
        "${minutes}m"
    }
}

@Composable
private fun rememberRawSvgPainter(
    context: android.content.Context,
    @androidx.annotation.RawRes rawRes: Int
): Painter {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val sizePx = with(density) { NuvioTheme.spacing.xl.roundToPx() }
    val model = remember(rawRes, context, sizePx) {
        ImageRequest.Builder(context)
            .data(rawRes)
            .size(sizePx)
            .build()
    }
    return coil3.compose.rememberAsyncImagePainter(model = model)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MetaInfoDivider() {
    Text(
        text = "•",
        style = MaterialTheme.typography.labelLarge,
        color = NuvioTheme.extendedColors.textTertiary
    )
}

/** RCTV (Phase 2): runtime parts, compiled once (they were compiled on every composition). */
private val RUNTIME_HOURS = com.nuvio.tv.core.util.PooledRegex("(\\d+)\\s*h")
private val RUNTIME_MINUTES = com.nuvio.tv.core.util.PooledRegex("(\\d+)\\s*m")
