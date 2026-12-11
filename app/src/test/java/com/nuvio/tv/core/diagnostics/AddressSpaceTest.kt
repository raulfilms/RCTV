package com.nuvio.tv.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressSpaceTest {

    private val map = listOf(
        "12c00000-32c00000 rw-p 00000000 00:00 0          [anon:dalvik-main space (region space)]",
        "70000000-70100000 r--p 00000000 fd:00 1234       /system/framework/arm/boot.art",
        "a0000000-a0100000 rw-p 00000000 00:00 0          [anon:libc_malloc]",
        "a0100000-a0200000 rw-p 00000000 00:00 0          [anon:stack_and_tls:1234]",
        "a0200000-a0300000 r-xp 00000000 fd:00 99         /data/app/com.nuvio.tv/lib/arm/libmpv.so",
        "a0300000-a0400000 rw-s 00000000 00:05 77         /dev/mali0",
        "a0400000-a0500000 r--p 00000000 fd:00 88         /data/app/com.nuvio.tv/base.apk",
        "a0500000-a0700000 rw-p 00000000 00:00 0",
        "not a map line"
    )

    @Test
    fun `sizes are added up by kind, biggest first`() {
        val line = AddressSpace.breakdownOf(map.asSequence())
        assertNotNull(line)
        line!!
        assertTrue(line.startsWith("Java/ART 513"))
        assertTrue(line.contains("unnamed 2"))
        assertTrue(line.contains("native heap 1"))
        assertTrue(line.endsWith("(520 MB in 8 parts)"))
    }

    @Test
    fun `nothing readable gives nothing`() {
        assertNull(AddressSpace.breakdownOf(sequenceOf("", "junk")))
    }

    @Test
    fun `a name keeps its spaces and an unnamed part has none`() {
        assertEquals(
            "[anon:dalvik-main space (region space)]",
            AddressSpace.nameOf("a-b rw-p 0 00:00 0    [anon:dalvik-main space (region space)]")
        )
        assertEquals("", AddressSpace.nameOf("a0600000-a0700000 rw-p 00000000 00:00 0"))
    }

    @Test
    fun `kinds from names`() {
        assertEquals("graphics", AddressSpace.kindOf("/dev/mali0"))
        assertEquals("libraries", AddressSpace.kindOf("/data/app/x/lib/arm/libmpv.so"))
        assertEquals("app & Android code", AddressSpace.kindOf("/data/app/x/base.apk"))
        assertEquals("thread stacks", AddressSpace.kindOf("[anon:stack_and_tls:1234]"))
        assertEquals("native heap", AddressSpace.kindOf("[anon:scudo:primary]"))
        assertEquals("files", AddressSpace.kindOf("/system/fonts/Roboto.ttf"))
        assertEquals("unnamed", AddressSpace.kindOf(""))
    }

    @Test
    fun `the guard frees the room near its end, then only after more growth or a while`() {
        val guard = NativeMemoryGuard
        assertFalse(guard.shouldFreeRoom(2_200, 0, 0))
        assertTrue(guard.shouldFreeRoom(2_300, 0, 0))
        assertFalse(guard.shouldFreeRoom(2_330, 2_300, 5_000))
        assertTrue(guard.shouldFreeRoom(2_364, 2_300, 5_000))
        assertTrue(guard.shouldFreeRoom(2_310, 2_300, 45_000))
    }
}
