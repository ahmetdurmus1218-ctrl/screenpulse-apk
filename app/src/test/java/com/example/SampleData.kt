package com.example

import android.content.Context
import com.example.data.database.BatteryLogEntity
import com.example.data.database.UsageHistoryEntity
import com.example.data.model.AppUsageItem
import com.example.data.model.BatteryInfo
import com.example.data.model.ChargePeriod
import com.example.i18n.L10n
import com.example.ui.viewmodel.MainUiState
import java.util.Locale

/** The made-up stats every screenshot test shows (same numbers in every language and size). */
object SampleData {
    fun state(context: Context): MainUiState.Success {
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        val m = 60_000L
        val apps = listOf(
            "YouTube" to 95L, "Instagram" to 52L, "WhatsApp" to 31L, "Google Chrome" to 22L, "Spotify" to 12L
        ).mapIndexed { i, (name, min) ->
            AppUsageItem(
                packageName = "com.example.app$i",
                appName = name,
                screenTimeSinceChargeMs = min * m,
                todayUsageMs = min * m,
                dailyAverageMs = min * m * 9 / 10,
                foregroundTimeMs = min * m,
                backgroundTimeMs = if (i == 0 || i == 4) 48 * m else 0L,
                estimatedBatteryUsagePct = min / 4.0,
                percentageOfTotal = min / 2.12
            )
        }
        val periods = listOf(
            ChargePeriod(now - 13 * h, now, true, 100, 64, 3 * h + 25 * m, 9 * h + 35 * m),
            ChargePeriod(now - 40 * h, now - 15 * h, false, 98, 17, 6 * h + 12 * m, 18 * h + 48 * m),
            ChargePeriod(now - 64 * h, now - 42 * h, false, 100, 23, 5 * h + 3 * m, 16 * h + 57 * m)
        )
        return MainUiState.Success(
            batteryInfo = BatteryInfo(
                percentage = 64,
                isCharging = false,
                chargingStatus = L10n.s(context, R.string.status_discharging),
                voltage = 3.92f,
                temperature = 31.5f,
                health = L10n.s(context, R.string.health_good),
                cycleCount = 214,
                cycleCountIsEstimate = true,
                cycleProgressPct = 40,
                hardwareCycleCount = 231,
                plugInCount = 388,
                batteryUsedSinceCharge = 36,
                lastChargeTimeMs = now - 15 * h,
                lastUnpluggedTimeMs = now - 13 * h
            ),
            screenOnTimeMs = 3 * h + 25 * m,
            screenOffTimeMs = 9 * h + 40 * m,
            timeSinceLastChargeMs = 13 * h + 5 * m,
            appUsageList = apps,
            usageHistory = (0 until 7).map { d ->
                UsageHistoryEntity(
                    date = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(now - d * 24 * h)),
                    screenOnTimeMs = (3 + d % 3) * h,
                    screenOffTimeMs = (10 + d % 2) * h,
                    batteryUsedPct = 40 + d * 3,
                    totalTimeSinceChargeMs = 14 * h
                )
            },
            batteryLogs = (0..24).map { i -> BatteryLogEntity(now - (24 - i) * h, (100 - i * 3).coerceAtLeast(5), false) },
            // A week of charging back up and running down again.
            weekBatteryLogs = (0..71).map { i -> BatteryLogEntity(now - (168 - i * 2) * h, 100 - (i * 2 % 26) * 3, false) } +
                (0..24).map { i -> BatteryLogEntity(now - (24 - i) * h + 1, (100 - i * 3).coerceAtLeast(5), false) },
            hourlyBuckets = listOf(10 * m, 0L, 35 * m, 62 * m, 48 * m, 50 * m),
            unlockCount = 57,
            chargePeriods = periods,
            hasPermission = true
        )
    }
}
