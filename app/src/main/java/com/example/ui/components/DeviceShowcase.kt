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
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.data.model.DeviceIdentity
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulsePeriwinkle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONObject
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
 * on the drawn phone's screen. Motion: on first show the phone turns from its back
 * (camera layout by brand) to the front; it then floats, follows the real phone's tilt,
 * and turns away / shrinks as the page is scrolled ([scrollProgress] 0 → 1).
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
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(28.dp)
    val transition = rememberInfiniteTransition(label = "showcase")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )

    // Intro turn: 1 = showing the back, 0 = front. Once per app session.
    var introPlayed by rememberSaveable { mutableStateOf(false) }
    val intro = remember { Animatable(if (introPlayed) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!introPlayed && view3d.webGlFailed) {
            delay(250)
            intro.animateTo(0f, tween(2400, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        }
    }

    val tilt = rememberDeviceTilt()

    // Real 3D (three.js / WebGL) unless the device can't run it; then the drawn phone below.
    val use3d = !view3d.webGlFailed
    LaunchedEffect(identity, screenOnMs, screenOffMs) {
        view3d.setData(identity, screenOnMs, screenOffMs, skipIntro = introPlayed)
    }
    LaunchedEffect(view3d) {
        snapshotFlow { Triple(scrollProgress(), tilt.x, tilt.y) }.collectLatest { (p, x, y) ->
            view3d.setMotion(p, x, y)
        }
    }
    LaunchedEffect(Unit) {
        // The 3D intro runs ~2.8s; after that, coming back to the page shouldn't replay it.
        delay(3200)
        introPlayed = true
        view3d.saveSnapshotIfNeeded(identity)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(400.dp)
            .border(1.dp, Color(0xFF16203A), shape)
    ) {
        if (use3d) {
            // Deliberately NOT inside a Compose clip: on some devices (seen on vivo,
            // Android 17) a WebView under a rounded clip is never composited — the scene
            // ran (the widget still got its snapshot) but the card stayed empty. The page
            // rounds its own corners instead (assets/showcase, border-radius).
            AndroidView(
                factory = { view3d.also { (it.parent as? ViewGroup)?.removeView(it) } },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            StageBackground(phase = phase, modifier = Modifier.fillMaxSize().clip(shape))
        }

        // Left: the name and battery facts, Apple-like type, fading out on scroll.
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 22.dp, top = 30.dp)
                .fillMaxWidth(0.5f)
                .graphicsLayer {
                    val p = scrollProgress()
                    alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                    translationY = -p * 40.dp.toPx()
                }
        ) {
            Text(
                text = "CİHAZINIZ",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.14.em,
                color = StageCaption
            )
            Spacer(modifier = Modifier.height(8.dp))
            val longest = maxOf(identity.brand.length, identity.model.length)
            val nameSize = when {
                longest > 12 -> 24.sp
                longest > 8 -> 28.sp
                else -> 34.sp
            }
            Text(
                text = identity.brand,
                fontSize = nameSize,
                lineHeight = nameSize * 1.05f,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).em,
                color = StageText,
                maxLines = 1
            )
            Text(
                text = identity.model,
                fontSize = nameSize,
                lineHeight = nameSize * 1.05f,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).em,
                color = StageText,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = identity.androidVersion,
                fontSize = 12.5.sp,
                color = StageTextDim
            )
            Text(
                text = "Pil sağlığı $health · " + "%.1f°C".format(temperatureC),
                fontSize = 12.5.sp,
                color = StageTextDim
            )
            Spacer(modifier = Modifier.height(24.dp))
            ShowcaseFact(value = "%$batteryPct", label = "Pil seviyesi")
            Spacer(modifier = Modifier.height(12.dp))
            ShowcaseFact(value = formatShowcaseTime(sinceChargeMs), label = "Şarjdan beri")
        }

        // Right: the phone (fallback drawing; in 3D the scene draws it).
        if (!use3d) Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .size(width = 150.dp, height = 300.dp)
                .graphicsLayer {
                    val p = scrollProgress()
                    cameraDistance = 14f * density
                    rotationY = -14f + intro.value * 180f + tilt.y + p * 32f
                    rotationX = tilt.x
                    rotationZ = 2.5f
                    val float = sin(phase.value * 2f * PI.toFloat() * 3f) * 4.dp.toPx()
                    translationY = float + p * 50.dp.toPx()
                    val s = 1f - p * 0.12f
                    scaleX = s
                    scaleY = s
                }
        ) {
            // Past 90° we're looking at the back; mirrored so it reads the right way round.
            if (intro.value > 0.5f) {
                PhoneBack(
                    identity = identity,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = -1f }
                )
            } else {
                PhoneFront(screenOnMs = screenOnMs, screenOffMs = screenOffMs, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun ShowcaseFact(value: String, label: String) {
    Text(text = value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = StageText, maxLines = 1)
    Text(text = label, fontSize = 11.5.sp, color = StageTextDim)
}

private fun formatShowcaseTime(ms: Long): String {
    val totalMin = ms / 60_000
    return if (totalMin >= 60) "${totalMin / 60}sa ${totalMin % 60}dk" else "${totalMin}dk"
}

private data class Particle(val x: Float, val y: Float, val radiusDp: Float, val speed: Float, val twinkle: Float, val alpha: Float)

/** Radial dark stage, a slow flowing blue wave field near the bottom, drifting particles. */
@Composable
private fun StageBackground(phase: State<Float>, modifier: Modifier = Modifier) {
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
                colors = listOf(StageTop, StageMid, StageEdge),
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
                color = Color(0xFF9DB8FF),
                radius = p.radiusDp.dp.toPx(),
                center = Offset(p.x * size.width, y * size.height),
                alpha = p.alpha * tw
            )
        }
    }
}

