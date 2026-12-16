package com.nuvio.tv.core.diagnostics

import android.os.SystemClock
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.protocol.Message

/**
 * RCTV (owner: "cuando salga un error en la pantalla, ese mismo error me lo manden ... yo no voy a
 * estar diciendo a todo el mundo, mira, tomen foto"): every error the viewer sees on the TV goes to
 * Sentry as it shows, with the same words, the screen it was on and (from Sentry's scope, see
 * [SentryWho]) whose account, TV and profile. Sentry emails each one (its alert "RCTV: every error
 * from the TVs by email").
 *
 * The words are cleaned of addresses, keys and logins first ([com.nuvio.tv.core.bugreport.BugReportRedactor]).
 * The same message on the same screen goes at most once a minute, and at most 60 an hour from a TV
 * ([ScreenErrorRules]). Never throws: a report that can't go is left.
 */
object ScreenErrors {

    private val sent = ArrayDeque<Long>()
    private val lastByKey = HashMap<String, Long>()

    /**
     * The error [text] was shown at [where] ("toast", "error screen", "player"...), with [details]
     * (what was playing, which channel...: never an address).
     */
    fun shown(where: String, text: CharSequence?, details: Map<String, String> = emptyMap()) {
        val words = text?.toString()?.trim().orEmpty()
        if (words.isEmpty() || !Sentry.isEnabled()) return
        runCatching {
            val clean = com.nuvio.tv.core.bugreport.BugReportRedactor.redact(words).take(300)
            val screen = SessionTrail.screenName()
            val place = where.trim().take(60).ifEmpty { "screen" }
            val group = ScreenErrorRules.groupOf(clean)
            Sentry.addBreadcrumb(
                Breadcrumb().apply {
                    category = "screen.error"
                    type = "error"
                    level = SentryLevel.ERROR
                    message = "$place on $screen: $clean"
                }
            )
            val allowed = synchronized(this) {
                ScreenErrorRules.allowed("$place|$screen|$group", SystemClock.elapsedRealtime(), sent, lastByKey)
            }
            if (!allowed) return@runCatching
            val event = SentryEvent().apply {
                level = SentryLevel.ERROR
                logger = "rctv.on-screen"
                message = Message().apply { formatted = "On screen: ${clean.take(160)}" }
                fingerprints = listOf("rctv-on-screen", place, group)
                setTag("rctv.shown_as", place)
                setTag("rctv.screen", screen.take(60))
                setExtra("words", clean)
                SessionTrail.playingNow()?.let { setExtra("playing", it.take(200)) }
                details.forEach { (key, value) ->
                    setExtra(key, com.nuvio.tv.core.bugreport.BugReportRedactor.redact(value).take(200))
                }
            }
            Sentry.captureEvent(event)
        }
    }
}
