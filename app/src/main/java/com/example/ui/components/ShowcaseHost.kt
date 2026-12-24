package com.example.ui.components

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.model.BatteryInfo.CycleSource
import com.example.i18n.Fmt
import com.example.ui.viewmodel.MainUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Hosts the 3D showcase WebView as a plain view in the window, above the Compose UI, instead
 * of inside Compose. On some phones (seen on vivo / Android 17) a WebView placed through
 * Compose is never drawn, wherever it sits, so the 3D phone never showed there.
 *
 * In the card the view covers only the phone's part of the showcase card (the card's stage
 * background and texts are drawn by Compose underneath) and follows the card as the page
 * scrolls ([placeCard]). Tapping the phone opens its product-detail view, like the product
 * pages of Ciao Energy / Blazing Energy: the view becomes full screen and the scene flies
 * the same phone out of the card into a big detail pose, with the texts and controls drawn
 * in the page (showcase/src/scene.js: openDetail/selectItem/closeDetail). Closing flies it
 * back and the view shrinks to the card again.
 */
@Stable
class ShowcaseHost(val view: Showcase3DView, private val container: ViewGroup, private val scope: CoroutineScope) {
    enum class Phase { Closed, Opening, Open, Closing }

    var phase by mutableStateOf(Phase.Closed)
        private set
    val detailOpen: Boolean get() = phase != Phase.Closed
    /** 1 while the detail view is (being) shown; the home screen animates its sinking
     *  back from this in composition (an animation needs Compose's frame clock: running
     *  one from this class's scope crashed the app). */
    var sunk by mutableStateOf(false)
        private set
    /** Opens the Analytics page (set by the navigation). */
    var onMore: () -> Unit = {}

    private var card: Rect? = null       // window px, the whole showcase card
    private var visible: Rect? = null    // window px, the part of the card on screen
    private var lastPart = ""
    private var textEdge = 0f             // card px: the inner and bottom edge of the card's
    private var textBottom = 0f           // texts, kept clear by the "Tap for details" pill

