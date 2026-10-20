package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.i18n.Fmt
import com.example.ui.viewmodel.MainUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * The phone's product-detail view, the way Ciao Energy / Blazing Energy open a product:
 * tapping the showcase phone does not cut to another page. The same 3D phone leaves its
 * card, grows into a big detail pose while the stage spreads over the whole screen and the
 * home screen sinks back; then the headline, its description and four controls (screen,
 * battery, cycles, apps) come in. Choosing a control turns the same phone and changes what
 * its screen shows. Closing flies it back into the card, exactly where it was.
 *
 * The 3D scene does the motion (Showcase.openDetail/selectItem/closeDetail in
 * showcase/src/scene.js); here the WebView is moved from the card to a full-screen layer
 * for the duration, with a copy of the card on top for the frame or two the move takes.
 */
@Stable
class ShowcaseDetailState {
    enum class Phase { Closed, Opening, Open, Closing }

    var phase by mutableStateOf(Phase.Closed)
        internal set
    /** The WebView is in the full-screen layer (not in the card). */
    var hosted by mutableStateOf(false)
        internal set
    internal var cardRect by mutableStateOf(Rect.Zero) // window pixels
    internal var cover by mutableStateOf<ImageBitmap?>(null)
    internal var item by mutableIntStateOf(0)
    /** 0 = card, 1 = detail; drives the home screen sinking back and the texts. */
    val progress = Animatable(0f)
}

val LocalShowcaseDetail = staticCompositionLocalOf<ShowcaseDetailState?> { null }

@Composable
fun rememberShowcaseDetailState(): ShowcaseDetailState = remember { ShowcaseDetailState() }

private val Enter = CubicBezierEasing(0.65f, 0f, 0.35f, 1f) // same curve as the scene's easeTurn

private class DetailItem(val title: String, val value: String, val text: String, val color: Color, val screen: JSONObject)

/** Colours of the four "worlds", also used for the phone's screen and the rim light. */
private val ITEM_COLORS = listOf(Color(0xFF5B8CFF), Color(0xFF37D98B), Color(0xFFFFB547), Color(0xFFA57CFF))
private fun hex(c: Color) = String.format(java.util.Locale.US, "#%06X", 0xFFFFFF and android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()))

@Composable
private fun detailItems(state: MainUiState.Success): List<DetailItem> {
    val context = LocalContext.current
    val b = state.batteryInfo
    val on = Fmt.duration(context, state.screenOnTimeMs)
    val since = Fmt.duration(context, state.timeSinceLastChargeMs)
    val pct = Fmt.percent(context, b.percentage)
    val health = stringResource(R.string.showcase_health, b.health, b.temperature)
    val sinceLine = stringResource(R.string.w_since_x, since)
    val cycles = if (b.cycleCount >= 0) "~${b.cycleCount}" else "—"
    val top = state.appUsageList.sortedByDescending { it.screenTimeSinceChargeMs }.take(4)
    val maxApp = (top.firstOrNull()?.screenTimeSinceChargeMs ?: 1L).coerceAtLeast(1L)
    val topName = top.firstOrNull()?.appName ?: "—"
    val topTime = top.firstOrNull()?.let { Fmt.duration(context, it.screenTimeSinceChargeMs) } ?: "—"
    val hw = if (b.hardwareCycleCount >= 0) "${stringResource(R.string.metric_hw_cycles)} ${b.hardwareCycleCount}" else null
    return listOf(
        DetailItem(
            stringResource(R.string.detail_screen_title), on,
            stringResource(R.string.detail_screen_desc, Fmt.duration(context, state.screenOffTimeMs)),
            ITEM_COLORS[0], JSONObject().put("kind", "ring").put("color", hex(ITEM_COLORS[0]))
        ),
        DetailItem(
            stringResource(R.string.detail_battery_title), pct, "$health\n$sinceLine", ITEM_COLORS[1],
            JSONObject().put("kind", "big").put("color", hex(ITEM_COLORS[1])).put("value", pct)
                .put("caption", stringResource(R.string.label_battery_level)).put("frac", b.percentage / 100.0)
                .put("lines", JSONArray().put(health).put(sinceLine))
        ),
        DetailItem(
            stringResource(R.string.detail_cycles_title), cycles,
            stringResource(R.string.detail_cycles_desc, b.plugInCount), ITEM_COLORS[2],
            JSONObject().put("kind", "big").put("color", hex(ITEM_COLORS[2])).put("value", cycles)
                .put("caption", stringResource(R.string.metric_est_cycles)).put("frac", (b.cycleProgressPct.coerceIn(0, 99) / 100.0).coerceAtLeast(0.02))
                .put("lines", JSONArray().apply { hw?.let { put(it) }; put("${stringResource(R.string.wm_plugs)} ${b.plugInCount}") })
        ),
        DetailItem(
            stringResource(R.string.detail_apps_title), topTime,
            stringResource(R.string.detail_apps_desc, topName, topTime), ITEM_COLORS[3],
            JSONObject().put("kind", "list").put("color", hex(ITEM_COLORS[3])).put("title", stringResource(R.string.most_used_apps))
                .put("rows", JSONArray().apply {
                    top.forEach { a ->
                        put(JSONObject().put("name", a.appName).put("time", Fmt.duration(context, a.screenTimeSinceChargeMs))
                            .put("frac", a.screenTimeSinceChargeMs.toDouble() / maxApp))
                    }
                })
        ),
    )
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** A copy of part of the window (the 3D WebView included). */
private suspend fun copyWindow(activity: Activity, r: Rect): ImageBitmap? {
    if (Build.VERSION.SDK_INT < 26 || r.width < 2f || r.height < 2f) return null
    val rect = android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
    val bitmap = try { Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888) } catch (_: Throwable) { return null }
    // Never hold the open up on the copy: without it the swap is just less smooth.
    return kotlinx.coroutines.withTimeoutOrNull(400) { suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(activity.window, rect, bitmap, { result ->
                if (cont.isActive) cont.resume(if (result == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null)
            }, Handler(Looper.getMainLooper()))
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(null)
        }
    } }
}

