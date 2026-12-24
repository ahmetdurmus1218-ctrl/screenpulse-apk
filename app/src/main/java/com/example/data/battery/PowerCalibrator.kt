package com.example.data.battery

import kotlin.math.abs

/**
 * Measures how much of the real current BATTERY_PROPERTY_CURRENT_NOW tells. While fast charging,
 * many phones report the current in the cable (before the charge pump that halves the voltage and
 * doubles the current) or that of one of two cells: the watts come out a half or a third of what
 * goes into the battery. The charge that really arrives shows in the charge counter and in the
 * percentage; what arrived, divided by what the current adds up to over the same time, is the factor.
 *
 * One charging (or one spell on battery) from one instance: [add] samples, a factor comes back
 * once it is measured. [designMah]: the battery's capacity by the phone's own profile, or null.
 */
internal class PowerCalibrator(private val designMah: Float?) {
    /** [ms]: elapsed time; [counterMah]: the charge counter; [amps]: the reported current, no sign. */
    data class Sample(val ms: Long, val level: Int?, val counterMah: Float?, val amps: Float)

    private data class Mark(val ms: Long, val value: Float, val sum: Float)

    private var last: Sample? = null
    private var sum = 0f // mAh the reported current adds up to
    private var levelMark: Mark? = null
    private var counterMark: Mark? = null
    private var counterSteps = 0
    private var widestGap = 0L
    private var latestCounter: Float? = null
    private var levelSays: Float? = null

    /** The factor after this sample, or null when there is nothing (new) to say. */
    fun add(s: Sample): Float? {
        val before = last
        last = s
        if (before == null) return null
        val gap = s.ms - before.ms
        if (gap <= 0) { last = before; return null }
        if (gap > MAX_GAP_MS) { restart(); return null }
        sum += (before.amps + s.amps) / 2 * gap / 3600f
        widestGap = maxOf(widestGap, gap)

        // Both only move in steps, so everything is measured from one step to a later one.
        var fromCounter: Float? = null
        if (s.counterMah != null && before.counterMah != null && s.counterMah != before.counterMah) {
            val mark = counterMark
            if (mark == null) counterMark = Mark(s.ms, s.counterMah, sum)
            else {
                counterSteps++
                val moved = abs(s.counterMah - mark.value) * cells(designMah, s.counterMah, s.level)
                if (counterSteps >= 3 && moved >= 15f && longEnough(s.ms - mark.ms)) {
                    fromCounter = ratio(moved, sum - mark.sum)
                    latestCounter = fromCounter
                    // Starts over now and then: near full the phone may leave the charge pump.
                    if (s.ms - mark.ms >= 180_000L) { counterMark = Mark(s.ms, s.counterMah, sum); counterSteps = 0 }
                }
            }
        }
        var fromLevel: Float? = null
        if (designMah != null && s.level != null && before.level != null && s.level != before.level) {
            val mark = levelMark
            if (mark == null) levelMark = Mark(s.ms, s.level.toFloat(), sum)
            else {
                val steps = abs(s.level - mark.value)
                if (steps >= 3 && longEnough(s.ms - mark.ms)) fromLevel = ratio(steps / 100f * designMah, sum - mark.sum)
                if (steps >= 8) levelMark = Mark(s.ms, s.level.toFloat(), sum) // keeps following the charge
            }
        }
        // The counter is the finer of the two, but its unit differs by phone; the percentage is
        // coarse and always right. So the counter counts as long as the percentage doesn't object.
        if (fromLevel != null) levelSays = fromLevel
        val level = levelSays ?: return fromCounter
        val counter = latestCounter
        return if (counter != null && counter / level in 0.7f..1.4f) fromCounter else fromLevel
    }

    private fun restart() {
        sum = 0f; levelMark = null; counterMark = null; counterSteps = 0; latestCounter = null; levelSays = null; widestGap = 0L
    }

    /** The steps are seen up to one sample late: that has to stay small beside the time measured. */
    private fun longEnough(ms: Long) = ms >= MIN_MS && widestGap <= ms * 0.12f

    private fun ratio(arrived: Float, reported: Float): Float? {
        if (reported < 1f) return null
        val r = arrived / reported
        return when {
            r !in 0.4f..8f -> null // something else is wrong: don't touch the phone's number
            else -> settle(r)
        }
    }

    companion object {
        private const val MAX_GAP_MS = 90_000L
        private const val MIN_MS = 45_000L

        /** A charge pump or a second cell hides half the current or more. Anything near 1 is the phone
         *  telling the truth beside a worn battery or a profile with another model's capacity (the
         *  vivo X300: 6040 mAh by its profile, about 5000 by its counter): then its number stays. */
        fun settle(factor: Float): Float = if (factor in 0.65f..1.5f) 1f else factor

        /** 2 when the counter holds only one of two cells in series (half the battery's capacity). */
        fun cells(designMah: Float?, counterMah: Float?, level: Int?): Float {
            if (designMah == null || counterMah == null || level == null || level < 15) return 1f
            return if (designMah / (counterMah / level * 100f) in 1.6f..2.5f) 2f else 1f
        }
    }
}
