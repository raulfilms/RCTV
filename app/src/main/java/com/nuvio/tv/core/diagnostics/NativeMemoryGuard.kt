package com.nuvio.tv.core.diagnostics

import android.os.Debug
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * RCTV (MEM-08, approved by the owner on 29-oct as an exception to the plan's "no System.gc()"
 * rule): keeps the app's native memory from piling up until the system closes it.
 *
 * On the Mi Box 4 (Android 9, 2 GB) Sports, Teams and Search left native garbage that only a
 * collection frees, while Java memory stayed so low (27–57 MB) that the collector hardly ran:
 * native memory reached 1.1–1.4 GB in seconds and the system closed the app. Each time a
 * collection finally ran (when the system asked for memory) it fell at once: 1261 → 350 MB and
 * 1281 → 463 MB in 2 s, by then too late. This checks native memory every second and runs a
 * collection as soon as it has grown fast ([NativeGrowthPolicy]), so it never gets near the limit.
 *
 * It doesn't stand for finding what leaves that garbage: each cleanup is noted with the screen it
 * happened on and how much it freed (see [summary], in the session notes), so the source can still
 * be found and removed.
 */
object NativeMemoryGuard {

    private const val CHECK_EVERY_MS = 1_000L
    internal const val GROWTH_MB = 40L
    internal const val HIGH_MB = 250L
    internal const val GROWTH_WHEN_HIGH_MB = 24L
    internal const val MIN_GAP_MS = 1_000L
    private const val MB = 1024L * 1024L
    private const val SCREENS_SHOWN = 4

    // RCTV (3-nov, Mi Box report at 23:49): on Search, native memory grew ~40 MB/s and the 7
    // cleanups freed 2,761 MB (it was garbage, not memory in use), yet it still reached 1.3 GB
    // and the process 2.9 GB of address space between them. Collections now start sooner and can
    // follow each other every 2 s while it keeps growing.
    private val policy = NativeGrowthPolicy(growthMb = GROWTH_MB, highMb = HIGH_MB, growthWhenHighMb = GROWTH_WHEN_HIGH_MB, minGapMs = MIN_GAP_MS)
    @Volatile private var started = false

    private var cleanups = 0
    private var freedMb = 0L
    private var last = ""
    /** How much each screen's cleanups freed (MB). */
    private val freedByScreen = LinkedHashMap<String, Long>()

