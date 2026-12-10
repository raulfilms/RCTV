package com.nuvio.tv.core.diagnostics

import android.os.SystemClock
import com.nuvio.tv.domain.model.SportsEvent
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.protocol.Message

/**
 * RCTV (owner: on Julio's TV a live game "says it's finding the game and does nothing"; on the
 * owner's it plays): a live game chosen in Sports whose channel wasn't found, or whose search
 * failed, noted in Sentry with the guide as it was then (how many channels and programs, whether
 * they were still loading, how old), so the reason shows without the TV in hand. Never a stream's
 * address (it carries the IPTV login) nor the provider's name. At most one note per game and
 * [MAX_PER_HOUR] an hour. Only when sending errors is on.
 */
object GameLookupNotes {
    const val NOT_FOUND = "game not found on the channels"
    const val FAILED = "game search failed"

    private const val MAX_PER_HOUR = 12
    private const val HOUR_MS = 3_600_000L

    private val noted = HashSet<String>()
    private val sentTimes = ArrayDeque<Long>()

    /** The search stopped on an error (it opened the game's page instead). */
    fun failed(event: SportsEvent, error: Throwable) {
        note(FAILED, event, mapOf("error" to error.javaClass.simpleName.ifBlank { "unknown" }))
    }

    /** No channel showed the game; [details] is the guide's state then (numbers and yes/no only). */
    fun notFound(event: SportsEvent, details: Map<String, String>) {
        note(NOT_FOUND, event, details)
    }

    /**
     * RCTV (Julio's TV: a game's channel opened and was gone in under a second): the player opened
     * for a game closed within seconds; [details] says what closed it (the player itself, or another
     * screen taking its place) and its state then.
     */
    fun closedRightAway(event: SportsEvent, details: Map<String, String>) {
        note(CLOSED_RIGHT_AWAY, event, details)
    }

    const val CLOSED_RIGHT_AWAY = "game player closed right away"

    private fun note(outcome: String, event: SportsEvent, details: Map<String, String>) {
        if (!Sentry.isEnabled()) return
        runCatching {
            if (!allowed("$outcome|${event.id}")) return@runCatching
            val clean = details.mapValues { (_, value) ->
                com.nuvio.tv.core.bugreport.BugReportRedactor.redact(value).take(200)
            }
            val sentryEvent = SentryEvent().apply {
                level = SentryLevel.WARNING
                logger = "rctv.game-lookup"
                message = Message().apply { formatted = "Sports: $outcome" }
                fingerprints = listOf("rctv-game-lookup", outcome)
                setTag("rctv.game_outcome", outcome)
                event.leagueName?.takeIf { it.isNotBlank() }?.let { setTag("rctv.league", it.take(60)) }
                com.nuvio.tv.core.rctvcontrol.RctvIptvConnections.allowed?.let { setTag("rctv.iptv_connections", it.toString()) }
                setExtra("game", event.name.take(120))
                clean.forEach { (key, value) -> setExtra(key, value) }
            }
            Sentry.captureEvent(sentryEvent)
        }
    }

    @Synchronized
    private fun allowed(key: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        while (sentTimes.isNotEmpty() && now - sentTimes.first() > HOUR_MS) sentTimes.removeFirst()
        if (sentTimes.size >= MAX_PER_HOUR) return false
        if (!noted.add(key)) return false
        if (noted.size > 200) noted.clear()
        sentTimes.addLast(now)
        return true
    }
}
