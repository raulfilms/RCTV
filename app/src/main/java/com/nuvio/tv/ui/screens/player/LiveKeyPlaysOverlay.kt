package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

/** How often catching up looks where the player is (the next play starts when this one ends). */
internal const val KEYPLAYS_TICK_MS = 250L

/** After being sent to a play, how long the player may take to get there before it goes on anyway. */
internal const val KEYPLAYS_ARRIVE_WAIT_MS = 12_000L

/**
 * RCTV Key Plays (owner, 23 Dec 2026, his photo of YouTube TV: "arriba a la derecha… el nombre del
 * jugador, la foto del jugador… la cajita dice el número de las jugadas que hay y cuál está en ese
 * momento poniendo"): the play catching up is on. The rest of its look comes with the owner's design.
 * With Sports' "Hide scores" on, no score and no ESPN words (they can say the score).
 */
@Composable
internal fun KeyPlaysBadge(
    run: KeyPlaysRun,
    game: LiveGameKeyPlays,
    scoresHidden: Boolean,
    modifier: Modifier = Modifier
) {
    val play = run.current?.play ?: return
    val team = game.keyPlays.teams[play.teamId]
    val picture = play.athlete?.photoUrl ?: team?.logoUrl
    Row(
        modifier = modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (picture != null) {
            AsyncImage(
                model = picture,
                contentDescription = null,
                contentScale = if (play.athlete?.photoUrl != null) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column {
            val who = play.athlete?.name ?: team?.name
            if (!who.isNullOrBlank()) {
                Text(
                    text = who,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val whenInGame = listOf(play.periodText, play.clock).filter { it.isNotBlank() }.joinToString(" · ")
            if (whenInGame.isNotBlank()) {
                Text(text = whenInGame, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1)
            }
            if (!scoresHidden) {
                if (play.text.isNotBlank()) {
                    Text(
                        text = play.text,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                scoreLine(game, play.awayScore, play.homeScore)?.let { score ->
                    Text(text = score, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.keyplays_count, run.number, run.total),
                color = Color(0xFFFFB74D),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** "NE 7 – KC 0" (soccer: home first, as its cards), when both scores are known. */
private fun scoreLine(game: LiveGameKeyPlays, away: Int, home: Int): String? {
    if (away < 0 || home < 0) return null
    val teams = game.keyPlays.teams.values
    val homeTeam = teams.firstOrNull { it.home }?.abbreviation.orEmpty()
    val awayTeam = teams.firstOrNull { !it.home }?.abbreviation.orEmpty()
    val soccer = game.keyPlays.league.startsWith("soccer")
    return if (soccer) "$homeTeam $home – $awayTeam $away".trim() else "$awayTeam $away – $homeTeam $home".trim()
}

/** "🔥 Exit Key Plays" in the controls (owner: OK opens the controls, with a button to leave the plays). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun DvrKeyPlaysExitButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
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
            Icon(imageVector = Icons.Default.Whatshot, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.keyplays_exit), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** A recorded game's panel in the player, with nothing pressed: live goes on (as the prompt it replaces). */
internal const val DVR_GAME_PROMPT_TIMEOUT_MS = 15_000L

/** How often the Key plays tab looks which play is playing (a play played here is seen). */
internal const val KEYPLAYS_SEEN_TICK_MS = 1_000L
