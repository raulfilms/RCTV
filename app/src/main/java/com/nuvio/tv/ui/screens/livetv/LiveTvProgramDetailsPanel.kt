package com.nuvio.tv.ui.screens.livetv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.compose.ui.input.key.onPreviewKeyEvent
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.livetv.LiveProgramMatch
import com.nuvio.tv.data.livetv.LiveVodTarget
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.components.AppleTvColors
import com.nuvio.tv.ui.components.AppleTvTextShadow
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** The details panel's share of the screen's width (it slides over the guide's right side). */
private const val PANEL_WIDTH_FRACTION = 0.40f

/**
 * A program's details, over the right side of the guide (a later show chosen in the guide, or one
 * on a channel's page): its movie or series' TMDB artwork with its logo, what the guide says about
 * this airing, then "Add to library" and "Browse episodes" (a series) or "View movie" (a movie),
 * which opens its page like any title in the app. A program TMDB doesn't have (a newscast, a
 * game) shows the guide's own picture and only what the guide says. Back closes it.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun LiveTvProgramDetailsOverlay(
    channel: LiveTvChannel,
    program: EpgProgram,
    nowMs: Long,
    tmdb: ProgramDetailsTmdb,
    onWatch: (() -> Unit)?,
    onAddToLibrary: () -> Unit,
    onOpenTitle: (LiveProgramMatch) -> Unit,
    onDismiss: () -> Unit,
    /**
     * RCTV: its movie or episode from its sources: "Watch From Beginning" on now, "Watch VOD" later
     * (only when TMDB has it and its sources do). Null: not offered here.
     */
    onWatchVod: ((LiveVodTarget) -> Unit)? = null,
    /**
     * RCTV: what's on now, chosen in the guide (it can be watched from the beginning): only
     * "Watch Live" and "Watch From Beginning", nothing else.
     */
    liveChoice: Boolean = false,
    /**
     * RCTV Cloud DVR: its recording, when it's being recorded or recorded: "Start from beginning"
     * (the recording) and "Watch Live" come first, like YouTube TV.
     */
    recording: com.nuvio.tv.data.dvr.DvrRecording? = null,
    onPlayRecording: (() -> Unit)? = null,
    /** RCTV (owner: "Resume from last watch"): its recording from where this profile left it, when it watched it. */
    onResumeRecording: (() -> Unit)? = null
) {
    // RCTV (owner): over the whole screen, the Now Playing bar included (the bar stays as it is,
    // under it), as before there was a bar.
    com.nuvio.tv.ui.components.ShowAboveNowPlayingBar {
        ProgramDetailsOverlayContent(
            channel = channel,
            program = program,
            nowMs = nowMs,
            tmdb = tmdb,
            onWatch = onWatch,
            onAddToLibrary = onAddToLibrary,
            onOpenTitle = onOpenTitle,
            onDismiss = onDismiss,
            onWatchVod = onWatchVod,
            liveChoice = liveChoice,
            recording = recording,
            onPlayRecording = onPlayRecording,
            onResumeRecording = onResumeRecording
        )
    }
}

