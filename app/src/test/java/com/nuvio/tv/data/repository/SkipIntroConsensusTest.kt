package com.nuvio.tv.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipIntroConsensusTest {

    private fun intro(start: Double, end: Double, provider: String) = SkipInterval(start, end, "intro", provider)

    @Test
    fun `young sheldon - the two sources that agree win over the late one`() {
        // S3E9 (11-dic): TheIntroDB, SkipDB, IntroDB.
        val picked = SkipIntroConsensus.pickIntro(
            listOf(intro(104.75, 121.125, "theintrodb"), intro(105.8, 121.2, "skipdb"), intro(111.0, 128.0, "introdb"))
        )!!
        assertEquals(104.75, picked.startTime, 1e-9)
        assertEquals(121.125, picked.endTime, 1e-9)
        assertEquals("theintrodb+skipdb", picked.provider)
    }

    @Test
    fun `three that agree - the middle start and the earliest end`() {
        // NCIS S1E12: TheIntroDB, SkipDB (moved 2.6 s for the file's length), IntroDB.
        val picked = SkipIntroConsensus.pickIntro(
            listOf(intro(43.121, 81.121, "theintrodb"), intro(40.4, 78.4, "skipdb"), intro(43.0, 81.0, "introdb"))
        )!!
        assertEquals(43.0, picked.startTime, 1e-9)
        assertEquals(78.4, picked.endTime, 1e-9)
    }

    @Test
    fun `one source alone is used as it is`() {
        val only = intro(50.0, 80.0, "introdb")
        assertEquals(only, SkipIntroConsensus.pickIntro(listOf(only)))
    }

    @Test
    fun `none agree - the first source's`() {
        val first = intro(50.0, 80.0, "theintrodb")
        val picked = SkipIntroConsensus.pickIntro(listOf(first, intro(60.0, 95.0, "skipdb"), intro(70.0, 100.0, "introdb")))
        assertEquals(first, picked)
    }

    @Test
    fun `nothing or nonsense gives nothing`() {
        assertNull(SkipIntroConsensus.pickIntro(emptyList()))
        assertNull(SkipIntroConsensus.pickIntro(listOf(intro(80.0, 50.0, "introdb"))))
    }

    @Test
    fun `two later sources that agree beat a first one alone`() {
        val picked = SkipIntroConsensus.pickIntro(
            listOf(intro(20.0, 40.0, "theintrodb"), intro(60.0, 80.0, "skipdb"), intro(61.0, 79.5, "introdb"))
        )!!
        assertEquals(60.0, picked.startTime, 1e-9)
        assertEquals(79.5, picked.endTime, 1e-9)
        assertTrue(picked.provider.contains("skipdb"))
    }
}
