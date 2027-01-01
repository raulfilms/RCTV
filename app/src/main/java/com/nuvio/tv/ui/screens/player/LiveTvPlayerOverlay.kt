package com.nuvio.tv.ui.screens.player

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.outlined.ClosedCaption as ClosedCaptionOutlined
import androidx.compose.material.icons.outlined.Info as InfoOutlined
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.rctvGlow
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.livetv.LiveEpisode
import com.nuvio.tv.data.livetv.LiveProgramLibrary
import com.nuvio.tv.data.livetv.LiveProgramMatch
import com.nuvio.tv.data.livetv.LiveTvPlayerSession
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.accentBrush
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** The live player's tabs: icons on the left, "Networks" after the divider (as on YouTube TV). */
private enum class LiveTab { QUALITY, CAPTIONS, INFO, NETWORKS, CATCH_UP, EPISODES, MORE_TO_WATCH }

/**
 * RCTV (owner): a La Liga or Champions League game's audio: English (its channel in English) or
 * Español (the same game on a Spanish channel). Every other game is in English only.
 */
internal class LiveGameLanguage(val spanish: Boolean, val onChoose: (spanish: Boolean) -> Unit)

/**
 * The player's controls for a Live TV channel, RCTV's new player (owner's design, 28 Dec 2026): LIVE,
 * the program's name and "Channel • Next: …", the clock at the top right, the timeline with its
 * start and end, then Pause, Record / Add to Library, HD, Subtitles & Audio, ⓘ | Go to Live and the
 * options in text. The controls open clean; choosing an option (OK) opens its row under them:
 * - Record / Add to Library: one press does it all, as YouTube TV (the dot records; the + adds);
 *   red while recording: "Stop Recording?";
 * - HD: the versions and qualities, then aspect ratio, the player engine and Stats for Nerds;
 * - Subtitles & Audio: the sound on the left, the captions (and their style) on the right;
 * - ⓘ: the program's card, Add to Library (the same as the record button), More info, Report a Problem;
 * - Networks: the channels and what's on them; choosing one switches to it;
 * - Catch Up (a channel the IPTV provider records only): its recorded programs, newest first;
 *   choosing one plays it from the recording (the one on now starts over);
 * - Episodes (a series on TMDB only): its seasons and episodes, the one airing marked; choosing
 *   one opens the series' page on it;
 * - More to Watch (always last): titles like what's on and what was watched; choosing one opens its page.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun LiveTvPlayerOverlay(
    uiState: PlayerUiState,
    liveViewModel: LiveTvPlayerViewModel,
    /** Where focus goes when the controls show (the Networks tab). */
    initialFocusRequester: FocusRequester,
    /**
     * RCTV (as YouTube TV): the timeline, which Up reaches from the tabs (and from full screen); Up
     * again goes to the game's stats, else back to full screen.
     */
    progressFocusRequester: FocusRequester,
    onEvent: (PlayerEvent) -> Unit,
    onResetHideTimer: () -> Unit,
    onHideControls: () -> Unit,
    onPlayChannel: (LiveTvChannel) -> Unit,
    /** RCTV (owner): a version of the channel picked in Quality (its address). */
    onPlayVersion: (String) -> Unit = {},
    /** RCTV (owner): a game's version picked in Quality (Version index + 1; null = Auto). */
    onPlayGameVersion: (Int?) -> Unit = {},
    onOpenTitle: (LiveProgramMatch) -> Unit,
    onOpenEpisode: (LiveProgramMatch, LiveEpisode) -> Unit,
    /** RCTV: the game center (YouTube TV's stats panel); null when what's on isn't a known game. */
    onOpenGameCenter: (() -> Unit)? = null,
    /**
     * RCTV (owner: "como el título del juego… como YouTube TV"): the game playing, whatever opened
     * it: its name is the title on every channel and version showing it; null for anything else.
     */
    game: com.nuvio.tv.domain.model.SportsEvent? = null,
    /** RCTV: English or Español, for a La Liga or Champions League game; null for any other. */
    gameLanguage: LiveGameLanguage? = null,
    /** RCTV (owner): the bug report's list ("Report a Problem", after Stats for nerds). */
    onReportProblem: (() -> Unit)? = null,
    /** RCTV (owner): a title chosen in More to Watch (its page opens). */
    onOpenMoreToWatch: (com.nuvio.tv.domain.model.MetaPreview) -> Unit = {},
    /** RCTV (owner): a recorded program chosen in Catch Up (it plays from the provider's recording). */
    onPlayCatchUp: (LiveTvChannel, com.nuvio.tv.domain.model.LiveCatchUpProgram) -> Unit = { _, _ -> },
    /**
     * RCTV (owner): Left on the timeline of a channel that can't go back: "Watch From Beginning",
     * as Left from full screen; null when it isn't offered.
     */
    onWatchFromBeginning: (() -> Unit)? = null,
    /**
     * RCTV (owner, the DVR as YouTube TV's): a channel the provider records: the timeline moves back
     * and forward through it; null for any other channel (the timeline stays put).
     */
    dvr: LiveDvrUi? = null,
    /** RCTV (owner, 17 Dec): a recording chosen in a show's Episodes (it plays in this player). */
    onPlayRecording: (com.nuvio.tv.data.dvr.DvrRecording) -> Unit = {},
    /**
     * RCTV (owner, 18 Dec: "yo no quiero el nombre [del canal]"): the account's recording playing:
     * its show and episode at once (before the Guide), never the channel's name.
     */
    recordedShow: com.nuvio.tv.data.dvr.DvrRecording? = null,
    /**
     * RCTV (owner, 28 Dec 2026): set while the controls show: Back asks it first (a row open closes,
     * true); false, the player's own Back goes on.
     */
    panelBack: androidx.compose.runtime.MutableState<(() -> Boolean)?>? = null
) {
    val guide by liveViewModel.guide.collectAsState()
    val nowMs by liveViewModel.nowMs.collectAsState()
    val programState by liveViewModel.program.collectAsState()
    val episodesState by liveViewModel.episodes.collectAsState()
    val recentIds by liveViewModel.recentChannelIds.collectAsState()
    val moreState by liveViewModel.moreToWatch.collectAsState()
    val catchUpState by liveViewModel.catchUp.collectAsState()
    val channel = remember(guide, uiState.title, uiState.logo) {
        liveViewModel.channelFor(uiState.title, uiState.logo, guide)
    }
    // RCTV (owner): Catch Up only on a channel the provider records.
    val hasCatchUp = (channel?.archiveDays ?: 0) > 0
    // RCTV (owner, the DVR): what's on where the timeline is (behind live: what was on then).
    val atMs = dvr?.let { it.previewMs ?: it.positionMs } ?: nowMs
    val program = channel?.let {
        when {
            dvr != null -> liveViewModel.programAt(it, atMs)
            // A recording whose channel's timeline isn't ready: never what's live now.
            recordedShow != null -> null
            else -> guide.programAt(it, nowMs)
        }
    }
    LaunchedEffect(program) { liveViewModel.bindProgram(program) }
    // The provider's recordings: what was on before the guide's hours.
    // (A moment after the controls show: the channel starting goes first.)
    LaunchedEffect(channel?.id, dvr != null) {
        if (dvr == null) return@LaunchedEffect
        kotlinx.coroutines.delay(CATCH_UP_AFTER_CONTROLS_MS)
        liveViewModel.ensureCatchUp(channel)
    }

    var selectedTab by remember { mutableStateOf(LiveTab.NETWORKS) }
    // RCTV: the channel's version picked by hand in Quality (null = Auto).
    var chosenVersion by remember { mutableStateOf<String?>(null) }
    // RCTV: what each version really plays at, so Quality can say 4K / 1080p.
    LaunchedEffect(uiState.currentStreamUrl, uiState.playingVideoHeight) {
        val url = uiState.currentStreamUrl ?: return@LaunchedEffect
        val height = uiState.playingVideoHeight ?: return@LaunchedEffect
        com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.learnHeight(url, height)
    }
    // RCTV (owner, 17 Dec, as YouTube TV): a TV show's (news, talk, game show) Episodes are its
    // recordings and its airings to come, whatever TMDB says it is.
    val cloudRecordings by liveViewModel.cloudRecordings.collectAsState()
    val nowMinute = nowMs / 60_000L
    val playingRecordingId = if (dvr != null && channel != null) LiveDvrHandoff.pinnedRecording(channel.id) else null
    val showEpisodes = remember(channel?.id, program?.title, cloudRecordings, guide, nowMinute, playingRecordingId) {
        if (channel == null || program == null) emptyList()
        else liveShowEpisodes(channel, program, guide, cloudRecordings, playingRecordingId, nowMs)
    }
    val isShow = program != null && channel != null && (
        showEpisodes.any { it is LiveShowEpisode.Recorded } ||
            com.nuvio.tv.data.dvr.DvrRules.isTvShow(
                program.title,
                program.categories + listOfNotNull(program.category),
                programState.match?.genres.orEmpty()
            )
        ) && programState.match?.isMovie != true
    // Episodes: a series on TMDB (not a movie or a game), or a TV show (its recordings and airings).
    val seriesMatch = programState.match?.takeIf { !it.isMovie && !isShow }
    val shownTab = when {
        selectedTab == LiveTab.EPISODES && seriesMatch == null && !isShow -> LiveTab.NETWORKS
        selectedTab == LiveTab.CATCH_UP && !hasCatchUp -> LiveTab.NETWORKS
        else -> selectedTab
    }
    LaunchedEffect(shownTab, channel?.id) {
        if (shownTab == LiveTab.CATCH_UP) liveViewModel.ensureCatchUp(channel)
    }
    LaunchedEffect(shownTab, seriesMatch?.tmdbId) {
        if (shownTab == LiveTab.EPISODES && seriesMatch != null) liveViewModel.ensureEpisodes()
    }
    LaunchedEffect(shownTab, programState.isLoading, programState.match?.itemId, program?.title, channel?.id) {
        if (shownTab == LiveTab.MORE_TO_WATCH) liveViewModel.ensureMoreToWatch(channel)
    }
    val tabRequesters = remember { LiveTab.entries.associateWith { FocusRequester() } }
    val contentEntry = remember { FocusRequester() }
    val statsRequester = remember { FocusRequester() }
    val tabFocusRequester: (LiveTab) -> FocusRequester = { tab ->
        if (tab == LiveTab.NETWORKS) initialFocusRequester else tabRequesters.getValue(tab)
    }
    // Up from a tab's content: back onto that tab.
    val upToTab = Modifier.onPreviewKeyEvent { event ->
        if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
            event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP
        ) {
            runCatching { tabFocusRequester(selectedTab).requestFocus() }
            true
        } else {
            false
        }
    }

    // ------------------------------------------------------------------ RCTV new player (owner, 28 Dec 2026)
    // "Arriba muestra el player limpio: título, barra de tiempo, controles y las opciones en texto. Al
    // escoger una opción se abre su fila debajo."
    var panelOpen by remember { mutableStateOf(false) }
    var enterPanel by remember { mutableStateOf(0) }
    val openPanelFor: (LiveTab) -> Unit = { tab ->
        selectedTab = tab
        panelOpen = true
        enterPanel++
        onResetHideTimer()
    }
    LaunchedEffect(enterPanel) {
        if (enterPanel == 0) return@LaunchedEffect
        // Its row is laid out first, then the remote goes into it.
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { contentEntry.requestFocus() }
    }
    // Back with a row open closes the row (the player's own Back asks first).
    if (panelBack != null) {
        DisposableEffect(panelBack) {
            panelBack.value = {
                if (panelOpen) {
                    panelOpen = false
                    runCatching { tabFocusRequester(selectedTab).requestFocus() }
                    true
                } else {
                    false
                }
            }
            onDispose { panelBack.value = null }
        }
    }

    // The record / Add to Library button (owner: "Un toque hace todo, como YouTube TV").
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dvrOn by liveViewModel.cloudDvrEnabled.collectAsState()
    val activeRecording = remember(cloudRecordings, channel?.id, program?.startMs, game?.id, dvrOn) {
        liveViewModel.activeRecording(channel, program, game)
    }
    val eventInLibrary by remember(channel?.id, program?.startMs, game?.id) {
        liveViewModel.eventInLibrary(channel, program, game)
    }.collectAsState(initial = false)
    val recordKind = when {
        programState.isGame -> LiveRecordKind.GAME
        programState.match?.isMovie == true -> LiveRecordKind.MOVIE
        isShow || (programState.match == null && programState.canAdd) -> LiveRecordKind.SHOW
        programState.match != null -> LiveRecordKind.SERIES
        else -> LiveRecordKind.UNKNOWN
    }
    val titleIsLibrary = recordKind == LiveRecordKind.MOVIE || recordKind == LiveRecordKind.SERIES
    val alreadyInLibrary = if (titleIsLibrary) programState.inLibrary else eventInLibrary || programState.inLibrary
    val recordLook = when {
        activeRecording != null -> LiveRecordLook.RECORDING
        dvrOn && !titleIsLibrary -> LiveRecordLook.RECORD
        alreadyInLibrary -> LiveRecordLook.IN_LIBRARY
        else -> LiveRecordLook.ADD
    }
    val recordLabel = stringResource(
        when (recordLook) {
            LiveRecordLook.RECORDING -> R.string.rctv_player_recording
            LiveRecordLook.IN_LIBRARY -> R.string.rctv_player_in_library
            else -> R.string.rctv_player_add_to_library
        }
    )
    var stopAsk by remember { mutableStateOf<com.nuvio.tv.data.dvr.DvrRecording?>(null) }
    var gameAsk by remember { mutableStateOf<com.nuvio.tv.domain.model.SportsEvent?>(null) }
    var seriesAsk by remember { mutableStateOf(false) }
    val say: (Int) -> Unit = { message ->
        com.nuvio.tv.core.diagnostics.RctvToast.makeText(context, context.getString(message), android.widget.Toast.LENGTH_LONG).show()
    }
    val onRecord: () -> Unit = {
        val playing = channel
        val recording = activeRecording
        when {
            // Red: "Stop Recording?" (only the profile that added it).
            recording != null && recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING ->
                if (recording.mine) stopAsk = recording else say(R.string.rctv_player_stop_not_yours)
            recording != null -> say(R.string.rctv_player_record_starting)
            programState.isAdding -> Unit
            // A movie, or an account without Cloud DVR: the +, added (✓ once it's there).
            !dvrOn || recordKind == LiveRecordKind.MOVIE ->
                if (recordLook != LiveRecordLook.IN_LIBRARY) liveViewModel.addToLibrary(playing)
            // A series: "Add to Library" or "Add to Library + Record new episodes".
            recordKind == LiveRecordKind.SERIES ->
                if (!programState.inLibrary || !programState.seriesRecording) seriesAsk = true
            // A game: only this one, or every game of either team.
            recordKind == LiveRecordKind.GAME -> scope.launch {
                val found = game ?: if (playing != null && program != null) liveViewModel.gameOnNow(playing, program) else null
                if (found != null && playing != null && !found.homeTeamId.isNullOrBlank() && !found.awayTeamId.isNullOrBlank()) {
                    gameAsk = found
                } else {
                    liveViewModel.addToLibrary(playing)
                }
            }
            // A TV show (news, a talk or game show): added, recorded now and its new episodes.
            recordKind == LiveRecordKind.SHOW && playing != null -> liveViewModel.recordProgram(playing)
            else -> liveViewModel.recordWhatsOn(playing)
        }
        onResetHideTimer()
    }
    // OK held on it: ★ PRIORITY (only on what can be recorded).
    val priorityKey = game?.id ?: if (channel != null && program != null) {
        com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.programEventId(channel, program)
    } else {
        null
    }
    val gameStart = game?.startTimeMs
    val wholeRecording = dvr?.finished == true && (recordedShow != null || game != null)
    val showGame = game != null && (wholeRecording || dvr == null || !dvr.isBehind(atMs) || gameStart == null ||
        atMs >= gameStart - GAME_TITLE_EARLY_MS)
    // RCTV (owner): a game is its name ("Saints at Panthers"); a whole recording its own name (the game,
    // or the show), never what the channel had; else what's on where the timeline is.
    // RCTV (owner, 1 Jan 2027): while ESPN's game isn't found yet, its two teams as the guide has them.
    val programGame = com.nuvio.tv.ui.screens.sports.rememberGameName(program, channel)
    val titleText = if (showGame && game != null) LiveGameTitle.of(game)
    else if (wholeRecording && recordedShow != null) {
        com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recordedShow)
            ?: LiveProgramLibrary.cleanTitle(recordedShow.title).ifBlank { recordedShow.title }
    }
    else program?.let { programGame ?: LiveProgramLibrary.cleanTitle(it.title) }
        ?: recordedShow?.let { LiveProgramLibrary.cleanTitle(it.title).ifBlank { it.title } }
        ?: uiState.title
    val priority = com.nuvio.tv.ui.components.rememberDvrPriority(
        eventKey = activeRecording?.eventKey ?: priorityKey,
        title = titleText,
        recordable = dvrOn && (activeRecording != null || recordKind == LiveRecordKind.SHOW || recordKind == LiveRecordKind.GAME),
        inLibrary = activeRecording != null || eventInLibrary,
        addToLibrary = {
            channel?.let { playing ->
                if (recordKind == LiveRecordKind.SHOW) liveViewModel.recordProgram(playing) else liveViewModel.addToLibrary(playing)
            }
        },
        game = game,
        channel = channel,
        program = program
    )
    // A question on screen: the controls stay.
    val asking = stopAsk != null || gameAsk != null || seriesAsk
    LaunchedEffect(asking) {
        while (asking) {
            onResetHideTimer()
            kotlinx.coroutines.delay(ASKING_KEEP_MS)
        }
    }
    // The line under the title: "CBS • Next: NFL Football".
    val nextProgram = remember(channel?.id, program?.endMs, guide) {
        if (channel != null && program != null) liveViewModel.programAt(channel, program.endMs + 1) else null
    }
    val nextGame = com.nuvio.tv.ui.screens.sports.rememberGameName(nextProgram, channel)
    val nextLabel = nextProgram?.let { stringResource(R.string.player_live_next_program, nextGame ?: LiveProgramLibrary.cleanTitle(it.title)) }
    val subline = when {
        showGame && game != null -> listOfNotNull(
            game.leagueName?.takeIf { it.isNotBlank() },
            (channel?.name ?: uiState.title).takeIf { recordedShow == null }
        )
        wholeRecording -> listOfNotNull(recordedShow?.subtitle?.takeIf { it.isNotBlank() })
        else -> listOfNotNull(
            channel?.name?.takeIf { program != null && recordedShow == null },
            nextLabel?.takeIf { program != null }
        )
    }.joinToString(" • ")
    // HD: the versions and qualities as always, then the player's own choices (from the old ⋮).
    val playerChoices = listOf(
        LiveOption(icon = Icons.Default.AspectRatio, label = stringResource(R.string.rctv_player_aspect)) {
            onEvent(PlayerEvent.OnToggleAspectRatio)
        },
        LiveOption(icon = Icons.Default.SwapHoriz, label = stringResource(R.string.rctv_player_engine)) {
            onEvent(PlayerEvent.OnSwitchInternalPlayerEngine)
        },
        LiveOption(icon = Icons.Default.BarChart, label = stringResource(R.string.rctv_player_stats)) {
            onEvent(PlayerEvent.OnShowStreamInfo)
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // RCTV (owner's design): a dark navy shade at the bottom (taller with a row open), a light one
        // at the top for the clock.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (panelOpen) 0.8f else 0.56f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.32f to LiveShade.copy(alpha = 0.62f),
                            0.68f to LiveShade.copy(alpha = 0.88f),
                            1f to LiveShade.copy(alpha = 0.97f)
                        )
                    )
                )
        )
        // The clock, top right.
        Text(
            text = dvrClockLabel(nowMs),
            color = Color.White,
            fontFamily = RctvDesign.BodyFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 26.dp, end = 44.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 44.dp, end = 44.dp, top = 16.dp, bottom = 22.dp)
        ) {
            // LIVE (no channel logo: owner, 28 Dec 2026). Behind live, the time playing; a whole
            // recording (owner, 25 Dec 2026): its own time, watched / total, never LIVE.
            when {
                dvr != null && dvr.finished -> DvrTimeBadge(atMs = atMs, nowMs = dvr.nowMs, text = dvrRecordingTimeLabel(atMs, dvr))
                dvr != null && dvr.isBehind(atMs) -> DvrTimeBadge(atMs = atMs, nowMs = dvr.nowMs)
                else -> LiveBadge(large = true)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    // The program's name in text, never a logo (owner).
                    Text(
                        text = titleText,
                        color = Color.White,
                        fontFamily = RctvDesign.TitleFont,
                        fontWeight = FontWeight.ExtraBold,
                        // RCTV: a game's two teams whole on the line.
                        fontSize = if (titleText.length > LONG_TITLE_CHARS) 27.sp else 34.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subline.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subline,
                            color = RctvDesign.TextSoft,
                            fontFamily = RctvDesign.BodyFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                // RCTV (as YouTube TV): a game on now: its stats, at the right above the timeline;
                // Down goes back to the timeline, Up to full screen.
                if (onOpenGameCenter != null) {
                    Spacer(modifier = Modifier.width(16.dp))
                    LiveCircleButton(
                        label = stringResource(R.string.player_live_game_stats),
                        onClick = onOpenGameCenter,
                        onFocused = onResetHideTimer,
                        modifier = Modifier
                            .focusRequester(statsRequester)
                            .focusProperties { down = progressFocusRequester }
                            .onPreviewKeyEvent { event ->
                                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                                    event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP
                                ) {
                                    onHideControls()
                                    true
                                } else {
                                    false
                                }
                            },
                        labelBelow = true
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = stringResource(R.string.player_live_game_stats),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            // RCTV (as YouTube TV): the timeline can be selected (a live channel doesn't move along
            // it): Up from it goes to the game's stats, or back to full screen; Down to the buttons.
            LiveTimeline(
                program = program,
                nowMs = dvr?.nowMs ?: nowMs,
                dvr = dvr,
                atMs = atMs,
                onFocused = onResetHideTimer,
                modifier = Modifier
                    .focusRequester(progressFocusRequester)
                    .focusProperties { down = tabFocusRequester(selectedTab) }
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        when (event.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (onOpenGameCenter != null) {
                                    runCatching { statsRequester.requestFocus() }.onFailure { onHideControls() }
                                } else {
                                    onHideControls()
                                }
                                true
                            }
                            // RCTV (owner, the DVR): back and forward through the recording, faster
                            // while held; it plays from there a moment after letting go (or on OK).
                            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                if (dvr == null && onWatchFromBeginning != null &&
                                    event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                                ) {
                                    onWatchFromBeginning()
                                    return@onPreviewKeyEvent true
                                }
                                onResetHideTimer()
                                dvr?.onScrub(
                                    // RCTV (owner, 29 Dec 2026): faster by how long it's held, not too fast.
                                    DvrScrubRates.deltaForKey(
                                        event.nativeKeyEvent,
                                        forward = event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                                    )
                                )
                                // Without one, nothing to move to on a live channel: it stays selected.
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                if (dvr != null && dvr.previewMs != null) {
                                    dvr.onCommit()
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    }
            )
            Spacer(modifier = Modifier.height(18.dp))

            // Pause, Record / Add to Library, HD, Subtitles, ⓘ | Go to Live, Networks, Catch Up,
            // Episodes, More to Watch (owner's order). The options open their row on OK.
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Down goes into the open row (when it has something to choose).
                val contentFocusable = when (shownTab) {
                    LiveTab.NETWORKS -> guide.channels.isNotEmpty()
                    LiveTab.EPISODES -> if (isShow) showEpisodes.isNotEmpty() else episodesState.seasons.isNotEmpty()
                    LiveTab.MORE_TO_WATCH -> moreState.items.isNotEmpty() || moreState.channels.isNotEmpty()
                    LiveTab.CATCH_UP -> catchUpState.programs.isNotEmpty()
                    else -> true
                }
                val upToBar = Modifier.focusProperties { up = progressFocusRequester }
                val tabModifier: (LiveTab) -> Modifier = { tab ->
                    Modifier
                        .focusRequester(tabFocusRequester(tab))
                        .focusProperties {
                            if (panelOpen && contentFocusable) down = contentEntry
                            up = progressFocusRequester
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                // With a row open, the row follows the option the remote is on.
                                if (panelOpen) selectedTab = tab
                                onResetHideTimer()
                            }
                        }
                }
                LiveCircleButton(
                    label = stringResource(if (uiState.isPlaying) R.string.rctv_player_pause else R.string.rctv_player_play),
                    onClick = {
                        onEvent(PlayerEvent.OnPlayPause)
                        onResetHideTimer()
                    },
                    onFocused = onResetHideTimer,
                    modifier = upToBar
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                LiveCircleButton(
                    label = recordLabel,
                    onClick = onRecord,
                    onLongClick = priority?.toggle,
                    onFocused = onResetHideTimer,
                    modifier = upToBar
                ) {
                    LiveRecordIcon(recordLook)
                }
                Spacer(modifier = Modifier.width(8.dp))
                LiveCircleButton(
                    label = stringResource(R.string.rctv_player_quality),
                    selected = panelOpen && shownTab == LiveTab.QUALITY,
                    onClick = { openPanelFor(LiveTab.QUALITY) },
                    modifier = tabModifier(LiveTab.QUALITY)
                ) {
                    Text(
                        text = "HD",
                        fontFamily = RctvDesign.BodyFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .border(1.6.dp, androidx.tv.material3.LocalContentColor.current, RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                LiveCircleButton(
                    label = stringResource(R.string.rctv_player_subtitles_audio),
                    selected = panelOpen && shownTab == LiveTab.CAPTIONS,
                    onClick = { openPanelFor(LiveTab.CAPTIONS) },
                    modifier = tabModifier(LiveTab.CAPTIONS)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ClosedCaptionOutlined,
                        contentDescription = stringResource(R.string.cd_subtitles),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                LiveCircleButton(
                    label = stringResource(R.string.rctv_player_info),
                    selected = panelOpen && shownTab == LiveTab.INFO,
                    onClick = { openPanelFor(LiveTab.INFO) },
                    modifier = tabModifier(LiveTab.INFO)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.InfoOutlined,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .width(1.dp)
                        .height(26.dp)
                        .background(Color.White.copy(alpha = 0.35f))
                )
                // RCTV Key Plays (owner, 23 Dec 2026): catching up, the button to leave the plays (in
                // Go to Live's place, only while they're watched).
                val exitKeyPlays = dvr?.onExitKeyPlays
                if (exitKeyPlays != null) {
                    DvrKeyPlaysExitButton(onClick = exitKeyPlays, modifier = upToBar)
                    Spacer(modifier = Modifier.width(10.dp))
                } else if (dvr != null && dvr.isBehind(atMs) && !dvr.finished) {
                    // RCTV (owner, 28 Dec 2026): behind live on a channel being recorded or with Catch
                    // Up, back to live in one press; never live, never in a whole recording.
                    LiveGoLivePill(onClick = dvr.onGoLive, modifier = upToBar)
                    Spacer(modifier = Modifier.width(10.dp))
                }
                LiveTextTab(
                    label = stringResource(R.string.player_live_networks),
                    selected = panelOpen && shownTab == LiveTab.NETWORKS,
                    onClick = { openPanelFor(LiveTab.NETWORKS) },
                    modifier = tabModifier(LiveTab.NETWORKS)
                )
                // RCTV (owner: Altitude showed a talk show while its guide said Kings at Nuggets):
                // a game opened from Sports, one press and its next channel showing it opens.
                if (uiState.liveGameHasOtherChannel) {
                    LiveTextTab(
                        label = stringResource(R.string.player_live_not_the_game),
                        selected = false,
                        onClick = {
                            onEvent(PlayerEvent.OnNotTheGame)
                            onHideControls()
                        },
                        modifier = upToBar.onFocusChanged { if (it.isFocused) onResetHideTimer() }
                    )
                }
                if (hasCatchUp) {
                    LiveTextTab(
                        label = stringResource(R.string.player_live_catch_up),
                        selected = panelOpen && shownTab == LiveTab.CATCH_UP,
                        onClick = { openPanelFor(LiveTab.CATCH_UP) },
                        modifier = tabModifier(LiveTab.CATCH_UP)
                    )
                }
                if (seriesMatch != null || isShow) {
                    LiveTextTab(
                        label = stringResource(R.string.player_live_episodes),
                        selected = panelOpen && shownTab == LiveTab.EPISODES,
                        onClick = { openPanelFor(LiveTab.EPISODES) },
                        modifier = tabModifier(LiveTab.EPISODES)
                    )
                }
                // RCTV (owner): always the last.
                LiveTextTab(
                    label = stringResource(R.string.player_live_more_to_watch),
                    selected = panelOpen && shownTab == LiveTab.MORE_TO_WATCH,
                    onClick = { openPanelFor(LiveTab.MORE_TO_WATCH) },
                    modifier = tabModifier(LiveTab.MORE_TO_WATCH)
                )
            }

            // The chosen option's row.
            if (panelOpen) {
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                ) {
                    when (shownTab) {
                    LiveTab.EPISODES -> if (isShow) ShowEpisodesRow(
                        items = showEpisodes,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer,
                        onPlayRecording = { recording ->
                            onHideControls()
                            onPlayRecording(recording)
                        },
                        onGoLive = {
                            onHideControls()
                            dvr?.onGoLive?.invoke()
                        },
                        onHideControls = onHideControls
                    ) else EpisodesContent(
                        state = episodesState,
                        fallbackArt = seriesMatch?.backdrop,
                        entry = contentEntry,
                        seasonModifier = upToTab,
                        onFocused = onResetHideTimer,
                        onSelectSeason = liveViewModel::selectSeason,
                        onChoose = { episode -> seriesMatch?.let { onOpenEpisode(it, episode) } }
                    )
                    LiveTab.CATCH_UP -> CatchUpRow(
                        channel = channel,
                        state = catchUpState,
                        nowMs = nowMs,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer,
                        onChoose = { program -> channel?.let { onPlayCatchUp(it, program) } }
                    )
                    LiveTab.MORE_TO_WATCH -> MoreToWatchRow(
                        items = moreState.items,
                        channels = moreState.channels,
                        guide = guide,
                        nowMs = nowMs,
                        isLoading = moreState.isLoading || programState.isLoading,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer,
                        onChoose = onOpenMoreToWatch,
                        onChooseChannel = { chosen ->
                            when {
                                chosen.id != channel?.id -> onPlayChannel(chosen)
                                dvr != null && dvr.finished -> dvr.onGoLive()
                                else -> onHideControls()
                            }
                        }
                    )
                    LiveTab.NETWORKS -> NetworksRow(
                        guide = guide,
                        // RCTV (owner, 25 Dec 2026: "no me vas a poner playing en ABC... eso no está
                        // playing en ABC. Eso ya estaba"): a whole recording: every channel stays, none
                        // "Playing"; its own channel chosen plays that channel live.
                        current = channel.takeIf { dvr?.finished != true },
                        recentIds = recentIds,
                        nowMs = nowMs,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer,
                        onChoose = { chosen ->
                            when {
                                chosen.id != channel?.id -> onPlayChannel(chosen)
                                dvr != null && dvr.finished -> dvr.onGoLive()
                                else -> onHideControls()
                            }
                        }
                    )
                    LiveTab.INFO -> LibraryCard(
                        channel = channel,
                        program = program,
                        state = programState,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer,
                        // RCTV (owner, 28 Dec 2026): the very same as the record button, and its look.
                        addLabel = recordLabel,
                        addIcon = { LiveRecordIcon(recordLook, size = 14.dp) },
                        onAdd = onRecord,
                        onMoreInfo = onOpenTitle,
                        onReportProblem = onReportProblem
                    )
                    LiveTab.CAPTIONS -> CaptionsAudioPanel(
                        uiState = uiState,
                        gameLanguage = gameLanguage,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer,
                        onEvent = onEvent
                    )
                    LiveTab.QUALITY -> OptionsRow(
                        options = buildList {
                            val autoLabel = stringResource(R.string.player_live_quality_auto)
                            // RCTV (owner: "versión 1, versión 2, versión 3, versión 4… para que la
                            // gente manualmente pueda coger la versión"): a game opened from Sports
                            // lists every channel showing it, in the order they're tried (Version 1
                            // the one that opened by itself), never their names (his choice). Auto
                            // turns among them by itself; one picked that then can't play turns to
                            // the next by itself too. Each one's own copies (4K, 1080p) stay automatic.
                            if (uiState.liveGameVersions > 1) {
                                val playingVersion = uiState.liveGameVersionPlaying
                                val picked = uiState.liveGameVersionPicked
                                add(
                                    LiveOption(
                                        glyph = "A",
                                        label = playingVersion
                                            ?.takeIf { !picked }
                                            ?.let { "$autoLabel (${stringResource(R.string.player_live_quality_version, it + 1)})" }
                                            ?: autoLabel,
                                        checked = !picked
                                    ) { onPlayGameVersion(null) }
                                )
                                repeat(uiState.liveGameVersions) { index ->
                                    add(
                                        LiveOption(
                                            glyph = "HD",
                                            label = stringResource(R.string.player_live_quality_version, index + 1),
                                            checked = picked && playingVersion == index
                                        ) { onPlayGameVersion(index) }
                                    )
                                }
                                return@buildList
                            }
                            // RCTV (owner, as YouTube TV): a channel the provider has in more than one
                            // quality (4K, 1080p...) shows them all; Auto plays the version that has
                            // stopped least on this TV (the Guide's, unless another clearly does
                            // better) and turns to another by itself when it fails.
                            val playingUrl = uiState.currentStreamUrl
                            val versions = playingUrl?.let { com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.of(it) }.orEmpty()
                            if (playingUrl != null && versions.size > 1) {
                                val autoUrl = com.nuvio.tv.ui.screens.livetv.LiveVersionScores.pick(
                                    androidx.compose.ui.platform.LocalContext.current,
                                    versions.first(),
                                    opening = false
                                )
                                val pickedByHand = chosenVersion != null && chosenVersion == playingUrl
                                add(
                                    LiveOption(
                                        glyph = "A",
                                        label = uiState.playingVideoHeight
                                            ?.takeIf { !pickedByHand }
                                            ?.let { "$autoLabel (${versionLabel(it)})" } ?: autoLabel,
                                        checked = !pickedByHand
                                    ) {
                                        chosenVersion = null
                                        onPlayVersion(autoUrl)
                                    }
                                )
                                val withHeights = versions
                                    .map { url -> url to com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions.heightOf(url) }
                                    .sortedByDescending { (_, height) -> height ?: 0 }
                                val seen = mutableMapOf<Int, Int>()
                                withHeights.forEachIndexed { index, (url, height) ->
                                        // Two versions in the same quality read "1080p", "1080p (2)".
                                        val repeat = height?.let { h -> ((seen[h] ?: 0) + 1).also { seen[h] = it } } ?: 1
                                        add(
                                            LiveOption(
                                                glyph = when {
                                                    height == null -> "HD"
                                                    height >= 2160 -> "4K"
                                                    height >= 720 -> "HD"
                                                    else -> "SD"
                                                },
                                                label = height?.let { versionLabel(it) + if (repeat > 1) " ($repeat)" else "" }
                                                    ?: stringResource(R.string.player_live_quality_version, index + 1),
                                                checked = pickedByHand && url == playingUrl
                                            ) {
                                                chosenVersion = url
                                                onPlayVersion(url)
                                            }
                                        )
                                    }
                                return@buildList
                            }
                            add(
                                LiveOption(
                                    glyph = "A",
                                    label = uiState.playingVideoHeight
                                        ?.takeIf { uiState.selectedVideoHeight == null }
                                        ?.let { "$autoLabel ($it" + "p)" } ?: autoLabel,
                                    checked = uiState.selectedVideoHeight == null
                                ) { onEvent(PlayerEvent.OnSelectVideoQuality(null)) }
                            )
                            uiState.videoQualities.forEach { quality ->
                                add(
                                    LiveOption(
                                        glyph = if (quality.height >= 720) "HD" else "SD",
                                        label = qualityLabel(quality),
                                        checked = uiState.selectedVideoHeight == quality.height
                                    ) { onEvent(PlayerEvent.OnSelectVideoQuality(quality.height)) }
                                )
                            }
                        } + playerChoices,
                        entry = contentEntry,
                        itemModifier = upToTab,
                        onFocused = onResetHideTimer
                    )
                    }
                }
            }
        }

        // RCTV (owner's design, 28 Dec 2026): "Stop Recording?" over the dimmed player.
        stopAsk?.let { recording ->
            LivePlayerDialog(
                title = stringResource(R.string.rctv_player_stop_title),
                body = stringResource(R.string.rctv_player_stop_body, titleText),
                icon = { LiveRecordIcon(LiveRecordLook.RECORDING, size = 30.dp, tint = Color.White) },
                choices = listOf(
                    LiveDialogChoice(stringResource(R.string.rctv_player_keep_recording), LiveDialogTone.PRIMARY) {
                        stopAsk = null
                    },
                    LiveDialogChoice(stringResource(R.string.rctv_player_stop_recording), LiveDialogTone.DANGER) {
                        stopAsk = null
                        liveViewModel.stopRecording(recording)
                    },
                    LiveDialogChoice(stringResource(R.string.rctv_player_stop_and_remove), LiveDialogTone.DANGER) {
                        stopAsk = null
                        liveViewModel.stopAndRemove(recording, channel, program, game)
                    }
                ),
                onDismiss = { stopAsk = null }
            )
        }
        // A game: only this one, or every game of either team (My Teams records them).
        gameAsk?.let { found ->
            val playing = channel
            val name = found.name.ifBlank { "${found.awayTeamName} vs ${found.homeTeamName}" }
            LivePlayerDialog(
                title = stringResource(R.string.rctv_player_record_game_title, name),
                body = null,
                icon = { LiveRecordIcon(LiveRecordLook.RECORD, size = 30.dp, tint = Color.White) },
                choices = listOfNotNull(
                    LiveDialogChoice(stringResource(R.string.rctv_player_record_only_this), LiveDialogTone.PRIMARY) {
                        gameAsk = null
                        if (playing != null) liveViewModel.recordGame(playing, found, program, teamId = null)
                    },
                    found.awayTeamId?.let { teamId ->
                        LiveDialogChoice(stringResource(R.string.rctv_player_record_team, found.awayTeamName), LiveDialogTone.PLAIN) {
                            gameAsk = null
                            if (playing != null) liveViewModel.recordGame(playing, found, program, teamId)
                        }
                    },
                    found.homeTeamId?.let { teamId ->
                        LiveDialogChoice(stringResource(R.string.rctv_player_record_team, found.homeTeamName), LiveDialogTone.PLAIN) {
                            gameAsk = null
                            if (playing != null) liveViewModel.recordGame(playing, found, program, teamId)
                        }
                    }
                ),
                onDismiss = { gameAsk = null }
            )
        }
        // A series: "Add to Library" or "Add to Library + Record new episodes".
        if (seriesAsk) {
            val name = programState.match?.name ?: titleText
            LivePlayerDialog(
                title = stringResource(R.string.rctv_player_series_title, name),
                body = null,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                },
                choices = listOf(
                    LiveDialogChoice(stringResource(R.string.rctv_player_series_add), LiveDialogTone.PRIMARY) {
                        seriesAsk = false
                        liveViewModel.addSeries(recordNew = false)
                    },
                    LiveDialogChoice(stringResource(R.string.rctv_player_series_add_record), LiveDialogTone.PLAIN) {
                        seriesAsk = false
                        liveViewModel.addSeries(recordNew = true)
                    }
                ),
                onDismiss = { seriesAsk = false }
            )
        }
    }
}

/** The red LIVE badge. */
@Composable
private fun LiveBadge(large: Boolean = false) {
    Text(
        text = stringResource(R.string.player_live_badge),
        color = Color.White,
        fontFamily = RctvDesign.BodyFont,
        fontSize = if (large) 13.sp else 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = if (large) 0.6.sp else 0.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(if (large) 5.dp else 3.dp))
            .background(LiveRed)
            .padding(horizontal = if (large) 9.dp else 5.dp, vertical = if (large) 3.dp else 1.dp)
    )
}

/**
 * How far along the program on now is (the player's accent bar), with its start and end times; the
 * whole bar when the guide has nothing for the channel. RCTV (as YouTube TV): it can be selected:
 * it grows, with a white dot where the channel is now.
 */
@Composable
private fun LiveTimeline(
    program: EpgProgram?,
    nowMs: Long,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    /** RCTV (owner, the DVR): a recorded channel: [atMs] is where it plays (or was moved to). */
    dvr: LiveDvrUi? = null,
    atMs: Long = nowMs
) {
    val accent = NuvioTheme.palette.accentBrush()
    var focused by remember { mutableStateOf(false) }
    // RCTV (owner, the DVR): the playhead where it plays; the part recorded so far (up to live)
    // shows lighter after it, as YouTube TV's.
    // RCTV (owner, 25 Dec 2026): a whole recording: the timeline is the recording, start to end.
    val whole = dvr?.finished == true
    val progress = if (whole && dvr != null) dvr.recordingFraction(atMs) else program?.let { p ->
        if (dvr == null) p.progressAt(nowMs)
        else ((atMs - p.startMs).toFloat() / (p.endMs - p.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    } ?: 1f
    val recordedUpTo = program?.takeIf { dvr != null && !whole }?.let { p ->
        ((nowMs - p.startMs).toFloat() / (p.endMs - p.startMs).coerceAtLeast(1L)).coerceIn(progress, 1f)
    }
    // RCTV (owner's design, 28 Dec 2026): its start at the left, its end at the right, the part
    // watched in white with a round white knob where it plays.
    val timeStyle = androidx.compose.ui.text.TextStyle(
        color = Color.White,
        fontFamily = RctvDesign.BodyFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusable()
    ) {
        val startLabel = when {
            whole && dvr != null -> dvrLengthLabel(atMs - dvr.recordingStartMs)
            program != null -> dvrClockLabel(program.startMs)
            else -> null
        }
        if (startLabel != null) {
            Text(text = startLabel, style = timeStyle)
            Spacer(modifier = Modifier.width(14.dp))
        }
        BoxWithConstraints(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .height(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (focused) 6.dp else 4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = if (focused) 0.32f else 0.24f))
            ) {
                if (recordedUpTo != null && recordedUpTo > progress) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(recordedUpTo)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.5f))
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White)
                )
            }
            val knob = if (focused) 18.dp else 13.dp
            Box(
                modifier = Modifier
                    .offset(x = (maxWidth * progress - knob / 2).coerceAtLeast(0.dp))
                    .size(knob)
                    .rctvGlow(focused, knob / 2)
                    .clip(CircleShape)
                    .background(Color.White)
            )
            // RCTV Cloud DVR (owner: "el thumbnail como el Seekr que tenemos en las películas"): moving
            // the timeline through the account's recording: the picture of that moment over the dot,
            // with its clock time, as the movies' timeline.
            val picture = dvr?.picture
            if (dvr?.previewMs != null && picture != null) {
                SeekPreviewWindow(
                    preview = SeekPreviewUi(
                        positionMs = 0L,
                        image = picture,
                        showsPictures = true,
                        label = if (whole && dvr != null) dvrLengthLabel(atMs - dvr.recordingStartMs) else dvrClockLabel(atMs)
                    ),
                    fraction = progress,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
        val endLabel = when {
            // A whole recording: how long it is.
            whole && dvr != null -> dvrLengthLabel(dvr.recordingEndMs - dvr.recordingStartMs)
            // RCTV (owner, the DVR): the time there and how far behind live ("9:14 PM · −12:30").
            dvr != null && (dvr.previewMs != null || dvr.isBehind(atMs)) -> dvrPositionLabel(atMs, nowMs)
            program != null -> dvrClockLabel(program.endMs)
            else -> null
        }
        if (endLabel != null) {
            Spacer(modifier = Modifier.width(14.dp))
            Text(text = endLabel, style = timeStyle)
        }
    }
}

