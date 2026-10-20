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
import com.example.data.database.UsageDao
import com.example.data.database.UsageHistoryEntity
import com.example.data.datastore.SettingsManager
import com.example.data.model.AppUsageItem
import com.example.data.model.BatteryInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.*

class UsageRepository(
    val context: Context,
    private val usageDao: UsageDao,
    private val settingsManager: SettingsManager
) {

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
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val statusStr = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Şarj Oluyor"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Boşalıyor"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Şarj Olmuyor"
            BatteryManager.BATTERY_STATUS_FULL -> "Dolu"
            else -> "Boşalıyor"
        }

        val voltage = (batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
        val temperature = (batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0f

        val health = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthStr = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "İyi"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Aşırı Isınmış"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Ölü"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Aşırı Voltaj"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Arızalı"
            BatteryManager.BATTERY_HEALTH_COLD -> "Soğuk"
            else -> "İyi" // Default to good if unknown but percentage is fine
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

        // Separately, try to read the device's own hardware cycle-count property
        // (BATTERY_PROPERTY_CYCLE_COUNT, raw value 6, API 34+). Kept entirely apart from
        // our own estimate above — on several OEM ROMs this either isn't implemented or
        // reports a number that doesn't reflect reality, so it's shown as its own
        // distinct metric (or "Desteklenmiyor") rather than ever being blended into or
        // substituted for our estimate.
        val hardwareCycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val cycles = batteryManager.getIntProperty(6)
                if (cycles >= 0) cycles else -1
            } catch (e: Exception) {
                -1
            }
        } else {
            -1
        }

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
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usageStatsManager.queryEvents(cappedStartTime, endTime)
        val event = android.app.usage.UsageEvents.Event()

        var onMs = 0L
        var offMs = 0L
        var cursor = cappedStartTime
        var screenOnNow: Boolean? = null // unknown until the first event tells us

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val rawTs = event.timeStamp
            // Same fix as getAppForegroundIntervalsFromEvents below: discard events genuinely
            // outside the queried window instead of clamping them into it, since a stale/
            // out-of-bounds event (OEM UsageStatsManager quirk) would otherwise get
            // misread as happening right at the window boundary.
            if (rawTs < cappedStartTime || rawTs > endTime) continue
            val ts = rawTs.coerceIn(startTime, endTime)
            when (event.eventType) {
                15 -> { // UsageEvents.Event.SCREEN_INTERACTIVE
                    if (screenOnNow == null) {
                        // Screen was OFF from range-start until this ON event.
                        offMs += (ts - cursor).coerceAtLeast(0L)
                    } else if (screenOnNow == false) {
                        offMs += (ts - cursor).coerceAtLeast(0L)
                    }
                    cursor = ts
                    screenOnNow = true
                }
                16 -> { // UsageEvents.Event.SCREEN_NON_INTERACTIVE
                    if (screenOnNow == null) {
                        // Screen was ON from range-start until this OFF event.
                        onMs += (ts - cursor).coerceAtLeast(0L)
                    } else if (screenOnNow == true) {
                        onMs += (ts - cursor).coerceAtLeast(0L)
                    }
                    cursor = ts
                    screenOnNow = false
                }
            }
        }

        // Tail: whatever the last known state was, it continued until endTime.
        when (screenOnNow) {
            true -> onMs += (endTime - cursor).coerceAtLeast(0L)
            false -> offMs += (endTime - cursor).coerceAtLeast(0L)
            null -> {
                // No screen events at all in range (e.g. very short range) —
                // fall back to treating it as ON, since that's the far more common case.
                onMs += (endTime - cursor).coerceAtLeast(0L)
            }
        }

        return onMs to offMs
    }

    /**
     * Same charging-transition detection as BatteryStateWorker, but callable directly
     * from the app (ViewModel) so that while the app is open, transitions are caught
     * within seconds instead of waiting for the next 15-minute background work run.
     * The worker remains the safety net for when the app isn't open at all.
     */
    suspend fun checkAndUpdateChargeTransition() {
        val info = getBatteryInfo()
        val wasCharging = settingsManager.wasCharging.first()
        val isChargingNow = info.isCharging

        if (wasCharging && !isChargingNow) {
            settingsManager.saveUnpluggedState(System.currentTimeMillis(), info.percentage)
            settingsManager.onChargingSessionEnd(info.percentage)
        } else if (!wasCharging && isChargingNow) {
            settingsManager.saveLastChargeTime(System.currentTimeMillis())
            settingsManager.onChargingSessionStart(info.percentage)
        }
        settingsManager.setWasCharging(isChargingNow)
    }

    /** Per-app foreground time computed from raw usage events (MOVE_TO_FOREGROUND /
     *  MOVE_TO_BACKGROUND), not queryAndAggregateUsageStats — which is unreliable for
     *  narrow/arbitrary time windows and can report totals that don't even fit inside
     *  the requested window (this was the actual bug behind multiple apps each showing
     *  ~60-80 minutes within a 73-minute drag-selected range). Same accurate approach
     *  already used successfully for screen on/off time. */
    private fun getAppForegroundIntervalsFromEvents(startTime: Long, endTime: Long): Map<String, List<Pair<Long, Long>>> {
        if (!hasUsageStatsPermission() || endTime <= startTime) return emptyMap()
        val cappedStartTime = maxOf(startTime, endTime - 7L * 24 * 3600 * 1000L)
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usageStatsManager.queryEvents(cappedStartTime, endTime)
        val event = android.app.usage.UsageEvents.Event()

        val intervals = mutableMapOf<String, MutableList<Pair<Long, Long>>>()
        val openStart = mutableMapOf<String, Long>() // packageName -> when it moved to foreground
        fun addInterval(pkg: String, from: Long, to: Long) {
            if (to > from) intervals.getOrPut(pkg) { mutableListOf() }.add(from to to)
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
            // [cappedStartTime, endTime] already, so anything outside that range is bogus
            // and must be dropped, not relocated.
            if (rawTs < cappedStartTime || rawTs > endTime) continue
            val ts = rawTs.coerceIn(startTime, endTime)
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

    suspend fun logCurrentBatteryState() {
        val batteryInfo = getBatteryInfo()
        val log = BatteryLogEntity(
            timestamp = System.currentTimeMillis(),
            batteryLevel = batteryInfo.percentage,
            isCharging = batteryInfo.isCharging
        )
        usageDao.insertBatteryLog(log)
        // Clean up logs older than 7 days to keep db lightweight
        val oneWeekAgo = System.currentTimeMillis() - 7 * 24 * 3600 * 1000L
        usageDao.deleteOldBatteryLogs(oneWeekAgo)
    }

    suspend fun triggerUnplugEvent(batteryLevel: Int) {
        val now = System.currentTimeMillis()
        settingsManager.saveUnpluggedState(now, batteryLevel)
    }

    suspend fun triggerPlugEvent() {
        settingsManager.saveLastChargeTime(System.currentTimeMillis())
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
