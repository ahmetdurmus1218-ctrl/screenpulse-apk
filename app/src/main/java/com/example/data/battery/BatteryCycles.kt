package com.example.data.battery

/**
 * Charge-cycle sources, best first. Plain Kotlin (no Android types) so it is unit-tested.
 *
 * 1. The real counter, when the phone gives it to ordinary apps:
 *    `BatteryManager.EXTRA_CYCLE_COUNT` ("android.os.extra.CYCLE_COUNT") in the
 *    ACTION_BATTERY_CHANGED broadcast, Android 14 (API 34) and later. AOSP fills it from the
 *    battery driver's `cycle_count` node; some makers send nothing or 0 (seen on Samsung).
 *    The Play build 2.1 read `getIntProperty(6)` here, which is BATTERY_PROPERTY_STATUS
 *    (charging / discharging / full), not a cycle count: that is the wrong number it showed.
 * 1b. Samsung keeps its counter (mSavedBatteryUsage) out of reach of apps, but writes it into
 *    its own diagnostic report (*#9900# > Run dumpstate/logcat > Copy to sdcard, folder "log").
 *    The test build reads that report from a folder the person picks once (SamsungLog).
 * 2. The driver's `cycle_count` file. Most phones block it for apps (SELinux); where it is
 *    open it is the same counter, so it is tried quietly.
 * 3. Otherwise nothing: the tile says "not supported".
 */
object BatteryCycles {
    /** Same string as BatteryManager.EXTRA_CYCLE_COUNT (API 34), so older SDK stubs aren't needed. */
    const val EXTRA_CYCLE_COUNT = "android.os.extra.CYCLE_COUNT"
    const val API_34 = 34

    val SYSFS_PATHS = listOf(
        "/sys/class/power_supply/battery/cycle_count",
        "/sys/class/power_supply/bms/cycle_count",
    )

    /** Highest believable count: phones are rated for ~500–2000 cycles; garbage is often huge or negative. */
    const val MAX_PLAUSIBLE = 20_000

    fun plausible(value: Int?): Int? = value?.takeIf { it in 1..MAX_PLAUSIBLE }

    /** Where the hardware number came from, or why there is none. Shown in the test build. */
    enum class Source { SYSTEM, FILE, SAVED, OLD_ANDROID, SENT_ZERO, NOT_SENT }

    data class Reading(val count: Int, val source: Source)

    /**
     * The phone's own counter from the broadcast or the driver file.
     * [extra] reads an int extra of the battery broadcast (-1 when missing);
     * [readFile] returns a file's text or null (denied, missing).
     * Zero is treated as "not reported": several phones send 0 for a counter they don't fill.
     * With no count, the source says why: Android older than 14, the phone sent 0, or nothing.
     */
    fun systemReading(sdk: Int, extra: (String) -> Int, readFile: (String) -> String?): Reading {
        val raw = if (sdk >= API_34) extra(EXTRA_CYCLE_COUNT) else -1
        plausible(raw)?.let { return Reading(it, Source.SYSTEM) }
        for (path in SYSFS_PATHS) {
            plausible(readFile(path)?.trim()?.toIntOrNull())?.let { return Reading(it, Source.FILE) }
        }
        val why = when {
            sdk < API_34 -> Source.OLD_ANDROID
            raw == 0 -> Source.SENT_ZERO
            else -> Source.NOT_SENT
        }
        return Reading(-1, why)
    }

    /** Count only, -1 when there is none. */
    fun hardware(sdk: Int, extra: (String) -> Int, readFile: (String) -> String?): Int =
        systemReading(sdk, extra, readFile).count

    /** The count read from Samsung's *#9900# report, saved as "count,millis". */
    fun formatSaved(count: Int, readAtMillis: Long): String = "$count,$readAtMillis"

    /** Count from [formatSaved] text, or -1 when missing or damaged. */
    fun parseSaved(text: String?): Int {
        val parts = text?.trim()?.split(',') ?: return -1
        if (parts.size != 2 || (parts[1].toLongOrNull() ?: 0L) <= 0L) return -1
        return plausible(parts[0].toIntOrNull()) ?: -1
    }
}
