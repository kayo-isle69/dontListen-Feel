package com.dontlistenufeel.app.data.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TempCachePlannerTest {
    @Test
    fun `evicts oldest entries until total is under cap while protecting active track`() {
        val entries = listOf(
            CachedEntry("t1", "/tmp/t1.m4a", 300L, lastUsedAt = 100L),
            CachedEntry("t2", "/tmp/t2.m4a", 300L, lastUsedAt = 200L),
            CachedEntry("t3", "/tmp/t3.m4a", 300L, lastUsedAt = 300L),
            CachedEntry("t4", "/tmp/t4.m4a", 300L, lastUsedAt = 400L),
        )

        // Total = 1200, cap = 600, protect oldest track t1 -> should evict t2 and t3
        val evictions = TempCachePlanner.selectEvictions(
            entries = entries,
            capBytes = 600L,
            protectedTrackId = "t1",
        )
        assertEquals(listOf("t2", "t3"), evictions.map { it.trackId })
    }

    @Test
    fun `returns empty list when under cap`() {
        val entries = listOf(
            CachedEntry("t1", "/tmp/t1.m4a", 200L, lastUsedAt = 100L),
        )
        assertTrue(TempCachePlanner.selectEvictions(entries, capBytes = 500L).isEmpty())
    }
}
