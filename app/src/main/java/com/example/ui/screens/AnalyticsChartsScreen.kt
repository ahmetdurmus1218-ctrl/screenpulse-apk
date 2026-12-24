package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.BarChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.database.UsageHistoryEntity
import com.example.i18n.Fmt
import com.example.ui.components.BatteryCarousel3D
import com.example.ui.components.BatteryDrainChart
import com.example.ui.components.Bars3D
import com.example.ui.components.FitText
import com.example.ui.components.Adaptive
import com.example.ui.components.IconTile
import com.example.ui.components.PowerDial
import com.example.ui.components.PowerRing
import com.example.ui.components.PulseCard
import com.example.ui.components.Ring3D
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseGreen
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.widget.PowerWidgets
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun AnalyticsChartsScreen(
    viewModel: ScreenPulseViewModel,
    detail: ChartDetailController,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    AnalyticsChartsContent(uiState = uiState, detail = detail, modifier = modifier)
}

/** Loads the apps used between two timestamps (ScreenPulseViewModel.getAppUsageForRange). */
typealias RangeAppsLoader = suspend (Long, Long) -> List<com.example.data.model.AppUsageItem>

/**
 * The Analytics screen itself, without the ViewModel (also rendered by the screenshot tests):
 * five cards, each with its chart floating in 3D; a tap opens it in [detail] (ChartDetail.kt).
 */
