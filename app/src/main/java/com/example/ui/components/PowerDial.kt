package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.battery.PowerMeter
import com.example.data.battery.PowerReading
import com.example.data.battery.PowerSession
import com.example.data.database.PowerSampleEntity
import com.example.widget.ScreenPulseWidgetProvider
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The battery's power now, every second while the page is open; the Watt widgets get the same
 *  figure. [sample]: the tests' own instead. */
@Composable
fun rememberPowerNow(enabled: Boolean = true, sample: PowerReading? = null): State<PowerReading?> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(sample, enabled) {
        if (!enabled || sample != null) return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = withContext(Dispatchers.IO) {
                    PowerMeter.read(context).also { ScreenPulseWidgetProvider.refreshPower(context, it) }
                }
                delay(1_000L)
            }
        }
    }
}

/** What a ring shows: [session] over the time from its start to [end]. */
class PowerRing(val session: PowerSession, val end: Long) {
    val start: Long = session.start
    private val span = (end - start).coerceAtLeast(1L)

    /** How far round it is measured: the rest of the ring is still to come. */
    val done: Float = ((session.end - start).toFloat() / span).coerceIn(0f, 1f)

    val topAt: Float = ((session.top.time - start).toFloat() / span).coerceIn(0f, 1f)

    /** The power on each small piece of the ring, null where nothing was measured. The highest is
     *  a moment inside a step whose average may be far lower: its piece shows the moment. */
    val watts: List<Float?> = List(PIECES) { i ->
        val t = start + ((i + 0.5) / PIECES * span).toLong()
        if (i == (topAt * PIECES).toInt().coerceAtMost(PIECES - 1)) session.top.peak
        else if (t > session.end) null else session.at(t)?.watts
    }

    /** The highest moment when [f] is on its mark, so a finger there reads what the mark says. */
    fun topNear(f: Float): PowerSampleEntity? =
        session.top.takeIf { kotlin.math.abs(f - topAt) <= 2.5f / PIECES }?.let { it.copy(watts = it.peak) }
    fun time(f: Float): Long = start + (f * span).toLong()

    companion object {
        const val PIECES = 220

        /** A charging still going on gets a ring with room to fill: half an hour, an hour, … */
        fun of(session: PowerSession): PowerRing {
            if (!session.ongoing || !session.charging) return PowerRing(session, session.end.coerceAtLeast(session.start + 1000L))
            val minutes = session.durationMs / 60_000f
            val room = listOf(30, 60, 90, 120, 180, 240, 360, 480, 720, 1440).firstOrNull { it > minutes } ?: (minutes * 1.1f).toInt()
            return PowerRing(session, session.start + room * 60_000L)
        }
    }
}

private const val FROM = 144f // degrees, clockwise from three o'clock
private const val SWEEP = 252f
private const val FOOT = 0.5878f // how far under its middle the ring ends, in radii

/** Dark to bright: little power to a lot, beside the most this session saw. */
private fun powerColor(k: Float, charging: Boolean, dark: Boolean): Color {
    val ramp = when {
        charging && dark -> listOf(Color(0xFF96421E), Color(0xFFDE6824), Color(0xFFFF9E2E), Color(0xFFFFC854), Color(0xFFFFF0B0))
        charging -> listOf(Color(0xFFF6D6A8), Color(0xFFF9B95C), Color(0xFFF59A23), Color(0xFFDF7A0A), Color(0xFFB65200))
        dark -> listOf(Color(0xFF24407F), Color(0xFF2F66C9), Color(0xFF3F9BE8), Color(0xFF4FD0EE), Color(0xFFC4F6FF))
        else -> listOf(Color(0xFFC3D6F6), Color(0xFF86B4F0), Color(0xFF3F8BE3), Color(0xFF1C66C4), Color(0xFF0B4592))
    }
    val x = k.coerceIn(0f, 1f) * (ramp.size - 1)
    val i = x.toInt().coerceAtMost(ramp.size - 2)
    return lerp(ramp[i], ramp[i + 1], x - i)
}

