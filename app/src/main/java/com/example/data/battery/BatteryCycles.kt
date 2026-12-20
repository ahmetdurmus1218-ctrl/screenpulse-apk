package com.example.data.battery

/**
 * The phone's own charge-cycle counter, when Android gives it to apps. Plain Kotlin, unit-tested.
 *
 * - BatteryManager.EXTRA_CYCLE_COUNT ("android.os.extra.CYCLE_COUNT") in the
 *   ACTION_BATTERY_CHANGED broadcast, Android 14 (API 34) and later. AOSP fills it from the
 *   battery driver's cycle_count; some makers send nothing or 0 (Samsung did on the owner's phone,
 *   vivo sent the real count).
 * - Otherwise the driver's cycle_count file, which most phones block for apps; tried quietly.
 *
 * Build 2.1 read getIntProperty(6) here. 6 is BATTERY_PROPERTY_STATUS (2 charging, 3 discharging,
 * 5 full), not a cycle count: that is the wrong "hardware cycles" number it showed.
 */
object BatteryCycles {
    /** Same string as BatteryManager.EXTRA_CYCLE_COUNT (API 34). */
    const val EXTRA_CYCLE_COUNT = "android.os.extra.CYCLE_COUNT"
    const val API_34 = 34

    val SYSFS_PATHS = listOf(
        "/sys/class/power_supply/battery/cycle_count",
        "/sys/class/power_supply/bms/cycle_count",
    )

    /** Highest believable count: phones are rated for ~800–2000 cycles; garbage is often huge or negative. */
    const val MAX_PLAUSIBLE = 20_000

    fun plausible(value: Int?): Int? = value?.takeIf { it in 1..MAX_PLAUSIBLE }

    /**
     * The counter, or -1. [extra] reads an int extra of the battery broadcast (-1 when missing);
     * [readFile] returns a file's text or null. Zero counts as "not reported".
     */
    fun hardware(sdk: Int, extra: (String) -> Int, readFile: (String) -> String?): Int {
        if (sdk >= API_34) plausible(extra(EXTRA_CYCLE_COUNT))?.let { return it }
        for (path in SYSFS_PATHS) {
            plausible(readFile(path)?.trim()?.toIntOrNull())?.let { return it }
        }
        return -1
    }
}
