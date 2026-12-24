package com.example.data.battery

import com.example.data.database.PowerSampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerSessionsTest {
    private val min = 60_000L
    private fun p(minute: Double, watts: Float, level: Int, charging: Boolean = true) =
        PowerSampleEntity((minute * min).toLong() + 1_000_000L, watts, watts, level, 30f, charging)

    @Test fun chargingsAreToldApart() {
        val s = listOf(p(0.0, 3f, 40, false), p(1.0, 30f, 40), p(2.0, 50f, 45), p(3.0, 40f, 50), p(3.5, 3f, 50, false), p(5.0, 20f, 49), p(8.0, 22f, 55))
        val c = PowerSession.charges(s, chargingNow = true)
        assertEquals(2, c.size)
        assertTrue(c[0].ongoing); assertFalse(c[1].ongoing)
        assertEquals(50f, c[1].top.peak, 0f); assertEquals(2 * min, c[1].durationMs)
        assertEquals((40f + 45f) / 2, c[1].average!!, 0.01f)
        assertEquals(40 to 50, c[1].startLevel to c[1].endLevel)
        assertFalse(PowerSession.charges(s, chargingNow = false)[0].ongoing)
    }

    @Test fun anUnpluggingNobodySawStillEndsACharging() {
        // The app wasn't running in between: the battery is lower than it was.
        val c = PowerSession.charges(listOf(p(0.0, 30f, 60), p(5.0, 30f, 80), p(100.0, 30f, 30), p(105.0, 30f, 45)), true)
        assertEquals(2, c.size); assertEquals(30, c[0].startLevel)
    }

    @Test fun fullAndLeftPluggedInEndsWhenItWasFull() {
        val s = (0..60).map { p(it.toDouble(), 20f, 40 + it) } + (61..300).map { p(it.toDouble(), 0f, 100) }
        val c = PowerSession.charges(s, true).single()
        assertEquals(61 * min, c.durationMs); assertFalse(c.ongoing); assertEquals(100, c.endLevel)
    }

    @Test fun aFullBatteryIsNotChargingNow() {
        // The page's data still has the charging as going on; the phone already says "full".
        val known = PowerSession.charges(listOf(p(0.0, 30f, 60), p(5.0, 4f, 100)), chargingNow = true)
        assertTrue(known[0].ongoing)
        val full = PowerSession.upToNow(known, null, charging = false).single()
        assertFalse(full.ongoing); assertEquals(known[0].points, full.points)
        assertTrue(PowerSession.upToNow(known, null, charging = null)[0].ongoing) // not read yet
        val live = known[0].with(p(5.1, 5f, 100))
        assertEquals(listOf(live), PowerSession.upToNow(known, live, charging = true))
    }

    @Test fun aGapStaysAGap() {
        val s = PowerSession(true, listOf(p(0.0, 20f, 10), p(1.0, 40f, 12), p(20.0, 10f, 50), p(21.0, 10f, 51)), false)
        assertEquals(30f, s.at(p(0.5, 0f, 0).time)!!.watts, 0.01f)
        assertNull(s.at(p(10.0, 0f, 0).time))
        assertEquals(20f, s.average!!, 0.01f) // (30 + 10) / 2: the gap counts for nothing
        assertEquals(40f, s.at(p(1.2, 0f, 0).time)!!.watts, 0f)
        assertNull(s.at(p(-5.0, 0f, 0).time))
    }

    @Test fun batteryUseIsSinceTheLastCharging() {
        val s = listOf(p(0.0, 5f, 90, false), p(1.0, 30f, 90), p(3.0, 2f, 92, false), p(60.0, 4f, 88, false))
        val b = PowerSession.onBattery(s, chargingNow = false)!!
        assertEquals(92, b.startLevel); assertTrue(b.ongoing); assertNull(b.average)
        val plugged = PowerSession.onBattery(s + p(61.0, 30f, 88), chargingNow = true)!!
        assertEquals(88, plugged.endLevel); assertFalse(plugged.ongoing)
        assertNull(PowerSession.onBattery(listOf(p(0.0, 30f, 50)), true))
        assertTrue(PowerSession.charges(emptyList(), true).isEmpty())
    }

    @Test fun theReadingsAreGatheredIntoSteps() {
        val steps = PowerSteps()
        val out = mutableListOf<PowerSampleEntity>()
        // Two seconds apart: a minute on battery, plugged in, a minute of charging.
        for (t in 0..29) out += steps.add(PowerSampleEntity(t * 2000L + 1, 4f, 4f, 50, 30f, false))
        val before = out.size
        for (t in 30..60) out += steps.add(PowerSampleEntity(t * 2000L + 1, 20f + t % 2 * 10, 20f + t % 2 * 10, 51, 30f, true))
        assertEquals(1, before) // the first one at once, the minute isn't over yet
        val charging = out.filter { it.charging }
        assertEquals(60_001L, charging.first().time)
        assertEquals(7, charging.size)
        assertEquals(30f, charging[2].peak, 0f); assertEquals(25f, charging[1].watts, 3f)
        assertEquals(out.map { it.time }.sorted().distinct(), out.map { it.time })
        assertEquals(59 * 1000L - 1000 + 1, out.last { !it.charging }.time) // the battery's last, closed by the plug
    }
}
