package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.data.model.DeviceIdentity
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulsePeriwinkle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONObject
import com.example.i18n.Fmt
import com.example.i18n.L10n
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// The showcase is a fixed dark "stage" in both app themes, like a product film.
private val StageTop = Color(0xFF0E1B3A)
private val StageMid = Color(0xFF070B16)
private val StageEdge = Color(0xFF05070D)
private val StageText = Color(0xFFF1F4FA)
private val StageTextDim = Color(0xFFAAB3C8)
private val StageCaption = Color(0xFF7F8AA6)
private val BodyLight = Color(0xFF2A3348)
private val BodyMid = Color(0xFF121826)
private val BodyDark = Color(0xFF0B0F18)
private val BodyEdge = Color(0xFF3B4763)

/**
 * Home-screen hero: the person's own phone (name read from the device), drawn on a dark
 * stage with a slow blue wave and drifting particles. The "since last charge" ring lives
 * on the phone's screen. Motion: on first show the phone rises from lower and deeper,
 * turning into its resting angle (front always towards the viewer); it then floats,
 * follows the real phone's tilt, and turns away / shrinks as the page is scrolled
 * ([scrollProgress] 0 → 1). The 3D scene ([view3d]) draws the phone; until its first
 * frame is on screen — and on devices where WebGL doesn't work — a drawn phone doing the
 * same motion stands in, so the card is never empty.
 *
 * Everything animated is read in draw/layer lambdas, so frames redraw without
 * recomposing; the frame clock and sensor stop while the app isn't on screen.
 */
