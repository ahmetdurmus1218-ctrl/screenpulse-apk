package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.database.UsageHistoryEntity
import com.example.ui.components.AppIcon
import com.example.ui.components.BatteryDrainChart
import com.example.ui.components.IconTile
import com.example.ui.components.PulseCard
import com.example.ui.components.PulseProgressBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedControl
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseGreen
import com.example.ui.theme.PulsePeriwinkle
import com.example.ui.theme.PulseViolet
import com.example.ui.components.ScreenOnOffRing
import com.example.ui.components.UsageBarChart
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.i18n.Fmt
import java.util.*

@Composable
fun AnalyticsChartsScreen(
    viewModel: ScreenPulseViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    AnalyticsChartsContent(uiState = uiState, loadRangeApps = viewModel::getAppUsageForRange, modifier = modifier)
}

/** Loads the apps used between two timestamps (ScreenPulseViewModel.getAppUsageForRange). */
typealias RangeAppsLoader = suspend (Long, Long) -> List<com.example.data.model.AppUsageItem>

/** The Analytics screen itself, without the ViewModel (also rendered by the screenshot tests). */
@Composable
fun AnalyticsChartsContent(
    uiState: MainUiState,
    loadRangeApps: RangeAppsLoader,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Hourly, 1 = Daily, 2 = Weekly, 3 = Monthly
    val tabLabels = listOf(stringResource(R.string.tab_hour), stringResource(R.string.tab_day), stringResource(R.string.tab_week), stringResource(R.string.tab_month))
    val weekLabel = stringResource(R.string.chart_week_n)
    val ctx = LocalContext.current

    var selectedRange by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var selectedRangeApps by remember { mutableStateOf<List<com.example.data.model.AppUsageItem>>(emptyList()) }
    var isLoadingRangeApps by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (val state = uiState) {
            is MainUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is MainUiState.Success -> {
                if (!state.hasPermission) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        IconTile(
                            icon = Icons.Outlined.BarChart,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 64.dp,
                            iconSize = 30.dp,
                            corner = 22.dp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.analytics_need_permission),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp)
                    ) {
                        // Title
                        item { com.example.ui.components.HoloIn(0) {
                            Column(modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)) {
                                Text(
                                    text = stringResource(R.string.analytics_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.analytics_subtitle),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } }

                        // Usage Period Tabs & Bar Chart
                        item { com.example.ui.components.HoloIn(1) {
                            PulseCard(modifier = Modifier.fillMaxWidth()) {
                                SectionHeader(
                                    icon = Icons.Outlined.Timer,
                                    title = stringResource(R.string.analytics_patterns)
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                // Segmented pill control with a filled selected state
                                SegmentedControl(
                                    options = tabLabels,
                                    selectedIndex = selectedTab,
                                    onSelect = { index -> selectedTab = index }
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                // Get filtered chart items based on tab
                                val filteredHistory = remember(selectedTab, state.usageHistory, state.hourlyBuckets) {
                                    getChartDataForPeriod(selectedTab, state.usageHistory, state.hourlyBuckets, weekLabel)
                                }
                                // Which bar is "now": for "Saat" the 4-hour block we're in (the
                                // later blocks of today haven't happened yet), otherwise the last.
                                val currentHourBlock = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 4

                                UsageBarChart(
                                    history = filteredHistory,
                                    currentIndex = if (selectedTab == 0) currentHourBlock else filteredHistory.lastIndex,
                                    hideAfterCurrent = selectedTab == 0,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                )
                            }
                        } }

                        // Battery Drain Chart
                        item { com.example.ui.components.HoloIn(2) {
                            PulseCard(modifier = Modifier.fillMaxWidth()) {
                                SectionHeader(
                                    icon = Icons.Outlined.BatteryAlert,
                                    title = stringResource(R.string.analytics_battery_curve),
                                    accent = PulseGreen
                                )

                                Spacer(modifier = Modifier.height(20.dp))

                                BatteryDrainChart(
                                    logs = state.batteryLogs,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp),
                                    onRangeSelected = { start, end ->
                                        selectedRange = start to end
                                        isLoadingRangeApps = true
                                        coroutineScope.launch {
                                            selectedRangeApps = loadRangeApps(start, end)
                                            isLoadingRangeApps = false
                                        }
                                    },
                                    onSelectionCleared = {
                                        selectedRange = null
                                        selectedRangeApps = emptyList()
                                    }
                                )

                                if (selectedRange == null) {
                                    Row(
                                        modifier = Modifier
                                            .padding(top = 12.dp)
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.TouchApp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.analytics_range_tip),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    val range = selectedRange!!
                                    val rangeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

                                    // Real measured battery % drop within this exact window — linearly
                                    // interpolated between the surrounding log points (not snapped to
                                    // "nearest point before", which could return 0% for narrow windows
                                    // that fall entirely between two sparse data points).
                                    val logsInOrder = state.batteryLogs.sortedBy { it.timestamp }
                                    fun batteryAt(t: Long): Int? {
                                        if (logsInOrder.isEmpty()) return null
                                        val before = logsInOrder.lastOrNull { it.timestamp <= t }
                                        val after = logsInOrder.firstOrNull { it.timestamp >= t }
                                        return when {
                                            before != null && after != null && before.timestamp != after.timestamp -> {
                                                val frac = (t - before.timestamp).toFloat() / (after.timestamp - before.timestamp)
                                                (before.batteryLevel + ((after.batteryLevel - before.batteryLevel) * frac)).toInt()
                                            }
                                            before != null -> before.batteryLevel
                                            after != null -> after.batteryLevel
                                            else -> null
                                        }
                                    }
                                    val batteryAtStart = batteryAt(range.first)
                                    val batteryAtEnd = batteryAt(range.second)
                                    val realDropPct = if (batteryAtStart != null && batteryAtEnd != null) {
                                        (batteryAtStart - batteryAtEnd).coerceAtLeast(0)
                                    } else null
                                    val totalActiveMs = selectedRangeApps.sumOf { it.foregroundTimeMs + it.backgroundTimeMs }

                                    Spacer(modifier = Modifier.height(14.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.analytics_range_title, rangeFormat.format(Date(range.first)), rangeFormat.format(Date(range.second))),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.clear),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                .clickable {
                                                    selectedRange = null
                                                    selectedRangeApps = emptyList()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                    if (realDropPct != null) {
                                        Text(
                                            text = stringResource(R.string.analytics_range_drop, Fmt.percent(ctx, realDropPct)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))

                                    if (isLoadingRangeApps) {
                                        Text(
                                            text = stringResource(R.string.loading),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (selectedRangeApps.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.analytics_range_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            selectedRangeApps.take(5).forEach { app ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    AppIcon(
                                                        icon = app.icon,
                                                        contentDescription = null,
                                                        size = 32.dp,
                                                        imageSize = 24.dp,
                                                        corner = 10.dp
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = app.appName,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (realDropPct != null && realDropPct > 0 && totalActiveMs > 0) {
                                                            val appActiveMs = app.foregroundTimeMs + app.backgroundTimeMs
                                                            val estPct = (realDropPct * (appActiveMs.toDouble() / totalActiveMs))
                                                            Text(
                                                                text = stringResource(R.string.analytics_battery_share, estPct),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = PulseCoral
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    val label = Fmt.duration(ctx, app.foregroundTimeMs + app.backgroundTimeMs)
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } }

                        // Charge-to-charge periods
                        item { com.example.ui.components.HoloIn(3) {
                            ChargeHistoryCard(periods = state.chargePeriods, loadApps = loadRangeApps)
                        } }

                        // Screen balance donut
                        item { com.example.ui.components.HoloIn(4) {
                            PulseCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ScreenOnOffRing(
                                        screenOnMs = state.screenOnTimeMs,
                                        screenOffMs = state.screenOffTimeMs,
                                        modifier = Modifier.size(110.dp)
                                    )

                                    Spacer(modifier = Modifier.width(20.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconTile(
                                                icon = Icons.Outlined.PieChart,
                                                tint = MaterialTheme.colorScheme.primary,
                                                size = 32.dp,
                                                iconSize = 17.dp,
                                                corner = 10.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.analytics_usage_ratio),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))

                                        val total = (state.screenOnTimeMs + state.screenOffTimeMs).toFloat()
                                        val onPct = if (total > 0) (state.screenOnTimeMs / total) * 100 else 0f
                                        val offPct = if (total > 0) (state.screenOffTimeMs / total) * 100 else 0f

                                        RatioLegendRow(
                                            color = PulseBlue,
                                            text = stringResource(R.string.analytics_screen_on_pct, onPct)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        RatioLegendRow(
                                            color = PulsePeriwinkle.copy(alpha = 0.7f),
                                            text = stringResource(R.string.analytics_screen_off_pct, offPct)
                                        )
                                    }
                                }
                            }
                        } }

                        // Most Used Apps Leaderboard
                        item { com.example.ui.components.HoloIn(5) {
                            PulseCard(modifier = Modifier.fillMaxWidth()) {
                                SectionHeader(
                                    icon = Icons.Default.TrendingUp,
                                    title = stringResource(R.string.most_used_apps),
                                    accent = PulseViolet
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                val topApps = state.appUsageList.sortedByDescending { it.screenTimeSinceChargeMs }.take(5)
                                if (topApps.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.analytics_no_apps),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        topApps.forEach { app ->
                                            AppProgressRow(app = app)
                                        }
                                    }
                                }
                            }
                        } }
                    }
                }
            }
        }
    }
}

@Composable
fun AppProgressRow(app: com.example.data.model.AppUsageItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(icon = app.icon, contentDescription = app.appName, size = 40.dp, imageSize = 28.dp, corner = 13.dp)

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatTime(app.screenTimeSinceChargeMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(7.dp))

            PulseProgressBar(
                progress = (app.percentageOfTotal / 100).toFloat(),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun RatioLegendRow(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

fun getChartDataForPeriod(
    periodIndex: Int,
    history: List<UsageHistoryEntity>,
    hourlyBuckets: List<Long> = List(6) { 0L },
    weekLabel: String = "%d" // e.g. "Hf %1$d" (R.string.chart_week_n)
): List<UsageHistoryEntity> {
    // Daily/Weekly (1, 2) build their own calendar-based skeleton below and handle an
    // empty history list fine (all-zero bars); only Monthly (3) and the default case
    // have nothing meaningful to show with no data at all.
    if (history.isEmpty() && periodIndex != 0 && periodIndex != 1 && periodIndex != 2) return emptyList()
    val sdfOutput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    return when (periodIndex) {
        0 -> { // Hourly: real per-4h-window UsageStatsManager measurements for today
            val segments = listOf("00-04", "04-08", "08-12", "12-16", "16-20", "20-24")
            segments.mapIndexed { index, seg ->
                val blockSot = hourlyBuckets.getOrElse(index) { 0L }
                UsageHistoryEntity(
                    date = seg,
                    screenOnTimeMs = blockSot,
                    screenOffTimeMs = (4 * 3600 * 1000L - blockSot).coerceAtLeast(0L),
                    batteryUsedPct = -1, // not tracked at hourly resolution
                    totalTimeSinceChargeMs = 4 * 3600 * 1000L
                )
            }
        }
        1 -> { // Daily (real last 7 calendar days, gaps filled with 0 — NOT just the
            // last 7 rows in the table, which skews the whole window and can repeat
            // a weekday when a day's record is missing, e.g. from populateHistoryIfEmpty()
            // skipping days with zero measured screen-on time).
            val byDate = history.associateBy { it.date }
            val cal = Calendar.getInstance()
            (6 downTo 0).map { daysAgo ->
                cal.time = Date()
                cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
                val dateStr = sdfOutput.format(cal.time)
                byDate[dateStr] ?: UsageHistoryEntity(
                    date = dateStr,
                    screenOnTimeMs = 0L,
                    screenOffTimeMs = 0L,
                    batteryUsedPct = -1,
                    totalTimeSinceChargeMs = 0L
                )
            }
        }
        2 -> { // Weekly (real calendar weeks, Monday-start, gaps filled with 0 — same
            // fix as Daily: grouping raw table rows by chunked(7) shifted whole weeks
            // whenever a day was missing from the table).
            val byDate = history.associateBy { it.date }
            val today = Calendar.getInstance()
            val currentWeekStart = Calendar.getInstance().apply {
                time = today.time
                val dow = get(Calendar.DAY_OF_WEEK) // Sunday=1 ... Saturday=7
                val daysSinceMonday = (dow + 5) % 7 // Monday=0 ... Sunday=6
                add(Calendar.DAY_OF_YEAR, -daysSinceMonday)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            (3 downTo 0).map { weeksAgo ->
                val weekStart = (currentWeekStart.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -weeksAgo * 7)
                }
                val weekDates = (0..6).map { offset ->
                    val d = (weekStart.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
                    sdfOutput.format(d.time)
                }
                val weekEntries = weekDates.mapNotNull { byDate[it] }
                UsageHistoryEntity(
                    date = weekLabel.format(4 - weeksAgo),
                    screenOnTimeMs = weekEntries.sumOf { it.screenOnTimeMs },
                    screenOffTimeMs = weekEntries.sumOf { it.screenOffTimeMs },
                    batteryUsedPct = weekEntries.sumOf { it.batteryUsedPct.coerceAtLeast(0) },
                    totalTimeSinceChargeMs = weekEntries.sumOf { it.totalTimeSinceChargeMs }
                )
            }
        }
        3 -> { // Monthly: real aggregation of actual stored daily records, grouped by calendar month
            val monthKeyFormat = SimpleDateFormat("yyyy-MM", Locale.getDefault())
            val monthLabelFormat = SimpleDateFormat("MMM", Locale.getDefault())
            val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

            history
                .mapNotNull { entry ->
                    val date = try { dayFormat.parse(entry.date) } catch (e: Exception) { null }
                    if (date != null) date to entry else null
                }
                .groupBy { (date, _) -> monthKeyFormat.format(date) }
                .toSortedMap()
                .map { (monthKey, entries) ->
                    val label = entries.first().first.let { monthLabelFormat.format(it) }
                        .replaceFirstChar { it.uppercase() }
                    UsageHistoryEntity(
                        date = label,
                        screenOnTimeMs = entries.sumOf { it.second.screenOnTimeMs },
                        screenOffTimeMs = entries.sumOf { it.second.screenOffTimeMs },
                        batteryUsedPct = -1,
                        totalTimeSinceChargeMs = entries.sumOf { it.second.totalTimeSinceChargeMs }
                    )
                }
        }
        else -> history
    }
}
