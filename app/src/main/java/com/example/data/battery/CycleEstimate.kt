package com.example.data.battery

internal fun batteryPercent(level: Int, scale: Int): Int? =
    if (scale > 0 && level in 0..scale) (level.toLong() * 100 / scale).toInt() else null

internal fun officialCycleCount(sdk: Int, reading: () -> Int): Int =
    if (sdk < 34) -1 else reading().takeIf { it in 0 until Int.MAX_VALUE } ?: -1

/** A rise this big between two unplugged samples is a charge the app didn't see, not noise. */
internal const val UNSEEN_CHARGE_MIN_RISE = 3

internal data class ChargeSample(val level: Int?, val plugged: Boolean?, val elapsedMs: Long, val wallMs: Long)
internal data class EstimateDisplay(val cycles: Int, val progress: Int, val manual: Boolean)

/**
 * Charge cycles counted the way the battery itself counts them: every percent charged adds up,
 * 100 = one cycle, partial charges included.
 *
 * The app only sees the battery when it gets a sample (app open, widget, the 15-minute check),
 * and on many phones it is stopped for hours. So it counts every rise between two samples, even
 * across a gap or a reboot: if the level went from 30 to 85, at least 55 points were charged in
 * between (more if the phone was used meanwhile), so the count never goes above the real one.
 * While plugged in, only new highs count, so a battery held at 80 % that dips to 79 and comes
 * back isn't counted again. A rise of 1–2 points between two unplugged samples is reading noise.
 *
 * [peak]: the reference level (the last level, or the highest one while plugged in).
 * [base]: a starting count the person typed in (their phone's own number); [sinceBase] is what
 * was charged after it, so the display is base + sinceBase / 100.
 */
internal data class CycleEstimate(
    val charged: Float = 0f,
    val peak: Int? = null,
    val elapsed: Long = -1L,
    val wall: Long = -1L,
    val base: Int? = null,
    val sinceBase: Float = 0f,
    val wasPlugged: Boolean? = null,
) {
    fun observe(s: ChargeSample): CycleEstimate {
        // A delayed sample from another caller on this same boot is older than what we have.
        val oldBoot = if (wall >= 0 && elapsed >= 0) wall - elapsed else null
        val sameBoot = oldBoot != null && kotlin.math.abs((s.wallMs - s.elapsedMs) - oldBoot) <= 10_000L
        if (sameBoot && s.elapsedMs < elapsed) return this
        val l = s.level?.takeIf { it in 0..100 }
        val plugged = s.plugged
        // An unreadable sample says nothing: keep the reference as it is.
        if (l == null || plugged == null) return this
        val ref = peak
        val rise = if (ref == null) 0 else (l - ref).coerceAtLeast(0)
        val counts = rise > 0 && (plugged || wasPlugged == true || rise >= UNSEEN_CHARGE_MIN_RISE)
        val gain = if (counts) rise.toFloat() else 0f
        val newRef = when {
            ref == null || l >= ref -> l
            plugged -> ref // high-water while charging
            else -> l // discharging: follow the level down
        }
        return copy(
            charged = charged + gain,
            sinceBase = if (base != null) sinceBase + gain else sinceBase,
            peak = newRef,
            elapsed = s.elapsedMs,
            wall = s.wallMs,
            wasPlugged = plugged,
        )
    }

    /** Saves the starting count (null removes it). Only charging after this moment is added to it. */
    fun setBase(value: Int?, s: ChargeSample): CycleEstimate = observe(s).copy(base = value, sinceBase = 0f)

    fun display(): EstimateDisplay {
        val points = if (base == null) charged else sinceBase
        return EstimateDisplay((base ?: 0) + (points / 100f).toInt(), (points % 100f).toInt(), base != null)
    }
}
