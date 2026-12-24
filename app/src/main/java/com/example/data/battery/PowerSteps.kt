package com.example.data.battery

import com.example.data.database.PowerSampleEntity

/**
 * Gathers readings into one sample per time step: the average, and the highest seen meanwhile.
 * A change between charger and battery closes the step and starts with a sample of its own, so
 * that a charging begins at the moment it was plugged in.
 */
internal class PowerSteps {
    private var charging: Boolean? = null
    private var from = 0L
    private var sum = 0f
    private var count = 0
    private var peak = 0f
    private var last: PowerSampleEntity? = null

    fun add(now: PowerSampleEntity): List<PowerSampleEntity> {
        val out = mutableListOf<PowerSampleEntity>()
        // The clock was set back: the step's start lies ahead.
        if (now.time < from) { charging = null }
        if (charging != now.charging) {
            close()?.takeIf { charging != null && it.time < now.time }?.let { out += it }
            charging = now.charging
            begin(now.time)
            out += now
            return out
        }
        sum += now.watts; count++; peak = maxOf(peak, now.peak); last = now
        if (now.time - from >= if (now.charging) CHARGING_STEP_MS else BATTERY_STEP_MS) {
            close()?.let { out += it }
            begin(now.time)
        }
        return out
    }

    /** Ends the step here, with what it has: nothing was read for a while after it. */
    fun cut(): List<PowerSampleEntity> {
        val done = listOfNotNull(close())
        charging = null
        begin(0L)
        return done
    }

    private fun begin(time: Long) { from = time; sum = 0f; count = 0; peak = 0f; last = null }

    private fun close(): PowerSampleEntity? = last?.copy(watts = sum / count, peak = peak)

    companion object {
        const val CHARGING_STEP_MS = 10_000L
        const val BATTERY_STEP_MS = 60_000L
    }
}
