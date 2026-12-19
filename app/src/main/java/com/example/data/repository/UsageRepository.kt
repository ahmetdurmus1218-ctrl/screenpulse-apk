package com.example.data.repository

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import com.example.data.database.BackgroundMediaLogEntity
import com.example.data.database.BatteryLogEntity
import com.example.data.database.DischargeSessionEntity
import com.example.data.database.UsageDao
import com.example.data.database.UsageHistoryEntity
import com.example.data.datastore.SettingsManager
import com.example.data.model.AppUsageItem
import com.example.data.model.BatteryInfo
import com.example.R
import com.example.i18n.L10n
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.*
import com.example.data.battery.BatteryCycles

/** A tiny sysfs file's text, or null when it's missing or the system denies it (the usual case). */
internal fun readSmallFile(path: String): String? = try {
    java.io.File(path).takeIf { it.canRead() }?.bufferedReader()?.use { r ->
        val buf = CharArray(32)
        val n = r.read(buf)
        if (n in 1..31) String(buf, 0, n) else null
    }
} catch (_: Exception) {
    null
}

/**
 * Samsung's counter from `dumpsys battery`, or -1. Runs only after the person granted DUMP once
 * (adb shell pm grant com.teknoweb.screenpulse android.permission.DUMP). Kept for 30 minutes so
 * widget refreshes don't start a process each time.
 */
private object DumpCycles {
    @Volatile var value = -1
    @Volatile var readAt = 0L
}

internal suspend fun dumpCycleCount(context: Context): Int {
    if (context.checkSelfPermission(android.Manifest.permission.DUMP) != android.content.pm.PackageManager.PERMISSION_GRANTED) return -1
    val now = System.currentTimeMillis()
    if (DumpCycles.readAt > 0 && now - DumpCycles.readAt < 30 * 60_000L) return DumpCycles.value
    val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var process: Process? = null
        try {
            process = ProcessBuilder("/system/bin/dumpsys", "battery").redirectErrorStream(true).start()
            val stream = process.inputStream
            // Read on its own thread so a stuck dumpsys can't hold the app: give up after 5 s.
            val task = java.util.concurrent.FutureTask {
                stream.bufferedReader().use { r ->
                    val buf = CharArray(64 * 1024)
                    var n = 0
                    while (n < buf.size) { val k = r.read(buf, n, buf.size - n); if (k < 0) break; n += k }
                    String(buf, 0, n)
                }
            }
            Thread(task, "screenpulse-dumpsys-battery").apply { isDaemon = true; start() }
            task.get(5, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Exception) {
            null
        } finally {
            process?.destroyForcibly()
        }
    }
    DumpCycles.value = BatteryCycles.fromDump(text)
    DumpCycles.readAt = now
    return DumpCycles.value
}

/** File where the wireless-debugging setup (its own process) saves the Samsung reading. */
const val SAVED_CYCLES_FILE = "samsung_cycles.txt"

internal fun savedCycleCount(context: Context): Int =
    BatteryCycles.parseSaved(readSmallFile(java.io.File(context.filesDir, SAVED_CYCLES_FILE).path))


