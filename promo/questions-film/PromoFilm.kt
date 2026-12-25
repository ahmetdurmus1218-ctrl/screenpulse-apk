package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.AnimationDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.battery.PowerReading
import com.example.data.model.DeviceIdentity
import com.example.i18n.AppLanguage
import com.example.i18n.L10n
import com.example.notification.NotificationHelper
import com.example.ui.screens.AnalyticsChartsContent
import com.example.ui.screens.ChartDetailController
import com.example.ui.screens.ChartDetailHost
import com.example.ui.screens.ChartKind
import com.example.ui.screens.DashboardContent
import com.example.ui.theme.MyApplicationTheme
import com.example.widget.PowerLook
import com.example.widget.PowerWidgets
import com.example.widget.ScreenPulseWidgetProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * The questions film's pictures, drawn by the app itself at a phone's full sharpness (1080 wide) with
 * the screenshot tests' sample numbers. Not part of the app's tests: see README.md for the run.
 * PROMO_OUT: where they go. PROMO_FRAMES: how many of each moving picture (30 per second).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w400dp-h868dp-port-432dpi")
class PromoFilm {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out = System.getenv("PROMO_OUT") ?: "build/promo"
    private val frames = (System.getenv("PROMO_FRAMES") ?: "135").toInt()
    private val charging = PowerReading(PowerReading.State.SUPER_FAST, 44.3f, 10.28f, 4.31f, 75)

    @Before fun setUp() {
        val lang = System.getenv("PROMO_LANG") ?: "tr"
        RuntimeEnvironment.setQualifiers("+$lang")
        // the film's evening: 20:05 on the phone, unplugged at 7 in the morning
        val utc = (System.currentTimeMillis() / 60_000L % 1440).toInt()
        val shift = ((20 * 60 + 5 - utc + 720 + 1440) % 1440) - 720
        java.util.TimeZone.setDefault(java.util.SimpleTimeZone(shift * 60_000, "film"))
        Locale.setDefault(Locale.forLanguageTag(lang))
        AppLanguage.set(context, lang)
        L10n.init(context)
        DeviceIdentity.setCustomName(context, "vivo", "X300")
    }