@Composable
fun DeviceShowcase(
    identity: DeviceIdentity,
    batteryPct: Int,
    sinceChargeMs: Long,
    health: String,
    temperatureC: Float,
    screenOnMs: Long,
    screenOffMs: Long,
    scrollProgress: () -> Float,
    view3d: Showcase3DView,
    isDark: Boolean = true,
    onEditName: (() -> Unit)? = null,
    onPhoneTap: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Stage colours follow the app theme; the phone itself (and its screen) stays dark.
    val textMain = if (isDark) StageText else Color(0xFF0E1220)
    val textDim = if (isDark) StageTextDim else Color(0xFF4E5668)
    val textCaption = if (isDark) StageCaption else Color(0xFF7A8499)
    val shape = RoundedCornerShape(28.dp)
    val transition = rememberInfiniteTransition(label = "showcase")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )

    // Intro progress 0 → 1 over the same 2.8s as the 3D scene, once per app session; the
    // scene is told when it started so both are at the same pose when the 3D fades in.
    var introPlayed by rememberSaveable { mutableStateOf(false) }
    val intro = remember { Animatable(if (introPlayed) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!introPlayed) {
            view3d.markIntroStarted()
            intro.animateTo(1f, tween(INTRO_MS, easing = LinearEasing))
        } else {
            view3d.markIntroSkipped()
        }
    }

    val tilt = rememberDeviceTilt()

    // The 3D view is a plain view above the app (ShowcaseHost), placed over this card's
    // phone part; tell it where the card is as the page lays out and scrolls.
    val host = LocalShowcaseHost.current
    val mirrored = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    androidx.compose.runtime.SideEffect { host?.mirrored = mirrored }
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(host) { onDispose { host?.hideCard() } }

    // Real 3D (three.js / WebGL) unless the device can't run it. The drawn phone stands in
    // only where the 3D one can't show: it isn't the same size or angle, so showing it
    // while the scene starts made the phone jump when the 3D one took over. Meanwhile the
    // card shows no phone and the 3D one fades in. It also stands in where the scene runs
    // but is never drawn in the card (seen on vivo / Android 17 inside Compose).
    val use3d = !view3d.webGlFailed && !view3d.cardBlank
    var waitedFor3d by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(STANDIN_AFTER_MS)
        waitedFor3d = true
    }
    val drawnAlpha by animateFloatAsState(
        targetValue = when {
            !use3d -> 1f
            view3d.sceneVisible -> 0f
            waitedFor3d -> 1f
            else -> 0f
        },
        // Out quickly: the 3D one, at another size and angle, is fading in.
        animationSpec = tween(if (use3d && view3d.sceneVisible) 120 else 350),
        label = "drawnPhone"
    )
    LaunchedEffect(identity, screenOnMs, screenOffMs, isDark) {
        view3d.setData(identity, screenOnMs, screenOffMs, skipIntro = introPlayed, light = !isDark)
        // The theme (the phone's finish) or the name changed: the widgets need its still too.
        if (introPlayed) view3d.saveSnapshotIfNeeded(identity)
    }
    LaunchedEffect(view3d) {
        snapshotFlow { Triple(scrollProgress(), tilt.x, tilt.y) }.collectLatest { (p, x, y) ->
            view3d.setMotion(p, x, y)
        }
    }
    LaunchedEffect(Unit) {
        // After the intro, coming back to the page shouldn't replay it.
        delay(INTRO_MS + 400L)
        introPlayed = true
        view3d.saveSnapshotIfNeeded(identity)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(400.dp)
            .border(1.dp, if (isDark) Color(0xFF16203A) else Color(0xFFD9E1F0), shape)
            .onGloballyPositioned { c ->
                cardCoords = c
                if (host != null) {
                    val p = c.positionInWindow()
                    val card = android.graphics.Rect(p.x.toInt(), p.y.toInt(), (p.x + c.size.width).toInt(), (p.y + c.size.height).toInt())
                    val v = c.boundsInWindow()
                    host.placeCard(card, android.graphics.Rect(v.left.toInt(), v.top.toInt(), v.right.toInt(), v.bottom.toInt()))
                }
            }
    ) {
        // The stage (also the 3D view's background now: the view is transparent and covers
        // only the phone's part of the card).
        StageBackground(phase = phase, isDark = isDark, modifier = Modifier.fillMaxSize().clip(shape))

        // Left: the name and battery facts, Apple-like type, fading out on scroll.
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 22.dp, top = 30.dp)
                // Ends before the phone (its left edge is at ~48% of a phone's card), and
                // the "Tap for details" pill keeps clear of it (placeCardText).
                .fillMaxWidth(0.42f)
                .onGloballyPositioned { c ->
                    val b = c.boundsInParent()
                    host?.placeCardText(if (mirrored) b.left else b.right, b.bottom)
                }
                // Large fonts: the whole block gets smaller instead of running off the card.
                .shrinkToFitHeight(bottomGap = 16.dp)
                .graphicsLayer {
                    val p = scrollProgress()
                    alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                    translationY = -p * 40.dp.toPx()
                }
        ) {
            Text(
                text = stringResource(com.example.R.string.showcase_caption),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.14.em,
                color = textCaption
            )
            Spacer(modifier = Modifier.height(8.dp))
            val longest = maxOf(identity.brand.length, identity.model.length)
            val nameSize = when {
                longest > 12 -> 24.sp
                longest > 8 -> 28.sp
                else -> 34.sp
            }
            // Tapping the name lets the person correct it (DeviceIdentity.setCustomName).
            Column(
                modifier = if (onEditName != null) Modifier.clickable(onClick = onEditName) else Modifier
            ) {
                FitText(
                    text = identity.brand,
                    fontSize = nameSize,
                    style = LocalTextStyle.current.copy(lineHeight = nameSize * 1.05f, letterSpacing = (-0.02).em),
                    fontWeight = FontWeight.ExtraBold,
                    color = textMain,
                    maxLines = 1
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FitText(
                        text = identity.model,
                        fontSize = nameSize,
                        style = LocalTextStyle.current.copy(lineHeight = nameSize * 1.05f, letterSpacing = (-0.02).em),
                        fontWeight = FontWeight.ExtraBold,
                        color = textMain,
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onEditName != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Outlined.Edit,
                            contentDescription = stringResource(com.example.R.string.device_name_edit),
                            tint = textCaption,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            FitText(
                text = identity.androidVersion,
                fontSize = 12.5.sp,
                color = textDim,
                minScale = 0.8f
            )
            FitText(
                text = stringResource(com.example.R.string.showcase_health, health, temperatureC),
                fontSize = 12.5.sp,
                color = textDim,
                maxLines = 2,
                minScale = 0.8f
            )
            Spacer(modifier = Modifier.height(24.dp))
            ShowcaseFact(value = Fmt.percent(LocalContext.current, batteryPct), label = stringResource(com.example.R.string.label_battery_level), main = textMain, dim = textDim)
            Spacer(modifier = Modifier.height(12.dp))
            ShowcaseFact(value = formatShowcaseTime(sinceChargeMs), label = stringResource(com.example.R.string.label_since_charge), main = textMain, dim = textDim)
        }

        // Right: the drawn phone (stand-in until the 3D scene is up, or fallback).
        if (drawnAlpha > 0f) Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                // A tablet: as tall as the phone, wider (the 3D one's proportions).
                .size(width = if (view3d.tablet) 200.dp else 150.dp, height = 300.dp)
                .graphicsLayer {
                    val p = scrollProgress()
                    // Same curves as the 3D intro (scene.js): turn eases in-out, rise eases out.
                    val k = intro.value
                    val kr = if (k < 0.5f) 4f * k * k * k else 1f - (-2f * k + 2f).let { it * it * it } / 2f
                    val ki = 1f - (1f - k).let { it * it * it * it }
                    cameraDistance = 14f * density
                    rotationY = -34f + 20f * kr + tilt.y + p * 32f
                    rotationX = tilt.x + 4f * (1f - ki)
                    rotationZ = 2.5f - 2.5f * (1f - kr)
                    val float = sin(phase.value * 2f * PI.toFloat() * 3f) * 4.dp.toPx()
                    translationY = float + p * 50.dp.toPx() + 18.dp.toPx() * (1f - ki)
                    val s = (1f - p * 0.12f) * (0.94f + 0.06f * ki)
                    scaleX = s
                    scaleY = s
                    alpha = drawnAlpha
                }
        ) {
            PhoneFront(
                screenOnMs = screenOnMs,
                screenOffMs = screenOffMs,
                lightPhone = !isDark && LIGHT_FINISH_HAS_LIGHT_SCREEN,
                tablet = view3d.tablet,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (onPhoneTap != null) {
            val openLabel = stringResource(com.example.R.string.showcase_open_analytics)
            // Tap on the phone: it opens its detail view, leaving the card where it is.
            val open = {
                val c = cardCoords
                if (c != null && c.isAttached) onPhoneTap(c.boundsInWindow())
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = if (view3d.tablet) 220.dp else 168.dp, height = 340.dp)
                    .semantics {
                        role = Role.Button
                        onClick(label = openLabel) { open(); true }
                    }
                    .pointerInput(Unit) { detectTapGestures(onTap = { open() }) }
            )
        }
    }
}

@Composable
private fun ShowcaseFact(value: String, label: String, main: Color, dim: Color) {
    FitText(text = value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = main)
    FitText(text = label, fontSize = 11.5.sp, color = dim, maxLines = 2, minScale = 0.8f)
}

/** 3D phone finish on the light stage (see FINISHES in showcase/src/scene.js): a dark
 *  graphite phone looked out of place there. */
private const val LIGHT_FINISH = "white"
private const val LIGHT_FINISH_HAS_LIGHT_SCREEN = true

private const val INTRO_MS = 1400 // same as INTRO_MS in showcase/src/scene.js
/** How long the card waits for the 3D phone before showing the drawn one instead. */
private const val STANDIN_AFTER_MS = 2500L
/** Flat copies of the card in a row before the 3D phone counts as not drawn (checkActuallyVisible). */
private const val FLAT_CHECKS = 3

/** Scales the content down (from its top-left corner) when it's taller than the space it has. */
private fun Modifier.shrinkToFitHeight(bottomGap: androidx.compose.ui.unit.Dp) = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
    val avail = (constraints.maxHeight - bottomGap.roundToPx()).coerceAtLeast(1)
    val s = if (constraints.hasBoundedHeight && p.height > avail) avail.toFloat() / p.height else 1f
    layout(p.width, kotlin.math.round(p.height * s).toInt()) {
        if (s == 1f) p.place(0, 0)
        else p.placeWithLayer(0, 0) {
            scaleX = s
            scaleY = s
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
        }
    }
}

