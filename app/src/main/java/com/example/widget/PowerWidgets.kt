package com.example.widget

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.battery.PowerReading
import com.example.i18n.Fmt
import com.example.i18n.L10n
import java.util.Locale

/**
 * The "Watt" widgets, one per size: a box with the watts going into the battery (or out of it, on
 * battery) and one with the screen-on ring. Drawn whole about once a minute like the others;
 * in between only the power texts are sent ([powerOnly]).
 */
internal object PowerWidgets {
    val sizes = listOf(
        PowerWidgetProvider2x2::class.java to R.layout.widget_power_2x2,
        PowerWidgetProvider4x2::class.java to R.layout.widget_power_4x2,
        PowerWidgetProvider4x4::class.java to R.layout.widget_power_4x4,
        PowerWidgetProvider2x4::class.java to R.layout.widget_power_2x4,
        PowerWidgetProvider1x4::class.java to R.layout.widget_power_1x4,
        PowerWidgetProvider4x1::class.java to R.layout.widget_power_4x1,
        PowerWidgetProvider2x1::class.java to R.layout.widget_power_2x1
    )
    private val layouts = sizes.map { it.second }.toSet()

    fun isPower(layout: Int) = layout in layouts

    /** The whole widget. [widthDp], [heightDp]: its size on the launcher, 0 = unknown. */
    fun views(
        context: Context, layout: Int, reading: PowerReading, screenOnMs: Long, screenOffMs: Long,
        isDark: Boolean, widthDp: Int = 0, heightDp: Int = 0
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layout)
        views.setInt(R.id.widget_root, "setBackgroundResource", if (isDark) R.drawable.widget_background else R.drawable.widget_background_light)
        val card = if (isDark) R.drawable.widget_card else R.drawable.widget_card_light
        views.setInt(R.id.power_card, "setBackgroundResource", card)
        views.setInt(R.id.power_screen_card, "setBackgroundResource", card)