/**
 * The ring of one charging (amber) or one spell on battery (blue), from its start on the left to
 * its end on the right, coloured by the power at each moment. A finger on it picks a moment
 * ([onPick], null when lifted); [picked] is that moment, 0..1. Texts only with [labelAlpha].
 */
@Composable
fun PowerDial(
    ring: PowerRing?,
    picked: Float?,
    modifier: Modifier = Modifier,
    labelAlpha: Float = 1f,
    top: String = "",
    times: List<String> = emptyList(), // start, two in between, end
    feet: Pair<String, String> = "" to "", // under the first and the last time
    value: String = "",
    unit: String = "",
    line1: String = "",
    line2: String = "",
    charging: Boolean = true,
    onPick: ((Float?) -> Unit)? = null
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val measurer = rememberTextMeasurer()
    val fg = if (dark) Color(0xFFF1F4FA) else Color(0xFF0E1220)
    val dim = if (dark) Color(0xFFAAB3C8) else Color(0xFF4E5668)
    val accent = if (charging) (if (dark) Color(0xFFFFC857) else Color(0xFFB45F00)) else (if (dark) Color(0xFF6CCBF5) else Color(0xFF1C66C4))
    val track = if (dark) Color(0xFF232C47) else Color(0xFFD3DBEE)
    val red = if (dark) Color(0xFFFF6F61) else Color(0xFFD93A2B)
    val withTexts = times.isNotEmpty()
    // Placed from the left on purpose, in Arabic too: the ring is drawn in screen places.
    BoxWithConstraints(modifier, contentAlignment = AbsoluteAlignment.TopLeft) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        // Room for the "highest" line over the ring and the times under it.
        val over = with(density) { if (withTexts) 26.dp.toPx() else 4.dp.toPx() }
        val under = with(density) { if (withTexts) 40.dp.toPx() else 4.dp.toPx() }
        val r = minOf(w / 2 - with(density) { 6.dp.toPx() }, (h - over - under) / (1f + FOOT)).coerceAtLeast(1f)
        val thick = r * 0.17f
        val mid = Offset(w / 2, over + (h - over - under - r * (1f + FOOT)) / 2 + r)
        // While charging the ring grows every second. Read as it is now, not a reason to start the
        // gesture over: that let go of the finger, and lifting it no longer went back to live.
        val done by rememberUpdatedState(ring?.done ?: 0f)
        val pick by rememberUpdatedState(onPick)
        val gesture = if (onPick == null) Modifier else Modifier
            // Beside the screen's edge a finger going round would be taken for "back".
            .systemGestureExclusion()
            .pointerInput(ring == null, mid) {
                if (ring == null) return@pointerInput
                fun at(p: Offset, before: Float?): Float {
                    val deg = Math.toDegrees(atan2((p.y - mid.y).toDouble(), (p.x - mid.x).toDouble())).toFloat()
                    val along = ((deg - FROM) % 360f + 360f) % 360f
                    // In the opening at the bottom: the end it came from, never a jump across.
                    var f = if (along <= SWEEP) along / SWEEP else if (before != null) (if (before > 0.5f) 1f else 0f) else if (along < SWEEP + 54f) 1f else 0f
                    if (before != null && kotlin.math.abs(f - before) > 0.6f) f = before
                    return f.coerceIn(0f, done)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var f = at(down.position, null)
                    down.consume()
                    pick?.invoke(f)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            f = at(change.position, f)
                            change.consume()
                            pick?.invoke(f)
                        }
                    } finally {
                        pick?.invoke(null)
                    }
                }
            }
        Canvas(Modifier.fillMaxSize().then(gesture)) {
            val rr = r - thick / 2
            val box = Size(rr * 2, rr * 2)
            val corner = Offset(mid.x - rr, mid.y - rr)
            fun on(f: Float, radius: Float): Offset {
                val a = (FROM + SWEEP * f) * PI.toFloat() / 180f
                return Offset(mid.x + cos(a) * radius, mid.y + sin(a) * radius)
            }
            drawArc(track, FROM, SWEEP, false, corner, box, style = Stroke(thick, cap = StrokeCap.Round))
            if (ring != null) {
                val most = maxOf(ring.session.top.peak, if (charging) 10f else 2f)
                val piece = SWEEP / PowerRing.PIECES
                val until = picked ?: 1f
                // After the picked moment: dimmed, still telling its colours.
                val veil = if (dark) Color(0xFF0C142E) else Color(0xFFEAF0FB)
                ring.watts.forEachIndexed { i, watts ->
                    if (watts == null) return@forEachIndexed
                    val c = powerColor(watts / most, charging, dark).let { if (i >= until * PowerRing.PIECES) lerp(it, veil, 0.66f) else it }
                    // The ends are round like the ring's own.
                    val edge = i == 0 || i == PowerRing.PIECES - 1
                    if (edge) drawCircle(c, thick / 2, on(if (i == 0) 0f else 1f, rr))
                    drawArc(c, FROM + i * piece, piece + 0.35f, false, corner, box, style = Stroke(thick))
                }
                val t = on(ring.topAt, rr)
                drawCircle(red, thick * 0.21f, t)
                drawCircle(Color.White, thick * 0.21f, t, style = Stroke(1.4.dp.toPx()))
                val k = on(picked ?: done, rr)
                val glow = powerColor(0.6f, charging, dark)
                drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent), k, thick * 1.25f), thick * 1.25f, k)
                drawCircle(Color.White, thick * 0.66f, k)
                drawCircle(powerColor(0.55f, charging, dark), thick * 0.33f, k)
            }
            if (withTexts && labelAlpha > 0f) {
                val small = TextStyle(color = dim.copy(alpha = labelAlpha), fontSize = 10.5.sp)
                val bold = TextStyle(color = fg.copy(alpha = labelAlpha), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                if (top.isNotEmpty()) {
                    val m = measurer.measure(top, TextStyle(color = red.copy(alpha = labelAlpha), fontSize = 11.5.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    val x = (mid.x - r).coerceAtLeast(0f)
                    drawCircle(red.copy(alpha = labelAlpha), 3.6.dp.toPx(), Offset(x + 4.dp.toPx(), m.size.height / 2f))
                    drawText(m, topLeft = Offset(x + 13.dp.toPx(), 0f))
                }
                fun centred(m: androidx.compose.ui.text.TextLayoutResult, x: Float, y: Float) =
                    drawText(m, topLeft = Offset((x - m.size.width / 2f).coerceIn(0f, (size.width - m.size.width).coerceAtLeast(0f)), y))
                for ((i, f) in listOf(1 to 1 / 3f, 2 to 2 / 3f)) {
                    val m = measurer.measure(times.getOrElse(i) { "" }, small, maxLines = 1)
                    val p = on(f, r - thick - 15.dp.toPx())
                    centred(m, p.x, p.y - m.size.height / 2f)
                }
                val y = mid.y + r * FOOT + thick * 0.55f + 3.dp.toPx()
                for ((time, foot, f) in listOf(Triple(times.first(), feet.first, 0f), Triple(times.last(), feet.second, 1f))) {
                    val x = on(f, rr).x
                    val m = measurer.measure(time, bold, maxLines = 1)
                    centred(m, x, y)
                    if (foot.isNotEmpty()) centred(measurer.measure(foot, small, maxLines = 1), x, y + m.size.height)
                }
            }
        }
        if (withTexts && labelAlpha > 0f) with(density) {
            val room = r * 1.18f
            Column(
                Modifier
                    .width(room.toDp())
                    .absoluteOffset { IntOffset((mid.x - room / 2).toInt(), (mid.y - r * 0.30f).toInt()) }
                    .graphicsLayer { alpha = labelAlpha },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FitText(value, color = fg, fontSize = (r * 0.36f).toSp(), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), minScale = 0.5f)
                if (unit.isNotEmpty()) FitText(unit, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                FitText(line1, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                FitText(line2, color = dim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
