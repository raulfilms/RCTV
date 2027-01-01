package com.nuvio.tv.ui.screens.livetv

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarViewDay
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.nuvio.tv.ui.components.tileFocusBorder

@Composable
fun LiveTvScreen(
    viewModel: LiveTvViewModel = hiltViewModel(),
    onPlayChannel: (LiveTvChannel) -> Unit,
    onManageSources: () -> Unit = {},
    /** Opens a channel's profile page (from its logo in the guide). */
    onOpenChannelProfile: (LiveTvChannel) -> Unit = {},
    /** Opens a movie's or series' page (from a later show's details: "View movie", "Browse episodes"). */
    /** A program's page; RCTV: on the episode airing ([season] and [episode]) when it could be told. */
    onOpenTitle: (itemId: String, itemType: String, season: Int?, episode: Int?) -> Unit = { _, _, _, _ -> },
    /**
     * RCTV: a program's movie or episode from its sources: "Watch From Beginning" (on now,
     * [fromBeginning]) or "Watch VOD" (later).
     */
    onWatchVod: (target: com.nuvio.tv.data.livetv.LiveVodTarget, fromBeginning: Boolean) -> Unit = { _, _ -> },
    /** RCTV Cloud DVR: opens a route (a recording in the player: "Start from beginning"). */
    onOpenRoute: (String) -> Unit = {},
    showBuiltInHeader: Boolean = true
) {
    val uiState by viewModel.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    // RCTV: what's on now being chosen (its "Watch From Beginning" is looked up): one at a time.
    var liveChoiceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // RCTV (owner): back from the player, its channel goes on playing behind the Guide, its last
    // picture there from the first moment (taken at once, not a frame later).
    val leftBehind = remember { viewModel.takeBackground() }
    var backgroundChannel by remember { mutableStateOf(leftBehind?.channel) }
    val backgroundStill = remember { leftBehind?.frame?.asImageBitmap() }

    // Stalker channels carry a short-lived "cmd" token as streamUrl instead of a real URL, so it
    // must be resolved to a playable one right before navigating to the player. A no-op for
    // M3U/Xtream channels (see LiveTvViewModel.resolvePlaybackUrl).
    val resolvingPlayChannel: (LiveTvChannel) -> Unit = { channel ->
        // The channel behind lets its stream go first (IPTV providers often allow one at a time).
        backgroundChannel = null
        coroutineScope.launch {
            val resolvedUrl = viewModel.resolvePlaybackUrl(channel)
            onPlayChannel(channel.copy(streamUrl = resolvedUrl))
        }
    }
    // Sample guide channels have no stream: they open the player's screen with no video (black),
    // to see and design how live TV playback looks.
    val openPlayerPreview: (LiveTvChannel) -> Unit = { channel ->
        onPlayChannel(channel.copy(streamUrl = com.nuvio.tv.ui.screens.player.PlayerDesignPreview.URL))
    }
    val onChannelChosen: (LiveTvChannel) -> Unit = { channel ->
        if (uiState.isPreviewGuide) {
            viewModel.guideReturnFocus = GuideReturnFocus(channel.id, onLogo = false)
            openPlayerPreview(channel)
        } else {
            resolvingPlayChannel(channel)
        }
    }

    // The timeline guide takes the whole page; everything else keeps the padded layout.
    val showTimeline = !uiState.isLoading &&
        uiState.showGuide &&
        (uiState.connection != null || uiState.isPreviewGuide) &&
        uiState.previewError == null &&
        !(uiState.error != null && uiState.channels.isEmpty())

    val playingBehind = backgroundChannel?.takeIf { showTimeline }
    // RCTV (owner, as YouTube TV): a channel left playing with Back goes on behind the Guide (the
    // same player: nothing reconnects).
    val sessionNow by com.nuvio.tv.core.playback.PlaybackSession.nowPlaying.collectAsState()
    val sessionPlayer = remember(sessionNow) {
        if (sessionNow?.isLive == true) com.nuvio.tv.core.playback.PlaybackSession.minimizedPlayer() else null
    }
    val sessionBehind = sessionPlayer?.takeIf { showTimeline && playingBehind == null }

    Box(modifier = Modifier.fillMaxSize()) {
        sessionBehind?.let { player -> LiveTvSessionVideo(player = player) }
        playingBehind?.let { channel ->
            LiveTvBackgroundVideo(
                channel = channel,
                resolveUrl = viewModel::resolvePlaybackUrl,
                onFailed = { backgroundChannel = null },
                still = backgroundStill
            )
            // It counts as this TV watching live TV (the account's 2 at once).
            com.nuvio.tv.ui.components.RctvPlaybackGuard(
                kind = "iptv",
                title = channel.name,
                onStop = { backgroundChannel = null }
            )
        }
        if (showTimeline) {
            LiveTvTimelineGuide(
                translucent = playingBehind != null || sessionBehind != null,
                uiState = uiState,
                // Below the floating "‹ Guide" pill when it's shown.
                topInset = if (showBuiltInHeader) NuvioTheme.spacing.lg else 56.dp,
                onSetBrowse = viewModel::setGuideBrowse,
                onSetCountry = viewModel::setGuideCountry,
                onSet24x7Type = viewModel::setGuide24x7Type,
                onToggleCustom = viewModel::toggleCustomChannel,
                // The focused program's artwork from TMDB (backdrop and logo), like every row.
                cachedProgramArt = viewModel::cachedProgramArt,
                programArt = viewModel::programArt,
                onShowChannels = { viewModel.setShowGuide(false) },
                // RCTV (owner's rule): adding IPTV (an M3U, Xtream Codes or Stalker) is always at hand
                // from the guide: the form on the sample guide, the sources list once one is added.
                onAddIptv = if (uiState.isPreviewGuide) viewModel::showSetupForm else onManageSources,
                onProgramClick = { channel, program ->
                    val airingNow = program == null || program.isAiringAt(System.currentTimeMillis())
                    when {
                        // What's on now plays right away; later shows open their details.
                        // RCTV: what's on now that can be watched from the beginning (its movie or
                        // episode on TMDB, and in its sources) opens its details instead, with
                        // "Watch Live" and "Watch From Beginning".
                        !uiState.isPreviewGuide && airingNow -> {
                            viewModel.guideReturnFocus = GuideReturnFocus(channel.id, onLogo = false)
                            if (program == null) {
                                resolvingPlayChannel(channel)
                            } else if (viewModel.isBeingRecorded(channel, program)) {
                                // RCTV Cloud DVR (owner): being recorded (a game, the news, any
                                // show): "Watch Live" or "Start from beginning" first.
                                viewModel.openRecordedProgramDetails(channel, program)
                            } else if (liveChoiceJob?.isActive != true) {
                                liveChoiceJob = coroutineScope.launch {
                                    if (viewModel.offersWatchFromBeginning(program)) {
                                        viewModel.openProgramDetails(channel, program)
                                    } else {
                                        resolvingPlayChannel(channel)
                                    }
                                }
                            }
                        }
                        // Sample guide: what's on now opens the player's screen (no video).
                        uiState.isPreviewGuide && airingNow -> {
                            viewModel.guideReturnFocus = GuideReturnFocus(channel.id, onLogo = false)
                            openPlayerPreview(channel)
                        }
                        // A later show: its details beside the guide (TMDB artwork, Add to library,
                        // its page); focus comes back to it when they close.
                        program != null -> {
                            viewModel.guideReturnFocus = GuideReturnFocus(channel.id, onLogo = false)
                            viewModel.openProgramDetails(channel, program)
                        }
                    }
                },
                // A logo opens the channel's profile page; coming back puts focus on that logo.
                onChannelClick = { channel ->
                    viewModel.guideReturnFocus = GuideReturnFocus(channel.id, onLogo = true)
                    onOpenChannelProfile(channel)
                },
                returnFocus = viewModel.guideReturnFocus,
                onReturnFocusUsed = { viewModel.guideReturnFocus = null },
                // Select held on what's on now: a movie goes into the library right away; a series
                // asks whether to add the episode or the whole series.
                onLiveProgramLongClick = viewModel::openLibraryPrompt,
                detailsOpen = uiState.selectedProgram != null,
                // RCTV: what's on now, focused a moment, is looked up ahead (TMDB, then its sources).
                onProgramFocusSettled = viewModel::onProgramFocusSettled
            )
        } else Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = NuvioTheme.spacing.xl, vertical = NuvioTheme.spacing.lg)
        ) {
            Text(
                text = stringResource(R.string.nav_live_tv),
                style = MaterialTheme.typography.headlineMedium,
                color = if (showBuiltInHeader) NuvioTheme.colors.TextPrimary else Color.Transparent
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))

            when {
                uiState.isLoading -> LiveTvLoadingState(isPreviewGuide = uiState.isPreviewGuide)
                uiState.connection == null && uiState.previewError != null -> LiveTvErrorState(
                    message = uiState.previewError.orEmpty(),
                    onRetry = viewModel::retry,
                    onDisconnect = viewModel::showSetupForm,
                    secondaryLabel = stringResource(R.string.livetv_preview_add_iptv)
                )
                uiState.connection == null && !uiState.isPreviewGuide ->
                    LiveTvSetup(uiState = uiState, viewModel = viewModel, onManageSources = onManageSources)
                // A source-loading error only blocks the whole screen when it left no channels at
                // all to show; a partial failure (some sources loaded, others didn't) surfaces as
                // a banner above the still-usable channel browser instead (see below).
                uiState.error != null && uiState.channels.isEmpty() -> LiveTvErrorState(
                    message = uiState.error.orEmpty(),
                    onRetry = viewModel::retry,
                    onDisconnect = viewModel::disconnect
                )
                else -> LiveTvChannelBrowser(
                    uiState = uiState,
                    onSelectGroup = viewModel::selectGroup,
                    onSearchChange = viewModel::onChannelSearchChange,
                    onPlayChannel = onChannelChosen,
                    // In the sample guide the second button leads to the IPTV form instead.
                    onDisconnect = if (uiState.isPreviewGuide) viewModel::showSetupForm else viewModel::disconnect,
                    disconnectLabel = if (uiState.isPreviewGuide) {
                        stringResource(R.string.livetv_preview_add_iptv)
                    } else {
                        stringResource(R.string.livetv_change_playlist_btn)
                    },
                    onManageSources = onManageSources,
                    // RCTV: the owner's guide has its Guide page even before the programs are in.
                    onToggleGuide = if (uiState.hasEpg || uiState.curatedGuide) { { viewModel.setShowGuide(true) } } else null,
                    // RCTV: holding OK on a channel opens its profile (as its logo does in the Guide).
                    onOpenChannelProfile = if (uiState.isPreviewGuide) null else onOpenChannelProfile
                )
            }
        }

        val libraryPrompt by viewModel.libraryPrompt.collectAsState()
        libraryPrompt?.let { prompt ->
            LiveProgramLibraryDialog(
                prompt = prompt,
                onChoice = viewModel::addFromLibraryPrompt,
                onDismiss = viewModel::dismissLibraryPrompt
            )
        }

        val selectedProgram = uiState.selectedProgram
        val selectedChannel = uiState.selectedProgramChannel
        if (selectedProgram != null && selectedChannel != null) {
            val programTmdb by viewModel.programDetailsTmdb.collectAsState()
            // RCTV Cloud DVR: its recording (being recorded or recorded), kept current.
            val dvrRecordings by viewModel.dvrRecordings.collectAsState()
            val programRecording = remember(dvrRecordings, selectedChannel, selectedProgram) {
                viewModel.playableRecordingFor(selectedChannel, selectedProgram)
            }
            LiveTvProgramDetailsOverlay(
                channel = selectedChannel,
                program = selectedProgram,
                nowMs = uiState.nowMs,
                tmdb = programTmdb,
                onAddToLibrary = viewModel::addProgramDetailsToLibrary,
                // Its page, like any title; Back comes back to these details.
                onOpenTitle = { match -> onOpenTitle(match.itemId, match.itemType, match.episode?.season, match.episode?.episode) },
                // Sample guide channels have no stream: Watch opens the player's screen (no video).
                onWatch = if (uiState.isPreviewGuide) {
                    {
                        viewModel.dismissProgramDetails()
                        openPlayerPreview(selectedChannel)
                    }
                } else {
                    {
                        viewModel.dismissProgramDetails()
                        resolvingPlayChannel(selectedChannel)
                    }
                },
                onDismiss = viewModel::dismissProgramDetails,
                // RCTV: on now, "Watch From Beginning"; later, "Watch VOD" (sample guide: neither).
                onWatchVod = if (uiState.isPreviewGuide) {
                    null
                } else {
                    ({ target ->
                        val fromBeginning = selectedProgram.isAiringAt(System.currentTimeMillis())
                        val program = selectedProgram
                        viewModel.dismissProgramDetails()
                        // RCTV (owner's rule): the title's logo goes with it (already looked up for the
                        // guide, or looked up now), so its logo shows while it loads, never its name.
                        coroutineScope.launch {
                            val logo = viewModel.cachedProgramArt(program)?.logo ?: try {
                                viewModel.programArt(program).logo
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            }
                            onWatchVod(target.copy(logo = logo), fromBeginning)
                        }
                    })
                },
                // RCTV: what's on now (chosen in the guide): only "Watch Live" and "Watch From Beginning".
                liveChoice = true,
                recording = programRecording,
                onPlayRecording = programRecording?.let { rec -> { viewModel.playRecordingFromBeginning(rec, onOpenRoute) } },
                // RCTV (owner: "Resume from last watch"): this profile watched its recording.
                onResumeRecording = remember(programRecording?.id, programRecording?.status) {
                    programRecording?.let { rec -> viewModel.recordingResumeMs(rec)?.let { ms -> { viewModel.playRecording(rec, ms, onOpenRoute) } } }
                }
            )
        }
    }
}