/**
 * An option in text ("Networks"), his design: royal pill with a glowing border when the remote is on
 * it, a white line under it when its row is open.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveTextTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(42.dp)
            .onFocusChanged { focused = it.isFocused }
            .rctvGlow(focused, 21.dp),
        shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (selected) Color.White else RctvDesign.TextSoft,
            focusedContainerColor = RctvDesign.Royal,
            focusedContentColor = Color.White,
            pressedContainerColor = RctvDesign.RoyalDeep,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = CircleShape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                maxLines = 1,
                modifier = if (selected && !focused) {
                    Modifier.drawBehind {
                        val y = size.height + 4.dp.toPx()
                        drawLine(
                            color = Color.White,
                            start = androidx.compose.ui.geometry.Offset(0f, y),
                            end = androidx.compose.ui.geometry.Offset(size.width, y),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                } else {
                    Modifier
                }
            )
        }
    }
}

/**
 * RCTV (owner): More to Watch: the titles as Home's cards (their picture, their name on it); choosing
 * one opens its page. While they're picked: "Looking up…".
 */
@Composable
private fun MoreToWatchRow(
    items: List<com.nuvio.tv.domain.model.MetaPreview>,
    channels: List<LiveTvChannel>,
    guide: LiveTvPlayerSession.Guide,
    nowMs: Long,
    isLoading: Boolean,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    onChoose: (com.nuvio.tv.domain.model.MetaPreview) -> Unit,
    onChooseChannel: (LiveTvChannel) -> Unit
) {
    if (items.isEmpty() && channels.isEmpty()) {
        Text(
            text = stringResource(if (isLoading) R.string.livetv_library_looking_up else R.string.player_live_more_to_watch_empty),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        return
    }
    LazyRow(
        modifier = Modifier.bleedHorizontally(RowBleed),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        // Room above and below for a card growing on focus.
        contentPadding = PaddingValues(horizontal = RowBleed, vertical = 10.dp)
    ) {
        // RCTV (owner): on sports, the channels with games and sports on now come first.
        itemsIndexed(channels, key = { _, item -> "channel:${item.id}" }) { index, item ->
            LiveChannelCard(
                guide = guide,
                item = item,
                isPlaying = false,
                nowMs = nowMs,
                isFirst = index == 0,
                entry = entry,
                itemModifier = itemModifier,
                onFocused = onFocused,
                onChoose = onChooseChannel
            )
        }
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            com.nuvio.tv.ui.components.AppleLandscapeCard(
                item = item,
                onClick = { onChoose(item) },
                modifier = itemModifier,
                focusRequester = if (index == 0 && channels.isEmpty()) entry else null,
                onFocus = { onFocused() }
            )
        }
    }
}