@Composable
private fun formatShowcaseTime(ms: Long): String = Fmt.duration(LocalContext.current, ms)

private data class Particle(val x: Float, val y: Float, val radiusDp: Float, val speed: Float, val twinkle: Float, val alpha: Float)

/** Radial dark stage, a slow flowing blue wave field near the bottom, drifting particles. */
@Composable
private fun StageBackground(phase: State<Float>, isDark: Boolean, modifier: Modifier = Modifier) {
    val stage = if (isDark) listOf(StageTop, StageMid, StageEdge)
        else listOf(Color(0xFFD9E4FF), Color(0xFFEEF2FB), Color(0xFFF6F8FC))
    val particleColor = if (isDark) Color(0xFF9DB8FF) else Color(0xFF5B8CFF)
    val particles = remember {
        val rnd = Random(7)
        List(24) {
            Particle(
                x = rnd.nextFloat(),
                y = rnd.nextFloat(),
                radiusDp = 0.5f + rnd.nextFloat() * 0.9f,
                speed = 0.15f + rnd.nextFloat() * 0.35f,
                twinkle = rnd.nextFloat(),
                alpha = 0.25f + rnd.nextFloat() * 0.3f
            )
        }
    }
    Canvas(modifier = modifier) {
        val t = phase.value
        drawRect(
            Brush.radialGradient(
                colors = stage,
                center = Offset(size.width * 0.7f, size.height * 0.4f),
                radius = size.maxDimension * 0.8f
            )
        )

        // Wave field: five thin lines, fading from the centre out to both edges.
        val waveBrush = Brush.horizontalGradient(
            listOf(PulseBlue.copy(alpha = 0f), PulseBlue.copy(alpha = 0.55f), PulseBlue.copy(alpha = 0f))
        )
        val baseY = size.height * 0.74f
        val gap = 8.dp.toPx()
        val amp = 18.dp.toPx()
        for (i in 0 until 5) {
            val path = Path()
            var x = 0f
            while (x <= size.width + 6f) {
                val u = x / size.width
                val y = baseY + i * gap +
                    amp * sin(2f * PI.toFloat() * (u * 1.2f + t + i * 0.04f)) * 0.6f +
                    amp * sin(2f * PI.toFloat() * (u * 0.5f - t * 2f)) * 0.4f
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 6f
            }
            drawPath(path, brush = waveBrush, alpha = 0.9f - i * 0.17f, style = Stroke(width = 1.dp.toPx()))
        }

        // Particles drift upward slowly and twinkle.
        particles.forEach { p ->
            val y = ((p.y - t * p.speed) % 1f + 1f) % 1f
            val tw = 0.5f + 0.5f * sin(2f * PI.toFloat() * (t * 4f + p.twinkle))
            drawCircle(
                color = particleColor,
                radius = p.radiusDp.dp.toPx(),
                center = Offset(p.x * size.width, y * size.height),
                alpha = p.alpha * tw
            )
        }
    }
}

