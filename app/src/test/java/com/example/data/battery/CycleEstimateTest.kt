package com.example.data.battery

import org.junit.Assert.*
import org.junit.Test

class CycleEstimateTest {
    private fun sample(p: Int?, at: Long, charge: Boolean? = true) = ChargeSample(p, charge, at, 1_000_000L + at)

    @Test fun strictPercentageAndOfficialApiSentinelAreIndependent() {
        assertNull(batteryPercent(-1, 100))
        assertNull(batteryPercent(25, 0))
        assertNull(batteryPercent(120, 100))
        assertNull(batteryPercent(9, -1))
        assertEquals(75, batteryPercent(3, 4))
        assertEquals(100, batteryPercent(904, 904))
        assertEquals(-1, officialCycleCount(33) { error("API must not be called") })
        assertEquals(-1, officialCycleCount(34) { -1 })
        assertEquals(-1, officialCycleCount(35) { Int.MAX_VALUE })
        assertEquals(0, officialCycleCount(34) { 0 })
        assertEquals(307, officialCycleCount(36) { 307 })
    }

    @Test fun observedPeakSurvivesLateUnplugAndIdenticalSamplesDoNotCountTwice() {
        val original = CycleEstimate(charged = 82f)
        val s = original.observe(sample(40, 1)).observe(sample(59, 2)).observe(sample(59, 3))
            .observe(sample(57, 4)).observe(sample(59, 5)).observe(sample(54, 6, false))
        assertEquals(101f, s.charged, 0f)
        assertEquals(EstimateDisplay(1, 1, false), s.display())
        assertNull(s.peak)
        assertEquals(101f, s.observe(sample(64, 7, false)).charged, 0f)
    }

    @Test fun unobservedEndOrGapAndInvalidNeverAddGuessedCharge() {
        val s = CycleEstimate().observe(sample(42, 1)).observe(sample(91, 2, false))
            .observe(sample(85, 3)).observe(sample(null, 4)).observe(sample(90, 5))
            .observe(sample(94, 5 + MAX_OBSERVED_INTERVAL_MS + 1))
            .observe(sample(97, 6 + MAX_OBSERVED_INTERVAL_MS + 1))
            .observe(sample(100, 7 + MAX_OBSERVED_INTERVAL_MS + 1, null))
        assertEquals(3f, s.charged, 0f)
    }

    @Test fun baseSavedDuringActiveChargeUsesOnlyFutureIncreaseAndKeepsLegitimateHistory() {
        val s = CycleEstimate(charged = 170f).observe(sample(40, 1))
            .observe(sample(66, 2)).setBase(307, sample(61, 3))
        assertEquals(196f, s.charged, 0f)
        assertEquals(EstimateDisplay(307, 0, true), s.display())
        val next = s.observe(sample(72, 4)).observe(sample(72, 5)).observe(sample(70, 6, false))
        assertEquals(EstimateDisplay(307, 11, true), next.display())
        assertEquals(202f, next.charged, 0f)
        assertEquals(EstimateDisplay(2, 2, false), next.setBase(null, sample(70, 7, false)).display())
    }

    @Test fun oldQueuedSampleAndRebootCannotFabricateDelta() {
        val s = CycleEstimate(charged = 22f).observe(sample(50, 500)).observe(sample(54, 800))
        assertEquals(s, s.observe(sample(99, 700)))
        assertEquals(26f, s.observe(ChargeSample(76, true, 4, 3_000_004)).charged, 0f)
    }
}
