package com.example.data.battery

import com.example.data.database.PowerSampleEntity

/** One charging, or one spell on battery, as it was measured. Nothing is filled in: where no
 *  sample was taken (the app wasn't running, the screen was off on battery) there is a gap. */
class PowerSession(val charging: Boolean, val points: List<PowerSampleEntity>, val ongoing: Boolean) {
    val start: Long get() = points.first().time
    val end: Long get() = points.last().time
    val durationMs: Long get() = end - start
    val startLevel: Int get() = points.first().level
    val endLevel: Int get() = points.last().level

    /** The sample with the highest power. */
    val top: PowerSampleEntity by lazy { points.maxBy { it.peak } }

    /** The average over the time that was measured, or null when hardly any was. */
    val average: Float? by lazy {
        var sum = 0.0
        var time = 0L
        for (i in 1 until points.size) {
            val dt = points[i].time - points[i - 1].time
            if (dt > gapMs) continue
            sum += (points[i].watts + points[i - 1].watts) / 2.0 * dt
            time += dt
        }
        if (time >= 10_000L) (sum / time).toFloat() else null
    }

    private val gapMs get() = if (charging) CHARGING_GAP_MS else BATTERY_GAP_MS

    /** What was measured at [t], between the samples around it; null in a gap. */
    fun at(t: Long): PowerSampleEntity? {
        val i = points.binarySearchBy(t) { it.time }
        if (i >= 0) return points[i]
        val after = points.getOrNull(-i - 1)
        val before = points.getOrNull(-i - 2)
        if (before == null || after == null) {
            // Just outside: the nearest one still tells.
            val near = before ?: after ?: return null
            return near.takeIf { kotlin.math.abs(it.time - t) <= NEAR_MS }
        }
        if (after.time - before.time > gapMs) return listOf(before, after).minBy { kotlin.math.abs(it.time - t) }.takeIf { kotlin.math.abs(it.time - t) <= NEAR_MS }
        val f = (t - before.time).toFloat() / (after.time - before.time)
        val near = if (f < 0.5f) before else after
        return near.copy(time = t, watts = before.watts + (after.watts - before.watts) * f)
    }

    /** With the reading of this moment at its end. */
    fun with(now: PowerSampleEntity): PowerSession =
        if (now.time <= end) this else PowerSession(charging, points + now, ongoing)

    companion object {
        const val CHARGING_GAP_MS = 5 * 60_000L
        const val BATTERY_GAP_MS = 3 * 60_000L
        private const val NEAR_MS = 30_000L
        private const val NEW_CHARGE_MS = 3 * 3_600_000L
        private const val FULL_WATTS = 1f

        /** The chargings in [samples] (oldest first), newest first. */
        fun charges(samples: List<PowerSampleEntity>, chargingNow: Boolean): List<PowerSession> {
            val runs = mutableListOf<MutableList<PowerSampleEntity>>()
            var before: PowerSampleEntity? = null
            for (s in samples) {
                val b = before
                before = s
                if (!s.charging) continue
                // The battery went down, or hours without a sample: unplugged in between, unseen.
                val same = b != null && b.charging && s.level >= b.level - 1 && s.time - b.time <= NEW_CHARGE_MS
                if (same) runs.last() += s else runs += mutableListOf(s)
            }
            return runs.mapIndexedNotNull { i, run ->
                val ongoing = chargingNow && i == runs.lastIndex && samples.last().charging
                // Full and still plugged in, for hours perhaps: the charging ended when it was full.
                val last = run.indexOfLast { it.watts >= FULL_WATTS }
                val full = last >= 0 && run.last().level >= 99 && last + 1 < run.size
                val points = if (full) run.subList(0, last + 2) else run
                PowerSession(true, points, ongoing && !full).takeIf { it.ongoing || it.durationMs >= 60_000L }
            }.reversed()
        }

        /** [known] beside what the phone says this moment: [live] is the charging going on. With
         *  [charging] false (full, paused, unplugged) none is, also when the page's data still
         *  has the last one as going on: its last sample isn't "now". null: not read yet. */
        fun upToNow(known: List<PowerSession>, live: PowerSession?, charging: Boolean?): List<PowerSession> = when {
            live != null -> listOf(live) + known.filter { it.start != live.start }
            charging == false -> known.map { if (it.ongoing) PowerSession(it.charging, it.points, false) else it }
            else -> known
        }

        /** The time on battery since the last charging, or before it while the phone charges. */
        fun onBattery(samples: List<PowerSampleEntity>, chargingNow: Boolean): PowerSession? {
            val to = samples.indexOfLast { !it.charging }
            if (to < 0) return null
            val from = samples.subList(0, to + 1).indexOfLast { it.charging } + 1
            return PowerSession(false, samples.subList(from, to + 1), !chargingNow && to == samples.lastIndex)
        }
    }
}
