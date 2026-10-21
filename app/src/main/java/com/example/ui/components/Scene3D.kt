package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The Analytics charts' small 3D scenes (bars on a floor, a thick ring, a ring of batteries),
 * drawn straight into a Canvas: a perspective camera, then faces painted back to front.
 * World units, y up; z points at the viewer before the camera turns.
 */

private const val DEG = (Math.PI / 180.0).toFloat()

internal class Vec3(val x: Float, val y: Float, val z: Float)

/** yaw turns the world around y, pitch tips it toward the viewer (looking down on it). */
internal class Camera3D(yawDeg: Float, pitchDeg: Float, private val distance: Float) {
    private val cy = cos(yawDeg * DEG)
    private val sy = sin(yawDeg * DEG)
    private val cp = cos(pitchDeg * DEG)
    private val sp = sin(pitchDeg * DEG)

    /** Depth toward the viewer after the turn (bigger = nearer). */
    fun depth(x: Float, y: Float, z: Float): Float = y * sp + (-x * sy + z * cy) * cp

    /** Unscaled screen position (y down) and the perspective factor. */
    fun raw(x: Float, y: Float, z: Float): FloatArray {
        val x1 = x * cy + z * sy
        val z1 = -x * sy + z * cy
        val y2 = y * cp - z1 * sp
        val z2 = y * sp + z1 * cp
        val f = distance / (distance - z2)
        return floatArrayOf(x1 * f, -y2 * f, f)
    }
}

/** A camera fitted into a box: maps world points to pixels. */
internal class Projection(private val camera: Camera3D, private val ox: Float, private val oy: Float, val scale: Float) {
    fun point(x: Float, y: Float, z: Float): Offset {
        val r = camera.raw(x, y, z)
        return Offset(ox + r[0] * scale, oy + r[1] * scale)
    }
    fun point(v: Vec3) = point(v.x, v.y, v.z)
    /** Pixels per world unit at that point (for things drawn flat, like the batteries). */
    fun unitAt(x: Float, y: Float, z: Float): Float = camera.raw(x, y, z)[2] * scale
    fun depth(v: Vec3) = camera.depth(v.x, v.y, v.z)
}

/** Scales and centres the camera so all [bounds] points fit in [box] (minus [pad] px). */
internal fun fitProjection(camera: Camera3D, bounds: List<Vec3>, box: Rect, pad: Float): Projection {
    var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
    bounds.forEach { v ->
        val r = camera.raw(v.x, v.y, v.z)
        x0 = min(x0, r[0]); x1 = max(x1, r[0]); y0 = min(y0, r[1]); y1 = max(y1, r[1])
    }
    val s = min((box.width - 2 * pad) / (x1 - x0).coerceAtLeast(1e-4f), (box.height - 2 * pad) / (y1 - y0).coerceAtLeast(1e-4f))
    return Projection(camera, box.center.x - s * (x0 + x1) / 2, box.center.y - s * (y0 + y1) / 2, s.coerceAtLeast(0f))
}

private class Face(val points: List<Vec3>, val color: Color, val depth: Float)

private fun DrawScope.fillFace(p: Projection, pts: List<Vec3>, color: Color) {
    val path = Path()
    pts.forEachIndexed { i, v ->
        val o = p.point(v)
        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
    }
    path.close()
    drawPath(path, color)
    // The same colour around the edge closes the hairline seams between neighbouring faces.
    drawPath(path, color, style = Stroke(width = 1f))
}

private fun Color.shade(k: Float) = lerp(this, Color.Black, k)
private fun Color.light(k: Float) = lerp(this, Color.White, k)

@Composable
private fun isDarkScene() = MaterialTheme.colorScheme.background.luminance() < 0.5f

// ------------------------------------------------------------------------------------ bars

/**
 * Bars standing on a floor. [values] are relative heights (any unit), [rise] grows them from
 * the floor (0..1), [yaw] turns the floor. Labels are drawn only when [showLabels].
 */
