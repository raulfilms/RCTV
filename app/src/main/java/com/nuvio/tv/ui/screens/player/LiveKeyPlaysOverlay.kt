package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
 * RCTV Key Plays (owner, 23 Dec 2026, his photo of YouTube TV: "arriba a la derecha… la cajita dice el
 * número de las jugadas que hay y cuál está en ese momento poniendo"): the play catching up is on.
 * RCTV (owner, 24 Dec 2026, his photo of YouTube TV again: "Eso está muy grande y no se puede ver la
 * pantalla… no tapa tanto la pantalla"): as small as YouTube TV's: "1 of 9 key plays" and the
 * player's picture (the team's logo, or a person's outline), nothing else on the game's picture.
 * The play's words and score stay in the Key plays tab (where "Hide scores" still hides them).
 */
@Composable
internal fun KeyPlaysBadge(
    run: KeyPlaysRun,
    game: LiveGameKeyPlays,
    modifier: Modifier = Modifier
) {
    val play = run.current?.play ?: return
    val team = game.keyPlays.teams[play.teamId]
    val picture = play.athlete?.photoUrl ?: team?.logoUrl
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF12151C).copy(alpha = 0.86f))
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.keyplays_count, run.number, run.total),
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0xFF9AA0A6)),
            contentAlignment = Alignment.Center
        ) {
            if (picture != null) {
                AsyncImage(
                    model = picture,
                    contentDescription = null,
                    contentScale = if (play.athlete?.photoUrl != null) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.size(30.dp).clip(CircleShape)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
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
