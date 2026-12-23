package com.nuvio.tv.ui.screens.livetv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
import coil3.compose.AsyncImage
import com.nuvio.tv.R
import com.nuvio.tv.data.dvr.BeginOption
import com.nuvio.tv.data.dvr.DvrKeyPlays
import com.nuvio.tv.data.dvr.DvrRecording
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.components.AppleTvColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * RCTV Key Plays (owner, 23 Dec 2026, his photo of YouTube TV: "todo se cambia a ese panel"): how a
 * recorded game begins, everywhere it's opened (Sports, Library, Home, its page, the player): the
 * league and the game's card (the two teams' logos on their colors, split on a slant; its day and
 * channel; its name) on the left, "How would you like to begin watching?" and the choices on the
 * right. Only while [com.nuvio.tv.data.dvr.KeyPlaysFeature.ENABLED]; the Guide's panel otherwise.
 */
data class RecordedGameTeam(val name: String, val logoUrl: String?, val color: Color)

data class RecordedGameInfo(
    val league: String,
    val title: String,
    val left: RecordedGameTeam,
    val right: RecordedGameTeam,
    val startMs: Long,
    val channelName: String
) {
    companion object {
        /** A recorded game (it has ESPN's game): it begins with this panel. */
        fun isGame(recording: DvrRecording?): Boolean =
            com.nuvio.tv.data.dvr.KeyPlaysFeature.ENABLED && recording != null && !recording.espnEventId.isNullOrBlank()

        /**
         * The game's card from what's known of it: Sports' game ([event]), else its key plays' teams
         * (recorder 1.11.1: logos and colors), else the recording's team names. Soccer reads home vs
         * away; the US sports away @ home (as the app's other game cards).
         */
        fun of(recording: DvrRecording, event: SportsEvent?, keyPlays: DvrKeyPlays?): RecordedGameInfo {
            val sport = recording.espnLeague?.substringBefore('/')
            val soccer = sport == "soccer" || event?.sportName?.contains("soccer", ignoreCase = true) == true
            val leaguePath = recording.espnLeague?.substringAfter('/')
            val league = event?.leagueName?.takeIf { it.isNotBlank() }
                ?: leaguePath?.let { com.nuvio.tv.data.remote.espn.EspnSportsClient.feedLabel(it) }
                ?: ""
            val playsHome = keyPlays?.teams?.values?.firstOrNull { it.home }
            val playsAway = keyPlays?.teams?.values?.firstOrNull { !it.home }
            val home = RecordedGameTeam(
                name = event?.homeTeamName?.takeIf { it.isNotBlank() } ?: playsHome?.name ?: recording.teams.getOrNull(0).orEmpty(),
                logoUrl = event?.homeTeamBadgeUrl?.takeIf { it.isNotBlank() } ?: playsHome?.logoUrl,
                color = teamColor(event?.homeTeamColor ?: playsHome?.color, HOME_FALLBACK)
            )
            val away = RecordedGameTeam(
                name = event?.awayTeamName?.takeIf { it.isNotBlank() } ?: playsAway?.name ?: recording.teams.getOrNull(1).orEmpty(),
                logoUrl = event?.awayTeamBadgeUrl?.takeIf { it.isNotBlank() } ?: playsAway?.logoUrl,
                color = teamColor(event?.awayTeamColor ?: playsAway?.color, AWAY_FALLBACK)
            )
            val (left, right) = if (soccer) home to away else away to home
            return RecordedGameInfo(
                league = league,
                title = event?.name?.takeIf { it.isNotBlank() } ?: recording.title,
                left = left,
                right = right,
                startMs = recording.startMs,
                channelName = recording.channelName
            )
        }

        private val HOME_FALLBACK = Color(0xFF1E5BFF)
        private val AWAY_FALLBACK = Color(0xFFE5202E)

        /** "002244" → a color that shows on the card (a very dark one is lightened). */
        private fun teamColor(hex: String?, fallback: Color): Color {
            val value = hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16) ?: return fallback
            val color = Color(0xFF000000 or value)
            return if (color.luminance() < 0.06f) lerp(color, Color.White, 0.25f) else color
        }
    }
}

/** The panel over the screen it was opened on (Back closes it). */
@Composable
fun RecordedGameChoicePanel(
    game: RecordedGameInfo,
    options: List<BeginOption>,
    onChoose: (BeginOption) -> Unit,
    onDismiss: () -> Unit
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
        RecordedGameChoiceContent(game = game, options = options, onChoose = onChoose, modifier = Modifier.fillMaxSize())
    }
}