    /** Starts checking (once, at the app's start). */
    fun start() {
        if (started) return
        started = true
        runCatching {
            Executors.newSingleThreadScheduledExecutor { task ->
                Thread(task, "rctv-memory-guard").apply { isDaemon = true }
            }.scheduleWithFixedDelay(::check, CHECK_EVERY_MS, CHECK_EVERY_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** A collection made at the last check: (native before it, the screen then), measured at this one. */
    private var pending: Pair<Long, String>? = null

    private fun check() {
        val freedRoomNow = runCatching { checkRoom() }.getOrDefault(false)
        runCatching {
            val now = nativeMb()
            // RCTV (Phase 2): what a collection freed is read a second later, once the cleaners
            // that free native memory after it have run (read right after it, it was under-counted).
            pending?.let { (before, screen) ->
                pending = null
                lastSampleMb = now
                policy.collected(now, SystemClock.elapsedRealtime())
                note(screen, before, now)
                return
            }
            attribute(now)
            // A collection was just made for the room: not another one right after it.
            if (freedRoomNow) return
            if (!policy.shouldCollect(now, SystemClock.elapsedRealtime())) return
            Runtime.getRuntime().gc()
            pending = now to SessionTrail.screenName()
        }
    }

    @Synchronized
    private fun note(screen: String, before: Long, after: Long) {
        val freed = (before - after).coerceAtLeast(0L)
        cleanups++
        freedMb += freed
        freedByScreen[screen] = (freedByScreen[screen] ?: 0L) + freed
        last = "$screen $before → $after MB"
    }

    /** "5, freed 1630 MB (sports 980, sports_teams 650) · last: sports_teams 610 → 140 MB"; null before any. */
    @Synchronized
    fun summary(): String? {
        val room = roomSummary()
        if (cleanups == 0) return room
        val screens = freedByScreen.entries.sortedByDescending { it.value }.take(SCREENS_SHOWN)
            .joinToString(", ") { "${it.key} ${it.value}" }
        return "$cleanups, freed $freedMb MB ($screens) · last: $last" + (room?.let { " · $it" } ?: "")
    }

    // ---- A 32-bit app's room (RCTV, owner: the TCL closed on Disney+ at 2,708 MB of ~3,000) ----
    //
    // On a 32-bit TV ([AddressSpace.limited]) the room taken (VmSize) is read every second. Near its
    // end the images kept for later and the sports data kept for reuse go ([roomFreer], as when the
    // TV asks for memory) and a collection frees what's no longer used, so the system doesn't close
    // the app first. Again only once it has grown more, or a while later if it stays there. The
    // guide and Live TV are never touched.

    /** Room taken (MB) from which it's freed, and how much more (or how long after) before again. */
    internal const val ROOM_HIGH_MB = 2_300L
    internal const val ROOM_GROWTH_MB = 64L
    internal const val ROOM_AGAIN_MS = 45_000L
    /** Measured this long after freeing (the collection and the cleaners after it run first). */
    private const val ROOM_MEASURE_AFTER_MS = 2_000L

    /** What the app frees for the room (set at the app's start; runs on the screen's thread). */
    @Volatile var roomFreer: (() -> Unit)? = null

    private var roomCleanups = 0
    private var roomFreedMb = 0L
    private var roomLast = ""
    private var roomLastMb = 0L
    private var roomLastAtMs = 0L
    /** A freeing to measure: (room before, the screen then, when to measure). */
    private var roomPending: Triple<Long, String, Long>? = null

    /** Whether the room is to be freed now: [takenMb] taken, [lastMb] at the last time, [sinceLastMs] ago. */
    internal fun shouldFreeRoom(takenMb: Long, lastMb: Long, sinceLastMs: Long): Boolean =
        takenMb >= ROOM_HIGH_MB &&
            (lastMb == 0L || takenMb >= lastMb + ROOM_GROWTH_MB || sinceLastMs >= ROOM_AGAIN_MS)

    /** The room's check at this second; true when a collection was made for it just now. */
    private fun checkRoom(): Boolean {
        if (!AddressSpace.limited) return false
        val nowMs = SystemClock.elapsedRealtime()
        roomPending?.let { (before, screen, measureAt) ->
            if (nowMs < measureAt) return false
            roomPending = null
            noteRoom(screen, before, AddressSpace.takenMb() ?: before)
            return false
        }
        val taken = AddressSpace.takenMb() ?: return false
        if (!shouldFreeRoom(taken, roomLastMb, nowMs - roomLastAtMs)) return false
        roomLastMb = taken
        roomLastAtMs = nowMs
        // The images and sports data, on the screen's thread (as when the TV asks for memory)...
        roomFreer?.let { free ->
            runCatching { android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { free() } } }
        }
        // ...and what's no longer used, at once.
        Runtime.getRuntime().gc()
        roomPending = Triple(taken, SessionTrail.screenName(), nowMs + ROOM_MEASURE_AFTER_MS)
        return true
    }

    @Synchronized
    private fun noteRoom(screen: String, before: Long, after: Long) {
        roomCleanups++
        roomFreedMb += (before - after).coerceAtLeast(0L)
        roomLast = "$screen $before → $after MB"
    }

    /** "room: 3, freed 240 MB · last: disney_plus 2410 → 2290 MB"; null before any. */
    @Synchronized
    private fun roomSummary(): String? =
        if (roomCleanups == 0) null else "room: $roomCleanups, freed $roomFreedMb MB · last: $roomLast"

    private fun nativeMb(): Long = Debug.getNativeHeapAllocatedSize() / MB

    // ---- What the app was doing while native memory grew (RCTV, MEM-09) ----
    //
    // Every second the growth since the last look is added to each kind of work going on then
    // (several at once each get it all): the work that keeps showing up while it grows is the one
    // that takes it. Only counts and sizes, never what's in it.

    private val running = ConcurrentHashMap<String, AtomicInteger>()
    private val lastSeenMs = ConcurrentHashMap<String, Long>()
    private val grownWhile = LinkedHashMap<String, Long>()
    private var lastSampleMb = -1L

    /** [block], noted as work of kind [label] while it runs. */
    inline fun <T> during(label: String, block: () -> T): T {
        begin(label)
        try {
            return block()
        } finally {
            end(label)
        }
    }

    fun begin(label: String) {
        running.getOrPut(label) { AtomicInteger() }.incrementAndGet()
    }

    fun end(label: String) {
        running[label]?.decrementAndGet()
        touch(label)
    }

    /** Work of kind [label] happened just now (quick, many times: decoding an image). */
    fun touch(label: String) {
        lastSeenMs[label] = SystemClock.elapsedRealtime()
    }

    private fun attribute(nowMb: Long) {
        val previous = lastSampleMb
        lastSampleMb = nowMb
        if (previous < 0 || nowMb <= previous) return
        val now = SystemClock.elapsedRealtime()
        val labels = (running.filterValues { it.get() > 0 }.keys +
            lastSeenMs.filterValues { now - it <= CHECK_EVERY_MS + 500 }.keys).ifEmpty { setOf("other") }
        synchronized(this) {
            labels.forEach { grownWhile[it] = (grownWhile[it] ?: 0L) + (nowMb - previous) }
        }
    }

    /** "guide-epg 820, espn 300, images 120 MB": what was going on while native memory grew; null before any. */
    @Synchronized
    fun growthSummary(): String? {
        if (grownWhile.isEmpty()) return null
        return grownWhile.entries.sortedByDescending { it.value }.take(6).joinToString(", ") { "${it.key} ${it.value}" } + " MB"
    }
}
