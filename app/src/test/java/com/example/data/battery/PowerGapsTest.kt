package com.example.data.battery

import com.example.data.database.PowerSampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerGapsTest {
    private val t0 = 1_800_000_000_000L
    private fun mark(s: Int, mah: Float, level: Int, volts: Float = 4f, restart: Long = 0L) = PowerGaps.Mark(t0 + s * 1000L, 50_000_000L + s * 1000L - restart, mah, volts, level)

    /** Read every five seconds for a minute, at 6 A: 8.3 mAh each time. */
    private fun awake(gaps: PowerGaps, from: Float = 2000f, step: Float = 1f): Float {
        var mah = from
        for (i in 0..12) {
            mah = from + i * 25f / 3f
            assertTrue(gaps.add(mark(i * 5, (mah / step).toInt() * step, 40), 5000f, 38f).isEmpty())
        }
        return mah
    }

    @Test fun theTimeAsleepGetsItsAverage() {
        val gaps = PowerGaps()
        val mah = awake(gaps)
        // Five and a quarter minutes at 6.5 A.
        val slept = gaps.add(mark(60 + 315, mah + 6500f * 315 / 3600, 51), 5000f, 39f)
        assertEquals(26f, slept.first().watts, 0.3f)
        assertTrue(slept.all { it.watts == slept.first().watts && it.peak == it.watts && it.charging })
        assertEquals(t0 + 61_000L, slept.first().time); assertEquals(t0 + 374_000L, slept.last().time)
        assertTrue(slept.zipWithNext().all { (a, b) -> b.time - a.time in 1..60_000 && b.level >= a.level })
        assertTrue(gaps.add(mark(380, mah + 580f, 51), 5000f, 39f).isEmpty())
    }

    @Test fun theRingHasNoHoleAndTheAverageCountsIt() {
        val gaps = PowerGaps(); val steps = PowerSteps(); val all = mutableListOf<PowerSampleEntity>()
        fun read(s: Int, watts: Float, mah: Float, level: Int) {
            val slept = gaps.add(mark(s, mah, level), 5000f, 38f)
            if (slept.isNotEmpty()) all += steps.cut() + slept
            all += steps.add(PowerSampleEntity(t0 + s * 1000L, watts, watts, level, 38f, true))
        }
        for (s in 0..600 step 5) read(s, 24f, 2000f + 6000f * s / 3600, 40 + s / 50)
        for (s in 1200..1800 step 5) read(s, 24f, 3000f + 3000f * (s - 600) / 3600 + 3000f * (s - 1200) / 3600, 62 + (s - 1200) / 50)
        assertTrue(all.zipWithNext().all { (a, b) -> b.time > a.time })
        val session = PowerSession(true, all, true)
        assertEquals(12f, session.at(t0 + 900_000L)!!.watts, 0.2f)
        assertEquals(24f, session.at(t0 + 500_000L)!!.watts, 0.2f); assertEquals(24f, session.at(t0 + 1_300_000L)!!.watts, 0.2f)
        assertEquals(20f, session.average!!, 0.3f) // 10 min at 24, 10 at 12, 10 at 24
        assertEquals(24f, session.top.peak, 0f)
    }

    @Test fun nothingIsMadeUp() {
        fun after(next: PowerGaps.Mark, design: Float? = 5000f, step: Float = 1f): List<PowerSampleEntity> { val g = PowerGaps(); awake(g, step = step); return g.add(next, design, 38f) }
        assertTrue(after(mark(375, 2700f, 51)).isNotEmpty())
        assertTrue(after(mark(375, 2100f, 51)).isEmpty()) // the counter stood still
        assertTrue(after(mark(375, 2700f, 51, restart = 60_000L)).isEmpty()) // the phone was restarted, or its clock set
        assertTrue(after(mark(375, 2090f, 38)).isEmpty()) // unplugged in between
        assertTrue(after(mark(60 + 3 * 3600, 4500f, 90)).isEmpty()) // hours
        assertTrue(after(mark(375, 2.7f, 51)).isEmpty()) // another unit
        assertTrue(after(mark(120, 2200f, 42), step = 50f).isEmpty()) // steps of 50 mAh: 100 more is anything from 50 to 150
        // One of two cells, nearly empty: half of it would be missing.
        val low = PowerGaps(); low.add(mark(0, 100f, 4), 5000f, 38f)
        assertTrue(low.add(mark(300, 325f, 13), 5000f, 38f).isEmpty())
        assertTrue(after(mark(375, 2700f, 51), design = null).isNotEmpty())
        val fresh = PowerGaps(); fresh.add(mark(0, 2000f, 40), 5000f, 38f); fresh.clear()
        assertTrue(fresh.add(mark(400, 2700f, 51), 5000f, 38f).isEmpty())
    }

    @Test fun twoCellsCountTwice() {
        val g = PowerGaps()
        g.add(mark(0, 1000f, 40), 5000f, 38f); g.add(mark(5, 1004f, 40), 5000f, 38f)
        // 2500 mAh by the counter, 5000 by the profile: 300 more in one of two cells is 600.
        assertEquals(0.6f * 4f / (355f / 3600f), g.add(mark(360, 1304f, 52), 5000f, 38f).first().watts, 0.1f)
    }

    @Test fun theProcessWasEndedMeanwhile() {
        val before = mark(0, 2000f, 40)
        assertEquals(before, PowerGaps.Mark.of(before.text()))
        assertNull(PowerGaps.Mark.of(null)); assertNull(PowerGaps.Mark.of("1;2"))
        val g = PowerGaps(); g.restore(PowerGaps.Mark.of(before.text()))
        assertNotNull(g.add(mark(400, 2700f, 54), 5000f, 38f).firstOrNull())
    }
}