@Composable
private fun ProgramDetailsOverlayContent(
    channel: LiveTvChannel,
    program: EpgProgram,
    nowMs: Long,
    tmdb: ProgramDetailsTmdb,
    onWatch: (() -> Unit)?,
    onAddToLibrary: () -> Unit,
    onOpenTitle: (LiveProgramMatch) -> Unit,
    onDismiss: () -> Unit,
    onWatchVod: ((LiveVodTarget) -> Unit)?,
    liveChoice: Boolean,
    recording: com.nuvio.tv.data.dvr.DvrRecording?,
    onPlayRecording: (() -> Unit)?,
    onResumeRecording: (() -> Unit)?
) {
    BackHandler(onBack = onDismiss)
    val airingNow = program.isAiringAt(nowMs)
    val match = tmdb.match
    // RCTV (owner, 1 Jan 2027): a game by its two teams (its name is on the picture).
    val gameName = if (match != null) null else
        tmdb.game?.let(com.nuvio.tv.domain.model.GameTitle::of) ?: com.nuvio.tv.ui.screens.sports.rememberGameName(program, channel)

    Box(modifier = Modifier.fillMaxSize()) {
        // The guide, dimmed, on the left; choosing it closes the panel.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(PANEL_WIDTH_FRACTION)
                .background(AppleTvColors.Contrast)
        ) {
            ProgramDetailsArt(channel = channel, program = program, tmdb = tmdb, gameName = gameName)

            // What the guide says about this airing.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val details = listOfNotNull(
                    (if (gameName != null) cleanProgramTitle(program.title).takeIf { it != gameName } else program.subtitle)
                        ?.takeIf { it.isNotBlank() },
                    match?.let { if (it.isMovie) it.year?.toString() else null },
                    program.category?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(
                        text = details,
                        color = AppleTvColors.Label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${channel.name} · ${airingLabel(program)}",
                    color = AppleTvColors.LabelOnContrast,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp)
                )
                val description = program.description?.takeIf { it.isNotBlank() } ?: match?.overview
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        color = AppleTvColors.Label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // The actions, focus starting on the first one.
            // RCTV: watching it from its sources, shown once TMDB has its movie or episode. RCTV (owner:
            // "Looking for it" went away and the movie wasn't offered, yet its page had it): never hidden
            // nor held by the quick look at the sources ahead; it opens the sources' page, which searches
            // them all, as the title's page does.
            val vod = tmdb.vod?.takeIf { onWatchVod != null }
            val vodAction = vod?.let { state ->
                DetailsAction(
                    icon = if (airingNow) Icons.Default.Replay else Icons.Default.OndemandVideo,
                    label = if (airingNow) {
                        stringResource(R.string.livetv_watch_from_beginning_btn)
                    } else {
                        stringResource(R.string.livetv_watch_vod_btn)
                    },
                    onClick = { onWatchVod?.invoke(state.target) }
                )
            }
            // RCTV Cloud DVR: being recorded or recorded (not a TMDB movie or series: those keep their own way).
            val recordingAction = if (recording?.playable == true && onPlayRecording != null) {
                // RCTV (owner, 22 Dec 2026): "Watch From Beginning", the same words everywhere.
                DetailsAction(Icons.Default.Replay, stringResource(R.string.livetv_watch_from_beginning_btn), onPlayRecording)
            } else {
                null
            }
            // RCTV (owner: "Resume from last watch"): this profile watched its recording.
            val resumeAction = if (recordingAction != null && onResumeRecording != null) {
                DetailsAction(Icons.Default.History, stringResource(R.string.begin_watching_resume), onResumeRecording)
            } else {
                null
            }
            // RCTV Cloud DVR (owner): ★ PRIORITY beside "Add to Library" for an event (a game, the news,
            // a show TMDB doesn't have) that isn't over: recorded with a backup version beside it.
            val priority = com.nuvio.tv.ui.components.rememberDvrPriority(
                eventKey = tmdb.game?.id ?: LiveEventLibrary.programEventId(channel, program),
                title = tmdb.game?.let(com.nuvio.tv.domain.model.GameTitle::of)?.takeIf { it.isNotBlank() } ?: program.title,
                recordable = program.endMs > nowMs && match == null && !tmdb.isLoading,
                inLibrary = tmdb.inLibrary,
                addToLibrary = onAddToLibrary,
                game = tmdb.game,
                channel = channel,
                program = program
            )
            val priorityAction = priority?.let {
                DetailsAction(
                    if (it.on) Icons.Default.Star else Icons.Default.StarBorder,
                    com.nuvio.tv.ui.components.dvrPriorityLabel(it),
                    it.toggle,
                    enabled = !it.busy
                )
            }
            val actions = buildList {
                // RCTV Cloud DVR (owner: "Si está live, te dice primero watch live, después te dice resume
                // from last watch y después te dice start from beginning"): on now, Watch Live, Resume
                // from last watch (this profile watched it), Start from beginning; over, Resume from last
                // watch, Start from beginning (and its channel live).
                if (recordingAction != null) {
                    val watchLive = onWatch?.let {
                        DetailsAction(Icons.Default.PlayArrow, stringResource(R.string.livetv_watch_live_btn), it)
                    }
                    if (airingNow) watchLive?.let { add(it) }
                    resumeAction?.let { add(it) }
                    add(recordingAction)
                    if (!airingNow) watchLive?.let { add(it) }
                    if (liveChoice) return@buildList
                }
                // RCTV: what's on now, chosen in the guide: "Watch Live" and "Watch From Beginning" only.
                if (liveChoice && airingNow) {
                    if (onWatch != null) {
                        add(DetailsAction(Icons.Default.PlayArrow, stringResource(R.string.livetv_watch_live_btn), onWatch))
                    }
                    vodAction?.let { add(it) }
                    return@buildList
                }
                if (onWatch != null && airingNow && recordingAction == null) {
                    add(DetailsAction(Icons.Default.PlayArrow, stringResource(R.string.livetv_watch_channel_btn), onWatch))
                }
                when {
                    // Focusable meanwhile, so focus is in the panel from the start.
                    tmdb.isLoading -> add(
                        DetailsAction(Icons.Outlined.Info, stringResource(R.string.livetv_library_looking_up), onClick = {})
                    )
                    match != null -> {
                        add(
                            if (tmdb.inLibrary) {
                                DetailsAction(Icons.Default.Check, stringResource(R.string.livetv_details_in_library), onClick = {})
                            } else {
                                DetailsAction(Icons.Default.Add, stringResource(R.string.hero_add_to_library), onAddToLibrary, enabled = !tmdb.isAdding)
                            }
                        )
                        add(
                            DetailsAction(
                                Icons.Outlined.Info,
                                stringResource(if (match.isMovie) R.string.livetv_details_view_movie else R.string.livetv_details_browse_episodes),
                                onClick = { onOpenTitle(match) }
                            )
                        )
                        // Later: "Watch VOD" below the rest.
                        if (!airingNow) vodAction?.let { add(it) }
                    }
                    // Not on TMDB: its game (or the program itself) goes to the Library's Events.
                    else -> {
                        add(
                            if (tmdb.inLibrary) {
                                DetailsAction(Icons.Default.Check, stringResource(R.string.livetv_details_in_library), onClick = {})
                            } else {
                                DetailsAction(Icons.Default.Add, stringResource(R.string.hero_add_to_library), onAddToLibrary, enabled = !tmdb.isAdding)
                            }
                        )
                        priorityAction?.let { add(it) }
                        add(DetailsAction(Icons.Default.Close, stringResource(R.string.livetv_close_btn), onDismiss))
                    }
                }
            }
            val firstAction = remember { FocusRequester() }
            // The actions change once TMDB answers: focus the first one again (not when the VOD
            // row shows or changes: focus stays where it is).
            val vodRows = if (vodAction != null && actions.contains(vodAction)) 1 else 0
            LaunchedEffect(tmdb.isLoading, match?.tmdbId, tmdb.game?.id, actions.size - vodRows, recordingAction != null) {
                repeat(6) {
                    withFrameNanos { }
                    if (runCatching { firstAction.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                actions.forEachIndexed { index, action ->
                    DetailsActionButton(
                        action = action,
                        modifier = Modifier
                            .then(if (index == 0) Modifier.focusRequester(firstAction) else Modifier)
                            // Focus stays in the panel (the guide is behind it).
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (index == 0) up = FocusRequester.Cancel
                                if (index == actions.lastIndex) down = FocusRequester.Cancel
                            }
                    )
                }
            }
        }
    }
}

