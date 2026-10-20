package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Scene change between the showcase phone and Analytics, in the visual language of Kan
 * Haritası's SceneDirector (Codrops "radial noise"): the 3D phone first dives into its
 * screen, then ONE ring with a noisy edge, a smoky dark band and glowing cell-like grains
 * spreads from the tapped point; ahead of it is the old page, behind it already the new one.
 *
 * The old page is a full-resolution copy of the screen (PixelCopy, so the 3D WebView is in
 * it too) and the new page is live, so both stay sharp; only the soft band is computed on
 * the CPU at 1/[RingField.SCALE] resolution (same maths as the WebGL shader) and scaled up.
 * Without PixelCopy (Android 7) the pages simply cross-fade.
 */
@Stable
class RingTransitionState {
    var active by mutableStateOf(false)
        private set
    /** From the tap until the ring has finished (including the approach). */
    var busy by mutableStateOf(false)
        private set
    internal val progress = Animatable(0f) // 0 = all old page, 1 = all new page
    internal var origin by mutableStateOf(Offset.Zero) // root (window) pixels
    internal var snapshot: ImageBitmap? = null
    /** Copies what the overlay's area shows right now; set by [RingTransitionOverlay]. */
    internal var capture: (suspend () -> Bitmap?)? = null
    /** When the new page appeared (uptime ms), for [HoloIn]; 0 = no entrance to play. */
    var revealedAt by mutableLongStateOf(0L)
        private set

    /** Approach (the phone dives) → copy the old page → [onSwap] → the ring reveals. */
    suspend fun run(origin: Offset, approachMs: Long, reducedMotion: Boolean, onSwap: () -> Unit) {
        // A second tap during the approach must not start a second transition.
        if (busy) return
        busy = true
        try {
            play(origin, approachMs, reducedMotion, onSwap)
        } finally {
            busy = false
        }
    }

    private suspend fun play(origin: Offset, approachMs: Long, reducedMotion: Boolean, onSwap: () -> Unit) {
        this.origin = origin
        if (approachMs > 0) delay(if (reducedMotion) minOf(120L, approachMs) else approachMs)
        val shot = if (reducedMotion) null else capture?.invoke()
        if (shot == null) { // plain navigation with the normal fade
            onSwap()
            return
        }
        snapshot = shot.asImageBitmap()
        progress.snapTo(0f)
        active = true
        try {
            withFrameNanos { } // the copy is on screen, identical to the page under it
            onSwap()
            revealedAt = android.os.SystemClock.uptimeMillis()
            withFrameNanos { }
            progress.animateTo(1f, tween(RING_MS, easing = RingEasing))
        } finally {
            active = false
            snapshot = null
            progress.snapTo(0f)
        }
    }

    companion object {
        const val RING_MS = 1000
        private val RingEasing = CubicBezierEasing(0.45f, 0f, 0.2f, 1f)
    }
}

@Composable
fun rememberRingTransitionState(): RingTransitionState = remember { RingTransitionState() }

/** True when the system's animator scale is 0 (Developer options / accessibility). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Draws the transition over the area it is placed on (the pages, not the bottom bar) and
 * blocks touches while it runs. [color] is the ring's glow (sRGB).
 */
@Composable
fun RingTransitionOverlay(state: RingTransitionState, color: Color) {
    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    var topLeft by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val field by produceState<RingField?>(null, areaSize) {
        if (areaSize.width > 0 && areaSize.height > 0) {
            delay(1500) // not while the app is starting up; until then a tap gets the plain fade
            value = withContext(Dispatchers.Default) { RingField.build(areaSize) }
        }
    }
    val activity = LocalView.current.context.findActivity()
    DisposableEffect(state, activity, field) {
        val f = field
        state.capture = if (activity == null || f == null || Build.VERSION.SDK_INT < 26) null else suspend {
            val b = bounds
            if (b.width < 1f || b.height < 1f) null else copyWindow(activity, b)
        }
        onDispose { state.capture = null }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                areaSize = it.size
                topLeft = it.positionInRoot()
                bounds = it.boundsInWindow()
            }
    ) {
        val old = state.snapshot
        val f = field
        if (!state.active || old == null || f == null) return@Box
        var time by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { time = (it - start) / 1e9f }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
        ) {
            val o = state.origin - topLeft
            f.render(state.progress.value, time, o.x / size.width, o.y / size.height, color)
            val full = IntSize(size.width.toInt(), size.height.toInt())
            // The old page, with the ring's hole cut out of it…
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
                drawImage(old, dstSize = full, filterQuality = FilterQuality.Low)
                drawImage(f.mask, srcSize = IntSize(f.w, f.h), dstSize = full, blendMode = BlendMode.DstIn, filterQuality = FilterQuality.Low)
                canvas.restore()
            }
            // …and the smoky band with its glowing grains along the edge.
            drawImage(f.band, srcSize = IntSize(f.w, f.h), dstOffset = IntOffset.Zero, dstSize = full, filterQuality = FilterQuality.Low)
        }
    }
}

