package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Big screen-to-screen transition, the same effect as Kan Haritası's SceneDirector: a ring
 * with a noisy, glowing edge spreads from the tapped point and covers the app, the screen
 * changes behind it, then the ring opens again from the same point to show the new screen.
 * Before the ring starts there is a short approach (the 3D phone flies into its screen), so
 * the change starts with motion instead of a cut. With animations turned off in the system
 * settings it is a short fade.
 */
@Stable
class SceneTransitionState {
    internal val progress = Animatable(0f) // 0..1 covering, 1..2 opening
    internal var origin by mutableStateOf(Offset.Zero) // root (window) pixels
    internal var simple by mutableStateOf(false)
    var active by mutableStateOf(false)
        private set

    /** Runs the whole transition; [onSwap] changes the screen while it is fully covered. */
    suspend fun run(origin: Offset, reducedMotion: Boolean, onSwap: () -> Unit) {
        if (active) return
        this.origin = origin
        simple = reducedMotion
        active = true
        try {
            progress.snapTo(0f)
            delay(if (reducedMotion) 0L else APPROACH_MS)
            progress.animateTo(1f, tween(if (reducedMotion) 200 else COVER_MS, easing = InOutCubic))
            onSwap()
            // Let the new screen compose and draw a few frames behind the cover.
            repeat(3) { withFrameNanos { } }
            delay(60)
            progress.animateTo(2f, tween(if (reducedMotion) 260 else REVEAL_MS, easing = InOutCubic))
        } finally {
            active = false
            progress.snapTo(0f)
        }
    }

    companion object {
        const val APPROACH_MS = 280L
        const val COVER_MS = 650
        const val REVEAL_MS = 760
    }
}

private val InOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

@Composable
fun rememberSceneTransitionState(): SceneTransitionState = remember { SceneTransitionState() }

/** True when the system's animator scale is 0 (Developer options / accessibility). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Full-screen layer drawn above the whole app; draws (and blocks touches) only while a
 *  transition runs. [color] is the ring's glow, [base] the cover itself. */
@Composable
fun SceneTransitionOverlay(state: SceneTransitionState, color: Color, base: Color, light: Boolean) {
    if (!state.active) return
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { RingShader() }.getOrNull() else null } // Canvas version if the shader won't compile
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
        when {
            state.simple -> {
                val a = if (p <= 1f) p else 2f - p
                drawRect(base.copy(alpha = a.coerceIn(0f, 1f)))
            }
            shader != null && Build.VERSION.SDK_INT >= 33 ->
                shader.draw(this, p, time, state.origin, color, base, light)
            else -> drawRingFallback(p, time, state.origin, color, base)
        }
    }
}

// ── AGSL version (Android 13+): the Kan Haritası shader, nearly line for line ──────────

@RequiresApi(33)
private class RingShader {
    private val shader = RuntimeShader(RING_AGSL)
    private val brush = ShaderBrush(shader)

    fun draw(scope: DrawScope, progress: Float, time: Float, origin: Offset, color: Color, base: Color, light: Boolean) {
        val w = scope.size.width
        val h = scope.size.height
        shader.setFloatUniform("uSize", w, h)
        shader.setFloatUniform("uOrigin", origin.x / w * 2f - 1f, origin.y / h * 2f - 1f)
        shader.setFloatUniform("uProgress", progress)
        shader.setFloatUniform("uTime", time)
        shader.setColorUniform("uColor", color.toArgb())
        shader.setColorUniform("uBase", base.toArgb())
        shader.setFloatUniform("uLight", if (light) 1f else 0f)
        scope.drawRect(brush)
    }
}