@Composable
private fun PhoneFront(screenOnMs: Long, screenOffMs: Long, lightPhone: Boolean, modifier: Modifier = Modifier, tablet: Boolean = false) {
    // A tablet: smaller corners, a wider bezel with the front camera in it.
    val bodyShape = RoundedCornerShape(if (tablet) 18.dp else 30.dp)
    // Same finish as the 3D phone (LIGHT_FINISH on the light stage), so the hand-over
    // from this stand-in to the 3D scene doesn't change the phone's colour.
    val body = if (lightPhone) listOf(Color(0xFFF1F3F7), Color(0xFFD9DDE5), Color(0xFFC3C9D3)) else listOf(BodyLight, BodyMid, BodyDark)
    val screenBg = if (lightPhone) listOf(Color(0xFFF4F7FF), Color(0xFFE1E8F7)) else listOf(Color(0xFF16224A), Color(0xFF0A1024))
    val onScreen = if (lightPhone) Color(0xFF0E1220) else StageText
    val onScreenDim = if (lightPhone) Color(0xFF4E5668) else StageTextDim
    Box(
        modifier = modifier
            .clip(bodyShape)
            .background(Brush.linearGradient(body))
            .border(1.5.dp, if (lightPhone) Color(0xFFB7BECB) else BodyEdge, bodyShape)
            .then(
                if (tablet) Modifier.drawWithContent {
                    drawContent()
                    drawCircle(Color.Black, radius = 2.5.dp.toPx(), center = Offset(size.width / 2, 5.dp.toPx()))
                } else Modifier
            )
            .padding(if (tablet) 10.dp else 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(if (tablet) 10.dp else 24.dp))
                .background(Brush.linearGradient(screenBg))
        ) {
            // Front camera punch-hole (a tablet's is in the bezel, above).
            if (!tablet) Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 9.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // The app's own ring (with the sun), recoloured for the dark phone screen
                // whatever the app theme is.
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme.copy(
                        onSurface = onScreen,
                        onSurfaceVariant = onScreenDim,
                        surfaceContainerHigh = if (lightPhone) Color(0xFFDDE4F3) else Color(0xFF1C2742)
                    ),
                    typography = MaterialTheme.typography,
                    shapes = MaterialTheme.shapes
                ) {
                    ScreenOnOffRing(
                        screenOnMs = screenOnMs,
                        screenOffMs = screenOffMs,
                        modifier = Modifier.size(112.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                // One line each: side by side they ran off the screen in longer languages.
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ScreenLegend(color = PulseBlue, text = stringResource(com.example.R.string.label_on_x, formatShowcaseTime(screenOnMs)), textColor = onScreenDim)
                    ScreenLegend(color = PulsePeriwinkle, text = stringResource(com.example.R.string.label_off_x, formatShowcaseTime(screenOffMs)), textColor = onScreenDim)
                }
            }
            // Soft diagonal glare across the glass.
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    Brush.linearGradient(
                        0.30f to Color.Transparent,
                        0.42f to Color.White.copy(alpha = 0.07f),
                        0.55f to Color.Transparent,
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                )
            }
        }
    }
}