        val sot = Fmt.duration(context, screenOnMs)
        val label = L10n.s(context, R.string.label_screen_on)
        fun ring(sizeDp: Int, withText: Boolean) = views.setImageViewBitmap(
            R.id.widget_ring,
            ScreenPulseWidgetProvider().drawSunRing(context, sizeDp, screenOnMs, screenOffMs, if (withText) sot else null, isDark)
        )
        fun time(maxSp: Float, roomDp: Float, stacked: Boolean, labelSp: Float, labelLines: Int) {
            val room = room(layout, roomDp, widthDp)
            val lines = if (stacked || size(context, sot, maxSp, room, 6f) < 12f) Fmt.durationLines(sot) else listOf(sot)
            // No room beside the ring (a launcher with narrow cells or low rows): the time in the ring.
            if (layout != R.layout.widget_power_1x4) {
                val inRing = lines.minOf { size(context, it, maxSp, room, 6f) } < 12f || (lines.size > 1 && heightDp in 1 until if (layout == R.layout.widget_power_4x1) 86 else 160)
                views.setViewVisibility(R.id.power_ring_beside, if (inRing) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.power_ring_alone, if (inRing) View.VISIBLE else View.GONE)
                if (inRing) views.setImageViewBitmap(
                    R.id.power_ring_alone, ScreenPulseWidgetProvider().drawSunRing(context, 66, screenOnMs, screenOffMs, sot, isDark)
                )
            }
            // No-break spaces: "25 min" broken in two would push its end out of the box.
            views.setTextViewText(R.id.widget_sot, lines.joinToString("\n") { it.replace(' ', '\u00A0') })
            views.setTextViewTextSize(R.id.widget_sot, TypedValue.COMPLEX_UNIT_SP, lines.minOf { size(context, it, maxSp, room, 9f) })
            views.setTextColor(R.id.widget_sot, strong(isDark))
            views.setTextViewText(R.id.widget_label1, label)
            views.setTextViewTextSize(R.id.widget_label1, TypedValue.COMPLEX_UNIT_SP, size(context, label, labelSp, room, 8f, bold = false, lines = labelLines))
            views.setTextColor(R.id.widget_label1, dim(isDark))
        }
        when (layout) {
            R.layout.widget_power_4x4 -> ring(180, true)
            R.layout.widget_power_4x2 -> ring(132, true)
            R.layout.widget_power_2x4 -> ring(128, true)
            R.layout.widget_power_2x1 -> ring(66, true)
            R.layout.widget_power_2x2 -> { ring(60, false); time(17f, 51f, true, 10.5f, 2) }
            R.layout.widget_power_4x1 -> { ring(54, false); time(16f, 72f, false, 10.5f, 1) }
            R.layout.widget_power_1x4 -> { ring(58, false); time(18f, 57f, true, 10.5f, if (heightDp in 1..319) 1 else 2) }
        }
        power(context, views, layout, reading, isDark, widthDp, heightDp)
        return views
    }

    /** Just the power texts, for AppWidgetManager.partiallyUpdateAppWidget: no pictures. */
    fun powerOnly(context: Context, layout: Int, reading: PowerReading, isDark: Boolean, widthDp: Int = 0, heightDp: Int = 0): RemoteViews =
        RemoteViews(context.packageName, layout).also { power(context, it, layout, reading, isDark, widthDp, heightDp) }

    /** What the widgets show of [r]: the same text means nothing to send. */
    fun shown(r: PowerReading): String = listOf(r.state, watts(r), amps(r), volts(r), r.percent).joinToString("|")

    private fun watts(r: PowerReading) = r.watts?.let { number(if (it < 99.95f) "%.1f" else "%.0f", it) }
    private fun amps(r: PowerReading) = r.amps?.let { number("%.2f", it) + " A" } ?: "—"
    private fun volts(r: PowerReading) = r.volts?.let { number("%.2f", it) + " V" }
    private fun number(format: String, value: Float) = String.format(Locale.getDefault(), format, value)

    private fun power(context: Context, views: RemoteViews, layout: Int, r: PowerReading, isDark: Boolean, widthDp: Int, heightDp: Int) {
        fun text(id: Int, text: String, maxSp: Float, roomDp: Float, color: Int, bold: Boolean = false, lines: Int = 1, minSp: Float = 8f) {
            views.setTextViewText(id, text)
            views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size(context, text, maxSp, room(layout, roomDp, widthDp), minSp, bold, lines))
            views.setTextColor(id, color)
        }
        val accent = Color.parseColor(
            if (r.fromCharger) (if (isDark) "#FFD34D" else "#B27700") else (if (isDark) "#4FD8E8" else "#0B8496")
        )
        val watts = watts(r)
        fun value(maxSp: Float, roomDp: Float) {
            val full = if (watts == null) "—" else "$watts W"
            // The unit is half as big: measured as one more digit.
            views.setTextViewText(R.id.power_value, android.text.SpannableString(full).apply {
                if (watts != null) setSpan(android.text.style.RelativeSizeSpan(0.52f), watts.length, length, 0)
            })
            views.setTextViewTextSize(R.id.power_value, TypedValue.COMPLEX_UNIT_SP, size(context, if (watts == null) full else watts + "00", maxSp, room(layout, roomDp, widthDp), 11f))
            views.setTextColor(R.id.power_value, if (watts == null) dim(isDark) else accent)
        }
        val state = L10n.s(
            context,
            when (r.state) {
                PowerReading.State.BATTERY -> R.string.power_draining
                PowerReading.State.CHARGING -> R.string.status_charging
                PowerReading.State.FAST -> R.string.power_fast
                PowerReading.State.SUPER_FAST -> R.string.power_super_fast
                PowerReading.State.FULL -> R.string.status_full
                PowerReading.State.NOT_CHARGING -> R.string.status_not_charging
            }
        )
        fun title(maxSp: Float, roomDp: Float) = text(
            R.id.power_title,
            L10n.s(context, if (r.fromCharger) R.string.power_in else R.string.power_out).uppercase(Locale.getDefault()),
            maxSp, roomDp, dim(isDark), bold = true, minSp = 7f
        )
        val percent = r.percent?.let { Fmt.percent(context, it) }
        val battery = L10n.s(context, R.string.detail_battery_title)
        // Short launcher rows: the extra line would push the watts out of the box.
        fun extra(maxSp: Float, roomDp: Float, minHeightDp: Int) {
            text(R.id.power_extra, listOfNotNull(percent?.let { "$battery $it" }, volts(r)).joinToString(" · "), maxSp, roomDp, dim(isDark))
            views.setViewVisibility(R.id.power_extra, if (heightDp in 1 until minHeightDp) View.GONE else View.VISIBLE)
        }
        views.setInt(R.id.power_bolt, "setColorFilter", accent)
        when (layout) {
            R.layout.widget_power_4x4 -> {
                title(12f, 104f)
                value(46f, 121f)
                text(R.id.power_state, state, 14.5f, 121f, soft(isDark), lines = 2)
                val rows = listOf(
                    Triple(R.id.power_k1, R.id.power_v1, battery to (percent ?: "—")),
                    Triple(R.id.power_k2, R.id.power_v2, L10n.s(context, R.string.voltage) to (volts(r) ?: "—")),
                    Triple(R.id.power_k3, R.id.power_v3, L10n.s(context, R.string.power_current) to amps(r))
                )
                for ((k, v, row) in rows) {
                    text(k, row.first, 13f, 68f, dim(isDark))
                    text(v, row.second, 13f, 50f, strong(isDark), bold = true)
                }
            }
            R.layout.widget_power_4x2 -> {
                title(11f, 98f)
                value(38f, 114f)
                text(R.id.power_state, state, 13f, 114f, soft(isDark), lines = 2)
                extra(12f, 114f, 150)
            }
            R.layout.widget_power_2x4 -> {
                title(11f, 94f)
                value(35f, 111f)
                text(R.id.power_state, state, 12.5f, 111f, soft(isDark), lines = 2)
                extra(12f, 111f, 280)
            }
            R.layout.widget_power_2x2 -> {
                value(24f, 86f)
                text(R.id.power_state, state, 10.5f, 86f, dim(isDark), lines = 2)
            }
            R.layout.widget_power_4x1 -> {
                value(25f, 94f)
                text(R.id.power_state, state, 11f, 94f, dim(isDark), lines = if (heightDp in 1..79) 1 else 2)
            }
            R.layout.widget_power_2x1 -> {
                val short = heightDp in 1..79
                views.setViewVisibility(R.id.power_bolt, if (short) View.GONE else View.VISIBLE)
                value(19f, 62f)
                text(R.id.power_state, state, 9f, 62f, dim(isDark), lines = 2, minSp = 7f)
            }
            R.layout.widget_power_1x4 -> {
                value(21f, 58f)
                text(R.id.power_state, state, 11f, 58f, soft(isDark), lines = 2)
                val more = listOfNotNull(percent, volts(r))
                views.setTextViewText(R.id.power_extra, more.joinToString("\n"))
                views.setTextColor(R.id.power_extra, dim(isDark))
                views.setViewVisibility(R.id.power_extra, if (heightDp in 1..279) View.GONE else View.VISIBLE)
            }
        }
    }

    private fun strong(isDark: Boolean) = Color.parseColor(if (isDark) "#F1F4FA" else "#0E1220")
    private fun soft(isDark: Boolean) = Color.parseColor(if (isDark) "#E3E8F4" else "#2A3142")
    private fun dim(isDark: Boolean) = Color.parseColor(if (isDark) "#AAB3C8" else "#4E5668")

    /** The rooms are for the usual 80dp cells; narrower ones (five columns) take it from the texts. */
    private fun room(layout: Int, dp: Float, widthDp: Int): Float {
        val (usual, boxes) = when (layout) {
            R.layout.widget_power_1x4 -> 80 to 1
            R.layout.widget_power_2x2, R.layout.widget_power_2x4 -> 160 to 1
            R.layout.widget_power_2x1 -> 160 to 2
            else -> 320 to 2
        }
        return if (widthDp in 1 until usual) (dp - (usual - widthDp) / boxes.toFloat()).coerceAtLeast(32f) else dp
    }

    /** The biggest size up to [maxSp] at which [text] fits [widthDp] in at most [lines] lines. */
    private fun size(context: Context, text: String, maxSp: Float, widthDp: Float, minSp: Float, bold: Boolean = true, lines: Int = 1): Float {
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        val width = widthDp * metrics.density
        val words = if (lines > 1) text.split(' ') else listOf(text)
        var sp = maxSp
        while (sp > minSp) {
            paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            var used = 1
            var line = ""
            for (word in words) {
                val longer = if (line.isEmpty()) word else "$line $word"
                if (line.isEmpty() || paint.measureText(longer) <= width) line = longer else { used++; line = word }
            }
            if (used <= lines && words.all { paint.measureText(it) <= width }) break
            sp -= 0.5f
        }
        return sp
    }
}

class PowerWidgetProvider2x2 : ScreenPulseWidgetProvider(R.layout.widget_power_2x2)
class PowerWidgetProvider4x2 : ScreenPulseWidgetProvider(R.layout.widget_power_4x2)
class PowerWidgetProvider4x4 : ScreenPulseWidgetProvider(R.layout.widget_power_4x4)
class PowerWidgetProvider2x4 : ScreenPulseWidgetProvider(R.layout.widget_power_2x4)
class PowerWidgetProvider1x4 : ScreenPulseWidgetProvider(R.layout.widget_power_1x4)
class PowerWidgetProvider4x1 : ScreenPulseWidgetProvider(R.layout.widget_power_4x1)
class PowerWidgetProvider2x1 : ScreenPulseWidgetProvider(R.layout.widget_power_2x1)
