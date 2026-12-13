package com.nuvio.tv.ui.screens.sports

import androidx.compose.runtime.Composable
import com.nuvio.tv.domain.model.SportsEvent
import com.nuvio.tv.ui.components.DvrPriorityState
import com.nuvio.tv.ui.components.rememberDvrPriority

/**
 * RCTV Cloud DVR ★ PRIORITY for a game on the Sports screens (beside its "Add to Library"): shown
 * while the game isn't over, for an account that records (golf only records from the Guide).
 */
@Composable
internal fun rememberGamePriority(
    event: SportsEvent,
    inLibrary: Boolean,
    addToLibrary: () -> Unit
): DvrPriorityState? = rememberDvrPriority(
    eventKey = event.id,
    title = event.name.ifBlank { "${event.awayTeamName} at ${event.homeTeamName}" },
    recordable = !event.isOverAt(System.currentTimeMillis()) && !event.isGolf(),
    inLibrary = inLibrary,
    addToLibrary = addToLibrary,
    game = event
)