    fun attach() {
        (view.parent as? ViewGroup)?.removeView(view)
        // Full size until the card places it: a page laid out at 1x1 px picked a zoom it kept.
        // Always from the left edge: right to left (Arabic) the window would put it at its right
        // edge, and the offsets below then took the phone off the screen.
        container.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.TOP or android.view.Gravity.LEFT))
        view.visibility = View.INVISIBLE
        still.scaleType = android.widget.ImageView.ScaleType.FIT_XY
        still.visibility = View.GONE
        (still.parent as? ViewGroup)?.removeView(still)
        container.addView(still, FrameLayout.LayoutParams(1, 1, android.view.Gravity.TOP or android.view.Gravity.LEFT))
        scope.launch { view.detailEvents.collect { onEvent(it) } }
        // The card's drawn stand-in shows while the 3D phone can't: never both. The scene's
        // first frame brings this view in, "blank" / "failed" take it out at once.
        view.onCardStateChanged = {
            if (phase == Phase.Closed) {
                if (view.sceneVisible && awaitingCardFrame) showCardFrame()
                layoutInCard()
            }
        }
    }

    /** A picture of the phone in the card, over the view while that changes its size: until the
     *  page has drawn at the new size the view is hidden, and the phone blinked out for a few
     *  frames there, both ways. */
    private val still = android.widget.ImageView(view.context)
    private var stillAsked = 0
    private var wayFrom = 0L

    private fun logWay(what: String) {
        android.util.Log.i("ScreenPulse", "$what after ${android.os.SystemClock.uptimeMillis() - wayFrom} ms, picture ${if (still.visibility == View.VISIBLE) "up" else "gone"}")
    }

    /** Puts [still] over the phone's part of the card as it is on the screen now, then runs
     *  [then] (without a picture where there can be none: then as before, with the blink). */
    private fun holdPhone(then: () -> Unit) {
        val ask = ++stillAsked
        val asked = android.os.SystemClock.uptimeMillis()
        var done = false
        fun go() { if (!done) { done = true; then() } }
        val window = generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()?.window
        val rect = phoneRect()
        if (window == null || rect == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) { go(); return }
        val picture = android.graphics.Bitmap.createBitmap(rect.width(), rect.height(), android.graphics.Bitmap.Config.ARGB_8888)
        val late = Runnable { go() }
        try {
            android.view.PixelCopy.request(window, rect, picture, { result ->
                view.removeCallbacks(late)
                android.util.Log.i("ScreenPulse", "card picture ${if (done) "too late" else "taken"} after ${android.os.SystemClock.uptimeMillis() - asked} ms, result $result")
                if (!done && ask == stillAsked && result == android.view.PixelCopy.SUCCESS) {
                    val o = containerOrigin()
                    still.setImageBitmap(picture)
                    still.layoutParams = still.layoutParams.apply { width = rect.width(); height = rect.height() }
                    still.translationX = (rect.left - o[0]).toFloat()
                    still.translationY = (rect.top - o[1]).toFloat()
                    still.visibility = View.VISIBLE
                    // Never left behind, whatever happens to the page meanwhile.
                    view.postDelayed({ if (ask == stillAsked) dropStill() }, STILL_MAX_MS)
                }
                go()
            }, android.os.Handler(android.os.Looper.getMainLooper()))
            view.postDelayed(late, 700) // it takes a frame or two; a slow phone more
        } catch (_: Throwable) {
            go()
        }
    }

    /** The page has drawn in the card again, but that isn't on the screen yet: the picture stays
     *  until WebView says it is (a slow phone took a second there, the phone gone meanwhile). */
    private fun dropStillWhenDrawn() {
        if (still.visibility != View.VISIBLE) return
        val ask = stillAsked
        whenShown { if (ask == stillAsked) dropStill() }
    }

    /** Runs [then] once what the page has drawn by now is on the screen (or after a second). */
    private fun whenShown(then: () -> Unit) {
        var done = false
        fun go() { if (!done) { done = true; then() } }
        try {
            view.postVisualStateCallback(0L, object : android.webkit.WebView.VisualStateCallback() {
                // Drawn in the next frame; one more for the way to the screen.
                override fun onComplete(requestId: Long) { afterFrames(3) { go() } }
            })
            view.postDelayed({ go() }, 1_000)
        } catch (_: Throwable) {
            view.postDelayed({ go() }, 100)
        }
    }

    private fun afterFrames(n: Int, then: () -> Unit) {
        if (n <= 0) then() else view.postOnAnimation { afterFrames(n - 1, then) }
    }

    private fun dropStill() {
        stillAsked++
        still.visibility = View.GONE
        still.setImageDrawable(null)
    }

    /** The part of the card the view covers, as far as it's on the screen (window px). */
    private fun phoneRect(): Rect? {
        val c = card ?: return null
        val fw = frameWidth(c, view.resources.displayMetrics.density)
        val ox = (fw * PART).roundToInt()
        val left = frameLeft(c, fw) + ox
        val r = Rect(left, c.top, left + fw - ox, c.bottom)
        val inside = visible?.let { r.intersect(it) } ?: true
        val root = view.rootView
        return r.takeIf { inside && r.intersect(0, 0, root.width, root.height) && r.width() > 8 && r.height() > 8 }
    }

    /** Right to left the card's texts are on the right and the phone on the left. */
    var mirrored = false
        set(value) {
            if (field == value) return
            field = value
            if (phase == Phase.Closed) layoutInCard()
        }

    /** Where the card's texts end: their edge towards the phone and their bottom (px from the
     *  card's left / top edge). */
    fun placeCardText(edge: Float, bottom: Float) {
        textEdge = edge
        textBottom = bottom
        if (phase == Phase.Closed) layoutInCard()
    }

    /** The card moved (layout or scroll); [visible] is the part not scrolled away. */
    fun placeCard(card: Rect, visible: Rect) {
        val before = this.card
        if (phase == Phase.Closed && still.visibility == View.VISIBLE && before != null &&
            kotlin.math.abs(before.top - card.top) + kotlin.math.abs(before.left - card.left) > 8) {
            // Scrolled on already: the picture would stay behind.
            dropStill()
            if (awaitingCardFrame) view.alpha = 0f
        }
        this.card = Rect(card)
        this.visible = Rect(visible)
        if (phase == Phase.Closed) layoutInCard()
    }

    private var routeShown = true

    /** The home screen is (not) the current page. Called as soon as the page changes:
     *  waiting until the home screen leaves composition kept the phone on screen for the
     *  length of the page fade. Coming back, it fades in with the page. */
    fun setRouteShown(shown: Boolean) {
        if (shown == routeShown) return
        routeShown = shown
        if (!shown) dropStill()
        if (phase != Phase.Closed) return
        view.animate().cancel()
        if (!shown) {
            view.visibility = View.INVISIBLE
        } else {
            view.alpha = 0f
            layoutInCard()
            // Resized meanwhile (back from Analytics, left from the detail view): it fades
            // in on its first frame at the card's size instead.
            if (!awaitingCardFrame) view.animate().alpha(1f).setStartDelay(70).setDuration(220).start() // with the page (MainActivity)
        }
    }

    private var awaitingCardFrame = false
    /** Back from the detail view: the phone is already in place, show it at once (a fade
     *  there blinked it out of the card). */
    private var instantCardFrame = false

    private fun showCardFrame() {
        // Nothing drawn at the card's size yet (slow start): the page still holds its last,
        // full-size frame, and the stand-in may be up. onCardStateChanged comes back here.
        if (!view.sceneVisible) return
        awaitingCardFrame = false
        view.animate().cancel()
        view.animate().setStartDelay(0)
        if (instantCardFrame || !routeShown) {
            instantCardFrame = false
            view.alpha = 1f
            logWay("phone back in the card")
            dropStillWhenDrawn()
        } else {
            view.animate().alpha(1f).setDuration(280).start()
        }
    }

    /** The home screen is gone (another page): nothing to show. */
    fun hideCard() {
        card = null
        dropStill()
        if (phase == Phase.Closed) view.visibility = View.INVISIBLE
    }

    private fun containerOrigin(): IntArray = IntArray(2).also { container.getLocationInWindow(it) }

    private fun layoutInCard() {
        val c = card
        if (c == null || !routeShown || view.cardBlank || view.webGlFailed) {
            view.visibility = View.INVISIBLE
            return
        }
        // The scene frames the phone in the card's right part, at most a phone card wide
        // ([FRAME_MAX_DP]): on a tablet's wide card it stays at the right, where its tap
        // area and stand-in are, instead of drifting to the middle.
        val d = view.resources.displayMetrics.density
        val fw = frameWidth(c, d)
        val ox = (fw * PART).roundToInt()
        val left = frameLeft(c, fw) + ox
        val w = fw - ox
        val h = c.height()
        val lp = view.layoutParams
        if (lp.width != w || lp.height != h) {
            lp.width = w
            lp.height = h
            view.layoutParams = lp
            // Until the page has drawn at the new size it shows its last frame squeezed
            // into it (at start: the full-size frame, a small second phone in the card).
            // Its first frame at this size ("card") shows it again.
            view.alpha = 0f
            awaitingCardFrame = true
            // With the picture of the phone over it there is time to wait.
            view.postDelayed({ if (phase == Phase.Closed && awaitingCardFrame) showCardFrame() }, if (still.visibility == View.VISIBLE) STILL_MAX_MS - 500 else 1500)
        }
        val o = containerOrigin()
        view.translationX = (left - o[0]).toFloat()
        view.translationY = (c.top - o[1]).toFloat()
        // Only the part of the card that's on screen (not under the bar, not scrolled off).
        val v = visible ?: c
        val clip = Rect(v.left - left, v.top - c.top, v.right - left, v.bottom - c.top)
        if (!clip.intersect(0, 0, w, h)) {
            view.visibility = View.INVISIBLE
            return
        }
        view.clipBounds = clip
        view.visibility = View.VISIBLE
        // The texts aren't measured yet: without them the phone would start at another size.
        if (textBottom <= 0f) return
        // The texts' edge in the page (whole dp, so it isn't sent again for a pixel).
        val tx = kotlin.math.round((c.left + textEdge - left) / d)
        val ty = kotlin.math.round(textBottom / d)
        val part = "%.1f,%.1f,%.1f,%.0f,%.0f,%b".format(java.util.Locale.US, fw / d, h / d, ox / d, tx, ty, mirrored)
        if (part != lastPart) {
            lastPart = part
            view.setCardPart(fw / d, h / d, ox / d, tx, ty, mirrored)
        }
    }

    /** Tap on the phone: open its detail view. [items]/[ui] from [detailJson]. */
    fun open(items: String, ui: String) {
        val c = card ?: return
        // Before the scene's first frame the page ignores openDetail: the view would stay full
        // size in the corner, over the stand-in, waiting for a detail view that never opens.
        if (phase != Phase.Closed || view.webGlFailed || !view.sceneVisible) return
        phase = Phase.Opening
        wayFrom = android.os.SystemClock.uptimeMillis()
        holdPhone {
            if (phase == Phase.Opening) openNow(c, items, ui) else {
                // Closed again before it opened: the view never left the card.
                dropStill()
                phase = Phase.Closed
                sunk = false
                layoutInCard()
            }
        }
    }

    /** The values changed while the detail view is open. */
    fun updateItems(items: String) {
        if (phase == Phase.Open) view.updateItems(items)
    }

    private fun openNow(c: Rect, items: String, ui: String) {
        val d = view.resources.displayMetrics.density
        val o = containerOrigin()
        val fw = frameWidth(c, d)
        // The phone flies out of its frame (the card's right part); the stage grows from the whole card.
        view.openDetail(
            (frameLeft(c, fw) - o[0]) / d, (c.top - o[1]) / d, fw / d, c.height() / d,
            container.width / d, container.height / d, items, ui,
            stageX = (c.left - o[0]) / d, stageW = c.width() / d
        )
        view.interactive = true
        // Hidden while the view grows to full screen: until the page has drawn at the new
        // size, it shows its old (card-part) frame stretched. The scene's first detail
        // frame shows it again.
        view.alpha = 0f
        view.clipBounds = null
        view.translationX = 0f
        view.translationY = 0f
        view.visibility = View.VISIBLE
        view.layoutParams = view.layoutParams.apply { width = ViewGroup.LayoutParams.MATCH_PARENT; height = ViewGroup.LayoutParams.MATCH_PARENT }
        // If the first frame is late; until then the page still shows the card's frame, stretched.
        view.postDelayed({ if (phase != Phase.Closed) view.alpha = 1f }, if (still.visibility == View.VISIBLE) STILL_MAX_MS - 500 else 900)
    }

    /** Back / the page's Close: fly back into the card. */
    fun close() {
        if (phase != Phase.Open && phase != Phase.Opening) return
        phase = Phase.Closing
        wayFrom = android.os.SystemClock.uptimeMillis()
        view.closeDetail()
        sunk = false
        expectClosed()
    }

    /** The page says "closed" when the phone is back in the card. If it doesn't (a page that
     *  never got to open), go back without it rather than leave the view over the home screen. */
    private fun expectClosed() {
        view.removeCallbacks(forceClosed)
        view.postDelayed(forceClosed, 3_500)
    }

    private val forceClosed = Runnable {
        if (phase == Phase.Closing) {
            view.cancelDetail()
            backInCard()
        }
    }

    private fun onEvent(e: String) {
        when (e) {
            "frame" -> if (phase == Phase.Opening) {
                view.alpha = 1f
                phase = Phase.Open
                logWay("detail view shown")
                // The scene waits a moment with the flight for this (whenDrawn in scene.js).
                val ask = stillAsked
                afterFrames(2) {
                    if (ask == stillAsked) dropStill()
                    if (phase == Phase.Open) sunk = true
                }
            }
            // First frame back at the card's size.
            "card" -> if (phase == Phase.Closed) showCardFrame()
            // The page's Close button already started flying back.
            "close" -> if (phase == Phase.Open || phase == Phase.Opening) {
                phase = Phase.Closing
                sunk = false
                expectClosed()
            }
            // Back at the card's framing: shrink the view to the card again, hidden until the
            // page has drawn at that size (it briefly showed the full-screen frame squeezed).
            "closed" -> if (phase != Phase.Closed) {
                view.interactive = false
                view.removeCallbacks(forceClosed)
                whenShown { if (phase != Phase.Closed) holdPhone { if (phase != Phase.Closed) backInCard() } }
            }
            "more" -> {
                dropStill()
                onMore()
                routeShown = false // leaving for Analytics: don't show it in the card meanwhile
                view.alpha = 1f
                view.cancelDetail()
                view.interactive = false
                phase = Phase.Closed
                sunk = false
                layoutInCard()
            }
        }
    }

    private fun backInCard() {
        view.interactive = false
        view.alpha = 0f
        phase = Phase.Closed
        sunk = false
        instantCardFrame = true
        layoutInCard() // shown again on its first frame at the card's size
    }

    /** Width (px) of the card part the scene frames the phone in: the whole card on a phone. */
    private fun frameWidth(card: Rect, density: Float): Int = minOf(card.width(), (FRAME_MAX_DP * density).roundToInt())

    /** The frame's left edge: at the card's right; mirrored so far left that the part the view
     *  covers (from [PART] on) starts at the card's left edge. */
    private fun frameLeft(card: Rect, fw: Int): Int = if (mirrored) card.left - (fw * PART).roundToInt() else card.right - fw

    companion object {
        /** The view covers the frame from here (fraction of its width) to its right edge. */
        const val PART = 0.4f
        /** Widest frame the scene gets (dp): a phone's card is narrower, so phones are unchanged. */
        const val FRAME_MAX_DP = 400f
        /** The picture of the phone never stays longer, whatever happens to the page. */
        private const val STILL_MAX_MS = 4_000L
    }
}

