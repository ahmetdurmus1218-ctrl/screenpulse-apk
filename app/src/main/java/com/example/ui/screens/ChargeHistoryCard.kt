package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppUsageItem
import com.example.data.model.ChargePeriod
import com.example.ui.components.AppIcon
import com.example.ui.components.LegendDot
import com.example.ui.components.PulseCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseGreen
import com.example.ui.theme.PulsePeriwinkle
import com.example.ui.viewmodel.ScreenPulseViewModel
import java.text.SimpleDateFormat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.i18n.Fmt
import com.example.i18n.L10n
import java.util.*

/**
 * "Şarj Geçmişi": one row per unplug → plug-in period, so a charge that lasts into the
 * next day is still one row (unlike the calendar-day chart, which splits it at midnight).
 * Tapping a row shows the apps used during that period.
 */
@Composable
fun ChargeHistoryCard(
    periods: List<ChargePeriod>,
    viewModel: ScreenPulseViewModel,
    modifier: Modifier = Modifier
) {
    var showAll by remember { mutableStateOf(false) }
    var expandedStart by remember { mutableStateOf<Long?>(null) }

    // Averages over finished periods only — an ongoing one would pull them down.
    val finished = periods.filter { !it.isOngoing && it.durationMs >= 3600_000L }
    val caption = if (finished.isEmpty()) {
        stringResource(R.string.history_caption)
    } else {
        val avgDuration = finished.map { it.durationMs }.average().toLong()
        val avgScreenOn = finished.map { it.screenOnMs }.average().toLong()
        val totalHours = finished.sumOf { it.durationMs } / 3_600_000.0
        val avgRate = if (totalHours > 0) finished.sumOf { it.usedPct } / totalHours else 0.0
        stringResource(
            R.string.history_averages,
            formatPeriodDuration(avgDuration), formatPeriodDuration(avgScreenOn), percentRate(avgRate)
        )
    }

    PulseCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Outlined.History,
            title = stringResource(R.string.history_title),
            accent = PulseGreen,
            caption = caption
        )

        if (periods.isEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.history_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@PulseCard
        }

        Spacer(modifier = Modifier.height(16.dp))
        // Only the latest two at first (the ongoing one + the last finished): the full list
        // made the Analiz page very long.
        val visible = if (showAll) periods else periods.take(INITIAL_PERIODS)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            visible.forEach { period ->
                ChargePeriodCard(
                    period = period,
                    expanded = expandedStart == period.startTime,
                    viewModel = viewModel,
                    onClick = {
                        expandedStart = if (expandedStart == period.startTime) null else period.startTime
                    }
                )
            }
        }
        if (periods.size > INITIAL_PERIODS) {
            Text(
                text = if (showAll) stringResource(R.string.show_less) else stringResource(R.string.show_all_n, periods.size),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAll = !showAll }
                    .padding(top = 14.dp, bottom = 2.dp)
            )
        }
    }
}

private const val INITIAL_PERIODS = 2

/** One period in its own tile: one compact row (dates, "% used", duration); tapping
 *  opens the screen on/off bar, the details and the apps used. */
@Composable
private fun ChargePeriodCard(
    period: ChargePeriod,
    expanded: Boolean,
    viewModel: ScreenPulseViewModel,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (period.isOngoing) PulseAmber.copy(alpha = 0.05f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
            )
            .then(
                if (period.isOngoing) Modifier.border(1.5.dp, PulseAmber.copy(alpha = 0.5f), shape) else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatPeriodRange(period),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (period.isOngoing) {
                StatusChip(text = stringResource(R.string.history_ongoing), color = PulseAmber)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = Fmt.percent(LocalContext.current, period.usedPct),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (period.usedPct > 0) PulseCoral else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = " " + stringResource(R.string.history_used),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp).weight(1f)
            )
            Text(
                text = formatPeriodDuration(period.durationMs),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 2.dp)
            )
            Text(
                text = if (expanded) "  ▴" else "  ▾",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }

        if (!expanded) return@Column

        // Screen on vs off share of the period.
        val total = (period.screenOnMs + period.screenOffMs).coerceAtLeast(1L)
        val onFraction = (period.screenOnMs.toFloat() / total).coerceIn(0f, 1f)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(PulsePeriwinkle.copy(alpha = 0.3f))
        ) {
            if (onFraction > 0f) {
                Box(modifier = Modifier.fillMaxHeight().weight(onFraction).background(PulseBlue))
            }
            if (onFraction < 1f) Spacer(modifier = Modifier.weight(1f - onFraction))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(color = PulseBlue, label = stringResource(R.string.history_on_x, formatPeriodDuration(period.screenOnMs)))
            Spacer(modifier = Modifier.width(12.dp))
            LegendDot(color = PulsePeriwinkle, label = stringResource(R.string.history_off_x, formatPeriodDuration(period.screenOffMs)))
        }

        val hours = period.durationMs / 3_600_000.0
        val rate = if (hours > 0) period.usedPct / hours else 0.0
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            // Built by concatenation: "%100" inside a format string would be read as a specifier.
            text = stringResource(
                R.string.history_levels,
                Fmt.percent(LocalContext.current, period.startLevel),
                Fmt.percent(LocalContext.current, period.endLevel),
                percentRate(rate)
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        PeriodApps(period = period, viewModel = viewModel)
    }
}

@Composable
private fun PeriodApps(period: ChargePeriod, viewModel: ScreenPulseViewModel) {
    var apps by remember(period.startTime) { mutableStateOf<List<AppUsageItem>?>(null) }
    LaunchedEffect(period.startTime) {
        apps = viewModel.getAppUsageForRange(period.startTime, period.endTime)
    }
    Spacer(modifier = Modifier.height(10.dp))
    val list = apps
    when {
        list == null -> Text(
            text = stringResource(R.string.loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        list.isEmpty() -> Text(
            text = stringResource(R.string.history_no_apps),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.take(5).forEach { app ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(icon = app.icon, contentDescription = null, size = 28.dp, imageSize = 20.dp, corner = 8.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = app.appName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        if (app.backgroundTimeMs > 0) {
                            Text(
                                text = stringResource(R.string.history_background_x, formatPeriodDuration(app.backgroundTimeMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseCoral
                            )
                        }
                    }
                    Text(
                        text = formatPeriodDuration(app.foregroundTimeMs + app.backgroundTimeMs),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun formatPeriodDuration(ms: Long): String = Fmt.duration(ms)

/** "%3,4" / "3.4%" — a per-hour drain rate in the app's language. */
@Composable
private fun percentRate(rate: Double): String = stringResource(R.string.fmt_percent_decimal, rate)

private fun formatPeriodRange(period: ChargePeriod): String {
    val locale = Locale.getDefault() // the app's language (AppLanguage sets the default)
    val dayTime = SimpleDateFormat("EEE HH:mm", locale)
    val timeOnly = SimpleDateFormat("HH:mm", locale)
    val dayKey = SimpleDateFormat("yyyyMMdd", Locale.US)
    val start = Date(period.startTime)
    val end = Date(period.endTime)
    val endStr = when {
        period.isOngoing -> L10n.s(L10n.appContext(), R.string.history_now)
        dayKey.format(start) == dayKey.format(end) -> timeOnly.format(end)
        else -> dayTime.format(end)
    }
    return "${dayTime.format(start)} → $endStr"
}
