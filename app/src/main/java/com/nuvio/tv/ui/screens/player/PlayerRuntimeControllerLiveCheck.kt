package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import android.util.Log
import com.nuvio.tv.core.diagnostics.LiveStopNotes
import com.nuvio.tv.ui.screens.livetv.LiveTvChannelVersions
import com.nuvio.tv.ui.screens.livetv.LiveVersionScores
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * RCTV (owner: "¿cómo tú no puedes saber antes?… si un canal está malo y el otro canal está bueno"):
 * a live channel about to play ([url], the version that has stopped least here and on the account's
 * other TVs) is read a moment first ([LiveVersionCheck]). Good: it plays. Slow or nothing: its other
 * versions (never a lower quality), then the game's other channels when it was opened for a game,
 * are read the same way, one at a time, and the first good one plays (else the fastest; else [url]
 * as always). At most [LiveCheckRules.TOTAL_MS] more before the picture.
 *
 * Only for a channel the provider has more than once, or a game with other channels: with nothing
 * to turn to there's nothing to choose. The address and headers to open come back.
 */
internal suspend fun PlayerRuntimeController.checkedLiveStart(
    url: String,
    headers: Map<String, String>
): Pair<String, Map<String, String>> {
    if (!LiveVersionCheck.applies(url)) return url to headers
    val versions = LiveTvChannelVersions.of(url)
    val game = LiveGameChannels.pendingFor(url)
    if (versions.size < 2 && game == null) return url to headers
    val started = SystemClock.elapsedRealtime()
    val looked: LiveCheckChoice? = try {
        withTimeoutOrNull(LiveCheckRules.TOTAL_MS + 1_000L) {
            LiveCheckRules.choose(
                first = LiveCheckCandidate(url),
                probe = { candidate -> LiveVersionCheck.probe(candidate.url, if (candidate.channel == null) headers else emptyMap()) },
                alternatives = {
                    LiveVersionScores.alternatives(context, url).map { LiveCheckCandidate(it) } +
                        gameChannelsToCheck(game, url)
                },
                onBad = { candidate, _ -> LiveVersionScores.stopped(context, candidate.url) },
                elapsedMs = { SystemClock.elapsedRealtime() - started }
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    val choice = looked ?: return url to headers

    val took = SystemClock.elapsedRealtime() - started
    val summary = choice.tried.joinToString(", ") { (candidate, check) -> "${describeCandidate(candidate, versions)} ${check.describe()}" }
    Log.i(PlayerRuntimeController.TAG, "LIVE_CHECK: $summary in ${took}ms")
    val chosen = choice.chosen
    if (chosen.url == url) return url to headers

    LiveStopNotes.note(
        outcome = LiveStopNotes.CHECKED_OTHER,
        channel = _uiState.value.title,
        details = mapOf(
            "tried" to summary,
            "to" to describeCandidate(chosen, versions),
            "took_ms" to took.toString()
        )
    )
    val next = chosen.channel
    return if (next != null) {
        // Another channel showing the game: the game goes on from it, and its name shows.
        LiveGameChannels.openWith(url, next)
        _uiState.update { it.copy(title = next.name, contentName = next.name, logo = next.logoUrl ?: it.logo) }
        PlayerMediaSourceFactory.normalizePlaybackRequest(chosen.url, emptyMap()).let { it.url to it.headers }
    } else {
        // The channel's quality kept from now on is the one it opened with.
        LiveVersionScores.chosen(chosen.url)
        PlayerMediaSourceFactory.normalizePlaybackRequest(chosen.url, headers).let { it.url to it.headers }
    }
}

/** The game's other channels to read when [url] (its first) isn't getting its video: at most two. */
private suspend fun PlayerRuntimeController.gameChannelsToCheck(
    game: LiveGameChannels.Game?,
    url: String
): List<LiveCheckCandidate> {
    game ?: return emptyList()
    val entry = runCatching {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            com.nuvio.tv.ui.screens.livetv.LiveTvListEntryPoint::class.java
        )
    }.getOrNull()
    val sources = runCatching { entry?.liveTvDataStore()?.sources?.value?.filter { it.enabled }.orEmpty() }.getOrDefault(emptyList())
    val openedKey = LiveTvChannelVersions.channelKey(url)
    return LiveGameChannels.withWorkedFirst(game.key, game.channels)
        .filter { LiveGameChannels.keyOf(it) != openedKey && it.streamUrl != url }
        .take(2)
        .mapNotNull { channel ->
            val address = try {
                entry?.guideLoader()?.resolvePlaybackUrl(channel, sources) ?: channel.streamUrl
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                channel.streamUrl
            }
            address.takeIf { it.isNotBlank() && LiveVersionCheck.applies(it) }?.let {
                LiveCheckCandidate(LiveVersionScores.pick(context, it, opening = false), channel)
            }
        }
}

/** "version 2 of 3", or the game's other channel by name: never the address. */
private fun describeCandidate(candidate: LiveCheckCandidate, versions: List<String>): String =
    candidate.channel?.let { "the game's channel ${it.name.take(60)}" }
        ?: versions.indexOf(candidate.url).takeIf { it >= 0 }?.let { "version ${it + 1} of ${versions.size}" }
        ?: "the channel"
