package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.battery.PowerReading
import com.example.data.battery.PowerSession
import com.example.data.database.PowerSampleEntity
import com.example.i18n.Fmt
import com.example.ui.components.FitText
import com.example.ui.theme.PulseAmber
import com.example.ui.viewmodel.MainUiState
import com.example.widget.PowerWidgets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* The parts of the "Charging power" view (ChartDetail.kt, PowerDetail) and of its card. */

/** The reading of this moment as the last point of a ring. */
@Composable
internal fun rememberPowerPoint(now: PowerReading?, state: MainUiState.Success): PowerSampleEntity? = remember(now) {
    val watts = now?.watts ?: return@remember null
    PowerSampleEntity(System.currentTimeMillis(), watts, watts, now.percent ?: state.batteryInfo.percentage, state.batteryInfo.temperature, now.fromCharger)
}

private val PowerReading.charges get() = state == PowerReading.State.CHARGING ||
    state == PowerReading.State.FAST || state == PowerReading.State.SUPER_FAST

/** The charging going on, up to this moment; null = none is (unplugged, or already full). */
internal fun liveCharge(state: MainUiState.Success, now: PowerReading?, point: PowerSampleEntity?): PowerSession? {
    val known = state.charges.firstOrNull()?.takeIf { it.ongoing }
    if (now == null) return known // not read yet
    if (!now.charges || point == null) return null
    // Plugged in a moment ago: the page hasn't read the samples since.
    return known?.with(point) ?: PowerSession(true, listOf(point), true)
}

/** The chargings, newest first, the first one going on only if the phone says so now. */
internal fun chargesNow(state: MainUiState.Success, now: PowerReading?, live: PowerSession?): List<PowerSession> =
    PowerSession.upToNow(state.charges, live, now?.charges)

/** What was used since the last charging, up to this moment. */
internal fun liveBattery(state: MainUiState.Success, now: PowerReading?, point: PowerSampleEntity?): PowerSession? {
    val known = state.onBattery
    if (point == null || now?.state != PowerReading.State.BATTERY) return known
    return if (known?.ongoing == true) known.with(point) else PowerSession(false, listOf(point), true)
}

internal fun clock(t: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))

/** "Per 12:39 → 13:10", the second day only when it is another one. */
internal fun sessionTimes(s: PowerSession): String {
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    val long = SimpleDateFormat("EEE HH:mm", Locale.getDefault())
    val same = day.format(Date(s.start)) == day.format(Date(s.end))
    return long.format(Date(s.start)) + " ${Fmt.onward} " + if (same) clock(s.end) else long.format(Date(s.end))
}

@Composable
internal fun levels(s: PowerSession): String {
    val ctx = LocalContext.current
    return Fmt.percent(ctx, s.startLevel) + " ${Fmt.onward} " + Fmt.percent(ctx, s.endLevel)
}

/** Highest, average and how far it filled (or drained), under the ring. */
@Composable
internal fun PowerTiles(s: PowerSession, dark: Boolean, fg: Color, dim: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val temperature = s.points.last().temperature
    val tiles = listOf(
        Triple(stringResource(R.string.power_max), PowerWidgets.roundWatts(s.top.peak), clock(s.top.time) + " · " + Fmt.percent(ctx, s.top.level)),
        Triple(
            stringResource(R.string.power_avg), s.average?.let { PowerWidgets.roundWatts(it) } ?: "—",
            if (s.charging) Fmt.duration(ctx, s.durationMs) else stringResource(R.string.power_while_on)
        ),
        Triple(
            stringResource(if (s.charging) R.string.power_filled else R.string.power_out), levels(s),
            if (temperature > 0f) String.format(Locale.getDefault(), "%.1f °C", temperature) else ""
        )
    )
    Row(modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { (title, value, more) ->
            Column(Modifier.weight(1f).fillMaxHeight().panel(dark, null).padding(horizontal = 10.dp), verticalArrangement = Arrangement.Center) {
                FitText(title, color = dim, fontSize = 11.sp)
                FitText(value, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                FitText(more, color = dim, fontSize = 11.sp)
            }
        }
    }
}

private fun Modifier.panel(dark: Boolean, accent: Color?): Modifier {
    val shape = RoundedCornerShape(16.dp)
    val fill = accent?.copy(alpha = 0.13f) ?: if (dark) Color(0xCC151C30) else Color(0xCCFFFFFF)
    return clip(shape).background(fill).border(1.dp, accent?.copy(alpha = 0.55f) ?: if (dark) Color(0xFF26304D) else Color(0xFFCBD5EA), shape)
}

/** The week's chargings; a tap opens one's ring. */
@Composable
internal fun PowerList(charges: List<PowerSession>, dark: Boolean, fg: Color, dim: Color, enabled: Boolean, modifier: Modifier, onOpen: (PowerSession) -> Unit) {
    val ctx = LocalContext.current
    val accent = if (dark) PulseAmber else Color(0xFFB45F00)
    // The bars side by side: as long as the strongest charging of the week.
    val most = charges.maxOfOrNull { it.top.peak }?.coerceAtLeast(1f) ?: 1f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 560.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(charges, key = { it.start }) { s ->
                Column(
                    Modifier.fillMaxWidth().panel(dark, if (s.ongoing) accent else null)
                        .clickable(enabled = enabled) { onOpen(s) }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            FitText(sessionTimes(s), color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            FitText(levels(s) + " · " + Fmt.duration(ctx, s.durationMs), color = dim, fontSize = 11.5.sp)
                        }
                        Text(PowerWidgets.roundWatts(s.top.peak), color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                    val average = s.average
                    Box(
                        Modifier.padding(top = 7.dp, bottom = 5.dp).fillMaxWidth().height(10.dp).drawBehind {
                            val bar = Size(size.width, 6.dp.toPx())
                            val y = (size.height - bar.height) / 2
                            val r = CornerRadius(bar.height / 2)
                            val w = size.width * s.top.peak / most
                            drawRoundRect(if (dark) Color(0xFF232C47) else Color(0xFFD3DBEE), Offset(0f, y), bar, r)
                            drawRoundRect(accent.copy(alpha = if (s.ongoing) 1f else 0.65f), Offset(if (rtl) size.width - w else 0f, y), Size(w, bar.height), r)
                            if (average != null) {
                                val x = size.width * average / most
                                drawRect(fg, Offset((if (rtl) size.width - x else x) - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
                            }
                        }
                    )
                    FitText(
                        stringResource(R.string.power_max) + " " + PowerWidgets.roundWatts(s.top.peak) +
                            (average?.let { " · " + stringResource(R.string.power_avg) + " " + PowerWidgets.roundWatts(it) } ?: ""),
                        color = dim, fontSize = 11.sp
                    )
                }
            }
        }
    }
}
