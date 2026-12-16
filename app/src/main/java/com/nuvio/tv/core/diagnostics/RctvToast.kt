package com.nuvio.tv.core.diagnostics

import android.content.Context
import android.widget.Toast

/**
 * RCTV (owner: every error on screen goes to Sentry, [ScreenErrors]): the app's toasts. Same as
 * [Toast.makeText]; a toast whose words are an error ([ScreenErrorRules.looksLikeError]: "Couldn't
 * play this recording", "Too many people are watching"...) is also sent, as it shows.
 */
object RctvToast {

    fun makeText(context: Context, text: CharSequence?, duration: Int): Toast {
        report(text)
        return Toast.makeText(context, text, duration)
    }

    fun makeText(context: Context, resId: Int, duration: Int): Toast {
        report(runCatching { context.getText(resId) }.getOrNull())
        return Toast.makeText(context, resId, duration)
    }

    private fun report(text: CharSequence?) {
        runCatching { if (ScreenErrorRules.looksLikeError(text)) ScreenErrors.shown("toast", text) }
    }
}
