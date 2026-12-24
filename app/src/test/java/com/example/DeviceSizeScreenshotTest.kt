package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DeviceIdentity
import com.example.i18n.AppLanguage
import com.example.i18n.L10n
import com.example.ui.screens.AnalyticsChartsContent
import com.example.ui.screens.AppUsageContent
import com.example.ui.screens.DashboardContent
import com.example.ui.screens.SettingsContent
import com.example.ui.screens.WidgetsContent
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.widget.ScreenPulseWidgetProvider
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
 * Renders every screen at the sizes of real phones, foldables and tablets (portrait and
 * landscape), so a layout that only works on a phone shows up without a tablet at hand.
 * Each screen is drawn twice: what fits on the screen at once (`<screen>.png`) and the
 * whole page (`<screen>_full.png`). Widgets are drawn at phone and tablet launcher cells.
 * Images go to build/device-screens/<device>/ (CI copies them to dist/devices).
 *
 *   gradle testDebugUnitTest --tests '*DeviceSizeScreenshotTest*'
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// One window big enough for the largest device; each device is a box of its own size in it.
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w1500dp-h3300dp-port-hdpi")
class DeviceSizeScreenshotTest(
    private val device: String,
    private val widthDp: Int,
    private val heightDp: Int,
    private val lang: String,
    private val fontScale: Float
) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun devices(): List<Array<Any>> = listOf(
            arrayOf<Any>("phone_small", 360, 640, "en", 1f),
            arrayOf<Any>("phone", 411, 891, "en", 1f),
            arrayOf<Any>("phone_font130", 411, 891, "en", 1.3f),
            arrayOf<Any>("phone_land", 891, 411, "en", 1f),
            arrayOf<Any>("fold_open", 673, 841, "en", 1f),
            arrayOf<Any>("tablet7", 600, 960, "en", 1f),
            arrayOf<Any>("tablet7_land", 960, 600, "en", 1f),
            arrayOf<Any>("tablet10", 800, 1280, "en", 1f),
            arrayOf<Any>("tablet10_tr", 800, 1280, "tr", 1f),
            arrayOf<Any>("tablet10_ar", 800, 1280, "ar", 1f),
            arrayOf<Any>("tablet10_land", 1280, 800, "en", 1f),
            arrayOf<Any>("tablet10_land_de", 1280, 800, "de", 1f),
            arrayOf<Any>("tablet11", 834, 1194, "en", 1f),
            arrayOf<Any>("tablet11_land", 1194, 834, "en", 1f),
            arrayOf<Any>("tablet13_land", 1440, 960, "en", 1f)
        )

        private const val FULL_H = 3200
        private val SAMPLE_POWER = com.example.data.battery.PowerReading(com.example.data.battery.PowerReading.State.SUPER_FAST, 30.6f, 7.33f, 4.18f, 58)
    }

    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out get() = "build/device-screens/$device"

    @Before
    fun setUp() {
        RuntimeEnvironment.setQualifiers("+$lang")
        Locale.setDefault(Locale.forLanguageTag(lang))
        AppLanguage.set(context, lang)
        L10n.init(context)
        // Tablets show a tablet in the home card; phones and the foldable a phone.
        val tablet = device.startsWith("tablet")
        com.example.ui.components.TabletOverride.value = tablet
        if (tablet) DeviceIdentity.setCustomName(context, "Samsung", "Galaxy Tab S9")
        else DeviceIdentity.setCustomName(context, "Samsung", "Galaxy S25 Ultra")
    }

    @org.junit.After
    fun tearDown() {
        com.example.ui.components.TabletOverride.value = null
    }

    @Test
    fun screens() {
        val state = SampleData.state(context)
        var screen by mutableIntStateOf(0)
        var full by mutableIntStateOf(0)
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                MyApplicationTheme(darkTheme = true) {
                    Box(Modifier.requiredSize(widthDp.dp, (if (full == 1) FULL_H else heightDp).dp).testTag("device")) {
                        when (screen) {
                            0 -> DashboardContent(state = state, onRefresh = {})
                            1 -> AnalyticsChartsContent(uiState = state, detail = androidx.compose.runtime.remember { com.example.ui.screens.ChartDetailController() }, samplePower = SAMPLE_POWER)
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
        }
        for ((i, name) in listOf("1_summary", "2_analytics", "3_apps", "4_settings", "5_widgets").withIndex()) {
            for (f in 0..1) {
                screen = i
                full = f
                compose.mainClock.advanceTimeBy(3_000)
                compose.waitForIdle()
                compose.onNodeWithTag("device").captureRoboImage("$out/$name${if (f == 1) "_full" else ""}.png")
            }
        }
    }

    /** Widgets at the cell sizes of a phone and of tablet launchers (portrait and landscape). */
    @Test
    fun widgets() {
        if (device != "tablet10") return // the same for every device: drawn once
        val provider = ScreenPulseWidgetProvider()
        val state = SampleData.state(context)
        val sizes = listOf(
            R.layout.widget_2x1 to (2 to 1), R.layout.widget_4x1 to (4 to 1), R.layout.widget_2x2 to (2 to 2),
            R.layout.widget_4x2 to (4 to 2), R.layout.widget_1x4 to (1 to 4), R.layout.widget_2x4 to (2 to 4),
            R.layout.widget_4x4 to (4 to 4)
        )
        // Launcher cell (dp): phone, tablet portrait, tablet landscape (wide, short).
        val cells = listOf("phone" to (80 to 92), "tablet_port" to (124 to 132), "tablet_land" to (160 to 104))
        val density = context.resources.displayMetrics.density
        for ((cellName, cell) in cells) for ((layout, span) in sizes + com.example.widget.PowerWidgets.sizes.map { (_, layout) ->
            layout to context.resources.getResourceEntryName(layout).takeLast(3).split("x").let { it[0].toInt() to it[1].toInt() }
        }) {
            val views = if (com.example.widget.PowerWidgets.isPower(layout)) com.example.widget.PowerWidgets.views(
                context, layout, com.example.data.battery.PowerReading(com.example.data.battery.PowerReading.State.FAST, 18.1f, 4.2f, 4.31f, 75), state.batteryInfo,
                3 * 3_600_000L + 25 * 60_000L, 2 * 3_600_000L, true, span.first * cell.first, span.second * cell.second
            ) else provider.populateWidgetViews(
                context = context,
                targetLayoutResId = layout,
                batteryInfo = state.batteryInfo,
                screenOnMs = 3 * 3_600_000L + 25 * 60_000L,
                screenOffMs = 9 * 3_600_000L + 40 * 60_000L,
                isDark = true,
                identity = com.example.data.model.DeviceIdentity(
                    "vivo", "Pad3 Pro", com.example.data.model.DeviceIdentity.Family.VIVO, "Android 16"
                )
            )
            val host = FrameLayout(context)
            val view: View = views.apply(context, host)
            val w = (span.first * cell.first * density).toInt()
            val h = (span.second * cell.second * density).toInt()
            host.addView(view, ViewGroup.LayoutParams(w, h))
            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            host.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF2B3A4F.toInt())
            host.draw(canvas)
            val name = context.resources.getResourceEntryName(layout)
            bitmap.captureRoboImage("build/device-screens/widgets/$cellName/$name.png")
        }
        // The lock-screen notification on a tablet (a tablet in it), day and night, floating
        // and still (Honor / Huawei).
        for (night in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")
            for (play in listOf(true, false)) {
                ScreenPulseWidgetProvider.framesPlayOverride = play
                try {
                    for (style in listOf(com.example.notification.NotificationHelper.Style.PHONE, com.example.notification.NotificationHelper.Style.LARGE)) {
                        val (collapsed, expanded) = com.example.notification.NotificationHelper.contentViews(
                            context, state.screenOnTimeMs, state.screenOffTimeMs, style
                        )!!
                        for ((part, views) in listOf("collapsed" to collapsed, "expanded" to expanded)) {
                            val host = FrameLayout(context).apply {
                                setBackgroundColor(if (night) 0xFF2A2B30.toInt() else 0xFFF3F3F7.toInt())
                                setPadding((16 * density).toInt(), (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
                            }
                            host.addView(views.apply(context, host), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                            val w = (360 * density).toInt()
                            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                            host.layout(0, 0, w, host.measuredHeight)
                            val bitmap = Bitmap.createBitmap(w, host.measuredHeight, Bitmap.Config.ARGB_8888)
                            host.draw(Canvas(bitmap))
                            val tag = (if (play) "" else "_still") + (if (night) "_night" else "")
                            bitmap.captureRoboImage("build/device-screens/widgets/notification/${style}_$part$tag.png")
                        }
                    }
                } finally {
                    ScreenPulseWidgetProvider.framesPlayOverride = null
                }
            }
        }
        RuntimeEnvironment.setQualifiers("+notnight")
    }
}
