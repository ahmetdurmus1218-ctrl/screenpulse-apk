package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.battery.PowerReading
import com.example.data.database.BatteryLogEntity
import com.example.data.database.UsageHistoryEntity
import com.example.data.model.AppUsageItem
import com.example.data.model.ChargePeriod
import com.example.i18n.Fmt
import com.example.i18n.L10n
import com.example.ui.components.AppIcon
import com.example.ui.components.BatteryCarousel3D
import com.example.ui.components.BatteryDrainChart
import com.example.ui.components.Bars3D
import com.example.ui.components.CarouselBattery
import com.example.ui.components.FitText
import com.example.ui.components.PowerDial
import com.example.ui.components.PowerRing
import com.example.ui.components.Ring3D
import com.example.ui.components.RingSegment
import com.example.ui.components.rememberPowerNow
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseAqua
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseGreen
import com.example.ui.theme.PulsePeriwinkle
import com.example.ui.theme.PulseViolet
import com.example.ui.viewmodel.MainUiState
import com.example.widget.PowerWidgets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * The Analytics charts' detail view, like the home phone's: a tap on a card flies its 3D
 * chart out of the card into a full-screen stage (texts on top, the chart's own tabs on the
 * right, apps below, Close / Apps at the bottom); a tab turns the chart over to the new data.
 */

enum class ChartKind { SCREEN, BATTERY, CHARGES, RATIO, POWER }

// Same curves and lengths as the phone's flight (scene.js): in quickly, back gently.
private val EaseFly = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val EaseTurn = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private const val OPEN_MS = 720
private const val CLOSE_MS = 800

/** Which chart is open, where it flew from, and how far open it is (0 = card, 1 = detail). */
@Stable
class ChartDetailController {
    var kind by mutableStateOf<ChartKind?>(null)
        private set
    var fromStage by mutableStateOf(Rect.Zero)
        private set
    var fromObject by mutableStateOf(Rect.Zero)
        private set
    var closing by mutableStateOf(false)
        private set
    internal val progress = Animatable(0f)

    /** How far the view is open, for the page under it to sink back. */
    val amount: Float get() = if (kind == null) 0f else progress.value

    /** [stage]: the card's 3D area, [obj]: the chart in it (both in root coordinates). */
    fun open(kind: ChartKind, stage: Rect, obj: Rect) {
        if (this.kind != null) return
        fromStage = stage
        fromObject = obj
        closing = false
        this.kind = kind
    }

    fun close() {
        if (kind != null) closing = true
    }

    /** Gone at once (the app is going to another page). */
    fun dismiss() {
        kind = null
        closing = false
    }
}

@Composable
fun ChartDetailHost(
    controller: ChartDetailController,
    uiState: MainUiState,
    loadRangeApps: RangeAppsLoader,
    onOpenApps: () -> Unit,
    samplePower: PowerReading? = null, // the tests' own watts instead of the battery's
    startTab: Int = 0, // the tests' (the power view's only)
    startPick: Float? = null
) {
    val kind = controller.kind ?: return
    val state = uiState as? MainUiState.Success ?: return
    LaunchedEffect(kind) {
        controller.progress.snapTo(0f)
        controller.progress.animateTo(1f, tween(OPEN_MS, easing = EaseFly))
    }
    LaunchedEffect(controller.closing) {
        if (controller.closing) {
            controller.progress.animateTo(0f, tween(CLOSE_MS, easing = EaseTurn))
            controller.dismiss()
        }
    }
    BackHandler { controller.close() }
    val p = controller.progress.value
    val closing = controller.closing
    // Texts and controls come in at the end of the flight and leave at the start of the way back.
    val ui = if (closing) ((p - 0.72f) / 0.28f).coerceIn(0f, 1f) else ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Catches every touch, so nothing reaches the page underneath.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
    ) {
        val density = LocalDensity.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val full = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val top = WindowInsets.statusBars.getTop(density).toFloat()
        val bottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        val target = with(density) {
            val hasList = kind != ChartKind.RATIO
            val objTop = top + 178.dp.toPx()
            val barTop = full.height - bottom - 18.dp.toPx() - 46.dp.toPx()
            val listH = if (hasList) 132.dp.toPx() else 0f
            val objBottom = maxOf(barTop - listH - 18.dp.toPx(), objTop + 170.dp.toPx())
            val left = 12.dp.toPx()
            // The power's tabs have longer names ("Diese Ladung") beside a ring that is widest there.
            val right = full.width - (when (kind) { ChartKind.BATTERY -> 92.dp; ChartKind.POWER -> 114.dp; else -> 104.dp }).toPx()
            // On a tall screen the chart keeps its shape (the curve would stand on end), centred in the room.
            val h = minOf(objBottom - objTop, (right - left) * (if (kind == ChartKind.BATTERY) 0.8f else 1.15f))
            val t = objTop + (objBottom - objTop - h) / 2
            // Right to left: the tabs are on the left, so the chart moves right.
            if (rtl) Rect(full.width - right, t, full.width - left, t + h) else Rect(left, t, right, t + h)
        }
        val stageK = (p * 1.15f).coerceAtMost(1f)
        val g = DetailGeometry(
            full = full,
            stage = lerp(controller.fromStage, Rect(Offset.Zero, full), stageK),
            stageCorner = with(density) { lerp(24.dp.toPx(), 0f, stageK) },
            obj = lerp(controller.fromObject, target, p),
            target = target,
            p = p,
            ui = ui,
            interactive = !closing && p > 0.97f,
            top = top,
            bottom = bottom
        )
        val close = { controller.close() }
        when (kind) {
            ChartKind.SCREEN -> ScreenDetail(g, state, loadRangeApps, close, onOpenApps)
            ChartKind.BATTERY -> BatteryDetail(g, state, loadRangeApps, close, onOpenApps)
            ChartKind.CHARGES -> ChargesDetail(g, state, loadRangeApps, close, onOpenApps)
            ChartKind.RATIO -> RatioDetail(g, state, close, onOpenApps)
            ChartKind.POWER -> PowerDetail(g, state, samplePower, startTab, startPick, close)
        }
    }
}

