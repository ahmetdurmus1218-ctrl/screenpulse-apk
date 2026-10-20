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
    fun tapOpensTheDetailView() {
        com.example.i18n.L10n.init(context)
        val state = ShowcaseDetailState()
        val view = Showcase3DView(context)
        var request by mutableStateOf<Rect?>(null)
        val seen = mutableListOf<String>()
        var wentToAnalytics = false
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                ShowcaseDetailOverlay(
                    state = state, view3d = view, uiState = sample(), openRequest = request,
                    onOpenHandled = { request = null }, isDark = true, onFullAnalytics = { wentToAnalytics = true }
                )
            }
            // Every state the view passes through (the virtual clock may run through several
            // of them between two checks).
            androidx.compose.runtime.LaunchedEffect(Unit) {
                androidx.compose.runtime.snapshotFlow { "${state.phase}/${state.hosted}" }.collect { seen += it }
            }
        }
        compose.runOnIdle { request = Rect(20f, 120f, 400f, 520f) }
        compose.waitForIdle()
        // Robolectric has no WebGL, so the scene never reports a frame: the view must open
        // (WebView moved to the full-screen layer) and then fall back to Analytics instead
        // of leaving a frozen screen.
        assertTrue("opened: $seen", seen.contains("Opening/true"))
        compose.waitUntil(10_000) { state.phase == ShowcaseDetailState.Phase.Closed && !state.hosted }
        assertTrue("fell back to Analytics: $seen", wentToAnalytics)
        compose.runOnIdle { assertEquals(null, request) }
    }

    @Test
    fun opensAndClosesWhenTheSceneDraws() {
        com.example.i18n.L10n.init(context)
        val state = ShowcaseDetailState()
        val view = Showcase3DView(context)
        var request by mutableStateOf<Rect?>(null)
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                ShowcaseDetailOverlay(
                    state = state, view3d = view, uiState = sample(), openRequest = request,
                    onOpenHandled = { request = null }, isDark = true, onFullAnalytics = {}
                )
            }
            // Stand-in for the scene: report the first detail frame as soon as it is hosted.
            androidx.compose.runtime.LaunchedEffect(state.hosted) {
                while (state.hosted && state.progress.value == 0f) { kotlinx.coroutines.delay(16); view.detailEvents.tryEmit("frame") }
            }
        }
        compose.runOnIdle { request = Rect(20f, 120f, 400f, 520f) }
        compose.waitUntil(10_000) { state.phase == ShowcaseDetailState.Phase.Open }
        assertEquals(1f, state.progress.value)

        compose.onNodeWithText("← " + context.getString(R.string.detail_close)).performClick()
        compose.waitUntil(10_000) { state.phase == ShowcaseDetailState.Phase.Closing }
        compose.runOnIdle { view.detailEvents.tryEmit("closed") }
        compose.waitUntil(10_000) { !state.hosted }
        compose.runOnIdle { view.detailEvents.tryEmit("card") }
        compose.waitUntil(10_000) { state.phase == ShowcaseDetailState.Phase.Closed }
    }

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