/**
 * RCTV (owner): Catch Up: the programs the IPTV provider recorded on this channel, newest first, as
 * the Networks cards (the channel's logo, the day and time, the program's name). The one on now
 * says "Start over". Choosing one plays it from the recording.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CatchUpRow(
    channel: LiveTvChannel?,
    state: LivePlayerCatchUpState,
    nowMs: Long,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    onChoose: (com.nuvio.tv.domain.model.LiveCatchUpProgram) -> Unit
) {
    if (state.programs.isEmpty()) {
        Text(
            text = stringResource(if (state.isLoading) R.string.player_live_catch_up_loading else R.string.player_live_catch_up_empty),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        return
    }
    LazyRow(
        modifier = Modifier.bleedHorizontally(RowBleed),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = RowBleed, vertical = 8.dp)
    ) {
        itemsIndexed(state.programs, key = { _, item -> item.startMs }) { index, item ->
            val airing = item.isAiringAt(nowMs)
            Column(modifier = Modifier.width(176.dp)) {
                Card(
                    onClick = { onChoose(item) },
                    modifier = itemModifier
                        .then(if (index == 0) Modifier.focusRequester(entry) else Modifier)
                        .fillMaxWidth()
                        .height(99.dp)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                    shape = CardDefaults.shape(shape = RoundedCornerShape(10.dp)),
                    colors = CardDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White.copy(alpha = 0.22f)
                    ),
                    border = liveCardBorder(RoundedCornerShape(10.dp)),
                    scale = CardDefaults.scale(focusedScale = 1.04f)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!channel?.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channel?.logoUrl,
                                contentDescription = channel?.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 36.dp, vertical = 22.dp)
                            )
                        } else {
                            Text(
                                text = channel?.name.orEmpty(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(12.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (airing) stringResource(R.string.player_live_catch_up_start_over) else "${item.durationMinutes} min",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (airing) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(
                                            ((nowMs - item.startMs).toFloat() / (item.endMs - item.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
                                        )
                                        .background(NuvioTheme.palette.accentBrush())
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = com.nuvio.tv.ui.screens.sports.rememberGameName(item, channel) ?: LiveProgramLibrary.cleanTitle(item.title),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = catchUpDayLabel(item),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** "Today, 9:00 PM", "Yesterday, 9:00 PM" or "Nov 15, 9:00 PM". */
@Composable
private fun catchUpDayLabel(program: com.nuvio.tv.domain.model.LiveCatchUpProgram): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(program.startMs).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(program.startMs))
    return when (day) {
        today -> stringResource(R.string.livetv_details_today, time)
        today.minusDays(1) -> stringResource(R.string.player_live_catch_up_yesterday, time)
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(program.startMs)) + ", " + time
    }
}

