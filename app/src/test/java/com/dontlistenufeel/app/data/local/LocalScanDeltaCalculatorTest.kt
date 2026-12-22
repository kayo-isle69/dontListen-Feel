package com.dontlistenufeel.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalScanDeltaCalculatorTest {

    @Test
    fun `compute reports previous count, newly found count, and new total`() {
        val existing = setOf("local_1", "local_2", "local_3")
        val fresh = setOf("local_2", "local_3", "local_4", "local_5")

        val (prev, newlyFound, total) = LocalScanDeltaCalculator.compute(existing, fresh)
        assertEquals(3, prev)
        assertEquals(2, newlyFound)
        assertEquals(4, total)

        val summary = LocalScanSummary(
            previousCount = prev,
            newFoundCount = newlyFound,
            scannedCount = total,
            hasCompletedScan = true,
        )
        assertEquals("Had 3 songs · Found 2 new · Total: 4", summary.formattedReport())
    }
}
