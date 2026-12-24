package com.example.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What arrives in the battery against what the phone says about it. */
class PowerCalibratorTest {
    /** Charges a [mah] battery from [from]% with [real] amps while the phone reports [told] of them. */
    private fun run(
        real: (Float) -> Float, told: Float, seconds: Int, every: Int, mah: Float = 6040f, from: Float = 60f,
        design: Float? = mah, counter: Float? = 1f, counterStep: Float = 1f
    ): Float? {
        val c = PowerCalibrator(design)
        var charge = mah * from / 100
        var out: Float? = null
        for (t in 0..seconds) {
            val amps = real(t.toFloat())
            charge += amps * 1000 / 3600
            if (t % every == 0) {
                val shown = counter?.let { ((charge * it) / counterStep).toInt() * counterStep }
                c.add(PowerCalibrator.Sample(t * 1000L, (charge / mah * 100).toInt(), shown, amps * told))?.let { out = it }
            }
        }
        return out
    }

    @Test fun honestPhoneIsLeftAlone() {
        for (every in listOf(1, 5)) assertEquals(1f, run({ 4f }, 1f, 400, every)!!, 0f)
        assertEquals(1f, run({ 4f }, 1f, 400, 5, design = null)!!, 0f)
    }

    /** The owner's vivo X300: 7.3 A told and true, 2746 mAh at 54.9%, 6040 mAh by the profile. */
    @Test fun aSmallerBatteryThanTheProfileSaysChangesNothing() {
        for (every in listOf(1, 2, 5)) for (counter in listOf(1f, null)) for (mah in listOf(5000f, 4500f))
            assertEquals(1f, run({ 7.3f }, 1f, 600, every, mah = mah, from = 54f, design = 6040f, counter = counter)!!, 0f)
        assertEquals(1f, PowerCalibrator.settle(0.83f), 0f)
        assertEquals(2f, PowerCalibrator.settle(2f), 0f)
    }

    @Test fun halfTheCurrentIsFound() {
        assertEquals(2f, run({ 6f }, 0.5f, 60, 1)!!, 0.12f) // by the counter, within a minute
        assertEquals(2f, run({ 6f }, 0.5f, 600, 5)!!, 0.12f)
        assertEquals(2f, run({ 6f }, 0.5f, 600, 5, counter = null)!!, 0.15f) // by the percentage alone
    }

    @Test fun theCableCurrentIsFoundWhileItFalls() {
        assertEquals(2.6f, run({ 9f - it / 200f }, 1 / 2.6f, 600, 5)!!, 0.2f)
    }

    @Test fun aCounterOfOneCellCountsTwice() {
        assertEquals(2f, run({ 6f }, 0.5f, 60, 1, counter = 0.5f)!!, 0.12f)
        assertEquals(2f, PowerCalibrator.cells(5000f, 1500f, 60), 0f)
        assertEquals(1f, PowerCalibrator.cells(5000f, 2850f, 60), 0f)
        assertEquals(1f, PowerCalibrator.cells(null, 1500f, 60), 0f)
    }

    @Test fun aCounterThatMovesWithThePercentageWorksToo() {
        assertEquals(2f, run({ 6f }, 0.5f, 600, 5, counterStep = 60.4f)!!, 0.15f)
    }

    @Test fun aCounterInAnotherUnitIsOverruledByThePercentage() {
        assertEquals(2f, run({ 6f }, 0.5f, 900, 5, counter = 0.2f)!!, 0.2f)
    }

    @Test fun nothingIsSaidTooEarlyOrFromSparseSamples() {
        assertNull(run({ 6f }, 0.5f, 40, 1))
        assertNull(run({ 6f }, 0.5f, 300, 60)) // once a minute: the steps are seen too late
        assertNull(run({ 6f }, 0.5f, 3000, 100)) // gaps
        assertNull(run({ 6f }, 0.02f, 600, 5)) // fifty times off is another fault
    }
}
