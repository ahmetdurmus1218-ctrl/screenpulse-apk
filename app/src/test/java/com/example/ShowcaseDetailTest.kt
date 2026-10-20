package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AppUsageItem
import com.example.data.model.BatteryInfo
import com.example.ui.components.Showcase3DView
import com.example.ui.components.ShowcaseDetailOverlay
import com.example.ui.components.ShowcaseDetailState
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The phone's detail view must actually open when the showcase phone is tapped, and close
 * again: tap → Opening (WebView moved full screen) → first scene frame → Open; Close →
 * Closing → scene back at the card → card frame → Closed. The scene's callbacks are
 * simulated (Robolectric has no WebGL).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ShowcaseDetailTest {

    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun opensAndCloses() {
        com.example.i18n.L10n.init(context)
        val state = ShowcaseDetailState()
        phaseNow = { state.phase }
        hostedNow = { state.hosted }
        val view = Showcase3DView(context)
        var request by mutableStateOf<Rect?>(null)
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                ShowcaseDetailOverlay(
                    state = state, view3d = view, uiState = sample(), openRequest = request,
                    onOpenHandled = { request = null }, isDark = true, onFullAnalytics = {}
                )
            }
        }
        // Virtual time, stepped by hand: with the clock running free the whole open (and
        // its no-frame fallback after 1.6 s) went by before the first check.
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { request = Rect(20f, 120f, 400f, 520f) }
        step("opening") { state.phase == ShowcaseDetailState.Phase.Opening }
        step("hosted") { state.hosted }
        assertEquals(null, request)

        view.detailEvents.tryEmit("frame")
        step("open (phase=${state.phase}, progress=${state.progress.value})") { state.phase == ShowcaseDetailState.Phase.Open }
        assertEquals(1f, state.progress.value)

        compose.onNodeWithText("← " + context.getString(R.string.detail_close)).performClick()
        step("closing") { state.phase == ShowcaseDetailState.Phase.Closing }
        view.detailEvents.tryEmit("closed")
        step("unhosted") { !state.hosted }
        view.detailEvents.tryEmit("card")
        step("closed") { state.phase == ShowcaseDetailState.Phase.Closed }
    }

    /** Advances virtual time in 16 ms frames until [done], for at most 2 s. */
    private fun step(label: String, done: () -> Boolean) {
        repeat(125) {
            if (done()) return
            compose.mainClock.advanceTimeBy(16)
            Thread.sleep(16) // some waits (the window copy's timeout) run on real time
        }
        assertTrue("not reached in 2 s of frames: $label; phase=${phaseNow()} hosted=${hostedNow()}", done())
    }
    private var phaseNow: () -> Any = { "?" }
    private var hostedNow: () -> Any = { "?" }

    private fun sample(): MainUiState.Success {
        val now = System.currentTimeMillis()
        return MainUiState.Success(
            batteryInfo = BatteryInfo(69, false, "Discharging", 3.9f, 34.4f, "Good", 68, true, 40, -1, 347, 31, now - 9 * 3_600_000L, now - 8 * 3_600_000L),
            screenOnTimeMs = 3 * 3_600_000L,
            screenOffTimeMs = 4 * 3_600_000L,
            timeSinceLastChargeMs = 8 * 3_600_000L,
            appUsageList = listOf(
                AppUsageItem("a", "YouTube", 95 * 60_000L, 0, 0, 0, 0, 10.0, 45.0),
                AppUsageItem("b", "Instagram", 52 * 60_000L, 0, 0, 0, 0, 5.0, 25.0)
            ),
            usageHistory = emptyList(),
            batteryLogs = emptyList(),
            hasPermission = true
        )
    }
}
