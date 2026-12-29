package com.nuvio.tv.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.nuvio.tv.R
import com.nuvio.tv.core.rctvcontrol.RctvAccessManager
import com.nuvio.tv.core.rctvcontrol.RctvPlaybackStart
import kotlinx.coroutines.delay

/** RCTV Control: this TV's account (activation, plan, playback limits); null where nothing provides it. */
val LocalRctvAccess = compositionLocalOf<RctvAccessManager?> { null }

/**
 * RCTV Control: while the player is open the account's website knows what this TV plays, so each
 * account keeps its limits (live TV on 2 TVs at once, movies and series on as many as the owner
 * set). When there's no room, or the plan no longer has live TV, [onStop] closes the player with
 * the message to show. Without a connection it plays.
 *
 * RCTV (owner: "no puede volver a pasar"; Julio's TV upstairs, off, still counted as watching):
 * only while the app is on screen. The app left (Home, the TV or the box off, asleep), this TV's
 * playback is let go at once and nothing more is told; back on screen, it's asked for again.
 *
 * @param kind "iptv" for live TV, "vod" for movies and episodes.
 * @param followsLiveBackup RCTV (owner, 29 Dec 2026): this guards the player's own live playback, so
 * when its channel goes on in the profile's Backup IPTV (the Main failed), this TV's session is the
 * Backup's while it lasts (that profile's "TVs at once"), and back on the Main, the Main's again.
 */
@Composable
fun RctvPlaybackGuard(kind: String, title: String, followsLiveBackup: Boolean = false, onStop: (messageRes: Int) -> Unit) {
    val access = LocalRctvAccess.current ?: return
    val latestOnStop by rememberUpdatedState(onStop)
    val session = remember { arrayOfNulls<String>(1) }
    val backupState = if (followsLiveBackup && kind == "iptv") {
        com.nuvio.tv.ui.screens.player.LiveIptvBackup.session.collectAsState()
    } else {
        null
    }
    val backup = backupState?.value
    // The Backup's session this guard held last: let go when the channel is back on the Main.
    val heldBackup = remember { arrayOfNulls<String>(1) }

    LaunchedEffect(kind, title, backup) {
        val foreground = com.nuvio.tv.core.runtime.AppForeground
        if (backup != null) {
            // The website already ended this TV's Main when it gave the Backup's session.
            var id: String? = backup.sessionId
            var beatSeconds = BACKUP_BEAT_SECONDS
            session[0] = id
            heldBackup[0] = id
            while (true) {
                if (!foreground.isForeground.value) {
                    session[0]?.let(access::releasePlayback)
                    session[0] = null
                    heldBackup[0] = null
                    id = null
                    foreground.awaitForeground()
                }
                if (id == null) {
                    when (val start = access.startBackupPlayback(backup.slot, backup.title)) {
                        is RctvPlaybackStart.Denied -> {
                            latestOnStop(messageFor(start.reason))
                            return@LaunchedEffect
                        }
                        RctvPlaybackStart.Unchecked -> {
                            delay(UNCHECKED_RETRY_MS)
                            continue
                        }
                        is RctvPlaybackStart.Allowed -> {
                            id = start.sessionId
                            beatSeconds = start.beatSeconds
                            session[0] = id
                            heldBackup[0] = id
                        }
                    }
                }
                delay(beatSeconds * 1000L)
                if (!foreground.isForeground.value) continue
                when (access.beatPlayback(id ?: continue)) {
                    "PLAN_ENDED" -> {
                        session[0] = null
                        heldBackup[0] = null
                        latestOnStop(R.string.rctv_playback_plan_ended)
                        return@LaunchedEffect
                    }
                    // Lost (the TV was away too long): asked for again.
                    "ENDED" -> id = null
                    else -> Unit
                }
            }
        }
        heldBackup[0]?.let { id ->
            if (session[0] == id) session[0] = null
            access.releasePlayback(id)
        }
        heldBackup[0] = null
        // Kept at once, so one granted just as the app left is let go too.
        suspend fun ask(): RctvPlaybackStart =
            access.startPlayback(kind, title).also { if (it is RctvPlaybackStart.Allowed) session[0] = it.sessionId }
        while (true) {
            // Off screen: nothing held and nothing told (the app let go of it as it left; nothing
            // redraws while it's away, so this loop checks for itself). Back on screen: asked again.
            if (!foreground.isForeground.value) {
                session[0]?.let(access::releasePlayback)
                session[0] = null
                foreground.awaitForeground()
            }
            var start = ask()
            playing@ while (true) {
                if (!foreground.isForeground.value) break@playing
                when (val current = start) {
                    is RctvPlaybackStart.Denied -> {
                        latestOnStop(messageFor(current.reason))
                        return@LaunchedEffect
                    }
                    RctvPlaybackStart.Unchecked -> {
                        // No answer: it plays, and asks again in a minute.
                        delay(UNCHECKED_RETRY_MS)
                        if (!foreground.isForeground.value) break@playing
                        start = ask()
                    }
                    is RctvPlaybackStart.Allowed -> {
                        session[0] = current.sessionId
                        delay(current.beatSeconds * 1000L)
                        if (!foreground.isForeground.value) break@playing
                        when (access.beatPlayback(current.sessionId)) {
                            "PLAN_ENDED" -> {
                                session[0] = null
                                latestOnStop(R.string.rctv_playback_plan_ended)
                                return@LaunchedEffect
                            }
                            // Lost (the TV was away too long): asked for again.
                            "ENDED" -> start = ask()
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { session[0]?.let(access::releasePlayback) }
    }
}

@StringRes
private fun messageFor(reason: String): Int = when (reason) {
    "TOO_MANY_IPTV" -> R.string.rctv_playback_too_many_iptv
    "TOO_MANY_VOD" -> R.string.rctv_playback_too_many_vod
    "NO_IPTV_IN_PLAN" -> R.string.rctv_playback_no_iptv
    // RCTV (the Backup IPTV): that profile's Backup user on all its TVs at once, or taken away.
    "TOO_MANY_BACKUP" -> R.string.rctv_playback_too_many_backup
    "NO_BACKUP" -> R.string.rctv_playback_no_backup
    else -> R.string.rctv_playback_too_many_vod
}

private const val UNCHECKED_RETRY_MS = 60_000L
/** RCTV (the Backup IPTV): how often the Backup's session is told it's still on, until the website says. */
private const val BACKUP_BEAT_SECONDS = 60
