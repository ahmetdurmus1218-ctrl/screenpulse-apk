package com.example.ui.components

import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The scene change of Kan Haritası (apps/web/src/explore/SceneDirector.tsx), brought over
 * as faithfully as possible: after a short approach (the 3D phone dives into its screen,
 * like the camera diving into an organ) a dark, grainy cover spreads from the tapped point
 * behind a glowing ring of cell-like grains, the page changes behind it, and the ring opens
 * again from the same point onto the new page, whose panels then flicker in ([HoloIn]).
 *
 * Same maths as the WebGL shader (value-noise fbm edge, gaussian band, cells, grain, the
 * near-black base in either theme, linear → sRGB), evaluated on the CPU into a low-res
 * bitmap that is drawn scaled up. That looks the same on every phone; a RuntimeShader would
 * need Android 13 and could fail to compile on some GPUs.
 */
@Stable
class RingTransitionState {
    var active by mutableStateOf(false)
        private set
    internal val progress = Animatable(0f) // 0..1 covering, 1..2 opening (eased per half)
    internal var origin by mutableStateOf(Offset.Zero) // root (window) pixels
    internal var simple = false
    /** When the new page was revealed (uptime ms), for [HoloIn]; 0 = no entrance to play. */
    var revealedAt by mutableLongStateOf(0L)
        private set

    /** Approach → cover → [onSwap] (page changes while hidden) → hold → reveal. */
    suspend fun run(origin: Offset, approachMs: Long, reducedMotion: Boolean, onSwap: () -> Unit) {
        if (active) return
        this.origin = origin
        simple = reducedMotion
        progress.snapTo(0f)
        active = true
        try {
            delay(if (reducedMotion) minOf(150L, approachMs) else approachMs)
            progress.animateTo(1f, tween(if (reducedMotion) 220 else COVER_MS, easing = LinearEasing))
            onSwap()
            revealedAt = android.os.SystemClock.uptimeMillis()
            // A few frames for the new page to compose and draw under the cover.
            repeat(3) { withFrameNanos { } }
            delay(120)
            progress.animateTo(2f, tween(if (reducedMotion) 300 else REVEAL_MS, easing = LinearEasing))
        } finally {
            active = false
            progress.snapTo(0f)
        }
    }

    companion object {
        const val COVER_MS = 850 // as in SceneDirector
        const val REVEAL_MS = 1000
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

/**
 * Draws the transition over the area it is placed on (the pages, not the bottom bar) and
 * blocks touches while it runs. [color] is the ring's glow (sRGB).
 */
@Composable
fun RingTransitionOverlay(state: RingTransitionState, color: Color) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var topLeft by remember { mutableStateOf(Offset.Zero) }
    val field by androidx.compose.runtime.produceState<RingField?>(null, size) {
        if (size.width > 0 && size.height > 0) {
            delay(1500) // not while the app is starting up; until then a tap gets the short fade
            value = withContext(Dispatchers.Default) { RingField.build(size) }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                size = it.size
                topLeft = it.positionInRoot()
            }
    ) {
        if (!state.active) return@Box
        var time by remember { mutableStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { time = (it - start) / 1e9f }
        }
        val f = field
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
        ) {
            val p = state.progress.value
            if (state.simple || f == null) {
                // Short fade (animations off, or the noise field not ready yet).
                val a = if (p <= 1f) p else 2f - p
                drawRect(Color(0xFF1B1F2B), alpha = a.coerceIn(0f, 1f))
                return@Canvas
            }
            val o = state.origin - topLeft
            f.render(easeInOut(p), time, o.x / this.size.width, o.y / this.size.height, color)
            drawImage(
                f.image,
                srcSize = IntSize(f.w, f.h),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
                filterQuality = FilterQuality.Low
            )
        }
    }
}

/** 0..1 and 1..2 eased separately (cubic in-out), like SceneDirector's easeInOut. */
private fun easeInOut(p: Float): Float {
    val half = if (p <= 1f) p else p - 1f
    val e = if (half < 0.5f) 4f * half * half * half else 1f - (-2f * half + 2f).pow(3) / 2f
    return if (p <= 1f) e else 1f + e
}

/**
 * Precomputed noise for one page size, at 1/[SCALE] resolution: the fbm that roughens the
 * ring's edge, a few frames of the cell grains (cycled), and film grain.
 */
