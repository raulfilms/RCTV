package com.nuvio.tv.core.diagnostics

import android.os.Process
import android.os.SystemClock
import io.sentry.Attachment
import io.sentry.Breadcrumb
import io.sentry.Hint
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.protocol.Message
import java.util.concurrent.Executors

/**
 * RCTV (owner: every channel that stalls noted in Sentry): a live channel's stop and what the app
 * did about it ("seamless switch", "reconnected"...), with the channel's
 * name, why and how long; never the stream's address (it carries the IPTV login) nor the
 * provider's name. Grouped by what happened, not one issue per stop; at most one note per channel
 * a minute and [MAX_PER_HOUR] an hour (a channel stalling over and over doesn't fill Sentry).
 * Only when sending errors is on.
 */
object LiveStopNotes {
    const val SEAMLESS = "seamless switch"
    const val SEAMLESS_NO_PICTURE = "seamless switch, no picture after"
    const val SEAMLESS_FAILED = "seamless switch failed"
    const val RECONNECT = "reconnected (picture stopped)"
    const val RECONNECT_OTHER_VERSION = "reconnected to the channel's other version"
    const val GAME_OTHER_CHANNEL = "game moved to another channel"
    /** RCTV (owner: "¿cómo tú no puedes saber antes?"): read before it played, another version (or channel) opened. */
    const val CHECKED_OTHER = "checked before playing: another version"
    /** RCTV (owner, 29 Dec 2026): every way on the Main failed: the channel opened on the Backup IPTV. */
    const val BACKUP = "the Main failed: played on the Backup"
    /** RCTV: every way on the Main failed and the Backup didn't have the channel (or couldn't be read). */
    const val BACKUP_NOT_FOUND = "the Main failed: not on the Backup"

    /** RCTV time-shift (owner, 1 Jan 2027): a channel through the account's VPS stopped and went on by itself. */
    const val VPS = "stopped (through the VPS)"

    private const val MAX_PER_HOUR = 30
    private const val PER_CHANNEL_SPACING_MS = 60_000L
    private const val HOUR_MS = 3_600_000L

    private val lastByChannel = HashMap<String, Long>()
    private val sentTimes = ArrayDeque<Long>()

    fun note(outcome: String, channel: String?, details: Map<String, String>) {
        if (!Sentry.isEnabled()) return
        runCatching {
            val name = channel?.trim()?.take(80)?.ifEmpty { null } ?: "unknown channel"
            val clean = details.mapValues { (_, value) -> com.nuvio.tv.core.bugreport.BugReportRedactor.redact(value).take(200) }
            Sentry.addBreadcrumb(
                Breadcrumb().apply {
                    category = "live.stop"
                    type = "info"
                    level = SentryLevel.WARNING
                    message = "$outcome: $name " + clean.entries.joinToString(" ") { "${it.key}=${it.value}" }
                }
            )
            if (!allowed(name)) return@runCatching
            val event = SentryEvent().apply {
                level = SentryLevel.WARNING
                logger = "rctv.live-stop"
                message = Message().apply { formatted = "Live channel stop: $outcome" }
                fingerprints = listOf("rctv-live-stop", outcome)
                setTag("rctv.live_outcome", outcome)
                setTag("rctv.channel", name)
                com.nuvio.tv.core.rctvcontrol.RctvIptvConnections.allowed?.let { setTag("rctv.iptv_connections", it.toString()) }
                clean.forEach { (key, value) -> setExtra(key, value) }
            }
            // RCTV (owner, 24 Dec 2026: "verifícate los canales en vivo"): with the TV's own log of
            // that moment (what the provider answered), cleaned as bug reports' are; read off the
            // player's thread. It changes nothing in how channels load.
            sender.execute {
                runCatching {
                    // No log (the TV doesn't allow it): the note goes as before.
                    val log = runCatching { ownLog() }.getOrDefault("")
                    if (log.isBlank()) Sentry.captureEvent(event)
                    else Sentry.captureEvent(event, Hint.withAttachment(Attachment(log.toByteArray(Charsets.UTF_8), "app-log.txt", "text/plain")))
                }
            }
        }
    }

    /** One report at a time, in the background. */
    private val sender = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "rctv-live-stop").apply { isDaemon = true }
    }

    /** The app's own last [LOG_LINES] log lines (Android lets an app read its own), each cleaned. */
    private fun ownLog(): String {
        val process = ProcessBuilder("logcat", "-d", "-v", "time", "-t", LOG_LINES.toString(), "--pid=${Process.myPid()}")
            .redirectErrorStream(true)
            .start()
        return try {
            val text = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().useLines { lines ->
                        for (line in lines) {
                            if (text.length > LOG_MAX_CHARS) break
                            val clean = com.nuvio.tv.core.bugreport.BugReportRedactor.redact(line).take(LOG_LINE_MAX)
                            synchronized(text) { text.append(clean).append('\n') }
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            // Never waits long: what was read by then goes.
            reader.join(LOG_TIMEOUT_MS)
            synchronized(text) { text.toString() }
        } finally {
            runCatching { process.destroy() }
        }
    }

    private const val LOG_LINES = 300
    private const val LOG_MAX_CHARS = 60_000
    private const val LOG_LINE_MAX = 400
    private const val LOG_TIMEOUT_MS = 3_000L

    @Synchronized
    private fun allowed(channel: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        while (sentTimes.isNotEmpty() && now - sentTimes.first() > HOUR_MS) sentTimes.removeFirst()
        if (sentTimes.size >= MAX_PER_HOUR) return false
        val last = lastByChannel[channel]
        if (last != null && now - last < PER_CHANNEL_SPACING_MS) return false
        lastByChannel[channel] = now
        if (lastByChannel.size > 200) lastByChannel.clear()
        sentTimes.addLast(now)
        return true
    }
}