private const val RING_AGSL = """
uniform float2 uSize;
uniform float2 uOrigin;
uniform float uProgress;
uniform float uTime;
uniform float uLight;
layout(color) uniform half4 uColor;
layout(color) uniform half4 uBase;

float hash(float3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float vnoise(float3 x) {
    float3 i = floor(x);
    float3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash(i), hash(i + float3(1.0, 0.0, 0.0)), f.x), mix(hash(i + float3(0.0, 1.0, 0.0)), hash(i + float3(1.0, 1.0, 0.0)), f.x), f.y),
        mix(mix(hash(i + float3(0.0, 0.0, 1.0)), hash(i + float3(1.0, 0.0, 1.0)), f.x), mix(hash(i + float3(0.0, 1.0, 1.0)), hash(i + float3(1.0, 1.0, 1.0)), f.x), f.y),
        f.z);
}
float fbm(float3 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) { s += a * vnoise(p); p *= 2.03; a *= 0.5; }
    return s;
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / uSize;
    float aspect = uSize.x / uSize.y;
    float2 p = (uv * 2.0 - 1.0 - uOrigin) * float2(aspect, 1.0);
    float d = length(p);
    float2 far = (abs(uOrigin) + 1.0) * float2(aspect, 1.0);
    float maxD = length(far) + 0.7;
    float n = fbm(float3(p * 2.6, uTime * 0.4));
    float edge = d + (n - 0.5) * 0.6;

    float front;
    float covered;
    if (uProgress <= 1.0) {
        front = uProgress * maxD;
        covered = 1.0 - smoothstep(front - 0.06, front, edge);
    } else {
        front = (uProgress - 1.0) * maxD;
        covered = smoothstep(front - 0.06, front, edge);
    }
    float bx = (edge - front) / 0.085;
    float band = exp(-bx * bx);
    // Cell-like grains on the ring
    float cells = smoothstep(0.58, 0.72, vnoise(float3(p * 42.0, uTime * 1.6)));
    float grain = fract(sin(dot(fragCoord + uTime, float2(12.9898, 78.233))) * 43758.5453) - 0.5;

    float3 base = float3(uBase.rgb);
    float3 c = float3(uColor.rgb);
    float3 col;
    if (uLight > 0.5) {
        // Light theme: tint and blend instead of adding light onto a pale cover.
        col = mix(base, c, 0.10 * n * covered);
        col = mix(col, c, clamp(band * (0.55 + 0.9 * cells), 0.0, 1.0));
        col += grain * 0.02;
    } else {
        col = base + c * 0.12 * n * covered;
        col += c * band * (0.55 + 1.1 * cells);
        col += grain * 0.035;
    }
    float alpha = clamp(max(covered, band * 0.95), 0.0, 1.0);
    return half4(clamp(col, 0.0, 1.0) * alpha, alpha);
}
"""

// ── Canvas version (Android 7–12): same shape, drawn as a noisy polygon ─────────────────

private fun hash1(i: Int): Float {
    var x = i * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

/** Smooth noise around the circle (wraps every [period] samples) moving with time. */
private fun ringNoise(a: Float, t: Float, period: Int): Float {
    var s = 0f
    var amp = 0.5f
    var freq = 1
    repeat(3) { o ->
        val x = a * period * freq + t * (0.6f + o)
        val i = floor(x).toInt()
        val f = x - i
        val u = f * f * (3f - 2f * f)
        val n = period * freq
        val v0 = hash1(Math.floorMod(i, n) + o * 977)
        val v1 = hash1(Math.floorMod(i + 1, n) + o * 977)
        s += amp * (v0 + (v1 - v0) * u)
        amp *= 0.5f
        freq *= 2
    }
    return s / 0.875f
}

private fun DrawScope.drawRingFallback(progress: Float, time: Float, origin: Offset, color: Color, base: Color) {
    val w = size.width
    val h = size.height
    val unit = h / 2f // the shader works in units of half the screen height
    val farX = max(origin.x, w - origin.x)
    val farY = max(origin.y, h - origin.y)
    val maxD = hypot(farX, farY) + 0.7f * unit
    val opening = progress > 1f
    val front = (if (opening) progress - 1f else progress) * maxD
    val path = Path()
    val steps = 120
    for (k in 0..steps) {
        val a = k / steps.toFloat()
        val r = max(0f, front - (ringNoise(a, time * 0.4f, 9) - 0.5f) * 0.6f * unit)
        val x = origin.x + cos(a * 2f * PI.toFloat()) * r
        val y = origin.y + sin(a * 2f * PI.toFloat()) * r
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (opening) {
        val hole = Path().apply {
            addRect(Rect(Offset.Zero, Size(w, h)))
            addPath(path)
            fillType = PathFillType.EvenOdd
        }
        drawPath(hole, base)
    } else {
        drawPath(path, base)
    }
    val glow = 0.085f * unit
    for ((width, alpha) in listOf(2.6f to 0.18f, 1.4f to 0.35f, 0.5f to 0.8f)) {
        drawPath(path, color.copy(alpha = alpha), style = Stroke(width = glow * width))
    }
}
