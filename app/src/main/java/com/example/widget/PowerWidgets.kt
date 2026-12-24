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
import com.example.data.model.BatteryInfo
import com.example.i18n.Fmt
import com.example.i18n.L10n
import java.util.Locale

/** How the Watt widgets draw the power (the owner's four looks), picked on the Widgets page for
 *  the next one to add; each keeps its own ([PowerLooks]). */
enum class PowerLook(val key: String) {
    /** The watts in a ring of running light, the sun ring's sibling. */
    RING("ring"),
    /** Waves of light along the bottom of the box. */
    WAVE("wave"),
    /** A neon lightning bolt with light running round it. */
    BOLT("bolt"),
    /** The box filled with liquid as high as the battery's charge. */
    FILL("fill");

    companion object {
        val DEFAULT = RING
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * The "Watt" widgets, one per size: a box with the watts going into the battery (or out of it, on
 * battery) and one with the screen-on ring. Drawn whole about once a minute like the others;
 * in between only the power texts are sent ([powerOnly]). The moving parts (tools/power_looks.py)
 * are a ProgressBar's indeterminate drawable, like the notification's waves: the system plays
 * them. All of them lie in the layout, one shown: replaced views would start over every minute.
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

    /** The ring look puts the texts elsewhere, so it has layouts of its own. */
    private val ringLayouts = mapOf(
        R.layout.widget_power_2x2 to R.layout.widget_power_ring_2x2,
        R.layout.widget_power_4x2 to R.layout.widget_power_ring_4x2,
        R.layout.widget_power_4x4 to R.layout.widget_power_ring_4x4,
        R.layout.widget_power_2x4 to R.layout.widget_power_ring_2x4,
        R.layout.widget_power_1x4 to R.layout.widget_power_ring_1x4,
        R.layout.widget_power_4x1 to R.layout.widget_power_ring_4x1,
        R.layout.widget_power_2x1 to R.layout.widget_power_ring_2x1
    )

    private fun drawn(layout: Int, look: PowerLook) = if (look == PowerLook.RING) ringLayouts.getValue(layout) else layout

    fun isPower(layout: Int) = layout in layouts

    /** The whole widget. [battery]: for the charge cycles. [widthDp], [heightDp]: its size on the launcher, 0 = unknown. */
    fun views(
        context: Context, layout: Int, reading: PowerReading, battery: BatteryInfo, screenOnMs: Long, screenOffMs: Long,
        isDark: Boolean, widthDp: Int = 0, heightDp: Int = 0, look: PowerLook = PowerLook.DEFAULT
    ): RemoteViews {
        val views = RemoteViews(context.packageName, drawn(layout, look))
        views.setInt(R.id.widget_root, "setBackgroundResource", if (isDark) R.drawable.widget_background else R.drawable.widget_background_light)
        val card = if (isDark) R.drawable.widget_card else R.drawable.widget_card_light
        // The other widgets' wave lines, unless the look draws something of its own down there.
        val waves = if (isDark) R.drawable.widget_card_waves else R.drawable.widget_card_waves_light
        views.setInt(R.id.power_card, "setBackgroundResource", if (look == PowerLook.RING) waves else card)
        views.setInt(R.id.power_screen_card, "setBackgroundResource", waves)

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
                // Launchers with five columns: too narrow for the time, or for "Screen on" in some languages.
                val real = roomDp - lost(layout, widthDp)
                val inRing = real < 32f || size(context, label, 8f, real, 7.5f, bold = false, lines = labelLines) < 8f || lines.minOf { size(context, it, maxSp, room, 6f) } < 12f || (lines.size > 1 && heightDp in 1 until if (layout == R.layout.widget_power_4x1) 86 else 160)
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
        power(context, views, layout, reading, battery, isDark, widthDp, heightDp, look)
        return views
    }

    /** Just the power texts, for AppWidgetManager.partiallyUpdateAppWidget: no pictures. */
    fun powerOnly(
        context: Context, layout: Int, reading: PowerReading, battery: BatteryInfo, isDark: Boolean,
        widthDp: Int = 0, heightDp: Int = 0, look: PowerLook = PowerLook.DEFAULT
    ): RemoteViews = RemoteViews(context.packageName, drawn(layout, look)).also { power(context, it, layout, reading, battery, isDark, widthDp, heightDp, look) }

    /** What the widgets show of [r]: the same text means nothing to send. */
    fun shown(r: PowerReading): String = listOf(r.state, watts(r), amps(r), volts(r), r.percent).joinToString("|")

    private fun watts(r: PowerReading) = r.watts?.let { watts(it) }
    private fun amps(r: PowerReading) = r.amps?.let { number("%.2f", it) + " A" } ?: "—"
    private fun volts(r: PowerReading) = r.volts?.let { number("%.2f", it) + " V" }
    /** "30,6", from 100 on without the decimal. */
    internal fun watts(value: Float) = number(if (value < 99.95f) "%.1f" else "%.0f", value)

    /** "61 W", for the highest and the average ones; small ones keep a decimal ("3,9 W"). */
    internal fun roundWatts(value: Float) = number(if (value < 9.95f) "%.1f" else "%.0f", value) + " W"

    internal fun stateLabel(state: PowerReading.State) = when (state) {
        PowerReading.State.BATTERY -> R.string.power_draining
        PowerReading.State.CHARGING -> R.string.status_charging
        PowerReading.State.FAST -> R.string.power_fast
        PowerReading.State.SUPER_FAST -> R.string.power_super_fast
        PowerReading.State.FULL -> R.string.status_full
        PowerReading.State.NOT_CHARGING -> R.string.status_not_charging
    }

    private fun number(format: String, value: Float) = String.format(Locale.getDefault(), format, value)

    /** The power box's height in dp ([heightDp]: the widget's, 0 = usual cells). */
    private fun boxHeight(layout: Int, heightDp: Int): Float {
        fun h(rows: Int) = (if (heightDp > 0) heightDp else rows * 92).toFloat()
        return when (layout) {
            R.layout.widget_power_4x4 -> (h(4) - 33) * 0.4f
            R.layout.widget_power_4x2 -> h(2) - 24
            R.layout.widget_power_2x4 -> (h(4) - 30) / 2
            R.layout.widget_power_1x4 -> (h(4) - 21) / 2
            R.layout.widget_power_2x2 -> (h(2) - 28) / 2
            R.layout.widget_power_4x1 -> h(1) - 18
            else -> h(1) - 14
        }
    }

    /** Shows the look's moving part in the way's colour, still where the system doesn't play it. */
    private fun effects(context: Context, views: RemoteViews, layout: Int, r: PowerReading, heightDp: Int, look: PowerLook) {
        val play = ScreenPulseWidgetProvider.framesPlay()
        val into = r.fromCharger
        fun show(id: Int, on: Boolean) = views.setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
        fun part(inId: Int, outId: Int, stillId: Int, inStill: Int, outStill: Int) {
            show(inId, play && into)
            show(outId, play && !into)
            show(stillId, !play)
            if (!play) views.setImageViewResource(stillId, if (into) inStill else outStill)
        }
        val box = boxHeight(layout, heightDp)
        fun top(id: Int, dp: Float) = views.setViewPadding(id, 0, (dp * context.resources.displayMetrics.density).toInt(), 0, 0)
        if (look == PowerLook.RING) {
            part(R.id.power_spin_in, R.id.power_spin_out, R.id.power_spin_still, R.drawable.power_spin_in, R.drawable.power_spin_out)
            return
        }
        show(R.id.power_wave_box, look == PowerLook.WAVE)
        show(R.id.power_neon_box, look == PowerLook.BOLT)
        show(R.id.power_fill_box, look == PowerLook.FILL && r.percent != null)
        when (look) {
            PowerLook.WAVE -> {
                part(R.id.power_wave_in, R.id.power_wave_out, R.id.power_wave_still, R.drawable.power_wave_in, R.drawable.power_wave_out)
                top(
                    R.id.power_wave_box,
                    box * when (layout) {
                        R.layout.widget_power_4x2 -> 0.60f
                        R.layout.widget_power_2x4 -> 0.62f
                        R.layout.widget_power_1x4 -> 0.75f
                        R.layout.widget_power_4x4 -> 0.58f
                        else -> 0.48f
                    }
                )
            }
            PowerLook.BOLT -> part(R.id.power_neon_in, R.id.power_neon_out, R.id.power_neon_still, R.drawable.power_neon_in, R.drawable.power_neon_out)
            else -> {
                part(R.id.power_crest_in, R.id.power_crest_out, R.id.power_crest_still, R.drawable.power_crest_in, R.drawable.power_crest_out)
                views.setImageViewResource(R.id.power_fill_body, if (into) R.drawable.power_fill_in else R.drawable.power_fill_out)
                show(R.id.power_bubbles, play && (r.state == PowerReading.State.CHARGING || r.state == PowerReading.State.FAST || r.state == PowerReading.State.SUPER_FAST))
                // The surface lies 7dp under the padding; a full box keeps clear of its round corners.
                val level = (r.percent ?: 0).coerceIn(0, 100) / 100f
                top(R.id.power_fill_box, (box * (1 - level) - 7).coerceIn(8f, (box - 20).coerceAtLeast(8f)))
            }
        }
    }

    private fun power(context: Context, views: RemoteViews, layout: Int, r: PowerReading, battery: BatteryInfo, isDark: Boolean, widthDp: Int, heightDp: Int, look: PowerLook) {
        effects(context, views, layout, r, heightDp, look)
        fun text(id: Int, text: String, maxSp: Float, roomDp: Float, color: Int, bold: Boolean = false, lines: Int = 1, minSp: Float = 8f) {
            views.setTextViewText(id, text)
            views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, size(context, text, maxSp, room(layout, roomDp, widthDp), minSp, bold, lines))
            views.setTextColor(id, color)
        }
        val accent = Color.parseColor(
            if (r.fromCharger) (if (isDark) "#FFD34D" else "#B27700") else (if (isDark) "#4FD8E8" else "#0B8496")
        )
        val watts = watts(r)
        fun value(maxSp: Float, roomDp: Float, minSp: Float = 11f) {
            val full = if (watts == null) "—" else "$watts W"
            // The unit is half as big: measured as one more digit.
            views.setTextViewText(R.id.power_value, android.text.SpannableString(full).apply {
                if (watts != null) setSpan(android.text.style.RelativeSizeSpan(0.52f), watts.length, length, 0)
            })
            views.setTextViewTextSize(R.id.power_value, TypedValue.COMPLEX_UNIT_SP, size(context, if (watts == null) full else watts + "00", maxSp, room(layout, roomDp, widthDp), minSp))
            views.setTextColor(R.id.power_value, if (watts == null) dim(isDark) else accent)
        }
        val state = L10n.s(context, stateLabel(r.state))
        // The charge cycles in the battery level's place (owner's choice, 2026-12): the phone's own
        // count or the typed one, else the estimate.
        val (cycleName, cycles) = ScreenPulseWidgetProvider().cycleLine(context, battery)
        fun fits(text: String, sp: Float, roomDp: Float, lines: Int = 1) =
            size(context, text, sp, room(layout, roomDp, widthDp), sp - 0.5f, bold = false, lines = lines) == sp
        /** Without room for "Estimated cycles" just "Cycles": the count's "~" still says it. */
        fun cycleLabel(sp: Float, roomDp: Float, lines: Int = 1, tail: String = "") =
            if (fits(cycleName + tail, sp, roomDp, lines)) cycleName else L10n.s(context, R.string.wm_cycles_short)
        fun rows() {
            // The count is shorter than volts and amperes: more room for its name.
            text(R.id.power_k1, cycleLabel(8f, 84f), 13f, 84f, dim(isDark))
            text(R.id.power_v1, cycles, 13f, 34f, strong(isDark), bold = true)
            val rows = listOf(
                Triple(R.id.power_k2, R.id.power_v2, L10n.s(context, R.string.voltage) to (volts(r) ?: "—")),
                Triple(R.id.power_k3, R.id.power_v3, L10n.s(context, R.string.power_current) to amps(r))
            )
            for ((k, v, row) in rows) {
                text(k, row.first, 13f, 68f, dim(isDark))
                text(v, row.second, 13f, 50f, strong(isDark), bold = true)
            }
        }
        /** The 1x4 column. */
        fun tall() {
            value(21f, 58f)
            text(R.id.power_state, state, 11f, 58f, soft(isDark), lines = 2, minSp = 6.5f)
            // Two lines: the cycles and the volts, or the estimate's long name alone. Lower rows have
            // room for one, and for none of the higher Arabic ones.
            val low = heightDp in 1..339
            val volts = volts(r)
            val line = "$cycleName $cycles"
            if (!low && volts != null && fits(line, 9f, 58f)) {
                text(R.id.power_extra, line, 12f, 58f, dim(isDark))
                views.setTextViewText(R.id.power_extra, line.replace(' ', '\u00A0') + "\n" + volts)
            } else {
                val lines = if (low) 1 else 2
                text(R.id.power_extra, cycleLabel(8f, 58f, lines, " $cycles") + " " + cycles, 12f, 58f, dim(isDark), lines = lines)
            }
            views.setViewVisibility(R.id.power_extra, if (look == PowerLook.WAVE || heightDp in 1..309 || (low && Locale.getDefault().language == "ar")) View.GONE else View.VISIBLE)
        }
        fun title(maxSp: Float, roomDp: Float) = text(
            R.id.power_title,
            L10n.s(context, if (r.fromCharger) R.string.power_in else R.string.power_out).uppercase(Locale.getDefault()),
            maxSp, roomDp, dim(isDark), bold = true, minSp = 7f
        )
        // The lightning takes the small bolt's place, or a corner of the larger boxes.
        val corner = layout == R.layout.widget_power_4x2 || layout == R.layout.widget_power_2x4
        // Low or narrow launcher cells: smaller watts, and a smaller lightning under them.
        val small = corner && (heightDp in 1..(if (layout == R.layout.widget_power_4x2) 169 else 329) ||
            widthDp in 1..(if (layout == R.layout.widget_power_4x2) 287 else 143))
        // Short launcher rows: the extra line would push the watts out of the box.
        fun extra(maxSp: Float, roomDp: Float, minHeightDp: Int) {
            // Beside the lightning there is room for the cycles only; the waves lie where the line would.
            // The volts stay where the line is still easy to read with them.
            val beside = look == PowerLook.BOLT
            val room = if (!beside) roomDp else if (!small) 74f else if (layout == R.layout.widget_power_4x2) 86f else 78f
            // The long name beside the lightning: the count goes under it, where the box is high enough.
            // (Arabic lines are higher.)
            val high = if (Locale.getDefault().language == "ar") 165f else 150f
            val two = beside && boxHeight(layout, heightDp) >= high && !fits("$cycleName $cycles", 9f, room) && fits(cycleName, 8f, room)
            views.setInt(R.id.power_extra, "setMaxLines", if (two) 2 else 1)
            if (two) {
                text(R.id.power_extra, cycleName, maxSp, room, dim(isDark))
                views.setTextViewText(R.id.power_extra, "$cycleName\n$cycles")
            } else {
                val line = cycleLabel(8f, room, 1, " $cycles") + " " + cycles
                val both = volts(r)?.takeIf { !beside }?.let { "$line · $it" }
                text(R.id.power_extra, both?.takeIf { fits(it, 10f, room) } ?: line, maxSp, room, dim(isDark), minSp = 7f)
            }
            views.setViewVisibility(R.id.power_extra, if (look == PowerLook.WAVE || heightDp in 1 until minHeightDp) View.GONE else View.VISIBLE)
        }
        views.setInt(R.id.power_bolt, "setColorFilter", accent)
        if (look == PowerLook.RING) {
            when (layout) {
                R.layout.widget_power_4x4 -> { value(23f, 72f); text(R.id.power_state, state, 9.5f, 62f, soft(isDark), lines = 2, minSp = 6.5f); rows() }
                R.layout.widget_power_4x2, R.layout.widget_power_2x4 -> {
                    value(26f, 84f)
                    text(R.id.power_state, state, 10.5f, 72f, soft(isDark), lines = 2, minSp = 7f)
                }
                R.layout.widget_power_2x1 -> value(13f, 42f, 8f)
                R.layout.widget_power_2x2 -> { value(if (heightDp in 1..159) 19f else 22f, 62f); text(R.id.power_state, state, 10.5f, 62f, dim(isDark), lines = 2, minSp = 7f) }
                R.layout.widget_power_4x1 -> { value(if (heightDp in 1..79) 19f else 23f, 70f); text(R.id.power_state, state, 10.5f, 70f, dim(isDark), lines = if (heightDp in 1..79) 1 else 2, minSp = 7f) }
                R.layout.widget_power_1x4 -> tall()
            }
            return
        }
        val bolt = look != PowerLook.BOLT || corner
        views.setViewVisibility(R.id.power_bolt, if (bolt) View.VISIBLE else View.GONE)
        val aside = if (small) 28 else 40
        val stateRoom = if (look == PowerLook.BOLT && corner) 110f - aside else 114f
        if (corner) {
            fun px(dp: Int) = (dp * context.resources.displayMetrics.density).toInt()
            views.setViewVisibility(R.id.power_state_end, if (look == PowerLook.BOLT) View.VISIBLE else View.GONE)
            views.setViewPadding(R.id.power_state_end, px(aside), 0, 0, 0)
            // Its picture keeps its shape in the middle of what is left: the box shrinks from the top.
            views.setViewPadding(R.id.power_neon_box, if (small) px(11) else 0, if (small) px(30) else 0, if (small) px(11) else 0, 0)
        }
        val beside = if (look == PowerLook.BOLT) 7f else 0f
        when (layout) {
            R.layout.widget_power_4x4 -> {
                val short = heightDp in 1..339
                title(if (short) 11f else 12f, 104f - beside)
                value(if (short) (if (look == PowerLook.BOLT) 24f else 28f) else 44f, 121f)
                text(R.id.power_state, state, if (short) 10.5f else 13.5f, 121f, soft(isDark), lines = 2)
                rows()
            }
            R.layout.widget_power_4x2 -> {
                title(11f, 98f)
                value(if (small) 27f else 38f, 114f)
                text(R.id.power_state, state, if (small) 11f else 13f, stateRoom, soft(isDark), lines = 2, minSp = if (small) 6.5f else 8f)
                extra(12f, 114f, 150)
            }
            R.layout.widget_power_2x4 -> {
                title(11f, 94f)
                value(if (small) 28f else 35f, 111f)
                text(R.id.power_state, state, if (small) 11f else 12.5f, stateRoom.coerceAtMost(111f), soft(isDark), lines = 2, minSp = if (small) 6.5f else 8f)
                extra(12f, 111f, if (look == PowerLook.BOLT) 310 else 280)
            }
            R.layout.widget_power_2x2 -> {
                value(if (heightDp in 1..159) (if (look == PowerLook.BOLT) 16f else 18f) else 24f, 86f - beside)
                text(R.id.power_state, state, if (heightDp in 1..159) 9.5f else 10.5f, 86f - beside, dim(isDark), lines = 2, minSp = 7f)
            }
            R.layout.widget_power_4x1 -> {
                value(if (heightDp in 1..79) 20f else 25f, 94f - beside)
                text(R.id.power_state, state, 11f, 94f - beside, dim(isDark), lines = if (heightDp in 1..79) 1 else 2)
            }
            R.layout.widget_power_2x1 -> {
                val short = heightDp in 1..79
                if (short) {
                    views.setViewVisibility(R.id.power_bolt, View.GONE)
                    views.setViewVisibility(R.id.power_neon_box, View.GONE)
                }
                value(19f, 62f)
                text(R.id.power_state, state, 9f, 62f, dim(isDark), lines = 2, minSp = 7f)
            }
            R.layout.widget_power_1x4 -> tall()
        }
    }

    private fun strong(isDark: Boolean) = Color.parseColor(if (isDark) "#F1F4FA" else "#0E1220")
    private fun soft(isDark: Boolean) = Color.parseColor(if (isDark) "#E3E8F4" else "#2A3142")
    private fun dim(isDark: Boolean) = Color.parseColor(if (isDark) "#AAB3C8" else "#4E5668")

    /** The rooms are for the usual 80dp cells; narrower ones (five columns) take it from the texts. */
    private fun room(layout: Int, dp: Float, widthDp: Int): Float =
        lost(layout, widthDp).let { if (it > 0f) (dp - it).coerceAtLeast(32f) else dp }

    /** What a box lacks in width on a launcher with narrower cells than usual. */
    private fun lost(layout: Int, widthDp: Int): Float {
        val (usual, boxes) = when (layout) {
            R.layout.widget_power_1x4 -> 80 to 1
            R.layout.widget_power_2x2, R.layout.widget_power_2x4 -> 160 to 1
            R.layout.widget_power_2x1 -> 160 to 2
            else -> 320 to 2
        }
        return if (widthDp in 1 until usual) (usual - widthDp) / boxes.toFloat() else 0f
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