val LocalShowcaseHost = staticCompositionLocalOf<ShowcaseHost?> { null }

/** Colours of the four detail "worlds", also used for the phone's screen and rim light. */
private val ITEM_COLORS = listOf(Color(0xFF5B8CFF), Color(0xFF37D98B), Color(0xFFFFB547), Color(0xFFA57CFF))
private fun hex(c: Color) = String.format(java.util.Locale.US, "#%06X", 0xFFFFFF and android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()))

/** The detail view's four items and its button labels / insets, as JSON for the scene. */
@Composable
fun detailJson(state: MainUiState.Success, topInsetPx: Int, bottomInsetPx: Int): Pair<String, String> {
    val context = LocalContext.current
    val b = state.batteryInfo
    // Durations never break across lines in the texts ("9sa" / "4dk").
    fun dur(ms: Long) = Fmt.duration(context, ms).replace(' ', '\u00A0')
    val on = dur(state.screenOnTimeMs)
    val since = dur(state.timeSinceLastChargeMs)
    val pct = Fmt.percent(context, b.percentage)
    val health = stringResource(R.string.showcase_health, b.health, b.temperature)
    val sinceLine = stringResource(R.string.w_since_x, since)
    // The device's own count, else the typed-in one, else the estimate, as in the widgets.
    val cycles = b.shownCycles
    val cyclesName = stringResource(if (b.cycleSource == CycleSource.ESTIMATE) R.string.metric_est_cycles else R.string.wm_cycles_short)
    val cyclesText = stringResource(
        when (b.cycleSource) {
            CycleSource.DEVICE -> R.string.detail_cycles_desc_device
            CycleSource.MANUAL -> R.string.detail_cycles_desc_manual
            CycleSource.ESTIMATE -> R.string.detail_cycles_desc
        },
        b.plugInCount
    )
    // How far into the next cycle; the device's count has no such part: a full ring.
    val cyclesFrac = if (b.cycleSource == CycleSource.DEVICE) 1.0 else (b.cycleProgressPct.coerceIn(0, 99) / 100.0).coerceAtLeast(0.02)
    val top = state.appUsageList.sortedByDescending { it.screenTimeSinceChargeMs }.take(4)
    val maxApp = (top.firstOrNull()?.screenTimeSinceChargeMs ?: 1L).coerceAtLeast(1L)
    val topName = top.firstOrNull()?.appName ?: "—"
    val topTime = top.firstOrNull()?.let { dur(it.screenTimeSinceChargeMs) } ?: "—"
    fun item(title: String, value: String, text: String, k: Int, screen: JSONObject) =
        JSONObject().put("title", title).put("value", value).put("text", text).put("color", hex(ITEM_COLORS[k]))
            .put("screen", screen.put("color", hex(ITEM_COLORS[k])))
    val items = JSONArray()
        .put(item(stringResource(R.string.detail_screen_title), on, stringResource(R.string.detail_screen_desc, dur(state.screenOffTimeMs)), 0,
            JSONObject().put("kind", "ring")))
        .put(item(stringResource(R.string.detail_battery_title), pct, "$health\n$sinceLine", 1,
            JSONObject().put("kind", "big").put("value", pct).put("caption", stringResource(R.string.label_battery_level))
                .put("frac", b.percentage / 100.0).put("lines", JSONArray().put(health).put(sinceLine))))
        .put(item(stringResource(R.string.detail_cycles_title), cycles, cyclesText, 2,
            JSONObject().put("kind", "big").put("value", cycles).put("caption", cyclesName)
                .put("frac", cyclesFrac)
                .put("lines", JSONArray().put("${stringResource(R.string.wm_plugs)} ${b.plugInCount}"))))
        .put(item(stringResource(R.string.detail_apps_title), topTime, stringResource(R.string.detail_apps_desc, topName, topTime), 3,
            JSONObject().put("kind", "list").put("title", stringResource(R.string.most_used_apps)).put("rows", JSONArray().apply {
                top.forEach { a ->
                    put(JSONObject().put("name", a.appName).put("time", dur(a.screenTimeSinceChargeMs))
                        .put("frac", a.screenTimeSinceChargeMs.toDouble() / maxApp))
                }
            })))
    val d = context.resources.displayMetrics.density
    val ui = JSONObject().put("close", stringResource(R.string.detail_close)).put("more", stringResource(R.string.detail_more))
        .put("top", topInsetPx / d).put("bottom", bottomInsetPx / d)
    return items.toString() to ui.toString()
}
