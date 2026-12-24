package com.example.data.battery

import com.example.data.database.PowerSampleEntity
import kotlin.math.abs

/**
 * A phone may put the app to sleep while it charges with the screen off: no readings then. What
 * went into the battery meanwhile still shows in its own charge counter, so the average power of
 * that time is measured, only not its ups and downs. Where the counter can't tell (none, too
 * coarse, another unit) the time stays empty.
 */
internal class PowerGaps {
    /** One reading while charging. [elapsed]: the time since the phone was started. */
    data class Mark(val time: Long, val elapsed: Long, val counterMah: Float, val volts: Float, val level: Int) {
        fun text() = "$time;$elapsed;$counterMah;$volts;$level"

        companion object {
            fun of(text: String?): Mark? = runCatching {
                val p = text!!.split(';')
                Mark(p[0].toLong(), p[1].toLong(), p[2].toFloat(), p[3].toFloat(), p[4].toInt())
            }.getOrNull()
        }
    }

    private var last: Mark? = null
    private var grain: Float? = null // the smallest step the counter was seen to make, mAh

    /** Not charging (any more), or nothing readable: the next reading starts afresh. */
    fun clear() { last = null }

    /** From before the app's process was ended by the phone. */
    fun restore(mark: Mark?) { if (last == null) last = mark }

    /** The samples for the time since the reading before [now], oldest first; empty when there
     *  was no gap or nothing can be said about it. */
    fun add(now: Mark, designMah: Float?, temperature: Float): List<PowerSampleEntity> {
        val before = last
        last = now
        if (before == null) return emptyList()
        val gap = now.time - before.time
        val moved = now.counterMah - before.counterMah
        if (gap < GAP_MS) {
            if (moved != 0f) grain = minOf(grain ?: Float.MAX_VALUE, abs(moved))
            return emptyList()
        }
        // Restarted, or its clock was set, meanwhile.
        if (abs(now.elapsed - before.elapsed - gap) > 5_000L || gap > MAX_MS) return emptyList()
        if (now.level < 3 || now.level < before.level) return emptyList()
        val cells = PowerCalibrator.cells(designMah, now.counterMah, now.level)
        val whole = now.counterMah * cells / now.level * 100f
        // Micro-ampere hours of the whole battery, as Android asks for? Not every phone sends that
        // (and one of two cells isn't known for sure while the battery is nearly empty).
        if (whole !in (if (designMah != null) designMah * 0.63f..designMah * 1.6f else 1_500f..30_000f)) return emptyList()
        // Seen one step late at either end: that has to stay small beside what was counted.
        if (moved < 5f * (grain ?: (now.counterMah / now.level))) return emptyList()
        val watts = moved * cells / 1000f / (gap / 3_600_000f) * (before.volts + now.volts) / 2f
        if (watts !in 0.1f..300f) return emptyList()
        val from = before.time + EDGE_MS
        val to = now.time - EDGE_MS
        val pieces = ((to - from) / STEP_MS + 1).toInt()
        return (0..pieces).map { i ->
            val t = from + (to - from) * i / pieces
            val level = before.level + ((now.level - before.level) * (t - before.time).toFloat() / gap).toInt()
            PowerSampleEntity(t, watts, watts, level, temperature, true)
        }
    }

    companion object {
        /** Readings come every five seconds while charging. */
        const val GAP_MS = 40_000L
        private const val MAX_MS = 90 * 60_000L // longer: may have been unplugged in between, unseen
        private const val STEP_MS = 60_000L
        private const val EDGE_MS = 1_000L
    }
}
