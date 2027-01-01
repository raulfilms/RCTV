package com.nuvio.tv.ui.screens.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.nuvio.tv.R
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * RCTV (owner): a channel the IPTV provider records (catch-up) plays like a DVR, as YouTube TV's:
 * - opened while a program is on: "Watch From Beginning" or "Watch Live";
 * - the timeline goes back and forward through what was recorded (faster while held), plays from
 *   there a moment after letting go, and shows the time there and how far behind live;
 * - pausing live and playing again goes on from where it was paused;
 * - behind live, "Go Live" goes back to live in one press (and reaching the end of the recording
 *   goes back to live by itself; RCTV, owner, 24 Dec 2026: not the account's finished recording,
 *   which stays at its end).
 * RCTV Cloud DVR: a show the account is recording goes back the same way, through that recording
 * (the provider's catch-up stays for the rest).
 */

/** Within this much of now counts as live. */
internal const val DVR_LIVE_EDGE_MS = 20_000L

/**
 * RCTV Cloud DVR: the account's recording still being recorded is some seconds behind live (it's
 * saved in 6-second pieces): within this much of its end counts as live.
 */
internal const val DVR_CLOUD_EDGE_MS = 12_000L

/**
 * RCTV (owner, 24 Dec 2026: "Cuando hay un recording, se queda con el nombre de recording"): the
 * account's finished recording never goes live by itself. Ended farther than this from its end: a
 * glitch, it goes on from there.
 */
internal const val DVR_RECORDING_END_SLACK_MS = 15_000L

/** ...and (ended early, or an error) opened again by itself at most this many times. */
internal const val DVR_RECOVER_MAX = 2

/** An error: the recording is opened again where it was after this pause. */
internal const val DVR_RECOVER_WAIT_MS = 1_500L

/**
 * RCTV (owner, 28 Dec 2026: "en 10 segundos antes... abra el live"; then "no quiero que brinque para
 * adelante... que siga igualito"): the channel's live is queued behind the show's recording as soon as
 * that recording is over and its end is within this much (what the live player holds ahead): it's
 * then joined at about the moment the recording stopped, so the game goes on from where it was.
 * Farther behind, it's queued when this much is left (no loading; the jump to live can't be helped).
 */
internal const val DVR_QUEUE_LIVE_BEFORE_END_MS = 55_000L

/**
 * RCTV (owner, 28 Dec 2026): opening a channel, how long the app looks whether the account is
 * recording what's on it (to open that recording's end) before the channel plays as always.
 */
internal const val DVR_CLOUD_LIVE_LOOK_MS = 1_500L

/** A program on for longer than this offers "Watch From Beginning" when the channel opens. */
internal const val DVR_OFFER_FROM_BEGINNING_MS = 3 * 60_000L

/** A moved timeline plays from there this long after the last press. */
internal const val DVR_SCRUB_COMMIT_MS = 900L

/**
 * RCTV time-shift (owner, 29 Dec 2026: "todos los canales por el VPS"): what comes after the show being
 * recorded is opened through the VPS this long ahead (its last minute, watched near its end), so it's
 * ready when the recording ends.
 */
internal const val DVR_TIMESHIFT_AHEAD_MS = 60_000L

/** RCTV time-shift: a channel that fails through the VPS is opened there again this many times. */
internal const val DVR_TIMESHIFT_RECOVER_MAX = 1

/** RCTV time-shift: playing well this long, what failed before no longer counts. */
internal const val DVR_TIMESHIFT_HEALTHY_MS = 2 * 60_000L

/**
 * RCTV (owner, 29 Dec 2026): forward through the account's finished recording stops this long before
 * its end (its last seconds play; it never ends right away).
 */
internal const val DVR_FINISHED_END_MARGIN_MS = 10_000L

/** RCTV Cloud DVR: a moved timeline asks for the recording's picture each time it moves this much. */
internal const val DVR_PICTURE_STEP_MS = 5_000L

/** RCTV (owner: "Resume from last watch"): how often where a recording is watched up to is kept. */
internal const val DVR_WATCHED_TICK_MS = 10_000L

/** Live paused longer than this goes on from where it was paused (shorter: it just plays on). */
internal const val DVR_RESUME_FROM_PAUSE_MS = 15_000L

/** How long "Watch From Beginning / Watch Live" stays when nothing is pressed (live goes on). */
private const val DVR_PROMPT_TIMEOUT_MS = 12_000L

/** RCTV (owner, the DVR): what the live controls need of a recorded channel. */
internal class LiveDvrUi(
    /** The real time playing (now when live). */
    val positionMs: Long,
    /** Where the timeline was moved to, not playing there yet. */
    val previewMs: Long?,
    val nowMs: Long,
    val onScrub: (deltaMs: Long) -> Unit,
    val onCommit: () -> Unit,
    val onGoLive: () -> Unit,
    /**
     * RCTV Cloud DVR (owner: "el thumbnail como el Seekr que tenemos en las películas"): while the
     * timeline is moved through the account's recording, the picture of that moment (null: none).
     */
    val picture: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** RCTV Key Plays (owner, 23 Dec 2026): catching up through key plays: leave them, playing on. */
    val onExitKeyPlays: (() -> Unit)? = null,
    /**
     * RCTV (owner, 25 Dec 2026: "Si está grabado completo... vas a ver lo que está grabado. Y se
     * acabó"): a whole recording playing (opened as a recording, not on anymore): its start and end
     * (real times). 0: anything else (live, or a recording still going).
     */
    val recordingStartMs: Long = 0L,
    val recordingEndMs: Long = 0L,
    /** Within this much of [nowMs] is live. */
    val liveEdgeMs: Long = DVR_LIVE_EDGE_MS
) {
    fun isBehind(atMs: Long): Boolean = atMs < nowMs - liveEdgeMs

    /** A whole recording: only it shows (no Go Live, no LIVE, its own time). */
    val finished: Boolean get() = recordingEndMs > recordingStartMs && recordingStartMs > 0L

    /** How far along the whole recording [atMs] is (0 to 1). */
    fun recordingFraction(atMs: Long): Float =
        ((atMs - recordingStartMs).toFloat() / (recordingEndMs - recordingStartMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
}

/** "1:12:30" (a length; minutes and seconds under an hour). */
internal fun dvrLengthLabel(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, secs) else "%d:%02d".format(minutes, secs)
}

/** RCTV (owner, 25 Dec 2026: "Visto / total"): "1:12:30 / 4:04:44" in a whole recording. */
internal fun dvrRecordingTimeLabel(atMs: Long, dvr: LiveDvrUi): String =
    dvrLengthLabel((atMs - dvr.recordingStartMs).coerceIn(0L, dvr.recordingEndMs - dvr.recordingStartMs)) +
        " / " + dvrLengthLabel(dvr.recordingEndMs - dvr.recordingStartMs)

/** "9:14 PM" (the clock time over the timeline's picture). */
internal fun dvrClockLabel(atMs: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(atMs))

/** "−12:30" (how far behind live), or "−1:05:20". */
internal fun dvrBehindLabel(atMs: Long, nowMs: Long): String {
    val seconds = ((nowMs - atMs) / 1000).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) "−%d:%02d:%02d".format(hours, minutes, secs) else "−%d:%02d".format(minutes, secs)
}

/** "9:14 PM · −12:30". */
internal fun dvrPositionLabel(atMs: Long, nowMs: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(atMs)) + " · " + dvrBehindLabel(atMs, nowMs)

/** Behind live: how far, where LIVE shows when live ([text]: a whole recording's own time). */
@Composable
internal fun DvrTimeBadge(atMs: Long, nowMs: Long, text: String? = null) {
    Text(
        text = text ?: dvrBehindLabel(atMs, nowMs),
        color = Color.White,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color.White.copy(alpha = 0.28f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

/** "● Go Live": white when focused, as the player's buttons. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun DvrGoLiveButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(34.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.18f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp).height(34.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE5202E))
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = stringResource(R.string.player_live_go_live),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/**
 * A recorded channel opened while a program is on: "Watch From Beginning" or "Watch Live", in the
 * middle of the screen, with the program under them. Live plays behind it; it goes away on its own.
 *
 * RCTV (owner: "Resume from last watch"): when this profile watched the account's recording of it
 * ([onResume]), the order is Watch Live, Resume from last watch (chosen first), Watch From Beginning.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun LiveDvrStartPrompt(
    programTitle: String,
    startedMinutesAgo: Int,
    onFromBeginning: () -> Unit,
    onLive: () -> Unit,
    modifier: Modifier = Modifier,
    onResume: (() -> Unit)? = null
) {
    val focus = remember { FocusRequester() }
    val currentOnLive by rememberUpdatedState(onLive)
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { focus.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    LaunchedEffect(Unit) {
        delay(DVR_PROMPT_TIMEOUT_MS)
        currentOnLive()
    }
    val shadow = TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.8f), blurRadius = 8f))
    // Up or Down: live goes on.
    val dismissKeys = Modifier.onPreviewKeyEvent { event ->
        if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
        when (event.nativeKeyEvent.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                currentOnLive()
                true
            }
            else -> false
        }
    }
    Column(
        modifier = modifier.widthIn(max = 640.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = programTitle,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = shadow
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.player_live_dvr_started, startedMinutesAgo),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            style = shadow
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (onResume != null) {
                DvrPromptButton(
                    icon = Icons.Default.LiveTv,
                    label = stringResource(R.string.livetv_watch_live_btn),
                    onClick = onLive,
                    modifier = dismissKeys
                )
                DvrPromptButton(
                    icon = Icons.Default.PlayArrow,
                    label = stringResource(R.string.begin_watching_resume),
                    onClick = onResume,
                    modifier = Modifier.focusRequester(focus).then(dismissKeys)
                )
                DvrPromptButton(
                    icon = Icons.Default.Replay,
                    label = stringResource(R.string.livetv_watch_from_beginning_btn),
                    onClick = onFromBeginning,
                    modifier = dismissKeys
                )
            } else {
                DvrPromptButton(
                    icon = Icons.Default.Replay,
                    label = stringResource(R.string.livetv_watch_from_beginning_btn),
                    onClick = onFromBeginning,
                    modifier = Modifier.focusRequester(focus).then(dismissKeys)
                )
                DvrPromptButton(
                    icon = Icons.Default.LiveTv,
                    label = stringResource(R.string.livetv_watch_live_btn),
                    onClick = onLive,
                    modifier = dismissKeys
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DvrPromptButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Black.copy(alpha = 0.6f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/**
 * RCTV (owner, the DVR): a recorded show chosen outside the player (Home's Catch Up): the channel
 * opens and plays it from its start. Taken once, by that channel, within a minute.
 *
 * RCTV Cloud DVR (owner: "el mismo player que tenga el canal en vivo"): a recording still being
 * recorded, chosen anywhere ("Start from beginning"), opens its channel in the live TV player on
 * that recording ([recordingId]): back and forward through it, and forward up to live. A game's
 * ([set] with no channel: Sports picks its channel) goes to whichever channel the player opens.
 */
object LiveDvrHandoff {
    private class Pending(val channelId: String?, val startMs: Long, val recordingId: String?, val atMs: Long)

    @Volatile private var pending: Pending? = null
    /** The account's recording the player plays on that channel (channel id, recording id). */
    @Volatile private var pinned: Pair<String, String>? = null

    fun set(channelId: String, startMs: Long) = set(channelId, startMs, null)

    fun set(channelId: String?, startMs: Long, recordingId: String?) {
        pending = Pending(channelId, startMs, recordingId, android.os.SystemClock.elapsedRealtime())
    }

    fun take(channelId: String): Long? {
        val chosen = fresh() ?: return null
        if (chosen.channelId != null && chosen.channelId != channelId) return null
        pending = null
        chosen.recordingId?.let { pinned = channelId to it }
        return chosen.startMs
    }

    /**
     * RCTV (owner, 17 Dec: "sale el canal en vivo, no sale la grabación"): a recording chosen for
     * [channelId] is waiting to be taken. A finished recording isn't on now, so this is what lets
     * its channel go back to it.
     */
    fun hasPendingRecording(channelId: String): Boolean {
        val chosen = fresh() ?: return false
        return chosen.recordingId != null && (chosen.channelId == null || chosen.channelId == channelId)
    }

    /** The account's recording chosen for [channelId] (about to be taken, or taken), if any. */
    fun pinnedRecording(channelId: String): String? {
        fresh()?.let { chosen ->
            if (chosen.recordingId != null && (chosen.channelId == null || chosen.channelId == channelId)) return chosen.recordingId
        }
        return pinned?.takeIf { it.first == channelId }?.second
    }

    private fun fresh(): Pending? =
        pending?.takeIf { android.os.SystemClock.elapsedRealtime() - it.atMs < HANDOFF_MAX_AGE_MS }

    /**
     * RCTV (owner, 17 Dec: "no me pongas el canal… quiero ver lo que está grabado… que sea rápido, ya
     * está grabado"): a recording opened from the DVR, Home, Sports or the Guide. The player starts on
     * its own playlist ([Opening.start]) at once, on its channel in the live TV player: never the
     * channel live first, and without waiting for the Guide to load (it used to wait for it, and a
     * Guide slower than a minute left the channel live).
     */
    class Opening(
        val channel: com.nuvio.tv.domain.model.LiveTvChannel,
        val start: LiveDvrStart,
        val atMs: Long
    )

    @Volatile private var opening: Opening? = null

    /**
     * RCTV (owner, 18 Dec: "tiene que ponerlo inmediatamente… yo no quiero el nombre [del canal]"):
     * the recording opened or chosen last, so the player shows its show (name, episode, picture) from
     * the first moment, without waiting for the Guide, and never the channel's name.
     */
    @Volatile var showing: com.nuvio.tv.data.dvr.DvrRecording? = null
        private set

    /**
     * RCTV (owner, 22 Dec): the channel the recording opened last plays on (the Guide's, or its own
     * when the Guide doesn't have it): the player keeps it while that recording plays.
     */
    @Volatile var openedChannel: com.nuvio.tv.domain.model.LiveTvChannel? = null
        private set

    fun open(
        channel: com.nuvio.tv.domain.model.LiveTvChannel,
        start: LiveDvrStart,
        recording: com.nuvio.tv.data.dvr.DvrRecording? = null
    ) {
        pending = null
        showing = recording
        openedChannel = channel
        opening = Opening(channel, start, android.os.SystemClock.elapsedRealtime())
        start.recordingId?.let { pinned = channel.id to it }
    }

    /**
     * RCTV time-shift (owner, 1 Jan 2027: a game on "NHL: FLORIDA PANTHERS" never went through the VPS): a
     * game's own channel, kept out of the Guide, plays through the VPS: the player keeps it meanwhile.
     */
    fun keepChannel(channel: com.nuvio.tv.domain.model.LiveTvChannel) {
        openedChannel = channel
    }

    /** RCTV (owner, 17 Dec): a recording chosen in the player's Episodes now plays on [channelId]. */
    fun pin(channelId: String, recordingId: String, recording: com.nuvio.tv.data.dvr.DvrRecording? = null) {
        pending = null
        pinned = channelId to recordingId
        if (recording != null) showing = recording
    }

    /** A recording is about to start in the player whose address is [url] (not taken yet). */
    fun isOpening(url: String?): Boolean {
        val chosen = opening ?: return false
        return url != null && chosen.start.url == url &&
            android.os.SystemClock.elapsedRealtime() - chosen.atMs < OPENING_MAX_AGE_MS
    }

    /** The recording opened for the player whose address is [url] (taken once, within two minutes). */
    fun takeOpening(url: String): Opening? {
        val chosen = opening?.takeIf {
            it.start.url == url && android.os.SystemClock.elapsedRealtime() - it.atMs < OPENING_MAX_AGE_MS
        } ?: return null
        opening = null
        return chosen
    }

    private const val HANDOFF_MAX_AGE_MS = 60_000L
    private const val OPENING_MAX_AGE_MS = 120_000L
}