@Composable
private fun LiveTvSetup(
    uiState: LiveTvUiState,
    viewModel: LiveTvViewModel,
    onManageSources: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NuvioTheme.colors.BackgroundCard, RoundedCornerShape(NuvioTheme.radii.md))
            .padding(NuvioTheme.spacing.lg)
    ) {
        Text(
            text = stringResource(R.string.livetv_add_playlist_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = NuvioTheme.colors.TextPrimary
        )
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.xs))
        Text(
            text = stringResource(R.string.livetv_add_playlist_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextSecondary
        )
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
        LiveTvGroupChip(
            label = stringResource(R.string.iptv_sources_manage_btn),
            selected = false,
            onClick = onManageSources
        )
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))

        Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)) {
            LiveTvGroupChip(
                label = stringResource(R.string.livetv_method_m3u),
                selected = uiState.setupMethod == LiveTvSetupMethod.M3U,
                onClick = { viewModel.selectSetupMethod(LiveTvSetupMethod.M3U) }
            )
            LiveTvGroupChip(
                label = stringResource(R.string.livetv_method_xtream),
                selected = uiState.setupMethod == LiveTvSetupMethod.XTREAM,
                onClick = { viewModel.selectSetupMethod(LiveTvSetupMethod.XTREAM) }
            )
            LiveTvGroupChip(
                label = stringResource(R.string.livetv_method_stalker),
                selected = uiState.setupMethod == LiveTvSetupMethod.STALKER,
                onClick = { viewModel.selectSetupMethod(LiveTvSetupMethod.STALKER) }
            )
        }
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))

        if (uiState.setupMethod == LiveTvSetupMethod.M3U) {
            LiveTvTextField(
                value = uiState.m3uUrlInput,
                onValueChange = viewModel::onM3uUrlChange,
                placeholder = stringResource(R.string.livetv_playlist_placeholder),
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
            LiveTvTextField(
                value = uiState.m3uEpgInput,
                onValueChange = viewModel::onM3uEpgChange,
                placeholder = stringResource(R.string.livetv_epg_placeholder),
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
            Button(
                onClick = viewModel::connectM3u,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary,
                    focusedContainerColor = NuvioTheme.colors.FocusBackground,
                    focusedContentColor = NuvioTheme.colors.Primary
                ),
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Text(text = stringResource(R.string.livetv_load_btn))
            }
        } else if (uiState.setupMethod == LiveTvSetupMethod.XTREAM) {
            LiveTvTextField(
                value = uiState.xtreamServerInput,
                onValueChange = viewModel::onXtreamServerChange,
                placeholder = stringResource(R.string.livetv_xtream_server_placeholder),
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
            LiveTvTextField(
                value = uiState.xtreamUsernameInput,
                onValueChange = viewModel::onXtreamUsernameChange,
                placeholder = stringResource(R.string.livetv_xtream_username_placeholder),
                keyboardType = KeyboardType.Text
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
            LiveTvTextField(
                value = uiState.xtreamPasswordInput,
                onValueChange = viewModel::onXtreamPasswordChange,
                placeholder = stringResource(R.string.livetv_xtream_password_placeholder),
                keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation()
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
            Button(
                onClick = viewModel::connectXtream,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary,
                    focusedContainerColor = NuvioTheme.colors.FocusBackground,
                    focusedContentColor = NuvioTheme.colors.Primary
                ),
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Text(text = stringResource(R.string.livetv_connect_btn))
            }
        } else {
            LiveTvTextField(
                value = uiState.stalkerPortalInput,
                onValueChange = viewModel::onStalkerPortalChange,
                placeholder = stringResource(R.string.livetv_stalker_portal_placeholder),
                keyboardType = KeyboardType.Uri
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))
            LiveTvTextField(
                value = uiState.stalkerMacInput,
                onValueChange = viewModel::onStalkerMacChange,
                placeholder = stringResource(R.string.livetv_stalker_mac_placeholder),
                keyboardType = KeyboardType.Text
            )
            Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
            Button(
                onClick = viewModel::connectStalker,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary,
                    focusedContainerColor = NuvioTheme.colors.FocusBackground,
                    focusedContentColor = NuvioTheme.colors.Primary
                ),
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Text(text = stringResource(R.string.livetv_connect_btn))
            }
        }
    }
}