internal class RingField private constructor(val w: Int, val h: Int, private val aspect: Float) {
    private val n = FloatArray(w * h)
    private val cells = Array(CELL_FRAMES) { FloatArray(w * h) }
    private val grain = Array(GRAIN_FRAMES) { FloatArray(w * h) }
    private val pixels = IntArray(w * h)
    private val bitmap: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val image = bitmap.asImageBitmap()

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
                val v = vnoise(x * 42f, y * 42f, c * 0.35f)
                cells[c][k] = smoothstep(0.58f, 0.72f, v)
            }
            for (g in 0 until GRAIN_FRAMES) {
                val s = kotlin.math.sin((i * 12.9898f + j * 78.233f + g * 17.13f).toDouble()) * 43758.5453
                grain[g][k] = (s - floor(s)).toFloat() - 0.5f
            }
        }
    }

    /** [p] eased progress 0..2; origin as fractions of the page; [color] sRGB. */
    fun render(p: Float, time: Float, originX: Float, originY: Float, color: Color) {
        val ox = (originX * 2f - 1f) * aspect
        val oy = originY * 2f - 1f
        val farX = (kotlin.math.abs(originX * 2f - 1f) + 1f) * aspect
        val farY = kotlin.math.abs(originY * 2f - 1f) + 1f
        val maxD = sqrt(farX * farX + farY * farY) + 0.7f
        val covering = p <= 1f
        val front = (if (covering) p else p - 1f) * maxD
        val cr = toLinear(color.red); val cg = toLinear(color.green); val cb = toLinear(color.blue)
        // The ring burns towards white (Kan Haritası's ring reads as white-hot grains with a
        // tint of the accent); the cover stays a near-neutral dark grain.
        val wr = cr + (1f - cr) * 0.45f; val wg = cg + (1f - cg) * 0.45f; val wb = cb + (1f - cb) * 0.45f
        val cellFrame = cells[((time * 6f).toInt()) % CELL_FRAMES]
        val grainFrame = grain[((time * 24f).toInt()) % GRAIN_FRAMES]
        for (j in 0 until h) {
            val dy = py(j) - oy
            for (i in 0 until w) {
                val k = j * w + i
                val dx = px(i) - ox
                val d = sqrt(dx * dx + dy * dy)
                val nn = n[k]
                val edge = d + (nn - 0.5f) * 0.6f
                val covered = if (covering) 1f - smoothstep(front - 0.06f, front, edge) else smoothstep(front - 0.06f, front, edge)
                val bx = (edge - front) / 0.085f
                val band = if (bx > -4f && bx < 4f) exp(-bx * bx) else 0f
                val alpha = max(covered, band * 0.95f).coerceIn(0f, 1f)
                if (alpha <= 0.003f) { pixels[k] = 0; continue }
                val glow = band * (0.55f + 1.1f * cellFrame[k])
                val tint = 0.05f * nn * covered
                val g = grainFrame[k] * 0.035f
                val r = BASE_R + cr * tint + wr * glow + g
                val gg = BASE_G + cg * tint + wg * glow + g
                val b = BASE_B + cb * tint + wb * glow + g
                // sRGB, like the WebGL output with colorspace_fragment (setPixels premultiplies).
                val a8 = (alpha * 255f + 0.5f).toInt()
                pixels[k] = (a8 shl 24) or (toSrgb8(r) shl 16) or (toSrgb8(gg) shl 8) or toSrgb8(b)
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        bitmap.prepareToDraw()
    }

    companion object {
        private const val SCALE = 5
        private const val CELL_FRAMES = 6
        private const val GRAIN_FRAMES = 4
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
 * A panel of the page the ring opens onto: it flickers in like Kan Haritası's holographic
 * panels (kh-holo-in: rises a little, brightens, dips, settles), one after another by
 * [order]. Only right after a ring transition; otherwise it simply shows.
 */
@Composable
fun HoloIn(order: Int, content: @Composable () -> Unit) {
    val revealedAt = LocalRingReveal.current
    val fresh = revealedAt > 0 && android.os.SystemClock.uptimeMillis() - revealedAt < 1500
    val k = remember { Animatable(if (fresh) 0f else 1f) }
    if (fresh) LaunchedEffect(Unit) {
        delay(180L + order * 90L) // the ring reaches it, then the next one
        k.animateTo(1f, tween(420, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)))
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val t = k.value
            // kh-holo-in keyframes: 0 → .35, 35% → .85, 50% → .4, 65% → 1.
            alpha = when {
                t < 0.35f -> 0f + (0.85f - 0f) * (t / 0.35f)
                t < 0.5f -> 0.85f + (0.4f - 0.85f) * ((t - 0.35f) / 0.15f)
                t < 0.65f -> 0.4f + (1f - 0.4f) * ((t - 0.5f) / 0.15f)
                else -> 1f
            }
            translationY = (1f - t) * 6.dp.toPx()
            val s = 0.96f + 0.04f * t
            scaleX = s
            scaleY = s
        }
    ) { content() }
}

@Composable
fun ProvideRingReveal(state: RingTransitionState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRingReveal provides state.revealedAt, content = content)
}
