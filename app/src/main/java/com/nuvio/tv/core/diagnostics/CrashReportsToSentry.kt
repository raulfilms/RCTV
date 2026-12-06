package com.nuvio.tv.core.diagnostics

import com.nuvio.tv.core.bugreport.BugReportRedactor
import io.sentry.Attachment
import io.sentry.Hint
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.protocol.Message

/**
 * RCTV (owner: "every error in Sentry, sometimes it isn't there"): every error the app shows when it
 * opens (it closed on an error last time, the system closed it with no error, a helper's error) also
 * goes to Sentry, as the TV showed it: a close the system made with no error (memory, a native
 * crash on a TV whose Android doesn't say), or an error Sentry couldn't send (out of memory), never
 * reaches Sentry otherwise. Cleaned first like a bug report: no address past its site, no login,
 * key or token. Grouped by kind ("system exit on home", the error's class), not one issue each time.
 */
object CrashReportsToSentry {

    private const val MAX_MESSAGE_CHARS = 7_500

    /** [report] as the TV showed it; [helper]: a helper's error, the app kept going. */
    fun send(report: String, helper: Boolean) {
        if (report.isBlank() || !Sentry.isEnabled()) return
        runCatching {
            val clean = BugReportRedactor.redact(report)
            val kind = kindOf(clean, helper)
            val event = SentryEvent().apply {
                level = if (helper) SentryLevel.WARNING else SentryLevel.FATAL
                logger = "rctv.closed-on-tv"
                message = Message().apply {
                    formatted = (kind.title + "\n\n" + clean).take(MAX_MESSAGE_CHARS)
                }
                fingerprints = listOf("rctv-closed-on-tv") + kind.group
                setTag("rctv.report", if (helper) "helper" else "app-closed")
                kind.screen?.let { setTag("rctv.screen", it) }
                clean.lineSequence().firstOrNull()?.substringBefore(" · ")?.trim()
                    ?.takeIf { it.isNotEmpty() }?.let { setTag("rctv.closed_at", it) }
            }
            val hint = Hint.withAttachment(Attachment(clean.toByteArray(Charsets.UTF_8), "report.txt", "text/plain"))
            Sentry.captureEvent(event, hint)
        }
    }

    internal data class Kind(val title: String, val group: List<String>, val screen: String?)

    /** "Closed on the TV: system exit (no error given) on home", "Closed on the TV: java.lang.OutOfMemoryError: …". */
    internal fun kindOf(report: String, helper: Boolean): Kind {
        val lines = report.lines()
        val screen = lines.firstOrNull { it.startsWith("screen: ") }
            ?.removePrefix("screen: ")?.substringBefore(" (")?.trim()?.takeIf { it.isNotEmpty() }
        val prefix = if (helper) "Helper error (the app kept going): " else "Closed on the TV: "
        if (lines.firstOrNull()?.trim()?.endsWith("system exit") == true) {
            val reason = lines.firstOrNull { it.startsWith("reason: ") }?.removePrefix("reason: ")?.trim().orEmpty()
            val short = when {
                reason.startsWith("closed with no error") -> "no error given"
                reason.isEmpty() -> "unknown"
                else -> reason.substringBefore(" (").trim()
            }
            val title = prefix + "system exit ($short)" + (screen?.let { " on $it" } ?: "")
            return Kind(title, listOf(if (helper) "helper" else "app", "system-exit", short, screen.orEmpty()), screen)
        }
        val error = lines.drop(1).firstOrNull { ERROR_LINE.containsMatchIn(it) }?.trim()
            ?: lines.drop(1).firstOrNull { it.isNotBlank() }?.trim()
            ?: "unknown error"
        val errorClass = error.substringBefore(':').trim().take(120)
        return Kind(prefix + error.take(150), listOf(if (helper) "helper" else "app", "error", errorClass), screen)
    }

    private val ERROR_LINE = Regex("""^\s*[A-Za-z_$][\w.$]*(Exception|Error|Throwable)\b""")
}
