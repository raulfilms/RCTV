package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions
import java.util.concurrent.ConcurrentHashMap

/**
 * RCTV (owner: "ABC Miami doesn't connect... it can take Cleveland's channel, a team's channel,
 * the list's game channels"): every channel showing the game a channel was opened for, in his
 * order (the one opened first). When that one can't play (its versions failed, or it keeps
 * stopping) the player turns to the next without leaving the game. The one that played well
 * after the first failed is opened first when the game is opened again in a while.
 */
object LiveGameChannels {
    /** A game ([key]: its id and language) and its channels, the first the one opened. */
    data class Game(val key: String, val channels: List<LiveTvChannel>)

    @Volatile
    private var pending: Pair<Game, Long>? = null

    /** By game: the channel (its key) that played well after the first failed, and when. */
    private val worked = ConcurrentHashMap<String, Pair<String, Long>>()

    /** The game [channels] are for (the first one about to open). */
    fun set(key: String, channels: List<LiveTvChannel>) {
        pending = if (channels.size > 1) Game(key, channels) to System.currentTimeMillis() else null
    }

    /** The game the player opens [url] for (its first channel), taken once; null for any other channel. */
    fun take(url: String): Game? {
        val (game, at) = pending ?: return null
        if (System.currentTimeMillis() - at > FRESH_MS) {
            pending = null
            return null
        }
        if (!game.channels.first().isOpenedBy(url)) return null
        pending = null
        return game
    }

    /** The game the player is about to open [url] for (not taken: [take] still gives it), or null. */
    fun pendingFor(url: String): Game? {
        val (game, at) = pending ?: return null
        if (System.currentTimeMillis() - at > FRESH_MS) return null
        return game.takeIf { it.channels.first().isOpenedBy(url) }
    }

    /**
     * RCTV (owner: "¿cómo tú no puedes saber antes?"): the game about to open [url] opens with
     * [channel] instead (its video was arriving and [url]'s wasn't): [channel] first, the others after.
     */
    fun openWith(url: String, channel: LiveTvChannel) {
        val (game, at) = pending ?: return
        if (!game.channels.first().isOpenedBy(url)) return
        pending = Game(game.key, listOf(channel) + game.channels.filter { it !== channel }) to at
    }

    /** [channel] played well for the game [key] (another failed before it). */
    fun noteWorked(key: String, channel: LiveTvChannel) {
        worked[key] = keyOf(channel) to System.currentTimeMillis()
        if (worked.size > MAX_GAMES) worked.clear()
    }

    /** [channels] with the one that played well for the game [key] lately first. */
    fun withWorkedFirst(key: String, channels: List<LiveTvChannel>): List<LiveTvChannel> {
        val (channelKey, at) = worked[key] ?: return channels
        if (System.currentTimeMillis() - at > WORKED_KEPT_MS) {
            worked.remove(key)
            return channels
        }
        val good = channels.firstOrNull { keyOf(it) == channelKey } ?: return channels
        return listOf(good) + channels.filter { it !== good }
    }

    /** One channel whatever version of it. */
    fun keyOf(channel: LiveTvChannel): String = LiveTvChannelVersions.channelKey(channel.streamUrl)

    /** [url] is this channel (any version of it, or its address as it was opened). */
    fun LiveTvChannel.isOpenedBy(url: String): Boolean =
        streamUrl == url || LiveTvChannelVersions.channelKey(url) == keyOf(this)

    private const val FRESH_MS = 60_000L
    /** A game lasts a few hours: what worked is kept that long. */
    private const val WORKED_KEPT_MS = 4L * 60 * 60 * 1000
    private const val MAX_GAMES = 50
}
