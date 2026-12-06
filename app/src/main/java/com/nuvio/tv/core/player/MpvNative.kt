package com.nuvio.tv.core.player

import android.os.Build
import android.util.Log

/**
 * libmpv (the second player), loaded once and checked before it's used.
 *
 * Sentry RCTV-TV-3 (TCL TV, 32-bit Android 11, after 6½ hours open): switching to mpv closed the app:
 * "dlopen failed: couldn't reserve 5283840 bytes of address space for libmpv.so". A 32-bit app has
 * little address space, and after hours it can be too full to load a big library. Now, if libmpv
 * can't load, the app stays on ExoPlayer and says so, instead of closing. On a 32-bit TV it's also
 * loaded early (a few seconds after the first video), while there's still room.
 */
object MpvNative {
    private const val TAG = "MpvNative"
    /** The library's class that loads its native libraries when it's first used (see the crash). */
    private const val MPV_CLASS = "is.xyz.mpv.MPV"

    @Volatile
    private var loaded: Boolean? = null

    /** True when libmpv is loaded (it's loaded here the first time). */
    @Synchronized
    fun isAvailable(): Boolean {
        loaded?.let { return it }
        val ok = try {
            Class.forName(MPV_CLASS, true, MpvNative::class.java.classLoader)
            true
        } catch (e: LinkageError) {
            // UnsatisfiedLinkError (no room, missing library), ExceptionInInitializerError or
            // NoClassDefFoundError (a load that failed before): mpv can't be used in this run.
            Log.w(TAG, "libmpv can't be loaded: ${e.javaClass.simpleName}")
            false
        } catch (e: ClassNotFoundException) {
            Log.w(TAG, "libmpv isn't in this build")
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "libmpv can't be loaded: ${e.javaClass.simpleName}")
            false
        }
        loaded = ok
        return ok
    }

    /** It was tried and couldn't load (mpv isn't offered again in this run). */
    val knownUnavailable: Boolean
        get() = loaded == false

    /** Tried already (loaded or not). */
    val tried: Boolean
        get() = loaded != null

    /** A device that runs only 32-bit apps (little address space): libmpv is loaded early there. */
    val loadEarly: Boolean
        get() = Build.SUPPORTED_64_BIT_ABIS.isNullOrEmpty()
}
