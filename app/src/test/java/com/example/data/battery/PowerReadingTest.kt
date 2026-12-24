package com.example.data.battery

import android.os.BatteryManager
import com.example.data.battery.PowerReading.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Watts from the battery's current and voltage, whatever unit and sign the phone sends. */
class PowerReadingTest {
    private val charging = BatteryManager.BATTERY_STATUS_CHARGING
    private val discharging = BatteryManager.BATTERY_STATUS_DISCHARGING
    private val full = BatteryManager.BATTERY_STATUS_FULL

    private fun read(raw: Int, plugged: Boolean, status: Int, micro: Boolean = false, mv: Int = 4000) =
        powerReading(raw, micro, mv, plugged, status, 75)

    @Test fun microampsAndMilliampsGiveTheSameWatts() {
        assertEquals(16.8f, read(4_200_000, true, charging).watts!!, 0.01f)
        assertEquals(16.8f, read(4_200, true, charging).watts!!, 0.01f)
        assertEquals(2.4f, read(-600_000, false, discharging).watts!!, 0.01f)
        assertEquals(2.4f, read(600, false, discharging).watts!!, 0.01f)
    }

    @Test fun smallNumbersAreMicroampsOnceThePhoneHasShownIt() {
        assertEquals(0.02f, read(5_000, true, charging, micro = true).watts!!, 0.001f)
        assertNull(read(5_000, true, full).watts) // not known yet: 5 mA or 5 A
        assertEquals(0.02f, read(5_000, true, full, micro = true).watts!!, 0.001f)
    }

    @Test fun nothingIsMadeUp() {
        for (raw in listOf(0, Int.MIN_VALUE)) {
            assertNull(read(raw, false, discharging).watts)
            assertNull(read(raw, true, charging).watts)
        }
        assertNull(read(600_000, false, discharging, mv = 0).watts)
        assertNull(read(600_000, false, discharging, mv = 0).amps)
    }

    @Test fun states() {
        assertEquals(State.BATTERY, read(-600_000, false, discharging).state)
        assertEquals(State.BATTERY, read(-600_000, true, discharging).state) // a weak charger
        assertEquals(State.CHARGING, read(1_000_000, true, charging).state)
        assertEquals(State.CHARGING, read(0, true, charging).state)
        assertEquals(State.FAST, read(4_200_000, true, charging).state)
        assertEquals(State.SUPER_FAST, read(9_000_000, true, charging).state)
        assertEquals(State.FULL, read(1_000, true, full).state)
        assertEquals(State.NOT_CHARGING, read(1_000, true, BatteryManager.BATTERY_STATUS_NOT_CHARGING).state)
    }
}