/**
 * The Networks row: the channel playing (marked Playing), the recent channels, the favorites, then
 * the rest, each with what's on (its art when the guide has it), its times, how far along and
 * what's next. Only the cards on screen are built and load their images.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NetworksRow(
    guide: LiveTvPlayerSession.Guide,
    current: LiveTvChannel?,
    recentIds: List<String>,
    nowMs: Long,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    onChoose: (LiveTvChannel) -> Unit
) {
    val channels = remember(guide.channels, guide.customChannelIds, current?.id, recentIds) {
        networksOrder(guide.channels, current?.id, recentIds, guide.customChannelIds)
    }
    LazyRow(
        modifier = Modifier.bleedHorizontally(RowBleed),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = RowBleed, vertical = 8.dp)
    ) {
        itemsIndexed(channels, key = { _, item -> item.id }) { index, item ->
            LiveChannelCard(
                guide = guide,
                item = item,
                isPlaying = item.id == current?.id,
                nowMs = nowMs,
                isFirst = index == 0,
                entry = entry,
                itemModifier = itemModifier,
                onFocused = onFocused,
                onChoose = onChoose
            )
        }
    }
}

/**
 * A channel's card (the Networks row's, and More to Watch's channels): what's on, darkened, with the
 * channel's logo, LIVE, its progress; its name and what's next under it.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveChannelCard(
    guide: LiveTvPlayerSession.Guide,
    item: LiveTvChannel,
    isPlaying: Boolean,
    nowMs: Long,
    isFirst: Boolean,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    onChoose: (LiveTvChannel) -> Unit
) {
    val onNow = guide.programAt(item, nowMs)
    val next = remember(item.id, guide.epgByChannel, onNow?.endMs ?: (nowMs / 60_000L)) {
        guide.programsOf(item).firstOrNull { it.startMs >= (onNow?.endMs ?: nowMs) }
    }
    // RCTV (owner, 16 Dec: "los backdrops aquí… como YouTube TV"): the program's picture, as on
    // Home's live cards: TMDB's (with the show's title) first, else the guide's own picture.
    val art = com.nuvio.tv.ui.components.rememberProgramPicture(onNow)
    // RCTV (owner, 1 Jan 2027): a game by its two teams.
    val onNowGame = com.nuvio.tv.ui.screens.sports.rememberGameName(onNow, item)
    Column(modifier = Modifier.width(176.dp)) {
        Card(
            onClick = { onChoose(item) },
            modifier = itemModifier
                .then(if (isFirst) Modifier.focusRequester(entry) else Modifier)
                .fillMaxWidth()
                .height(99.dp)
                .onFocusChanged { if (it.isFocused) onFocused() },
            shape = CardDefaults.shape(shape = RoundedCornerShape(10.dp)),
            colors = CardDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.14f),
                focusedContainerColor = Color.White.copy(alpha = 0.22f)
            ),
            border = liveCardBorder(RoundedCornerShape(10.dp)),
            scale = CardDefaults.scale(focusedScale = 1.04f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (art != null) {
                    // What's on, darkened, with the channel's logo in the corner.
                    AsyncImage(
                        model = art,
                        contentDescription = onNow?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                    )
                    if (!item.logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.logoUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .height(20.dp)
                                .widthIn(max = 64.dp)
                        )
                    }
                } else if (!item.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.logoUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 36.dp, vertical = 22.dp)
                    )
                } else {
                    Text(
                        text = item.name,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(12.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 8.dp)
                ) { LiveBadge() }
                if (isPlaying) {
                    // RCTV: the channel on now, as YouTube TV.
                    Text(
                        text = stringResource(R.string.rctv_player_watching),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(RctvDesign.Royal, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (onNow != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(onNow.progressAt(nowMs))
                                .background(Color.White)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = onNow?.let { onNowGame ?: LiveProgramLibrary.cleanTitle(it.title) } ?: item.name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = if (next != null && onNowGame == null) 1 else 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            // RCTV (owner's design): "CBS • 1:00 PM – 2:00 PM".
            text = listOfNotNull(item.name, onNow?.let { timeRange(it) }).joinToString(" • "),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (next != null) {
            Text(
                text = stringResource(
                    R.string.player_live_next_program,
                    com.nuvio.tv.ui.screens.sports.rememberGameName(next, item) ?: LiveProgramLibrary.cleanTitle(next.title)
                ),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** ✓: the program's card (TMDB artwork, when and what), with Add to library and More info. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibraryCard(
    channel: LiveTvChannel?,
    program: EpgProgram?,
    state: LivePlayerProgramState,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    /** RCTV (owner, 28 Dec 2026): the record button's own words and look ("Add to Library", "Recording"…). */
    addLabel: String,
    addIcon: @Composable () -> Unit,
    onAdd: () -> Unit,
    onMoreInfo: (LiveProgramMatch) -> Unit,
    onReportProblem: (() -> Unit)? = null
) {
    val match = state.match
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .width(192.dp)
                .height(108.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            val image = match?.backdrop ?: program?.imageUrl?.takeIf { it.isNotBlank() }
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = match?.name ?: program?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!channel?.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel?.logoUrl,
                    contentDescription = channel?.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = match?.name ?: program?.let { com.nuvio.tv.ui.screens.sports.rememberGameName(it, channel) ?: LiveProgramLibrary.cleanTitle(it.title) } ?: channel?.name.orEmpty(),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (program != null) {
                val details = listOfNotNull(
                    program.subtitle?.takeIf { it.isNotBlank() },
                    match?.year?.takeIf { match.isMovie }?.toString(),
                    program.category?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(text = details, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(text = timeRange(program), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1)
            }
            val description = program?.description?.takeIf { it.isNotBlank() } ?: match?.overview
            if (!description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(
            modifier = Modifier.width(190.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // RCTV (owner, 28 Dec 2026): "Add to Library" does exactly what the record button does, and
            // always looks the same as it.
            LivePillButton(
                label = addLabel,
                leading = addIcon,
                onClick = onAdd,
                enabled = !state.isAdding,
                modifier = itemModifier
                    .focusRequester(entry)
                    .onFocusChanged { if (it.isFocused) onFocused() }
            )
            if (match != null) {
                LivePillButton(
                    label = stringResource(R.string.player_live_more_info),
                    icon = Icons.Default.Info,
                    onClick = { onMoreInfo(match) },
                    modifier = itemModifier.onFocusChanged { if (it.isFocused) onFocused() }
                )
            }
            if (onReportProblem != null) {
                LivePillButton(
                    label = stringResource(R.string.bug_report_title),
                    icon = Icons.Default.BugReport,
                    onClick = onReportProblem,
                    modifier = itemModifier.onFocusChanged { if (it.isFocused) onFocused() }
                )
            }
        }
    }
}

/** A rounded button of the ⓘ card (his design: glass, royal with a glow when the remote is on it). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LivePillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(19.dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .onFocusChanged { focused = it.isFocused }
            .rctvGlow(focused, 19.dp),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.8f),
            contentColor = Color.White,
            focusedContainerColor = RctvDesign.Royal,
            focusedContentColor = Color.White,
            pressedContainerColor = RctvDesign.RoyalDeep,
            pressedContentColor = Color.White,
            disabledContainerColor = RctvDesign.Glass.copy(alpha = 0.5f),
            disabledContentColor = Color.White.copy(alpha = 0.6f)
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leading != null) {
                Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) { leading() }
                Spacer(modifier = Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Room at a row's ends for its focused card (a bit bigger, with its white border). */
private val RowBleed = 14.dp

/**
 * Lets a row reach [bleed] past its sides while its first card stays lined up with the tabs: a
 * row cuts off what's outside it, so a focused card at either end (bigger, with its border) would
 * be cut. With the row's own padding of [bleed] at both ends, it shows whole.
 */
private fun Modifier.bleedHorizontally(bleed: Dp): Modifier = layout { measurable, constraints ->
    val extra = bleed.roundToPx()
    val wider = if (constraints.hasBoundedWidth) constraints.copy(maxWidth = constraints.maxWidth + extra * 2) else constraints
    val placeable = measurable.measure(wider)
    val width = (placeable.width - extra * 2).coerceIn(constraints.minWidth, constraints.maxWidth)
    layout(width, placeable.height) { placeable.place(-extra, 0) }
}

/** A choice in an options row (captions, quality, more): an icon or a glyph ("CC", "HD"), a check when chosen. */
private data class LiveOption(
    val icon: ImageVector? = null,
    val glyph: String? = null,
    val label: String,
    val detail: String? = null,
    val checked: Boolean = false,
    val onClick: () -> Unit
)

/** A row of square option cards with their names under them (as on YouTube TV). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OptionsRow(
    options: List<LiveOption>,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit
) {
    LazyRow(
        modifier = Modifier.bleedHorizontally(RowBleed),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = RowBleed, vertical = 8.dp)
    ) {
        itemsIndexed(options) { index, option ->
            Column(
                modifier = Modifier.width(108.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Card(
                    onClick = option.onClick,
                    modifier = itemModifier
                        .then(if (index == 0) Modifier.focusRequester(entry) else Modifier)
                        .fillMaxWidth()
                        .height(86.dp)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                    shape = CardDefaults.shape(shape = RoundedCornerShape(10.dp)),
                    colors = CardDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White.copy(alpha = 0.26f)
                    ),
                    border = liveCardBorder(RoundedCornerShape(10.dp)),
                    scale = CardDefaults.scale(focusedScale = 1.05f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        when {
                            option.glyph != null -> Text(
                                text = option.glyph,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .border(1.5.dp, Color.White, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                            option.icon != null -> Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        if (option.checked) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        } else if (option.detail != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = option.detail,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = option.label,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Episodes: the series' seasons (focusing one shows its episodes) and the episodes, the one airing
 * now marked LIVE. Choosing an episode opens the series' page on it.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodesContent(
    state: LivePlayerEpisodesState,
    fallbackArt: String?,
    entry: FocusRequester,
    seasonModifier: Modifier,
    onFocused: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onChoose: (LiveEpisode) -> Unit
) {
    if (state.isLoading || state.seasons.isEmpty()) {
        Text(
            text = stringResource(if (state.isLoading) R.string.livetv_library_looking_up else R.string.player_live_no_episodes),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        return
    }
    val listState = rememberLazyListState()
    val airing = state.airing
    // RCTV (owner's rule, as YouTube TV): going into Episodes lands on the episode airing now,
    // marked "Playing", when it's in the season shown.
    val airingIndex = remember(state.episodes, airing) {
        if (airing == null) -1 else state.episodes.indexOfFirst { it.season == airing.season && it.episode == airing.episode }
    }
    val airingInView by remember(listState, airingIndex) {
        androidx.compose.runtime.derivedStateOf {
            airingIndex >= 0 && listState.layoutInfo.visibleItemsInfo.any { it.index == airingIndex }
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        // The seasons (all of them composed, so the chosen one can always take focus).
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.seasons.forEach { season ->
                val selected = season.number == state.selectedSeason
                val label = season.name ?: stringResource(R.string.player_live_season, season.number)
                Surface(
                    onClick = { onSelectSeason(season.number) },
                    modifier = seasonModifier
                        // RCTV: the airing episode takes focus first when it's in view (below).
                        .then(if (selected && !airingInView) Modifier.focusRequester(entry) else Modifier)
                        .height(28.dp)
                        .onFocusChanged {
                            if (it.isFocused) {
                                onFocused()
                                onSelectSeason(season.number)
                            }
                        },
                    shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (selected) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f),
                        contentColor = Color.White,
                        focusedContainerColor = Color.White,
                        focusedContentColor = Color.Black
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // The episode airing now in view.
        LaunchedEffect(state.episodes, airing) {
            if (airing == null) return@LaunchedEffect
            val index = state.episodes.indexOfFirst { it.season == airing.season && it.episode == airing.episode }
            if (index >= 0) runCatching { listState.scrollToItem((index - 1).coerceAtLeast(0)) }
        }
        if (state.isLoadingEpisodes) {
            Text(
                text = stringResource(R.string.livetv_library_looking_up),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        LazyRow(
            state = listState,
            modifier = Modifier.bleedHorizontally(RowBleed),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(horizontal = RowBleed, vertical = 6.dp)
        ) {
            itemsIndexed(state.episodes, key = { _, item -> "${item.season}:${item.episode}" }) { index, episode ->
                val isAiring = airing != null && airing.season == episode.season && airing.episode == episode.episode
                Column(modifier = Modifier.width(176.dp)) {
                    Card(
                        onClick = { onChoose(episode) },
                        modifier = Modifier
                            .then(if (index == airingIndex && airingInView) Modifier.focusRequester(entry) else Modifier)
                            .fillMaxWidth()
                            .height(99.dp)
                            .onFocusChanged { if (it.isFocused) onFocused() },
                        shape = CardDefaults.shape(shape = RoundedCornerShape(10.dp)),
                        colors = CardDefaults.colors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            focusedContainerColor = Color.White.copy(alpha = 0.22f)
                        ),
                        border = liveCardBorder(RoundedCornerShape(10.dp)),
                        scale = CardDefaults.scale(focusedScale = 1.04f)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val image = episode.still ?: fallbackArt
                            if (image != null) {
                                AsyncImage(
                                    model = image,
                                    contentDescription = episode.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (isAiring) {
                                // RCTV: "Playing" on the episode on now, as YouTube TV.
                                Text(
                                    text = stringResource(R.string.rctv_player_watching),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 8.dp, bottom = 8.dp)
                                ) { LiveBadge() }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = stringResource(R.string.player_live_episode_code, episode.episode) +
                            (episode.name?.let { " · $it" } ?: ""),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    episode.airDate?.let { date ->
                        // RCTV (owner): when it aired, under its name ("Aired: November 17, 2026").
                        val shown = runCatching { com.nuvio.tv.ui.screens.detail.formatReleaseDate(date) }
                            .getOrNull()?.takeIf { it.isNotBlank() } ?: date
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.episodes_aired_on, shown),
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** "1080p60", "720p", "480p". */
/** RCTV: "4K" for 2160 lines and up, else "1080p". */
private fun versionLabel(height: Int): String = if (height >= 2160) "4K" else "${height}p"

private fun qualityLabel(quality: VideoQualityOption): String =
    "${quality.height}p" + if (quality.frameRate >= 49f) "60" else ""

/** "12:00 PM – 6:30 PM". */
private fun timeRange(program: EpgProgram): String {
    val format = SimpleDateFormat("h:mm a", Locale.getDefault())
    return "${format.format(Date(program.startMs))} – ${format.format(Date(program.endMs))}"
}

/** "Today, 12:02 PM – 3:25 PM" (or "Tomorrow, …", or the date). */
@Composable
private fun airingLabel(program: EpgProgram): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(program.startMs).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val range = timeRange(program)
    return when (day) {
        today -> stringResource(R.string.livetv_details_today, range)
        today.plusDays(1) -> stringResource(R.string.livetv_details_tomorrow, range)
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(program.startMs)) + ", " + range
    }
}

/** RCTV (owner, the DVR): the channel's recordings are asked for once the controls stayed this long. */
private const val CATCH_UP_AFTER_CONTROLS_MS = 2_000L

/** RCTV: going back on the timeline, a game's name still shows from this long before its start (its pregame). */
private const val GAME_TITLE_EARLY_MS = 30L * 60 * 1000

/** A title longer than this is drawn a little smaller, so it's whole. */
private const val LONG_TITLE_CHARS = 32

/**
 * RCTV (owner, 17 Dec 2026: "en Episodes, cuando un show se está grabando, ahí vas a poner los shows
 * grabados, diciembre 14, 15, 16, y después los que vienen, 17, 18, 19… upcoming, como YouTube TV"):
 * a TV show's episodes in the live player: the account's recordings of it (oldest first), then its
 * next airings on this channel in the Guide (on now, then coming).
 */
internal sealed interface LiveShowEpisode {
    val startMs: Long

    data class Recorded(val recording: com.nuvio.tv.data.dvr.DvrRecording, val playing: Boolean) : LiveShowEpisode {
        override val startMs: Long get() = recording.startMs
    }

    data class Upcoming(val program: EpgProgram, val onNow: Boolean, val willRecord: Boolean) : LiveShowEpisode {
        override val startMs: Long get() = program.startMs
    }
}

/** [program]'s show on [channel]: its recordings, then its airings still to come (null: nothing). */
internal fun liveShowEpisodes(
    channel: LiveTvChannel,
    program: EpgProgram,
    guide: com.nuvio.tv.data.livetv.LiveTvPlayerSession.Guide,
    recordings: List<com.nuvio.tv.data.dvr.DvrRecording>,
    playingRecordingId: String?,
    nowMs: Long
): List<LiveShowEpisode> {
    fun keyOf(title: String) = com.nuvio.tv.data.livetv.LiveProgramLibrary.cleanTitle(title).lowercase(Locale.ROOT).trim()
    val key = keyOf(program.title)
    if (key.isEmpty()) return emptyList()
    val playing = recordings.firstOrNull { it.id == playingRecordingId }
    val rule = playing?.ruleId
        ?: recordings.firstOrNull { it.ruleId != null && (keyOf(it.ruleTitle) == key || keyOf(it.title) == key) }?.ruleId
    fun sameShow(r: com.nuvio.tv.data.dvr.DvrRecording): Boolean =
        (rule != null && r.ruleId == rule) || keyOf(r.title) == key || (r.ruleTitle.isNotBlank() && keyOf(r.ruleTitle) == key)
    val recorded = recordings.filter { it.playable && sameShow(it) }.sortedBy { it.startMs }
    val scheduled = recordings.filter { it.status == com.nuvio.tv.data.dvr.DvrStatus.SCHEDULED && sameShow(it) }
    val near = 10L * 60 * 1000
    val upcoming = guide.epgByChannel[channel.epgChannelId ?: channel.id].orEmpty()
        .filter { it.endMs > nowMs && keyOf(it.title) == key }
        .filter { airing -> recorded.none { kotlin.math.abs(it.startMs - airing.startMs) < near } }
        .sortedBy { it.startMs }
        .take(UPCOMING_EPISODES_MAX)
        .map { airing ->
            LiveShowEpisode.Upcoming(
                program = airing,
                onNow = airing.startMs <= nowMs,
                willRecord = scheduled.any { kotlin.math.abs(it.startMs - airing.startMs) < near } ||
                    (rule != null && airing.isNew)
            )
        }
    return recorded.map { LiveShowEpisode.Recorded(it, it.id == playingRecordingId) } + upcoming
}

/** "Wed, Dec 17". */
private fun showEpisodeDay(startMs: Long): String =
    SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(startMs))

/**
 * The show's episodes ([liveShowEpisodes]): a recorded one plays here (from where this profile left
 * it), the one playing is marked; the one on now goes live; one still to come says when, and whether
 * it will be recorded.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ShowEpisodesRow(
    items: List<LiveShowEpisode>,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    onPlayRecording: (com.nuvio.tv.data.dvr.DvrRecording) -> Unit,
    onGoLive: () -> Unit,
    onHideControls: () -> Unit
) {
    if (items.isEmpty()) {
        Text(
            text = stringResource(R.string.player_live_no_episodes),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        return
    }
    val listState = rememberLazyListState()
    // Going in lands on the one playing, else the one on now, else the next to come.
    val startIndex = remember(items) {
        items.indexOfFirst { it is LiveShowEpisode.Recorded && it.playing }.takeIf { it >= 0 }
            ?: items.indexOfFirst { it is LiveShowEpisode.Upcoming }.takeIf { it >= 0 }
            ?: (items.size - 1)
    }
    LaunchedEffect(startIndex) { runCatching { listState.scrollToItem((startIndex - 1).coerceAtLeast(0)) } }
    LazyRow(
        state = listState,
        modifier = Modifier.bleedHorizontally(RowBleed),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(horizontal = RowBleed, vertical = 6.dp)
    ) {
        itemsIndexed(items, key = { _, item ->
            when (item) {
                is LiveShowEpisode.Recorded -> "r:" + item.recording.id
                is LiveShowEpisode.Upcoming -> "u:" + item.program.startMs
            }
        }) { index, item ->
            val picture = when (item) {
                is LiveShowEpisode.Recorded -> com.nuvio.tv.ui.screens.library.rememberDvrPicture(item.recording)
                is LiveShowEpisode.Upcoming -> com.nuvio.tv.ui.components.rememberProgramPicture(item.program)
            }
            Column(modifier = Modifier.width(176.dp)) {
                Card(
                    onClick = {
                        when (item) {
                            is LiveShowEpisode.Recorded -> if (item.playing) onHideControls() else onPlayRecording(item.recording)
                            is LiveShowEpisode.Upcoming -> if (item.onNow) onGoLive()
                        }
                    },
                    modifier = itemModifier
                        .then(if (index == startIndex) Modifier.focusRequester(entry) else Modifier)
                        .fillMaxWidth()
                        .height(99.dp)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                    shape = CardDefaults.shape(shape = RoundedCornerShape(10.dp)),
                    colors = CardDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White.copy(alpha = 0.22f)
                    ),
                    border = liveCardBorder(RoundedCornerShape(10.dp)),
                    scale = CardDefaults.scale(focusedScale = 1.04f)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (picture != null) {
                            AsyncImage(
                                model = picture,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                onError = { com.nuvio.tv.ui.screens.library.DvrPictureFailures.failed(picture) }
                            )
                        }
                        // Coming: dimmed, as YouTube TV.
                        if (item is LiveShowEpisode.Upcoming && !item.onNow) {
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
                        }
                        if (item is LiveShowEpisode.Recorded && item.playing) {
                            Text(
                                text = stringResource(R.string.rctv_player_watching),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (item is LiveShowEpisode.Upcoming && item.onNow) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 8.dp, bottom = 8.dp)
                            ) { LiveBadge() }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                val subtitle = when (item) {
                    is LiveShowEpisode.Recorded -> item.recording.subtitle.takeIf { it.isNotBlank() }
                    is LiveShowEpisode.Upcoming -> item.program.subtitle?.takeIf { it.isNotBlank() }
                }
                // RCTV (owner, 1 Jan 2027): a recorded game by its two teams (its day goes below).
                val gameName = (item as? LiveShowEpisode.Recorded)
                    ?.let { com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(it.recording) }
                Text(
                    text = gameName ?: (showEpisodeDay(item.startMs) + (subtitle?.let { " · $it" } ?: "")),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (gameName != null) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val state = when (item) {
                    is LiveShowEpisode.Recorded ->
                        if (item.recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING) {
                            stringResource(R.string.library_dvr_recording_now)
                        } else {
                            stringResource(R.string.dvr_badge_recorded)
                        }
                    is LiveShowEpisode.Upcoming -> {
                        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(item.program.startMs))
                        when {
                            item.onNow -> stringResource(R.string.library_dvr_on_now)
                            item.willRecord -> time + " · " + stringResource(R.string.dvr_badge_scheduled)
                            else -> time
                        }
                    }
                }
                Text(
                    text = if (gameName != null) showEpisodeDay(item.startMs) + " · " + state else state,
                    color = if (item is LiveShowEpisode.Upcoming && item.willRecord && !item.onNow) {
                        Color(0xFFFF6B6B)
                    } else {
                        Color.White.copy(alpha = 0.65f)
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/** RCTV: how many of a show's airings still to come its Episodes shows. */
private const val UPCOMING_EPISODES_MAX = 8

// ------------------------------------------------------------------ RCTV new player (owner, 28 Dec 2026)

/** The dark navy of the player's bottom shade (his design). */
private val LiveShade = Color(0xFF040A19)
private val LiveRed = Color(0xFFE5202E)
/** While a question shows, the controls are kept this often. */
private const val ASKING_KEEP_MS = 2_000L

/** What the program on now is, for the record / Add to Library button. */
private enum class LiveRecordKind { SHOW, GAME, SERIES, MOVIE, UNKNOWN }

/** The button's look: a white ring (record), red (recording), + (add) or ✓ (in the Library). */
private enum class LiveRecordLook { RECORD, RECORDING, ADD, IN_LIBRARY }

@Composable
private fun LiveRecordIcon(
    look: LiveRecordLook,
    size: Dp = 20.dp,
    tint: Color = androidx.tv.material3.LocalContentColor.current
) {
    when (look) {
        LiveRecordLook.RECORDING -> Box(
            modifier = Modifier
                .size(size)
                .background(LiveRed, CircleShape)
                .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)
        )
        LiveRecordLook.RECORD -> Box(
            modifier = Modifier
                .size(size)
                .border(2.dp, tint, CircleShape)
        )
        LiveRecordLook.IN_LIBRARY -> Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size + 6.dp)
        )
        LiveRecordLook.ADD -> Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size + 8.dp)
        )
    }
}

