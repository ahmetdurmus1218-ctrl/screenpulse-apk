package com.example.data.battery

import org.junit.Assert.assertEquals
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

    @Test fun savedReadingRoundTrip() {
        assertEquals(252, BatteryCycles.parseSaved(BatteryCycles.formatSaved(252, 1_766_000_000_000L)))
        assertEquals(-1, BatteryCycles.parseSaved(null))
        assertEquals(-1, BatteryCycles.parseSaved("252"))
        assertEquals(-1, BatteryCycles.parseSaved("abc,123"))
        assertEquals(-1, BatteryCycles.parseSaved("252,0"))
    }

    @Test fun sourceSaysWhereTheNumberCameFromOrWhyNot() {
        assertEquals(BatteryCycles.Source.SYSTEM,
            BatteryCycles.systemReading(34, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 231), noFiles).source)
        assertEquals(BatteryCycles.Source.FILE,
            BatteryCycles.systemReading(34, extras(), { "88" }).source)
        assertEquals(BatteryCycles.Source.OLD_ANDROID, BatteryCycles.systemReading(33, extras(), noFiles).source)
        assertEquals(BatteryCycles.Source.SENT_ZERO,
            BatteryCycles.systemReading(35, extras(BatteryCycles.EXTRA_CYCLE_COUNT to 0), noFiles).source)
        assertEquals(BatteryCycles.Source.NOT_SENT, BatteryCycles.systemReading(36, extras(), noFiles).source)
    }

    @Test fun healthHalDumpLineIsRead() {
        // AOSP health HAL dump format: "cycle count: %d".
        assertEquals(415, BatteryCycles.fromDump("ac: 0 usb: 1\ncycle count: 415\nFull charge: 4500000\n"))
    }
}
