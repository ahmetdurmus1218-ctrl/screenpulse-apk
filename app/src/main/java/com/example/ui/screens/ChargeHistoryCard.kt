package com.example.ui.screens

import androidx.compose.foundation.background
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
import com.example.ui.components.PulseCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseGreen
import com.example.ui.viewmodel.ScreenPulseViewModel
import java.text.SimpleDateFormat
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

    PulseCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Outlined.History,
            title = "Şarj Geçmişi",
            accent = PulseGreen,
            caption = "Fişten çekmeden tekrar takana kadar"
        )

        if (periods.isEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Henüz kayıtlı şarj dönemi yok. Telefonu fişten çektiğiniz andan itibaren burada görünecek.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@PulseCard
        }

        // Averages over finished periods only — an ongoing one would pull them down.
        val finished = periods.filter { !it.isOngoing && it.durationMs >= 3600_000L }
        if (finished.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val avgDuration = finished.map { it.durationMs }.average().toLong()
                val avgScreenOn = finished.map { it.screenOnMs }.average().toLong()
                val totalHours = finished.sumOf { it.durationMs } / 3_600_000.0
                val avgRate = if (totalHours > 0) finished.sumOf { it.usedPct } / totalHours else 0.0
                SummaryTile("Ort. şarj süresi", formatPeriodDuration(avgDuration), Modifier.weight(1f))
                SummaryTile("Ort. ekran açık", formatPeriodDuration(avgScreenOn), Modifier.weight(1f))
                SummaryTile("Saatte", "%%%.1f".format(Locale("tr"), avgRate), Modifier.weight(1f))
            }
            Text(
                text = "Son ${finished.size} tamamlanmış şarja göre",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        val visible = if (showAll) periods else periods.take(5)
        visible.forEach { period ->
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            ChargePeriodRow(
                period = period,
                expanded = expandedStart == period.startTime,
                viewModel = viewModel,
                onClick = {
                    expandedStart = if (expandedStart == period.startTime) null else period.startTime
                }
            )
        }
        if (periods.size > 5) {
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Text(
                text = if (showAll) "Daha az göster" else "Tümünü göster (${periods.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAll = !showAll }
                    .padding(vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ChargePeriodRow(
    period: ChargePeriod,
    expanded: Boolean,
    viewModel: ScreenPulseViewModel,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatPeriodRange(period),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (period.isOngoing) {
                StatusChip(text = "Devam ediyor", color = PulseAmber)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = formatPeriodDuration(period.durationMs),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Ekran açık ${formatPeriodDuration(period.screenOnMs)} · kapalı ${formatPeriodDuration(period.screenOffMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = PulseBlue
        )
        val hours = period.durationMs / 3_600_000.0
        val rate = if (hours > 0) period.usedPct / hours else 0.0
        Text(
            // Built by concatenation: "%100" inside a format string would be read as a specifier.
            text = "%${period.startLevel} → %${period.endLevel} · %${period.usedPct} kullanıldı · saatte %" +
                "%.1f".format(Locale("tr"), rate),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (expanded) {
            PeriodApps(period = period, viewModel = viewModel)
        }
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
            text = "Yükleniyor…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        list.isEmpty() -> Text(
            text = "Bu dönemde kayıtlı uygulama kullanımı yok (Android uygulama verisini ~1 hafta saklar)",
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
                                text = "Arka planda ${formatPeriodDuration(app.backgroundTimeMs)}",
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

private fun formatPeriodDuration(ms: Long): String {
    val totalMin = ms / 60_000
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}sa ${m}dk" else "${m}dk"
}

private fun formatPeriodRange(period: ChargePeriod): String {
    val tr = Locale("tr")
    val dayTime = SimpleDateFormat("EEE HH:mm", tr)
    val timeOnly = SimpleDateFormat("HH:mm", tr)
    val dayKey = SimpleDateFormat("yyyyMMdd", tr)
    val start = Date(period.startTime)
    val end = Date(period.endTime)
    val endStr = when {
        period.isOngoing -> "şu an"
        dayKey.format(start) == dayKey.format(end) -> timeOnly.format(end)
        else -> dayTime.format(end)
    }
    return "${dayTime.format(start)} → $endStr"
}
