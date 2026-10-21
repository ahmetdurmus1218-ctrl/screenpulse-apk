package com.example.data.model

/** One unplug → plug-in period as shown in "Şarj Geçmişi". For the ongoing period
 *  (phone unplugged right now) endTime is "now" and endLevel is the current %. */
data class ChargePeriod(
    val startTime: Long,
    val endTime: Long,
    val isOngoing: Boolean,
    val startLevel: Int,
    val endLevel: Int,
    val screenOnMs: Long,
    val screenOffMs: Long
) {
    val durationMs: Long get() = (endTime - startTime).coerceAtLeast(0L)
    val usedPct: Int get() = (startLevel - endLevel).coerceAtLeast(0)
}