@Composable
fun Bars3D(
    values: List<Float>,
    selected: Int,
    modifier: Modifier = Modifier,
    labels: List<String> = emptyList(),
    valueLabels: List<String> = emptyList(),
    yaw: Float = -32f,
    pitch: Float = 30f,
    rise: Float = 1f,
    labelAlpha: Float = 1f,
    accent: Color = Color(0xFF5B8CFF),
    onSelect: ((Int) -> Unit)? = null
) {
    val dark = isDarkScene()
    val measurer = rememberTextMeasurer()
    val n = values.size.coerceAtLeast(1)
    val floorW = n.toFloat()
    val floorD = 1.3f
    val maxH = 2.2f
    val barW = 0.6f
    val maxV = (values.maxOrNull() ?: 0f).coerceAtLeast(1e-6f)
    fun projection(size: Size): Projection {
        val camera = Camera3D(yaw, pitch, 9f)
        val hw = floorW / 2 + 0.2f
        val bounds = listOf(
            Vec3(-hw, 0f, -floorD / 2), Vec3(hw, 0f, -floorD / 2), Vec3(-hw, 0f, floorD / 2), Vec3(hw, 0f, floorD / 2),
            Vec3(-floorW / 2, maxH + 0.55f, 0f), Vec3(floorW / 2, maxH + 0.55f, 0f),
            Vec3(-floorW / 2, 0f, floorD / 2 + 0.55f), Vec3(floorW / 2, 0f, floorD / 2 + 0.55f)
        )
        return fitProjection(camera, bounds, Rect(Offset.Zero, size), 4f)
    }
    val tapModifier = if (onSelect != null) Modifier.pointerInput(values, yaw) {
        detectTapGestures { tap ->
            val p = projection(Size(size.width.toFloat(), size.height.toFloat()))
            // The bar whose column (floor to top) is nearest the tap, sideways.
            val best = values.indices.minByOrNull { i ->
                val cx = -floorW / 2 + i + 0.5f
                abs(p.point(cx, maxH * 0.5f, 0f).x - tap.x)
            }
            if (best != null) onSelect(best)
        }
    } else Modifier

    Canvas(modifier = modifier.then(tapModifier)) {
        if (values.isEmpty()) return@Canvas
        val camera = Camera3D(yaw, pitch, 9f)
        val p = projection(size)
        val floorColor = if (dark) Color(0xFF5B8CFF).copy(alpha = 0.10f) else Color(0xFF2F5BFF).copy(alpha = 0.07f)
        val lineColor = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
        val hw = floorW / 2 + 0.2f
        fillFace(p, listOf(Vec3(-hw, 0f, -floorD / 2), Vec3(hw, 0f, -floorD / 2), Vec3(hw, 0f, floorD / 2), Vec3(-hw, 0f, floorD / 2)), floorColor)
        for (i in 0..n) {
            val x = -floorW / 2 + i
            drawLine(lineColor, p.point(x, 0f, -floorD / 2), p.point(x, 0f, floorD / 2), 1.dp.toPx())
        }
        drawLine(lineColor, p.point(-hw, 0f, 0f), p.point(hw, 0f, 0f), 1.dp.toPx())

        val idle = if (dark) Color(0xFF33416A) else Color(0xFFC3CEEA)
        val order = values.indices.sortedBy { camera.depth(-floorW / 2 + it + 0.5f, 0f, 0f) }
        val labelStyle = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold)
        order.forEach { i ->
            val h = (0.06f + values[i] / maxV * maxH) * rise.coerceIn(0f, 1f)
            val cx = -floorW / 2 + i + 0.5f
            val x0 = cx - barW / 2; val x1 = cx + barW / 2
            val z0 = -barW / 2; val z1 = barW / 2
            val col = if (i == selected) accent else idle
            val faces = listOf(
                Triple(Vec3(0f, 0f, 1f), listOf(Vec3(x0, 0f, z1), Vec3(x1, 0f, z1), Vec3(x1, h, z1), Vec3(x0, h, z1)), col),
                Triple(Vec3(0f, 0f, -1f), listOf(Vec3(x0, 0f, z0), Vec3(x1, 0f, z0), Vec3(x1, h, z0), Vec3(x0, h, z0)), col.shade(0.5f)),
                Triple(Vec3(1f, 0f, 0f), listOf(Vec3(x1, 0f, z0), Vec3(x1, 0f, z1), Vec3(x1, h, z1), Vec3(x1, h, z0)), col.shade(0.42f)),
                Triple(Vec3(-1f, 0f, 0f), listOf(Vec3(x0, 0f, z0), Vec3(x0, 0f, z1), Vec3(x0, h, z1), Vec3(x0, h, z0)), col.shade(0.42f)),
                Triple(Vec3(0f, 1f, 0f), listOf(Vec3(x0, h, z0), Vec3(x1, h, z0), Vec3(x1, h, z1), Vec3(x0, h, z1)), col.light(0.25f))
            )
            // A box is convex: the faces turned away first, then the ones facing us.
            faces.sortedBy { camera.depth(it.first.x, it.first.y, it.first.z) }.forEach { fillFace(p, it.second, it.third) }
            if (i == selected) {
                val top = p.point(cx, h, 0f)
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent), top, 26.dp.toPx()), 26.dp.toPx(), top)
            }

            if (labelAlpha <= 0f) return@forEach
            valueLabels.getOrNull(i)?.takeIf { it.isNotEmpty() }?.let { text ->
                val style = labelStyle.copy(
                    color = (if (i == selected) accent else if (dark) Color(0xFFAAB3C8) else Color(0xFF4E5668)).copy(alpha = labelAlpha),
                    fontSize = if (i == selected) 13.sp else 9.sp,
                    fontWeight = if (i == selected) FontWeight.ExtraBold else FontWeight.Bold
                )
                val m = measurer.measure(text, style)
                val top = p.point(cx, h, 0f)
                drawText(m, topLeft = Offset(top.x - m.size.width / 2f, top.y - m.size.height - 4.dp.toPx()))
            }
            labels.getOrNull(i)?.let { text ->
                val style = labelStyle.copy(color = (if (i == selected) (if (dark) Color(0xFFF1F4FA) else Color(0xFF0E1220)) else if (dark) Color(0xFF8C95AA) else Color(0xFF5D6577)).copy(alpha = labelAlpha))
                val m = measurer.measure(text, style)
                val at = p.point(cx, 0f, floorD / 2 + 0.32f)
                drawText(m, topLeft = Offset(at.x - m.size.width / 2f, at.y - m.size.height / 2f))
            }
        }
    }
}