/** Where things are this frame, in px. [obj] moves from the card to [target]. */
private class DetailGeometry(
    val full: Size,
    val stage: Rect,
    val stageCorner: Float,
    val obj: Rect,
    val target: Rect,
    val p: Float,
    val ui: Float,
    val interactive: Boolean,
    val top: Float,
    val bottom: Float
) {
    /** A half-turn during the flight (0 at both ends). */
    val spin: Float get() = sin(p * PI.toFloat())
}

private class AppRow(val app: AppUsageItem, val value: String, val frac: Float)

/** null = still loading. */
private class AppRows(val rows: List<AppRow>?, val empty: String)

private fun Modifier.placeAt(r: Rect) = layout { measurable, room ->
    val w = r.width.roundToInt().coerceAtLeast(0)
    val h = r.height.roundToInt().coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(w, h))
    // As big as the page, the chart put inside it at a screen position (the card's, from
    // boundsInRoot). An offset alone starts at the right edge in Arabic, and the chart left the page.
    layout(room.maxWidth, room.maxHeight) { placeable.place(r.left.roundToInt(), r.top.roundToInt()) }
}

@Composable
private fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** The shared frame: stage, chart slot, texts, tabs, apps, buttons. */
@Composable
private fun BoxScope.DetailFrame(
    g: DetailGeometry,
    accent: Color,
    eyebrow: String,
    value: String,
    text: String,
    tabs: List<Pair<String, Color>>,
    tab: Int,
    onTab: (Int) -> Unit,
    more: String?,
    onMore: () -> Unit,
    onClose: () -> Unit,
    apps: AppRows?,
    slot: Rect = g.obj,
    below: (@Composable (Modifier) -> Unit)? = null, // instead of the apps
    chart: @Composable (Modifier) -> Unit
) {
    val dark = isDark()
    val density = LocalDensity.current
    val fg = if (dark) Color(0xFFF1F4FA) else Color(0xFF0E1220)
    val dim = if (dark) Color(0xFFAAB3C8) else Color(0xFF4E5668)
    val drift by rememberInfiniteTransition(label = "stage").animateFloat(
        0f, 2f * PI.toFloat(), infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart), label = "drift"
    )
    // Stage: the card's dark backdrop grown to the whole screen, waves and stars on it.
    Canvas(Modifier.fillMaxSize()) {
        val s = g.stage
        val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(s, CornerRadius(g.stageCorner))) }
        clipPath(clip) {
            val stops = if (dark) listOf(Color(0xFF0E1B3A), Color(0xFF070B16), Color(0xFF05070D)) else listOf(Color(0xFFD9E4FF), Color(0xFFEEF2FB), Color(0xFFF6F8FC))
            drawRect(Brush.radialGradient(stops, Offset(s.left + s.width * 0.7f, s.top + s.height * 0.4f), s.maxDimension * 1.1f), s.topLeft, s.size)
            val k = ((g.p - 0.3f) / 0.7f).coerceIn(0f, 1f)
            val w = size.width; val h = size.height
            val line = if (dark) Color(0xFF9DB8FF) else Color(0xFF2F5BFF)
            for (i in 0 until 7) {
                val y = h * 0.66f + i * 14.dp.toPx()
                val a = sin(drift + i * 0.5f) * 14.dp.toPx()
                val path = Path().apply {
                    moveTo(-20f, y)
                    cubicTo(w * 0.26f, y - 36.dp.toPx() + a, w * 0.66f, y + 50.dp.toPx() - a, w + 30f, y - 20.dp.toPx() + i * 2f)
                }
                drawPath(path, line.copy(alpha = (0.28f - i * 0.03f) * k), style = Stroke(1.dp.toPx()))
            }
            for (i in 0 until 26) {
                val x = (i * 97 % 390) / 390f * w
                val y = (i * 173 % 820) / 820f * h
                drawCircle((if (dark) Color.White else Color(0xFF2F5BFF)).copy(alpha = 0.3f * k), 1.dp.toPx(), Offset(x, y))
            }
            val o = g.obj
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.16f * k), Color.Transparent), o.center, o.maxDimension * 0.7f), o.maxDimension * 0.7f, o.center)
        }
    }

    Box(Modifier.placeAt(slot)) { chart(Modifier.fillMaxSize()) }

    if (g.ui <= 0f) return
    val ui = g.ui
    val slide = with(density) { (1f - ui) * 10.dp.toPx() }
    // Texts at the top.
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = with(density) { g.top.toDp() } + 26.dp)
            .graphicsLayer { alpha = ui; translationY = slide }
    ) {
        Text(
            eyebrow.uppercase(Locale.getDefault()),
            color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.8.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        FitText(
            text = value, color = fg, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp), minScale = 0.5f
        )
        Text(text, color = dim, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }

    // The chart's own tabs, on the right like the phone's.
    if (tabs.isNotEmpty()) {
        val tabsTop = with(density) { (g.target.center.y - tabs.size * 18.dp.toPx()).toDp() }
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = tabsTop, end = 8.dp)
                .graphicsLayer { alpha = ui },
            horizontalAlignment = Alignment.End
        ) {
            tabs.forEachIndexed { i, (label, color) ->
                val on = i == tab
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = g.interactive) { onTab(i) }
                        .padding(horizontal = 6.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label.uppercase(Locale.getDefault()),
                        color = if (on) fg else dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        textAlign = TextAlign.End, maxLines = 2, lineHeight = 12.sp, modifier = Modifier.widthIn(max = 84.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
                        if (on) {
                            Box(Modifier.requiredSize(18.dp).background(Brush.radialGradient(listOf(color.copy(alpha = 0.6f), Color.Transparent)), CircleShape))
                            Box(Modifier.size(10.dp).background(color, CircleShape))
                        } else {
                            Box(Modifier.size(8.dp).border(1.5.dp, dim, CircleShape))
                        }
                    }
                }
            }
        }
    }

    // Apps under the chart.
    if (apps != null) {
        val listTop = with(density) { (g.target.bottom + 12.dp.toPx()).toDp() }
        val barTop = with(density) { (g.full.height - g.bottom - 18.dp.toPx() - 46.dp.toPx()).toDp() }
        val rowsFit = (((barTop - listTop).value - 8f) / 36f).toInt().coerceIn(1, 4)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = listTop)
                .graphicsLayer { alpha = ui },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                apps.rows == null -> Text(stringResource(R.string.loading), color = dim, fontSize = 12.sp)
                apps.rows.isEmpty() -> Text(apps.empty, color = dim, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3)
                else -> apps.rows.take(rowsFit).forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(icon = row.app.icon, contentDescription = null, size = 28.dp, imageSize = 20.dp, corner = 9.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.app.appName, color = fg, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(
                                Modifier
                                    .padding(top = 4.dp)
                                    .fillMaxWidth(row.frac.coerceIn(0.04f, 1f))
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(accent)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(row.value, color = dim, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }

    if (below != null) {
        val listTop = with(density) { (g.target.bottom + 12.dp.toPx()).toDp() }
        val barTop = with(density) { (g.full.height - g.bottom - 18.dp.toPx() - 46.dp.toPx()).toDp() }
        // Not on a phone held sideways, where the buttons are in its place.
        if (barTop - listTop > 80.dp) below(
            Modifier.align(Alignment.TopCenter).padding(start = 20.dp, end = 20.dp, top = listTop + 6.dp).widthIn(max = 640.dp).graphicsLayer { alpha = ui }
        )
    }

    // Close / more.
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, bottom = with(density) { g.bottom.toDp() } + 18.dp)
            .graphicsLayer { alpha = ui },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        DetailButton("${Fmt.back} " + stringResource(R.string.detail_close), fg, null, g.interactive, onClose)
        if (more != null) DetailButton("$more ${Fmt.onward}", fg, accent, g.interactive, onMore)
    }
}

