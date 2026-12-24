package com.nuvio.tv.core.voice

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * RCTV (owner, 24 Dec 2026: "cuando yo le dé al micrófono... llegue a la aplicación"): Android TV
 * hands the remote's Google button to Google before any app sees it. Turned on once in the TV's
 * Accessibility settings ("RCTV Mic Button"), this sees only which app's window opens: never what's
 * on the screen, never the keys pressed. When Google's voice opens right over RCTV, RCTV's screen
 * comes back in front (Google's window goes behind it) and RCTV listens instead. Outside RCTV,
 * Google works as always. In a small process of its own (":mic"), so it never holds the app's memory.
 */
class MicButtonWatcher : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private var rule: MicWindowRule? = null

    override fun onServiceConnected() {
        rule = MicWindowRule(packageName)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!VoiceControl.ENABLED) return
        val pkg = event.packageName?.toString() ?: return
        val window = event.className?.toString().orEmpty()
        val windows = rule ?: MicWindowRule(packageName).also { this.rule = it }
        when (windows.onWindow(pkg, SystemClock.elapsedRealtime())) {
            MicWindowRule.Step.TAKE -> takeFromGoogle(pkg, window)
            MicWindowRule.Step.SEEN -> tellApp(ACTION_SEEN, pkg, window, moved = false)
            MicWindowRule.Step.NOTHING -> Unit
        }
    }

    private fun takeFromGoogle(pkg: String, window: String) {
        // RCTV's own screen back in front: Google's window goes behind it.
        val moved = runCatching {
            val task = (getSystemService(ACTIVITY_SERVICE) as ActivityManager).appTasks.firstOrNull()
            task?.moveToFront()
            task != null
        }.getOrDefault(false)
        // A moment for Google to let go of the microphone, then RCTV listens.
        main.postDelayed({ tellApp(ACTION_MIC, pkg, window, moved) }, LISTEN_AFTER_MS)
    }

    /** To the app's screen (MainActivity): only this app can send or receive it. */
    private fun tellApp(action: String, pkg: String, window: String, moved: Boolean) {
        runCatching {
            sendBroadcast(
                Intent(action)
                    .setPackage(packageName)
                    .putExtra(EXTRA_FROM, pkg.take(MAX_NAME))
                    .putExtra(EXTRA_WINDOW, window.take(MAX_NAME))
                    .putExtra(EXTRA_MOVED, moved)
            )
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val ACTION_MIC = "com.nuvio.tv.voice.MIC_FROM_GOOGLE"
        const val ACTION_SEEN = "com.nuvio.tv.voice.VOICE_WINDOW_SEEN"
        const val EXTRA_FROM = "from"
        const val EXTRA_WINDOW = "window"
        const val EXTRA_MOVED = "moved"
        const val PROCESS_SUFFIX = ":mic"
        private const val LISTEN_AFTER_MS = 300L
        private const val MAX_NAME = 120
    }
}
