package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.dvr.DvrRecording
import com.nuvio.tv.ui.navigation.Screen

/**
 * RCTV (owner, 22 Dec 2026: "todas las grabaciones deben utilizar exactamente el reproductor real de
 * Live TV… nunca el canal IPTV en directo"): the channel a recording plays on in the live TV player
 * when the Guide doesn't have it (or hasn't loaded yet): the recording's own channel, as information
 * only (its name and logo; no address: nothing of the IPTV is opened for it).
 */
fun recordingChannel(recording: DvrRecording): com.nuvio.tv.domain.model.LiveTvChannel =
    com.nuvio.tv.domain.model.LiveTvChannel(
        id = com.nuvio.tv.ui.screens.livetv.LiveEventLibrary.channelIdOf(recording.eventKey)
            ?: "dvr-channel:${recording.channelName.ifBlank { recording.id }}",
        name = recording.channelName.ifBlank { recording.title },
        streamUrl = "",
        logoUrl = recording.channelLogo
    )

/**
 * RCTV (owner, 17 Dec 2026: "no me pongas el canal, yo quiero ver lo que está grabado… en el mismo
 * player que tiene Live TV… que salga rápido, ya está grabado"): the recording plays at once from its
 * own playlist, from [fromMs] (its start when not given), on its channel in the live TV player
 * ([LiveDvrHandoff.open]): never the channel live first, and without waiting for the Guide (a Guide
 * still loading, or slower than a minute, used to leave the channel live). RCTV (owner, 22 Dec): always
 * the live TV player, also when the Guide doesn't have its channel or hasn't loaded ([recordingChannel]):
 * the movies' player never plays a recording. Null when it can't be watched yet or its playlist couldn't
 * be had.
 */
suspend fun dvrOpenRoute(
    recording: DvrRecording,
    guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
    fromMs: Long?,
    playUrl: suspend (DvrRecording) -> String?
): String? {
    if (!recording.playable) return null
    // RCTV (owner, the SHIELD, 1 Jan 2027: froze and closed here): the Guide has thousands of channels,
    // so its channel is never looked for on the screen's own thread.
    val channel = guide?.takeUnless { it.isPreview }
        ?.let {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.nuvio.tv.data.dvr.DvrLinks.channelOf(recording, it.channels, it.allChannels)
            }
        }
        ?: recordingChannel(recording)
    val url = playUrl(recording)?.takeIf { it.isNotBlank() } ?: return null
    // RCTV Key Plays (owner, 23 Dec 2026): "catch up through key plays" chosen: at that play.
    val keyPlaysAt = LiveKeyPlaysHandoff.take(recording.id)
    val from = (keyPlaysAt ?: fromMs ?: recording.startMs).coerceAtLeast(recording.recordedFromMs)
    val until = when {
        recording.status == com.nuvio.tv.data.dvr.DvrStatus.RECORDING -> Long.MAX_VALUE
        recording.durationSeconds > 0L -> recording.recordedFromMs + recording.durationSeconds * 1000L
        else -> recording.endedAtMs ?: recording.endMs
    }
    LiveDvrHandoff.open(
        channel,
        LiveDvrStart(
            url = url,
            startPositionMs = recording.positionAt(from),
            segmentStartMs = recording.recordedFromMs,
            segmentEndMs = until,
            cloud = true,
            recordingId = recording.id,
            keyPlays = keyPlaysAt != null
        ),
        recording
    )
    return Screen.Player.createRoute(
        streamUrl = url,
        title = channel.name,
        contentType = "live",
        contentName = channel.name,
        logo = channel.logoUrl,
        // The address has no extension: this says it's an HLS playlist.
        filename = "recording.m3u8"
    )
}

/**
 * RCTV (owner: "Resume from last watch"): a recording from where this profile left it ([resumeMs],
 * ms into it) or, null, from its beginning, on its channel in the live TV player ([dvrOpenRoute]),
 * always (asked twice for its playlist). Null when its playlist couldn't be had.
 */
suspend fun dvrPlayRoute(
    recording: DvrRecording,
    resumeMs: Long?,
    guide: com.nuvio.tv.ui.screens.livetv.LiveGuideSnapshot?,
    playUrl: suspend (DvrRecording) -> String?
): String? {
    val fromMs = resumeMs?.let { recording.recordedFromMs + it }
    return dvrOpenRoute(recording, guide, fromMs, playUrl) ?: dvrOpenRoute(recording, guide, fromMs, playUrl)
}

/**
 * RCTV Key Plays (owner, 23 Dec 2026): where [recording]'s key plays begin when chosen: from where
 * this profile left it while the game is still on ("Catch up with Key Plays", [resumeMs] into it),
 * else the game's first play ("Catch up to live through key plays", "Watch Key Plays"). Null: none
 * to offer (none yet, or none after where it was left).
 */
fun keyPlaysBeginAt(
    recording: DvrRecording,
    keyPlays: com.nuvio.tv.data.dvr.DvrKeyPlays?,
    live: Boolean,
    resumeMs: Long?
): Long? {
    if (keyPlays == null || keyPlays.plays.isEmpty()) return null
    val from = if (live && resumeMs != null) recording.recordedFromMs + resumeMs else recording.recordedFromMs
    return KeyPlaysRun.startAt(keyPlays, recording.recordedFromMs, from)
}

/**
 * RCTV Key Plays: a recorded game of a sport with key plays always asks how to begin (its key plays
 * are a choice), also when it would otherwise just play from its start.
 */
fun asksForKeyPlays(recording: DvrRecording): Boolean =
    com.nuvio.tv.data.dvr.KeyPlaysFeature.ENABLED && recording.playable && !recording.espnEventId.isNullOrBlank() &&
        com.nuvio.tv.data.dvr.DvrKeyPlays.isSportWithKeyPlays(recording.espnLeague)
