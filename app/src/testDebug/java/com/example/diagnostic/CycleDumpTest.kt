package com.example.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CycleDumpTest {
    @Test fun directAndEstimateStaySeparate() {
        assertEquals(CycleReading(307, 307.09), CycleDump.parse(
            "Current Battery Service state:\n  cycle count: 307\n  mSavedBatteryUsage: [30709]\n"))
    }
    @Test fun samsungFallbackIsNeverPromotedToDirect() {
        val reading = CycleDump.parse("  batteryCycleCount: 0\n  mSavedBatteryUsage: 30700\n")
        assertNull(reading.count)
        assertEquals(307.0, reading.samsungEstimate ?: -1.0, 0.0001)
    }
    @Test fun ambiguousOrMalformedValuesAreNotReported() {
        assertEquals(CycleReading(null, null), CycleDump.parse(
            "cycle count: 307\ncycle_count: 308\nmSavedBatteryUsage: [30700] [39100]\n"))
        assertEquals(CycleReading(null, null), CycleDump.parse(
            "Charging status: 3\nbatteryCycleCount: 2147483647\nmSavedBatteryUsage: -1\n"))
    }
}
