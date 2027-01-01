package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import android.util.Log
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * RCTV (owner: "ABC Miami doesn't connect, it tries again, it doesn't connect... it can take
 * Cleveland's channel, a team's channel, the list's game channels"): a game opened from Sports
 * knows every channel showing it ([LiveGameChannels]). When the one playing can't (each of its
 * versions showed nothing, it's out of tries, or it stopped [GAME_SWITCH_STOPS] times in
 * [GAME_STOPS_WINDOW_MS]), the next one opens without leaving the game; the last one failing
 * leaves it to the usual (the provider's list read again, then "this channel isn't working").
 */
internal object LiveGameTuning {
    const val GAME_SWITCH_STOPS = 3
    const val GAME_STOPS_WINDOW_MS = 5L * 60 * 1000
    /** Playing well this long on a channel the game turned to: it's the one opened next time. */
    const val GAME_WORKED_MS = 60_000L
}

/**
 * The channel just opened (its first watchdog): the game it was opened for, kept while the player
 * turns among its channels; another channel (the person changed it) leaves the game.
 */
internal fun PlayerRuntimeController.followLiveGame(url: String, channelKey: String) {
    val opened = LiveGameChannels.take(url)
    val game = liveGame
    when {
        opened != null -> {
            liveGame = opened
            liveGameFailed.clear()
            liveGameVersionPicked = false
        }
        game != null && (liveGameTurning || game.channels.any { LiveGameChannels.keyOf(it) == channelKey || it.streamUrl == url }) -> Unit
        else -> {
            liveGame = null
            liveGameFailed.clear()
            liveGameVersionPicked = false
        }
    }
    liveGameTurning = false
    liveGameStopsMs.clear()
    liveGameWorkedNoted = false
    showGameOtherChannel()
    showGameVersions()
}

/** The game's channel plays through the account's VPS (live there, as a recording in the player). */
private fun PlayerRuntimeController.gameThroughVps(): Boolean =
    liveGameOnVps != null && liveRecordingPlayback && LiveTimeShift.current() != null

/** A channel on the air (by itself or through the VPS), not a recording: a game has its channels here. */
private fun PlayerRuntimeController.gameOnAir(): Boolean =
    isLiveTvPlayback && (!liveRecordingPlayback || gameThroughVps())

/** The channel playing, whatever version of it. */
private fun PlayerRuntimeController.gameChannelKey(): String =
    liveGameOnVps?.takeIf { gameThroughVps() } ?: LiveTvChannelVersions.channelKey(currentStreamUrl)

/**
 * RCTV time-shift (owner, 1 Jan 2027: a game opened from its card never went through the VPS, and turned
 * from channel to channel): [channel] plays through the VPS; the game it was opened for ([openedUrl]: the
 * address it opened with) keeps its other channels (Quality's versions, Not the game).
 */
internal fun PlayerRuntimeController.followGameThroughVps(openedUrl: String?, channel: LiveTvChannel) {
    val opened = openedUrl?.let { LiveGameChannels.take(it) }
    val key = LiveGameChannels.keyOf(channel)
    val game = liveGame
    if (opened != null) {
        liveGame = opened
        liveGameFailed.clear()
        liveGameVersionPicked = false
    } else if (game == null || game.channels.none { LiveGameChannels.keyOf(it) == key }) {
        liveGame = null
        liveGameFailed.clear()
        liveGameVersionPicked = false
    }
    liveGameTurning = false
    liveGameStopsMs.clear()
    liveGameWorkedNoted = false
    liveGameOnVps = if (liveGame != null) key else null
    showGameOtherChannel()
    showGameVersions()
}

/** RCTV (owner): Quality's "Version 1, 2…" for a game: how many, which plays, picked by hand or Auto. */
internal fun PlayerRuntimeController.showGameVersions() {
    val game = liveGame?.takeIf { gameOnAir() }
    val count = game?.channels?.size?.takeIf { it > 1 } ?: 0
    val playing = if (count > 0) game?.let { playingGameVersion(it) } else null
    val picked = count > 0 && liveGameVersionPicked
    _uiState.update {
        if (it.liveGameVersions == count && it.liveGameVersionPlaying == playing && it.liveGameVersionPicked == picked) it
        else it.copy(liveGameVersions = count, liveGameVersionPlaying = playing, liveGameVersionPicked = picked)
    }
}

/** Which of [game]'s channels plays (its place in the list); null when none of them. */
private fun PlayerRuntimeController.playingGameVersion(game: LiveGameChannels.Game): Int? {
    val currentKey = gameChannelKey()
    return game.channels.indexOfFirst { LiveGameChannels.keyOf(it) == currentKey || it.streamUrl == currentStreamUrl }
        .takeIf { it >= 0 }
}

/**
 * RCTV (owner: "versión 1, versión 2… para que la gente manualmente pueda coger la versión. Si la
 * versión no funciona… que siga bregando automáticamente"): a version of the game picked in
 * Quality ([index] in its channels; null = Auto, the first that hasn't failed). It plays without
 * leaving the game; one that then can't play turns to the next by itself, as always.
 */
internal fun PlayerRuntimeController.playGameVersion(index: Int?) {
    if (!gameOnAir()) return
    val game = liveGame ?: return
    val target = if (index == null) {
        game.channels.firstOrNull { LiveGameChannels.keyOf(it) !in liveGameFailed } ?: game.channels.first()
    } else {
        game.channels.getOrNull(index) ?: return
    }
    liveGameVersionPicked = index != null
    val playing = playingGameVersion(game)
    if (playing != null && game.channels[playing] === target) {
        showGameVersions()
        return
    }
    // Picked by hand, it's tried again even if it failed before.
    liveGameFailed.remove(LiveGameChannels.keyOf(target))
    val position = game.channels.indexOf(target)
    Log.i(PlayerRuntimeController.TAG, "LIVE_GAME_CHANNEL: version ${position + 1} of ${game.channels.size} picked")
    // The one chosen shows checked at once (it plays in a moment).
    _uiState.update { it.copy(liveGameVersionPlaying = position, liveGameVersionPicked = index != null) }
    openGameChannel(target)
}

/** "Not the game" shows while the game has another channel to turn to. */
internal fun PlayerRuntimeController.showGameOtherChannel() {
    val has = gameOnAir() && nextGameChannel() != null
    if (_uiState.value.liveGameHasOtherChannel != has) _uiState.update { it.copy(liveGameHasOtherChannel = has) }
}

/**
 * RCTV (owner: "Kings at Nuggets" on Altitude Sports showed people talking about the Broncos; the
 * game was on NBA TV Canada): the guide said it was the game, and the app can't see the picture.
 * "Not the game" turns to the game's next channel, as when one can't play; this one isn't opened
 * again for this game, and the one that then plays well opens first if the game is opened again.
 */
internal fun PlayerRuntimeController.notTheGame() {
    if (!switchToNextGameChannel("not the game (chosen)")) showGameOtherChannel()
}

/** The game's next channel to turn to (not the one playing, nor one that failed); null when none. */
internal fun PlayerRuntimeController.nextGameChannel(): LiveTvChannel? {
    val game = liveGame ?: return null
    val currentKey = gameChannelKey()
    return game.channels.firstOrNull { channel ->
        val key = LiveGameChannels.keyOf(channel)
        key != currentKey && channel.streamUrl != currentStreamUrl && key !in liveGameFailed
    }
}

/** A visible stop of the game's channel: true when it stopped too often lately (time for the next). */
internal fun PlayerRuntimeController.noteGameStop(): Boolean {
    if (liveGame == null) return false
    val now = SystemClock.elapsedRealtime()
    liveGameStopsMs.addLast(now)
    while (liveGameStopsMs.isNotEmpty() && now - liveGameStopsMs.first() > LiveGameTuning.GAME_STOPS_WINDOW_MS) {
        liveGameStopsMs.removeFirst()
    }
    return liveGameStopsMs.size >= LiveGameTuning.GAME_SWITCH_STOPS
}

/** Playing well a while on a channel the game turned to: opened first if the game is opened again. */
internal fun PlayerRuntimeController.noteGameChannelWorks() {
    val game = liveGame ?: return
    if (liveGameWorkedNoted) return
    liveGameWorkedNoted = true
    val currentKey = gameChannelKey()
    val playing = game.channels.firstOrNull { LiveGameChannels.keyOf(it) == currentKey || it.streamUrl == currentStreamUrl }
    if (playing != null && playing !== game.channels.first()) LiveGameChannels.noteWorked(game.key, playing)
}

/**
 * The channel playing the game can't: the game's next channel opens (the loading screen meanwhile,
 * the game's other channels kept). False: not a game, or no channel left to turn to.
 */
internal fun PlayerRuntimeController.switchToNextGameChannel(reason: String): Boolean {
    if (!gameOnAir()) return false
    val game = liveGame ?: return false
    liveGameFailed += gameChannelKey()
    val next = nextGameChannel()
    if (next == null) {
        _uiState.update { it.copy(liveGameHasOtherChannel = false) }
        return false
    }
    val position = game.channels.indexOf(next) + 1
    // Never the address: it carries the IPTV login.
    Log.w(PlayerRuntimeController.TAG, "LIVE_GAME_CHANNEL: $reason, the game's channel $position of ${game.channels.size}")
    com.nuvio.tv.core.diagnostics.LiveStopNotes.note(
        outcome = com.nuvio.tv.core.diagnostics.LiveStopNotes.GAME_OTHER_CHANNEL,
        channel = _uiState.value.title,
        details = mapOf(
            "reason" to reason,
            "to" to next.name.take(80),
            "game_channel" to "$position of ${game.channels.size}"
        )
    )
    // Turned by itself: Auto again.
    liveGameVersionPicked = false
    openGameChannel(next)
    return true
}

/** Opens [next], one of the game's channels, without leaving the game (the loading screen meanwhile). */
private fun PlayerRuntimeController.openGameChannel(next: LiveTvChannel) {
    val entry = runCatching {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            com.nuvio.tv.ui.screens.livetv.LiveTvListEntryPoint::class.java
        )
    }.getOrNull()
    errorRetryJob?.cancel()
    _uiState.update { it.copy(error = null, liveChannelProblem = false, isBuffering = true) }
    // RCTV time-shift (owner, 1 Jan 2027): through the account's VPS too, when it has one.
    if (liveGameOpener?.invoke(next) == true) return
    errorRetryJob = scope.launch {
        val url = try {
            val sources = entry?.liveTvDataStore()?.sources?.value?.filter { it.enabled }.orEmpty()
            entry?.guideLoader()?.resolvePlaybackUrl(next, sources) ?: next.streamUrl
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            next.streamUrl
        }
        // Its own job (this one is the channel switch's to cancel).
        scope.launch {
            if (url.isBlank()) {
                liveGameFailed += LiveGameChannels.keyOf(next)
                if (!switchToNextGameChannel("no address")) showLiveChannelFailed()
            } else {
                liveGameTurning = true
                switchToLiveChannel(url, next.name, next.logoUrl ?: _uiState.value.logo)
            }
        }
    }
}