@Composable
private fun LiveTvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    // RCTV: OK on the box opens the keyboard (the box takes the remote's focus, not the text in it).
    val textFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var isEditing by remember { mutableStateOf(false) }
    LaunchedEffect(isEditing) {
        if (isEditing) {
            runCatching { textFocus.requestFocus() }
            keyboardController?.show()
        }
    }
    Surface(
        onClick = { isEditing = true },
        modifier = Modifier.fillMaxWidth(),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundElevated,
            focusedContainerColor = NuvioTheme.colors.BackgroundElevated
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(NuvioTheme.spacing.hairline, NuvioTheme.colors.Border),
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            ),
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            )
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Box(modifier = Modifier.padding(NuvioTheme.spacing.md)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(textFocus)
                        .onFocusChanged { if (!it.isFocused && isEditing) { isEditing = false; keyboardController?.hide() } },
                    singleLine = true,
                    visualTransformation = visualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { isEditing = false; keyboardController?.hide() }),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = NuvioTheme.colors.TextPrimary),
                    cursorBrush = SolidColor(NuvioTheme.colors.Primary),
                    decorationBox = { innerTextField ->
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NuvioTheme.colors.TextTertiary
                            )
                        }
                        innerTextField()
                    }
                )
            }
        }
    }
}

/** One line over the sample guide saying where it comes from and that it can't play. */
@Composable
private fun LiveTvPreviewNote() {
    Text(
        text = stringResource(R.string.livetv_preview_note),
        style = MaterialTheme.typography.bodySmall,
        color = NuvioTheme.colors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = NuvioTheme.spacing.sm)
    )
}