@Composable
private fun DetailButton(text: String, fg: Color, accent: Color?, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val edge = accent ?: Color(0xFF7F8AA6).copy(alpha = 0.35f)
    Box(
        Modifier
            .clip(shape)
            .background(accent?.copy(alpha = 0.18f) ?: Color(0xFF7F8AA6).copy(alpha = 0.10f))
            .border(1.dp, edge, shape)
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp)
    ) {
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, maxLines = 1)
    }
}

/** The apps in [range], loaded off the main thread; [value] turns one into its right-hand text. */
@Composable
private fun rememberApps(
    range: Pair<Long, Long>?,
    load: RangeAppsLoader,
    empty: String,
    value: (AppUsageItem, List<AppUsageItem>) -> String
): AppRows? {
    if (range == null) return null
    var loaded by remember(range) { mutableStateOf<List<AppUsageItem>?>(null) }
    LaunchedEffect(range) { loaded = load(range.first, range.second) }
    val list = loaded ?: return AppRows(null, empty)
    val max = (list.maxOfOrNull { it.foregroundTimeMs + it.backgroundTimeMs } ?: 1L).coerceAtLeast(1L)
    return AppRows(list.map { AppRow(it, value(it, list), (it.foregroundTimeMs + it.backgroundTimeMs).toFloat() / max) }, empty)
}

private fun activeMs(a: AppUsageItem) = a.foregroundTimeMs + a.backgroundTimeMs

// ------------------------------------------------------------------------------ screen time

/** The 3D bars for one tab of "Ekran süresi örüntüleri" (also the Analytics card's). */
internal class ScreenBars(val items: List<UsageHistoryEntity>, val current: Int, val values: List<Float>, val labels: List<String>, val valueLabels: List<String>)

@Composable
internal fun rememberScreenBars(state: MainUiState.Success, tab: Int): ScreenBars {
    val ctx = LocalContext.current
    val weekLabel = stringResource(R.string.chart_week_n)
    val hoursFormat = stringResource(R.string.fmt_hours_decimal)
    return remember(tab, state.usageHistory, state.hourlyBuckets, weekLabel) {
        val items = getChartDataForPeriod(tab, state.usageHistory, state.hourlyBuckets, weekLabel).takeLast(7)
        // "Saat": the 4-hour block we're in (the later blocks of today haven't happened yet).
        val current = if (tab == 0) Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 4 else items.lastIndex
        val dayIn = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayOut = SimpleDateFormat("EE", Locale.getDefault())
        ScreenBars(
            items = items,
            current = current,
            values = items.mapIndexed { i, it -> if (tab == 0 && i > current) 0f else it.screenOnTimeMs.toFloat() },
            labels = items.map { if (tab == 1) runCatching { dayOut.format(dayIn.parse(it.date)!!) }.getOrDefault(it.date) else it.date },
            valueLabels = items.mapIndexed { i, it ->
                when {
                    tab == 0 && i > current -> ""
                    // Minutes below an hour: "0,1sa" was hard to read, "6dk" isn't.
                    it.screenOnTimeMs < 3600_000L -> Fmt.duration(ctx, it.screenOnTimeMs)
                    else -> hoursFormat.format(it.screenOnTimeMs / 3600_000f)
                }
            }
        )
    }
}