// ------------------------------------------------------------------------------------ ring

/** One stretch of the ring: [start]..[end] as fractions of the turn from 12 o'clock. */
@Immutable
data class RingSegment(val start: Float, val end: Float, val color: Color, val height: Float = 0.16f, val lift: Float = 0f)

/**
 * A thick ring lying on the floor, seen from above at [pitch]; [yaw] turns it. A segment's
 * [RingSegment.lift] (0..1) raises it and pushes it out a little. [labels]: text at a turn
 * fraction, drawn just outside the ring.
 */
@Composable
fun Ring3D(
    segments: List<RingSegment>,
    modifier: Modifier = Modifier,
    yaw: Float = -18f,
    pitch: Float = 58f,
    labels: List<Pair<Float, String>> = emptyList(),
    labelAlpha: Float = 1f
) {
    val dark = isDarkScene()
    val measurer = rememberTextMeasurer()
    Canvas(modifier = modifier) {
        val camera = Camera3D(yaw, pitch, 7f)
        val r1 = 0.64f
        val r2 = 1f
        val bounds = ArrayList<Vec3>()
        for (a in 0 until 360 step 30) {
            val s = sin(a * DEG) * 1.18f; val c = -cos(a * DEG) * 1.18f
            bounds += Vec3(s, 0f, c); bounds += Vec3(s, 0.6f, c)
        }
        val p = fitProjection(camera, bounds, Rect(Offset.Zero, size), 4f)
        val faces = ArrayList<Face>()
        fun at(th: Float, r: Float, y: Float, lx: Float, lz: Float) = Vec3(sin(th * DEG) * r + lx, y, -cos(th * DEG) * r + lz)
        segments.forEach { s ->
            val a0 = s.start * 360f + 1.2f
            val a1 = s.end * 360f - 1.2f
            if (a1 <= a0) return@forEach
            val mid = (a0 + a1) / 2
            val lift = s.lift.coerceIn(0f, 1f)
            val lx = sin(mid * DEG) * 0.07f * lift
            val lz = -cos(mid * DEG) * 0.07f * lift
            val y0 = 0.1f * lift
            val y1 = y0 + s.height
            val steps = max(1, ceil((a1 - a0) / 5f).toInt())
            for (k in 0 until steps) {
                val t0 = a0 + (a1 - a0) * k / steps
                val t1 = a0 + (a1 - a0) * (k + 1) / steps
                val tm = (t0 + t1) / 2
                val nx = sin(tm * DEG); val nz = -cos(tm * DEG)
                val top = listOf(at(t0, r1, y1, lx, lz), at(t0, r2, y1, lx, lz), at(t1, r2, y1, lx, lz), at(t1, r1, y1, lx, lz))
                val out = listOf(at(t0, r2, y0, lx, lz), at(t1, r2, y0, lx, lz), at(t1, r2, y1, lx, lz), at(t0, r2, y1, lx, lz))
                val inn = listOf(at(t0, r1, y0, lx, lz), at(t1, r1, y0, lx, lz), at(t1, r1, y1, lx, lz), at(t0, r1, y1, lx, lz))
                // Only the walls turned toward us (the ring hides the rest of itself).
                if (camera.depth(nx, 0f, nz) > -0.05f) faces += Face(out, s.color.shade(0.45f), out.avgDepth(p))
                if (camera.depth(-nx, 0f, -nz) > -0.05f) faces += Face(inn, s.color.shade(0.6f), inn.avgDepth(p))
                faces += Face(top, s.color, top.avgDepth(p) + 0.001f)
            }
            for ((th, sg) in listOf(a0 to -1f, a1 to 1f)) {
                val cap = listOf(at(th, r1, y0, lx, lz), at(th, r2, y0, lx, lz), at(th, r2, y1, lx, lz), at(th, r1, y1, lx, lz))
                if (camera.depth(cos(th * DEG) * sg, 0f, sin(th * DEG) * sg) > -0.05f) faces += Face(cap, s.color.shade(0.5f), cap.avgDepth(p))
            }
        }
        faces.sortBy { it.depth }
        faces.forEach { fillFace(p, it.points, it.color) }

        if (labelAlpha > 0f) labels.forEach { (frac, text) ->
            val th = frac * 360f
            val o = p.point(sin(th * DEG) * 1.2f, 0f, -cos(th * DEG) * 1.2f)
            val m = measurer.measure(text, TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = (if (dark) Color(0xFF8C95AA) else Color(0xFF5D6577)).copy(alpha = labelAlpha)))
            drawText(m, topLeft = Offset(o.x - m.size.width / 2f, o.y - m.size.height / 2f))
        }
    }
}