@Composable
private fun LiveTvLoadingState(isPreviewGuide: Boolean = false) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(if (isPreviewGuide) R.string.livetv_preview_loading else R.string.livetv_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextSecondary
        )
    }
}

@Composable
private fun LiveTvErrorState(
    message: String,
    onRetry: () -> Unit,
    onDisconnect: () -> Unit,
    secondaryLabel: String = stringResource(R.string.livetv_change_playlist_btn)
) {
    // RCTV (owner: every error on screen goes to Sentry and his email).
    com.nuvio.tv.ui.components.ReportShownError(where = "live tv guide", text = message)
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.LiveTv,
            contentDescription = null,
            tint = NuvioTheme.colors.TextTertiary,
            modifier = Modifier.height(48.dp)
        )
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))
        Text(
            text = stringResource(R.string.livetv_error_loading),
            style = MaterialTheme.typography.titleMedium,
            color = NuvioTheme.colors.TextPrimary
        )
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.xs))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.TextSecondary
        )
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary,
                    focusedContainerColor = NuvioTheme.colors.FocusBackground,
                    focusedContentColor = NuvioTheme.colors.Primary
                ),
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.height(18.dp))
                Spacer(modifier = Modifier.width(NuvioTheme.spacing.xs))
                Text(text = stringResource(R.string.livetv_retry_btn))
            }
            Button(
                onClick = onDisconnect,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary,
                    focusedContainerColor = NuvioTheme.colors.FocusBackground,
                    focusedContentColor = NuvioTheme.colors.Primary
                ),
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md))
            ) {
                Text(text = secondaryLabel)
            }
        }
    }
}

