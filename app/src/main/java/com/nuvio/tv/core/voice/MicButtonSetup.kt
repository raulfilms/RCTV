package com.nuvio.tv.core.voice

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import java.time.LocalDate

/**
 * RCTV (owner, 24 Dec 2026: "que la aplicación me lo diga, yo le doy Go to Settings ... y ya"): Android
 * lets no app turn its own Accessibility service on, so RCTV asks on Home ("Turn on the mic button",
 * every TV, once a day until it's on) and opens the TV's Accessibility settings, at RCTV Mic Button
 * itself when the TV can (Android 11 and later). The person turns it on there once.
 */
object MicButtonSetup {
    private const val PREFS = "rctv_mic_button"
    private const val KEY_ASKED_DAY = "asked_day"

    /** RCTV Mic Button ([MicButtonWatcher]) is on in the TV's Accessibility settings. */
    fun isOn(context: Context): Boolean {
        val component = ComponentName(context, MicButtonWatcher::class.java)
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val listed = runCatching {
            manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty().any {
                val service = it.resolveInfo?.serviceInfo
                service != null && service.packageName == component.packageName && service.name == component.className
            }
        }.getOrDefault(false)
        if (listed) return true
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        return enabled.split(':').any { ComponentName.unflattenFromString(it.trim()) == component }
    }

    /** Home asks today: the mic is RCTV's, RCTV Mic Button is off, and it wasn't asked today. */
    fun isDue(context: Context, today: String = LocalDate.now().toString()): Boolean {
        if (!VoiceControl.ENABLED || isOn(context)) return false
        return prefs(context).getString(KEY_ASKED_DAY, null) != today
    }

    /** Asked today (Not now, or Go to Settings): asked again tomorrow if it's still off. */
    fun asked(context: Context, today: String = LocalDate.now().toString()) {
        prefs(context).edit().putString(KEY_ASKED_DAY, today).apply()
    }

    /** The TV's Accessibility settings: at RCTV Mic Button when the TV can, else its list, else Settings. */
    fun openSettings(context: Context): Boolean {
        val component = ComponentName(context, MicButtonWatcher::class.java).flattenToString()
        val tries = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(Intent(Settings.ACTION_ACCESSIBILITY_DETAILS_SETTINGS).putExtra(Intent.EXTRA_COMPONENT_NAME, component))
            }
            add(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in tries) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // A TV without that screen says so (ActivityNotFoundException): the next one is tried.
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