private fun List<Vec3>.avgDepth(p: Projection): Float = sumOf { p.depth(it).toDouble() }.toFloat() / size

// ------------------------------------------------------------------------------------ batteries

/** One battery of the charge-history ring: [level] is how full it is (0..1). */
@Immutable
data class CarouselBattery(val level: Float, val top: String, val bottom: String, val color: Color)

/** Where each battery sits for a given (fractional) front index: its body rect and depth. */
private fun carouselLayout(n: Int, front: Float, size: Size): List<Pair<Rect, Float>> {
    val radius = if (n <= 2) 0.9f else 1.5f
    val camera = Camera3D(0f, 10f, 7f)
    val bounds = listOf(Vec3(-radius - 0.45f, 0f, 0f), Vec3(radius + 0.45f, 0f, 0f), Vec3(0f, 0f, radius), Vec3(0f, 0f, -radius), Vec3(0f, 2.15f, radius), Vec3(0f, 2.15f, -radius), Vec3(0f, -0.35f, radius))
    val p = fitProjection(camera, bounds, Rect(Offset.Zero, size), 2f)
    val step = 360f / n.coerceAtLeast(1)
    return (0 until n).map { i ->
        val a = (i - front) * step
        val x = radius * sin(a * DEG)
        val z = radius * cos(a * DEG)
        val base = p.point(x, 0f, z)
        val u = p.unitAt(x, 0f, z)
        val w = 0.55f * u
        val h = 1.55f * u
        Rect(base.x - w / 2, base.y - h, base.x + w / 2, base.y) to (z / radius)
    }
}

/** Index nearest the front for a fractional [front]. */
fun carouselIndex(front: Float, n: Int): Int = if (n <= 0) 0 else ((Math.round(front) % n) + n) % n

/**
 * The charge periods as batteries standing in a ring; [front] (may be fractional while
 * turning) is the one facing us. Tap a battery or swipe to choose.
 */
