package com.example.ui.viewmodel

import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.BatteryLogEntity
import com.example.data.database.UsageHistoryEntity
import com.example.data.datastore.SettingsManager
import com.example.data.model.AppUsageItem
import com.example.data.model.BatteryInfo
import com.example.data.repository.UsageRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

sealed interface MainUiState {
    object Loading : MainUiState
    data class Success(
        val batteryInfo: BatteryInfo,
        val screenOnTimeMs: Long,
        val screenOffTimeMs: Long,
        val timeSinceLastChargeMs: Long,
        val appUsageList: List<AppUsageItem>,
        val usageHistory: List<UsageHistoryEntity>,
        val batteryLogs: List<BatteryLogEntity>,
        val weekBatteryLogs: List<BatteryLogEntity> = emptyList(), // the last 7 days (the battery detail's "7 gün")
        val hourlyBuckets: List<Long> = List(6) { 0L }, // real screen-on ms for each 4h block of today (00-04, 04-08, ... 20-24)
        val unlockCount: Int = 0,
        val chargePeriods: List<com.example.data.model.ChargePeriod> = emptyList(), // newest first
        val charges: List<com.example.data.battery.PowerSession> = emptyList(), // the power of the week's chargings, newest first
        val onBattery: com.example.data.battery.PowerSession? = null, // the power used since the last one
        val hasPermission: Boolean
    ) : MainUiState
}

