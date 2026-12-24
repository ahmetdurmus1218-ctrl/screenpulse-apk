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
import com.example.data.battery.PowerReading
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
import com.example.ui.components.breaksAWord
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.widget.PowerWidgets
import com.example.widget.ScreenPulseWidgetProvider
import com.example.notification.NotificationHelper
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
                        1 -> AnalyticsChartsContent(uiState = state, detail = remember { ChartDetailController() }, samplePower = samplePower(true))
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
                        9 -> WidgetsContent(state = state, isDark = true, onBack = {}, startWithPower = true, samplePower = samplePower(true))
                        in 10..14 -> {
                            // The watts: charging, a finger on the ring, the list, on battery, just full with the cable in.
                            val detail = remember(screen) { ChartDetailController() }
                            LaunchedEffect(screen) {
                                detail.open(ChartKind.POWER, Rect(180f, 300f, 400f, 420f), Rect(190f, 310f, 390f, 390f))
                            }
                            Box(Modifier.size(400.dp, 860.dp).testTag("chartDetail")) {
                                androidx.compose.runtime.key(screen) {
                                    ChartDetailHost(
                                        detail, if (screen == 14) justFull(state) else state, loadRangeApps = { _, _ -> emptyList() }, onOpenApps = {},
                                        samplePower = if (screen == 14) PowerReading(PowerReading.State.FULL, 0.4f, 0.09f, 4.45f, 100) else samplePower(screen != 13),
                                        startTab = if (screen == 14) 0 else (screen - 11).coerceAtLeast(0), startPick = if (screen == 11) 0.2f else null
                                    )
                                }
                            }
                        }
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
        val names = listOf("1_summary", "2_analytics", "3_apps", "4_settings", "5_widgets", "6_chart_screen", "7_chart_battery", "8_chart_charges", "9_chart_ratio", "10_widgets_watt", "11_watt_live", "12_watt_moment", "13_watt_charges", "14_watt_battery", "15_watt_full")
        for ((i, name) in names.withIndex()) {
            screen = i
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            findCutComposeTexts(name)
            (if (i in 5..8 || i >= 10) compose.onNodeWithTag("chartDetail") else compose.onRoot()).captureRoboImage("$out/$name.png")
        }
        reportCutTexts("cut_screens.txt")
    }

    /** Every text of the page now shown: cut, shortened with "…" or broken inside a word. */
    private fun findCutComposeTexts(page: String) {
        val texts = androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)
        compose.onAllNodes(texts, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val found = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(found)
            val layout = found.firstOrNull() ?: return@forEach
            val why = mutableListOf<String>()
            if (layout.size.width < 10 * node.layoutInfo.density.density) return@forEach // no room by design (the strip's tiny ring)
            if (layout.multiParagraph.didExceedMaxLines) why += "lines missing"
            if ((0 until layout.lineCount).any { layout.isLineEllipsized(it) }) why += "ellipsis"
            if (layout.breaksAWord()) why += "word broken"
            if (why.isNotEmpty()) cut += "$page: \"${layout.layoutInput.text.text.replace("\n", " / ")}\" (${why.joinToString()})"
        }
    }

    /** The battery is full, but the page's data still has the charging as going on. */
    private fun justFull(state: com.example.ui.viewmodel.MainUiState.Success): com.example.ui.viewmodel.MainUiState.Success {
        val s = state.charges.first()
        val points = s.points.dropLast(1) + s.points.last().copy(watts = 4.1f, peak = 4.1f, level = 100)
        return state.copy(charges = listOf(com.example.data.battery.PowerSession(true, points, true)) + state.charges.drop(1))
    }

    private fun samplePower(charging: Boolean) = if (charging) {
        PowerReading(PowerReading.State.SUPER_FAST, 44.3f, 10.28f, 4.31f, 75)
    } else {
        PowerReading(PowerReading.State.BATTERY, 2.4f, 0.61f, 3.92f, 75)
    }

    /** Texts that don't fully show in some widget: "<widget>: <text> (why)". */
    private val cut = mutableListOf<String>()

    private fun findCutTexts(host: ViewGroup, label: String) {
        fun visit(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is ViewGroup) for (i in 0 until v.childCount) visit(v.getChildAt(i))
            if (v !is android.widget.TextView || v.text.isEmpty()) return
            val layout = v.layout ?: return
            val shownLines = minOf(layout.lineCount, v.maxLines)
            val why = mutableListOf<String>()
            if (layout.getLineEnd(shownLines - 1) < v.text.length) why += "lines missing"
            if ((0 until shownLines).any { layout.getEllipsisCount(it) > 0 }) why += "ellipsis"
            // A line ending inside a word (Chinese, Japanese and Korean may break anywhere).
            if (lang !in setOf("zh", "ja", "ko")) for (i in 0 until shownLines - 1) {
                val end = layout.getLineEnd(i)
                if (end in 1 until v.text.length && !v.text[end - 1].isWhitespace() && v.text[end - 1] != '-') why += "word broken"
            }
            // The text's own box against every parent's.
            var top = v.top + v.paddingTop + layout.getLineTop(0)
            var bottom = v.top + v.paddingTop + layout.getLineBottom(shownLines - 1)
            var left = v.left
            var right = v.right
            var parent = v.parent as? ViewGroup
            while (parent != null) {
                if (top < -1 || bottom > parent.height + 1 || left < -1 || right > parent.width + 1) { why += "outside its box"; break }
                top += parent.top; bottom += parent.top; left += parent.left; right += parent.left
                parent = parent.parent as? ViewGroup
            }
            if (why.isNotEmpty()) cut += "$label: \"${v.text.toString().replace("\n", " / ")}\" (${why.distinct().joinToString()})"
        }
        visit(host)
        // The lightning in the corner: no text may run into it (its picture has a fifth of air on each side).
        fun box(v: View): android.graphics.Rect {
            val r = android.graphics.Rect(0, 0, v.width, v.height)
            host.offsetDescendantRectToMyCoords(v, r)
            return r
        }
        val neon = host.findViewById<View>(R.id.power_neon_box)?.takeIf { it.visibility == View.VISIBLE }?.let { v ->
            box(v).apply { left += v.paddingLeft; top += v.paddingTop; right -= v.paddingRight; bottom -= v.paddingBottom }
        } ?: return
        neon.inset(neon.width() / 5, neon.height() / 10)
        for (id in listOf(R.id.power_value, R.id.power_state, R.id.power_extra)) {
            val v = host.findViewById<android.widget.TextView>(id)?.takeIf { it.visibility == View.VISIBLE } ?: continue
            val layout = v.layout ?: continue
            val at = box(v)
            if ((0 until layout.lineCount).any {
                android.graphics.Rect(
                    at.left + v.paddingLeft + layout.getLineLeft(it).toInt(), at.top + layout.getLineTop(it),
                    at.left + v.paddingLeft + layout.getLineRight(it).toInt(), at.top + layout.getLineBottom(it)
                ).intersect(neon)
            }) cut += "$label: \"${v.text}\" (on the lightning)"
        }
    }

    private fun reportCutTexts(file: String) {
        java.io.File("$out/$file").apply { parentFile?.mkdirs() }.writeText(cut.joinToString("\n"))
        org.junit.Assert.assertTrue("Cut texts in $lang:\n" + cut.joinToString("\n"), cut.isEmpty())
    }

    /** Drawn by hand: a view that was never attached to a window can't be captured. */
    private fun drawWidget(views: android.widget.RemoteViews, widthDp: Int, heightDp: Int, dark: Boolean, label: String, then: android.widget.RemoteViews? = null): Bitmap {
        val density = context.resources.displayMetrics.density
        val host = FrameLayout(context)
        val view: View = views.apply(context, host)
        then?.reapply(context, view)
        val w = (widthDp * density).toInt()
        val h = (heightDp * density).toInt()
        host.addView(view, ViewGroup.LayoutParams(w, h))
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, w, h)
        findCutTexts(host, label)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (dark) 0xFF2B3A4F.toInt() else 0xFFB9C7DA.toInt()) // wallpaper
        host.draw(canvas)
        return bitmap
    }

    /** The Watt widgets: charging, on battery (sent on top, as between two full refreshes), with
     *  no reading, and in a launcher's narrow, short cells. */
    @Test
    fun powerWidgets() {
        val on = 3 * 3_600_000L + 25 * 60_000L
        val off = 2 * 3_600_000L
        // The light and the narrow ones: on a phone without a count of its own.
        val counted = sampleState().batteryInfo
        val estimated = counted.copy(hardwareCycleCount = 0, cycleCount = 1214)
        for (look in com.example.widget.PowerLook.entries) for ((_, layout) in PowerWidgets.sizes) {
            val cells = context.resources.getResourceEntryName(layout).takeLast(3)
            val name = "watt_${look.key}_$cells"
            val (columns, rows) = cells.split("x").map { it.toInt() }
            fun draw(kind: String, dark: Boolean, reading: PowerReading, cellW: Int = 80, cellH: Int = 92, then: PowerReading? = null, battery: com.example.data.model.BatteryInfo = if (dark && cellW == 80) counted else estimated) {
                val w = columns * cellW
                val h = rows * cellH
                val views = PowerWidgets.views(context, layout, reading, battery, on, off, dark, w, h, look)
                drawWidget(views, w, h, dark, "${name}_$kind", then?.let { PowerWidgets.powerOnly(context, layout, it, battery, dark, w, h, look) })
                    .captureRoboImage("$out/widgets/${name}_$kind.png")
            }
            draw("dark_charging", true, samplePower(true))
            draw("dark_battery", true, samplePower(true), then = samplePower(false))
            draw("light_charging", false, samplePower(true))
            draw("light_battery", false, samplePower(false))
            draw("dark_none", true, PowerReading(PowerReading.State.NOT_CHARGING, null, null, 4.2f, 100))
            draw("narrow", true, samplePower(true), cellW = 66, cellH = 74)
            draw("narrow_battery", true, samplePower(false), cellW = 66, cellH = 74)
            // Narrow cells in high rows, and rows just high enough for the extra line.
            draw("slim", true, samplePower(true), cellW = 66, cellH = 92)
            draw("lowish", true, samplePower(true), cellH = 78, battery = estimated)
            draw("lowish_counted", true, samplePower(true), cellH = 78)
            draw("slim_counted", true, samplePower(false), cellW = 66, cellH = 92, battery = counted)
            // Honor and Huawei: the looks stand still.
            ScreenPulseWidgetProvider.framesPlayOverride = false
            try { draw("still", true, samplePower(true)) } finally { ScreenPulseWidgetProvider.framesPlayOverride = null }
        }
        reportCutTexts("cut_watt.txt")
    }

    @Test
    fun widgets() {
        val provider = ScreenPulseWidgetProvider()
        val state = sampleState()
        // Typical launcher cell: ~80 x 92 dp.
        val sizes = listOf(
            R.layout.widget_2x1 to (2 to 1), R.layout.widget_4x1 to (4 to 1), R.layout.widget_2x2 to (2 to 2),
            R.layout.widget_4x2 to (4 to 2), R.layout.widget_1x4 to (1 to 4), R.layout.widget_2x4 to (2 to 4),
            R.layout.widget_4x4 to (4 to 4)
        )
        val density = context.resources.displayMetrics.density
        // "_estimate": on a phone with no counter of its own (Samsung sends 0), after a longer day.
        val large = setOf(R.layout.widget_4x2, R.layout.widget_2x4, R.layout.widget_4x4)
        // "_narrow": the cells of a launcher with five columns.
        for (dark in listOf(true, false)) for (kind in listOf("", "_estimate", "_narrow", "_low")) for ((layout, cells) in sizes) {
            if (kind == "_low" && layout != R.layout.widget_4x1) continue // a launcher's low rows (vivo)
            val rowDp = if (kind == "_low") 75 else 92
            val estimate = kind != ""
            if (kind == "_estimate" && layout !in large) continue
            val cellDp = if (kind == "_narrow") 66 else 80
            val views = provider.populateWidgetViews(
                context = context,
                targetLayoutResId = layout,
                batteryInfo = if (estimate) state.batteryInfo.copy(hardwareCycleCount = 0) else state.batteryInfo,
                screenOnMs = if (estimate) 12 * 3_600_000L + 48 * 60_000L else 3 * 3_600_000L + 25 * 60_000L,
                screenOffMs = 9 * 3_600_000L + 40 * 60_000L,
                isDark = dark,
                widthDp = cells.first * cellDp,
                heightDp = if (kind == "_low") rowDp else 0,
                identity = com.example.data.model.DeviceIdentity(
                    if (estimate) "Samsung" else "vivo", if (estimate) "Galaxy S24 Ultra" else "X300",
                    com.example.data.model.DeviceIdentity.Family.GENERIC, "Android 16"
                )
            )
            val name = context.resources.getResourceEntryName(layout)
            drawWidget(views, cells.first * cellDp, cells.second * rowDp, dark, "$name$kind")
                .captureRoboImage("$out/widgets/${name}_${if (dark) "dark" else "light"}$kind.png")
        }

        // The lock-screen notification's content, collapsed and expanded, on a notification-ish card.
        // "_still": as on Honor / Huawei, where the frames don't play (framesPlay);
        // "_night": with the system in dark theme, on a dark notification card.
        for (night in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")
            val looks = listOf(true, false).flatMap { play ->
                com.example.widget.ScreenPulseWidgetProvider.framesPlayOverride = play
                try {
                    listOf(NotificationHelper.Style.WIDE, NotificationHelper.Style.PHONE, NotificationHelper.Style.LARGE).flatMap { style ->
                        val (collapsed, expanded) = NotificationHelper.contentViews(
                            context, state.screenOnTimeMs, state.screenOffTimeMs, style
                        )!!
                        val tag = (if (play) "" else "_still") + (if (night) "_night" else "")
                        listOf("notification_${style}_collapsed$tag" to collapsed, "notification_${style}_expanded$tag" to expanded)
                    }
                } finally {
                    com.example.widget.ScreenPulseWidgetProvider.framesPlayOverride = null
                }
            }
            for ((name, views) in looks) {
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
                bitmap.captureRoboImage("$out/widgets/$name.png")
            }
        }
        RuntimeEnvironment.setQualifiers("+notnight")
        reportCutTexts("cut_time.txt")
    }

    private fun sampleState() = SampleData.state(context)
}
