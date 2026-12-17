package com.nuvio.tv.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.sports.GameReminder
import com.nuvio.tv.data.sports.GameReminderRules
import com.nuvio.tv.data.sports.GameReminders
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.screens.player.LiveGameTitle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay

@EntryPoint
@InstallIn(SingletonComponent::class)
interface GameRemindersEntryPoint {
    fun gameReminders(): GameReminders
    // RCTV (owner, 17 Dec): a DVR show's reminder: Watch opens its channel.
    fun cloudDvr(): com.nuvio.tv.data.dvr.CloudDvr
    fun guideLoader(): com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
}

/**
 * RCTV (owner, 17 Dec): a DVR show's reminder ([GameReminders.SHOW_PREFIX]): the channel its next
 * new episode airs on, live (null: not a show's, or its channel isn't in the Guide).
 */
fun showReminderChannel(context: android.content.Context, event: com.nuvio.tv.domain.model.SportsEvent): com.nuvio.tv.domain.model.LiveTvChannel? {
    if (!event.id.startsWith(GameReminders.SHOW_PREFIX)) return null
    val points = dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, GameRemindersEntryPoint::class.java)
    val recording = points.cloudDvr().recordings.value.firstOrNull { it.id == event.id.removePrefix(GameReminders.SHOW_PREFIX) } ?: return null
    val guide = points.guideLoader().guide.value?.takeUnless { it.isPreview } ?: return null
    return com.nuvio.tv.data.dvr.DvrLinks.channelOf(recording, guide.channels, guide.allChannels)
}

/**
 * RCTV (owner: "una notificación arriba cuando faltan 10 minutos para un juego, 5 minutos y 2
 * minutos… cuando quede 2 minutos te dice watch… y un signo de cerrar"): the reminders of the
 * Library's games, at the top, over everything (the player too). The 10 and 5 minutes ones only
 * say it and go away (they don't take the remote); the 2 minutes one has Watch (selected: OK
 * opens the game) and close (Back closes it too).
 */
@Composable
fun GameReminderHost(onWatch: (SportsEvent) -> Unit) {
    val context = LocalContext.current
    val reminders = remember {
        dagger.hilt.android.EntryPointAccessors
            .fromApplication(context.applicationContext, GameRemindersEntryPoint::class.java)
            .gameReminders()
    }
    LaunchedEffect(Unit) { reminders.start() }
    val reminder by reminders.reminder.collectAsState()
    val current = reminder ?: return
    if (current.canWatch) {
        WatchReminder(
            reminder = current,
            onWatch = {
                reminders.watched(current)
                onWatch(current.game)
            },
            onClose = { reminders.dismiss(current) }
        )
    } else {
        LaunchedEffect(current.key) {
            delay(GameReminderRules.NOTICE_SHOWN_MS)
            reminders.dismiss(current)
        }
        val top = with(LocalDensity.current) { TOP_MARGIN.roundToPx() }
        Popup(
            alignment = Alignment.TopCenter,
            offset = IntOffset(0, top),
            properties = PopupProperties(focusable = false)
        ) {
            ReminderCard(current)
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun WatchReminder(reminder: GameReminder, onWatch: () -> Unit, onClose: () -> Unit) {
    val watchRequester = remember { FocusRequester() }
    // An OK pressed for something else as it showed must not open the game.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(reminder.key) {
        var focused = false
        repeat(12) {
            if (!focused) {
                withFrameNanos { }
                focused = runCatching { watchRequester.requestFocus() }.getOrDefault(false)
            }
        }
        delay(SELECT_GUARD_MS)
        ready = true
    }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // What's playing stays as it is (not dimmed).
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = TOP_MARGIN)
                .onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    val select = native.keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                        native.keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
                        native.keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                    select && (!ready || (native.action == AndroidKeyEvent.ACTION_DOWN && native.repeatCount > 0))
                },
            contentAlignment = Alignment.TopCenter
        ) {
            ReminderCard(reminder) {
                Spacer(Modifier.width(20.dp))
                Surface(
                    onClick = onWatch,
                    modifier = Modifier.focusRequester(watchRequester),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                        focusedContainerColor = Color.White,
                        focusedContentColor = FocusedText
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(text = stringResource(R.string.game_reminder_watch), style = MaterialTheme.typography.titleSmall)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    onClick = onClose,
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                        focusedContainerColor = Color.White,
                        focusedContentColor = FocusedText
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.game_reminder_close),
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }
            }
        }
    }
}

/** The game (its teams' logos and name) and when it begins; [actions] beside it (Watch, close). */
@Composable
private fun ReminderCard(reminder: GameReminder, actions: (@Composable () -> Unit)? = null) {
    val game = reminder.game
    val context = LocalContext.current
    val minutes = reminder.minutesLeft
    val whenText = if (minutes <= 0) {
        stringResource(R.string.game_reminder_starting_now)
    } else {
        context.resources.getQuantityString(R.plurals.game_reminder_begins_in, minutes, minutes)
    }
    Row(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardColor)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        listOfNotNull(game.awayTeamBadgeUrl, game.homeTeamBadgeUrl).take(2).forEachIndexed { index, badge ->
            if (index > 0) Spacer(Modifier.width(6.dp))
            AsyncImage(model = badge, contentDescription = null, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.widthIn(max = 420.dp)) {
            Text(
                // RCTV (owner, 17 Dec): a DVR show's reminder says the show's name.
                text = if (game.id.startsWith(com.nuvio.tv.data.sports.GameReminders.SHOW_PREFIX)) game.name else LiveGameTitle.of(game),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(game.leagueName?.takeIf { it.isNotBlank() }, whenText).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        actions?.invoke()
    }
}

private val TOP_MARGIN = 28.dp
private const val SELECT_GUARD_MS = 700L
private val CardColor = Color(0xF2232A35)
private val FocusedText = Color(0xFF16181D)