@Composable
private fun LiveTvChannelBrowser(
    uiState: LiveTvUiState,
    onSelectGroup: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayChannel: (LiveTvChannel) -> Unit,
    onDisconnect: () -> Unit,
    disconnectLabel: String,
    onManageSources: () -> Unit,
    onToggleGuide: (() -> Unit)?,
    onOpenChannelProfile: ((LiveTvChannel) -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.isPreviewGuide) LiveTvPreviewNote()
        if (uiState.error != null) {
            com.nuvio.tv.ui.components.ReportShownError(where = "live tv guide", text = uiState.error)
            Text(
                text = uiState.error.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = NuvioTheme.spacing.xs)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f).widthIn(max = 360.dp)) {
                LiveTvSearchField(value = uiState.channelSearchInput, onValueChange = onSearchChange)
            }
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
            LiveTvGroupChip(
                label = stringResource(R.string.iptv_sources_manage_btn),
                selected = false,
                onClick = onManageSources
            )
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
            LiveTvGroupChip(
                label = disconnectLabel,
                selected = false,
                onClick = onDisconnect
            )
            if (onToggleGuide != null) {
                Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
                LiveTvGroupChip(
                    label = stringResource(R.string.livetv_guide_btn),
                    selected = false,
                    onClick = onToggleGuide,
                    icon = Icons.Default.CalendarViewDay
                )
            }
        }
        Spacer(modifier = Modifier.height(NuvioTheme.spacing.md))

        Row(modifier = Modifier.fillMaxSize()) {
            if (uiState.groups.isNotEmpty()) {
                LiveTvCategorySidebar(
                    groups = uiState.groups,
                    groupCounts = uiState.groupCounts,
                    totalCount = uiState.channels.size,
                    selectedGroup = uiState.selectedGroup,
                    onSelectGroup = onSelectGroup
                )
                Spacer(modifier = Modifier.width(NuvioTheme.spacing.md))
            }

            if (uiState.visibleChannels.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.livetv_no_channels_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NuvioTheme.colors.TextTertiary
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 180.dp),
                    horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.visibleChannels, key = { it.id }) { channel ->
                        LiveTvChannelCard(
                            channel = channel,
                            currentProgram = uiState.currentProgram(channel),
                            nowMs = uiState.nowMs,
                            onClick = { onPlayChannel(channel) },
                            onLongClick = onOpenChannelProfile?.let { open -> { open(channel) } }
                        )
                    }
                }
            }
        }
    }
}