    private fun path(name: String) = "$out/$name".also { File(it).parentFile?.mkdirs() }
    private fun save(b: Bitmap, name: String) = File(path(name)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The day of the film: charged overnight, unplugged at 7 in the morning, 28 % at 20:05, most of it gone over lunch. */
    private fun day(): com.example.ui.viewmodel.MainUiState.Success {
        val s = SampleData.state(context)
        val now = System.currentTimeMillis(); val h = 3_600_000.0
        val way = listOf(24.0 to 31, 21.0 to 18, 19.0 to 100, 13.0 to 100, 11.0 to 94, 8.6 to 88, 5.6 to 50, 3.0 to 43, 1.4 to 31, 0.0 to 28)
        val logs = (96 downTo 0).map { q ->
            val ago = q / 4.0
            val k = way.zipWithNext().first { (x, y) -> ago <= x.first && ago >= y.first }
            val pct = k.first.second + (k.second.second - k.first.second) * (k.first.first - ago) / (k.first.first - k.second.first)
            com.example.data.database.BatteryLogEntity(now - (ago * h).toLong(), Math.round(pct).toInt(), ago < 21.0 && ago > 13.0)
        }
        val minutes = listOf(92L, 49L, 30L, 22L, 12L) // 3 h 25 min together
        return s.copy(
            batteryInfo = s.batteryInfo.copy(percentage = 28, batteryUsedSinceCharge = 72),
            chargePeriods = s.chargePeriods.mapIndexed { i, p -> if (i == 0) p.copy(endLevel = 28) else p },
            appUsageList = s.appUsageList.mapIndexed { i, a ->
                val ms = minutes[i] * 60_000L
                a.copy(screenTimeSinceChargeMs = ms, todayUsageMs = ms, foregroundTimeMs = ms, percentageOfTotal = minutes[i] / 2.05)
            },
            batteryLogs = logs, weekBatteryLogs = logs
        )
    }

    private fun shoot(name: String, i: Int) = compose.onRoot().captureRoboImage(path("$name/%04d.png".format(Locale.ROOT, i)))

    private fun page(content: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        MyApplicationTheme(darkTheme = true) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 34.dp)) { content() }
        }
    }

    @Test @Config(qualifiers = "w400dp-h2300dp-port-432dpi")
    fun home() {
        page { DashboardContent(state = day(), onRefresh = {}) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage(path("home.png"))
    }

    @Test fun apps() {
        page {
            com.example.ui.screens.AppUsageContent(uiState = day(), searchQuery = "", sortBy = com.example.ui.viewmodel.ScreenPulseViewModel.SortOption.USAGE_TIME,
                hasNotificationAccess = true, onSearchQuery = {}, onSortBy = {})
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage(path("apps.png"))
    }

    private fun detail(kind: ChartKind, state: com.example.ui.viewmodel.MainUiState.Success = day()) {
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                val detail = remember { ChartDetailController() }
                LaunchedEffect(Unit) { detail.open(kind, Rect(180f, 300f, 400f, 420f), Rect(190f, 310f, 390f, 390f)) }
                Box(Modifier.fillMaxSize()) { ChartDetailHost(detail, state, loadRangeApps = { _, _ -> state.appUsageList }, onOpenApps = {}, samplePower = charging) }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
    }

    /** The battery curve, a finger drawn over a part of the day. */
    @Test fun curve() {
        detail(ChartKind.entries[1])
        val d = context.resources.displayMetrics.density
        compose.onRoot().performTouchInput { down(Offset(365f * d, 406f * d)); up() } // "this charge"
        compose.mainClock.advanceTimeBy(1_500)
        shoot("curve", 0)
        for (i in 0 until 75) {
            val u = i / 74f; val e = u * u * (3 - 2 * u)
            val p = Offset((112f + 78f * e) * d, 400f * d)
            compose.onRoot().performTouchInput { if (i == 0) down(p) else moveTo(p) }
            compose.mainClock.advanceTimeBy(33)
            shoot("curve", i + 1)
        }
        compose.onRoot().performTouchInput { up() }
        for (i in 76 until 90) { compose.mainClock.advanceTimeBy(33); shoot("curve", i) }
    }

    /** The curve as it stands after lunch, at 14:30 (the day's film must not know the evening yet). */
    @Test fun curveNoon() {
        val zone = java.util.TimeZone.getDefault().rawOffset - (5 * 60 + 35) * 60_000
        java.util.TimeZone.setDefault(java.util.SimpleTimeZone(zone, "noon"))
        val s = day(); val back = (5 * 60 + 35) * 60_000L; val now = System.currentTimeMillis()
        val logs = s.batteryLogs.map { it.copy(timestamp = it.timestamp + back) }.filter { it.timestamp <= now }
        detail(ChartKind.entries[1], s.copy(
            batteryInfo = s.batteryInfo.copy(percentage = 50, batteryUsedSinceCharge = 50, lastUnpluggedTimeMs = s.batteryInfo.lastUnpluggedTimeMs!! + back),
            timeSinceLastChargeMs = s.timeSinceLastChargeMs - back,
            chargePeriods = s.chargePeriods.mapIndexed { i, p -> if (i == 0) p.copy(startTime = p.startTime + back, endLevel = 50) else p.copy(startTime = p.startTime + back, endTime = p.endTime + back) },
            batteryLogs = logs, weekBatteryLogs = logs))
        val d = context.resources.displayMetrics.density
        compose.onRoot().performTouchInput { down(Offset(365f * d, 406f * d)); up() }
        compose.mainClock.advanceTimeBy(1_500)
        shoot("noon", 0)
        for (i in 0 until 75) {
            val u = i / 74f; val e = u * u * (3 - 2 * u)
            val p = Offset((187f + 108f * e) * d, 400f * d)
            compose.onRoot().performTouchInput { if (i == 0) down(p) else moveTo(p) }
            compose.mainClock.advanceTimeBy(33)
            shoot("noon", i + 1)
        }
    }

    /** The charging power ring: a finger goes along it, from the plugging in to now and half way back. */
    @Test fun ring() {
        val state = day()
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                val detail = remember { ChartDetailController() }
                LaunchedEffect(Unit) { detail.open(ChartKind.POWER, Rect(180f, 300f, 400f, 420f), Rect(190f, 310f, 390f, 390f)) }
                Box(Modifier.fillMaxSize()) {
                    ChartDetailHost(detail, state, loadRangeApps = { _, _ -> emptyList() }, onOpenApps = {}, samplePower = charging, startTab = 0, startPick = null)
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage(path("ring/0000.png"))
        val d = context.resources.displayMetrics.density
        val cx = 148f * d; val cy = 437f * d; val r = 118f * d
        fun at(deg: Double) = Offset((cx + r * Math.cos(Math.toRadians(deg))).toFloat(), (cy + r * Math.sin(Math.toRadians(deg))).toFloat())
        val from = 142.0; val to = 272.0 // short of "now", where the ring would go back to live
        for (i in 0 until frames) {
            val u = i / (frames - 1.0)
            val go = if (u < 0.7) u / 0.7 else 1 - (u - 0.7) / 0.3 * 0.45
            val eased = go * go * (3 - 2 * go)
            val p = at(from + (to - from) * eased)
            compose.onRoot().performTouchInput { if (i == 0) down(p) else moveTo(p) }
            compose.mainClock.advanceTimeBy(33)
            compose.onRoot().captureRoboImage(path("ring/%04d.png".format(Locale.ROOT, i + 1)))
        }
    }

    @Test @Config(qualifiers = "w400dp-h2300dp-port-432dpi")
    fun analytics() {
        page { AnalyticsChartsContent(uiState = day(), detail = remember { ChartDetailController() }, samplePower = charging) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage(path("analytics.png"))
    }

    /** The widgets page, its four Watt looks picked one after the other. */
    @Test fun gallery() {
        var look by androidx.compose.runtime.mutableStateOf(PowerLook.RING)
        page { com.example.ui.screens.WidgetsContent(state = day(), isDark = true, onBack = {}, startWithPower = true, samplePower = charging, look = look, onLook = { look = it }) }
        compose.mainClock.advanceTimeBy(2_000)
        shoot("gallery", 0)
        var n = 1
        for (l in listOf(PowerLook.WAVE, PowerLook.BOLT, PowerLook.FILL)) {
            look = l
            repeat(10) { compose.mainClock.advanceTimeBy(33); shoot("gallery", n++) }
        }
    }

    /** The notification and the large widget as they stood at other times of the day (the day's film). */
    @Test fun dayCards() {
        RuntimeEnvironment.setQualifiers("+night")
        for (min in listOf(0L, 18L, 65L, 148L, 205L)) {
            val on = min * 60_000L; val off = min * 3 * 60_000L
            val d = context.resources.displayMetrics.density
            val note = NotificationHelper.contentViews(context, on, off, NotificationHelper.Style.PHONE)!!.second
            val widget = ScreenPulseWidgetProvider().populateWidgetViews(
                context = context, targetLayoutResId = R.layout.widget_4x2, batteryInfo = day().batteryInfo,
                screenOnMs = on, screenOffMs = off, isDark = true, widthDp = 320, heightDp = 0,
                identity = DeviceIdentity("vivo", "X300", DeviceIdentity.Family.GENERIC, "Android 16")
            )
            for ((name, views, size) in listOf(Triple("note", note, 360 to null), Triple("widget", widget, 320 to 184))) {
                val pad = if (name == "note") (14 * d).toInt() else 0
                val host = FrameLayout(context).apply { if (name == "note") setBackgroundColor(0xFF1B1F2E.toInt()); setPadding(pad, pad, pad, pad) }
                val h = size.second?.let { (it * d).toInt() }
                host.addView(views.apply(context, host), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h ?: ViewGroup.LayoutParams.WRAP_CONTENT))
                val w = (size.first * d).toInt()
                host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), if (h == null) View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED) else View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                host.layout(0, 0, w, host.measuredHeight)
                val b = Bitmap.createBitmap(w, host.measuredHeight, Bitmap.Config.ARGB_8888)
                host.draw(Canvas(b))
                val f = File(out, "day/${name}_$min.png"); f.parentFile?.mkdirs()
                f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
