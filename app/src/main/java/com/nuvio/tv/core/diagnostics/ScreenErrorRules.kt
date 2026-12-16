package com.nuvio.tv.core.diagnostics

/**
 * RCTV (owner: "cualquier error que pase en la aplicación ... me llega automáticamente el correo con
 * Sentry"): which words on screen are an error, how one is grouped, and how often the same one goes
 * (pure rules, see [ScreenErrors]).
 */
object ScreenErrorRules {

    /** The same message on the same screen goes at most once in this long. */
    const val SAME_ONE_SPACING_MS = 60_000L

    /** At most this many an hour from a TV (a screen retrying over and over doesn't flood the email). */
    const val MAX_PER_HOUR = 60

    private const val HOUR_MS = 3_600_000L

    /** Words that make a message an error (the app's English, and Spanish for a TV set to Spanish). */
    private val errorWords = listOf(
        "error", "fail", "couldn't", "couldn’t", "could not", "can't", "can’t", "cannot", "unable",
        "unavailable", "not available", "isn't available", "isn’t available", "not found", "no streams",
        "too many", "invalid", "expired", "denied", "try again", "went wrong", "timed out", "no internet",
        "no connection", "offline", "isn't included", "isn’t included", "no longer included",
        "playback limit", "not on any channel", "wasn't found", "wasn’t found", "missing",
        "isn't installed", "isn’t installed", "isn't in your", "isn’t in your", "isn't on any", "isn’t on any",
        "is required",
        // Spanish
        "falló", "fallo", "no se pudo", "no pudo", "no está disponible", "no disponible", "inténtalo",
        "intenta de nuevo", "intenta otra vez", "demasiad", "inválid", "expiró", "venció",
        "no se encontr", "sin conexión", "no hay conexión", "algo salió mal"
    )

    /** The words shown are an error the owner wants to hear about. */
    fun looksLikeError(text: CharSequence?): Boolean {
        val lower = text?.toString()?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        return errorWords.any { it in lower }
    }

    /** How one message is grouped in Sentry: its numbers don't make another kind ("in 30s" = "in 12s"). */
    fun groupOf(text: String): String =
        text.trim().lowercase().replace(Regex("\\d+"), "#").replace(Regex("\\s+"), " ").take(120)

    /** Whether one more report may go now (keeps what was sent in [sent] and [lastByKey]). */
    fun allowed(
        key: String,
        nowMs: Long,
        sent: ArrayDeque<Long>,
        lastByKey: MutableMap<String, Long>
    ): Boolean {
        while (sent.isNotEmpty() && nowMs - sent.first() > HOUR_MS) sent.removeFirst()
        if (sent.size >= MAX_PER_HOUR) return false
        val last = lastByKey[key]
        if (last != null && nowMs - last < SAME_ONE_SPACING_MS) return false
        if (lastByKey.size > 300) lastByKey.clear()
        lastByKey[key] = nowMs
        sent.addLast(nowMs)
        return true
    }
}