/** Left-hand rail of channel categories, replacing a horizontal chip row so it stays usable with dozens of groups (multiple merged playlists/accounts easily produce that many). */
@Composable
private fun LiveTvCategorySidebar(
    groups: List<String>,
    groupCounts: Map<String, Int>,
    totalCount: Int,
    selectedGroup: String?,
    onSelectGroup: (String?) -> Unit
) {
    LazyColumn(
        modifier = Modifier.width(220.dp).fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs)
    ) {
        item {
            LiveTvCategoryRow(
                label = stringResource(R.string.livetv_group_all),
                count = totalCount,
                selected = selectedGroup == null,
                onClick = { onSelectGroup(null) }
            )
        }
        items(groups) { group ->
            LiveTvCategoryRow(
                label = group,
                count = groupCounts[group] ?: 0,
                selected = selectedGroup == group,
                onClick = { onSelectGroup(group) }
            )
        }
    }
}

@Composable
private fun LiveTvCategoryRow(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) NuvioTheme.colors.FocusBackground else Color.Transparent,
            contentColor = if (selected) NuvioTheme.colors.Primary else NuvioTheme.colors.TextSecondary,
            focusedContainerColor = NuvioTheme.colors.FocusBackground,
            focusedContentColor = NuvioTheme.colors.Primary
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(NuvioTheme.radii.sm)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NuvioTheme.spacing.sm, vertical = NuvioTheme.spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.xs))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = NuvioTheme.colors.TextTertiary
            )
        }
    }
}

