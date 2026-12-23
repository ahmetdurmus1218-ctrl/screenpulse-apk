package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.BatteryLogEntity
import com.example.data.database.UsageHistoryEntity
import com.example.ui.theme.PulseAqua
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseGreen
import com.example.ui.theme.PulsePeriwinkle
import java.text.SimpleDateFormat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.i18n.Fmt
import java.util.*

@Composable
fun ScreenOnOffRing(
    screenOnMs: Long,
    screenOffMs: Long,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val isCompact = maxWidth < 140.dp
        
        val strokeWidthDp = if (isCompact) 10.dp else 16.dp
        val sunRadiusDp = if (isCompact) 4.dp else 7.dp
        val innerRayRDp = if (isCompact) 5.5.dp else 9.dp
        val outerRayRDp = if (isCompact) 8.dp else 12.dp
        val rayWidthDp = if (isCompact) 1.2.dp else 2.dp

        val total = (screenOnMs + screenOffMs).toFloat()
        val screenOnPct = if (total > 0) (screenOnMs / total) else 0f

        val screenOnColor = PulseBlue                                   // Screen On
        val screenOnGlow = PulseAqua                                    // gradient tail of the on-arc
        val screenOffColor = PulsePeriwinkle.copy(alpha = 0.55f)       // Screen Off / standby
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh // Theme-aware track color

        val animatedOnPct by animateFloatAsState(
            targetValue = screenOnPct,
            animationSpec = tween(durationMillis = 1000),
            label = "onPct"
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = strokeWidthDp.toPx()
            val diameter = size.minDimension - strokeWidth
            val rectSize = Size(diameter, diameter)
            val topLeft = Offset(
                (size.width - diameter) / 2,
                (size.height - diameter) / 2
            )

            // 1. Draw Background/Track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = rectSize,
                style = Stroke(width = strokeWidth)
            )

            val sweepOn = animatedOnPct * 360f
            val sweepOff = (1f - animatedOnPct) * 360f

            // 2. Draw Screen Off Sector (soft periwinkle)
            if (sweepOff > 0) {
                drawArc(
                    color = screenOffColor,
                    startAngle = -90f + sweepOn,
                    sweepAngle = sweepOff,
                    useCenter = false,
                    topLeft = topLeft,
                    size = rectSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
            }

            // 3. Draw Screen On Sector (cobalt → aqua sweep). A sweep gradient starts
            // at 3 o'clock, so the arc is drawn in a frame rotated -90° to make the
            // gradient begin exactly where the arc does (12 o'clock).
            if (sweepOn > 0) {
                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to screenOnColor,
                            animatedOnPct.coerceIn(0.001f, 1f) to screenOnGlow,
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = sweepOn,
                        useCenter = false,
                        topLeft = topLeft,
                        size = rectSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                }
            }

            // 4. Draw Beautiful Golden Sun Indicator at the end of the Screen On sector
            // (soft halo first so it lifts off the ring)
            val angleRad = Math.toRadians((-90f + sweepOn).toDouble())
            val r = diameter / 2
            val cx = size.width / 2
            val cy = size.height / 2
            val sunX = cx + r * kotlin.math.cos(angleRad).toFloat()
            val sunY = cy + r * kotlin.math.sin(angleRad).toFloat()
            val sunCenter = Offset(sunX, sunY)

            drawCircle(
                color = Color(0xFFFFD54F).copy(alpha = 0.22f),
                radius = outerRayRDp.toPx() * 1.25f,
                center = sunCenter
            )
            // Golden Sun Core
            drawCircle(
                color = Color(0xFFFFD54F),
                radius = sunRadiusDp.toPx(),
                center = sunCenter
            )
            // Golden Sun Core Outline
            drawCircle(
                color = Color(0xFFFFB300),
                radius = sunRadiusDp.toPx(),
                center = sunCenter,
                style = Stroke(width = if (isCompact) 1.dp.toPx() else 1.5.dp.toPx())
            )

            // Sun Rays (8 rays)
            val rayCount = 8
            val innerRayR = innerRayRDp.toPx()
            val outerRayR = outerRayRDp.toPx()
            for (i in 0 until rayCount) {
                val rayAngle = Math.toRadians((i * (360.0 / rayCount)).toDouble())
                val startX = sunX + innerRayR * kotlin.math.cos(rayAngle).toFloat()
                val startY = sunY + innerRayR * kotlin.math.sin(rayAngle).toFloat()
                val endX = sunX + outerRayR * kotlin.math.cos(rayAngle).toFloat()
                val endY = sunY + outerRayR * kotlin.math.sin(rayAngle).toFloat()
                drawLine(
                    color = Color(0xFFFFD54F),
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = rayWidthDp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Kept inside the ring's hole, whatever the language's length.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.width(maxWidth - strokeWidthDp * 2 - (if (isCompact) 8.dp else 14.dp))
        ) {
            val sot = Fmt.duration(LocalContext.current, screenOnMs)
            // On two lines "3 godz." stands over "25 min", never "3 godz. 25" over "min".
            val displaySot = if (isCompact && ' ' in sot) {
                // Korean may break anywhere, so its two lines are fixed.
                val between = if (sot.any { it in '\uAC00'..'\uD7A3' }) "\n" else " "
                Fmt.durationLines(sot).joinToString(between) { it.replace(' ', '\u00A0') }
            } else sot

            FitText(
                text = displaySot,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = if (isCompact) 18.sp else 30.sp,
                    letterSpacing = if (isCompact) 0.sp else (-0.8).sp
                ),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                // A small ring has room for "3sa" over "48dk" rather than "3sa …".
                maxLines = if (isCompact) 2 else 1,
                minScale = 0.5f
            )
            Spacer(modifier = Modifier.height(if (isCompact) 1.dp else 2.dp))
            FitText(
                text = stringResource(if (isCompact) R.string.ring_screen_on_short else R.string.ring_screen_on_long),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (isCompact) 10.sp else 13.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

/**
 * [interactive] off: just the curve (no range picking). [labelAlpha] fades the axis texts and
 * the % badge (0 in the small Analytics card). [liftSelection]: the picked stretch is drawn in
 * [liftColor], raised off the curve with its drop on it (the 3D detail view).
 */
@Composable
fun BatteryDrainChart(
    logs: List<BatteryLogEntity>,
    modifier: Modifier = Modifier,
    onRangeSelected: ((startTime: Long, endTime: Long) -> Unit)? = null,
    onSelectionCleared: (() -> Unit)? = null,
    interactive: Boolean = true,
    labelAlpha: Float = 1f,
    liftSelection: Boolean = false,
    liftColor: Color = com.example.ui.theme.PulseCoral
) {
    val ctx = LocalContext.current
    val chartColor = PulseGreen // battery charts use green, distinct from the blue brand accent
    val selectionColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val textMeasurer = rememberTextMeasurer()

    if (logs.size < 2) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.chart_battery_no_data),
                style = MaterialTheme.typography.bodyMedium,
                color = onSurface.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
        return
    }

    val activeLogs = logs
    val minTime = activeLogs.first().timestamp
    val maxTime = activeLogs.last().timestamp

    // Selection state, in fractional x (0f..1f) so it survives Canvas size changes.
    var dragStartFrac by remember(logs) { mutableStateOf<Float?>(null) }
    var dragEndFrac by remember(logs) { mutableStateOf<Float?>(null) }
    var draggingHandle by remember(logs) { mutableStateOf(0) } // 0 = none, 1 = start edge, 2 = end edge

    Canvas(
        modifier = if (!interactive) modifier else modifier
            .pointerInput(logs) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width).coerceIn(0f, 1f)
                        val handlePx = 24.dp.toPx()
                        val s = dragStartFrac
                        val e = dragEndFrac
                        draggingHandle = when {
                            s != null && kotlin.math.abs(offset.x - s * size.width) < handlePx -> 1
                            e != null && kotlin.math.abs(offset.x - e * size.width) < handlePx -> 2
                            else -> {
                                // No existing handle nearby — start a brand new selection.
                                dragStartFrac = frac
                                dragEndFrac = frac
                                0
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                        when (draggingHandle) {
                            1 -> dragStartFrac = frac
                            2 -> dragEndFrac = frac
                            else -> dragEndFrac = frac
                        }
                    },
                    onDragEnd = {
                        val startFrac = dragStartFrac
                        val endFrac = dragEndFrac
                        if (startFrac != null && endFrac != null && minTime < maxTime) {
                            val loFrac = minOf(startFrac, endFrac)
                            val hiFrac = maxOf(startFrac, endFrac)
                            if (hiFrac - loFrac < 0.015f) {
                                dragStartFrac = null
                                dragEndFrac = null
                                onSelectionCleared?.invoke()
                            } else {
                                val startT = minTime + (loFrac * (maxTime - minTime)).toLong()
                                val endT = minTime + (hiFrac * (maxTime - minTime)).toLong()
                                onRangeSelected?.invoke(startT, endT)
                            }
                        }
                    }
                )
            }
            .pointerInput(logs) {
                detectTapGestures(
                    onTap = { offset ->
                        // Ignore taps that land on an existing handle — those are for
                        // fine-tuning via drag, not clearing.
                        val handlePx = 24.dp.toPx()
                        val s = dragStartFrac
                        val e = dragEndFrac
                        val nearHandle = (s != null && kotlin.math.abs(offset.x - s * size.width) < handlePx) ||
                            (e != null && kotlin.math.abs(offset.x - e * size.width) < handlePx)
                        if (!nearHandle) {
                            dragStartFrac = null
                            dragEndFrac = null
                            onSelectionCleared?.invoke()
                        }
                    }
                )
            }
    ) {
        val width = size.width
        val height = size.height
        // Reserve a dedicated bottom strip exclusively for the time-axis labels, so the
        // "0%" gridline label and the first time label (both previously anchored to the
        // very bottom of the canvas) no longer land on top of each other.
        val bottomAxisHeight = 16.dp.toPx()
        val plotHeight = height - bottomAxisHeight

        val timeDelta = (maxTime - minTime).toFloat()

        val points = activeLogs.map { log ->
            val x = if (timeDelta > 0) {
                ((log.timestamp - minTime) / timeDelta) * width
            } else {
                0f
            }
            val y = plotHeight - (log.batteryLevel / 100f) * plotHeight
            Offset(x, y)
        }

        // Over more than a day and a half the hours alone would repeat: show the weekday.
        val timeFormat = SimpleDateFormat(if (maxTime - minTime > 36 * 3600 * 1000L) "EEE" else "HH:mm", Locale.getDefault())
        val xLabelStyle = TextStyle(color = onSurface.copy(alpha = 0.55f * labelAlpha), fontSize = 10.sp)
        val minGap = 10.dp.toPx()
        val targetLabelCount = 6
        val candidateIndices = if (activeLogs.size <= targetLabelCount) {
            activeLogs.indices.toList()
        } else {
            (0 until targetLabelCount).map { i ->
                (i * (activeLogs.size - 1)) / (targetLabelCount - 1)
            }.distinct()
        }
        // Greedily decide which candidates actually fit without overlapping — computed once
        // here so the vertical reference lines (drawn early, behind the plot) and the text
        // labels themselves (drawn later, on top) stay in perfect sync.
        data class TimeLabel(val idx: Int, val x: Float, val labelX: Float, val text: String)
        val visibleLabels = mutableListOf<TimeLabel>()
        var lastDrawnRightEdge = -Float.MAX_VALUE
        candidateIndices.forEachIndexed { candidatePos, idx ->
            val log = activeLogs[idx]
            val x = points[idx].x
            val label = timeFormat.format(Date(log.timestamp))
            val measured = textMeasurer.measure(label, xLabelStyle)
            val labelX = (x - measured.size.width / 2f).coerceIn(0f, width - measured.size.width)
            val isLast = candidatePos == candidateIndices.lastIndex
            if (labelX >= lastDrawnRightEdge + minGap) {
                visibleLabels.add(TimeLabel(idx, x, labelX, label))
                lastDrawnRightEdge = labelX + measured.size.width
            } else if (isLast) {
                // The final (current time) label always wins if it would otherwise collide —
                // but instead of drawing on top of the previous one, remove that previous
                // label so there's never an overlap.
                if (visibleLabels.isNotEmpty()) visibleLabels.removeAt(visibleLabels.lastIndex)
                visibleLabels.add(TimeLabel(idx, x, labelX, label))
                lastDrawnRightEdge = labelX + measured.size.width
            }
        }

        // Draw horizontal grid lines with percentage labels (100/75/50/25/0)
        val textStyle = TextStyle(color = onSurface.copy(alpha = 0.55f * labelAlpha), fontSize = 10.sp)
        for (i in 0..4) {
            val gridY = plotHeight * (i / 4f)
            if (i in 1..3) {
                drawLine(
                    color = onSurface.copy(alpha = 0.1f),
                    start = Offset(0f, gridY),
                    end = Offset(width, gridY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                )
            }
            val pctLabel = Fmt.percent(ctx, 100 - i * 25)
            if (labelAlpha > 0f) drawText(
                textMeasurer = textMeasurer,
                text = pctLabel,
                topLeft = Offset(8.dp.toPx(), (gridY - 12.dp.toPx()).coerceIn(0f, plotHeight - 14.dp.toPx())),
                style = textStyle
            )
        }

        // Faint vertical reference lines directly under each time label, so it's clear
        // exactly which point on the curve each timestamp corresponds to.
        visibleLabels.forEach { tl ->
            drawLine(
                color = onSurface.copy(alpha = 0.07f),
                start = Offset(tl.x, 0f),
                end = Offset(tl.x, plotHeight),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Highlight the currently selected time range, if any, behind the line itself.
        if (!liftSelection && dragStartFrac != null && dragEndFrac != null) {
            val loFrac = minOf(dragStartFrac!!, dragEndFrac!!)
            val hiFrac = maxOf(dragStartFrac!!, dragEndFrac!!)
            drawRect(
                color = selectionColor.copy(alpha = 0.16f),
                topLeft = Offset(loFrac * width, 0f),
                size = Size((hiFrac - loFrac) * width, plotHeight)
            )
            drawLine(
                color = selectionColor.copy(alpha = 0.6f),
                start = Offset(loFrac * width, 0f),
                end = Offset(loFrac * width, plotHeight),
                strokeWidth = 1.5.dp.toPx()
            )
            drawLine(
                color = selectionColor.copy(alpha = 0.6f),
                start = Offset(hiFrac * width, 0f),
                end = Offset(hiFrac * width, plotHeight),
                strokeWidth = 1.5.dp.toPx()
            )
            // Grab handles — small filled circles at each edge, sized generously enough
            // to be an easy touch target for fine-tuning the selection afterwards.
            val handleRadius = 6.dp.toPx()
            drawCircle(color = selectionColor, radius = handleRadius, center = Offset(loFrac * width, plotHeight / 2f))
            drawCircle(color = Color.White, radius = handleRadius * 0.4f, center = Offset(loFrac * width, plotHeight / 2f))
            drawCircle(color = selectionColor, radius = handleRadius, center = Offset(hiFrac * width, plotHeight / 2f))
            drawCircle(color = Color.White, radius = handleRadius * 0.4f, center = Offset(hiFrac * width, plotHeight / 2f))
        }

        // Draw line pathway
        val path = Path().apply {
            if (points.isNotEmpty()) {
                moveTo(points[0].x, points[0].y)
                for (j in 1 until points.size) {
                    val pPrev = points[j - 1]
                    val pCurr = points[j]
                    // Bezier smoothing
                    val controlX = (pPrev.x + pCurr.x) / 2
                    cubicTo(controlX, pPrev.y, controlX, pCurr.y, pCurr.x, pCurr.y)
                }
            }
        }

        val lifted = liftSelection && dragStartFrac != null && dragEndFrac != null &&
            kotlin.math.abs(dragEndFrac!! - dragStartFrac!!) > 0.002f
        // The rest of the curve steps back while a stretch is lifted out of it.
        val baseAlpha = if (lifted) 0.4f else 1f
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(chartColor.copy(alpha = 0.65f * baseAlpha), chartColor.copy(alpha = baseAlpha))),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Draw glowing area under the path
        val fillPath = Path().apply {
            addPath(path)
            lineTo(width, plotHeight)
            lineTo(0f, plotHeight)
            close()
        }
        if (points.isNotEmpty()) {
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        chartColor.copy(alpha = 0.28f * baseAlpha),
                        chartColor.copy(alpha = 0.06f * baseAlpha),
                        chartColor.copy(alpha = 0.0f)
                    )
                )
            )
        }

        if (lifted) {
            val lo = minOf(dragStartFrac!!, dragEndFrac!!) * width
            val hi = maxOf(dragStartFrac!!, dragEndFrac!!) * width
            fun curveY(x: Float): Float {
                val j = points.indexOfFirst { it.x >= x }
                return when {
                    j <= 0 -> points.first().y
                    else -> {
                        val a = points[j - 1]; val b = points[j]
                        if (b.x == a.x) b.y else a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x)
                    }
                }
            }
            val lift = Offset(-3.dp.toPx(), -7.dp.toPx())
            // Its shadow where it was, then the stretch itself, raised toward the viewer.
            clipRect(left = lo, right = hi) {
                drawPath(fillPath, Color.Black.copy(alpha = 0.22f))
            }
            translate(lift.x, lift.y) {
                clipRect(left = lo, right = hi) {
                    drawPath(fillPath, Brush.verticalGradient(listOf(liftColor.copy(alpha = 0.55f), liftColor.copy(alpha = 0.05f)), 0f, plotHeight))
                    drawPath(path, liftColor.copy(alpha = 0.35f), style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(path, liftColor, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                val handleW = 8.dp.toPx()
                val handleH = 22.dp.toPx()
                for (x in listOf(lo, hi)) {
                    val y = curveY(x)
                    drawRoundRect(Color.White, Offset(x - handleW / 2, y - handleH / 2), Size(handleW, handleH), CornerRadius(handleW / 2))
                }
                // The drop on this stretch, in a pill above it.
                val dropPct = ((curveY(hi) - curveY(lo)) / plotHeight * 100f).let { kotlin.math.round(it).toInt() }.coerceAtLeast(0)
                val dropText = "−" + Fmt.percent(ctx, dropPct)
                val pillStyle = TextStyle(color = Color(0xFF1A0904), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                val m = textMeasurer.measure(dropText, pillStyle)
                val pw = m.size.width + 16.dp.toPx()
                val ph = m.size.height + 6.dp.toPx()
                val px = ((lo + hi) / 2 - pw / 2).coerceIn(0f, (width - pw).coerceAtLeast(0f))
                val py = (minOf(curveY(lo), curveY(hi)) - ph - 14.dp.toPx()).coerceAtLeast(0f)
                drawRoundRect(liftColor, Offset(px, py), Size(pw, ph), CornerRadius(ph / 2))
                drawText(m, topLeft = Offset(px + 8.dp.toPx(), py + 3.dp.toPx()))
            }
        }

        // Draw X Axis time labels — positions already computed above, in sync with the
        // vertical reference lines.
        if (labelAlpha > 0f) visibleLabels.forEach { tl ->
            drawText(
                textMeasurer = textMeasurer,
                text = tl.text,
                topLeft = Offset(tl.labelX, plotHeight + 2.dp.toPx()),
                style = xLabelStyle
            )
        }

        // Floating rounded badge on the last point showing the current battery %
        val lastPoint = points.last()
        if (labelAlpha <= 0f || lifted) {
            drawCircle(color = chartColor.copy(alpha = baseAlpha), radius = 4.dp.toPx(), center = lastPoint)
            return@Canvas
        }
        val badgeText = Fmt.percent(ctx, activeLogs.last().batteryLevel)
        val badgeTextStyle = TextStyle(color = Color(0xFF04261A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        val measuredBadge = textMeasurer.measure(badgeText, badgeTextStyle)
        val badgePaddingH = 10.dp.toPx()
        val badgePaddingV = 5.dp.toPx()
        val badgeWidth = measuredBadge.size.width + badgePaddingH * 2
        val badgeHeight = measuredBadge.size.height + badgePaddingV * 2
        val badgeX = (lastPoint.x - badgeWidth / 2f).coerceIn(0f, width - badgeWidth)
        val badgeY = (lastPoint.y - badgeHeight - 10.dp.toPx()).coerceAtLeast(0f)

        drawRoundRect(
            color = chartColor,
            topLeft = Offset(badgeX, badgeY),
            size = Size(badgeWidth, badgeHeight),
            cornerRadius = CornerRadius(badgeHeight / 2f, badgeHeight / 2f)
        )
        drawText(
            textMeasurer = textMeasurer,
            text = badgeText,
            topLeft = Offset(badgeX + badgePaddingH, badgeY + badgePaddingV),
            style = badgeTextStyle
        )
        drawCircle(
            color = chartColor.copy(alpha = 0.25f),
            radius = 9.dp.toPx(),
            center = lastPoint
        )
        drawCircle(
            color = chartColor,
            radius = 5.dp.toPx(),
            center = lastPoint
        )
        drawCircle(
            color = Color.White,
            radius = 2.dp.toPx(),
            center = lastPoint
        )
    }
}

@Composable
fun UsageBarChart(
    history: List<UsageHistoryEntity>,
    modifier: Modifier = Modifier,
    currentIndex: Int = history.lastIndex,
    // Bars after currentIndex are periods that haven't happened yet (later hours of
    // today): drawn as empty tracks with no "0dk" label.
    hideAfterCurrent: Boolean = false
) {
    val ctx = LocalContext.current
    val hoursFormat = stringResource(R.string.fmt_hours_decimal)
    val primaryColor = MaterialTheme.colorScheme.primary
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurface = MaterialTheme.colorScheme.onSurface
    val textMeasurer = rememberTextMeasurer()

    if (history.isEmpty()) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.chart_no_data),
                style = MaterialTheme.typography.bodyMedium,
                color = onSurface.copy(alpha = 0.5f)
            )
        }
        return
    }

    val displayHistory = remember(history) { history.takeLast(7) }
    val indexOffset = history.size - displayHistory.size

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height

        val maxSotMs = (displayHistory.maxOfOrNull { it.screenOnTimeMs } ?: 1L).coerceAtLeast(3600 * 1000L)
        // Room above the tallest bar for its value label — it used to be drawn partly
        // above the canvas and got cut off.
        val maxBarHeight = height - 20.dp.toPx() - 18.dp.toPx()
        val itemCount = displayHistory.size
        val barWidth = (width / (itemCount * 1.6f)).coerceAtLeast(16.dp.toPx())
        val spacing = (width - (barWidth * itemCount)) / (itemCount + 1)

        displayHistory.forEachIndexed { index, item ->
            val sotHours = item.screenOnTimeMs / (1000f * 60 * 60)
            val isFuture = hideAfterCurrent && index + indexOffset > currentIndex
            val barHeight = if (isFuture) 0f else (item.screenOnTimeMs.toFloat() / maxSotMs) * maxBarHeight
            val x = spacing + index * (barWidth + spacing)
            val y = height - 20.dp.toPx() - barHeight

            // The current period is drawn at full strength so "now" stands out; others sit
            // back slightly. (Used to always be the last bar — e.g. 20-24 highlighted at 08:50.)
            val isCurrent = index + indexOffset == currentIndex
            val barAlpha = if (isCurrent) 1f else 0.62f

            // Draw background track of bar
            drawRoundRect(
                color = containerColor.copy(alpha = 0.7f),
                topLeft = Offset(x, 0f),
                size = Size(barWidth, height - 20.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )

            // Draw actual bar
            if (barHeight > 0f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = barAlpha),
                            primaryColor.copy(alpha = 0.45f * barAlpha)
                        ),
                        startY = y,
                        endY = y + barHeight
                    ),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }

            // Draw x label
            val label = try {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val parsedDate = inputFormat.parse(item.date)
                val outputFormat = SimpleDateFormat("EE", Locale.getDefault())
                if (parsedDate != null) outputFormat.format(parsedDate) else item.date
            } catch (e: Exception) {
                item.date
            }

            val textLayoutResult = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = onSurface.copy(alpha = if (isCurrent) 0.9f else 0.55f),
                    fontSize = 10.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                )
            )
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = Offset(x + (barWidth - textLayoutResult.size.width) / 2, height - 16.dp.toPx())
            )

            // Draw value on top of bar
            if (isFuture) return@forEachIndexed
            // Minutes below an hour: "0,1sa" was hard to read, "6dk" isn't.
            val valueStr = if (item.screenOnTimeMs < 3600 * 1000L) {
                Fmt.duration(ctx, item.screenOnTimeMs)
            } else {
                hoursFormat.format(sotHours)
            }
            val valueLayoutResult = textMeasurer.measure(
                text = valueStr,
                style = TextStyle(
                    color = if (isCurrent) primaryColor else onSurface.copy(alpha = 0.75f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            drawText(
                textLayoutResult = valueLayoutResult,
                topLeft = Offset(x + (barWidth - valueLayoutResult.size.width) / 2, y - 14.dp.toPx())
            )
        }
    }
}