/** The panel itself (the player shows it over the game, without a dialog). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun RecordedGameChoiceContent(
    game: RecordedGameInfo,
    options: List<BeginOption>,
    onChoose: (BeginOption) -> Unit,
    modifier: Modifier = Modifier,
    /** Keys before the choices see them (the player: Up or Down leaves it live). */
    onKey: ((android.view.KeyEvent) -> Boolean)? = null
) {
    // The OK that opened it is let go here: it must not choose for the person.
    var ready by remember { mutableStateOf(false) }
    val live = BeginOption.WATCH_LIVE in options
    val resume = BeginOption.RESUME in options
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(12) {
            withFrameNanos { }
            if (runCatching { first.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
        }
    }
    Box(
        modifier = modifier.background(
            Brush.horizontalGradient(
                0f to Color(0xF20B0C0F),
                0.55f to Color(0xEB111216),
                1f to Color(0xF2121318)
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The game.
            Column(modifier = Modifier.weight(0.46f)) {
                if (game.league.isNotBlank()) {
                    Text(
                        text = game.league,
                        color = AppleTvColors.LabelSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                RecordedGameCard(game = game, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(12.dp))
                val day = remember(game.startMs) { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(game.startMs)) }
                Text(
                    text = listOf(day, game.channelName).filter { it.isNotBlank() }.joinToString(" • "),
                    color = AppleTvColors.LabelSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = game.title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (BeginOption.KEY_PLAYS in options) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.keyplays_available_note),
                        color = AppleTvColors.LabelTertiary,
                        fontSize = 12.sp,
                        maxLines = 2
                    )
                }
            }
            Spacer(modifier = Modifier.width(56.dp))
            // How to begin.
            Column(
                modifier = Modifier
                    .weight(0.54f)
                    .onPreviewKeyEvent { event ->
                        val native = event.nativeKeyEvent
                        if (onKey?.invoke(native) == true) return@onPreviewKeyEvent true
                        val select = native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                            native.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                            native.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                        if (select) {
                            if (native.action == android.view.KeyEvent.ACTION_DOWN && native.repeatCount == 0) ready = true
                            if (!ready) return@onPreviewKeyEvent true
                        }
                        false
                    },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.begin_watching_title),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                )
                options.forEachIndexed { index, option ->
                    val (icon, label) = when (option) {
                        BeginOption.WATCH_LIVE -> Icons.Default.Sensors to stringResource(R.string.game_begin_join_live)
                        BeginOption.RESUME -> Icons.Default.History to stringResource(R.string.begin_watching_resume)
                        BeginOption.KEY_PLAYS -> Icons.Default.Whatshot to stringResource(
                            when {
                                !live -> R.string.keyplays_watch
                                resume -> R.string.keyplays_catch_up
                                else -> R.string.keyplays_catch_up_to_live
                            }
                        )
                        BeginOption.START_OVER -> Icons.Default.SkipPrevious to stringResource(R.string.dvr_start_from_beginning)
                    }
                    GameChoiceButton(
                        icon = icon,
                        label = label,
                        onClick = { onChoose(option) },
                        modifier = Modifier
                            .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (index == 0) up = FocusRequester.Cancel
                                if (index == options.lastIndex) down = FocusRequester.Cancel
                            }
                    )
                }
            }
        }
    }
}

/** The game's card: the two teams' logos on their colors, split on a slant. */
@Composable
fun RecordedGameCard(game: RecordedGameInfo, modifier: Modifier = Modifier) {
    val leftColor = remember(game.left.color) { lerp(game.left.color, Color.Black, 0.18f) }
    val rightColor = remember(game.right.color) { lerp(game.right.color, Color.Black, 0.18f) }
    Box(
        modifier = modifier
            .widthIn(max = 460.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(rightColor)
            val leftSide = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.57f, 0f)
                lineTo(w * 0.43f, h)
                lineTo(0f, h)
                close()
            }
            drawPath(leftSide, leftColor)
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.22f)))
        }
        Row(modifier = Modifier.fillMaxSize()) {
            TeamMark(game.left, Modifier.weight(1f))
            TeamMark(game.right, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TeamMark(team: RecordedGameTeam, modifier: Modifier) {
    Box(modifier = modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        if (!team.logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = team.logoUrl,
                contentDescription = team.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxHeight(0.52f)
                    .aspectRatio(1f)
            )
        } else {
            Text(
                text = team.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

/** A choice: white when focused, like the app's menus. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun GameChoiceButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.06f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Text(text = label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