@Composable
fun AnalyticsChartsContent(
    uiState: MainUiState,
    detail: ChartDetailController,
    modifier: Modifier = Modifier,
    samplePower: com.example.data.battery.PowerReading? = null // the tests' own watts instead of the battery's
) {
    val ctx = LocalContext.current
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
                    val open = { kind: ChartKind -> { stage: Rect, obj: Rect -> detail.open(kind, stage, obj) } }
                    // Title
                    val titleBlock: @Composable () -> Unit = {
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
                    }
                    // Screen time: today's 4-hour blocks as bars on a floor.
                    val screenCard: @Composable () -> Unit = {
                        val bars = rememberScreenBars(state, 0)
                        ChartCard3D(
                            title = stringResource(R.string.analytics_patterns),
                            caption = listOf(R.string.tab_hour, R.string.tab_day, R.string.tab_week, R.string.tab_month).map { stringResource(it) }.joinToString(" · "),
                            value = Fmt.duration(ctx, state.hourlyBuckets.sum()),
                            valueColor = MaterialTheme.colorScheme.primary,
                            hidden = detail.kind == ChartKind.SCREEN,
                            phase = 0f,
                            onOpen = open(ChartKind.SCREEN)
                        ) { m ->
                            Bars3D(values = bars.values, selected = bars.current, modifier = m, labelAlpha = 0f)
                        }
                    }
                    // The battery curve, floating free (no card of its own).
                    val batteryCard: @Composable () -> Unit = {
                        val logs = state.batteryLogs
                        val hours = if (logs.size >= 2) (logs.last().timestamp - logs.first().timestamp) / 3_600_000.0 else 0.0
                        val rate = if (hours > 0) (logs.first().batteryLevel - logs.last().batteryLevel).coerceAtLeast(0) / hours else 0.0
                        ChartCard3D(
                            title = stringResource(R.string.analytics_battery_curve),
                            caption = stringResource(R.string.chart3d_rate, stringResource(R.string.fmt_percent_decimal, rate)),
                            value = if (logs.size >= 2) Fmt.percent(ctx, logs.first().batteryLevel) + " ${Fmt.onward} " + Fmt.percent(ctx, logs.last().batteryLevel) else "—",
                            valueColor = PulseGreen,
                            hidden = detail.kind == ChartKind.BATTERY,
                            phase = 1.3f,
                            onOpen = open(ChartKind.BATTERY)
                        ) { m ->
                            val density = LocalDensity.current.density
                            Box(m.graphicsLayer { rotationY = -18f; rotationX = 12f; cameraDistance = 16f * density }) {
                                BatteryDrainChart(logs = logs, modifier = Modifier.fillMaxSize(), interactive = false, labelAlpha = 0f)
                            }
                        }
                    }
                    // Charge periods: batteries standing in a ring.
                    val chargesCard: @Composable () -> Unit = {
                        val finished = state.chargePeriods.filter { !it.isOngoing && it.durationMs >= 3600_000L }
                        val latest = state.chargePeriods.firstOrNull()
                        ChartCard3D(
                            title = stringResource(R.string.history_title),
                            caption = if (finished.isEmpty()) stringResource(R.string.history_caption)
                            else stringResource(R.string.chart3d_avg, Fmt.duration(ctx, finished.map { it.durationMs }.average().toLong())),
                            value = latest?.let { Fmt.percent(ctx, it.usedPct) + " " + stringResource(R.string.history_used) } ?: "—",
                            valueColor = PulseCoral,
                            hidden = detail.kind == ChartKind.CHARGES,
                            phase = 2.6f,
                            onOpen = open(ChartKind.CHARGES)
                        ) { m ->
                            BatteryCarousel3D(items = rememberChargeBatteries(state.chargePeriods), front = 0f, modifier = m, labelAlpha = 0f)
                        }
                    }
                    // Screen on vs off: a thick ring.
                    val ratioCard: @Composable () -> Unit = {
                        val total = (state.screenOnTimeMs + state.screenOffTimeMs).toFloat()
                        val onPct = if (total > 0) state.screenOnTimeMs / total * 100f else 0f
                        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        ChartCard3D(
                            title = stringResource(R.string.analytics_usage_ratio),
                            caption = stringResource(R.string.chart3d_screen_on),
                            value = stringResource(R.string.fmt_percent_decimal, onPct),
                            valueColor = PulseBlue,
                            hidden = detail.kind == ChartKind.RATIO,
                            phase = 3.9f,
                            onOpen = open(ChartKind.RATIO)
                        ) { m ->
                            Ring3D(segments = ratioSegments(state, hours = false, liftOn = 1f, liftOff = 0f, heightScale = 1f, dark = dark), modifier = m)
                        }
                    }
                    // The charging's watts, as a ring from plugging in.
                    val powerCard: @Composable () -> Unit = {
                        PowerCard(state, samplePower, hidden = detail.kind == ChartKind.POWER, onOpen = open(ChartKind.POWER))
                    }
                    // Phones: one column. Tablets and landscape: the cards two by two, centred.
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val twoColumns = Adaptive.twoColumns(maxWidth)
                    val max = if (twoColumns) Adaptive.MAX_WIDE else Adaptive.MAX_SINGLE
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Adaptive.listSides(maxWidth, max).first),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = Adaptive.contentPadding(maxWidth, max, top = 20.dp, bottom = 32.dp)
                    ) {
                        item { titleBlock() }
                        if (twoColumns) {
                            for ((a, b) in listOf(screenCard to batteryCard, chargesCard to ratioCard)) item {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(modifier = Modifier.weight(1f)) { a() }
                                    Box(modifier = Modifier.weight(1f)) { b() }
                                }
                            }
                            item { powerCard() }
                        } else {
                            item { screenCard() }
                            item { batteryCard() }
                            item { chargesCard() }
                            item { ratioCard() }
                            item { powerCard() }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerCard(state: MainUiState.Success, sample: com.example.data.battery.PowerReading?, hidden: Boolean, onOpen: (stage: Rect, obj: Rect) -> Unit) {
    val now by com.example.ui.components.rememberPowerNow(sample = sample)
    val live = liveCharge(state, now, rememberPowerPoint(now, state))
    val shown = chargesNow(state, now, live).firstOrNull()
    val highest = stringResource(R.string.power_max)
    ChartCard3D(
        title = stringResource(R.string.power_in),
        caption = when {
            live != null -> highest + " " + PowerWidgets.roundWatts(live.top.peak)
            shown != null -> stringResource(R.string.power_tab_last) + " · " + highest
            else -> stringResource(R.string.power_gap)
        },
        value = when {
            live != null -> PowerWidgets.watts(live.points.last().watts) + " W"
            shown != null -> PowerWidgets.roundWatts(shown.top.peak)
            else -> "—"
        },
        valueColor = PulseAmber,
        hidden = hidden,
        phase = 5.2f,
        onOpen = onOpen
    ) { m ->
        PowerDial(ring = remember(shown) { shown?.let { PowerRing.of(it) } }, picked = null, modifier = m)
    }
}

/**
 * One Analytics card: title, caption and value on the left; on the right the chart floating
 * over a small dark stage (the same stage the detail view grows from), and "Tap for details".
 */
@Composable
private fun ChartCard3D(
    title: String,
    caption: String,
    value: String,
    valueColor: Color,
    hidden: Boolean,
    phase: Float,
    onOpen: (stage: Rect, obj: Rect) -> Unit,
    chart: @Composable (Modifier) -> Unit
) {
    var stage by remember { mutableStateOf(Rect.Zero) }
    var obj by remember { mutableStateOf(Rect.Zero) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val density = LocalDensity.current
    val float by rememberInfiniteTransition(label = "cardFloat").animateFloat(
        0f, 2f * PI.toFloat(), infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "float"
    )
    PulseCard(
        modifier = Modifier.fillMaxWidth().height(172.dp),
        contentPadding = PaddingValues(0.dp),
        onClick = { onOpen(stage, obj) }
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .padding(start = 18.dp, top = 18.dp, end = 6.dp, bottom = 16.dp)
            ) {
                FitText(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.weight(1f))
                FitText(
                    text = value,
                    color = valueColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    minScale = 0.55f
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight()
                    .onGloballyPositioned { stage = it.boundsInRoot() }
                    .drawBehind {
                        val stops = if (dark) listOf(Color(0xFF0E1B3A), Color(0xFF070B16)) else listOf(Color(0xFFD9E4FF), Color(0xFFEEF2FB))
                        drawRect(Brush.radialGradient(stops, Offset(size.width * 0.7f, size.height * 0.4f), size.maxDimension))
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, top = 12.dp, end = 10.dp, bottom = 34.dp)
                        .onGloballyPositioned { obj = it.boundsInRoot() }
                        .graphicsLayer {
                            // Hidden while it's out in the detail view; floats gently otherwise.
                            alpha = if (hidden) 0f else 1f
                            translationY = sin(float + phase) * with(density) { 3.dp.toPx() }
                        }
                ) {
                    chart(Modifier.fillMaxSize())
                }
                TapHint(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 9.dp))
            }
        }
    }
}

/** "Tap for details ›", like the pill under the home screen's phone. */
@Composable
private fun TapHint(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .background(accent.copy(alpha = 0.16f), shape)
            .border(1.dp, accent.copy(alpha = 0.5f), shape)
            .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(6.dp).background(accent, CircleShape))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.showcase_tap_hint) + " ›",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