@Composable
private fun PhoneFront(screenOnMs: Long, screenOffMs: Long, modifier: Modifier = Modifier) {
    val bodyShape = RoundedCornerShape(30.dp)
    Box(
        modifier = modifier
            .clip(bodyShape)
            .background(Brush.linearGradient(listOf(BodyLight, BodyMid, BodyDark)))
            .border(1.5.dp, BodyEdge, bodyShape)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF16224A), Color(0xFF0A1024))))
        ) {
            // Front camera punch-hole.
            Box(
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
                        onSurface = StageText,
                        onSurfaceVariant = StageTextDim,
                        surfaceContainerHigh = Color(0xFF1C2742)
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
                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenLegend(color = PulseBlue, text = "Açık ${formatShowcaseTime(screenOnMs)}")
                    Spacer(modifier = Modifier.width(8.dp))
                    ScreenLegend(color = PulsePeriwinkle, text = "Kapalı ${formatShowcaseTime(screenOffMs)}")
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
private fun ScreenLegend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(3.dp))
        Text(text = text, fontSize = 8.5.sp, color = StageTextDim, maxLines = 1)
    }
}

/** The phone's back, with a camera layout in the style of its brand family. */
@Composable
private fun PhoneBack(identity: DeviceIdentity, modifier: Modifier = Modifier) {
    val bodyShape = RoundedCornerShape(30.dp)
    Box(
        modifier = modifier
            .clip(bodyShape)
            .background(Brush.linearGradient(listOf(Color(0xFF323C55), Color(0xFF1A2133), BodyDark)))
            .border(1.5.dp, BodyEdge, bodyShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (identity.family) {
                DeviceIdentity.Family.VIVO -> {
                    // Large round camera island, two big lenses.
                    val c = Offset(42.dp.toPx(), 56.dp.toPx())
                    drawCircle(Color(0xFF151B2A), radius = 32.dp.toPx(), center = c)
                    drawCircle(BodyEdge, radius = 32.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
                    lens(Offset(c.x, c.y - 13.dp.toPx()), 10.dp.toPx())
                    lens(Offset(c.x, c.y + 13.dp.toPx()), 10.dp.toPx())
                    flash(Offset(c.x + 21.dp.toPx(), c.y))
                }
                DeviceIdentity.Family.SAMSUNG -> {
                    // Separate lenses in a vertical column, no island.
                    for (i in 0 until 3) lens(Offset(28.dp.toPx(), (30 + i * 27).dp.toPx()), 10.dp.toPx())
                    flash(Offset(50.dp.toPx(), 34.dp.toPx()))
                }
                DeviceIdentity.Family.XIAOMI -> {
                    island(Offset(14.dp.toPx(), 14.dp.toPx()), Size(62.dp.toPx(), 62.dp.toPx()), 16.dp.toPx())
                    lens(Offset(31.dp.toPx(), 31.dp.toPx()), 9.dp.toPx())
                    lens(Offset(59.dp.toPx(), 31.dp.toPx()), 9.dp.toPx())
                    lens(Offset(31.dp.toPx(), 59.dp.toPx()), 7.dp.toPx())
                    flash(Offset(59.dp.toPx(), 59.dp.toPx()))
                }
                DeviceIdentity.Family.OPPO -> {
                    island(Offset(14.dp.toPx(), 14.dp.toPx()), Size(44.dp.toPx(), 92.dp.toPx()), 16.dp.toPx())
                    lens(Offset(36.dp.toPx(), 36.dp.toPx()), 11.dp.toPx())
                    lens(Offset(36.dp.toPx(), 66.dp.toPx()), 9.dp.toPx())
                    flash(Offset(36.dp.toPx(), 91.dp.toPx()))
                }
                DeviceIdentity.Family.PIXEL -> {
                    // Full-width camera bar.
                    island(Offset(0f, 46.dp.toPx()), Size(size.width, 34.dp.toPx()), 17.dp.toPx())
                    lens(Offset(32.dp.toPx(), 63.dp.toPx()), 10.dp.toPx())
                    lens(Offset(58.dp.toPx(), 63.dp.toPx()), 10.dp.toPx())
                    flash(Offset(size.width - 34.dp.toPx(), 63.dp.toPx()))
                }
                DeviceIdentity.Family.HONOR -> {
                    val c = Offset(size.width / 2, 62.dp.toPx())
                    drawCircle(Color(0xFF151B2A), radius = 38.dp.toPx(), center = c)
                    drawCircle(BodyEdge, radius = 38.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
                    lens(Offset(c.x - 15.dp.toPx(), c.y - 10.dp.toPx()), 10.dp.toPx())
                    lens(Offset(c.x + 15.dp.toPx(), c.y - 10.dp.toPx()), 10.dp.toPx())
                    lens(Offset(c.x, c.y + 16.dp.toPx()), 9.dp.toPx())
                }
                DeviceIdentity.Family.GENERIC -> {
                    island(Offset(14.dp.toPx(), 14.dp.toPx()), Size(48.dp.toPx(), 80.dp.toPx()), 16.dp.toPx())
                    lens(Offset(38.dp.toPx(), 38.dp.toPx()), 11.dp.toPx())
                    lens(Offset(38.dp.toPx(), 70.dp.toPx()), 9.dp.toPx())
                }
            }
        }
        Text(
            text = identity.brand.lowercase(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.em,
            color = StageTextDim.copy(alpha = 0.6f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp)
        )
    }
}

private fun DrawScope.island(topLeft: Offset, size: Size, corner: Float) {
    drawRoundRect(Color(0xFF151B2A), topLeft = topLeft, size = size, cornerRadius = CornerRadius(corner, corner))
    drawRoundRect(BodyEdge, topLeft = topLeft, size = size, cornerRadius = CornerRadius(corner, corner), style = Stroke(1.5.dp.toPx()))
}

private fun DrawScope.lens(center: Offset, radius: Float) {
    drawCircle(Color(0xFF05070C), radius = radius, center = center)
    drawCircle(Color(0xFF2B3550), radius = radius, center = center, style = Stroke(2.dp.toPx()))
    drawCircle(Color(0xFF1D2A4A), radius = radius * 0.45f, center = center)
    drawCircle(Color.White.copy(alpha = 0.25f), radius = radius * 0.16f, center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f))
}

private fun DrawScope.flash(center: Offset) {
    drawCircle(Color(0xFFE9E4D0).copy(alpha = 0.8f), radius = 3.5.dp.toPx(), center = center)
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

/**
 * WebView hosting the three.js showcase (app/src/main/assets/showcase, built from
 * /showcase). Touch is ignored so the home page scrolls normally over it. Kept alive by
 * [rememberShowcase3D] across the list item leaving/re-entering the screen, so scrolling
 * back doesn't reload the scene.
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class Showcase3DView(context: Context) : WebView(context) {
    var webGlFailed by mutableStateOf(false)
        private set
    private var ready = false
    private var pendingData: String? = null
    private var lastMotion = ""

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT) // the page draws the rounded stage
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        settings.javaScriptEnabled = true
        settings.allowContentAccess = false
        addJavascriptInterface(Bridge(), "AndroidShowcase")
        loadUrl("file:///android_asset/showcase/index.html")
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onReady() {
            post {
                ready = true
                if (isAttachedToWindow) onShown()
                pendingData?.let { evaluateJavascript("Showcase.setData($it)", null) }
                if (lastMotion.isNotEmpty()) evaluateJavascript(lastMotion, null)
            }
        }

        @JavascriptInterface
        fun onWebGlFailed() {
            post { webGlFailed = true }
        }
    }

    /**
     * Safety net: the scene can run fine yet never reach the screen (a WebView not being
     * composited on some devices). Copy the pixels where the phone should be, from the
     * window itself; if that area is one flat colour, show the drawn (non-WebGL) phone.
     */
    private fun checkActuallyVisible(attempt: Int) {
        if (webGlFailed || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        val activity = findActivity(context) ?: return
        val loc = IntArray(2)
        getLocationInWindow(loc)
        val decor = activity.window.decorView
        // Right part only: the Compose text sits over the left half and would hide a blank scene.
        val left = loc[0] + width * 55 / 100
        val top = loc[1] + height * 15 / 100
        val rect = android.graphics.Rect(left, top, loc[0] + width, loc[1] + height * 85 / 100)
        val onScreen = isAttachedToWindow && width > 0 && height > 0 && rect.width() > 8 && rect.height() > 8 &&
            rect.left >= 0 && rect.top >= 0 && rect.right <= decor.width && rect.bottom <= decor.height
        if (!onScreen) {
            // Scrolled away or not laid out yet: try again a little later (a few times).
            if (attempt < 5) postDelayed({ checkActuallyVisible(attempt + 1) }, 2_000L)
            return
        }
        val bitmap = android.graphics.Bitmap.createBitmap(
            (rect.width() / 8).coerceAtLeast(1), (rect.height() / 8).coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888
        )
        try {
            android.view.PixelCopy.request(activity.window, rect, bitmap, { result ->
                if (result == android.view.PixelCopy.SUCCESS && looksFlat(bitmap)) webGlFailed = true
                bitmap.recycle()
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (_: Throwable) {
            bitmap.recycle()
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

    private fun onShown() {
        evaluateJavascript("Showcase.play()", null)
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
        val file = java.io.File(context.filesDir, com.example.widget.ScreenPulseWidgetProvider.PHONE_IMAGE_FILE)
        val prefs = context.getSharedPreferences("showcase", Context.MODE_PRIVATE)
        val id = "${identity.brand}|${identity.model}"
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 7L * 24 * 3600 * 1000
        if (fresh && prefs.getString("snapshot_id", null) == id) return
        prefs.edit().putString("snapshot_id", id).apply()
        saveSnapshot()
    }

    /** Saves a still of the 3D phone for the home-screen widgets (which can't run WebGL)
     *  and refreshes them. */
    private fun saveSnapshot() {
        evaluateJavascript("Showcase.snapshot(360,560)") { result ->
            val appContext = context.applicationContext
            Thread {
                try {
                    val dataUrl = org.json.JSONTokener(result).nextValue() as? String ?: return@Thread
                    val bytes = android.util.Base64.decode(dataUrl.substringAfter(','), android.util.Base64.DEFAULT)
                    val target = java.io.File(appContext.filesDir, com.example.widget.ScreenPulseWidgetProvider.PHONE_IMAGE_FILE)
                    val tmp = java.io.File(appContext.filesDir, target.name + ".tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(target)
                    com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(appContext)
                } catch (_: Throwable) {
                }
            }.start()
        }
    }

    fun setData(identity: DeviceIdentity, screenOnMs: Long, screenOffMs: Long, skipIntro: Boolean) {
        val json = JSONObject()
            .put("brand", identity.brand)
            .put("model", identity.model)
            .put("family", identity.family.name)
            .put("screenOnMs", screenOnMs)
            .put("screenOffMs", screenOffMs)
            .put("skipIntro", skipIntro)
            .toString()
        pendingData = json
        if (ready) evaluateJavascript("Showcase.setData($json)", null)
    }

    fun setMotion(scroll: Float, tiltX: Float, tiltY: Float) {
        val js = "Showcase.setScroll(%.3f);Showcase.setTilt(%.2f,%.2f)".format(java.util.Locale.US, scroll, tiltX, tiltY)
        if (js == lastMotion) return
        lastMotion = js
        if (ready) evaluateJavascript(js, null)
    }

    fun setPaused(paused: Boolean) {
        if (paused) onPause() else onResume()
        if (ready) evaluateJavascript("Showcase.pause($paused)", null)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean = false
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