/**
 * A round button of the player (his design): white icon, royal with a glowing border when the remote
 * is on it, its name in a small tag over it ([labelBelow]: under it). [onLongClick]: OK held.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveCircleButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    labelBelow: Boolean = false,
    content: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.Center) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier
                .size(46.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                }
                .rctvGlow(focused, 23.dp),
            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                contentColor = Color.White,
                focusedContainerColor = RctvDesign.Royal,
                focusedContentColor = Color.White,
                pressedContainerColor = RctvDesign.RoyalDeep,
                pressedContentColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = CircleShape)
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
        if (focused && label.isNotBlank()) {
            // Laid over the row (it never moves the buttons beside it).
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .wrapContentSize(align = if (labelBelow) Alignment.BottomCenter else Alignment.TopCenter, unbounded = true)
                    .offset(y = if (labelBelow) 34.dp else (-34).dp)
            ) {
                Text(
                    text = label,
                    color = Color.White,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .background(RctvDesign.Midnight.copy(alpha = 0.92f), RoundedCornerShape(6.dp))
                        .border(1.dp, RctvDesign.GlassBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/** "((•)) Go to Live": a glass pill with a red live mark (his design), only when behind live. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveGoLivePill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(21.dp)
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(42.dp)
            .onFocusChanged { focused = it.isFocused }
            .rctvGlow(focused, 21.dp),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.85f),
            contentColor = Color.White,
            focusedContainerColor = RctvDesign.Royal,
            focusedContentColor = Color.White,
            pressedContainerColor = RctvDesign.RoyalDeep,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.WifiTethering,
                contentDescription = null,
                tint = LiveRed,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.rctv_player_go_to_live),
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1
            )
        }
    }
}

/** The royal ring of a card the remote is on (his design). */
@Composable
private fun liveCardBorder(shape: androidx.compose.ui.graphics.Shape) = CardDefaults.border(
    border = Border.None,
    focusedBorder = Border(border = BorderStroke(2.dp, RctvDesign.Royal), shape = shape),
    pressedBorder = Border(border = BorderStroke(2.dp, RctvDesign.RoyalLight), shape = shape)
)