private suspend fun copyWindow(activity: Activity, bounds: Rect): Bitmap? {
    if (Build.VERSION.SDK_INT < 26) return null
    val rect = android.graphics.Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
    val bitmap = try {
        Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888)
    } catch (_: Throwable) {
        return null
    }
    return suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(activity.window, rect, bitmap, { result ->
                if (cont.isActive) cont.resume(if (result == PixelCopy.SUCCESS) bitmap else null)
            }, Handler(Looper.getMainLooper()))
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(null)
        }
    }
}

/**
 * Precomputed noise for one page size, at 1/[SCALE] resolution: the fbm that roughens the
 * ring's edge, a few frames of the cell grains (cycled), and film grain. [render] fills
 * [mask] (where the old page still shows) and [band] (the ring itself).
 */
internal class RingField private constructor(val w: Int, val h: Int, private val aspect: Float) {
    private val n = FloatArray(w * h)
    private val cells = Array(CELL_FRAMES) { ByteArray(w * h) }
    private val grain = Array(GRAIN_FRAMES) { ByteArray(w * h) }
    private val maskPx = IntArray(w * h)
    private val bandPx = IntArray(w * h)
    private val maskBitmap: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val bandBitmap: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val mask = maskBitmap.asImageBitmap()
    val band = bandBitmap.asImageBitmap()

    // p in the shader's units: x from -aspect to aspect, y from -1 to 1 (y down here).
    private fun px(i: Int) = ((i + 0.5f) / w * 2f - 1f) * aspect
    private fun py(j: Int) = (j + 0.5f) / h * 2f - 1f

    private fun fill() {
        for (j in 0 until h) for (i in 0 until w) {
            val k = j * w + i
            val x = px(i)
            val y = py(j)
            n[k] = fbm(x * 2.6f, y * 2.6f, 0f)
            for (c in 0 until CELL_FRAMES) {
                cells[c][k] = (smoothstep(0.6f, 0.78f, vnoise(x * 30f, y * 30f, c * 0.4f)) * 255f).toInt().toByte()
            }
            for (g in 0 until GRAIN_FRAMES) {
                val s = kotlin.math.sin((i * 12.9898f + j * 78.233f + g * 17.13f).toDouble()) * 43758.5453
                grain[g][k] = (((s - floor(s)).toFloat()) * 255f).toInt().toByte()
            }
        }
    }

    /** [p] eased progress 0..1; origin as fractions of the page; [color] sRGB. */
    fun render(p: Float, time: Float, originX: Float, originY: Float, color: Color) {
        val ox = (originX * 2f - 1f) * aspect
        val oy = originY * 2f - 1f
        val farX = (abs(originX * 2f - 1f) + 1f) * aspect
        val farY = abs(originY * 2f - 1f) + 1f
        val maxD = sqrt(farX * farX + farY * farY) + 0.7f
        val front = p * maxD
        // The accent, lifted a little towards white; kept soft so the ring reads as glowing
        // smoke rather than a band of white blocks.
        val cr = toLinear(color.red); val cg = toLinear(color.green); val cb = toLinear(color.blue)
        val wr = cr + (1f - cr) * 0.2f; val wg = cg + (1f - cg) * 0.2f; val wb = cb + (1f - cb) * 0.2f
        val cellFrame = cells[((time * 6f).toInt()) % CELL_FRAMES]
        val grainFrame = grain[((time * 24f).toInt()) % GRAIN_FRAMES]
        for (j in 0 until h) {
            val dy = py(j) - oy
            for (i in 0 until w) {
                val k = j * w + i
                val dx = px(i) - ox
                val edge = sqrt(dx * dx + dy * dy) + (n[k] - 0.5f) * 0.6f
                val rel = edge - front
                // Old page: everything the ring has not reached yet.
                val old = if (rel >= 0f) 1f else if (rel <= -0.06f) 0f else smoothstep(-0.06f, 0f, rel)
                maskPx[k] = (old * 255f + 0.5f).toInt() shl 24
                val bx = rel / 0.085f
                if (bx <= -4f || bx >= 4f) { bandPx[k] = 0; continue }
                val bandV = exp(-bx * bx)
                val glow = bandV * (0.4f + 0.6f * ((cellFrame[k].toInt() and 0xFF) / 255f))
                val g = (((grainFrame[k].toInt() and 0xFF) / 255f) - 0.5f) * 0.035f
                val a = (bandV * 0.85f + glow * 0.1f).coerceIn(0f, 1f)
                if (a <= 0.004f) { bandPx[k] = 0; continue }
                val r = BASE_R + wr * glow + g
                val gg = BASE_G + wg * glow + g
                val b = BASE_B + wb * glow + g
                // sRGB, like the WebGL output with colorspace_fragment (setPixels premultiplies).
                bandPx[k] = ((a * 255f + 0.5f).toInt() shl 24) or (toSrgb8(r) shl 16) or (toSrgb8(gg) shl 8) or toSrgb8(b)
            }
        }
        maskBitmap.setPixels(maskPx, 0, w, 0, 0, w, h)
        bandBitmap.setPixels(bandPx, 0, w, 0, 0, w, h)
        maskBitmap.prepareToDraw()
        bandBitmap.prepareToDraw()
    }

