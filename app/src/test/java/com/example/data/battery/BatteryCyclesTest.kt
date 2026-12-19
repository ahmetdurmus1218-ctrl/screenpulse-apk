package com.example.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryCyclesTest {
    private fun extras(vararg pairs: Pair<String, Int>): (String) -> Int =
        { key -> pairs.toMap()[key] ?: -1 }
    private val noFiles: (String) -> String? = { null }

    @Test fun android14CounterIsUsed() {
        assertEquals(231, BatteryCycles.hardware(34, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 231), noFiles))
    }

    @Test fun counterIgnoredBeforeAndroid14() {
        assertEquals(-1, BatteryCycles.hardware(33, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 231), noFiles))
    }

    @Test fun zeroMissingAndGarbageAreNotACount() {
        assertEquals(-1, BatteryCycles.hardware(35, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 0), noFiles))
        assertEquals(-1, BatteryCycles.hardware(35, extras(), noFiles))
        assertEquals(-1, BatteryCycles.hardware(35, extras(BatteryCycles.EXTRA_CYCLE_COUNT to Int.MAX_VALUE), noFiles))
        assertEquals(-1, BatteryCycles.hardware(35, extras(BatteryCycles.EXTRA_CYCLE_COUNT to -5), noFiles))
    }

    @Test fun statusPropertyValueIsNoLongerRead() {
        // Build 2.1 showed BATTERY_PROPERTY_STATUS (2 = charging) as cycles; nothing here reads it.
        assertEquals(-1, BatteryCycles.hardware(34, extras("status" to 2), noFiles))
    }

    @Test fun sysfsFileUsedWhenBroadcastHasNothing() {
        val files = mapOf("/sys/class/power_supply/bms/cycle_count" to "412\n")
        assertEquals(412, BatteryCycles.hardware(34, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 0), { files[it] }))
        assertEquals(412, BatteryCycles.hardware(29, extras(), { files[it] }))
    }

    @Test fun broadcastWinsOverFile() {
        val files = mapOf("/sys/class/power_supply/battery/cycle_count" to "9")
        assertEquals(231, BatteryCycles.hardware(34, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 231), { files[it] }))
    }

    @Test fun estimateFromInstallOnly() {
        val e = BatteryCycles.estimate(cumulativePercent = 345f, baseCount = null, baseCumulative = 0f)
        assertEquals(3, e.count)
        assertEquals(45, e.progressPct)
        assertFalse(e.fromUserBase)
    }

    @Test fun typedNumberPlusChargingSinceThen() {
        // Typed 250 when the running total was 345; 160 more points charged since.
        val e = BatteryCycles.estimate(cumulativePercent = 505f, baseCount = 250, baseCumulative = 345f)
        assertEquals(251, e.count)
        assertEquals(60, e.progressPct)
        assertTrue(e.fromUserBase)
    }

    @Test fun typedNumberRightAfterSavingIsShownAsIs() {
        val e = BatteryCycles.estimate(cumulativePercent = 345f, baseCount = 250, baseCumulative = 345f)
        assertEquals(250, e.count)
        assertEquals(0, e.progressPct)
    }

    @Test fun parseTyped() {
        assertEquals(253, BatteryCycles.parseTyped(" 253 "))
        assertEquals(0, BatteryCycles.parseTyped("0"))
        assertNull(BatteryCycles.parseTyped(""))
        assertNull(BatteryCycles.parseTyped("25.3"))
        assertNull(BatteryCycles.parseTyped("-4"))
        assertNull(BatteryCycles.parseTyped("999999"))
    }

    @Test fun samsungDumpUsageIsHundredthsOfACycle() {
        val dump = "Current Battery Service state:\n  AC powered: false\n  mSavedBatteryUsage: [25206]\n  mSavedBatteryAsoc: [99]\n"
        assertEquals(252, BatteryCycles.fromDump(dump))
        assertEquals(252, BatteryCycles.fromDump("  mSavedBatteryUsage: 25206\n"))
    }

    @Test fun plainCycleCountLineWins() {
        assertEquals(310, BatteryCycles.fromDump("  cycle count: 310\n  mSavedBatteryUsage: [25206]\n"))
    }

    @Test fun deniedOrEmptyDumpIsNothing() {
        assertEquals(-1, BatteryCycles.fromDump(null))
        assertEquals(-1, BatteryCycles.fromDump("Permission Denial: can't dump Battery service from pid=1, uid=10234"))
        assertEquals(-1, BatteryCycles.fromDump("  mSavedBatteryUsage: [0]\n"))
        assertEquals(-1, BatteryCycles.fromDump("  mSavedBatteryUsage: [100]\n  mSavedBatteryUsage: [900]\n"))
    }
}