/**
 * The full-screen layer of the detail view; put it above everything else. [onFullAnalytics]
 * opens the Analytics page.
 */
@Composable
fun ShowcaseDetailOverlay(
    state: ShowcaseDetailState,
    view3d: Showcase3DView?,
    uiState: MainUiState,
    openRequest: Rect?,
    onOpenHandled: () -> Unit,
    isDark: Boolean,
    onFullAnalytics: () -> Unit
) {
    val activity = LocalView.current.context.findActivity()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val success = uiState as? MainUiState.Success

    // Open: copy the card, move the WebView up here, let the scene take over. The request is
    // cleared only at the end: clearing it first restarted this effect and cancelled the
    // open at its first suspension, so a tap did nothing.
    LaunchedEffect(openRequest) {
        val rect = openRequest ?: return@LaunchedEffect
        if (view3d != null && success != null && state.phase == ShowcaseDetailState.Phase.Closed) {
            state.cardRect = rect
            state.item = 0
            state.phase = ShowcaseDetailState.Phase.Opening // blocks further taps right away
            state.cover = activity?.let { copyWindow(it, rect) }
            state.hosted = true
        }
        onOpenHandled()
    }
    if (state.phase == ShowcaseDetailState.Phase.Closed || view3d == null || success == null) return

    val items = detailItems(success)
    val itemsJson = remember(items) { JSONArray().apply { items.forEach { put(it.screen) } }.toString() }

    fun close() {
        if (state.phase != ShowcaseDetailState.Phase.Open && state.phase != ShowcaseDetailState.Phase.Opening) return
        state.phase = ShowcaseDetailState.Phase.Closing
        view3d.closeDetail()
        scope.launch { state.progress.animateTo(0f, tween(800, easing = Enter)) }
    }
    BackHandler(enabled = state.phase == ShowcaseDetailState.Phase.Open || state.phase == ShowcaseDetailState.Phase.Opening) { close() }

    // Scene events: first detail frame (drop the copy), back at the card (copy the card
    // again, return the WebView to it), first frame back in the card (drop the copy).
    LaunchedEffect(view3d) {
        view3d.detailEvents.collect { e ->
            when (e) {
                "frame" -> {
                    state.cover = null
                    if (state.phase == ShowcaseDetailState.Phase.Opening) scope.launch {
                        state.progress.animateTo(1f, tween(950, easing = Enter))
                        if (state.phase == ShowcaseDetailState.Phase.Opening) state.phase = ShowcaseDetailState.Phase.Open
                        // The scene reports frames even where the WebView is never put on
                        // screen; check the phone's area really shows something.
                        val w = view3d.width
                        val h = view3d.height
                        val loc = IntArray(2).also { view3d.getLocationInWindow(it) }
                        val rect = android.graphics.Rect(loc[0] + w * 30 / 100, loc[1] + h * 40 / 100, loc[0] + w * 70 / 100, loc[1] + h * 80 / 100)
                        view3d.checkBlank(rect) { blank ->
                            if (blank && state.phase == ShowcaseDetailState.Phase.Open) {
                                android.widget.Toast.makeText(view3d.context, "3D: detail blank", android.widget.Toast.LENGTH_LONG).show()
                                onFullAnalytics()
                                view3d.cancelDetail()
                                state.progress.let { scope.launch { it.snapTo(0f) } }
                                state.cover = null
                                state.hosted = false
                                state.phase = ShowcaseDetailState.Phase.Closed
                            }
                        }
                    }
                }
                "closed" -> {
                    if (view3d.cardBlank) {
                        // The card shows the flat phone; nothing to hand the WebView back to.
                        state.cover = null
                        state.hosted = false
                        state.phase = ShowcaseDetailState.Phase.Closed
                        return@collect
                    }
                    state.cover = activity?.let { copyWindow(it, state.cardRect) }
                    state.hosted = false
                    // If the card never reports its first frame, don't leave the copy up.
                    scope.launch {
                        delay(1200)
                        if (state.phase == ShowcaseDetailState.Phase.Closing) { state.cover = null; state.phase = ShowcaseDetailState.Phase.Closed }
                    }
                }
                "card" -> if (state.phase == ShowcaseDetailState.Phase.Closing) {
                    state.cover = null
                    state.phase = ShowcaseDetailState.Phase.Closed
                }
            }
        }
    }
    // Same safety net for opening.
    LaunchedEffect(state.hosted) { if (state.hosted) { delay(1500); state.cover = null } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } } // the home screen below is not touchable
    ) {
        if (state.hosted) {
            AndroidView(
                factory = { view3d.also { (it.parent as? ViewGroup)?.removeView(it) } },
                modifier = Modifier.fillMaxSize()
            )
            // Once the WebView is attached and full size, tell the scene where the card was.
            LaunchedEffect(Unit) {
                var tries = 0
                while ((!view3d.isAttachedToWindow || view3d.width == 0) && tries < 60) { delay(16); tries++ }
                val d = density.density
                val r = state.cardRect
                view3d.openDetail(r.left / d, r.top / d, r.width / d, r.height / d, view3d.width / d, view3d.height / d, itemsJson)
                // If the scene never draws in the full-screen layer (some WebViews don't
                // draw after being moved), don't leave a frozen screen: go to Analytics.
                delay(1600)
                if (state.phase == ShowcaseDetailState.Phase.Opening && state.progress.value == 0f) {
                    // Temporary diagnostics: the scene never drew in the full-screen layer.
                    android.widget.Toast.makeText(view3d.context, "3D: no frame (${view3d.width}x${view3d.height})", android.widget.Toast.LENGTH_LONG).show()
                    view3d.cancelDetail()
                    state.cover = null
                    state.hosted = false
                    state.phase = ShowcaseDetailState.Phase.Closed
                    onFullAnalytics()
                }
            }
        }
        state.cover?.let { img ->
            val r = state.cardRect
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .offset { IntOffset(r.left.toInt(), r.top.toInt()) }
                    .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
            )
        }
        DetailTexts(state, items, isDark, onSelect = { k ->
            if (k != state.item) {
                state.item = k
                view3d.selectItem(k)
            }
        }, onClose = { close() }, onFullAnalytics = {
            onFullAnalytics()
            scope.launch {
                state.progress.snapTo(0f)
                view3d.cancelDetail()
                state.cover = null
                state.hosted = false
                state.phase = ShowcaseDetailState.Phase.Closed
            }
        })
    }
}

