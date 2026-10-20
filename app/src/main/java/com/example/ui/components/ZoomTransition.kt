package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * "Into the phone" transition between the home screen and Analytics. Tapping the showcase
 * phone flies the 3D phone forward until its screen fills the card; that screen then grows
 * into the Analytics page (rounded card → full page, content scaling up with it) while the
 * home screen behind zooms in and dims, as if the camera went through the glass. Back
 * plays it in reverse: the page shrinks into the phone's screen and the phone flies back.
 *
 * Runs on the navigation's own transition ([AnimatedVisibilityScope.transition]), so the
 * swap of screens and the motion are one animation.
 */
@Stable
class ZoomTransitionState {
    /** The showcase card in root (window) pixels, where the page grows from / shrinks into. */
    var cardRect by mutableStateOf<Rect?>(null)
    /** The navigation now running is a zoom (otherwise screens just fade). */
    var active by mutableStateOf(false)
    /** Analytics was opened from the phone, so Back zooms out into it again. */
    var enteredByZoom by mutableStateOf(false)
    /** The home screen is coming back through a zoom-out: the phone starts in its dived pose. */
    var returning by mutableStateOf(false)

    companion object {
        /** How long the phone flies forward before the page starts growing. */
        const val DIVE_LEAD_MS = 300L
        const val ZOOM_MS = 560
    }
}

/** Fast start, long soft settle: the motion lands instead of stopping. */
private val ZoomEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun rememberZoomTransitionState(): ZoomTransitionState = remember { ZoomTransitionState() }

/** True when the system's animator scale is 0 (Developer options / accessibility). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** 0 = still the phone's screen inside the card, 1 = the full page. */
@Composable
private fun AnimatedVisibilityScope.zoomProgress(zoom: ZoomTransitionState, visibleValue: Float, hiddenValue: Float): Float {
    val p by transition.animateFloat(
        transitionSpec = { if (zoom.active) tween(ZoomTransitionState.ZOOM_MS, easing = ZoomEasing) else snap() },
        label = "zoom"
    ) { if (it == EnterExitState.Visible) visibleValue else hiddenValue }
    return p
}

/**
 * The page that grows out of the phone's screen (Analytics). [light] picks the phone
 * screen's colours, which the page starts in and then fades out of.
 */
@Composable
fun AnimatedVisibilityScope.ZoomTarget(zoom: ZoomTransitionState, light: Boolean, content: @Composable () -> Unit) {
    val p = zoomProgress(zoom, visibleValue = 1f, hiddenValue = 0f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Same gradient as the 3D phone's screen (drawScreen in showcase/src/scene.js).
    val screen = remember(light) {
        if (light) Brush.linearGradient(listOf(Color(0xFFF4F7FF), Color(0xFFE1E8F7)))
        else Brush.linearGradient(listOf(Color(0xFF16224A), Color(0xFF0A1024)))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .graphicsLayer {
                val card = zoom.cardRect
                if (!zoom.active || card == null || p >= 1f) return@graphicsLayer
                val start = card.translate(-origin)
                val w = lerp(start.width, size.width, p)
                val h = lerp(start.height, size.height, p)
                // Uniform scale (the page never stretches); the clip below trims its height.
                val s = w / size.width
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = s
                scaleY = s
                translationX = lerp(start.left, 0f, p)
                translationY = lerp(start.top, 0f, p)
                shape = ZoomClipShape(heightPx = h / s, radiusPx = lerp(28.dp.toPx(), 0f, p) / s)
                clip = true
                shadowElevation = 30.dp.toPx() * (1f - p)
            }
            .drawWithContent {
                drawContent()
                // Starts as the phone's own screen, then the page shows through.
                if (zoom.active && p < 0.5f) drawRect(screen, alpha = (1f - p / 0.5f).coerceIn(0f, 1f))
            }
    ) { content() }
}

/** The screen the page grows out of (home): zooms in towards the card and dims behind it. */
@Composable
fun AnimatedVisibilityScope.ZoomSource(zoom: ZoomTransitionState, content: @Composable () -> Unit) {
    val q = zoomProgress(zoom, visibleValue = 0f, hiddenValue = 1f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .graphicsLayer {
                val card = zoom.cardRect
                if (!zoom.active || card == null || q <= 0f) return@graphicsLayer
                val c = card.center - origin
                transformOrigin = TransformOrigin(
                    (c.x / size.width).coerceIn(0f, 1f),
                    (c.y / size.height).coerceIn(0f, 1f)
                )
                val s = 1f + 0.14f * q
                scaleX = s
                scaleY = s
            }
            .drawWithContent {
                drawContent()
                if (zoom.active && q > 0f) drawRect(Color.Black, alpha = 0.5f * q)
            }
    ) { content() }
}

private data class ZoomClipShape(val heightPx: Float, val radiusPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, heightPx.coerceAtMost(size.height), CornerRadius(radiusPx)))
}
