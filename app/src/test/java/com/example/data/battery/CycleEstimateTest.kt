package com.example.data.battery

import org.junit.Assert.*
import org.junit.Test

class CycleEstimateTest {
    private val hour = 3_600_000L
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

    @Test fun partialChargesAddUpToCycles() {
        // 20 -> 80, use down to 35, 35 -> 100: 60 + 65 = 125 points = 1 cycle and 25 %.
        val s = CycleEstimate().observe(sample(20, 1, false)).observe(sample(20, 2)).observe(sample(50, 3))
            .observe(sample(80, 4)).observe(sample(78, 5, false)).observe(sample(35, 6, false))
            .observe(sample(35, 7)).observe(sample(100, 8))
        assertEquals(125f, s.charged, 0f)
        assertEquals(EstimateDisplay(1, 25, false), s.display())
    }

    @Test fun holdingAtEightyIsNotCountedAgain() {
        val s = CycleEstimate().observe(sample(60, 1)).observe(sample(80, 2)).observe(sample(79, 3))
            .observe(sample(80, 4)).observe(sample(79, 5)).observe(sample(80, 6))
        assertEquals(20f, s.charged, 0f)
    }

    @Test fun chargeTheAppNeverSawIsCounted() {
        // Last seen unplugged at 30 %, app stopped for hours, next seen unplugged at 85 %.
        val s = CycleEstimate().observe(sample(30, 1, false)).observe(sample(85, 6 * hour, false))
        assertEquals(55f, s.charged, 0f)
    }

    @Test fun chargingThroughARebootIsCounted() {
        val s = CycleEstimate().observe(ChargeSample(20, false, 50_000, 1_000_000))
            .observe(ChargeSample(70, true, 4_000, 9_000_000)) // new boot, elapsed restarted
        assertEquals(50f, s.charged, 0f)
    }

    @Test fun lateUnplugKeepsTheLastPoints() {
        val s = CycleEstimate().observe(sample(40, 1)).observe(sample(60, 2)).observe(sample(64, 3, false))
        assertEquals(24f, s.charged, 0f)
    }

    @Test fun smallWobbleWhileUnpluggedIsNoise() {
        val s = CycleEstimate().observe(sample(50, 1, false)).observe(sample(51, 2, false))
            .observe(sample(50, 3, false)).observe(sample(52, 4, false))
        assertEquals(0f, s.charged, 0f)
    }

    @Test fun unreadableSampleChangesNothing() {
        val start = CycleEstimate().observe(sample(40, 1))
        assertEquals(start, start.observe(sample(null, 2)))
        assertEquals(start, start.observe(sample(70, 3, null)))
        assertEquals(30f, start.observe(sample(70, 4)).charged, 0f)
    }

    @Test fun olderDelayedSampleIsIgnored() {
        val s = CycleEstimate(charged = 22f).observe(sample(50, 500)).observe(sample(54, 800))
        assertEquals(s, s.observe(sample(99, 700)))
        assertEquals(26f, s.charged, 0f)
    }

    @Test fun sameSampleTwiceCountsOnce() {
        val s = CycleEstimate().observe(sample(40, 1)).observe(sample(59, 2)).observe(sample(59, 2)).observe(sample(59, 3))
        assertEquals(19f, s.charged, 0f)
    }

    @Test fun typedStartingCountContinuesWithRealCharging() {
        // Typed 307 mid-charge at 61 %: only what comes after is added to 307.
        val s = CycleEstimate(charged = 170f).observe(sample(40, 1)).observe(sample(66, 2))
            .setBase(307, sample(66, 3))
        assertEquals(196f, s.charged, 0f)
        assertEquals(EstimateDisplay(307, 0, true), s.display())
        val next = s.observe(sample(72, 4)).observe(sample(72, 5)).observe(sample(70, 6, false))
            .observe(sample(20, 7, false)).observe(sample(100, 8))
        assertEquals(EstimateDisplay(307, 86, true), next.display()) // +6, then 20 -> 100 = +80
        assertEquals(282f, next.charged, 0f)
        // Removing it goes back to everything seen since install.
        assertEquals(EstimateDisplay(2, 82, false), next.setBase(null, sample(100, 9)).display())
    }

    @Test fun storedValuesFromBuild209StillWork() {
        // 209 kept no reference while unplugged; the first sample simply starts one.
        val s = CycleEstimate(charged = 150f, peak = null).observe(sample(30, 1, false)).observe(sample(90, 2))
        assertEquals(210f, s.charged, 0f)
    }
}
