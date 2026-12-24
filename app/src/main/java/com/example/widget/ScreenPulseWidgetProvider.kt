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
import java.util.*

open class ScreenPulseWidgetProvider(
    @LayoutRes protected open val layoutResId: Int = R.layout.widget_2x2
) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetTickReceiver.schedule(context.applicationContext)
        livePower = null
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                draw(context, appWidgetIds.map { it to layoutResId })
            } finally {
                try {
                    pendingResult.finish()
                } catch (_: Throwable) {}
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        livePower = null
        PowerLooks.forget(context, appWidgetIds.toList())
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle?) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    /** Fills a widget: the screen-on time, big beside the phone or ring and once more inside
     *  the ring, with "Ekran açık". Only the large ones (4x4, 4x2, 2x4) add the charge cycles
     *  (owner's decision; battery, temperature and the rest stay in the app).
     *  [widthDp], [heightDp]: the widget's size on the launcher, 0 = unknown. */
    internal fun populateWidgetViews(
        context: Context,
        targetLayoutResId: Int,
        batteryInfo: BatteryInfo,
        screenOnMs: Long,
        screenOffMs: Long,
        isDark: Boolean,
        widthDp: Int = 0,
        identity: DeviceIdentity? = null,
        heightDp: Int = 0
    ): RemoteViews {
        val views = RemoteViews(context.packageName, targetLayoutResId)
        views.setInt(
            R.id.widget_root,
            "setBackgroundResource",
            if (isDark) R.drawable.widget_background else R.drawable.widget_background_light
        )
        val sot = Fmt.duration(context, screenOnMs)
        val label = t(context, R.string.label_screen_on)

        fun waves(heightDp: Int) = views.setImageViewBitmap(R.id.widget_waves, waveBitmap(context, heightDp))
        fun ring(sizeDp: Int) = views.setImageViewBitmap(
            R.id.widget_ring,
            drawSunRing(context, sizeDp, screenOnMs, screenOffMs, sot, isDark)
        )
        // The rooms below are for the usual 80dp cells; a launcher with more columns has
        // narrower ones, and a text that doesn't fit would lose its minutes.
        val usualDp = when (targetLayoutResId) {
            R.layout.widget_1x4 -> 80
            R.layout.widget_2x1, R.layout.widget_2x2, R.layout.widget_2x4 -> 160
            else -> 320
        }
        fun room(dp: Float) = if (widthDp in 1 until usualDp) (dp - (usualDp - widthDp)).coerceAtLeast(36f) else dp
        // The time and its label beside the phone or ring, shrunk to [roomDp] in longer
        // languages; [stacked]: hours over minutes.
        fun time(maxSp: Float, labelSp: Float, roomDp: Float, stacked: Boolean = false, labelRoomDp: Float = roomDp) {
            val lines = if (stacked) Fmt.durationLines(sot) else listOf(sot)
            views.setTextViewText(R.id.widget_sot, lines.joinToString("\n"))
            fitTextSize(context, views, R.id.widget_sot, lines.maxByOrNull { it.length } ?: sot, maxSp = maxSp, widthDp = room(roomDp), minSp = 11f)
            views.setTextViewText(R.id.widget_label1, label)
            fitTextSize(context, views, R.id.widget_label1, label, maxSp = labelSp, widthDp = room(labelRoomDp), bold = false)
        }
        // Large widgets: the 3D phone swaying (frames played by a ProgressBar, the one thing
        // a widget animates by itself), in the theme's finish, today's ring on its screen.
        // The ring turns with the phone on its screen (a layer of frames in step with the
        // phone's), the screen time flat in its middle; the big text beside says it too.
        // [boxWdp] x [boxHdp]: the widget_visual box.
        // [withTime] false: too small for the time in its ring.
        fun phone(boxWdp: Int, boxHdp: Int, withTime: Boolean = true) {
            val phone = RemoteViews(context.packageName, if (isDark) R.layout.widget_phone_dark else R.layout.widget_phone_light)
            showDevice(context, phone, R.id.widget_phone_anim, R.id.widget_phone_still, R.id.widget_tablet_anim, R.id.widget_tablet_still)
            addRingLayer(context, phone, R.id.phone_ring_box, boxWdp, boxHdp, screenOnMs, screenOffMs)
            // The light finish has a light screen.
            if (withTime) phone.setImageViewBitmap(R.id.widget_phone_ring, ringText(context, boxWdp, screenOnMs, screenOffMs, sot, isDark))
            else phone.setViewVisibility(R.id.widget_phone_ring, android.view.View.GONE)
            views.removeAllViews(R.id.widget_visual)
            views.addView(R.id.widget_visual, phone)
        }
        fun cycles(maxSp: Float, roomDp: Float) {
            val (name, count) = cycleLine(context, batteryInfo)
            views.setTextViewText(R.id.widget_metric, android.text.SpannableString("$name $count").apply {
                val from = name.length + 1
                setSpan(android.text.style.StyleSpan(Typeface.BOLD), from, length, 0)
                setSpan(android.text.style.ForegroundColorSpan(Color.parseColor(if (isDark) "#F1F4FA" else "#0E1220")), from, length, 0)
            })
            fitTextSize(context, views, R.id.widget_metric, "$name $count", maxSp = maxSp, widthDp = room(roomDp))
        }

        // The device's name over the time; without the brand if both don't fit.
        fun device(roomDp: Float) {
            // Locale.ROOT: the Turkish locale would turn "vivo" into "VİVO".
            val model = identity?.model.orEmpty().trim().uppercase(Locale.ROOT)
            val full = "${identity?.brand.orEmpty()} $model".trim().uppercase(Locale.ROOT)
            val name = if (model.isEmpty() || fits(context, full, 9f, room(roomDp), CAPTION_SPACING)) full else model
            views.setTextViewText(R.id.widget_device, name)
            views.setViewVisibility(R.id.widget_device, if (name.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)
            fitTextSize(context, views, R.id.widget_device, name, maxSp = 11f, widthDp = room(roomDp), letterSpacing = CAPTION_SPACING)
        }

        when (targetLayoutResId) {
            R.layout.widget_4x2 -> {
                waves(44)
                phone(78, 150)
                time(40f, 15f, 200f)
                cycles(12.5f, 200f)
                device(200f)
            }
            R.layout.widget_4x4 -> {
                waves(64)
                phone(150, 288)
                time(48f, 16f, 140f, stacked = true)
                cycles(14f, 280f)
                device(140f)
            }
            R.layout.widget_2x4 -> {
                waves(40)
                phone(104, 199)
                time(30f, 13f, 140f)
                cycles(12f, 140f)
                device(140f)
            }
            R.layout.widget_1x4 -> {
                waves(40)
                ring(74)
                // One column wide; a long label takes two lines.
                time(26f, 12f, 62f, stacked = true, labelRoomDp = 96f)
            }
            R.layout.widget_4x1 -> {
                waves(24)
                ring(76)
                // A small phone at the end (owner's choice, 2026-12), its 40 x 76 dp box shrunk by
                // padding in a launcher's low rows; none where the time needs the width.
                val withPhone = widthDp !in 1 until 250
                views.setViewVisibility(R.id.widget_visual, vis(withPhone))
                if (withPhone) {
                    val high = if (heightDp > 0) (heightDp - 12).coerceIn(40, 76) else 76
                    val wide = Math.round(high * 40f / 76)
                    val d = context.resources.displayMetrics.density
                    val (x, y) = ((40 - wide) * d / 2).toInt() to ((76 - high) * d / 2).toInt()
                    views.setViewPadding(R.id.widget_visual, x, y, x, y)
                    phone(wide, high, withTime = false)
                }
                time(30f, 13f, if (withPhone) 156f else 200f)
            }
            R.layout.widget_2x1 -> {
                waves(24)
                ring(58)
                // "12 h 48 min" in a narrow cell: over each other, or it would be tiny or cut.
                time(21f, 12f, 74f, stacked = !fits(context, sot, 13f, room(74f)))
            }
            else -> { // widget_2x2: the ring alone, the texts in it
                waves(40)
                ring(150)
            }
        }
        applyTextColors(views, targetLayoutResId, isDark)
        return views
    }

    /** The charge-cycle line's name and count (BatteryInfo.cycleSource). */
    internal fun cycleLine(context: Context, batteryInfo: BatteryInfo): Pair<String, String> =
        t(
            context,
            if (batteryInfo.cycleSource == BatteryInfo.CycleSource.ESTIMATE) R.string.metric_est_cycles else R.string.wm_cycles_short
        ) to batteryInfo.shownCycles

    /** Text colours; the XML holds the dark-stage colours, so light needs them all. */
    private fun applyTextColors(views: RemoteViews, layout: Int, isDark: Boolean) {
        if (layout == R.layout.widget_2x2) return // its texts are drawn in the ring
        views.setTextColor(R.id.widget_sot, Color.parseColor(if (isDark) "#F1F4FA" else "#0E1220"))
        val dim = Color.parseColor(if (isDark) "#AAB3C8" else "#4E5668")
        views.setTextColor(R.id.widget_label1, dim)
        if (layout == R.layout.widget_4x4 || layout == R.layout.widget_4x2 || layout == R.layout.widget_2x4) {
            views.setTextColor(R.id.widget_metric, dim)
            views.setTextColor(R.id.widget_device, dim)
        }
    }

    /** Whether bold [text] at [sp] fits into [widthDp]. */
    private fun fits(context: Context, text: String, sp: Float, widthDp: Float, letterSpacing: Float = 0f): Boolean {
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            this.letterSpacing = letterSpacing
            textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, metrics)
        }
        return paint.measureText(text) <= widthDp * metrics.density
    }

    private fun fitTextSize(context: Context, views: RemoteViews, id: Int, text: String, maxSp: Float, widthDp: Float, minSp: Float = 8f, bold: Boolean = true, letterSpacing: Float = 0f) {
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; this.letterSpacing = letterSpacing }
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
            if (small.textSize < (if (textOnly) 5.5f else 7.5f) * density || big.textSize < 10.5f * density) {
                // Too small to read here: the time alone, "1sa" over "35dk", so each part can be
                // twice as big.
                val parts = Fmt.durationLines(centerText)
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
        /** The device name's letter spacing, as in the widget layouts. */
        private const val CAPTION_SPACING = 0.1f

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

        private val wavesCache = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()

        private val sizes = listOf(
            ScreenPulseWidgetProvider2x2::class.java to R.layout.widget_2x2,
            ScreenPulseWidgetProvider4x2::class.java to R.layout.widget_4x2,
            ScreenPulseWidgetProvider4x4::class.java to R.layout.widget_4x4,
            ScreenPulseWidgetProvider2x4::class.java to R.layout.widget_2x4,
            ScreenPulseWidgetProvider1x4::class.java to R.layout.widget_1x4,
            ScreenPulseWidgetProvider4x1::class.java to R.layout.widget_4x1,
            ScreenPulseWidgetProvider2x1::class.java to R.layout.widget_2x1
        ) + PowerWidgets.sizes

        /** Every placed widget and its layout. */
        private fun placed(context: Context): List<Pair<Int, Int>> = try {
            val manager = AppWidgetManager.getInstance(context)
            sizes.flatMap { (provider, layout) ->
                manager.getAppWidgetIds(android.content.ComponentName(context, provider)).map { it to layout }
            }
        } catch (t: Throwable) {
            emptyList()
        }

        fun hasWidgets(context: Context): Boolean = placed(context).isNotEmpty()

        private val refreshLock = kotlinx.coroutines.sync.Mutex()
        private var lastRefresh = 0L

        /** The placed Watt widgets; null: ask again (one was added, removed or resized). */
        @Volatile private var livePower: List<Pair<Int, Int>>? = null
        private var shownPower = ""

        /** For the Watt widgets' cycle count between two full refreshes. */
        @Volatile private var lastBattery: BatteryInfo? = null

        /** The Watt widgets' power texts alone, every few seconds while the screen is on and the
         *  always-on notification keeps the process alive (LockScreenNotificationService), and with
         *  the Widgets page's own [now], so that going home shows the number just seen there.
         *  Returns whether the phone is on the charger. */
        suspend fun refreshPower(context: Context, now: com.example.data.battery.PowerReading? = null): Boolean {
            val targets = livePower ?: placed(context).filter { PowerWidgets.isPower(it.second) }.also { livePower = it }
            if (targets.isEmpty()) return false
            var charging = false
            refreshLock.lock()
            try {
                val reading = now ?: com.example.data.battery.PowerMeter.read(context)
                charging = reading.fromCharger
                val shown = PowerWidgets.shown(reading)
                if (shown == shownPower) return charging
                val isDark = (context.applicationContext as? ScreenPulseApplication)?.settingsManager?.isDarkTheme?.first() ?: true
                val chosen = chosenLook(context)
                val battery = lastBattery ?: (context.applicationContext as ScreenPulseApplication).repository.getBatteryInfo().also { lastBattery = it }
                val manager = AppWidgetManager.getInstance(context)
                for ((id, layout) in targets) {
                    val (width, height) = cellSize(manager, id)
                    manager.partiallyUpdateAppWidget(id, PowerWidgets.powerOnly(context, layout, reading, battery, isDark, width, height, PowerLooks.of(context, id, chosen)))
                }
                shownPower = shown
            } catch (_: Exception) {
                // The next tick or the minute's refresh draws them.
            } finally {
                refreshLock.unlock()
            }
            return charging
        }

        /** Gives the widget [id] its [look] and draws it so. */
        internal suspend fun setPowerLook(context: Context, id: Int, look: PowerLook) {
            refreshLock.lock()
            try {
                PowerLooks.set(context, id, look)
                draw(context, placed(context).filter { it.first == id && PowerWidgets.isPower(it.second) })
            } finally {
                refreshLock.unlock()
            }
        }

        /** The Widgets page's choice is about to change: the placed ones keep what they show. */
        internal suspend fun keepLooks(context: Context) =
            PowerLooks.settle(context, placed(context).filter { PowerWidgets.isPower(it.second) }.map { it.first }, chosenLook(context))

        /** The look picked on the Widgets page: a new widget's. */
        private suspend fun chosenLook(context: Context): PowerLook = try {
            (context.applicationContext as? ScreenPulseApplication)?.settingsManager?.powerLook?.first()
        } catch (_: Exception) {
            null
        } ?: PowerLook.DEFAULT

        /** A widget's width and height in dp on an upright phone; 0 = the launcher doesn't say. */
        private fun cellSize(manager: AppWidgetManager, id: Int): Pair<Int, Int> {
            val options = manager.getAppWidgetOptions(id)
            return (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0) to
                (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0)
        }

        /** Redraws every widget right here, without a broadcast (those can wait in a queue), for
         *  callers whose process stays alive meanwhile. Skipped when the last one is younger than
         *  [minAgeMs]: several clocks (service, app, alarm) can tick together. */
        suspend fun refreshAll(context: Context, minAgeMs: Long = 0L) {
            refreshLock.lock()
            try {
                val now = android.os.SystemClock.elapsedRealtime()
                if (minAgeMs > 0 && lastRefresh > 0 && now - lastRefresh < minAgeMs) return
                val targets = placed(context)
                if (targets.isEmpty()) return
                draw(context, targets)
                lastRefresh = now
            } finally {
                refreshLock.unlock()
            }
        }

        /** Draws the widgets [targets] (id, layout) with the current figures. What they show stays
         *  until the new picture is ready: no empty layout in between, it flashed at every refresh. */
        private suspend fun draw(context: Context, targets: List<Pair<Int, Int>>) {
            if (targets.isEmpty()) return
            val app = context.applicationContext as? ScreenPulseApplication ?: return
            val repository = app.repository
            val settingsManager = app.settingsManager
            try {
                try {
                    repository.checkAndUpdateChargeTransition()
                } catch (t: Throwable) {
                    t.printStackTrace()
                }

                val batteryInfo = try {
                    repository.getBatteryInfo().also { lastBattery = it }
                } catch (t: Throwable) {
                    BatteryInfo(
                        percentage = 50,
                        isCharging = false,
                        chargingStatus = L10n.s(context, R.string.status_discharging),
                        voltage = 3.8f,
                        temperature = 25.0f,
                        health = L10n.s(context, R.string.health_good),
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
                val identity = try {
                    DeviceIdentity.resolve(context) // cached inside; honours a custom name
                } catch (t: Throwable) {
                    null
                }
                val provider = ScreenPulseWidgetProvider()
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val power = if (targets.any { PowerWidgets.isPower(it.second) }) com.example.data.battery.PowerMeter.read(context) else null
                val chosen = chosenLook(context)
                shownPower = "" // whatever the last tick sent, the next one sends again
                targets.forEach { (widgetId, layout) ->
                    try {
                        val views = if (power != null && PowerWidgets.isPower(layout)) {
                            val (width, height) = cellSize(appWidgetManager, widgetId)
                            PowerWidgets.views(context, layout, power, batteryInfo, cleanScreenOn, cleanScreenOff, isDark, width, height, PowerLooks.of(context, widgetId, chosen))
                        } else provider.populateWidgetViews(
                            heightDp = cellSize(appWidgetManager, widgetId).second,
                            context = context,
                            targetLayoutResId = layout,
                            batteryInfo = batteryInfo,
                            screenOnMs = cleanScreenOn,
                            screenOffMs = cleanScreenOff,
                            isDark = isDark,
                            widthDp = appWidgetManager.getAppWidgetOptions(widgetId)
                                ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0,
                            identity = identity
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
                    } catch (t: Throwable) {
                        t.printStackTrace() // one widget must not keep the others from refreshing
                    }
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }

        fun updateAllWidgets(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                for ((providerClass, _) in sizes) {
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