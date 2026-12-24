package com.nuvio.tv.core.voice

import io.sentry.Sentry
import io.sentry.SentryLevel

/**
 * RCTV (owner, 24 Dec 2026: "un aviso a Sentry que diga qué botón manda tu control"): which
 * Google window the remote's mic button opened over RCTV, and whether RCTV took it. Once per kind
 * and window per app session, so a test press shows in Sentry without filling it.
 */
object MicButtonNotes {
    private val sent = mutableSetOf<String>()

    @Synchronized
    fun note(taken: Boolean, from: String, window: String, moved: Boolean) {
        if (!sent.add("$taken|$from|$window")) return
        runCatching {
            if (!Sentry.isEnabled()) return
            val title = if (taken) "Mic button: RCTV took it from Google" else "Mic button: a voice window opened over RCTV"
            Sentry.captureMessage(title, SentryLevel.INFO) { scope ->
                scope.setFingerprint(listOf("rctv-mic-button", if (taken) "taken" else "seen", from))
                scope.setTag("mic.taken", taken.toString())
                scope.setTag("mic.from", from.ifBlank { "unknown" })
                scope.setTag("mic.moved", moved.toString())
                scope.setExtra("mic.window", window)
            }
        }
    }
}