class UsageRepository(
    val context: Context,
    private val usageDao: UsageDao,
    private val settingsManager: SettingsManager
) {

    private val chargeLock = Mutex()

    private companion object {
        /** How far before a window to read usage events to learn the screen/app state the
         *  window starts in. */
        const val STATE_LOOKBACK_MS = 12L * 3600 * 1000
        /** Shorter unplugged stretches (a quick unplug/replug) aren't a real "charge". */
        const val MIN_SESSION_MS = 5L * 60 * 1000
        /** A rise this big between two "not charging" samples means a charge happened in
         *  between that was never sampled (normal readings wobble by ~1%). */
        const val MISSED_CHARGE_MIN_RISE = 3
        /** Bump to rebuild discharge_sessions from battery_logs once after an update. */
        const val BACKFILL_VERSION = 2
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun getBatteryInfo(): BatteryInfo {
        val batteryStatusIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percentage = if (level >= 0 && scale > 0) (level * 100f / scale.toFloat()).toInt() else 100

        val status = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        // Plugged in counts as "on the charger" even when the phone has paused charging
        // (battery-protection modes stop at 80/90% and report NOT_CHARGING) — otherwise
        // that pause looked like an unplug and split one charge into several periods.
        val plugged = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL || plugged != 0

        val statusStr = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> L10n.s(context, R.string.status_charging)
            BatteryManager.BATTERY_STATUS_DISCHARGING -> L10n.s(context, R.string.status_discharging)
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> L10n.s(context, R.string.status_not_charging)
            BatteryManager.BATTERY_STATUS_FULL -> L10n.s(context, R.string.status_full)
            else -> L10n.s(context, R.string.status_discharging)
        }

        val voltage = (batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
        val temperature = (batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0f

        val health = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthStr = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> L10n.s(context, R.string.health_good)
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> L10n.s(context, R.string.health_overheat)
            BatteryManager.BATTERY_HEALTH_DEAD -> L10n.s(context, R.string.health_dead)
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> L10n.s(context, R.string.health_over_voltage)
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> L10n.s(context, R.string.health_failure)
            BatteryManager.BATTERY_HEALTH_COLD -> L10n.s(context, R.string.health_cold)
            else -> L10n.s(context, R.string.health_good) // Default to good if unknown but percentage is fine
        }

        // Our own health-based estimate, computed purely from real charging sessions this
        // app has observed (same method apps like AccuBattery use): every time a charge
        // session ends with a higher battery % than it started, we add the gained
        // percentage to a running total; every 100 accumulated points = one full
        // equivalent cycle. This starts counting from whenever the app was installed,
        // so it will read low at first no matter what, but it's fully transparent and
        // predictable — unlike the OEM hardware value below.
        val cumulative = settingsManager.cumulativeChargePercent.first()
        val finalCycleCount = if (cumulative > 0f) (cumulative / 100f).toInt() else 0
        val cycleCountIsEstimate = true
        val cycleProgressPct = (cumulative % 100f).toInt()

        // The phone's own counter, kept apart from the estimate above:
        // 1. Android 14+ battery broadcast (EXTRA_CYCLE_COUNT), or the driver's cycle_count file;
        // 2. Samsung's dumpsys battery, once the person gave ScreenPulse DUMP on the phone
        //    (Wireless debugging setup in the test build); 3. the reading saved by that setup.
        // (Build 2.1 read getIntProperty(6) here: that is the charging status, not cycles.)
        val system = BatteryCycles.systemReading(
            sdk = Build.VERSION.SDK_INT,
            extra = { key -> batteryStatusIntent?.getIntExtra(key, -1) ?: -1 },
            readFile = ::readSmallFile
        )
        val hardwareReading = when {
            system.count >= 0 -> system
            else -> dumpCycleCount(context).takeIf { it >= 0 }?.let { BatteryCycles.Reading(it, BatteryCycles.Source.DUMP) }
                ?: savedCycleCount(context).takeIf { it >= 0 }?.let { BatteryCycles.Reading(it, BatteryCycles.Source.SAVED) }
                ?: system
        }
        val hardwareCycleCount = hardwareReading.count

        // Raw "how many times plugged in" count — a different, simpler metric again,
        // not folded into either of the two above.
        val plugInCount = settingsManager.plugInCount.first()

        val lastUnpluggedBatteryLevel = settingsManager.lastUnpluggedBattery.first()
        val batteryUsedSinceCharge = if (lastUnpluggedBatteryLevel > percentage) {
            lastUnpluggedBatteryLevel - percentage
        } else {
            0
        }

        val lastChargeTime = settingsManager.lastChargeTime.first()
        val lastUnpluggedTime = settingsManager.lastUnpluggedTime.first()

        return BatteryInfo(
            percentage = percentage,
            isCharging = isCharging,
            chargingStatus = statusStr,
            voltage = voltage,
            temperature = temperature,
            health = healthStr,
            cycleCount = finalCycleCount,
            cycleCountIsEstimate = cycleCountIsEstimate,
            cycleProgressPct = cycleProgressPct,
            hardwareCycleCount = hardwareCycleCount,
            hardwareCycleSource = hardwareReading.source.name,
            plugInCount = plugInCount,
            batteryUsedSinceCharge = batteryUsedSinceCharge,
            lastChargeTimeMs = lastChargeTime,
            lastUnpluggedTimeMs = lastUnpluggedTime
        )
    }

    /**
     * Lightweight real screen-on-time sum for an arbitrary time window, using the same
     * Android UsageStatsManager data as everything else (no icon/label loading overhead).
     * Used to build genuinely accurate hourly buckets instead of splitting a daily total
     * by a fixed made-up ratio.
     */
    /**
     * Real unlock count since a given time, read from Android's own historical usage
     * events log (UsageEvents.Event type 18 = KEYGUARD_HIDDEN, i.e. the lock screen was
     * dismissed). This is system-maintained data — no broadcast receiver or service needed,
     * and no extra permission beyond the usage-access permission we already require.
     * Returns 0 on API < 28 or if usage access isn't granted (the event type doesn't exist
     * on older Android versions, so it will naturally just never match).
     */
    fun getUnlockCount(startTime: Long, endTime: Long): Int {
        if (!hasUsageStatsPermission()) return 0
        if (endTime <= startTime) return 0
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usageStatsManager.queryEvents(startTime, endTime)
        var count = 0
        val event = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == 18) { // UsageEvents.Event.KEYGUARD_HIDDEN
                count++
            }
        }
        return count
    }

    fun getScreenOnTimeForRange(startTime: Long, endTime: Long): Long {
        if (!hasUsageStatsPermission()) return 0L
        if (endTime <= startTime) return 0L
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = usageStatsManager.queryAndAggregateUsageStats(startTime, endTime)
        return stats.values.sumOf { it.totalTimeInForeground }
    }

    /**
     * Real screen ON/OFF durations for a time range, derived from Android's own
     * SCREEN_INTERACTIVE / SCREEN_NON_INTERACTIVE usage events (system-maintained,
     * works even if the app wasn't running). This replaces summing per-app
     * foreground time, which can overcount (apps' reported foreground windows can
     * overlap in Android's usage stats) — that overcounting is exactly why
     * "Ekran Kapalı Süresi" could get stuck near 0 even after a screen-off day:
     * the inflated "on" sum was hitting the elapsed-time cap every time.
     */
    fun getScreenOnOffFromEvents(startTime: Long, endTime: Long): Pair<Long, Long> {
        if (!hasUsageStatsPermission() || endTime <= startTime) {
            return 0L to 0L
        }
        // Defensive cap: never query more than 7 days of history, no matter what a caller
        // passes in. Protects against any uninitialized/epoch (0L / 1970) timestamp slipping
        // through and forcing UsageStatsManager to enumerate the device's entire event
        // history, which can hang for a very long time on an older, heavily-used phone.
        val cappedStartTime = maxOf(startTime, endTime - 7L * 24 * 3600 * 1000L)
        // BUG FIX: the screen's state at the start of the window used to be unknown, and a
        // window with no screen events at all (e.g. 00:00–04:00 while asleep) was counted
        // as entirely ON — which is how a night with the phone untouched could show hours
        // of screen time. Reading a while before the window tells us the real state the
        // window started in (the last on/off event before it).
        val lookbackStart = cappedStartTime - STATE_LOOKBACK_MS
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usageStatsManager.queryEvents(lookbackStart, endTime)
        val event = android.app.usage.UsageEvents.Event()

        var onMs = 0L
        var offMs = 0L
        var cursor = cappedStartTime
        var screenOnNow: Boolean? = null // unknown until an event tells us

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val rawTs = event.timeStamp
            // Same fix as getAppForegroundIntervalsFromEvents below: discard events genuinely
            // outside the queried window instead of clamping them into it, since a stale/
            // out-of-bounds event (OEM UsageStatsManager quirk) would otherwise get
            // misread as happening right at the window boundary.
            if (rawTs < lookbackStart || rawTs > endTime) continue
            val turnedOn = when (event.eventType) {
                15 -> true  // UsageEvents.Event.SCREEN_INTERACTIVE
                16 -> false // UsageEvents.Event.SCREEN_NON_INTERACTIVE
                else -> continue
            }
            if (rawTs < cappedStartTime) {
                // Before the window: only establishes the state the window starts in.
                screenOnNow = turnedOn
                continue
            }
            val span = (rawTs - cursor).coerceAtLeast(0L)
            // With no earlier event, the first one tells us the opposite state came before it.
            val wasOn = screenOnNow ?: !turnedOn
            if (wasOn) onMs += span else offMs += span
            cursor = rawTs
            screenOnNow = turnedOn
        }

        // Tail: whatever the last known state was, it continued until endTime.
        val tailOn = screenOnNow ?: run {
            // No screen events at all for many hours: if the window reaches "now", the
            // current state is the answer; for a past window, a screen that never once
            // turned on or off for that long was off.
            if (endTime >= System.currentTimeMillis() - 60_000L) {
                (context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive
            } else {
                false
            }
        }
        if (tailOn) onMs += (endTime - cursor).coerceAtLeast(0L) else offMs += (endTime - cursor).coerceAtLeast(0L)

        return onMs to offMs
    }

    /**
     * Same charging-transition detection as BatteryStateWorker, but callable directly
     * from the app (ViewModel) so that while the app is open, transitions are caught
     * within seconds instead of waiting for the next 15-minute background work run.
     * The worker remains the safety net for when the app isn't open at all.
     */
    suspend fun checkAndUpdateChargeTransition(): Unit = chargeLock.withLock {
        // Locked: the worker, the services, the widget and the app can all call this at
        // the same moment, and two of them seeing the same unplug would open two periods.
        val info = getBatteryInfo()
        val now = System.currentTimeMillis()
        val wasCharging = settingsManager.wasCharging.first()
        val isChargingNow = info.isCharging

        ensureDischargeSessionsInitialized(info)

        // A charge we never saw: still "not charging" on both sides, but the battery is
        // clearly higher than the last sample (it can't rise by itself). Happens when Vivo
        // kills the app overnight and it's only back after the phone was unplugged again.
        val latestLog = usageDao.getLatestBatteryLog()
        val missedCharge = !wasCharging && !isChargingNow && latestLog != null &&
            !latestLog.isCharging && info.percentage >= latestLog.batteryLevel + MISSED_CHARGE_MIN_RISE
        if (missedCharge && latestLog != null) {
            settingsManager.saveLastChargeTime(latestLog.timestamp)
            settingsManager.onChargingSessionStart(latestLog.batteryLevel)
            settingsManager.onChargingSessionEnd(info.percentage)
            settingsManager.saveUnpluggedState(now, info.percentage)
            usageDao.getOpenDischargeSession()?.let { open ->
                val end = maxOf(latestLog.timestamp, open.startTime)
                val (on, off) = getScreenOnOffFromEvents(open.startTime, end)
                usageDao.closeDischargeSession(open.id, end, latestLog.batteryLevel, on, off)
            }
            usageDao.insertDischargeSession(
                DischargeSessionEntity(
                    startTime = now, startLevel = info.percentage,
                    endTime = null, endLevel = null, screenOnMs = 0L, screenOffMs = 0L
                )
            )
            logCurrentBatteryState(force = true)
        }

        if (wasCharging && !isChargingNow) {
            settingsManager.saveUnpluggedState(now, info.percentage)
            settingsManager.onChargingSessionEnd(info.percentage)
            val id = usageDao.insertDischargeSession(
                DischargeSessionEntity(
                    startTime = now, startLevel = info.percentage,
                    endTime = null, endLevel = null, screenOnMs = 0L, screenOffMs = 0L
                )
            )
            // An older period still open here means its plug-in was never seen (e.g. it
            // charged while switched off) — its real end is unknown, so it's dropped.
            usageDao.deleteOtherOpenDischargeSessions(id)
        } else if (!wasCharging && isChargingNow) {
            settingsManager.saveLastChargeTime(now)
            settingsManager.onChargingSessionStart(info.percentage)
            usageDao.getOpenDischargeSession()?.let { open ->
                val (on, off) = getScreenOnOffFromEvents(open.startTime, now)
                usageDao.closeDischargeSession(open.id, now, info.percentage, on, off)
            }
        }
        settingsManager.setWasCharging(isChargingNow)
        // A sample exactly at the plug/unplug moment, so the battery curve shows the real
        // peak/low instead of whatever the next periodic sample happens to catch.
        if (wasCharging != isChargingNow) logCurrentBatteryState(force = true)
    }

    /**
     * Fills discharge_sessions from data that already exists, so "Şarj Geçmişi" isn't
     * empty right after an update: every unplug → plug-in stretch in the last 7 days of
     * battery_logs, plus the current one if unplugged now. Re-run (once) whenever
     * BACKFILL_VERSION goes up; periods recorded live are rebuilt from the same logs.
     *
     * v2 BUG FIX: v1 only ended a period at a sample taken *while charging*. On Vivo the
     * background sampler is often killed, so a whole charge could happen between two
     * samples without one being taken on the charger — several days merged into one
     * period, which was then dropped entirely if the phone happened to be charging when
     * the fill ran. Now a battery rise between two samples also counts as a charge, and
     * an unfinished last period is ended at its last sample.
     */
    private suspend fun ensureDischargeSessionsInitialized(info: BatteryInfo) {
        if (settingsManager.dischargeBackfillVersion.first() >= BACKFILL_VERSION) return
        val windowStart = System.currentTimeMillis() - 7L * 24 * 3600 * 1000L
        usageDao.deleteClosedDischargeSessionsSince(windowStart)
        val logs = usageDao.getBatteryLogsOnce(windowStart)

        suspend fun insertClosed(start: BatteryLogEntity, end: BatteryLogEntity) {
            if (end.timestamp - start.timestamp < MIN_SESSION_MS) return
            val (on, off) = getScreenOnOffFromEvents(start.timestamp, end.timestamp)
            usageDao.insertDischargeSession(
                DischargeSessionEntity(
                    startTime = start.timestamp, startLevel = start.batteryLevel,
                    endTime = end.timestamp, endLevel = end.batteryLevel,
                    screenOnMs = on, screenOffMs = off
                )
            )
        }

        var segmentStart: BatteryLogEntity? = null
        var previous: BatteryLogEntity? = null
        for (log in logs) {
            val prev = previous
            if (!log.isCharging) {
                val start = segmentStart
                if (start != null && prev != null && !prev.isCharging &&
                    log.batteryLevel >= prev.batteryLevel + MISSED_CHARGE_MIN_RISE
                ) {
                    // Charged between these two samples without one being taken on the charger.
                    insertClosed(start, prev)
                    segmentStart = log
                } else if (start == null && prev != null) {
                    // Unplug seen: previous sample was charging, or the level jumped up.
                    if (prev.isCharging || log.batteryLevel >= prev.batteryLevel + MISSED_CHARGE_MIN_RISE) {
                        segmentStart = log
                    }
                }
            } else {
                val start = segmentStart
                if (start != null && prev != null && !prev.isCharging) insertClosed(start, prev)
                segmentStart = null
            }
            previous = log
        }

        val open = usageDao.getOpenDischargeSession()
        val start = segmentStart
        val last = previous
        if (start != null && last != null) {
            if (info.isCharging) {
                // Plugged in since the last sample: the period ended around then.
                insertClosed(start, last)
            } else if (open == null) {
                usageDao.insertDischargeSession(
                    DischargeSessionEntity(
                        startTime = start.timestamp, startLevel = start.batteryLevel,
                        endTime = null, endLevel = null, screenOnMs = 0L, screenOffMs = 0L
                    )
                )
            }
        } else if (!info.isCharging && open == null) {
            val lastUnplugged = settingsManager.lastUnpluggedTime.first()
            usageDao.insertDischargeSession(
                DischargeSessionEntity(
                    startTime = if (lastUnplugged > 0L) lastUnplugged else System.currentTimeMillis(),
                    startLevel = if (lastUnplugged > 0L) settingsManager.lastUnpluggedBattery.first() else info.percentage,
                    endTime = null, endLevel = null, screenOnMs = 0L, screenOffMs = 0L
                )
            )
        }
        settingsManager.setDischargeBackfillVersion(BACKFILL_VERSION)
    }

    fun getDischargeSessions(limit: Int = 60): Flow<List<DischargeSessionEntity>> =
        usageDao.getDischargeSessions(limit)

    /** Per-app foreground time computed from raw usage events (MOVE_TO_FOREGROUND /
     *  MOVE_TO_BACKGROUND), not queryAndAggregateUsageStats — which is unreliable for
     *  narrow/arbitrary time windows and can report totals that don't even fit inside
     *  the requested window (this was the actual bug behind multiple apps each showing
     *  ~60-80 minutes within a 73-minute drag-selected range). Same accurate approach
     *  already used successfully for screen on/off time. */
    private fun getAppForegroundIntervalsFromEvents(startTime: Long, endTime: Long): Map<String, List<Pair<Long, Long>>> {
        if (!hasUsageStatsPermission() || endTime <= startTime) return emptyMap()
        val cappedStartTime = maxOf(startTime, endTime - 7L * 24 * 3600 * 1000L)
        // BUG FIX: an app that was already open when the window started (e.g. YouTube
        // opened at 21:30, window 22:00–23:00) has its "moved to foreground" event before
        // the window, so it used to be missed entirely — 0 minutes for an hour of watching.
        // Reading a while before the window and then clipping every interval to the window
        // counts exactly the part that falls inside it.
        val lookbackStart = cappedStartTime - STATE_LOOKBACK_MS
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usageStatsManager.queryEvents(lookbackStart, endTime)
        val event = android.app.usage.UsageEvents.Event()

        val intervals = mutableMapOf<String, MutableList<Pair<Long, Long>>>()
        val openStart = mutableMapOf<String, Long>() // packageName -> when it moved to foreground
        fun addInterval(pkg: String, from: Long, to: Long) {
            val clippedFrom = maxOf(from, cappedStartTime)
            val clippedTo = minOf(to, endTime)
            if (clippedTo > clippedFrom) intervals.getOrPut(pkg) { mutableListOf() }.add(clippedFrom to clippedTo)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val rawTs = event.timeStamp
            // BUG FIX: previously did `rawTs.coerceIn(startTime, endTime)`, which took ANY
            // event Android handed back — even one genuinely outside the requested window —
            // and forcibly relocated it to the window boundary instead of discarding it.
            // On this OEM (Vivo/Funtouch), queryEvents() can return a stale, long-orphaned
            // MOVE_TO_FOREGROUND event from days earlier (e.g. an app since uninstalled)
            // even for a narrow, unrelated query window. Clamping made that old event look
            // like it started exactly at the window's start, then — since no matching close/
            // screen-off ever follows within the window — it got stretched across nearly the
            // entire selection. A real, in-bounds event's timestamp is always inside
            // [lookbackStart, endTime] already, so anything outside that range is bogus
            // and must be dropped, not relocated.
            if (rawTs < lookbackStart || rawTs > endTime) continue
            val ts = rawTs
            when (event.eventType) {
                16 -> { // SCREEN_NON_INTERACTIVE (screen off). Nothing can genuinely be in
                    // the foreground with the screen off, so this closes out ANY app still
                    // marked "open" at this point — not a guessed cap, but the same real
                    // screen-off signal getScreenOnOffFromEvents already relies on. This is
                    // what fixes an app (e.g. Chrome opened via a Custom Tab from another
                    // app) whose MOVE_TO_BACKGROUND event never arrives: instead of counting
                    // it as foreground all the way to endTime, it's correctly cut off at the
                    // next real screen-off, which is almost always very soon after.
                    if (openStart.isNotEmpty()) {
                        openStart.forEach { (pkg, start) -> addInterval(pkg, start, ts) }
                        openStart.clear()
                    }
                }
                else -> {
                    val pkg = event.packageName
                    if (pkg != null) {
                        when (event.eventType) {
                            1 -> { // MOVE_TO_FOREGROUND
                                openStart[pkg] = ts
                            }
                            2 -> { // MOVE_TO_BACKGROUND
                                val start = openStart.remove(pkg)
                                if (start != null) addInterval(pkg, start, ts)
                            }
                        }
                    }
                }
            }
        }
        // Anything still "open" at the very end (foreground, no matching background AND
        // no screen-off event before endTime) really was in the foreground continuously
        // until now — e.g. someone reading for hours with the screen staying on.
        openStart.forEach { (pkg, start) -> addInterval(pkg, start, endTime) }
        return intervals
    }

    /** Total length of [from, to) not covered by any of the (possibly overlapping) intervals. */
    private fun uncoveredMs(from: Long, to: Long, covered: List<Pair<Long, Long>>): Long {
        var remaining = 0L
        var cursor = from
        for ((s, e) in covered.sortedBy { it.first }) {
            if (e <= cursor) continue
            if (s >= to) break
            if (s > cursor) remaining += s - cursor
            cursor = maxOf(cursor, e)
            if (cursor >= to) break
        }
        if (to > cursor) remaining += to - cursor
        return remaining
    }

    suspend fun getAppUsageList(startTime: Long, endTime: Long = System.currentTimeMillis()): List<AppUsageItem> {
        if (!hasUsageStatsPermission()) return emptyList()

        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val foregroundIntervals = getAppForegroundIntervalsFromEvents(startTime, endTime)
        val eventBasedForegroundMs = foregroundIntervals.mapValues { (_, list) -> list.sumOf { it.second - it.first } }
        val windowMs = (endTime - startTime).coerceAtLeast(0L)

        // Today's Usage
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = calendar.timeInMillis
        val todayStats = usageStatsManager.queryAndAggregateUsageStats(startOfToday, endTime)

        // Last 7 days usage for daily average
        val sevenDaysAgo = System.currentTimeMillis() - 7 * 24 * 3600 * 1000L
        val weeklyStats = usageStatsManager.queryAndAggregateUsageStats(sevenDaysAgo, endTime)

        val pm = context.packageManager
        val list = mutableListOf<AppUsageItem>()
        var totalForegroundSinceChargeMs = 0L

        // Only keep packages still actually installed — see the NameNotFoundException
        // handling below for why an uninstalled package can still show up here with
        // bogus time on this OEM. Filtering here too (not just when building `list`)
        // keeps a since-removed ghost entry's inflated time out of the percentage
        // denominator, so it doesn't dilute every real app's percentageOfTotal.
        val filteredStats = eventBasedForegroundMs.filter { (pkg, ms) ->
            ms > 0 && try {
                pm.getApplicationInfo(pkg, 0)
                true
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                false
            }
        }
        for (ms in filteredStats.values) {
            totalForegroundSinceChargeMs += ms
        }

        // Real background playback time (e.g. YouTube/Spotify with the screen off),
        // detected via MediaSession — requires Notification Access; empty map if not granted.
        // BUG FIX: this used to be the raw session total, so a video watched on-screen
        // counted twice (once as foreground, once again as "background" playback) and the
        // two could add up to more than the selected window. Only the part of each session
        // where the same app was NOT already in the foreground is background playback.
        val mediaTotals: Map<String, Long> = try {
            val totals = mutableMapOf<String, Long>()
            for (log in usageDao.getBackgroundMediaLogsInRange(startTime, endTime)) {
                val from = maxOf(log.startTime, startTime)
                val to = minOf(log.endTime ?: endTime, endTime)
                if (to <= from) continue
                val ms = uncoveredMs(from, to, foregroundIntervals[log.packageName] ?: emptyList())
                if (ms > 0) totals[log.packageName] = (totals[log.packageName] ?: 0L) + ms
            }
            // Sessions of the same app can't overlap in reality, but even if stale rows ever
            // do, an app can't have played for longer than the window itself.
            totals.mapValues { (pkg, ms) ->
                ms.coerceAtMost((windowMs - (eventBasedForegroundMs[pkg] ?: 0L)).coerceAtLeast(0L))
            }
        } catch (e: Exception) {
            emptyMap()
        }

        for ((packageName, screenTimeMs) in filteredStats) {
            val todayUsageMs = todayStats[packageName]?.totalTimeInForeground ?: 0L
            val weeklyUsageMs = weeklyStats[packageName]?.totalTimeInForeground ?: 0L
            val dailyAverageMs = weeklyUsageMs / 7

            var appLabel = packageName
            var icon: Drawable? = null
            try {
                val appInfo = pm.getApplicationInfo(packageName, 0)
                appLabel = pm.getApplicationLabel(appInfo).toString()
                icon = pm.getApplicationIcon(appInfo)
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                // BUG FIX: the package is no longer installed on the device — it showed up
                // here only because of an OEM UsageStatsManager quirk (Vivo/Funtouch)
                // replaying a stale/ghost event for an already-uninstalled app, sometimes
                // even with a timestamp inside the current query window, so the earlier
                // out-of-bounds-event filter alone doesn't catch every case. An uninstalled
                // app cannot possibly have generated real usage, no matter what the event
                // log says, so skip it outright instead of listing it with a blank icon.
                continue
            } catch (e: Exception) {
                // Some other lookup failure (shouldn't normally happen) — keep the entry,
                // just fall back to the raw package name as the label.
            }

            // Filter out system launchers and other packages that don't represent apps with launcher icons if needed.
            // But standard behavior is to show any app that recorded screen time.
            val pctOfTotal = if (totalForegroundSinceChargeMs > 0) {
                (screenTimeMs.toDouble() / totalForegroundSinceChargeMs) * 100
            } else {
                0.0
            }

            list.add(
                AppUsageItem(
                    packageName = packageName,
                    appName = appLabel,
                    screenTimeSinceChargeMs = screenTimeMs,
                    todayUsageMs = todayUsageMs,
                    dailyAverageMs = dailyAverageMs,
                    foregroundTimeMs = screenTimeMs,
                    backgroundTimeMs = mediaTotals[packageName] ?: 0L,
                    estimatedBatteryUsagePct = pctOfTotal, // Estimated based on proportion of screen activity
                    percentageOfTotal = pctOfTotal,
                    icon = icon
                )
            )
        }

        // Apps that only ever played media in the background (screen off the whole time,
        // so zero foreground time) would otherwise never appear in this list at all.
        val alreadyListedPackages = list.map { it.packageName }.toSet()
        for ((packageName, mediaMs) in mediaTotals) {
            if (packageName in alreadyListedPackages || mediaMs <= 0L) continue
            var appLabel = packageName
            var icon: Drawable? = null
            try {
                val appInfo = pm.getApplicationInfo(packageName, 0)
                appLabel = pm.getApplicationLabel(appInfo).toString()
                icon = pm.getApplicationIcon(appInfo)
            } catch (e: Exception) {
            }
            list.add(
                AppUsageItem(
                    packageName = packageName,
                    appName = appLabel,
                    screenTimeSinceChargeMs = 0L,
                    todayUsageMs = 0L,
                    dailyAverageMs = 0L,
                    foregroundTimeMs = 0L,
                    backgroundTimeMs = mediaMs,
                    estimatedBatteryUsagePct = 0.0,
                    percentageOfTotal = 0.0,
                    icon = icon
                )
            )
        }

        // Sort by total real usage (foreground + background) so apps that mostly ran in
        // the background — like a music app — still rank sensibly, not just by screen time.
        return list.sortedByDescending { it.foregroundTimeMs + it.backgroundTimeMs }
    }

    // Database Actions
    fun getAllUsageHistory(): Flow<List<UsageHistoryEntity>> = usageDao.getAllUsageHistory()

    suspend fun saveUsageHistory(history: UsageHistoryEntity) = usageDao.insertUsageHistory(history)

    fun getBatteryLogs(since: Long): Flow<List<BatteryLogEntity>> = usageDao.getBatteryLogs(since)

    /** force = write even if nothing changed (used at plug/unplug moments). Otherwise at
     *  most one unchanged sample per minute: the app refreshes every 30s while open and
     *  used to write a row each time, ~120 identical rows an hour. */
    suspend fun logCurrentBatteryState(force: Boolean = false) {
        val batteryInfo = getBatteryInfo()
        val now = System.currentTimeMillis()
        if (!force) {
            val latest = usageDao.getLatestBatteryLog()
            if (latest != null && now - latest.timestamp < 60_000L &&
                latest.batteryLevel == batteryInfo.percentage && latest.isCharging == batteryInfo.isCharging
            ) return
        }
        val log = BatteryLogEntity(
            timestamp = now,
            batteryLevel = batteryInfo.percentage,
            isCharging = batteryInfo.isCharging
        )
        usageDao.insertBatteryLog(log)
        // Clean up logs older than 7 days to keep db lightweight
        val oneWeekAgo = System.currentTimeMillis() - 7 * 24 * 3600 * 1000L
        usageDao.deleteOldBatteryLogs(oneWeekAgo)
    }

    // --- Background media playback tracking (requires Notification Access) ---

    suspend fun openBackgroundMediaSession(packageName: String, startTime: Long): Long {
        return usageDao.insertBackgroundMediaLog(
            BackgroundMediaLogEntity(packageName = packageName, startTime = startTime, endTime = null)
        )
    }

    suspend fun closeBackgroundMediaSession(id: Long, endTime: Long) {
        usageDao.closeBackgroundMediaLog(id, endTime)
    }

    suspend fun closeDanglingBackgroundMediaSessions(closeAt: Long, exceptIds: List<Long> = emptyList()) {
        usageDao.closeDanglingBackgroundMediaLogs(closeAt, exceptIds)
    }

    suspend fun deleteOldBackgroundMediaLogs() {
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 3600 * 1000L
        usageDao.deleteOldBackgroundMediaLogs(thirtyDaysAgo)
    }

    suspend fun getBackgroundMediaTotals(start: Long, end: Long) = usageDao.getBackgroundMediaTotals(start, end)

    fun hasNotificationAccess(context: Context): Boolean {
        val enabledListeners = android.provider.Settings.Secure.getString(
            context.contentResolver, "enabled_notification_listeners"
        ) ?: return false
        return enabledListeners.contains(context.packageName)
    }
}
