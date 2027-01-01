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
        fun of(recording: DvrRecording, sportsGame: SportsEvent?, keyPlays: DvrKeyPlays?): RecordedGameInfo {
            // RCTV (owner's photo, 1 Jan 2027: the Lakers' logo on the Pelicans' side): a recording the
            // profile's Library doesn't have comes with a stand-in with no teams of its own (only the
            // picture of the team it's recorded for): not a game to take the two sides from.
            val event = sportsGame?.takeIf { it.homeTeamName.isNotBlank() && it.awayTeamName.isNotBlank() }
            val (homeName, awayName) = com.nuvio.tv.data.dvr.DvrLinks.teamsOf(recording)
            val sport = recording.espnLeague?.substringBefore('/')
            val soccer = sport == "soccer" || event?.sportName?.contains("soccer", ignoreCase = true) == true
            val leaguePath = recording.espnLeague?.substringAfter('/')
            val league = event?.leagueName?.takeIf { it.isNotBlank() }
                ?: leaguePath?.let { com.nuvio.tv.data.remote.espn.EspnSportsClient.feedLabel(it) }
                ?: ""
            val playsHome = keyPlays?.teams?.values?.firstOrNull { it.home }
            val playsAway = keyPlays?.teams?.values?.firstOrNull { !it.home }
            // RCTV (owner, 1 Jan 2027: "los logos que salgan inmediatamente"): a team the app already
            // knows has its logo and color at once, without waiting for the key plays or ESPN.
            val knownHome = com.nuvio.tv.data.sports.TeamDirectory.find(recording.espnLeague, homeName)
            val knownAway = com.nuvio.tv.data.sports.TeamDirectory.find(recording.espnLeague, awayName)
            val home = RecordedGameTeam(
                name = event?.let(com.nuvio.tv.domain.model.GameTitle::homeOf) ?: knownHome?.name ?: playsHome?.name ?: homeName,
                logoUrl = event?.homeTeamBadgeUrl?.takeIf { it.isNotBlank() } ?: knownHome?.badgeUrl ?: playsHome?.logoUrl,
                color = teamColor(event?.homeTeamColor ?: knownHome?.color ?: playsHome?.color, HOME_FALLBACK)
            )
            val away = RecordedGameTeam(
                name = event?.let(com.nuvio.tv.domain.model.GameTitle::awayOf) ?: knownAway?.name ?: playsAway?.name ?: awayName,
                logoUrl = event?.awayTeamBadgeUrl?.takeIf { it.isNotBlank() } ?: knownAway?.badgeUrl ?: playsAway?.logoUrl,
                color = teamColor(event?.awayTeamColor ?: knownAway?.color ?: playsAway?.color, AWAY_FALLBACK)
            )
            val (left, right) = if (soccer) home to away else away to home
            return RecordedGameInfo(
                league = league,
                title = com.nuvio.tv.data.dvr.DvrLinks.gameNameOf(recording)
                    ?: event?.let(com.nuvio.tv.domain.model.GameTitle::of)?.takeIf { it.isNotBlank() } ?: recording.title,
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

/**
 * RCTV Key Plays (owner, 23 Dec 2026, 10:52 PM: "yo no quiero la pantalla completa… lo mismo que
 * tenemos en la aplicación, que es el tile de la derecha… con la foto… de los equipos arriba y abajo…
 * Join live, Catch up to live through key plays, Start from beginning"): the app's panel on the right
 * (as for shows), the game's card on top, then YouTube TV's question and choices. Back closes it.
 */
@Composable
fun RecordedGameChoicePanel(
    game: RecordedGameInfo,
    options: List<BeginOption>,
    /** The game is still on (the flame's words: catch up to live, or watch them all). */
    live: Boolean,
    onChoose: (BeginOption) -> Unit,
    onDismiss: () -> Unit
) {
    ChoiceSidePanel(
        picture = { RecordedGameCard(game = game, modifier = Modifier.fillMaxWidth(), corner = 0.dp) },
        detailsLine = game.title,
        infoLine = game.infoLine(),
        description = null,
        options = options,
        onChoose = onChoose,
        onDismiss = onDismiss,
        game = ChoiceSidePanelGame(live = live)
    )
}

/** The same panel over the player (a game's channel opened while it's recorded), without a dialog. */
@Composable
fun RecordedGameSidePanel(
    game: RecordedGameInfo,
    options: List<BeginOption>,
    live: Boolean,
    onChoose: (BeginOption) -> Unit,
    onDismiss: () -> Unit,
    onKey: ((android.view.KeyEvent) -> Unit)? = null
) {
    ChoiceSidePanelBody(
        picture = { RecordedGameCard(game = game, modifier = Modifier.fillMaxWidth(), corner = 0.dp) },
        detailsLine = game.title,
        infoLine = game.infoLine(),
        description = null,
        options = options,
        onChoose = onChoose,
        onDismiss = onDismiss,
        game = ChoiceSidePanelGame(live = live),
        onKey = onKey
    )
}

/** "NBA · Wed, Dec 23 · Prime Video". */
private fun RecordedGameInfo.infoLine(): String {
    val day = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(startMs))
    return listOf(league, day, channelName).filter { it.isNotBlank() }.joinToString(" · ")
}

/** The game's card: the two teams' logos on their colors, split on a slant. */
@Composable
fun RecordedGameCard(game: RecordedGameInfo, modifier: Modifier = Modifier, corner: androidx.compose.ui.unit.Dp = 14.dp) {
    val leftColor = remember(game.left.color) { lerp(game.left.color, Color.Black, 0.18f) }
    val rightColor = remember(game.right.color) { lerp(game.right.color, Color.Black, 0.18f) }
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(corner))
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