@Composable
private fun LiveTvSearchField(value: String, onValueChange: (String) -> Unit) {
    val keyboardController = LocalSoftwareKeyboardController.current
    // RCTV: OK on the box opens the keyboard (the box takes the remote's focus, not the text in it).
    val textFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var isEditing by remember { mutableStateOf(false) }
    LaunchedEffect(isEditing) {
        if (isEditing) {
            runCatching { textFocus.requestFocus() }
            keyboardController?.show()
        }
    }
    Surface(
        onClick = { isEditing = true },
        modifier = Modifier.fillMaxWidth(),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundElevated,
            focusedContainerColor = NuvioTheme.colors.BackgroundElevated
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(NuvioTheme.spacing.hairline, NuvioTheme.colors.Border),
                shape = RoundedCornerShape(NuvioTheme.radii.full)
            ),
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = RoundedCornerShape(NuvioTheme.radii.full)
            )
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(NuvioTheme.radii.full)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = NuvioTheme.colors.TextTertiary,
                modifier = Modifier.height(16.dp)
            )
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
            Box(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(textFocus)
                            .onFocusChanged { if (!it.isFocused && isEditing) { isEditing = false; keyboardController?.hide() } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { isEditing = false; keyboardController?.hide() }),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = NuvioTheme.colors.TextPrimary),
                        cursorBrush = SolidColor(NuvioTheme.colors.Primary),
                        decorationBox = { innerTextField ->
                            if (value.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.livetv_search_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NuvioTheme.colors.TextTertiary
                                )
                            }
                            innerTextField()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTvGroupChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) NuvioTheme.colors.FocusBackground else NuvioTheme.colors.BackgroundElevated,
            contentColor = if (selected) NuvioTheme.colors.Primary else NuvioTheme.colors.TextSecondary,
            focusedContainerColor = NuvioTheme.colors.FocusBackground,
            focusedContentColor = NuvioTheme.colors.Primary
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.xs)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.height(16.dp))
                Spacer(modifier = Modifier.width(NuvioTheme.spacing.xs))
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LiveTvChannelCard(
    channel: LiveTvChannel,
    currentProgram: EpgProgram?,
    nowMs: Long,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(NuvioTheme.spacing.hairline, NuvioTheme.colors.Border),
                shape = RoundedCornerShape(NuvioTheme.radii.md)
            ),
            // RCTV: the white outline every tile has while focused (see TileFocus.kt).
            focusedBorder = tileFocusBorder(RoundedCornerShape(NuvioTheme.radii.md))
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(NuvioTheme.radii.md)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = Modifier.fillMaxWidth().aspectRatio(1.55f)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(NuvioTheme.spacing.md),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (!channel.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = com.nuvio.tv.core.network.RctvServers.channelLogo(channel.logoUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = NuvioTheme.colors.TextTertiary,
                        modifier = Modifier.height(36.dp)
                    )
                }
            }
            Text(
                text = channel.name,
                style = MaterialTheme.typography.labelLarge,
                color = NuvioTheme.colors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (currentProgram != null) {
                Text(
                    text = com.nuvio.tv.ui.screens.sports.rememberGameName(currentProgram, channel) ?: currentProgram.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = NuvioTheme.colors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(NuvioTheme.spacing.xxs))
                LiveTvProgramProgressBar(progress = currentProgram.progressAt(nowMs))
            }
        }
    }
}

@Composable
private fun LiveTvProgramProgressBar(progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(NuvioTheme.colors.BackgroundElevated, RoundedCornerShape(50))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxSize()
                .background(NuvioTheme.colors.Primary, RoundedCornerShape(50))
        )
    }
}

