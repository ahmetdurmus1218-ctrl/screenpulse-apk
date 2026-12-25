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
 * The short promo's pictures, drawn by the app itself at a phone's full sharpness (1080 wide) with
 * the screenshot tests' sample numbers. Not part of the app's tests: see README.md for the run.
 * PROMO_OUT: where they go. PROMO_FRAMES: how many of each moving picture (30 per second).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w400dp-h868dp-port-432dpi")
class PromoFrames {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val out = System.getenv("PROMO_OUT") ?: "build/promo"
    private val frames = (System.getenv("PROMO_FRAMES") ?: "180").toInt()
    private val charging = PowerReading(PowerReading.State.SUPER_FAST, 44.3f, 10.28f, 4.31f, 75)

    @Before fun setUp() {
        val lang = System.getenv("PROMO_LANG") ?: "tr"
        RuntimeEnvironment.setQualifiers("+$lang")
        Locale.setDefault(Locale.forLanguageTag(lang))
        AppLanguage.set(context, lang)
        L10n.init(context)
        DeviceIdentity.setCustomName(context, "vivo", "X300")
    }

    private fun path(name: String) = "$out/$name".also { File(it).parentFile?.mkdirs() }
    private fun save(b: Bitmap, name: String) = File(path(name)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    // ---- pages ----
    private fun page(content: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        MyApplicationTheme(darkTheme = true) {
            // 34 dp for the status bar, which the video leaves empty
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 34.dp)) { content() }
        }
    }

    @Test @Config(qualifiers = "w400dp-h2300dp-port-432dpi")
    fun home() {
        page { DashboardContent(state = SampleData.state(context), onRefresh = {}) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage(path("home.png"))
    }

    @Test @Config(qualifiers = "w400dp-h2300dp-port-432dpi")
    fun analytics() {
        page { AnalyticsChartsContent(uiState = SampleData.state(context), detail = remember { ChartDetailController() }, samplePower = charging) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureRoboImage(path("analytics.png"))
    }

    /** The charging power ring: a finger goes along it, from the plugging in to now and half way back. */
    @Test fun ring() {
        val state = SampleData.state(context)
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
        val cx = 148f * d; val cy = RING_Y * d; val r = 118f * d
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

    // ---- widgets and the notification, with what moves in them ----
    private fun bars(v: View): List<ProgressBar> = when (v) {
        is ProgressBar -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { bars(v.getChildAt(it)) }
        else -> emptyList()
    }

    private val animators = java.util.IdentityHashMap<Drawable, List<android.animation.ValueAnimator>>()

    private fun leaves(a: android.animation.Animator): List<android.animation.ValueAnimator> = when (a) {
        is android.animation.AnimatorSet -> a.childAnimations.flatMap { leaves(it) }
        is android.animation.ValueAnimator -> listOf(a)
        else -> emptyList()
    }

    /** Puts a drawable where it would be [ms] after it began to play. */
    private fun seek(d: Drawable?, ms: Long) {
        when (d) {
            is LayerDrawable -> for (i in 0 until d.numberOfLayers) seek(d.getDrawable(i), ms)
            is android.graphics.drawable.DrawableWrapper -> seek(d.drawable, ms)
            is AnimationDrawable -> {
                val total = (0 until d.numberOfFrames).sumOf { d.getDuration(it) }.toLong()
                var left = ms % total; var i = 0
                while (left >= d.getDuration(i)) { left -= d.getDuration(i); i++ }
                d.selectDrawable(i)
            }
            is AnimatedVectorDrawable -> {
                val list = animators.getOrPut(d) {
                    val c = AnimatedVectorDrawable::class.java
                    c.getDeclaredMethod("forceAnimationOnUI").apply { isAccessible = true }.invoke(d)
                    c.getDeclaredMethod("ensureAnimatorSet").apply { isAccessible = true }.invoke(d)
                    val ui = c.getDeclaredField("mAnimatorSet").apply { isAccessible = true }.get(d)!!
                    leaves(ui.javaClass.getDeclaredField("mSet").apply { isAccessible = true }.get(ui) as android.animation.Animator)
                }
                list.forEach { it.currentPlayTime = ms }
            }
        }
    }

    private fun film(views: android.widget.RemoteViews, wDp: Int, hDp: Int?, background: Int, name: String, count: Int, padDp: Int = 0) {
        val d = context.resources.displayMetrics.density
        val host = FrameLayout(context).apply { setBackgroundColor(background); val p = (padDp * d).toInt(); setPadding(p, p, p, p) }
        val w = (wDp * d).toInt()
        val h = hDp?.let { (it * d).toInt() }
        host.addView(views.apply(context, host), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (h == null) ViewGroup.LayoutParams.WRAP_CONTENT else h))
        val list = bars(host)
        for (i in 0 until count) {
            list.forEach { seek(it.indeterminateDrawable, i * 1000L / 30) }
            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), if (h == null) View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED) else View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            host.layout(0, 0, w, host.measuredHeight)
            val b = Bitmap.createBitmap(w, host.measuredHeight, Bitmap.Config.ARGB_8888)
            host.draw(Canvas(b))
            save(b, "$name/%04d.png".format(Locale.ROOT, i))
        }
    }

    private val on = 3 * 3_600_000L + 25 * 60_000L
    private val off = 9 * 3_600_000L + 40 * 60_000L

    private fun watt(look: PowerLook) {
        val layout = PowerWidgets.sizes.map { it.second }.first { context.resources.getResourceEntryName(it).endsWith("4x2") }
        film(PowerWidgets.views(context, layout, charging, SampleData.state(context).batteryInfo, on, off, true, 320, 184, look), 320, 184, 0, "watt_${look.key}", frames)
    }
    @Test fun wattRing() = watt(PowerLook.RING)
    @Test fun wattWave() = watt(PowerLook.WAVE)
    @Test fun wattBolt() = watt(PowerLook.BOLT)
    @Test fun wattFill() = watt(PowerLook.FILL)

    @Test fun phoneWidget() {
        val views = ScreenPulseWidgetProvider().populateWidgetViews(
            context = context, targetLayoutResId = R.layout.widget_4x2, batteryInfo = SampleData.state(context).batteryInfo,
            screenOnMs = on, screenOffMs = off, isDark = true, widthDp = 320, heightDp = 0,
            identity = DeviceIdentity("vivo", "X300", DeviceIdentity.Family.GENERIC, "Android 16")
        )
        film(views, 320, 184, 0, "widget", frames)
    }

    @Test fun notification() {
        RuntimeEnvironment.setQualifiers("+night")
        val (_, expanded) = NotificationHelper.contentViews(context, on, off, NotificationHelper.Style.PHONE)!!
        film(expanded, 360, null, 0xFF1B1F2E.toInt(), "notif", frames, padDp = 14)
    }

    private companion object { const val RING_Y = 437f }
}