@Composable
fun BatteryCarousel3D(
    items: List<CarouselBattery>,
    front: Float,
    modifier: Modifier = Modifier,
    labelAlpha: Float = 1f,
    onSelect: ((Int) -> Unit)? = null,
    onSwipe: ((Int) -> Unit)? = null
) {
    val dark = isDarkScene()
    val measurer = rememberTextMeasurer()
    val input = if (onSelect != null) Modifier
        .pointerInput(items.size, front) {
            detectTapGestures { tap ->
                val layout = carouselLayout(items.size, front, Size(size.width.toFloat(), size.height.toFloat()))
                // The nearest battery under the finger wins (ones behind are smaller).
                layout.withIndex().filter { it.value.first.inflate(8.dp.toPx()).contains(tap) }
                    .maxByOrNull { it.value.second }?.let { onSelect(it.index) }
            }
        }
        .pointerInput(items.size) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = { if (abs(dx) > 36.dp.toPx()) onSwipe?.invoke(if (dx < 0) 1 else -1) },
                onHorizontalDrag = { _, d -> dx += d }
            )
        } else Modifier

    Canvas(modifier = modifier.then(input)) {
        val n = items.size
        if (n == 0) return@Canvas
        val layout = carouselLayout(n, front, size)
        // A soft glow on the floor under the ring.
        val floor = layout.fold(Rect(Offset(Float.MAX_VALUE, Float.MAX_VALUE), Offset(-Float.MAX_VALUE, -Float.MAX_VALUE))) { acc, (r, _) ->
            Rect(min(acc.left, r.left), min(acc.top, r.bottom), max(acc.right, r.right), max(acc.bottom, r.bottom))
        }
        val frontColor = items[carouselIndex(front, n)].color
        drawOval(
            Brush.radialGradient(listOf(frontColor.copy(alpha = 0.22f), Color.Transparent), floor.center, floor.width / 1.6f),
            topLeft = Offset(floor.left - 20.dp.toPx(), floor.top - 18.dp.toPx()),
            size = Size(floor.width + 40.dp.toPx(), floor.height + 36.dp.toPx())
        )
        val frontIndex = carouselIndex(front, n)
        layout.indices.sortedBy { layout[it].second }.forEach { i ->
            val (r, zf) = layout[i]
            val item = items[i]
            val isFront = i == frontIndex
            val alpha = 0.3f + 0.7f * ((zf + 1f) / 2f)
            val w = r.width
            val col = if (isFront) item.color else if (dark) Color(0xFF6B7488) else Color(0xFFA3ACBF)
            val bodyColor = if (dark) Color(0xFF1E2535) else Color(0xFFE7EBF3)
            val rimColor = if (isFront) item.color else if (dark) Color(0xFF3A4560) else Color(0xFFC3CBDB)
            if (isFront) drawCircle(Brush.radialGradient(listOf(item.color.copy(alpha = 0.35f), Color.Transparent), r.center, r.height * 0.75f), r.height * 0.75f, r.center)
            // Cap, body (glass-like sides), how full it is, a shine.
            drawRoundRect(rimColor.copy(alpha = alpha), Offset(r.center.x - w * 0.17f, r.top - w * 0.16f), Size(w * 0.34f, w * 0.2f), CornerRadius(w * 0.06f))
            drawRoundRect(
                Brush.horizontalGradient(listOf(bodyColor.shade(0.15f), bodyColor.light(0.08f), bodyColor.shade(0.2f)), r.left, r.right),
                r.topLeft, r.size, CornerRadius(w * 0.2f), alpha = alpha
            )
            drawRoundRect(rimColor.copy(alpha = alpha), r.topLeft, r.size, CornerRadius(w * 0.2f), style = Stroke(width = (if (isFront) 2.dp else 1.dp).toPx()))
            val inset = w * 0.09f
            val fillH = (r.height - inset * 2) * item.level.coerceIn(0f, 1f)
            if (fillH > 0f) drawRoundRect(
                Brush.horizontalGradient(listOf(col.shade(0.35f), col, col.shade(0.4f)), r.left, r.right),
                Offset(r.left + inset, r.bottom - inset - fillH), Size(w - inset * 2, fillH), CornerRadius(w * 0.12f), alpha = alpha
            )
            drawRoundRect(Color.White.copy(alpha = 0.10f * alpha), Offset(r.left + w * 0.18f, r.top + inset), Size(w * 0.12f, r.height - inset * 2), CornerRadius(w * 0.06f))

            if (labelAlpha <= 0f) return@forEach
            val la = labelAlpha * alpha
            val topStyle = TextStyle(
                fontSize = if (isFront) 15.sp else 11.sp, fontWeight = FontWeight.ExtraBold,
                color = (if (isFront) item.color else if (dark) Color(0xFFAAB3C8) else Color(0xFF4E5668)).copy(alpha = la)
            )
            val mt = measurer.measure(item.top, topStyle)
            drawText(mt, topLeft = Offset(r.center.x - mt.size.width / 2f, r.top - w * 0.2f - mt.size.height - 4.dp.toPx()))
            val bottomStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = (if (isFront) (if (dark) Color(0xFFF1F4FA) else Color(0xFF0E1220)) else if (dark) Color(0xFF8C95AA) else Color(0xFF5D6577)).copy(alpha = la))
            val mb = measurer.measure(item.bottom, bottomStyle, maxLines = 1)
            drawText(mb, topLeft = Offset(r.center.x - mb.size.width / 2f, r.bottom + 6.dp.toPx()))
        }
    }
}
