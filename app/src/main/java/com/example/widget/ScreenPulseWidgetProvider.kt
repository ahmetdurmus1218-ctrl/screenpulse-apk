package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import com.example.MainActivity
import com.example.R
import com.example.ScreenPulseApplication
import com.example.data.model.BatteryInfo
import com.example.data.model.DeviceIdentity
import com.example.i18n.Fmt
import com.example.i18n.L10n
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

open class ScreenPulseWidgetProvider(
    @LayoutRes protected open val layoutResId: Int = R.layout.widget_2x2
) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Step 1: Immediate synchronous update using this provider's exact layout
        appWidgetIds.forEach { widgetId ->
            try {
                val initialViews = RemoteViews(context.packageName, layoutResId)
                val intent = Intent(context, MainActivity::class.java)
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                initialViews.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                appWidgetManager.updateAppWidget(widgetId, initialViews)
            } catch (t: Throwable) {
                t.printStackTrace()
            }
        }

        val pendingResult = goAsync()

        val app = context.applicationContext as? ScreenPulseApplication
        if (app == null) {
            try { pendingResult.finish() } catch (_: Throwable) {}
            return
        }
        val repository = app.repository
        val settingsManager = app.settingsManager

        CoroutineScope(Dispatchers.IO).launch {
            try {
                try {
                    repository.checkAndUpdateChargeTransition()
                } catch (t: Throwable) {
                    t.printStackTrace()
                }

                val batteryInfo = try {
                    repository.getBatteryInfo()
                } catch (t: Throwable) {
                    BatteryInfo(
                        percentage = 50,
                        isCharging = false,
                        chargingStatus = t(context, R.string.status_discharging),
                        voltage = 3.8f,
                        temperature = 25.0f,
                        health = t(context, R.string.health_good),
                        cycleCount = 0,
                        cycleCountIsEstimate = true,
                        cycleProgressPct = 0,
                        hardwareCycleCount = -1,
                        plugInCount = 0,
                        batteryUsedSinceCharge = 0,
                        lastChargeTimeMs = 0L,
                        lastUnpluggedTimeMs = 0L
                    )
                }

                val now = System.currentTimeMillis()
                val lastUnpluggedTime = try {
                    val rawLastUnplugged = settingsManager.lastUnpluggedTime.first()
                    if (rawLastUnplugged <= 0L || rawLastUnplugged > now) (now - 4 * 3600 * 1000L) else rawLastUnplugged
                } catch (t: Throwable) {
                    now - 4 * 3600 * 1000L
                }

                val (realScreenOn, realScreenOff) = try {
                    repository.getScreenOnOffFromEvents(lastUnpluggedTime, now)
                } catch (t: Throwable) {
                    (0L to 0L)
                }

                val timeSinceCharge = now - lastUnpluggedTime
                val cleanTimeSinceCharge = if (timeSinceCharge > 0) timeSinceCharge else 4 * 3600 * 1000L
                val cleanScreenOn = if (realScreenOn > cleanTimeSinceCharge) cleanTimeSinceCharge else realScreenOn
                val cleanScreenOff = (cleanTimeSinceCharge - cleanScreenOn).coerceAtLeast(0L)

                // Same stage as the home-screen showcase, dark or light with the app theme.
                val isDark = try {
                    settingsManager.isDarkTheme.first()
                } catch (t: Throwable) {
                    true
                }
                val identity = DeviceIdentity.resolve(context) // cached inside; honours a custom name

                // Battery-wear figures. Small widgets show one at a time, advancing on every
                // refresh (as before the redesign); 4x4 shows all of them.
                val metrics = widgetMetrics(context, batteryInfo)
                val rotation = try {
                    settingsManager.advanceAndGetWidgetMetricRotation()
                } catch (t: Throwable) {
                    0
                }
                val metric = metrics[rotation % metrics.size]

                appWidgetIds.forEach { widgetId ->
                    val views = populateWidgetViews(
                        context = context,
                        targetLayoutResId = layoutResId,
                        batteryInfo = batteryInfo,
                        identity = identity,
                        screenOnMs = cleanScreenOn,
                        screenOffMs = cleanScreenOff,
                        timeSinceChargeMs = cleanTimeSinceCharge,
                        metric = metric,
                        allMetrics = metrics,
                        isDark = isDark
                    )

                    val intent = Intent(context, MainActivity::class.java)
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            } finally {
                try {
                    pendingResult.finish()
                } catch (_: Throwable) {}
            }
        }
    }

    internal fun widgetMetrics(context: Context, batteryInfo: BatteryInfo): List<WidgetMetric> = buildList {
        add(WidgetMetric(t(context, R.string.metric_est_cycles), t(context, R.string.wm_cycles_short), "~${batteryInfo.cycleCount}"))
        if (batteryInfo.hardwareCycleCount >= 0) {
            add(WidgetMetric(t(context, R.string.metric_hw_cycles), t(context, R.string.wm_hw_short), "${batteryInfo.hardwareCycleCount}"))
        }
        add(WidgetMetric(t(context, R.string.wm_plugs), t(context, R.string.wm_plugs_short), "${batteryInfo.plugInCount}"))
    }

    internal fun populateWidgetViews(
        context: Context,
        targetLayoutResId: Int,
        batteryInfo: BatteryInfo,
        identity: DeviceIdentity,
        screenOnMs: Long,
        screenOffMs: Long,
        timeSinceChargeMs: Long,
        metric: WidgetMetric,
        allMetrics: List<WidgetMetric>,
        isDark: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, targetLayoutResId)
        views.setInt(
            R.id.widget_root,
            "setBackgroundResource",
            if (isDark) R.drawable.widget_background else R.drawable.widget_background_light
        )
        val battery = Fmt.percent(context, batteryInfo.percentage)
        val sot = formatWidgetTime(screenOnMs)
        val since = formatWidgetTime(timeSinceChargeMs)
        val deviceName = "${identity.brand} ${identity.model}".trim()
        // Locale.ROOT: the Turkish locale would turn "vivo" into "VİVO".
        val deviceCaption = deviceName.uppercase(Locale.ROOT)

        fun waves(heightDp: Int) = views.setImageViewBitmap(R.id.widget_waves, waveBitmap(context, heightDp))
        fun ring(sizeDp: Int, withText: Boolean) = views.setImageViewBitmap(
            R.id.widget_ring,
            drawSunRing(context, sizeDp, screenOnMs, screenOffMs, if (withText) sot else null, isDark)
        )
        // Large widgets: the 3D phone swaying (frames played by a ProgressBar, the one thing
        // a widget animates by itself), in the theme's finish, today's ring on its screen.
        // The ring turns with the phone on its screen (a layer of frames in step with the
        // phone's), the screen time flat in its middle; the line beside says it too.
        // [boxWdp] x [boxHdp]: the widget_visual box.
        fun phone(boxWdp: Int, boxHdp: Int) {
            val phone = RemoteViews(context.packageName, if (isDark) R.layout.widget_phone_dark else R.layout.widget_phone_light)
            showDevice(context, phone, R.id.widget_phone_anim, R.id.widget_phone_still, R.id.widget_tablet_anim, R.id.widget_tablet_still)
            addRingLayer(context, phone, R.id.phone_ring_box, boxWdp, boxHdp, screenOnMs, screenOffMs)
            // The light finish has a light screen.
            phone.setImageViewBitmap(R.id.widget_phone_ring, ringText(context, boxWdp, screenOnMs, screenOffMs, sot, isDark))
            views.removeAllViews(R.id.widget_visual)
            views.addView(R.id.widget_visual, phone)
            views.setTextViewText(R.id.widget_sot, t(context, R.string.label_screen_on) + " " + sot)
        }

        when (targetLayoutResId) {
            R.layout.widget_4x2 -> {
                waves(44)
                phone(74, 142)
                views.setTextViewText(R.id.widget_device, deviceCaption)
                views.setTextViewText(R.id.widget_battery, t(context, R.string.w_battery_since, battery, since))
                views.setTextViewText(R.id.widget_metric, "${metric.label} ${metric.value}")
            }
            R.layout.widget_4x4 -> {
                waves(64)
                phone(141, 270)
                views.setTextViewText(R.id.widget_brand, identity.brand)
                views.setTextViewText(R.id.widget_model, identity.model)
                views.setTextViewText(R.id.widget_battery, battery)
                views.setTextViewText(
                    R.id.widget_extra1,
                    t(context, R.string.w_off_temp_volt, formatWidgetTime(screenOffMs), batteryInfo.temperature, batteryInfo.voltage)
                )
                views.setTextViewText(R.id.widget_extra3, allMetrics.joinToString(" · ") { "${it.shortLabel} ${it.value}" })
                val unplugged = batteryInfo.lastUnpluggedTimeMs
                views.setTextViewText(
                    R.id.widget_extra2,
                    if (unplugged > 0) t(context, R.string.w_unplugged_at, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(unplugged)))
                    else t(context, R.string.w_since_x, since)
                )
            }
            R.layout.widget_2x4 -> {
                waves(56)
                phone(89, 170)
                views.setTextViewText(R.id.widget_device, deviceCaption)
                views.setTextViewText(R.id.widget_battery, "$battery · $since")
                views.setTextViewText(R.id.widget_metric, "${metric.label} ${metric.value}")
            }
            R.layout.widget_1x4 -> {
                ring(56, withText = false)
                views.setTextViewText(R.id.widget_battery, battery)
                views.setTextViewText(R.id.widget_sot, sot)
                views.setTextViewText(R.id.widget_since, since)
                views.setTextViewText(R.id.widget_metric, "${metric.shortLabel}\n${metric.value}")
                // One column wide: "3 godz. 25 min" has to shrink to fit.
                fitTextSize(context, views, R.id.widget_sot, sot, maxSp = 14f, widthDp = 60f)
                fitTextSize(context, views, R.id.widget_since, since, maxSp = 14f, widthDp = 60f)
            }
            R.layout.widget_4x1 -> {
                waves(24)
                ring(46, withText = false)
                views.setTextViewText(R.id.widget_battery, battery)
                views.setTextViewText(R.id.widget_metric, "· ${metric.label} ${metric.value}")
                val sotLine = t(context, R.string.w_screen_on_since, sot, since)
                views.setTextViewText(R.id.widget_sot, sotLine)
                // Next to the ring there's ~230dp: longer languages shrink the line a little
                // instead of cutting it off.
                fitTextSize(context, views, R.id.widget_sot, sotLine, maxSp = 11f, widthDp = 230f, minSp = 9f, bold = false)
            }
            R.layout.widget_2x1 -> {
                waves(24)
                ring(44, withText = false)
                views.setTextViewText(R.id.widget_battery, battery)
                views.setTextViewText(R.id.widget_metric, "${metric.shortLabel} ${metric.value}")
                views.setTextViewText(R.id.widget_sot, t(context, R.string.w_x_on, sot))
            }
            else -> { // widget_2x2
                waves(40)
                ring(96, withText = true)
                views.setTextViewText(R.id.widget_battery, battery)
                views.setTextViewText(R.id.widget_since, "· $since")
                views.setTextViewText(R.id.widget_metric, "${metric.label} ${metric.value}")
            }
        }
        applyTextColors(views, targetLayoutResId, isDark)
        return views
    }

    private enum class Tone { MAIN, DIM, CAPTION, BLUE }

    /** Text colours per layout; the XML holds the dark-stage colours, so light needs them all. */
    private fun applyTextColors(views: RemoteViews, layout: Int, isDark: Boolean) {
        val roles: List<Pair<Int, Tone>> = when (layout) {
            R.layout.widget_4x2, R.layout.widget_2x4 -> listOf(
                R.id.widget_device to Tone.CAPTION, R.id.widget_sot to Tone.BLUE, R.id.widget_battery to Tone.DIM, R.id.widget_metric to Tone.CAPTION
            )
            R.layout.widget_4x4 -> listOf(
                R.id.widget_device to Tone.CAPTION, R.id.widget_brand to Tone.MAIN, R.id.widget_model to Tone.MAIN,
                R.id.widget_battery to Tone.MAIN, R.id.widget_label1 to Tone.DIM, R.id.widget_sot to Tone.BLUE, R.id.widget_extra1 to Tone.DIM,
                R.id.widget_extra2 to Tone.DIM, R.id.widget_extra3 to Tone.CAPTION
            )
            R.layout.widget_1x4 -> listOf(
                R.id.widget_battery to Tone.MAIN, R.id.widget_label1 to Tone.DIM, R.id.widget_sot to Tone.BLUE,
                R.id.widget_label2 to Tone.DIM, R.id.widget_since to Tone.MAIN, R.id.widget_metric to Tone.DIM
            )
            R.layout.widget_4x1 -> listOf(
                R.id.widget_battery to Tone.MAIN, R.id.widget_metric to Tone.DIM, R.id.widget_sot to Tone.DIM
            )
            R.layout.widget_2x1 -> listOf(
                R.id.widget_battery to Tone.MAIN, R.id.widget_metric to Tone.CAPTION, R.id.widget_sot to Tone.BLUE
            )
            else -> listOf( // widget_2x2
                R.id.widget_battery to Tone.MAIN, R.id.widget_since to Tone.DIM, R.id.widget_metric to Tone.CAPTION
            )
        }
        for ((id, tone) in roles) {
            val color = when (tone) {
                Tone.MAIN -> if (isDark) "#F1F4FA" else "#0E1220"
                Tone.DIM -> if (isDark) "#AAB3C8" else "#4E5668"
                Tone.CAPTION -> if (isDark) "#7F8AA6" else "#7A8499"
                Tone.BLUE -> if (isDark) "#7EA2FF" else "#2F5BFF"
            }
            views.setTextColor(id, Color.parseColor(color))
        }
    }

    private fun fitTextSize(context: Context, views: RemoteViews, id: Int, text: String, maxSp: Float, widthDp: Float, minSp: Float = 8f, bold: Boolean = true) {
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        val width = widthDp * metrics.density
        var sp = maxSp
        while (sp > minSp) {
            paint.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            if (paint.measureText(text) <= width) break
            sp -= 0.5f
        }
        views.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, sp)
    }

    /** The app's screen on/off ring with the sun at the end of "on", as in the showcase.
     *  [centerText] (e.g. "40dk") is drawn inside with "Ekran açık" under it. [onScreen]: the
     *  small ring on a phone's screen, thinner, so its texts can be bigger; [textOnly]: just
     *  those texts (the turning ring itself is a layer of frames, see addRingLayer). */
    internal fun drawSunRing(context: Context, sizeDp: Int, screenOnMs: Long, screenOffMs: Long, centerText: String?, isDark: Boolean = true, onScreen: Boolean = false, textOnly: Boolean = false): Bitmap {
        val density = context.resources.displayMetrics.density.coerceAtMost(3f)
        val size = (sizeDp * density).toInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val total = (screenOnMs + screenOffMs).toFloat()
        val frac = if (total > 0) (screenOnMs / total).coerceIn(0f, 1f) else 0f

        val stroke = size * if (onScreen) 0.065f else 0.085f
        val sunHalo = size * 0.08f
        val r = size / 2f - maxOf(stroke / 2f, sunHalo) - 1f
        val cx = size / 2f
        val cy = size / 2f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)

        val off = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = Color.parseColor(if (isDark) "#73A9BCFF" else "#66A9BCFF")
        }
        if (!textOnly) canvas.drawArc(rect, 0f, 360f, false, off)
        if (frac > 0f && !textOnly) {
            val on = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                shader = SweepGradient(
                    cx, cy,
                    intArrayOf(Color.parseColor("#5B8CFF"), Color.parseColor("#3CE3D3"), Color.parseColor("#5B8CFF")),
                    floatArrayOf(0f, frac.coerceAtLeast(0.001f), 1f)
                ).also { g -> g.setLocalMatrix(Matrix().apply { setRotate(-90f, cx, cy) }) }
            }
            canvas.drawArc(rect, -90f, 360f * frac, false, on)
        }

        // Sun: halo, core and 8 rays.
        if (!textOnly) {
            val angle = Math.toRadians((-90.0 + 360.0 * frac))
            val sx = cx + r * Math.cos(angle).toFloat()
            val sy = cy + r * Math.sin(angle).toFloat()
            val sun = Color.parseColor("#FFD54F")
            canvas.drawCircle(sx, sy, sunHalo, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sun; alpha = 56 })
            canvas.drawCircle(sx, sy, size * 0.035f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sun })
            val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sun
                strokeWidth = size * 0.012f
                strokeCap = Paint.Cap.ROUND
            }
            for (i in 0 until 8) {
                val a = i * Math.PI / 4
                canvas.drawLine(
                    sx + (size * 0.05f) * Math.cos(a).toFloat(), sy + (size * 0.05f) * Math.sin(a).toFloat(),
                    sx + (size * 0.072f) * Math.cos(a).toFloat(), sy + (size * 0.072f) * Math.sin(a).toFloat(),
                    ray
                )
            }
        }

        if (centerText != null) {
            val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (isDark) "#F1F4FA" else "#0E1220")
                textSize = size * when {
                    onScreen -> 0.22f
                    centerText.length > 6 -> 0.15f
                    else -> 0.19f
                }
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (isDark) "#AAB3C8" else "#4E5668")
                textSize = size * if (onScreen) 0.11f else 0.075f
                textAlign = Paint.Align.CENTER
            }
            // Shrink to stay inside the ring in longer languages ("3 godz. 25 min"). Over the
            // turning ring (textOnly) the room is its hole at the narrowest turn, with a margin.
            val hole = size * when {
                textOnly -> 0.54f
                onScreen -> 0.68f
                else -> 0.56f
            }
            val label = t(context, R.string.label_screen_on)
            while (big.measureText(centerText) > hole && big.textSize > size * 0.06f) big.textSize *= 0.94f
            while (small.measureText(label) > hole && small.textSize > size * 0.04f) small.textSize *= 0.94f
            if (textOnly && small.textSize < 5.5f * density) {
                // Too small to read on this phone: the time alone, "1sa" over "35dk", so each
                // part can be twice as big.
                val parts = centerText.split(' ', limit = 2)
                big.textSize = size * 0.24f
                while (parts.any { big.measureText(it) > hole } && big.textSize > size * 0.06f) big.textSize *= 0.94f
                val lineH = big.descent() - big.ascent()
                val top = cy - lineH * parts.size / 2f
                parts.forEachIndexed { i, part -> canvas.drawText(part, cx, top + lineH * i - big.ascent(), big) }
            } else {
                canvas.drawText(centerText, cx, cy + size * 0.04f, big)
                canvas.drawText(label, cx, cy + size * if (onScreen) 0.17f else 0.15f, small)
            }
        }
        return bitmap
    }

    /** Thin flowing blue lines, brightest in the middle, like the showcase's wave field. */
    internal fun waveBitmap(context: Context, heightDp: Int): Bitmap {
        wavesCache[heightDp]?.let { return it }
        val density = context.resources.displayMetrics.density.coerceAtMost(2f)
        val w = (360 * density).toInt()
        val h = (heightDp * density).toInt().coerceAtLeast(8)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val blue = Color.parseColor("#5B8CFF")
        val transparent = Color.argb(0, 61, 107, 255)
        for (i in 0 until 4) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = density
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), 0f,
                    intArrayOf(transparent, blue, transparent), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
                alpha = (150 * (1f - i * 0.22f)).toInt()
            }
            val y0 = h * 0.45f + i * 5 * density
            val amp = h * 0.3f
            val path = Path().apply {
                moveTo(0f, y0)
                cubicTo(w * 0.25f, y0 - amp, w * 0.45f, y0 + amp * 0.8f, w * 0.65f, y0)
                cubicTo(w * 0.8f, y0 - amp * 0.7f, w * 0.92f, y0 - amp * 0.4f, w.toFloat(), y0)
            }
            canvas.drawPath(path, paint)
        }
        wavesCache[heightDp] = bitmap
        return bitmap
    }

    companion object {
        /** Written by the home-screen 3D showcase (Showcase3DView.saveSnapshot). */
        /** One still per theme (the phone's finish follows it), so switching the theme
         *  switches the widgets' phone right away. Saved by the 3D showcase. */
        fun phoneImageFile(context: Context, light: Boolean) =
            java.io.File(context.filesDir, if (light) "widget_phone_light.png" else "widget_phone_dark.png")

        /** Where the ring layer sits in a phone box, as parts of its width and height (left,
         *  top, right, bottom): the ring and its sun at any turn, measured when the ring_*
         *  frames were warped onto the screen of each phone frame. */
        private val RING_RECT = floatArrayOf(0.1644f, 0.3296f, 0.8302f, 0.683f)

        /** The ring layers, 0%, 5%, … 100% full (ring_sway_*). */
        private val RING_LAYERS = intArrayOf(
            R.layout.ring_layer_00,
            R.layout.ring_layer_01,
            R.layout.ring_layer_02,
            R.layout.ring_layer_03,
            R.layout.ring_layer_04,
            R.layout.ring_layer_05,
            R.layout.ring_layer_06,
            R.layout.ring_layer_07,
            R.layout.ring_layer_08,
            R.layout.ring_layer_09,
            R.layout.ring_layer_10,
            R.layout.ring_layer_11,
            R.layout.ring_layer_12,
            R.layout.ring_layer_13,
            R.layout.ring_layer_14,
            R.layout.ring_layer_15,
            R.layout.ring_layer_16,
            R.layout.ring_layer_17,
            R.layout.ring_layer_18,
            R.layout.ring_layer_19,
            R.layout.ring_layer_20
        )

        /** The texts in the ring's middle: a square of this part of the phone box's width. */
        private const val RING_TEXT = 0.72f

        // Tablets (isTabletDevice) get a tablet: frames by tools/device_frames.js in the same
        // box (its ring layers ring_t_*, cropped to this part of the box, and its smaller ring).
        private val RING_RECT_T = floatArrayOf(0.1781f, 0.3262f, 0.8311f, 0.6714f)
        private val RING_T_LAYERS = intArrayOf(
            R.layout.ring_t_layer_00,
            R.layout.ring_t_layer_01,
            R.layout.ring_t_layer_02,
            R.layout.ring_t_layer_03,
            R.layout.ring_t_layer_04,
            R.layout.ring_t_layer_05,
            R.layout.ring_t_layer_06,
            R.layout.ring_t_layer_07,
            R.layout.ring_t_layer_08,
            R.layout.ring_t_layer_09,
            R.layout.ring_t_layer_10,
            R.layout.ring_t_layer_11,
            R.layout.ring_t_layer_12,
            R.layout.ring_t_layer_13,
            R.layout.ring_t_layer_14,
            R.layout.ring_t_layer_15,
            R.layout.ring_t_layer_16,
            R.layout.ring_t_layer_17,
            R.layout.ring_t_layer_18,
            R.layout.ring_t_layer_19,
            R.layout.ring_t_layer_20
        )
        private const val RING_TEXT_T = 0.71f

        internal fun isTablet(context: Context) = com.example.ui.components.isTabletDevice(context)

        /** Puts the ring that turns with the phone into [boxId] (a FrameLayout over the phone in
         *  a [boxWdp] x [boxHdp] box): the layer nearest today's share, padded to its place. */
        /** Test hook: null = decide from the device. */
        @androidx.annotation.VisibleForTesting
        var framesPlayOverride: Boolean? = null

        /**
         * Whether notifications and widgets play the frames (a ProgressBar's indeterminate
         * drawable). Honor and Huawei draw their own loading spinner (a ring of dots) in its
         * place, so there the phone, its ring and the waves are shown still (frame [STILL_FRAME]).
         */
        fun framesPlay(): Boolean = framesPlayOverride
            ?: (android.os.Build.MANUFACTURER.lowercase(Locale.ROOT) !in setOf("honor", "huawei"))

        /** The frame shown still: the phone facing front. */
        const val STILL_FRAME = 12

        private fun vis(show: Boolean) = if (show) android.view.View.VISIBLE else android.view.View.GONE

        /** Shows the device that suits this one: a phone or a tablet, floating or still. */
        internal fun showDevice(context: Context, views: RemoteViews, phoneAnim: Int, phoneStill: Int, tabletAnim: Int, tabletStill: Int) {
            val tablet = isTablet(context)
            val play = framesPlay()
            views.setViewVisibility(phoneAnim, vis(!tablet && play))
            views.setViewVisibility(phoneStill, vis(!tablet && !play))
            views.setViewVisibility(tabletAnim, vis(tablet && play))
            views.setViewVisibility(tabletStill, vis(tablet && !play))
        }

        /** The waves under a notification's device, still where frames don't play. */
        internal fun useStillWaves(context: Context, views: RemoteViews, animId: Int, stillId: Int, heightDp: Int) {
            if (framesPlay()) return
            views.setViewVisibility(animId, android.view.View.GONE)
            views.setViewVisibility(stillId, android.view.View.VISIBLE)
            views.setImageViewBitmap(stillId, ScreenPulseWidgetProvider().waveBitmap(context, heightDp))
        }

        internal fun addRingLayer(context: Context, views: RemoteViews, boxId: Int, boxWdp: Int, boxHdp: Int, screenOnMs: Long, screenOffMs: Long) {
            val total = (screenOnMs + screenOffMs).toFloat()
            val frac = if (total > 0) (screenOnMs / total).coerceIn(0f, 1f) else 0f
            val tablet = isTablet(context)
            val step = Math.round(frac * (RING_LAYERS.size - 1))
            views.removeAllViews(boxId)
            if (framesPlay()) {
                views.addView(boxId, RemoteViews(context.packageName, (if (tablet) RING_T_LAYERS else RING_LAYERS)[step]))
            } else {
                val still = RemoteViews(context.packageName, R.layout.ring_still)
                val name = if (tablet) "ring_t_%02d_%02d" else "ring_%02d_%02d"
                val res = context.resources.getIdentifier(name.format(Locale.ROOT, step, STILL_FRAME), "drawable", context.packageName)
                if (res != 0) still.setImageViewResource(R.id.ring_still, res)
                views.addView(boxId, still)
            }
            val d = context.resources.displayMetrics.density
            val w = boxWdp * d
            val h = boxHdp * d
            val rect = if (tablet) RING_RECT_T else RING_RECT
            views.setViewPadding(
                boxId,
                (rect[0] * w).toInt(), (rect[1] * h).toInt(),
                ((1 - rect[2]) * w).toInt(), ((1 - rect[3]) * h).toInt()
            )
        }

        /** The screen time and "Ekran açık", flat in the middle of that ring. */
        internal fun ringText(context: Context, boxWdp: Int, screenOnMs: Long, screenOffMs: Long, text: String, darkScreen: Boolean): Bitmap =
            ScreenPulseWidgetProvider().drawSunRing(
                context, (boxWdp * (if (isTablet(context)) RING_TEXT_T else RING_TEXT)).toInt(), screenOnMs, screenOffMs, text, darkScreen, onScreen = true, textOnly = true
            )

        /** The single still of earlier versions, whichever theme it was taken in. */
        const val OLD_PHONE_IMAGE_FILE = "widget_phone.png"

        private val wavesCache = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()

        fun updateAllWidgets(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val providers = arrayOf(
                    ScreenPulseWidgetProvider2x2::class.java,
                    ScreenPulseWidgetProvider4x2::class.java,
                    ScreenPulseWidgetProvider4x4::class.java,
                    ScreenPulseWidgetProvider2x4::class.java,
                    ScreenPulseWidgetProvider1x4::class.java,
                    ScreenPulseWidgetProvider4x1::class.java,
                    ScreenPulseWidgetProvider2x1::class.java
                )
                for (providerClass in providers) {
                    val component = android.content.ComponentName(context, providerClass)
                    val ids = appWidgetManager.getAppWidgetIds(component)
                    if (ids.isNotEmpty()) {
                        val intent = Intent(context, providerClass).apply {
                            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                        }
                        context.sendBroadcast(intent)
                    }
                }
            } catch (t: Throwable) {
                t.printStackTrace()
            }
        }
    }

    private fun formatWidgetTime(timeMs: Long): String = Fmt.duration(timeMs)

    /** Text in the app's chosen language (the widget host's context doesn't carry it). */
    private fun t(context: Context, id: Int, vararg args: Any): String = L10n.s(context, id, *args)
}

class ScreenPulseWidgetProvider2x2 : ScreenPulseWidgetProvider(R.layout.widget_2x2)
class ScreenPulseWidgetProvider4x2 : ScreenPulseWidgetProvider(R.layout.widget_4x2)
class ScreenPulseWidgetProvider4x4 : ScreenPulseWidgetProvider(R.layout.widget_4x4)
class ScreenPulseWidgetProvider2x4 : ScreenPulseWidgetProvider(R.layout.widget_2x4)
class ScreenPulseWidgetProvider1x4 : ScreenPulseWidgetProvider(R.layout.widget_1x4)
class ScreenPulseWidgetProvider4x1 : ScreenPulseWidgetProvider(R.layout.widget_4x1)
class ScreenPulseWidgetProvider2x1 : ScreenPulseWidgetProvider(R.layout.widget_2x1)

/** A battery-wear figure: long label for wide widgets, short one where space is tight. */
data class WidgetMetric(val label: String, val shortLabel: String, val value: String)