/**
 * RCTV (owner, 17 Dec: "en cada grabación que haya sea lo mismo que en cualquier canal del guide…
 * que salga la foto de arriba tranquila, bien bonita, con el nombre, resume from last watch o start
 * from beginning"): how to begin a show or a recording (Watch Live, Resume from last watch, Start
 * from beginning), in the Guide's details panel: its picture on top (TMDB's first, else the guide's
 * own, with its name), what the guide says about it, then the choices. Movies keep their own.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ShowChoicePanel(
    channelName: String,
    channelLogo: String?,
    program: EpgProgram,
    options: List<com.nuvio.tv.data.dvr.BeginOption>,
    onChoose: (com.nuvio.tv.data.dvr.BeginOption) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val provider = remember(context) {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, com.nuvio.tv.ui.components.ProgramArtEntryPoint::class.java)
            .programArt()
    }
    val key = program.title + "|" + program.startMs
    var art by remember(key) { mutableStateOf(provider.cached(program)) }
    LaunchedEffect(key) {
        if (art == null) {
            art = try {
                provider.programArt(program)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                GuideProgramArt.NONE
            }
        }
    }
    val tmdb = ProgramDetailsTmdb(isLoading = art == null, art = art)
    val channel = remember(channelName, channelLogo) {
        LiveTvChannel(id = "", name = channelName, streamUrl = "", logoUrl = channelLogo)
    }
    ChoiceSidePanel(
        picture = { ProgramDetailsArt(channel = channel, program = program, tmdb = tmdb) },
        detailsLine = listOfNotNull(
            program.subtitle?.takeIf { it.isNotBlank() },
            program.category?.takeIf { it.isNotBlank() }
        ).joinToString(" · "),
        infoLine = listOf(channelName, airingLabel(program)).filter { it.isNotBlank() }.joinToString(" · "),
        description = program.description,
        options = options,
        onChoose = onChoose,
        onDismiss = onDismiss
    )
}

/**
 * RCTV (owner, 22 Dec 2026, with a photo of the Guide's panel: "todas las cosas que tú le das y salga
 * una cosa al lado con las opciones sea igual que… el live guide"): a movie or an episode (Continue
 * Watching, on every screen) in the Guide's panel: its backdrop with its logo (or name), [detailsLine]
 * (its episode, genres), [infoLine] (how much is left), [description], then the choices.
 */
