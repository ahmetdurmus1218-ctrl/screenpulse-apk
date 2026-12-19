package com.example.data.battery

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.SampleData
import com.example.i18n.AppLanguage
import com.example.i18n.L10n
import com.example.ui.screens.DashboardContent
import com.example.ui.screens.SettingsContent
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "tr-w400dp-h1700dp-port-hdpi")
class CycleAccuracyFlowTest {
    @get:Rule val compose = createComposeRule()

    private fun sample(level: Int, time: Long, plugged: Boolean = true) =
        ChargeSample(level, plugged, time, 1_000_000L + time)

    @Test fun settingsEntryAndActualDashboardRenderObservedOnlyAndSourceLabels() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AppLanguage.set(app, "tr")
        L10n.init(app)
        val fixture = SampleData.state(app)
        val absent = officialCycleCount(36) { -1 }
        val recorded = CycleEstimate().observe(sample(42, 1)).setBase(307, sample(42, 2))
            .observe(sample(62, 3)).observe(sample(57, 4, plugged = false)).display()
        assertEquals(307, recorded.cycles)
        assertEquals(20, recorded.progress)
        assertEquals(-1, absent)
        val first = fixture.batteryInfo.copy(cycleCount = recorded.cycles, cycleProgressPct = recorded.progress,
            isManualCycleEstimate = recorded.manual, hardwareCycleCount = absent)
        val view = mutableStateOf(fixture.copy(batteryInfo = first))
        val settings = mutableStateOf(true)
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                if (settings.value) SettingsContent(notificationMode = "off",
                    onSetNotificationMode = {}, onBack = { settings.value = false })
                else DashboardContent(state = view.value, onRefresh = {})
            }
        }
        val edit = "Başlangıç sayısını düzenle"
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(edit))
        compose.onNodeWithText(edit).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("307")
        compose.onNodeWithText("Kaydet").assertIsEnabled()
        // Real disk/app save is covered by the APK's actual DataStore, not mocked here;
        // don't block Robolectric's paused main looper while awaiting its file actor.
        compose.onNodeWithText("Vazgeç").performClick()

        compose.runOnIdle { settings.value = false }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("~307"))
        compose.onNodeWithText("~307").assertExists()
        compose.onNodeWithText("Elle girilen başlangıç").assertExists()
        compose.onNodeWithText(app.getString(R.string.metric_not_supported)).assertExists()
        val zero = officialCycleCount(36) { 0 }
        compose.runOnIdle { view.value = fixture.copy(batteryInfo = first.copy(hardwareCycleCount = zero)) }
        compose.onNodeWithText("Android 0 bildirdi; varsayılan olabilir").assertExists()
    }
}