@Composable
private fun DetailTexts(state: ShowcaseDetailState, items: List<DetailItem>, isDark: Boolean, onSelect: (Int) -> Unit, onClose: () -> Unit, onFullAnalytics: () -> Unit) {
    val p = state.progress.value
    // The texts arrive once the phone is nearly in place, and leave first when closing.
    val textK = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
    if (textK <= 0f) return
    val item = items[state.item]
    // Same stage colours as the showcase card (dark or light with the app theme).
    val fg = if (isDark) Color(0xFFF1F4FA) else Color(0xFF0E1220)
    val dim = if (isDark) Color(0xFFAAB3C8) else Color(0xFF4E5668)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .graphicsLayer { alpha = textK; translationY = (1f - textK) * 18.dp.toPx() }
    ) {
        // Left / top: the headline of the chosen control.
        AnimatedContent(
            targetState = state.item,
            transitionSpec = {
                (fadeIn(tween(420, delayMillis = 140)) + slideInVertically(tween(520, delayMillis = 140)) { it / 6 }) togetherWith
                    (fadeOut(tween(200)) + slideOutVertically(tween(260)) { -it / 8 })
            },
            label = "detailText",
            modifier = Modifier.align(Alignment.TopStart).padding(start = 24.dp, end = 96.dp, top = 28.dp)
        ) { k ->
            val it = items[k]
            Column {
                Text(
                    it.title.uppercase(),
                    color = it.color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.28.em
                )
                Spacer(Modifier.height(8.dp))
                FitText(it.value, color = fg, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                Text(it.text, color = dim, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 4)
            }
        }
        // Right: the four controls, one under the other.
        Column(
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.End
        ) {
            items.forEachIndexed { k, it ->
                val on = k == state.item
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(k) }
                        .semantics { role = Role.Tab; selected = on }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        it.title.uppercase(),
                        color = if (on) fg else dim.copy(alpha = 0.75f),
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.14.em, maxLines = 1
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(if (on) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (on) it.color else Color.Transparent)
                            .border(1.5.dp, if (on) it.color else dim.copy(alpha = 0.6f), CircleShape)
                    )
                }
            }
        }
        // Bottom: close and the full Analytics page.
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pill(text = "← " + stringResource(R.string.detail_close), onClick = onClose, filled = false, fg = fg)
            Pill(text = stringResource(R.string.detail_more) + " →", onClick = onFullAnalytics, filled = true, color = item.color, fg = fg)
        }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit, filled: Boolean, fg: Color, color: Color = fg) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color.copy(alpha = 0.18f) else fg.copy(alpha = 0.06f))
            .border(1.dp, if (filled) color.copy(alpha = 0.6f) else fg.copy(alpha = 0.16f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em, maxLines = 1)
    }
}
