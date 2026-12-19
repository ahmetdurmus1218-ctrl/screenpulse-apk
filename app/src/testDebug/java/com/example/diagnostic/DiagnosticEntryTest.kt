package com.example.diagnostic

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "tr-w400dp-h1500dp-port-hdpi")
class DiagnosticEntryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun View.tree(): List<View> = buildList {
        add(this@tree)
        val group = this@tree as? ViewGroup ?: return@buildList
        for (i in 0 until group.childCount) addAll(group.getChildAt(i).tree())
    }

    @Test fun dashboardToSettingsToOptInScreen() {
        ShadowBuild.setManufacturer("samsung")
        val app = ApplicationProvider.getApplicationContext<Application>()
        AppLanguage.set(app, "tr")
        L10n.init(app)
        val state = SampleData.state(app)
        val settings = mutableStateOf(false)
        BatterySession.latest.value = null
        compose.setContent {
            MyApplicationTheme(darkTheme = true) {
                if (settings.value) SettingsContent(notificationMode = "periodic",
                    onSetNotificationMode = {}, onBack = { settings.value = false })
                else DashboardContent(state = state, onRefresh = {}, onOpenSettings = { settings.value = true })
            }
        }
        compose.onNodeWithContentDescription(app.getString(R.string.settings_title)).performClick()
        val label = "Samsung pil tanısı (Tek Okuma Testi)"
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(CycleDiagnosticActivity::class.java.name, intent.component?.className)
        assertEquals(app.packageName, intent.component?.packageName)
        assertNull(intent.data)
        assertNull(intent.extras)
        val controller = Robolectric.buildActivity(CycleDiagnosticActivity::class.java, intent).setup()
        val activity = controller.get()
        val views = activity.window.decorView.tree()
        val inputs = views.filterIsInstance<EditText>()
        assertEquals(1, inputs.size)
        assertEquals("6 haneli eşleştirme kodu", inputs.single().hint.toString())
        assertTrue(inputs.all { it.text.isEmpty() && !it.isSaveEnabled })
        assertFalse(views.filterIsInstance<CheckBox>().single().isChecked)
        val buttons = views.filterIsInstance<Button>()
        buttons.single { it.text == "Eşleştir ve pili oku" }.performClick()
        assertTrue(views.filterIsInstance<TextView>().any { it.text.contains("izin kutusunu") })
        assertNull(BatterySession.latest.value)
        buttons.single { it.text == "Kapat" }.performClick()
        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()

        // A synthetic result exercises UI routing only. No network calls or real device data.
        val sample = BatteryResult(null, 193.85, BatterySource.BATTERY, 12345L)
        compose.runOnIdle {
            shadowOf(compose.activity).receiveResult(intent, android.app.Activity.RESULT_OK, sample.asIntent())
        }
        compose.waitForIdle()
        assertEquals(sample, BatterySession.latest.value)
        assertFalse(settings.value)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("≈193,85", substring = true))
        compose.onNodeWithText("≈193,85", substring = true).assertExists()
        compose.runOnIdle { BatterySession.latest.value = null }
    }

    @Test fun onlyNumbersTravelBackToTheApp() {
        val value = BatteryResult(null, 193.85, BatterySource.BATTERY, 12345L)
        val data = value.asIntent()
        assertEquals(setOf("cycle.equivalent", "cycle.source", "cycle.timestamp"), data.extras?.keySet())
        assertEquals(value, BatteryResult.fromIntent(data))
        assertNull(BatteryResult.fromIntent(null))
        assertNull(BatteryResult.fromIntent(BatteryResult(0, Double.NaN, BatterySource.BATTERY, 12345L).asIntent()))
    }
}
