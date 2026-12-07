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
        }
        game != null && (liveGameTurning || game.channels.any { LiveGameChannels.keyOf(it) == channelKey || it.streamUrl == url }) -> Unit
        else -> {
            liveGame = null
            liveGameFailed.clear()
        }
    }
    liveGameTurning = false
    liveGameStopsMs.clear()
    liveGameWorkedNoted = false
    showGameOtherChannel()
}

/** "Not the game" shows while the game has another channel to turn to. */
internal fun PlayerRuntimeController.showGameOtherChannel() {
    val has = isLiveTvPlayback && !liveRecordingPlayback && nextGameChannel() != null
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
    val currentKey = LiveTvChannelVersions.channelKey(currentStreamUrl)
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
    val currentKey = LiveTvChannelVersions.channelKey(currentStreamUrl)
    val playing = game.channels.firstOrNull { LiveGameChannels.keyOf(it) == currentKey || it.streamUrl == currentStreamUrl }
    if (playing != null && playing !== game.channels.first()) LiveGameChannels.noteWorked(game.key, playing)
}

/**
 * The channel playing the game can't: the game's next channel opens (the loading screen meanwhile,
 * the game's other channels kept). False: not a game, or no channel left to turn to.
 */
internal fun PlayerRuntimeController.switchToNextGameChannel(reason: String): Boolean {
    if (!isLiveTvPlayback || liveRecordingPlayback) return false
    val game = liveGame ?: return false
    liveGameFailed += LiveTvChannelVersions.channelKey(currentStreamUrl)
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
    val entry = runCatching {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            com.nuvio.tv.ui.screens.livetv.LiveTvListEntryPoint::class.java
        )
    }.getOrNull()
    errorRetryJob?.cancel()
    _uiState.update { it.copy(error = null, isBuffering = true) }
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
    return true
}
