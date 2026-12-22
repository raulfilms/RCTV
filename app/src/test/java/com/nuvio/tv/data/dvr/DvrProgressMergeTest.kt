package com.nuvio.tv.data.dvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV: where recordings were left, this TV's and the account's (Continue Watching on every TV). */
class DvrProgressMergeTest {
    private fun e(id: String, position: Long, at: Long, duration: Long = 3_600_000L) =
        DvrProgressStore.Entry(id, position, duration, at)

    @Test
    fun `another TV's place is taken when this TV has none`() {
        val result = DvrProgressMerge.merge(emptyMap(), emptySet(), mapOf("a" to e("a", 600_000, 1_000)))
        assertEquals(listOf(e("a", 600_000, 1_000)), result.write)
        assertTrue(result.remove.isEmpty())
    }

    @Test
    fun `a newer place from another TV wins, an older one doesn't`() {
        val local = mapOf("a" to e("a", 300_000, 1_000), "b" to e("b", 900_000, 5_000))
        val account = mapOf("a" to e("a", 700_000, 2_000), "b" to e("b", 100_000, 4_000))
        val result = DvrProgressMerge.merge(local, emptySet(), account)
        assertEquals(listOf(e("a", 700_000, 2_000)), result.write)
        assertTrue(result.remove.isEmpty())
    }

    @Test
    fun `the same place sent back by the account isn't written again`() {
        val local = mapOf("a" to e("a", 300_000, 1_000))
        val result = DvrProgressMerge.merge(local, emptySet(), mapOf("a" to e("a", 300_000, 1_500)))
        assertTrue(result.write.isEmpty())
        assertTrue(result.remove.isEmpty())
    }

    @Test
    fun `this TV's changes not sent yet are kept`() {
        val local = mapOf("a" to e("a", 300_000, 1_000), "new" to e("new", 120_000, 9_000))
        val account = mapOf("a" to e("a", 900_000, 8_000))
        val result = DvrProgressMerge.merge(local, setOf("a", "new"), account)
        assertTrue(result.write.isEmpty())
        assertTrue(result.remove.isEmpty())
    }

    @Test
    fun `finished or taken off on another TV is dropped here`() {
        val local = mapOf("a" to e("a", 300_000, 1_000), "b" to e("b", 400_000, 1_000))
        val result = DvrProgressMerge.merge(local, emptySet(), mapOf("b" to e("b", 400_000, 1_000)))
        assertEquals(listOf("a"), result.remove)
    }
}