/** The time a bar stands for, to load its apps. */
private fun screenBarRange(tab: Int, index: Int, bars: ScreenBars, history: List<UsageHistoryEntity>): Pair<Long, Long>? {
    val now = System.currentTimeMillis()
    val day = 24 * 3600_000L
    fun startOfDay(c: Calendar) = c.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    val range = when (tab) {
        0 -> {
            val start = startOfDay(Calendar.getInstance()).timeInMillis + index * 4 * 3600_000L
            start to start + 4 * 3600_000L
        }
        1 -> {
            val d = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(bars.items[index].date) }.getOrNull() ?: return null
            val start = startOfDay(Calendar.getInstance().apply { time = d }).timeInMillis
            start to start + day
        }
        2 -> {
            // Same weeks as getChartDataForPeriod: Monday-start, the last 4.
            val c = startOfDay(Calendar.getInstance())
            c.add(Calendar.DAY_OF_YEAR, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7))
            val start = c.timeInMillis - (bars.items.lastIndex - index) * 7 * day
            start to start + 7 * day
        }
        3 -> {
            val keys = history.mapNotNull { it.date.takeIf { d -> d.length >= 7 }?.substring(0, 7) }.distinct().sorted()
            val key = keys.getOrNull(keys.size - bars.items.size + index) ?: return null
            val c = Calendar.getInstance().apply {
                time = SimpleDateFormat("yyyy-MM", Locale.US).parse(key) ?: return null
            }
            val start = startOfDay(c).timeInMillis
            c.add(Calendar.MONTH, 1)
            start to c.timeInMillis
        }
        else -> return null
    }
    if (range.first >= now) return null
    return range.first to minOf(range.second, now)
}

private val SCREEN_YAW = listOf(-32f, -24f, -38f, -28f)

