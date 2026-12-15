package com.nuvio.tv.core.diagnostics

import android.os.SystemClock
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.protocol.Message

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
            Sentry.captureEvent(event)
        }
    }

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
