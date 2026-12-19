package com.example.data.battery

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.SampleData
import com.example.data.database.ScreenPulseDatabase
import com.example.data.datastore.SettingsManager
import com.example.data.repository.UsageRepository
import com.example.i18n.AppLanguage
import com.example.i18n.L10n
import com.example.ui.screens.DashboardContent
import com.example.ui.screens.SettingsContent
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

    @Suppress("DEPRECATION")
    private fun broadcast(context: Context, level: Int, plugged: Int, hardware: Int? = null) {
        context.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, level)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
            putExtra(BatteryManager.EXTRA_PLUGGED, plugged)
            putExtra(BatteryManager.EXTRA_STATUS, if (plugged > 0) BatteryManager.BATTERY_STATUS_CHARGING else BatteryManager.BATTERY_STATUS_DISCHARGING)
            hardware?.let { putExtra(BatteryManager.EXTRA_CYCLE_COUNT, it) }
        })
    }

    @Test fun settingsManualBaseAndDashboardShowObservedOnlyWithoutAnInventedHardwareValue() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        AppLanguage.set(app, "tr")
        L10n.init(app)
        val manager = SettingsManager(app)
        val db = Room.inMemoryDatabaseBuilder(app, ScreenPulseDatabase::class.java).build()
        try {
            val repo = UsageRepository(app, db.usageDao(), manager)
            broadcast(app, 42, 1)
            val first = runBlocking { repo.getBatteryInfo() }
            assertEquals(-1, first.hardwareCycleCount)
            assertEquals(0, first.cycleProgressPct)
            val fallback = SampleData.state(app)
            val view = mutableStateOf(fallback.copy(batteryInfo = first))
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
            compose.onNodeWithText("Başlangıç döngüsü").performTextInput("307")
            compose.onNodeWithText("Kaydet").performClick()
            compose.waitUntil(10_000) { runBlocking { manager.manualCycleBase.first() } == 307 }

            broadcast(app, 62, 1)
            val plugged = runBlocking { repo.getBatteryInfo() }
            assertEquals(20, plugged.cycleProgressPct)
            broadcast(app, 57, 0) // unplug was seen late; no additional points and no lost peak
            val unplugged = runBlocking { repo.getBatteryInfo() }
            assertEquals(307, unplugged.cycleCount)
            assertEquals(20, unplugged.cycleProgressPct)
            assertEquals(-1, unplugged.hardwareCycleCount)
            compose.runOnIdle { settings.value = false; view.value = fallback.copy(batteryInfo = unplugged) }
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("~307"))
            compose.onNodeWithText("~307").assertExists()
            compose.onNodeWithText("Elle girilen başlangıç").assertExists()

            broadcast(app, 57, 0, hardware = 0)
            val zero = runBlocking { repo.getBatteryInfo() }
            assertEquals(0, zero.hardwareCycleCount)
            compose.runOnIdle { view.value = fallback.copy(batteryInfo = zero) }
            compose.onNodeWithText("Android 0 bildirdi; varsayılan olabilir").assertExists()
        } finally { db.close() }
    }
}
