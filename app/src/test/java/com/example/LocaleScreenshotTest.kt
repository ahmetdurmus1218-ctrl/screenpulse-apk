package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import com.example.ui.screens.AppUsageContent
import com.example.ui.screens.DashboardContent
import com.example.ui.screens.SettingsContent
import com.example.ui.screens.WidgetsContent
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.widget.ScreenPulseWidgetProvider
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
                        1 -> AnalyticsChartsContent(uiState = state, loadRangeApps = { _, _ -> state.appUsageList })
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
                    }
                }
            }
        }
        for ((i, name) in listOf("1_summary", "2_analytics", "3_apps", "4_settings", "5_widgets").withIndex()) {
            screen = i
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$out/$name.png")
        }
    }

    @Test
    fun widgets() {
        val provider = ScreenPulseWidgetProvider()
        val state = sampleState()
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
    }

    private fun sampleState() = SampleData.state(context)
}