    companion object {
        const val SCALE = 3
        private const val CELL_FRAMES = 4
        private const val GRAIN_FRAMES = 2
        // vec3(0.012, 0.016, 0.028), linear: the shader's base colour.
        private const val BASE_R = 0.012f
        private const val BASE_G = 0.016f
        private const val BASE_B = 0.028f
        private val SRGB = IntArray(1025) { i -> (srgbOf(i / 1024f) * 255f + 0.5f).toInt().coerceIn(0, 255) }

        fun build(size: IntSize): RingField {
            val w = max(8, size.width / SCALE)
            val h = max(8, size.height / SCALE)
            return RingField(w, h, size.width.toFloat() / size.height).also { it.fill() }
        }

        private fun srgbOf(c: Float): Float = if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f
        private fun toLinear(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        private fun toSrgb8(c: Float): Int = SRGB[(c.coerceIn(0f, 1f) * 1024f).toInt()]

        private fun fract(x: Float) = x - floor(x)
        private fun hash(x: Float, y: Float, z: Float): Float {
            val px = fract(x * 0.3183099f + 0.1f) * 17f
            val py = fract(y * 0.3183099f + 0.1f) * 17f
            val pz = fract(z * 0.3183099f + 0.1f) * 17f
            return fract(px * py * pz * (px + py + pz))
        }
        private fun vnoise(x: Float, y: Float, z: Float): Float {
            val ix = floor(x); val iy = floor(y); val iz = floor(z)
            var fx = x - ix; var fy = y - iy; var fz = z - iz
            fx = fx * fx * (3f - 2f * fx); fy = fy * fy * (3f - 2f * fy); fz = fz * fz * (3f - 2f * fz)
            fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
            return l(
                l(l(hash(ix, iy, iz), hash(ix + 1, iy, iz), fx), l(hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz), fx), fy),
                l(l(hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), fx), l(hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1), fx), fy),
                fz
            )
        }
        private fun fbm(x0: Float, y0: Float, z0: Float): Float {
            var x = x0; var y = y0; var z = z0
            var s = 0f; var a = 0.5f
            repeat(4) { s += a * vnoise(x, y, z); x *= 2.03f; y *= 2.03f; z *= 2.03f; a *= 0.5f }
            return s
        }
        private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
            val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}

/** The new page's arrival time, from [RingTransitionState.revealedAt]; 0 = none. */
val LocalRingReveal = staticCompositionLocalOf { 0L }

/**
 * A panel of the page the ring opens onto: it settles in with a short rise as the ring
 * passes, one after another by [order]. Only right after a ring transition; otherwise it
 * simply shows. (No flicker: with the ring already moving, a second blink read as the
 * transition playing twice.)
 */
@Composable
fun HoloIn(order: Int, content: @Composable () -> Unit) {
    val revealedAt = LocalRingReveal.current
    val fresh = revealedAt > 0 && android.os.SystemClock.uptimeMillis() - revealedAt < 1200
    val k = remember { Animatable(if (fresh) 0f else 1f) }
    if (fresh) LaunchedEffect(Unit) {
        delay(120L + order * 70L)
        k.animateTo(1f, tween(520, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)))
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val t = k.value
            alpha = 0.55f + 0.45f * t
            translationY = (1f - t) * 14.dp.toPx()
        }
    ) { content() }
}

@Composable
fun ProvideRingReveal(state: RingTransitionState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRingReveal provides state.revealedAt, content = content)
}
