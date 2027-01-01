package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.domain.model.GameTitle
import com.nuvio.tv.domain.model.SportsEvent

/**
 * RCTV (owner: "en todas las versiones de ese juego va a decir New Orleans Saints… Carolina Panthers
 * en el player, como el título del juego… como YouTube TV"): a game's name as the player's title,
 * the same on every channel and version showing it ([GameTitle], the same as everywhere else).
 */
internal object LiveGameTitle {
    fun of(game: SportsEvent): String = GameTitle.of(game)
}
