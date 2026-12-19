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
 * 1b. Samsung keeps its counter in `dumpsys battery` (mSavedBatteryUsage), which apps can
 *    read only after a one-time `adb shell pm grant <package> android.permission.DUMP`.
 * 2. The driver's `cycle_count` file. Most phones block it for apps (SELinux); where it is
 *    open it is the same counter, so it is tried quietly.
 * 3. Otherwise an estimate: % charged that ScreenPulse saw, 100 points = one cycle, added to
 *    a starting number the person typed from their phone's own battery page (Samsung:
 *    Settings › Battery › Battery information, where Samsung shows it), or from 0 at install.
 *    Always shown as an estimate (~), never as the phone's value.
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

    /**
     * The phone's own counter, or -1.
     * [extra] reads an int extra of the battery broadcast (-1 when missing);
     * [readFile] returns a file's text or null (denied, missing).
     * Zero is treated as "not reported": several phones send 0 for a counter they don't fill.
     */
    fun hardware(sdk: Int, extra: (String) -> Int, readFile: (String) -> String?): Int {
        if (sdk >= API_34) plausible(extra(EXTRA_CYCLE_COUNT))?.let { return it }
        for (path in SYSFS_PATHS) {
            plausible(readFile(path)?.trim()?.toIntOrNull())?.let { return it }
        }
        return -1
    }

    private val DUMP_DIRECT = Regex("""(?im)^\s*(?:battery\s+cycle\s+count|cycle\s+count|cycle_count|mBatteryCycleCount)\s*[:=]\s*\[?(\d+)]?\s*$""")
    private val DUMP_SAMSUNG_USAGE = Regex("""(?im)^\s*mSavedBatteryUsage\s*[:=]\s*\[?(\d+)]?\s*$""")

    /**
     * Cycle count from `dumpsys battery` text, or -1. Only readable when the person granted
     * ScreenPulse android.permission.DUMP once with adb (a "development" permission; it stays
     * until the app is uninstalled). Samsung writes mSavedBatteryUsage there: charge used in
     * hundredths of a cycle (25206 = 252 cycles). A plain "cycle count" line wins if present.
     * Not checked on every Samsung: whether this equals the number in Samsung's own Settings.
     */
    fun fromDump(dump: String?): Int {
        if (dump.isNullOrBlank()) return -1
        if (Regex("(?i)permission denial|requires android\\.permission\\.DUMP").containsMatchIn(dump)) return -1
        fun single(r: Regex) = r.findAll(dump).mapNotNull { it.groupValues[1].toLongOrNull() }.toSet().singleOrNull()
        single(DUMP_DIRECT)?.let { v -> plausible(v.takeIf { it <= Int.MAX_VALUE }?.toInt())?.let { return it } }
        single(DUMP_SAMSUNG_USAGE)?.let { v -> plausible((v / 100).toInt())?.let { return it } }
        return -1
    }

    data class Estimate(val count: Int, val progressPct: Int, val fromUserBase: Boolean)

    /**
     * [cumulativePercent]: all % points charged that the app has seen since install.
     * [baseCount]/[baseCumulative]: the number the person typed, and the running total at
     * that moment, so only charging after it is added on top.
     */
    fun estimate(cumulativePercent: Float, baseCount: Int?, baseCumulative: Float): Estimate {
        val base = baseCount?.takeIf { it in 0..MAX_PLAUSIBLE }
        val tracked = if (base != null) (cumulativePercent - baseCumulative).coerceAtLeast(0f)
        else cumulativePercent.coerceAtLeast(0f)
        val whole = (tracked / 100f).toInt()
        return Estimate(
            count = (base ?: 0) + whole,
            progressPct = (tracked % 100f).toInt().coerceIn(0, 99),
            fromUserBase = base != null,
        )
    }

    /** What the person typed in the dialog, or null if it isn't a usable count. */
    fun parseTyped(text: String): Int? =
        text.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) && it.length <= 5 }
            ?.toIntOrNull()?.takeIf { it in 0..MAX_PLAUSIBLE }
}