/** A column's name in Subtitles & Audio. */
@Composable
private fun PanelHeader(text: String) {
    Text(
        text = text,
        color = RctvDesign.TextMuted,
        fontFamily = RctvDesign.TitleFont,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
    )
}

/** A choice in Subtitles & Audio: its name, a check when it's the one on. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PanelChoice(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .rctvGlow(focused, 10.dp),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass.copy(alpha = 0.7f),
            contentColor = Color.White,
            focusedContainerColor = RctvDesign.Royal,
            focusedContentColor = Color.White,
            pressedContainerColor = RctvDesign.RoyalDeep,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = label,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (checked) {
                Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * RCTV (owner, 28 Dec 2026): Subtitles & Audio: the sound on the left (a La Liga or Champions League
 * game's English / Español first), the captions on the right. It opens on "On": OK turns the
 * captions on (English first). The caption style is here too.
 */
@Composable
private fun CaptionsAudioPanel(
    uiState: PlayerUiState,
    gameLanguage: LiveGameLanguage?,
    entry: FocusRequester,
    itemModifier: Modifier,
    onFocused: () -> Unit,
    onEvent: (PlayerEvent) -> Unit
) {
    val tracks = uiState.subtitleTracks
    val captionsOn = tracks.any { it.isSelected } || uiState.selectedAddonSubtitle != null
    val audioTracks = uiState.audioTracks
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            PanelHeader(stringResource(R.string.rctv_player_audio))
            androidx.compose.foundation.lazy.LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            ) {
                if (gameLanguage != null) {
                    item {
                        PanelChoice(
                            label = "English",
                            checked = !gameLanguage.spanish,
                            modifier = itemModifier,
                            onFocused = onFocused
                        ) { if (gameLanguage.spanish) gameLanguage.onChoose(false) }
                    }
                    item {
                        PanelChoice(
                            label = "Español",
                            checked = gameLanguage.spanish,
                            modifier = itemModifier,
                            onFocused = onFocused
                        ) { if (!gameLanguage.spanish) gameLanguage.onChoose(true) }
                    }
                }
                if (audioTracks.size > 1) {
                    items(audioTracks.size) { i ->
                        val track = audioTracks[i]
                        PanelChoice(
                            label = track.name,
                            checked = track.isSelected,
                            modifier = itemModifier,
                            onFocused = onFocused
                        ) { onEvent(PlayerEvent.OnSelectAudioTrack(track.index)) }
                    }
                } else if (gameLanguage == null) {
                    item {
                        Text(
                            text = audioTracks.firstOrNull()?.name ?: stringResource(R.string.rctv_player_no_other_audio),
                            color = RctvDesign.TextSoft,
                            fontFamily = RctvDesign.BodyFont,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                        )
                    }
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            PanelHeader(stringResource(R.string.rctv_player_subtitles))
            androidx.compose.foundation.lazy.LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            ) {
                item {
                    PanelChoice(
                        label = stringResource(R.string.rctv_player_captions_on),
                        checked = captionsOn,
                        modifier = itemModifier.focusRequester(entry),
                        icon = Icons.Outlined.ClosedCaptionOutlined,
                        onFocused = onFocused
                    ) {
                        // English first, else the channel's first.
                        if (!captionsOn && tracks.isNotEmpty()) {
                            val track = tracks.firstOrNull { it.language?.lowercase()?.startsWith("en") == true } ?: tracks.first()
                            onEvent(PlayerEvent.OnSelectSubtitleTrack(track.index))
                        }
                    }
                }
                item {
                    PanelChoice(
                        label = stringResource(R.string.rctv_player_captions_off),
                        checked = !captionsOn,
                        modifier = itemModifier,
                        onFocused = onFocused
                    ) { onEvent(PlayerEvent.OnDisableSubtitles) }
                }
                if (tracks.size > 1) {
                    items(tracks.size) { i ->
                        val track = tracks[i]
                        PanelChoice(
                            label = track.name,
                            checked = track.isSelected,
                            modifier = itemModifier,
                            onFocused = onFocused
                        ) { onEvent(PlayerEvent.OnSelectSubtitleTrack(track.index)) }
                    }
                }
                item {
                    PanelChoice(
                        label = stringResource(R.string.rctv_player_caption_style),
                        checked = false,
                        modifier = itemModifier,
                        icon = Icons.Default.Edit,
                        onFocused = onFocused
                    ) { onEvent(PlayerEvent.OnOpenSubtitleStylePanel) }
                }
            }
        }
    }
}

