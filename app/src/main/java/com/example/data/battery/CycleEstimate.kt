package com.example.data.battery

internal const val MAX_OBSERVED_INTERVAL_MS = 30 * 60 * 1000L

internal fun batteryPercent(level: Int, scale: Int): Int? =
    if (scale > 0 && level in 0..scale) (level.toLong() * 100 / scale).toInt() else null

internal fun officialCycleCount(sdk: Int, reading: () -> Int): Int =
    if (sdk < 34) -1 else reading().takeIf { it in 0 until Int.MAX_VALUE } ?: -1

internal data class ChargeSample(val level: Int?, val plugged: Boolean?, val elapsedMs: Long, val wallMs: Long)
internal data class EstimateDisplay(val cycles: Int, val progress: Int, val manual: Boolean)

/** Observed high-water increments; no additions at unplug, on missing data or beyond a sample gap. */
internal data class CycleEstimate(
    val charged: Float = 0f,
    val peak: Int? = null,
    val elapsed: Long = -1L,
    val wall: Long = -1L,
    val base: Int? = null,
    val sinceBase: Float = 0f,
    val basePeak: Int? = null,
) {
    fun observe(s: ChargeSample): CycleEstimate {
        // Ignore a delayed operation from another foreground/service caller on this same boot.
        val oldBoot = if (wall >= 0 && elapsed >= 0) wall - elapsed else null
        val currentBoot = s.wallMs - s.elapsedMs
        val sameBoot = oldBoot != null && kotlin.math.abs(currentBoot - oldBoot) <= 10_000L
        if (sameBoot && s.elapsedMs < elapsed) return this
        val l = s.level?.takeIf { it in 0..100 }
        if (s.plugged != true || l == null) return copy(peak = null, basePeak = null, elapsed = s.elapsedMs, wall = s.wallMs)
        val recent = sameBoot && s.elapsedMs - elapsed in 0..MAX_OBSERVED_INTERVAL_MS &&
            s.wallMs - wall in 0..MAX_OBSERVED_INTERVAL_MS
        val p = peak.takeIf { recent }
        val m = basePeak.takeIf { recent && base != null }
        return copy(
            charged = charged + (p?.let { (l - it).coerceAtLeast(0) } ?: 0),
            peak = maxOf(l, p ?: l),
            elapsed = s.elapsedMs,
            wall = s.wallMs,
            sinceBase = sinceBase + (m?.let { (l - it).coerceAtLeast(0) } ?: 0),
            basePeak = if (base != null) maxOf(l, m ?: l) else null,
        )
    }

    fun setBase(value: Int?, s: ChargeSample): CycleEstimate {
        val observed = observe(s)
        val nowPlugged = s.level?.takeIf { s.plugged == true && observed.elapsed == s.elapsedMs && it in 0..100 }
        return observed.copy(base = value, sinceBase = 0f, basePeak = if (value != null) nowPlugged else null)
    }

    fun display(): EstimateDisplay {
        val points = if (base == null) charged else sinceBase
        return EstimateDisplay((base ?: 0) + (points / 100f).toInt(), (points % 100f).toInt(), base != null)
    }
}