@Composable
private fun ScreenLegend(color: Color, text: String, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(3.dp))
        FitText(text = text, fontSize = 9.sp, color = textColor)
    }
}

private class TiltState {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
}

/** Small tilt angles (degrees) following how the real phone is held, from the gravity
 *  sensor, smoothed and slowly re-centred. Listens only while the app is resumed. */
@Composable
private fun rememberDeviceTilt(): TiltState {
    val tilt = remember { TiltState() }
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var baseY = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gx = event.values[0]
                val gy = event.values[1]
                if (baseY.isNaN()) baseY = gy
                baseY += (gy - baseY) * 0.01f // drift back to however the phone is being held
                val targetY = (-gx / SensorManager.GRAVITY_EARTH * 12f).coerceIn(-12f, 12f)
                val targetX = ((gy - baseY) / SensorManager.GRAVITY_EARTH * 10f).coerceIn(-8f, 8f)
                tilt.y += (targetY - tilt.y) * 0.12f
                tilt.x += (targetX - tilt.x) * 0.12f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (sensor != null) {
                    sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                }
                Lifecycle.Event.ON_PAUSE -> sensorManager?.unregisterListener(listener)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorManager?.unregisterListener(listener)
        }
    }
    return tilt
}

/** Screenshot tests draw phones and tablets on one test machine: they set the answer. */
@androidx.annotation.VisibleForTesting
object TabletOverride { var value: Boolean? = null }

/** True on a tablet ([isTabletDevice]), for texts that name the device ("Your tablet"). */
@Composable
fun rememberIsTablet(): Boolean {
    val context = LocalContext.current
    return remember(context) { isTabletDevice(context) }
}

/** [phone] on phones and foldables, [tablet] on tablets: texts that name the device. */
@Composable
fun deviceString(phone: Int, tablet: Int): String =
    androidx.compose.ui.res.stringResource(if (rememberIsTablet()) tablet else phone)

/**
 * A tablet, not a phone: the showcase then shows a tablet. Android's own line between
 * them (smallest width 600dp); an unfolded foldable is that wide too but stays a phone
 * (it has a hinge sensor), and so does a phone in a big pop-up or desktop window.
 */
fun isTabletDevice(context: Context): Boolean {
    TabletOverride.value?.let { return it }
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager
    // The whole display, not this window (split screen on a tablet is still a tablet).
    val sw = try {
        if (android.os.Build.VERSION.SDK_INT >= 30 && wm != null) {
            val b = wm.maximumWindowMetrics.bounds
            (minOf(b.width(), b.height()) / context.resources.displayMetrics.density).toInt()
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION") wm?.defaultDisplay?.getRealMetrics(m)
            if (m.widthPixels > 0) (minOf(m.widthPixels, m.heightPixels) / m.density).toInt()
            else context.resources.configuration.smallestScreenWidthDp
        }
    } catch (_: Throwable) {
        context.resources.configuration.smallestScreenWidthDp
    }
    val foldable = android.os.Build.VERSION.SDK_INT >= 30 &&
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
    return sw >= 600 && !foldable
}

