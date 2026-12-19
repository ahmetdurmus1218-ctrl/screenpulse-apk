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
 *    read only with android.permission.DUMP. The test build lets the person give it once on
 *    the phone itself (Wireless debugging pairing, no computer, no Shizuku); after that the
 *    app reads it whenever it needs. The reading made during that setup is also saved.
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
    enum class Source { SYSTEM, FILE, DUMP, SAVED, OLD_ANDROID, SENT_ZERO, NOT_SENT }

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

    /** The Samsung reading saved by the one-time wireless-debugging setup: "count,millis". */
    fun formatSaved(count: Int, readAtMillis: Long): String = "$count,$readAtMillis"

    /** Count from [formatSaved] text, or -1 when missing or damaged. */
    fun parseSaved(text: String?): Int {
        val parts = text?.trim()?.split(',') ?: return -1
        if (parts.size != 2 || (parts[1].toLongOrNull() ?: 0L) <= 0L) return -1
        return plausible(parts[0].toIntOrNull()) ?: -1
    }
}
