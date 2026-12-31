package com.nuvio.tv.core.diagnostics

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Debug
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * RCTV: when the app closes with no error to show (the system closed it for memory, or it crashed in
 * native code, on a TV whose Android doesn't say why), what it was doing is still known: every few
 * seconds the app notes which screen is on and how its memory and the TV's stand, and whether the
 * system asked it to free memory. A session that ended while the app was on screen and not closed
 * on purpose is shown the next time it opens, like a crash.
 */
object SessionTrail {

    private const val FILE_NAME = "last_session.txt"
    private const val EVERY_MS = 4_000L
    private const val RUNNING = "running"
    private const val AWAY = "away"
    private const val CLOSED_ON_PURPOSE = "closed"

    @Volatile private var appContext: Context? = null
    @Volatile private var state = AWAY
    @Volatile private var screen = "start"
    @Volatile private var screenSinceMs = System.currentTimeMillis()
    @Volatile private var memoryAsks = ""
    @Volatile private var previous: String? = null
    @Volatile private var previousNotes: String? = null
    private var startedActivities = 0

    // The screens this session went through, each with the most native memory seen on it ("home 210").
    private val path = ArrayList<String>()
    @Volatile private var screenPeakNativeMb = 0L
    // The images shown on the screen that's on (how many, how much memory), and the session's biggest.
    private var screenImages = 0
    private var screenImageBytes = 0L
    private val biggestImages = ArrayList<Pair<Long, String>>()

    // RCTV (RCTV-AUD-001): the process's memory by kind, as `dumpsys meminfo` shows it, so a close
    // for memory says what held it: software images and other native allocations count under
    // "native", GPU textures and buffers under "graphics". Reading it takes a moment (the process's
    // memory map is read), so it's read every few notes, on a new screen and when the system asks
    // for memory, never on the screen's thread.
    @Volatile private var memoryKinds = ""
    /** RCTV (Phase 2): when [memoryKinds] was read (it's older than the other lines). */
    @Volatile private var memoryKindsAt = ""
    @Volatile private var memoryKindsWanted = true
    // RCTV (owner, the TCL): on a 32-bit TV, what takes the app's room (address space), and when read.
    @Volatile private var room = ""
    @Volatile private var roomAt = ""
    private var roomReadAtMs = 0L
    private var notesSinceKinds = 0

    // RCTV (RCTV-AUD-001): native memory when the system last asked for memory and 2 s later (the app
    // frees images and runs a collection then): a big drop says garbage was waiting to be collected,
    // none says something holds it.
    @Volatile private var afterAsk = ""

    /** Each screen's openings with native memory at the first and latest (RCTV-AUD-001). */
    private val visits = ScreenVisits()

    /** Writes to the notes file one at a time (the notes thread, and an exit on the screen's thread). */
    private val fileLock = Any()

    /** RCTV (MEM-08): the memory guard's cleanups so far ([NativeMemoryGuard.summary]). */
    @Volatile var memoryGuardProbe: (() -> String?)? = null
    /** RCTV (MEM-09): what was going on while native memory grew ([NativeMemoryGuard.growthSummary]). */
    @Volatile var growthProbe: (() -> String?)? = null
    /** RCTV (MEM-09): the TV guide's size and state (counts only). */
    @Volatile var guideProbe: (() -> String?)? = null

    /**
     * RCTV: what the player plays now (engine, picture, sound, their decoders), when it last jumped
     * (a seek), and whether the subtitle sync reads the movie's sound from its file right now: a
     * native crash after a seek or while the sound is read says where it came from.
     */
    @Volatile private var playing: String? = null
    @Volatile private var lastSeekAt: String? = null
    @Volatile private var readingSound = false

    /** RCTV (on-screen errors, [ScreenErrors]): what the player plays now (its kinds of picture and sound), or null. */
    fun playingNow(): String? = playing

    fun notePlaying(text: String?) {
        if (text == playing) return
        playing = text
        if (state == RUNNING) writeSoon()
    }

    /**
     * RCTV (owner: the app closed on the Mi Box while a movie's trailer played in its page): the
     * trailer playing in a page now (its picture's size and kind, in a picture drawn by the app),
     * null when none: shown on every screen's notes, not only the player's.
     */
    @Volatile private var trailer: String? = null

    fun noteTrailer(text: String?) {
        if (text == trailer) return
        trailer = text
        if (state == RUNNING) writeSoon()
    }

    /** A jump in the movie: [detail] says how ("forward 30 s, outside the buffer, scrubbing"). */
    fun noteSeek(detail: String) {
        lastSeekAt = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) + " · " + detail
        if (state == RUNNING) writeSoon()
    }

    fun noteReadingSound(on: Boolean) {
        readingSound = on
        if (state == RUNNING) writeSoon()
    }

    /** The screen on now, as the notes name it ("sports_teams"). */
    fun screenName(): String = screen

    /**
     * RCTV (bug reports): the notes as they stand right now (screens, memory, what plays), read
     * fresh. Off the screen's thread (it reads the process's memory).
     */
    fun currentNotes(): String? {
        val context = appContext ?: return null
        write()
        return runCatching { synchronized(fileLock) { File(context.filesDir, FILE_NAME).readText() } }.getOrNull()
    }

    /** The images' memory cache, used and most (bytes), from the app's image loader. */
    @Volatile var imageCacheProbe: (() -> Pair<Long, Long>?)? = null
    /** Notes are written here, off the screen's thread. */
    private val writer: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "rctv-session-trail").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }

    /** Starts noting (the last session's ending is read first). */
    fun install(context: Context) {
        val app = context.applicationContext as? Application ?: return
        if (appContext != null) return
        appContext = app
        previous = runCatching { readUnexpectedEnd(File(app.filesDir, FILE_NAME)) }.getOrNull()
        previousNotes = runCatching { readNotes(File(app.filesDir, FILE_NAME))?.let(::lastNotesText) }.getOrNull()

        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                state = RUNNING
                writeSoon()
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0 && state == RUNNING) leaveNow()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })

        app.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                val name = when (level) {
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "MODERATE"
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "LOW"
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "CRITICAL"
                    else -> return
                }
                noteMemoryAsk(name)
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = noteMemoryAsk("LOW_MEMORY")

            override fun onConfigurationChanged(newConfig: Configuration) = Unit
        })

        // RCTV (owner's Mi Box, turned off with the TV): the box going to sleep is the app left too;
        // waking with the app on screen, it's back.
        runCatching {
            val screenWatcher = object : android.content.BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: android.content.Intent?) {
                    when (intent?.action) {
                        android.content.Intent.ACTION_SCREEN_OFF -> if (state == RUNNING) leaveNow()
                        android.content.Intent.ACTION_SCREEN_ON -> if (startedActivities > 0 && state == AWAY) {
                            state = RUNNING
                            writeSoon()
                        }
                    }
                }
            }
            val filter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_OFF)
                addAction(android.content.Intent.ACTION_SCREEN_ON)
            }
            androidx.core.content.ContextCompat.registerReceiver(
                app, screenWatcher, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        runCatching {
            writer.scheduleWithFixedDelay({ if (state == RUNNING) write() }, EVERY_MS, EVERY_MS, TimeUnit.MILLISECONDS)
        }
    }

    /**
     * RCTV (owner's Mi Box: the box went to sleep with the app open, and the notes still said it was
     * on screen): leaving is written at once, not queued, since the box may sleep (and the app be
     * closed in it) before a queued note is written.
     */
    private fun leaveNow() {
        state = AWAY
        write(readKinds = false)
    }

    /** The screen on now (its route, without what's in it). */
    fun setScreen(route: String?) {
        val name = route?.substringBefore('?')?.substringBefore('/')?.takeIf { it.isNotBlank() } ?: return
        if (name == screen) return
        synchronized(this) {
            path += "$screen ${maxOf(screenPeakNativeMb, nativeMb())}"
            while (path.size > PATH_KEPT) path.removeAt(0)
            screenPeakNativeMb = nativeMb()
            screenImages = 0
            screenImageBytes = 0L
        }
        screen = name
        com.nuvio.tv.core.bugreport.BugReportLog.event("screen", name)
        if (name == "player") {
            playing = null
            lastSeekAt = null
        }
        screenSinceMs = System.currentTimeMillis()
        visits.record(name, nativeMb())
        memoryKindsWanted = true
        if (state == RUNNING) writeSoon()
    }

    /**
     * An image shown ([source]: its address; only its site and file name are kept): counted for the
     * screen that's on, and kept when it's one of the session's biggest.
     */
    @Synchronized
    fun noteImage(source: String, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val bytes = width.toLong() * height.toLong() * 4L
        screenImages++
        screenImageBytes += bytes
        if (biggestImages.size < BIGGEST_KEPT || bytes > biggestImages.last().first) {
            val name = shortSource(source)
            biggestImages.removeAll { it.second.startsWith("$name ") }
            biggestImages += bytes to "$name ${width}x$height (${bytes / MB} MB)"
            biggestImages.sortByDescending { it.first }
            while (biggestImages.size > BIGGEST_KEPT) biggestImages.removeAt(biggestImages.lastIndex)
        }
    }

    /** "a.espncdn.com …/ari.png": the site and the file, not the whole address. */
    private fun shortSource(source: String): String {
        val noQuery = source.substringBefore('?')
        val host = noQuery.substringAfter("://", "").substringBefore('/')
        val file = noQuery.substringAfterLast('/').take(40)
        return if (host.isBlank()) file.ifBlank { "image" } else "$host …/$file"
    }

    private fun nativeMb(): Long = runCatching { Debug.getNativeHeapAllocatedSize() / MB }.getOrDefault(0L)

    /** The app is being closed on purpose (exit, restart): not an unexpected close (written at once). */
    fun markClosedOnPurpose() {
        state = CLOSED_ON_PURPOSE
        write(readKinds = false)
    }

    /** How the last session ended, once, when it ended with the app on screen and not on purpose. */
    fun takeUnexpectedEnd(): String? {
        val text = previous
        previous = null
        return text
    }

    /** The last session's notes, once, whatever they say of the app ([lastNotesText]); null when none. */
    fun takeLastNotes(): String? {
        val text = previousNotes
        previousNotes = null
        return text
    }

    private fun noteMemoryAsk(level: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        // The latest few, newest last.
        memoryAsks = (memoryAsks.split(", ").filter { it.isNotBlank() } + "$level $time").takeLast(4).joinToString(", ")
        memoryKindsWanted = true
        if (level != "MODERATE") {
            val before = nativeMb()
            runCatching {
                writer.schedule({
                    afterAsk = "$level $time: native $before → ${nativeMb()} MB 2 s later"
                    if (state == RUNNING) write()
                }, AFTER_ASK_MS, TimeUnit.MILLISECONDS)
            }
        }
        if (state == RUNNING) writeSoon()
    }

    private fun writeSoon() {
        runCatching { writer.execute { write() } }
    }

    /**
     * The notes, written to the file. RCTV (RCTV-AUD-001): what takes time (the memory by kind reads
     * the process's memory map, the image cache, the file itself) is done outside the lock that
     * [noteImage] and [setScreen] take on the screen's thread, so they never wait on it.
     */
    private fun write(readKinds: Boolean = true) {
        val context = appContext ?: return
        runCatching {
            val runtime = Runtime.getRuntime()
            val javaUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / MB
            val javaMaxMb = runtime.maxMemory() / MB
            val nativeMb = Debug.getNativeHeapAllocatedSize() / MB
            if (nativeMb > screenPeakNativeMb) screenPeakNativeMb = nativeMb
            val device = ActivityManager.MemoryInfo().also { info ->
                (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(info)
            }
            if (readKinds && (memoryKindsWanted || ++notesSinceKinds >= KINDS_EVERY_NOTES)) {
                memoryKindsAt = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                memoryKinds = runCatching {
                    memoryKindsLine(Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.memoryStats)
                }.getOrDefault("")
                memoryKindsWanted = false
                notesSinceKinds = 0
            }
            val imageCache = runCatching { imageCacheProbe?.invoke() }.getOrNull()
            // RCTV (Phase 2): the process's own memory from the kernel, at this note: its address
            // space (VmSize, VmPeak: a 32-bit app runs out near 3–4 GB) and what's in RAM (VmRSS).
            val status = runCatching { File("/proc/self/status").readText() }.getOrNull()
            val threads = status?.let(::threadsFrom)
            val process = status?.let(::processLine)
            // RCTV (owner, the TCL closed at 2,708 MB of a 32-bit app's ~3,000): once much of the room
            // is taken, what takes it (from the memory map, every 20 s at most).
            if (AddressSpace.limited) {
                val takenMb = status?.let(::vmSizeMbFrom)
                val nowMs = android.os.SystemClock.elapsedRealtime()
                if (takenMb != null && takenMb >= ROOM_NOTE_FROM_MB && nowMs - roomReadAtMs >= ROOM_NOTE_EVERY_MS) {
                    roomReadAtMs = nowMs
                    AddressSpace.breakdown()?.let { line ->
                        room = line
                        roomAt = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                    }
                }
            }
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val onScreenFor = (System.currentTimeMillis() - screenSinceMs) / 1000
            // RCTV: a note started before the app was left (or came back) isn't written over a newer one.
            val noteState = state
            val text = synchronized(this) { buildString {
                append("state=").append(noteState).append('\n')
                append("time=").append(time).append('\n')
                append("screen=").append(screen).append(" (").append(onScreenFor).append(" s)\n")
                trailer?.let { append("trailer=").append(it).append('\n') }
                if (screen == "player") {
                    playing?.let { append("playing=").append(it).append('\n') }
                    lastSeekAt?.let { append("seek=").append(it).append('\n') }
                    if (readingSound) append("soundread=yes\n")
                }
                // RCTV (MEM-01): native = what's in use; heap/free = what the allocator holds and how
                // much of it is unused. A large free with a small native means memory kept, not used.
                append("app=Java ").append(javaUsedMb).append(" of ").append(javaMaxMb).append(" MB · native ").append(nativeMb)
                    .append(" MB (heap ").append(Debug.getNativeHeapSize() / MB)
                    .append(", free ").append(Debug.getNativeHeapFreeSize() / MB).append(")\n")
                append("tv=").append(device.availMem / MB).append(" MB free of ").append(device.totalMem / MB)
                    .append(" MB (low: ").append(if (device.lowMemory) "yes" else "no").append(")\n")
                append("asks=").append(memoryAsks.ifBlank { "none" }).append('\n')
                if (memoryKinds.isNotBlank()) append("kinds=").append(memoryKinds).append('\n')
                if (afterAsk.isNotBlank()) append("afterask=").append(afterAsk).append('\n')
                threads?.let { append("threads=").append(it).append('\n') }
                process?.let { append("process=").append(it).append('\n') }
                if (room.isNotBlank()) {
                    append("room=").append(room).append('\n')
                    append("roomat=").append(roomAt).append('\n')
                }
                if (memoryKindsAt.isNotBlank()) append("kindsat=").append(memoryKindsAt).append('\n')
                runCatching { memoryGuardProbe?.invoke() }.getOrNull()?.let { append("guard=").append(it).append('\n') }
                runCatching { growthProbe?.invoke() }.getOrNull()?.let { append("growth=").append(it).append('\n') }
                runCatching { guideProbe?.invoke() }.getOrNull()?.let { append("guide=").append(it).append('\n') }
                imageCache?.let { (used, most) ->
                    append("imagecache=").append(used / MB).append(" of ").append(most / MB).append(" MB\n")
                }
                append("path=").append((path + "$screen $nativeMb").joinToString(" → ")).append(" (native MB)\n")
                visits.line().takeIf { it.isNotBlank() }?.let { append("visits=").append(it).append('\n') }
                append("images=").append(screenImages).append(" on this screen (")
                    .append(screenImageBytes / MB).append(" MB)")
                if (biggestImages.isNotEmpty()) {
                    append(" · biggest: ").append(biggestImages.joinToString(", ") { it.second })
                }
                append('\n')
                append("device=Android ").append(Build.VERSION.RELEASE).append(" · ").append(Build.MANUFACTURER)
                    .append(' ').append(Build.MODEL).append('\n')
            } }
            synchronized(fileLock) {
                if (noteState != state) return@runCatching
                File(context.filesDir, FILE_NAME).writeText(text)
            }
        }
    }

    /** The last session's notes as the crash dialog shows them, when it ended unexpectedly. */
    private fun readNotes(file: File): Map<String, String>? {
        if (!file.exists()) return null
        val values = file.readLines().mapNotNull { line ->
            val key = line.substringBefore('=', missingDelimiterValue = "")
            if (key.isBlank()) null else key to line.substringAfter('=')
        }.toMap()
        // RCTV (owner: "the box turned off by itself"): the box itself started again since these
        // notes were last written (every few seconds while the app is open): it turned off or
        // restarted with the app open; the app didn't close.
        val bootedAtMs = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()
        if (file.lastModified() in 1 until bootedAtMs) return null
        return values
    }

    private fun readUnexpectedEnd(file: File): String? {
        val values = readNotes(file) ?: return null
        if (values["state"] != RUNNING) return null
        return buildString {
            append(values["time"].orEmpty()).append(" · system exit\n")
            append("reason: closed with no error (the system closed it, most likely for memory, or a native crash)\n")
            append(notesDetails(values))
        }
    }

    /**
     * RCTV (owner, the SHIELD, 31 Dec 2026: the system closed the app and the report had only its
     * reason): the last session's notes whatever they say of the app (on screen, away, closing), for
     * a close the system gives a reason for, so what filled the memory is always known.
     */
    internal fun lastNotesText(values: Map<String, String>): String? {
        val state = values["state"] ?: return null
        val was = when (state) {
            RUNNING -> "on screen"
            AWAY -> "away (not on screen)"
            CLOSED_ON_PURPOSE -> "closing on purpose"
            else -> state
        }
        return buildString {
            append("app notes (written ").append(values["time"].orEmpty())
            append("; the app was ").append(was).append("):\n")
            append(notesDetails(values))
        }
    }

    private fun notesDetails(values: Map<String, String>): String = buildString {
        append("screen: ").append(values["screen"].orEmpty()).append('\n')
        values["playing"]?.let { append("playing: ").append(it).append('\n') }
        values["trailer"]?.let { append("trailer playing: ").append(it).append('\n') }
        values["seek"]?.let { append("last jump (seek): ").append(it).append('\n') }
        if (values["soundread"] == "yes") append("subtitle sync was reading the movie's sound from the file\n")
        append("app memory: ").append(values["app"].orEmpty()).append('\n')
        append("TV memory: ").append(values["tv"].orEmpty()).append('\n')
        append("asked to free memory: ").append(values["asks"].orEmpty()).append('\n')
        values["kinds"]?.let {
            append("memory by kind (PSS")
            values["kindsat"]?.let { at -> append(", read at ").append(at) }
            append("): ").append(it).append('\n')
        }
        values["afterask"]?.let { append("after a memory ask: ").append(it).append('\n') }
        values["threads"]?.let { append("threads: ").append(it).append('\n') }
        values["process"]?.let { append("process: ").append(it).append('\n') }
        values["room"]?.let {
            append("address space by kind")
            values["roomat"]?.let { at -> append(" (read at ").append(at).append(')') }
            append(": ").append(it).append('\n')
        }
        values["imagecache"]?.let { append("image cache: ").append(it).append('\n') }
        values["guard"]?.let { append("memory cleanups: ").append(it).append('\n') }
        values["growth"]?.let { append("grew while (overlapping, cumulative): ").append(it).append('\n') }
        values["guide"]?.let { append("TV guide: ").append(it).append('\n') }
        values["path"]?.let { append("screens: ").append(it).append('\n') }
        values["visits"]?.let { append("visits (native MB, first → latest): ").append(it).append('\n') }
        values["images"]?.let { append("images: ").append(it).append('\n') }
        append(values["device"].orEmpty())
    }

    /**
     * "total 1520 · native 1300 · graphics 80 · java 40 · code 60 · other 40 MB" from
     * [Debug.MemoryInfo.getMemoryStats] (values in kB); blank when none is there.
     */
    internal fun memoryKindsLine(stats: Map<String, String>): String {
        val parts = MEMORY_KINDS.mapNotNull { (key, label) ->
            stats[key]?.trim()?.toLongOrNull()?.let { kb -> "$label ${kb / 1024}" }
        }
        return if (parts.isEmpty()) "" else parts.joinToString(" · ") + " MB"
    }

    private val MEMORY_KINDS = listOf(
        "summary.total-pss" to "total",
        "summary.native-heap" to "native",
        "summary.graphics" to "graphics",
        "summary.java-heap" to "java",
        "summary.code" to "code",
        "summary.private-other" to "other"
    )

    /** The process's thread count (each thread's stack is native memory), from /proc/self/status. */
    /** "VmSize 2950 · VmPeak 3010 · VmRSS 820 MB" from a /proc status text; null when none is there. */
    internal fun processLine(status: String): String? {
        val parts = listOf("VmSize", "VmPeak", "VmRSS").mapNotNull { key ->
            status.lineSequence().firstOrNull { it.startsWith("$key:") }
                ?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull()
                ?.let { kb -> "$key ${kb / 1024}" }
        }
        return if (parts.isEmpty()) null else parts.joinToString(" · ") + " MB"
    }

    /** "VmSize:\t2773000 kB" in a /proc status text: 2708 (MB). */
    internal fun vmSizeMbFrom(status: String): Long? =
        status.lineSequence().firstOrNull { it.startsWith("VmSize:") }
            ?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull()?.let { kb -> kb / 1024 }

    /** "Threads:\t87" in a /proc status text: 87. */
    internal fun threadsFrom(status: String): Int? =
        status.lineSequence().firstOrNull { it.startsWith("Threads:") }?.substringAfter(':')?.trim()?.toIntOrNull()

    private const val AFTER_ASK_MS = 2_000L
    /** Room taken (MB) from which what takes it is noted, and how often at most. */
    private const val ROOM_NOTE_FROM_MB = 1_800L
    private const val ROOM_NOTE_EVERY_MS = 20_000L

    /** Memory by kind is read every this many notes (12 s), besides a new screen and a memory ask. */
    private const val KINDS_EVERY_NOTES = 3

    private const val MB = 1024L * 1024L
    private const val PATH_KEPT = 6
    private const val BIGGEST_KEPT = 3
}