/**
 * WebView hosting the three.js showcase (app/src/main/assets/showcase, built from
 * /showcase). Touch is ignored so the home page scrolls normally over it. Kept alive by
 * [rememberShowcase3D] across the list item leaving/re-entering the screen, so scrolling
 * back doesn't reload the scene.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class Showcase3DView(context: Context) : WebView(context) {
    /** The scene shows a tablet instead of a phone ([isTabletDevice]). */
    val tablet = isTabletDevice(context)
    var webGlFailed by mutableStateOf(false)
        private set
    /** The scene runs but is not drawn inside the card (the detail view may still work). */
    var cardBlank by mutableStateOf(false)
        private set
    /** Why [webGlFailed] was set (diagnostics). */
    var failReason = ""
        private set
    /** True once the scene's first frame has been drawn while on screen. */
    var sceneVisible by mutableStateOf(false)
        private set
    // uptime when the Compose intro started (0 = not yet, -1 = no intro this time).
    private var introStartedAt = 0L
    private var ready = false
    private var pendingData: String? = null
    private var lastMotion = ""
    private var lightStage = false

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT) // the page draws the rounded stage
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        settings.javaScriptEnabled = true
        settings.allowContentAccess = false
        // One CSS px = one dp, always: no page zoom, and no text zoom from a large system
        // font size (the page sizes its own type). The page was showing ~3x too big.
        settings.textZoom = 100
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = false
        addJavascriptInterface(Bridge(), "AndroidShowcase")
        // If the page's renderer dies (GPU driver trouble), the app must not die with it:
        // drop the 3D view and let the flat phone stand in.
        webViewClient = object : android.webkit.WebViewClient() {
            override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                failReason = "renderer gone"
                webGlFailed = true
                interactive = false
                (parent as? android.view.ViewGroup)?.removeView(this@Showcase3DView)
                return true
            }
        }
        loadUrl("file:///android_asset/showcase/index.html" + if (tablet) "#tablet" else "")
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onReady() {
            post {
                ready = true
                if (isAttachedToWindow) onShown()
                pendingData?.let { evaluateJavascript("Showcase.setData($it)", null) }
                pendingCardPart?.let { evaluateJavascript(it, null) }
                if (lastMotion.isNotEmpty()) evaluateJavascript(lastMotion, null)
            }
        }

        @JavascriptInterface
        fun onFirstFrame() {
            post { sceneVisible = true; onCardStateChanged() }
        }

        @JavascriptInterface
        fun onWebGlFailed() {
            post { failReason = "webgl"; webGlFailed = true; onCardStateChanged() }
        }

        // Detail view (ShowcaseDetail.kt): first frame in it, back at the card's framing,
        // first frame at card size again.
        @JavascriptInterface
        fun onDetailFrame() { post { detailEvents.tryEmit("frame") } }

        @JavascriptInterface
        fun onDetailClosed() { post { detailEvents.tryEmit("closed") } }

        @JavascriptInterface
        fun onCardFrame() { post { detailEvents.tryEmit("card") } }

        // The detail page's own buttons: "close" (already flying back) or "more".
        @JavascriptInterface
        fun onDetailAction(action: String) { post { detailEvents.tryEmit(action) } }
    }

    /** Takes touches only while the detail view (with its buttons) is open. */
    var interactive = false

    /** Card size and the x offset of the part this view covers, in CSS px (ShowcaseHost);
     *  (tx, ty): where the card's texts end, in the page; [rtl]: they are right of the phone. */
    fun setCardPart(cw: Float, ch: Float, ox: Float, tx: Float = -1f, ty: Float = 0f, rtl: Boolean = false) {
        val js = "Showcase.setCardPart(%.1f,%.1f,%.1f,%.0f,%.0f,%b)".format(java.util.Locale.US, cw, ch, ox, tx, ty, rtl)
        if (ready) evaluateJavascript(js, null) else pendingCardPart = js
    }
    private var pendingCardPart: String? = null

    val detailEvents = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Card at (x, y, w, h) in the full-screen view (vw x vh), all in CSS px; items and
     *  labels as JSON (detailJson). */
    fun openDetail(x: Float, y: Float, w: Float, h: Float, vw: Float, vh: Float, items: String, ui: String, stageX: Float = x, stageW: Float = w) {
        if (!ready) return
        val js = "Showcase.openDetail({x:%.1f,y:%.1f,w:%.1f,h:%.1f,sx:%.1f,sw:%.1f},%.1f,%.1f,%s,%s)".format(java.util.Locale.US, x, y, w, h, stageX, stageW, vw, vh, items, ui)
        evaluateJavascript(js, null)
    }

    fun selectItem(k: Int) { if (ready) evaluateJavascript("Showcase.selectItem($k)", null) }

    fun closeDetail() { if (ready) evaluateJavascript("Showcase.closeDetail()", null) }

    fun cancelDetail() { if (ready) evaluateJavascript("Showcase.cancelDetail()", null) }

    /** The 3D phone's state in the card changed ([sceneVisible], [cardBlank], [webGlFailed]). */
    var onCardStateChanged: () -> Unit = {}
    private var paused = false

    /** Where the phone should be, in the window, if this view is really showing it there now:
     *  not hidden or faded for a moment (opening or closing the detail view, changing pages,
     *  waiting for its first frame at the card's size) and not scrolled partly away. */
    private fun phoneAreaOnScreen(decor: android.view.View): android.graphics.Rect? {
        if (!sceneVisible || paused || interactive || !isShown || !hasWindowFocus() || alpha < 1f || width < 16 || height < 16) return null
        val inView = android.graphics.Rect(width * 15 / 100, height * 15 / 100, width * 85 / 100, height * 85 / 100)
        if (clipBounds?.contains(inView) == false) return null
        val loc = IntArray(2)
        getLocationInWindow(loc)
        inView.offset(loc[0], loc[1])
        return inView.takeIf { it.left >= 0 && it.top >= 0 && it.right <= decor.width && it.bottom <= decor.height }
    }

    /**
     * Safety net: the scene can run fine yet never reach the screen (a WebView not being
     * composited on some devices). Copy the pixels where the phone should be, from the
     * window itself; if that area stays one flat colour, show the drawn (non-WebGL) phone.
     * One flat copy isn't enough: taken while the view was hidden for a moment (just back from
     * the detail view) it switched to the drawn phone for good, over the working 3D one.
     */
    private fun checkActuallyVisible(attempt: Int, flat: Int = 0) {
        if (webGlFailed || cardBlank || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        fun again(delayMs: Long, flatSoFar: Int) {
            if (attempt < 12) postDelayed({ checkActuallyVisible(attempt + 1, flatSoFar) }, delayMs)
        }
        val activity = findActivity(context) ?: return
        val decor = activity.window.decorView
        val rect = phoneAreaOnScreen(decor)
        if (rect == null) {
            again(2_000L, 0)
            return
        }
        val bitmap = android.graphics.Bitmap.createBitmap(
            (rect.width() / 8).coerceAtLeast(1), (rect.height() / 8).coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888
        )
        try {
            android.view.PixelCopy.request(activity.window, rect, bitmap, { result ->
                val looksEmpty = result == android.view.PixelCopy.SUCCESS && looksFlat(bitmap)
                bitmap.recycle()
                when {
                    !looksEmpty -> if (result != android.view.PixelCopy.SUCCESS) again(2_000L, flat)
                    phoneAreaOnScreen(decor) != rect -> again(2_000L, 0) // it moved or hid meanwhile
                    flat + 1 < FLAT_CHECKS -> again(1_000L, flat + 1)
                    else -> {
                        failReason = "blank (luma ${lastRange}, ${rect.width()}x${rect.height()} @${rect.left},${rect.top}, try $attempt)"
                        cardBlank = true
                        onCardStateChanged()
                    }
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (_: Throwable) {
            bitmap.recycle()
        }
    }

    private var lastRange = -1

    /** Copies [rect] of the window and calls [onResult] with true if it is one flat colour. */
    fun checkBlank(rect: android.graphics.Rect, onResult: (Boolean) -> Unit) {
        val activity = findActivity(context)
        if (activity == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || rect.width() < 8 || rect.height() < 8) { onResult(false); return }
        val bitmap = android.graphics.Bitmap.createBitmap((rect.width() / 8).coerceAtLeast(1), (rect.height() / 8).coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
        try {
            android.view.PixelCopy.request(activity.window, rect, bitmap, { result ->
                onResult(result == android.view.PixelCopy.SUCCESS && looksFlat(bitmap))
                bitmap.recycle()
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (_: Throwable) {
            bitmap.recycle()
            onResult(false)
        }
    }

    private fun looksFlat(bitmap: android.graphics.Bitmap): Boolean {
        var min = 255
        var max = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val c = bitmap.getPixel(x, y)
            val luma = (android.graphics.Color.red(c) * 3 + android.graphics.Color.green(c) * 6 + android.graphics.Color.blue(c)) / 10
            if (luma < min) min = luma
            if (luma > max) max = luma
        }
        lastRange = max - min
        return max - min < 14 // the real scene has a lit metal frame and screen; a blank card doesn't
    }

    private fun findActivity(ctx: Context): android.app.Activity? {
        var c: Context? = ctx
        while (c is android.content.ContextWrapper) {
            if (c is android.app.Activity) return c
            c = c.baseContext
        }
        return null
    }

    // The page is loaded as soon as the app starts (see MainActivity), usually before the
    // home screen is showing; the intro turn only starts once the view is actually on screen.
    private var shownOnce = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (ready) onShown()
    }

    fun markIntroStarted() {
        if (introStartedAt == 0L) introStartedAt = android.os.SystemClock.uptimeMillis()
    }

    fun markIntroSkipped() {
        introStartedAt = -1L
    }

    private fun onShown() {
        // Join the intro where the drawn phone already is, so the switch to 3D is seamless.
        val elapsed = when {
            introStartedAt < 0L -> 60_000L
            introStartedAt == 0L -> 0L
            else -> android.os.SystemClock.uptimeMillis() - introStartedAt
        }
        evaluateJavascript("Showcase.play($elapsed)", null)
        if (!shownOnce) {
            shownOnce = true
            postDelayed({ checkActuallyVisible(attempt = 0) }, 3_000L)
        }
    }

    /** Refreshes the widgets' phone still when there is none yet, the phone's name changed,
     *  or it's a week old — not on every launch (taking it briefly resizes the scene). Call
     *  after the intro, so that resize isn't noticeable. */
    fun saveSnapshotIfNeeded(identity: DeviceIdentity) {
        if (!ready || webGlFailed) return
        val light = lightStage
        val file = com.example.widget.ScreenPulseWidgetProvider.phoneImageFile(context, light)
        val prefs = context.getSharedPreferences("showcase", Context.MODE_PRIVATE)
        // One still per theme, since it shows the current finish.
        val key = if (light) "snapshot_id_light" else "snapshot_id_dark"
        // With the device's form: a tablet's still (a tablet now) replaces the old phone one.
        val id = "${identity.brand}|${identity.model}" + if (tablet) "|tablet" else ""
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 7L * 24 * 3600 * 1000
        if (fresh && prefs.getString(key, null) == id) return
        prefs.edit().putString(key, id).apply()
        saveSnapshot(light)
    }

    /** Saves a still of the 3D phone for the home-screen widgets (which can't run WebGL)
     *  and refreshes them. */
    private fun saveSnapshot(light: Boolean) {
        evaluateJavascript("Showcase.snapshot(360,560)") { result ->
            val appContext = context.applicationContext
            Thread {
                try {
                    val dataUrl = org.json.JSONTokener(result).nextValue() as? String ?: return@Thread
                    val bytes = android.util.Base64.decode(dataUrl.substringAfter(','), android.util.Base64.DEFAULT)
                    val target = com.example.widget.ScreenPulseWidgetProvider.phoneImageFile(appContext, light)
                    val tmp = java.io.File(appContext.filesDir, target.name + ".tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(target)
                    java.io.File(appContext.filesDir, com.example.widget.ScreenPulseWidgetProvider.OLD_PHONE_IMAGE_FILE).delete()
                    com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(appContext)
                } catch (_: Throwable) {
                }
            }.start()
        }
    }

    fun setData(identity: DeviceIdentity, screenOnMs: Long, screenOffMs: Long, skipIntro: Boolean, light: Boolean) {
        val json = JSONObject()
            .put("brand", identity.brand)
            .put("model", identity.model)
            .put("family", identity.family.name)
            .put("screenOnMs", screenOnMs)
            .put("screenOffMs", screenOffMs)
            .put("skipIntro", skipIntro)
            .put("light", light)
            .put(
                "labels",
                JSONObject()
                    .put("tap", L10n.s(context, com.example.R.string.showcase_tap_hint))
                    .put("screenOn", L10n.s(context, com.example.R.string.label_screen_on))
                    // Raw templates (no formatting): formatting numbers here would give
                    // locale digits (e.g. Arabic-Indic) that the replace() can't find.
                    .put("on", rawTemplate(com.example.R.string.label_on_x).replace("%1\$s", "{t}"))
                    .put("off", rawTemplate(com.example.R.string.label_off_x).replace("%1\$s", "{t}"))
                    .put("hm", rawTemplate(com.example.R.string.fmt_duration_hm).replace("%1\$d", "{h}").replace("%2\$d", "{m}"))
                    .put("m", rawTemplate(com.example.R.string.fmt_duration_m).replace("%1\$d", "{m}"))
            )
            .put("finish", if (light) LIGHT_FINISH else "graphite")
            .toString()
        pendingData = json
        lightStage = light
        if (ready) evaluateJavascript("Showcase.setData($json)", null)
    }

    private fun rawTemplate(id: Int): String = L10n.resources(context).getString(id)

    fun setMotion(scroll: Float, tiltX: Float, tiltY: Float) {
        val js = "Showcase.setScroll(%.3f);Showcase.setTilt(%.2f,%.2f)".format(java.util.Locale.US, scroll, tiltX, tiltY)
        if (js == lastMotion) return
        lastMotion = js
        if (ready) evaluateJavascript(js, null)
    }

    fun setPaused(paused: Boolean) {
        this.paused = paused
        if (paused) onPause() else onResume()
        if (ready) evaluateJavascript("Showcase.pause($paused)", null)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = if (interactive) super.onTouchEvent(event) else false

    // In the card, touches go through to the app underneath (the tap on the phone, scrolling).
    override fun dispatchTouchEvent(event: MotionEvent?): Boolean = if (interactive) super.dispatchTouchEvent(event) else false
}

/** One showcase WebView for the home screen's lifetime: paused with the app, destroyed
 *  when the home screen leaves composition. */
/** The showcase view MainActivity creates at startup so the scene is loaded by the time
 *  the home screen appears (null in previews/tests: then [rememberShowcase3D] makes one). */
val LocalShowcase3D = androidx.compose.runtime.staticCompositionLocalOf<Showcase3DView?> { null }

@Composable
fun rememberShowcase3D(): Showcase3DView {
    LocalShowcase3D.current?.let { return it }
    val context = LocalContext.current
    val view = remember { Showcase3DView(context) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> view.setPaused(true)
                Lifecycle.Event.ON_RESUME -> view.setPaused(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
    }
    return view
}