@Composable
fun TitleChoicePanel(
    name: String,
    backdrop: String?,
    logo: String?,
    detailsLine: String?,
    infoLine: String?,
    description: String?,
    options: List<com.nuvio.tv.data.dvr.BeginOption>,
    onChoose: (com.nuvio.tv.data.dvr.BeginOption) -> Unit,
    onDismiss: () -> Unit
) {
    val program = remember(name) { EpgProgram(channelId = "", title = name, startMs = 0L, endMs = 0L) }
    val tmdb = remember(name, backdrop, logo) {
        ProgramDetailsTmdb(
            isLoading = false,
            art = GuideProgramArt(name = name, backdrop = backdrop?.takeIf { it.isNotBlank() }, titledBackdrop = null, logo = logo?.takeIf { it.isNotBlank() })
        )
    }
    val channel = remember { LiveTvChannel(id = "", name = "", streamUrl = "", logoUrl = null) }
    ChoiceSidePanel(
        picture = { ProgramDetailsArt(channel = channel, program = program, tmdb = tmdb) },
        detailsLine = detailsLine,
        infoLine = infoLine,
        description = description,
        options = options,
        onChoose = onChoose,
        onDismiss = onDismiss
    )
}

/**
 * RCTV: the Guide's panel on the right, over the screen (dimmed beside it): [picture] on top, two
 * lines about it, its description, then the choices (Watch Live, Resume from last watch, Watch From
 * Beginning: the Guide's own words). Focus starts on the first choice; Back or the dimmed side closes it.
 */
@Composable
fun ChoiceSidePanel(
    picture: @Composable () -> Unit,
    detailsLine: String?,
    infoLine: String?,
    description: String?,
    options: List<com.nuvio.tv.data.dvr.BeginOption>,
    onChoose: (com.nuvio.tv.data.dvr.BeginOption) -> Unit,
    onDismiss: () -> Unit,
    /** RCTV Key Plays (owner, 23 Dec 2026): a recorded game's question and YouTube TV's words. */
    game: ChoiceSidePanelGame? = null
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect { window?.setDimAmount(0f) }
        ChoiceSidePanelBody(picture, detailsLine, infoLine, description, options, onChoose, onDismiss, game)
    }
}

