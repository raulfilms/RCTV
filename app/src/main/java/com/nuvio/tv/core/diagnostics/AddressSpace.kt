package com.nuvio.tv.core.diagnostics

import java.io.File

/**
 * RCTV (owner, the TCL: "The app closed because of an error" on Disney+ with 384 MB still free on
 * the TV): a 32-bit app has room for about 3,000 MB of address space (VmSize), whatever the TV's
 * memory; the TCL's app was at 2,708 MB when it closed. This reads how much room is taken and by
 * what (from the process's own memory map), for the memory guard and the closing notes. Only sizes
 * and kinds, never a file's name.
 */
object AddressSpace {

    private const val MB = 1024L * 1024L
    private const val KINDS_SHOWN = 7

    /** A 32-bit app: its room is limited (a 64-bit one has far more than any TV's memory). */
    val limited: Boolean by lazy {
        runCatching { !android.os.Process.is64Bit() }.getOrDefault(false)
    }

    /** The room taken now (VmSize, MB); null when it can't be read. */
    fun takenMb(): Long? = runCatching {
        File("/proc/self/status").useLines { lines ->
            lines.firstOrNull { it.startsWith("VmSize:") }
                ?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull()
                ?.let { kb -> kb / 1024 }
        }
    }.getOrNull()

    /** "unnamed 820 · Java/ART 700 · native heap 410 · … MB (2708 MB in 4120 parts)"; null when unread. */
    fun breakdown(): String? = runCatching {
        File("/proc/self/maps").useLines { lines -> breakdownOf(lines) }
    }.getOrNull()

    /** [breakdown] of a memory map's lines. */
    internal fun breakdownOf(lines: Sequence<String>): String? {
        val byKind = LinkedHashMap<String, Long>()
        var total = 0L
        var parts = 0
        for (line in lines) {
            val range = line.substringBefore(' ')
            val start = range.substringBefore('-', "").toLongOrNull(16) ?: continue
            val end = range.substringAfter('-', "").toLongOrNull(16) ?: continue
            if (end <= start) continue
            val size = end - start
            val kind = kindOf(nameOf(line))
            byKind[kind] = (byKind[kind] ?: 0L) + size
            total += size
            parts++
        }
        if (parts == 0) return null
        val shown = byKind.entries.sortedByDescending { it.value }.take(KINDS_SHOWN)
            .joinToString(" · ") { "${it.key} ${it.value / MB}" }
        return "$shown MB (${total / MB} MB in $parts parts)"
    }

    /**
     * A memory map line's name: "address perms offset dev inode [name]", what's left after the five
     * fields ("" when it has none). Read by hand, not with a pattern: thousands of lines on a slow TV.
     */
    internal fun nameOf(line: String): String {
        var i = 0
        val n = line.length
        repeat(5) {
            while (i < n && line[i] == ' ') i++
            while (i < n && line[i] != ' ' && line[i] != '\t') i++
        }
        while (i < n && (line[i] == ' ' || line[i] == '\t')) i++
        return if (i >= n) "" else line.substring(i).trim()
    }

    /** What a part of the memory map is, from its name. */
    internal fun kindOf(name: String): String {
        val lower = name.lowercase()
        return when {
            name.isEmpty() -> "unnamed"
            lower.contains("dalvik") || lower.contains("[anon:art") || lower.endsWith(".art") ||
                lower.contains("jit-cache") || lower.contains("jit-code-cache") -> "Java/ART"
            lower.contains("stack_and_tls") || lower.contains("thread stack") ||
                lower.contains("thread signal stack") || lower.startsWith("[stack") -> "thread stacks"
            lower.contains("libc_malloc") || lower.contains("scudo") || lower.contains("jemalloc") ||
                lower.startsWith("[heap") -> "native heap"
            lower.contains("/dev/kgsl") || lower.contains("/dev/mali") || lower.contains("/dev/ion") ||
                lower.contains("dmabuf") || lower.contains("/dev/dri") || lower.contains("gralloc") ||
                lower.contains("/dev/nvmap") || lower.contains("/dev/pvr") -> "graphics"
            lower.endsWith(".so") || lower.contains(".so ") || lower.contains(".so (") -> "libraries"
            lower.endsWith(".apk") || lower.endsWith(".dex") || lower.endsWith(".vdex") ||
                lower.endsWith(".odex") || lower.endsWith(".oat") || lower.endsWith(".jar") ||
                lower.contains("@classes") -> "app & Android code"
            lower.startsWith("[anon:") -> "other named"
            lower.startsWith("[") -> "system"
            else -> "files"
        }
    }
}
