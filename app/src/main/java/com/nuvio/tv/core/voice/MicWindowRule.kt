package com.nuvio.tv.core.voice

/**
 * RCTV (owner, 24 Dec 2026): which app is in front, from the windows that open (the only thing
 * [MicButtonWatcher] sees), and what to do when Google's voice opens: take it only when it opened
 * right over RCTV. Plain Kotlin, so it's tested on its own.
 */
internal class MicWindowRule(private val ownPackage: String) {

    enum class Step {
        /** Nothing to do. */
        NOTHING,
        /** Google's voice opened over RCTV: RCTV comes back in front and listens. */
        TAKE,
        /** Another voice or search window opened over RCTV: only noted (which one it was). */
        SEEN
    }

    private var front: String? = null
    private var tookAt: Long? = null
    private var rctvSinceTake = true

    /** The app in front, as last seen. */
    val inFront: String? get() = front

    fun onWindow(pkg: String, now: Long): Step {
        if (pkg.isBlank() || pkg in SYSTEM) return Step.NOTHING
        if (pkg == ownPackage) {
            front = pkg
            rctvSinceTake = true
            return Step.NOTHING
        }
        val overRctv = front == ownPackage
        if (pkg in GOOGLE_VOICE) {
            if (!overRctv) {
                front = pkg
                return Step.NOTHING
            }
            // RCTV stays the app in front (Google's window goes behind it). One press, one take:
            // Google's window says it opened more than once; another take needs RCTV seen back in
            // front first (or a while), so a Google window that didn't go never loops.
            val last = tookAt
            if (last != null && !rctvSinceTake && now - last < AGAIN_AFTER_MS) return Step.NOTHING
            if (last != null && now - last < SAME_PRESS_MS) return Step.NOTHING
            tookAt = now
            rctvSinceTake = false
            return Step.TAKE
        }
        front = pkg
        val voiceLike = VOICE_WORDS.any { pkg.contains(it, ignoreCase = true) }
        return if (overRctv && voiceLike) Step.SEEN else Step.NOTHING
    }

    companion object {
        /** Google's voice: the TV's Google app (Mi Box, Shield), the phone's Google app, Gemini. */
        val GOOGLE_VOICE = setOf(
            "com.google.android.katniss",
            "com.google.android.googlequicksearchbox",
            "com.google.android.apps.googleassistant",
            "com.google.android.apps.bard"
        )

        /** The TV's own bars and pop-ups (volume, notices): never the app in front. */
        val SYSTEM = setOf("android", "com.android.systemui")

        private val VOICE_WORDS = listOf("assist", "voice", "search", "gemini", "katniss")

        /** Google's window opening again within this is the same press. */
        const val SAME_PRESS_MS = 1_500L

        /** Without RCTV seen back in front, Google is taken again only after this. */
        const val AGAIN_AFTER_MS = 5_000L
    }
}