/**
 * RCTV Key Plays (owner, 23 Dec 2026, his photo of YouTube TV's panel): a recorded game's choices:
 * "How would you like to begin watching?" over them, YouTube TV's words and icons (Join live, the
 * flame, Start from beginning). [live]: the game is still on (the flame's words).
 */
data class ChoiceSidePanelGame(val live: Boolean)

/** The side panel itself (the player shows it over the game, without a dialog). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ChoiceSidePanelBody(
    picture: @Composable () -> Unit,
    detailsLine: String?,
    infoLine: String?,
    description: String?,
    options: List<com.nuvio.tv.data.dvr.BeginOption>,
    onChoose: (com.nuvio.tv.data.dvr.BeginOption) -> Unit,
    onDismiss: () -> Unit,
    game: ChoiceSidePanelGame? = null,
    /** Keys before the choices see them (the player: a press keeps it up longer). */
    onKey: ((android.view.KeyEvent) -> Unit)? = null
) {
    // The OK that opened it is let go here: it must not choose for the person.
    var ready by remember { mutableStateOf(false) }
    run {
        Box(modifier = Modifier.fillMaxSize()) {
            // What's behind, dimmed, on the left; choosing it closes the panel (as in the Guide).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(PANEL_WIDTH_FRACTION)
                    .background(AppleTvColors.Contrast)
            ) {
                picture()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val details = detailsLine?.takeIf { it.isNotBlank() }
                    if (details != null) {
                        Text(
                            text = details,
                            color = AppleTvColors.Label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val info = infoLine?.takeIf { it.isNotBlank() }
                    if (info != null) {
                        Text(
                            text = info,
                            color = AppleTvColors.LabelOnContrast,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                    val about = description?.takeIf { it.isNotBlank() }
                    if (about != null) {
                        Text(
                            text = about,
                            color = AppleTvColors.Label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (game != null) {
                    Text(
                        text = stringResource(R.string.begin_watching_title),
                        color = AppleTvColors.Label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 10.dp)
                    )
                }
                val actions = options.map { option ->
                    when (option) {
                        // RCTV Key Plays (owner, 23 Dec 2026): a game in YouTube TV's words.
                        com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE -> if (game != null) DetailsAction(
                            Icons.Default.Sensors, stringResource(R.string.game_begin_join_live), { onChoose(option) }
                        ) else DetailsAction(
                            Icons.Default.PlayArrow, stringResource(R.string.livetv_watch_live_btn), { onChoose(option) }
                        )
                        com.nuvio.tv.data.dvr.BeginOption.RESUME -> DetailsAction(
                            Icons.Default.History, stringResource(R.string.begin_watching_resume), { onChoose(option) }
                        )
                        // RCTV Key Plays (owner, 23 Dec 2026): a recorded game opens in its own panel
                        // (RecordedGameChoicePanel); here too, in case.
                        com.nuvio.tv.data.dvr.BeginOption.KEY_PLAYS -> DetailsAction(
                            Icons.Default.Whatshot,
                            stringResource(
                                when {
                                    !(game?.live ?: (com.nuvio.tv.data.dvr.BeginOption.WATCH_LIVE in options)) -> R.string.keyplays_watch
                                    com.nuvio.tv.data.dvr.BeginOption.RESUME in options -> R.string.keyplays_catch_up
                                    else -> R.string.keyplays_catch_up_to_live
                                }
                            ),
                            { onChoose(option) }
                        )
                        // RCTV (owner, 22 Dec 2026): the Guide's words, "Watch From Beginning", everywhere
                        // (a game: YouTube TV's "Start from beginning", 23 Dec).
                        com.nuvio.tv.data.dvr.BeginOption.START_OVER -> if (game != null) DetailsAction(
                            Icons.Default.SkipPrevious, stringResource(R.string.dvr_start_from_beginning), { onChoose(option) }
                        ) else DetailsAction(
                            Icons.Default.Replay, stringResource(R.string.livetv_watch_from_beginning_btn), { onChoose(option) }
                        )
                    }
                }
                val firstAction = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    repeat(12) {
                        withFrameNanos { }
                        if (runCatching { firstAction.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .onPreviewKeyEvent { event ->
                            val native = event.nativeKeyEvent
                            onKey?.invoke(native)
                            val select = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                                native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                                native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                            if (select) {
                                if (native.action == android.view.KeyEvent.ACTION_DOWN && native.repeatCount == 0) ready = true
                                if (!ready) return@onPreviewKeyEvent true
                            }
                            false
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    actions.forEachIndexed { index, action ->
                        DetailsActionButton(
                            action = action,
                            modifier = Modifier
                                .then(if (index == 0) Modifier.focusRequester(firstAction) else Modifier)
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    if (index == 0) up = FocusRequester.Cancel
                                    if (index == actions.lastIndex) down = FocusRequester.Cancel
                                }
                        )
                    }
                }
            }
        }
    }
}

/**
 * The panel's 16:9 picture: the movie or series' TMDB backdrop with its logo (or name) over the
 * bottom, fading into the panel, like the app's title pages; the guide's own picture (or the
 * channel's logo) with the program's name when TMDB has none.
 */
@Composable
private fun ProgramDetailsArt(channel: LiveTvChannel, program: EpgProgram, tmdb: ProgramDetailsTmdb, gameName: String? = null) {
    val art = tmdb.art?.takeIf { it.hasArt }
    var logoFailed by remember(art?.logo) { mutableStateOf(false) }
    // A plain backdrop with the logo laid over it; a backdrop with the title on it as is.
    val plainBackdrop = art?.backdrop
    val image = plainBackdrop ?: art?.titledBackdrop ?: program.imageUrl?.takeIf { it.isNotBlank() }
    // RCTV: not on TMDB, the Master's guide picture is Schedules Direct's, with the show's title on it.
    val titleOnImage = plainBackdrop == null && gameName == null &&
        (art?.titledBackdrop != null || com.nuvio.tv.data.livetv.ProgramArtProvider.scheduleDirectOf(program) != null)
    val name = tmdb.match?.name ?: gameName ?: cleanProgramTitle(program.title)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(AppleTvColors.ContrastHigh)
    ) {
        when {
            image != null -> AsyncImage(
                model = image,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            !channel.logoUrl.isNullOrBlank() && !tmdb.isLoading -> AsyncImage(
                model = com.nuvio.tv.core.network.RctvServers.channelLogo(channel.logoUrl),
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 56.dp, vertical = 32.dp)
            )
        }
        if (!titleOnImage) {
            // Fades into the panel so the title reads and the picture blends in.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.5f to Color.Transparent,
                                1f to AppleTvColors.Contrast
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                val logo = art?.logo
                if (logo != null && !logoFailed) {
                    AsyncImage(
                        model = logo,
                        contentDescription = name,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomCenter,
                        onError = { logoFailed = true },
                        modifier = Modifier
                            .height(46.dp)
                            .widthIn(max = 240.dp)
                    )
                } else {
                    Text(
                        text = name,
                        color = AppleTvColors.Label,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = androidx.compose.ui.text.TextStyle(shadow = AppleTvTextShadow)
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
}

private data class DetailsAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true
)

/** A row in the panel's list of actions: white when focused, like the app's menus. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DetailsActionButton(action: DetailsAction, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = action.onClick,
        enabled = action.enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = AppleTvColors.Label,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = AppleTvColors.LabelOnContrast
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = action.label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** When the program airs: "Today, 2:30 PM", "Tomorrow, 9:00 AM" or "Wed, Oct 14, 2:30 PM". */
@Composable
private fun airingLabel(program: EpgProgram): String {
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(program.startMs))
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(program.startMs).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> stringResource(R.string.livetv_details_today, time)
        today.plusDays(1) -> stringResource(R.string.livetv_details_tomorrow, time)
        else -> SimpleDateFormat("EEE, MMM d, h:mm a", Locale.getDefault()).format(Date(program.startMs))
    }
}
