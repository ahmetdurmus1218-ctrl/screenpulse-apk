package com.example.cycle
import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryDumpTest {
    @Test fun directAndEstimateRemainSeparate() {
        assertEquals("DATA:307:30740", BatteryDump.parse("Cycle count: 307\nmSavedBatteryUsage: 30740"))
        assertEquals("DATA::35899", BatteryDump.parse("mSavedBatteryUsage: 35899"))
    }
    @Test fun samsungUsageMayHaveExactlyOneMatchedBracketPair() {
        assertEquals("DATA::54327", BatteryDump.parse("mSavedBatteryUsage: [54327]"))
        assertEquals("DATA::54327", BatteryDump.parse("mSavedBatteryUsage: [54327]\nmSavedBatteryUsage: 54327"))
        assertEquals("DATA::", BatteryDump.parse("mSavedBatteryUsage: [54327"))
        assertEquals("DATA::", BatteryDump.parse("mSavedBatteryUsage: 54327]"))
        assertEquals("DATA::", BatteryDump.parse("mSavedBatteryUsage: [[54327]]"))
        assertEquals("DATA::", BatteryDump.parse("mSavedBatteryUsage: [54327] units"))
    }
    @Test fun errorsAndAmbiguityNeverBecomeACount() {
        assertEquals("DENIED", BatteryDump.parse("Permission Denial: diagnostics"))
        assertEquals("DATA::", BatteryDump.parse("Cycle count: 10\ncycle_count: 11\nmSavedBatteryUsage: 0"))
        assertEquals("DATA::", BatteryDump.parse("status: 2\nlevel: 46"))
    }
}