class ScreenPulseViewModel(
    private val repository: UsageRepository,
    private val settingsManager: SettingsManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<MainUiState>(MainUiState.Loading)
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortBy = MutableStateFlow(SortOption.USAGE_TIME)
    val sortBy: StateFlow<SortOption> = _sortBy.asStateFlow()

    val isDarkTheme: StateFlow<Boolean> = settingsManager.isDarkTheme
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, true)

    val lockScreenNotificationMode: StateFlow<String> = settingsManager.lockScreenNotificationMode
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, "off")

    val notificationStyle: StateFlow<String> = settingsManager.notificationStyle
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, com.example.notification.NotificationHelper.Style.DEFAULT)

    /** Saves the notification's look and, if it's on, shows it in the new look right away. */
    fun setNotificationStyle(context: android.content.Context, style: String) {
        viewModelScope.launch {
            settingsManager.setNotificationStyle(style)
            val mode = lockScreenNotificationMode.value
            if (mode != "off") com.example.notification.LockScreenNotificationController.applyMode(context, mode)
        }
    }

    val powerLook: StateFlow<com.example.widget.PowerLook> = settingsManager.powerLook
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, com.example.widget.PowerLook.DEFAULT)

    /** Saves the look for the next Watt widget; the ones on the home screen keep theirs. */
    fun setPowerLook(context: android.content.Context, look: com.example.widget.PowerLook) {
        val app = context.applicationContext
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.example.widget.ScreenPulseWidgetProvider.keepLooks(app)
            settingsManager.setPowerLook(look)
        }
    }

    /** Persists the choice and immediately starts/stops the underlying service/worker. */
    fun setLockScreenNotificationMode(context: android.content.Context, mode: String) {
        viewModelScope.launch {
            settingsManager.setLockScreenNotificationMode(mode)
            com.example.notification.LockScreenNotificationController.applyMode(context, mode)
        }
    }

    /** Top apps used within an arbitrary time window — e.g. a range the person drag-selects
     *  on the battery drain chart, to see what was running while the battery dropped. */
    suspend fun getAppUsageForRange(startTime: Long, endTime: Long): List<com.example.data.model.AppUsageItem> {
        return withContext(kotlinx.coroutines.Dispatchers.IO) {
            // Under a minute rounds to "0dk" (e.g. a few seconds on the home screen while
            // switching apps) — noise in a "most used" list, so it's left out.
            repository.getAppUsageList(startTime, endTime)
                .filter { it.foregroundTimeMs + it.backgroundTimeMs >= 60_000L }
        }
    }

    fun hasNotificationAccess(context: android.content.Context): Boolean =
        repository.hasNotificationAccess(context)

    fun toggleDarkTheme(context: android.content.Context) {
        viewModelScope.launch {
            settingsManager.setDarkTheme(!isDarkTheme.value)
            com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(context)
        }
    }

    enum class SortOption {
        USAGE_TIME, APP_NAME, PERCENTAGE
    }

    // Last "since unplug" screen figures, so a cold start can show the home screen at once
    // (with values from moments ago) instead of waiting for the usage-event scan.
    private val quickCache by lazy {
        repository.context.getSharedPreferences("quick_state", android.content.Context.MODE_PRIVATE)
    }

    private suspend fun emitCachedQuickState() {
        if (_uiState.value !is MainUiState.Loading || !repository.hasUsageStatsPermission()) return
        val unplugged = settingsManager.lastUnpluggedTime.first()
        // Only valid for the same charge period it was measured in.
        if (unplugged <= 0L || quickCache.getLong("unplugged", -1L) != unplugged) return
        val since = (System.currentTimeMillis() - unplugged).coerceAtLeast(0L)
        val on = quickCache.getLong("screenOn", 0L).coerceIn(0L, since)
        _uiState.value = MainUiState.Success(
            batteryInfo = repository.getBatteryInfo(),
            screenOnTimeMs = on,
            screenOffTimeMs = since - on,
            timeSinceLastChargeMs = since,
            appUsageList = emptyList(),
            usageHistory = emptyList(),
            batteryLogs = emptyList(),
            hasPermission = true
        )
    }

    init {
        viewModelScope.launch {
            try {
                withContext(kotlinx.coroutines.Dispatchers.IO) { emitCachedQuickState() }
            } catch (_: Exception) {
            }
            val currentBattery = repository.getBatteryInfo().percentage
            settingsManager.initializeIfNeeded(currentBattery)
            refreshStats()
            startAutoRefresh()
        }
    }

    private fun startAutoRefresh() {
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000L) // refresh every 30s so on-screen timers actually progress
                refreshStats()
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortBy(option: SortOption) {
        _sortBy.value = option
    }

    fun checkPermissionAndRefresh() {
        refreshStats()
    }

    // A refresh scans days of usage events; with the 30s auto-refresh, onResume and power
    // events all calling this, overlapping runs used to pile up. Skip if one is running.
    private val refreshLock = kotlinx.coroutines.sync.Mutex()

    fun refreshStats() {
        viewModelScope.launch {
            if (!refreshLock.tryLock()) return@launch
            try {
                // PERF FIX: all of this (usage-event scans, loading every app's icon) used to
                // run on the main thread every 30 seconds, stuttering the UI while open.
                withContext(kotlinx.coroutines.Dispatchers.IO) { refreshStatsInternal() }
            } finally {
                refreshLock.unlock()
            }
        }
    }

    private suspend fun refreshStatsInternal() {
        run {
            val hasPermission = repository.hasUsageStatsPermission()
            if (!hasPermission) {
                val batteryInfo = repository.getBatteryInfo()
                _uiState.value = MainUiState.Success(
                    batteryInfo = batteryInfo,
                    screenOnTimeMs = 0L,
                    screenOffTimeMs = 0L,
                    timeSinceLastChargeMs = 0L,
                    appUsageList = emptyList(),
                    usageHistory = emptyList(),
                    batteryLogs = emptyList(),
                    hasPermission = false
                )
                return
            }

            try {
                // On the first start this can run (from onResume) before init has saved the
                // starting time; without it the times counted from 1970 ("499446h").
                settingsManager.initializeIfNeeded(repository.getBatteryInfo().percentage)

                // Populate history from past days if first run and empty
                populateHistoryIfEmpty()

                // Catch up on any charge/unplug transition immediately (don't wait for the
                // 15-minute background worker) — this is what makes "Pil Tüketimi" feel
                // live whenever the app is open.
                repository.checkAndUpdateChargeTransition()

                // Save current battery state to log
                repository.logCurrentBatteryState()

                val batteryInfo = repository.getBatteryInfo()
                val lastUnpluggedTime = settingsManager.lastUnpluggedTime.first()
                val now = System.currentTimeMillis()

                val timeSinceCharge = now - lastUnpluggedTime
                val cleanTimeSinceCharge = if (timeSinceCharge > 0) timeSinceCharge else 4 * 3600 * 1000L


                // Real screen on/off split, from Android's own screen-interactive events —
                // NOT a sum of per-app foreground time, which can overcount (apps' reported
                // foreground windows can overlap) and used to make "Ekran Kapalı Süresi"
                // look stuck near zero even after a screen-off day.
                val (realScreenOn, realScreenOff) = repository.getScreenOnOffFromEvents(lastUnpluggedTime, now)
                val cleanScreenOn = if (realScreenOn > cleanTimeSinceCharge) cleanTimeSinceCharge else realScreenOn
                val cleanScreenOff = (cleanTimeSinceCharge - cleanScreenOn).coerceAtLeast(0L)

                // Show the home screen right away with what's quick to get (battery, screen
                // on/off since unplug) — it used to wait on the spinner until everything below
                // (app list with icons, hourly buckets, charge history…) was done, ~1-2s,
                // which is also why the showcase phone appeared late. Lists keep their
                // previous values until the full refresh replaces them.
                quickCache.edit().putLong("unplugged", lastUnpluggedTime).putLong("screenOn", cleanScreenOn).apply()
                val previous = _uiState.value as? MainUiState.Success
                _uiState.value = previous?.copy(
                    batteryInfo = batteryInfo,
                    screenOnTimeMs = cleanScreenOn,
                    screenOffTimeMs = cleanScreenOff,
                    timeSinceLastChargeMs = cleanTimeSinceCharge,
                    hasPermission = true
                ) ?: MainUiState.Success(
                    batteryInfo = batteryInfo,
                    screenOnTimeMs = cleanScreenOn,
                    screenOffTimeMs = cleanScreenOff,
                    timeSinceLastChargeMs = cleanTimeSinceCharge,
                    appUsageList = emptyList(),
                    usageHistory = emptyList(),
                    batteryLogs = emptyList(),
                    hasPermission = true
                )

                // Get app usages since unplugged (for the per-app breakdown / Apps screen)
                val rawAppUsages = repository.getAppUsageList(lastUnpluggedTime, now)

                // Filter app usages based on search and sort
                val appUsages = rawAppUsages

                // Query DB logs
                val history = repository.getAllUsageHistory().first()
                // A week is all that's kept (deleteOldBatteryLogs); the last 24h are a part of it.
                val weekBatteryLogs = repository.getBatteryLogs(now - 7 * 24 * 3600 * 1000L).first()
                val batteryLogs = weekBatteryLogs.filter { it.timestamp >= now - 24 * 3600 * 1000L }

                // Calendar-day boundary (midnight), independent of charge cycles.
                val todayStart = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                // Save today's log to usage history database.
                // BUG FIX: this used to be built from cleanScreenOn/cleanScreenOff, which are
                // measured from lastUnpluggedTime (i.e. since the last charge), NOT since
                // midnight. That made the "Gün" bar chart collapse to a tiny value every time
                // the phone was plugged in and unplugged during the day, even though the day's
                // real screen time kept accumulating. The daily record must be keyed off the
                // calendar day, not the charge cycle, so it stays correct across any number of
                // charges within the same day.
                val (dayScreenOn, dayScreenOff) = repository.getScreenOnOffFromEvents(todayStart, now)
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val todayHistory = UsageHistoryEntity(
                    date = todayStr,
                    screenOnTimeMs = dayScreenOn,
                    screenOffTimeMs = dayScreenOff,
                    batteryUsedPct = batteryInfo.batteryUsedSinceCharge,
                    totalTimeSinceChargeMs = (now - todayStart).coerceAtLeast(0L)
                )
                repository.saveUsageHistory(todayHistory)

                // Real hourly buckets for today (00-04, 04-08, ... 20-24) — actual
                // per-window event-based queries (same accurate source as the main screen-on
                // figure). BUG FIX: this used to call getScreenOnTimeForRange(), which sums
                // per-app totalTimeInForeground via queryAndAggregateUsageStats — a method
                // that's unreliable for narrow sub-day windows and was returning nearly the
                // same (whole-day-ish) total for every single 4-hour block.
                val hourlyBuckets = (0 until 6).map { blockIndex ->
                    val blockStart = todayStart + blockIndex * 4 * 3600 * 1000L
                    val blockEnd = (blockStart + 4 * 3600 * 1000L).coerceAtMost(now)
                    repository.getScreenOnOffFromEvents(blockStart, blockEnd).first
                }

                val unlockCount = repository.getUnlockCount(lastUnpluggedTime, now)

                // "Şarj Geçmişi": stored periods, with the ongoing one measured live.
                val chargePeriods = repository.getDischargeSessions().first().mapNotNull { session ->
                    val ongoing = session.endTime == null
                    val end = session.endTime ?: now
                    if (end - session.startTime < 5 * 60 * 1000L) return@mapNotNull null
                    val (on, off) = if (ongoing) {
                        repository.getScreenOnOffFromEvents(session.startTime, now)
                    } else {
                        session.screenOnMs to session.screenOffMs
                    }
                    com.example.data.model.ChargePeriod(
                        startTime = session.startTime,
                        endTime = end,
                        isOngoing = ongoing,
                        startLevel = session.startLevel,
                        endLevel = session.endLevel ?: batteryInfo.percentage,
                        screenOnMs = on,
                        screenOffMs = off
                    )
                }

                val power = repository.getPowerSamples()

                _uiState.value = MainUiState.Success(
                    batteryInfo = batteryInfo,
                    screenOnTimeMs = cleanScreenOn,
                    screenOffTimeMs = cleanScreenOff,
                    timeSinceLastChargeMs = cleanTimeSinceCharge,
                    appUsageList = appUsages,
                    usageHistory = history.sortedBy { it.date },
                    batteryLogs = batteryLogs,
                    weekBatteryLogs = weekBatteryLogs,
                    hourlyBuckets = hourlyBuckets,
                    unlockCount = unlockCount,
                    chargePeriods = chargePeriods,
                    charges = com.example.data.battery.PowerSession.charges(power, batteryInfo.isCharging),
                    onBattery = com.example.data.battery.PowerSession.onBattery(power, batteryInfo.isCharging),
                    hasPermission = true
                )
                // Keep home-screen widgets in sync with the app itself, independent of
                // whether the optional lock-screen notification ("Sürekli Açık") is running —
                // widgets shouldn't only feel live when that separate feature happens to be on.
                com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(repository.context)
            } catch (e: Exception) {
                // Keep showing loading or previous if error
            }
        }
    }

    private suspend fun populateHistoryIfEmpty() {
        val currentHistory = repository.getAllUsageHistory().first()
        if (currentHistory.isEmpty()) {
            val now = System.currentTimeMillis()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            // Query for past 6 days to populate rich data
            for (i in 6 downTo 1) {
                val cal = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, -i)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val dayStart = cal.timeInMillis
                val dayEnd = dayStart + 24 * 3600 * 1000L - 1000L
                val dateStr = dateFormat.format(cal.time)

                // Real screen on/off for this past day, from actual screen-interactive events
                // (not a per-app foreground sum, which can overcount and make "off" time
                // look like it never accumulates).
                val (daySot, daySoff) = repository.getScreenOnOffFromEvents(dayStart, dayEnd)

                // BUG FIX: this used to only save the day if daySot > 0, silently skipping
                // any day with zero measured screen-on time. That left a permanent gap in
                // usage_history for that date, which made the "Gün"/"Hafta" charts reach
                // back further than intended and show a repeated weekday / shifted week.
                // Always persist the day (even a real 0) so the 7-day window stays intact.
                val history = UsageHistoryEntity(
                    date = dateStr,
                    screenOnTimeMs = daySot,
                    screenOffTimeMs = daySoff,
                    batteryUsedPct = -1, // unknown: no real battery log exists for days before install
                    totalTimeSinceChargeMs = 24 * 3600 * 1000L
                )
                repository.saveUsageHistory(history)
            }
        }
    }

    class Factory(
        private val repository: UsageRepository,
        private val settingsManager: SettingsManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ScreenPulseViewModel::class.java)) {
                return ScreenPulseViewModel(repository, settingsManager) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
