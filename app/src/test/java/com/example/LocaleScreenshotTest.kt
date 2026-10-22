package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.BatteryLogEntity
import com.example.data.database.UsageHistoryEntity
import com.example.data.model.AppUsageItem
import com.example.data.model.BatteryInfo
import com.example.data.model.ChargePeriod
import com.example.data.model.DeviceIdentity
import com.example.i18n.AppLanguage
import com.example.i18n.L10n
import com.example.ui.screens.AnalyticsChartsContent
import com.example.ui.screens.ChartDetailController
import com.example.ui.screens.ChartDetailHost
import com.example.ui.screens.ChartKind
import androidx.compose.ui.geometry.Rect
import com.example.ui.screens.AppUsageContent
import com.example.ui.screens.DashboardContent
import com.example.ui.screens.SettingsContent
import com.example.ui.screens.WidgetsContent
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.widget.ScreenPulseWidgetProvider
import com.example.notification.NotificationHelper
import com.example.widget.WidgetMetric
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Renders the main screens and every widget in each app language, so text that runs out of
 * its space in a longer language (German, Russian, Hindi…) can be seen without a phone.
 * Images go to build/locale-screens/<lang>/ (CI copies them to dist/screens).
 *
 *   gradle testDebugUnitTest --tests '*LocaleScreenshotTest*'
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w400dp-h3200dp-port-hdpi")
class LocaleScreenshotTest(private val lang: String) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun langs(): List<Array<Any>> = AppLanguage.options.map { it.first }.filter { it.isNotEmpty() }.map { arrayOf<Any>(it) }
    }

    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out get() = "build/locale-screens/$lang"

    @Before
    fun setUp() {
        RuntimeEnvironment.setQualifiers("+$lang")
        Locale.setDefault(Locale.forLanguageTag(lang))
        AppLanguage.set(context, lang)
        L10n.init(context)
        // A long real-world name, like the ones people type in.
        DeviceIdentity.setCustomName(context, "Samsung", "Galaxy S25 Ultra")
    }

    @Test
    fun screens() {
        val state = sampleState()
        var screen by mutableIntStateOf(0)
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    when (screen) {
                        0 -> DashboardContent(state = state, onRefresh = {})
                        1 -> AnalyticsChartsContent(uiState = state, detail = remember { ChartDetailController() })
                        2 -> AppUsageContent(
                            uiState = state,
                            searchQuery = "",
                            sortBy = ScreenPulseViewModel.SortOption.USAGE_TIME,
                            hasNotificationAccess = true,
                            onSearchQuery = {},
                            onSortBy = {}
                        )
                        3 -> SettingsContent(notificationMode = "periodic", onSetNotificationMode = {}, onBack = {})
                        4 -> WidgetsContent(state = state, isDark = true, onBack = {})
                        else -> {
                            // The charts' detail views, opened from a card-sized spot.
                            val detail = remember(screen) { ChartDetailController() }
                            LaunchedEffect(screen) {
                                detail.open(ChartKind.entries[screen - 5], Rect(180f, 300f, 400f, 420f), Rect(190f, 310f, 390f, 390f))
                            }
                            // A phone-sized screen (the window here is very tall, for the long pages).
                            Box(Modifier.size(400.dp, 860.dp).testTag("chartDetail")) {
                                ChartDetailHost(detail, state, loadRangeApps = { _, _ -> state.appUsageList }, onOpenApps = {})
                            }
                        }
                    }
                }
            }
        }
        val names = listOf("1_summary", "2_analytics", "3_apps", "4_settings", "5_widgets", "6_chart_screen", "7_chart_battery", "8_chart_charges", "9_chart_ratio")
        for ((i, name) in names.withIndex()) {
            screen = i
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            (if (i >= 5) compose.onNodeWithTag("chartDetail") else compose.onRoot()).captureRoboImage("$out/$name.png")
        }
    }

    @Test
    fun widgets() {
        val provider = ScreenPulseWidgetProvider()
        val state = sampleState()
        // The phone still the 3D showcase saves (Showcase.snapshot), as on a phone that has
        // opened the app once: the large widgets and the notification show it.
        javaClass.classLoader!!.getResourceAsStream("phone_snapshot.png")!!.use { input ->
            ScreenPulseWidgetProvider.phoneImageFile(context, light = false).outputStream().use { input.copyTo(it) }
        }
        val metrics = listOf(
            WidgetMetric(L10n.s(context, R.string.metric_est_cycles), L10n.s(context, R.string.wm_cycles_short), "~214"),
            WidgetMetric(L10n.s(context, R.string.wm_plugs), L10n.s(context, R.string.wm_plugs_short), "388")
        )
        // Typical launcher cell: ~80 x 92 dp.
        val sizes = listOf(
            R.layout.widget_2x1 to (2 to 1), R.layout.widget_4x1 to (4 to 1), R.layout.widget_2x2 to (2 to 2),
            R.layout.widget_4x2 to (4 to 2), R.layout.widget_1x4 to (1 to 4), R.layout.widget_2x4 to (2 to 4),
            R.layout.widget_4x4 to (4 to 4)
        )
        val density = context.resources.displayMetrics.density
        for (dark in listOf(true, false)) for ((layout, cells) in sizes) {
            val views = provider.populateWidgetViews(
                context = context,
                targetLayoutResId = layout,
                batteryInfo = state.batteryInfo,
                identity = DeviceIdentity.resolve(context),
                screenOnMs = 3 * 3_600_000L + 25 * 60_000L,
                screenOffMs = 9 * 3_600_000L + 40 * 60_000L,
                timeSinceChargeMs = 13 * 3_600_000L + 5 * 60_000L,
                metric = metrics[0],
                allMetrics = metrics,
                isDark = dark
            )
            val host = FrameLayout(context)
            val view: View = views.apply(context, host)
            val w = (cells.first * 80 * density).toInt()
            val h = (cells.second * 92 * density).toInt()
            host.addView(view, ViewGroup.LayoutParams(w, h))
            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            host.layout(0, 0, w, h)
            // Drawn by hand: a view that was never attached to a window can't be captured.
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(if (dark) 0xFF2B3A4F.toInt() else 0xFFB9C7DA.toInt()) // wallpaper
            host.draw(canvas)
            val name = context.resources.getResourceEntryName(layout)
            bitmap.captureRoboImage("$out/widgets/${name}_${if (dark) "dark" else "light"}.png")
        }

        // The lock-screen notification's content, collapsed and expanded, on a notification-ish card.
        val looks = listOf(NotificationHelper.Style.WIDE, NotificationHelper.Style.PHONE, NotificationHelper.Style.LARGE).flatMap { style ->
            val (collapsed, expanded) = NotificationHelper.contentViews(
                context, state.batteryInfo, state.screenOnTimeMs, state.screenOffTimeMs, state.timeSinceLastChargeMs, style
            )!!
            listOf("notification_${style}_collapsed" to collapsed, "notification_${style}_expanded" to expanded)
        }
        for ((name, views) in looks) {
            val host = FrameLayout(context).apply {
                setBackgroundColor(0xFFF3F3F7.toInt())
                setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
            }
            host.addView(views.apply(context, host), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val w = (360 * density).toInt()
            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            host.layout(0, 0, w, host.measuredHeight)
            val bitmap = Bitmap.createBitmap(w, host.measuredHeight, Bitmap.Config.ARGB_8888)
            host.draw(Canvas(bitmap))
            bitmap.captureRoboImage("$out/widgets/$name.png")
        }
    }

    private fun sampleState(): MainUiState.Success {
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
