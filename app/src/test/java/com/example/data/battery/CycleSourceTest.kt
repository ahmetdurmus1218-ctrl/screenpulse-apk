package com.example.data.battery

import com.example.data.model.BatteryInfo
import com.example.data.model.BatteryInfo.CycleSource
import org.junit.Assert.assertEquals
import org.junit.Test

/** The one cycle count in the detail view and the widgets: the device's, the typed-in, the estimate. */
class CycleSourceTest {
    private fun info(hardware: Int, manual: Boolean, count: Int) = BatteryInfo(
        percentage = 82, isCharging = false, chargingStatus = "", voltage = 4f, temperature = 34f, health = "",
        cycleCount = count, cycleCountIsEstimate = true, cycleProgressPct = 0, hardwareCycleCount = hardware,
        plugInCount = 10, batteryUsedSinceCharge = 0, lastChargeTimeMs = 0, lastUnpluggedTimeMs = 0,
        isManualCycleEstimate = manual
    )

    private fun check(source: CycleSource, text: String, info: BatteryInfo) {
        assertEquals(source, info.cycleSource)
        assertEquals(text, info.shownCycles)
    }

    @Test fun deviceCountComesFirst() {
        check(CycleSource.DEVICE, "160", info(160, manual = false, count = 2))
        check(CycleSource.DEVICE, "160", info(160, manual = true, count = 307))
    }

    @Test fun typedInCountWithoutADeviceCount() {
        check(CycleSource.MANUAL, "307", info(-1, manual = true, count = 307))
        check(CycleSource.MANUAL, "307", info(0, manual = true, count = 307)) // Samsung's empty counter
    }

    @Test fun estimateOnlyWhenThereIsNothingElse() {
        check(CycleSource.ESTIMATE, "~2", info(-1, manual = false, count = 2))
        check(CycleSource.ESTIMATE, "~2", info(0, manual = false, count = 2))
        check(CycleSource.ESTIMATE, "—", info(-1, manual = false, count = -1))
    }
}