private enum class LiveDialogTone { PRIMARY, DANGER, PLAIN }

private class LiveDialogChoice(val label: String, val tone: LiveDialogTone, val onClick: () -> Unit)

/**
 * RCTV (owner's design, 28 Dec 2026): a question over the dimmed player: a midnight glass card with
 * its mark, title, words and buttons (the first one, royal, is where the remote starts).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LivePlayerDialog(
    title: String,
    body: String?,
    icon: @Composable () -> Unit,
    choices: List<LiveDialogChoice>,
    onDismiss: () -> Unit
) {
    val first = remember { FocusRequester() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(RctvDesign.Midnight.copy(alpha = 0.96f))
                    .border(1.dp, RctvDesign.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 34.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .background(RctvDesign.Glass, CircleShape)
                        .border(1.dp, RctvDesign.GlassBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) { icon() }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = RctvDesign.TitleFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    textAlign = TextAlign.Center
                )
                if (!body.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = body,
                        color = RctvDesign.TextSoft,
                        fontFamily = RctvDesign.BodyFont,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    choices.forEachIndexed { index, choice ->
                        LiveDialogButton(
                            choice = choice,
                            modifier = if (index == 0) Modifier.focusRequester(first) else Modifier
                        )
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        // The dialog's window opens first.
        repeat(DIALOG_FOCUS_TRIES) {
            if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect
            kotlinx.coroutines.delay(DIALOG_FOCUS_WAIT_MS)
        }
    }
}

private const val DIALOG_FOCUS_TRIES = 10
private const val DIALOG_FOCUS_WAIT_MS = 50L

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveDialogButton(choice: LiveDialogChoice, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val (fill, line) = when (choice.tone) {
        LiveDialogTone.PRIMARY -> RctvDesign.RoyalDeep to RctvDesign.Royal
        LiveDialogTone.DANGER -> Color(0xFF3A1016) to Color(0xFFE5484D)
        LiveDialogTone.PLAIN -> RctvDesign.Glass to RctvDesign.GlassBorder
    }
    val focusFill = when (choice.tone) {
        LiveDialogTone.DANGER -> Color(0xFF7A1A22)
        else -> RctvDesign.Royal
    }
    val glow = if (choice.tone == LiveDialogTone.DANGER) Color(0xFFE5484D) else RctvDesign.Royal
    Surface(
        onClick = choice.onClick,
        modifier = modifier
            .heightIn(min = 46.dp)
            .onFocusChanged { focused = it.isFocused }
            .rctvGlow(focused, 10.dp, color = glow),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = fill,
            contentColor = Color.White,
            focusedContainerColor = focusFill,
            focusedContentColor = Color.White,
            pressedContainerColor = focusFill,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, line), shape = shape),
            focusedBorder = Border(
                border = BorderStroke(1.5.dp, if (choice.tone == LiveDialogTone.DANGER) Color(0xFFFF8A8E) else RctvDesign.RoyalLight),
                shape = shape
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 46.dp)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = choice.label,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}