@Composable
private fun BoxScope.ScreenDetail(g: DetailGeometry, state: MainUiState.Success, load: RangeAppsLoader, onClose: () -> Unit, onApps: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val bars = rememberScreenBars(state, tab)
    var selected by remember(tab) { mutableIntStateOf(bars.current.coerceIn(0, (bars.items.size - 1).coerceAtLeast(0))) }
    // A new tab: the floor turns and the bars grow again.
    val rise = remember { Animatable(1f) }
    val yaw = remember { Animatable(SCREEN_YAW[0]) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(tab) {
        if (first) { first = false; return@LaunchedEffect }
        rise.snapTo(0f)
        coroutineScope {
            launch { yaw.animateTo(SCREEN_YAW[tab], tween(620, easing = EaseFly)) }
            rise.animateTo(1f, tween(620, delayMillis = 120, easing = EaseFly))
        }
    }
    val tabs = listOf(R.string.tab_hour, R.string.tab_day, R.string.tab_week, R.string.tab_month).map { stringResource(it) to PulseBlue }
    val peak = bars.values.indices.maxByOrNull { bars.values[it] } ?: 0
    val ctx = LocalContext.current
    val value = bars.items.getOrNull(selected)?.let { if (tab == 0 && selected > bars.current) "—" else Fmt.duration(ctx, it.screenOnTimeMs) } ?: "—"
    val text = if (bars.items.isEmpty()) stringResource(R.string.chart_no_data) else
        stringResource(R.string.chart3d_selected_peak, bars.labels.getOrElse(selected) { "" }, bars.labels.getOrElse(peak) { "" }) + "\n" + stringResource(R.string.chart3d_bar_hint)
    val range = remember(tab, selected, bars) { if (bars.items.isEmpty()) null else screenBarRange(tab, selected, bars, state.usageHistory) }
    val apps = rememberApps(range, load, stringResource(R.string.analytics_range_empty)) { a, _ -> Fmt.duration(ctx, activeMs(a)) }
    DetailFrame(
        g, PulseBlue, stringResource(R.string.analytics_patterns), value, text,
        tabs, tab, { tab = it }, stringResource(R.string.nav_apps), onApps, onClose,
        apps ?: AppRows(emptyList(), stringResource(R.string.analytics_range_empty))
    ) { m ->
        Bars3D(
            values = bars.values, selected = selected, modifier = m,
            labels = bars.labels, valueLabels = bars.valueLabels,
            yaw = yaw.value + g.spin * 22f, rise = rise.value, labelAlpha = g.ui,
            onSelect = if (g.interactive) ({ selected = it }) else null
        )
    }
}

// ------------------------------------------------------------------------------ battery

/** The battery level at [t], read off the line between the logs around it. */
private fun batteryAt(logs: List<BatteryLogEntity>, t: Long): Int? {
    if (logs.isEmpty()) return null
    val before = logs.lastOrNull { it.timestamp <= t }
    val after = logs.firstOrNull { it.timestamp >= t }
    return when {
        before != null && after != null && before.timestamp != after.timestamp -> {
            val f = (t - before.timestamp).toFloat() / (after.timestamp - before.timestamp)
            (before.batteryLevel + (after.batteryLevel - before.batteryLevel) * f).toInt()
        }
        before != null -> before.batteryLevel
        after != null -> after.batteryLevel
        else -> null
    }
}

internal fun thisChargeLogs(state: MainUiState.Success): List<BatteryLogEntity> {
    val since = state.batteryInfo.lastUnpluggedTimeMs
    val all = state.weekBatteryLogs.ifEmpty { state.batteryLogs }
    val part = if (since > 0) all.filter { it.timestamp >= since } else all
    return if (part.size >= 2) part else state.batteryLogs
}

@Composable
private fun BoxScope.BatteryDetail(g: DetailGeometry, state: MainUiState.Success, load: RangeAppsLoader, onClose: () -> Unit, onApps: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var shown by remember { mutableIntStateOf(0) }
    var clearKey by remember { mutableIntStateOf(0) }
    var range by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    // A new tab turns the curve over: edge-on, new data, back again.
    val flip = remember { Animatable(0f) }
    LaunchedEffect(tab) {
        if (tab == shown) return@LaunchedEffect
        flip.animateTo(90f, tween(280, easing = FastOutLinearInEasing))
        shown = tab
        range = null
        clearKey++
        flip.snapTo(-90f)
        flip.animateTo(0f, tween(340, easing = LinearOutSlowInEasing))
    }
    val logs = when (shown) {
        1 -> thisChargeLogs(state)
        2 -> state.weekBatteryLogs.ifEmpty { state.batteryLogs }
        else -> state.batteryLogs
    }
    val tabs = listOf(
        stringResource(R.string.chart3d_tab_24h) to PulseGreen,
        stringResource(R.string.chart3d_tab_this_charge) to PulseAmber,
        stringResource(R.string.chart3d_tab_7d) to PulseViolet
    )
    val r = range
    val accent = if (r != null) PulseCoral else tabs[shown].second
    val longSpan = logs.size >= 2 && logs.last().timestamp - logs.first().timestamp > 26 * 3600_000L
    val fmt = SimpleDateFormat(if (longSpan) "EEE HH:mm" else "HH:mm", Locale.getDefault())
    val eyebrow: String
    val value: String
    val text: String
    if (r != null) {
        val drop = ((batteryAt(logs, r.first) ?: 0) - (batteryAt(logs, r.second) ?: 0)).coerceAtLeast(0)
        eyebrow = fmt.format(Date(r.first)) + " – " + fmt.format(Date(r.second))
        value = stringResource(R.string.chart3d_dropped, Fmt.percent(ctx, drop))
        text = stringResource(R.string.chart3d_range_apps)
    } else if (logs.size >= 2) {
        val hours = (logs.last().timestamp - logs.first().timestamp) / 3600_000.0
        val rate = if (hours > 0) (logs.first().batteryLevel - logs.last().batteryLevel).coerceAtLeast(0) / hours else 0.0
        eyebrow = stringResource(R.string.chart3d_battery_title) + " · " + tabs[shown].first
        value = Fmt.percent(ctx, logs.first().batteryLevel) + " ${Fmt.onward} " + Fmt.percent(ctx, logs.last().batteryLevel)
        text = stringResource(R.string.chart3d_rate, stringResource(R.string.fmt_percent_decimal, rate)) + "\n" + stringResource(R.string.chart3d_curve_hint)
    } else {
        eyebrow = stringResource(R.string.chart3d_battery_title) + " · " + tabs[shown].first
        value = "—"
        text = stringResource(R.string.chart_battery_no_data)
    }
    val shareFormat = stringResource(R.string.analytics_battery_share)
    val apps = rememberApps(r, load, stringResource(R.string.analytics_range_empty)) { a, all ->
        // Each app's estimated part of the measured drop, by how long it was active.
        val drop = ((batteryAt(logs, r!!.first) ?: 0) - (batteryAt(logs, r.second) ?: 0)).coerceAtLeast(0)
        val total = all.sumOf { activeMs(it) }
        if (drop > 0 && total > 0) shareFormat.format(drop * activeMs(a).toDouble() / total) else Fmt.duration(ctx, activeMs(a))
    }
    val ry by animateFloatAsState(if (r != null) -6f else -14f, tween(500), label = "curveTurn")
    DetailFrame(
        g, accent, eyebrow, value, text,
        tabs, tab, { tab = it },
        if (r != null) stringResource(R.string.clear) else stringResource(R.string.nav_apps),
        { if (range != null) { range = null; clearKey++ } else onApps() },
        onClose, apps
    ) { m ->
        val density = LocalDensity.current.density
        // The app's own curve, floating free: turned a little, no card behind it.
        Box(m.graphicsLayer {
            rotationY = lerp(-18f, ry, g.p) + flip.value + g.spin * 14f
            rotationX = lerp(12f, if (r != null) 6f else 10f, g.p)
            cameraDistance = 16f * density
        }) {
            androidx.compose.runtime.key(shown, clearKey) {
                BatteryDrainChart(
                    logs = logs,
                    modifier = Modifier.fillMaxSize(),
                    onRangeSelected = { s, e -> range = s to e },
                    onSelectionCleared = { range = null },
                    interactive = g.interactive,
                    labelAlpha = g.ui,
                    liftSelection = true
                )
            }
        }
    }
}

// ------------------------------------------------------------------------------ charge history

internal const val MAX_PERIODS = 6

/** "Pzt 20:01 → Sal 21:01" / "Sal 23:01 → şu an". */
internal fun formatPeriodRange(period: ChargePeriod): String {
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
    return "${dayTime.format(start)} ${Fmt.onward} $endStr"
}

/** The batteries of the charge-history ring (also the Analytics card's). */
@Composable
internal fun rememberChargeBatteries(periods: List<ChargePeriod>): List<CarouselBattery> {
    val ctx = LocalContext.current
    val thisCharge = stringResource(R.string.chart3d_tab_this_charge)
    return remember(periods, thisCharge) {
        val shown = periods.take(MAX_PERIODS)
        val day = SimpleDateFormat("EEE", Locale.getDefault())
        val dayNum = SimpleDateFormat("d MMM", Locale.getDefault())
        val names = shown.map { if (it.isOngoing) thisCharge else day.format(Date(it.startTime)) }
        shown.mapIndexed { i, p ->
            // Two periods starting on the same weekday: the date tells them apart.
            val name = if (!p.isOngoing && names.count { it == names[i] } > 1) dayNum.format(Date(p.startTime)) else names[i]
            CarouselBattery(
                level = p.endLevel / 100f,
                top = Fmt.percent(ctx, p.usedPct),
                bottom = name,
                color = if (p.isOngoing) PulseAmber else PulseCoral
            )
        }
    }
}

@Composable
private fun BoxScope.ChargesDetail(g: DetailGeometry, state: MainUiState.Success, load: RangeAppsLoader, onClose: () -> Unit, onApps: () -> Unit) {
    val ctx = LocalContext.current
    val periods = state.chargePeriods.take(MAX_PERIODS)
    val batteries = rememberChargeBatteries(state.chargePeriods)
    val n = periods.size
    var sel by remember { mutableIntStateOf(0) }
    val front = remember { Animatable(0f) }
    LaunchedEffect(sel) {
        if (n == 0) return@LaunchedEffect
        // The short way round to the chosen one.
        val cur = front.value
        val k = Math.round((cur - sel) / n.toFloat())
        front.animateTo((sel + k * n).toFloat(), tween(620, easing = EaseFly))
    }
    val period = periods.getOrNull(sel)
    val tabs = batteries.map { it.bottom to it.color }
    val eyebrow: String
    val value: String
    val text: String
    if (period == null) {
        eyebrow = stringResource(R.string.history_title)
        value = "—"
        text = com.example.ui.components.deviceString(R.string.history_empty, R.string.history_empty_tablet)
    } else {
        val dur = Fmt.duration(ctx, period.durationMs)
        val hours = period.durationMs / 3_600_000.0
        val rate = if (hours > 0) period.usedPct / hours else 0.0
        eyebrow = if (period.isOngoing) stringResource(R.string.history_title) else formatPeriodRange(period)
        value = Fmt.percent(ctx, period.usedPct) + " " + stringResource(R.string.history_used)
        text = (if (period.isOngoing) formatPeriodRange(period) + " · " + dur else dur) + "\n" +
            stringResource(
                R.string.history_levels,
                Fmt.percent(ctx, period.startLevel), Fmt.percent(ctx, period.endLevel),
                stringResource(R.string.fmt_percent_decimal, rate)
            ) + "\n" +
            stringResource(R.string.history_on_x, Fmt.duration(ctx, period.screenOnMs)) + " · " +
            stringResource(R.string.history_off_x, Fmt.duration(ctx, period.screenOffMs))
    }
    val range = period?.let { it.startTime to it.endTime }
    val apps = rememberApps(range, load, stringResource(R.string.history_no_apps)) { a, _ -> Fmt.duration(ctx, activeMs(a)) }
    DetailFrame(
        g, period?.let { if (it.isOngoing) PulseAmber else PulseCoral } ?: PulseAmber, eyebrow, value, text,
        tabs, sel, { sel = it }, stringResource(R.string.nav_apps), onApps, onClose, apps
    ) { m ->
        BatteryCarousel3D(
            items = batteries, front = front.value, modifier = m, labelAlpha = g.ui,
            onSelect = if (g.interactive) ({ sel = it }) else null,
            onSwipe = if (g.interactive && n > 0) ({ d -> sel = ((sel + d) % n + n) % n }) else null
        )
    }
}

// ------------------------------------------------------------------------------ usage ratio

/** The ring's segments: on/off (one of them lifted), or today's 4-hour blocks. */
internal fun ratioSegments(state: MainUiState.Success, hours: Boolean, liftOn: Float, liftOff: Float, heightScale: Float, dark: Boolean): List<RingSegment> {
    if (hours) {
        val b = state.hourlyBuckets
        val max = (b.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val peak = b.indices.maxByOrNull { b[it] } ?: -1
        val idle = if (dark) Color(0xFF3B4A6E) else Color(0xFFC3CEEA)
        return b.indices.map { i ->
            RingSegment(i / b.size.toFloat(), (i + 1) / b.size.toFloat(), if (i == peak && b[i] > 0) PulseAqua else idle, (0.05f + 0.45f * b[i] / max) * heightScale, if (i == peak && b[i] > 0) 1f else 0f)
        }
    }
    val total = (state.screenOnTimeMs + state.screenOffTimeMs).toFloat()
    val on = if (total > 0) state.screenOnTimeMs / total else 0f
    return listOf(
        RingSegment(0f, on, PulseBlue, 0.16f * heightScale, liftOn),
        RingSegment(on, 1f, PulsePeriwinkle, 0.16f * heightScale, liftOff)
    )
}

/** The ring turned so the middle of [start]..[end] faces us, a little to the right. */
private fun yawFacing(start: Float, end: Float) = (start + end) / 2f * 360f - 180f + 35f

@Composable
private fun BoxScope.RatioDetail(g: DetailGeometry, state: MainUiState.Success, onClose: () -> Unit, onApps: () -> Unit) {
    val ctx = LocalContext.current
    val dark = isDark()
    var tab by remember { mutableIntStateOf(0) }
    var shown by remember { mutableIntStateOf(0) }
    val total = (state.screenOnTimeMs + state.screenOffTimeMs).toFloat()
    val on = if (total > 0) state.screenOnTimeMs / total else 0f
    val b = state.hourlyBuckets
    val peak = b.indices.maxByOrNull { b[it] } ?: 0
    fun target(t: Int) = when (t) {
        0 -> yawFacing(0f, on)
        1 -> yawFacing(on, 1f)
        else -> yawFacing(peak / b.size.coerceAtLeast(1).toFloat(), (peak + 1) / b.size.coerceAtLeast(1).toFloat())
    }
    val yaw = remember { Animatable(target(0)) }
    val heightScale = remember { Animatable(1f) }
    LaunchedEffect(tab) {
        // The nearest way round to the new angle.
        val to = target(tab).let { t -> t + 360f * Math.round((yaw.value - t) / 360f) }
        coroutineScope {
            launch { yaw.animateTo(to, tween(640, easing = EaseFly)) }
            // Between the on/off ring and the hours ring: flatten, swap, grow again.
            val swap = (tab == 2) != (shown == 2)
            if (swap) heightScale.animateTo(0f, tween(260))
            shown = tab
            if (swap) heightScale.animateTo(1f, tween(380, easing = EaseFly))
        }
    }
    val liftOn by animateFloatAsState(if (shown == 0) 1f else 0f, tween(420), label = "liftOn")
    val liftOff by animateFloatAsState(if (shown == 1) 1f else 0f, tween(420), label = "liftOff")
    val tabs = listOf(
        stringResource(R.string.chart3d_tab_on) to PulseBlue,
        stringResource(R.string.chart3d_tab_off) to PulsePeriwinkle,
        stringResource(R.string.chart3d_tab_hours) to PulseAqua
    )
    val eyebrow: String
    val value: String
    val text: String
    when (tab) {
        0 -> {
            eyebrow = stringResource(R.string.chart3d_screen_on)
            value = stringResource(R.string.fmt_percent_decimal, on * 100.0)
            text = stringResource(R.string.chart3d_since_on, Fmt.duration(ctx, state.screenOnTimeMs)) + "\n" + stringResource(R.string.chart3d_unlocks, state.unlockCount)
        }
        1 -> {
            eyebrow = stringResource(R.string.chart3d_screen_off)
            value = stringResource(R.string.fmt_percent_decimal, (1f - on) * 100.0)
            text = stringResource(R.string.chart3d_since_off, Fmt.duration(ctx, state.screenOffTimeMs))
        }
        else -> {
            eyebrow = stringResource(R.string.chart3d_in_day)
            val any = b.any { it > 0 }
            value = if (any) "%02d:00–%02d:00".format(peak * 4, peak * 4 + 4) else "—"
            text = stringResource(R.string.chart3d_peak_hours) + if (any) "\n" + stringResource(R.string.chart3d_in_block, Fmt.duration(ctx, b[peak])) else ""
        }
    }
    val hourLabels = if (shown == 2) b.indices.map { (it + 0.5f) / b.size to "%02d".format(it * 4) } else emptyList()
    DetailFrame(
        g, tabs[tab].second, eyebrow, value, text, tabs, tab, { tab = it },
        stringResource(R.string.nav_apps), onApps, onClose, null
    ) { m ->
        Ring3D(
            segments = ratioSegments(state, shown == 2, lerp(1f, liftOn, g.p), liftOff * g.p, heightScale.value, dark),
            modifier = m,
            yaw = lerp(-18f, yaw.value, g.p),
            labels = hourLabels,
            labelAlpha = g.ui
        )
    }
}

// ------------------------------------------------------------------------------ charging power

private val PowerBlue = Color(0xFF4FB4F0)

/** This charging (or the last one), the week's chargings, and what the battery gives: each a
 *  ring from its start to its end; a finger on it shows the time and the watts of that moment. */
@Composable
private fun BoxScope.PowerDetail(g: DetailGeometry, state: MainUiState.Success, sample: PowerReading?, startTab: Int, startPick: Float?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val dark = isDark()
    val fg = if (dark) Color(0xFFF1F4FA) else Color(0xFF0E1220)
    val dim = if (dark) Color(0xFFAAB3C8) else Color(0xFF4E5668)
    val now by rememberPowerNow(sample = sample)
    val point = rememberPowerPoint(now, state)
    var tab by remember { mutableIntStateOf(startTab) }
    var opened by remember { mutableStateOf<Long?>(null) } // the start of the charging opened from the list
    var picked by remember { mutableStateOf(startPick) }
    // A new ring comes up from a little smaller.
    val rise = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(tab, opened) {
        if (first) { first = false; return@LaunchedEffect }
        rise.snapTo(0f)
        rise.animateTo(1f, tween(420, easing = EaseFly))
    }
    val live = liveCharge(state, now, point)
    val charges = chargesNow(state, now, live)
    val fromList = charges.firstOrNull { it.start == opened }
    BackHandler(enabled = tab == 1 && fromList != null && g.interactive) { opened = null; picked = null }
    val list = tab == 1 && fromList == null
    val session = when {
        tab == 2 -> liveBattery(state, now, point)
        list -> null
        tab == 1 -> fromList
        else -> charges.firstOrNull()
    }
    val charging = tab != 2
    val accent = if (charging) PulseAmber else PowerBlue
    val tabs = listOf(
        stringResource(if (live != null) R.string.chart3d_tab_this_charge else R.string.power_tab_last) to PulseAmber,
        stringResource(R.string.power_tab_charges) to PulseAmber,
        stringResource(R.string.power_tab_out) to PowerBlue
    )
    val ring = remember(session) { session?.let { PowerRing.of(it) } }
    val pick = picked?.takeIf { ring != null && !(session?.ongoing == true && it >= ring.done - 0.002f) }
    // The moment in the ring's middle: under the finger, or now, or the ending.
    val top = pick?.let { ring?.topNear(it) }
    val time = if (ring == null) 0L else if (pick != null) top?.time ?: ring.time(pick) else ring.session.end
    val at = if (pick != null) top ?: session?.at(time) else session?.points?.last()
    val title = stringResource(if (charging) R.string.power_in else R.string.power_out)
    val hint = stringResource(R.string.power_hint)
    val nowText = stringResource(R.string.history_now)
    val since = session?.let { Fmt.duration(ctx, time - it.start) } ?: ""
    // The last charging is over, but the cable is still in.
    val stillIn = charging && session != null && !session.ongoing && now?.fromCharger == true && session === charges.firstOrNull()
    val eyebrow: String
    val value: String
    val text: String
    when {
        list -> {
            eyebrow = title + " · " + tabs[1].first
            value = stringResource(R.string.chart3d_tab_7d)
            text = stringResource(if (charges.isEmpty()) R.string.power_empty else R.string.power_list_hint)
        }
        session == null -> {
            eyebrow = title
            value = "—"
            text = stringResource(if (charging) R.string.power_empty else R.string.power_empty_out)
        }
        pick != null -> {
            eyebrow = title + " · " + stringResource(R.string.power_selected)
            value = clock(time) + " · " + since
            text = if (session.ongoing) clock(session.start) + " ${Fmt.onward} " + nowText else sessionTimes(session)
        }
        session.ongoing -> {
            eyebrow = title + " · " + stringResource(R.string.power_live)
            value = now?.let { stringResource(PowerWidgets.stateLabel(it.state)) } ?: since
            text = clock(session.start) + " ${Fmt.onward} " + nowText + " · " + since + "\n" + hint
        }
        else -> {
            eyebrow = title + " · " + if (tab == 0) tabs[0].first else clock(session.start)
            val full = stillIn && session.endLevel >= 99
            value = if (full) stringResource(R.string.status_full) else Fmt.duration(ctx, session.durationMs)
            text = sessionTimes(session) + (if (full) " · " + since else "") + "\n" + hint
        }
    }
    val plugged = stringResource(R.string.power_plugged)
    val unplugged = stringResource(R.string.power_unplugged)
    val feet = (if (charging) plugged else unplugged) to when {
        session == null || (session.ongoing && charging) -> ""
        session.ongoing -> nowText
        !charging -> plugged
        session.endLevel >= 99 -> stringResource(R.string.status_full)
        // Still plugged in, but the phone holds the charging (a limit, too warm).
        stillIn -> ""
        else -> unplugged
    }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The list has the whole room between the texts and the buttons.
    val slot = if (list) with(density) { Rect(g.target.left + (if (rtl) 12.dp.toPx() else 0f), g.top + 178.dp.toPx(), g.target.right - (if (rtl) 0f else 12.dp.toPx()), g.full.height - g.bottom - 78.dp.toPx()) } else g.obj
    DetailFrame(
        g, accent, eyebrow, value, text, tabs, tab,
        { tab = it; opened = null; picked = null },
        if (tab == 1 && fromList != null) tabs[1].first else null, { opened = null; picked = null },
        onClose, null, slot,
        below = if (session == null) null else ({ m -> PowerTiles(session, dark, fg, dim, m) })
    ) { m ->
        if (list) PowerList(charges, dark, fg, dim, g.interactive, m.graphicsLayer { alpha = g.ui * rise.value }) { opened = it.start; picked = null }
        else PowerDial(
            ring = ring, picked = pick,
            modifier = m.graphicsLayer { alpha = rise.value; scaleX = 0.92f + 0.08f * rise.value; scaleY = scaleX },
            labelAlpha = g.ui,
            top = session?.let { stringResource(R.string.power_max) + " " + PowerWidgets.roundWatts(it.top.peak) + " · " + clock(it.top.time) } ?: "",
            times = ring?.let { r -> listOf(r.start, r.time(1 / 3f), r.time(2 / 3f), r.end).map { clock(it) } } ?: emptyList(),
            feet = feet,
            value = at?.let { PowerWidgets.watts(it.watts) } ?: "—",
            unit = if (at != null) stringResource(R.string.widgets_kind_power) else stringResource(R.string.power_gap),
            line1 = clock(time),
            line2 = (if (pick == null && session?.ongoing == true) nowText else since) + (at?.let { " · " + Fmt.percent(ctx, it.level) } ?: ""),
            charging = charging,
            // Live: back to now when the finger is lifted. A finished one stays where it was left.
            onPick = if (g.interactive && ring != null) ({ f -> if (f != null || session?.ongoing == true) picked = f }) else null
        )
    }
}
