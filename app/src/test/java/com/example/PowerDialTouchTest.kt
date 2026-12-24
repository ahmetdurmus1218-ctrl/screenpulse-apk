package com.example

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.center
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.data.battery.PowerSession
import com.example.data.database.PowerSampleEntity
import com.example.ui.components.PowerDial
import com.example.ui.components.PowerRing
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The ring grows every second while charging: the finger on it must not be let go by that. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w400dp-h800dp-port-hdpi")
class PowerDialTouchTest {
    @get:Rule val compose = createComposeRule()

    private fun ring(seconds: Int) = PowerRing.of(
        PowerSession(true, (0..seconds / 10).map { PowerSampleEntity(1_000_000L + it * 10_000L, 20f, 20f, 50, 30f, true) }, true)
    )

    @Test fun theMarkOfTheHighestReadsTheHighest() {
        // On battery a sample is a minute's average; the highest was a moment in one of them.
        fun s(minute: Int, watts: Float, peak: Float) = PowerSampleEntity(1_000_000L + minute * 60_000L, watts, peak, 90, 30f, false)
        val ring = PowerRing.of(PowerSession(false, listOf(s(0, 3f, 3f), s(1, 2f, 9.2f), s(2, 2.5f, 3f), s(3, 2.3f, 2.3f)), false))
        assertEquals(9.2f, ring.watts.filterNotNull().max(), 0f)
        assertEquals(1, ring.watts.count { it == 9.2f })
        assertEquals(9.2f, ring.topNear(ring.topAt + 0.005f)!!.watts, 0f)
        assertNull(ring.topNear(ring.topAt + 0.05f))
    }

    @Test fun theFingerIsHeldWhileTheRingGrows() {
        var now by mutableStateOf(ring(1200))
        val picks = mutableListOf<Float?>()
        compose.setContent {
            MyApplicationTheme { PowerDial(ring = now, picked = null, modifier = Modifier.size(300.dp).testTag("dial"), onPick = { picks += it }) }
        }
        val dial = compose.onNodeWithTag("dial")
        dial.performTouchInput { down(Offset(center.x - width * 0.4f, center.y)) }
        compose.waitForIdle()
        assertNotNull(picks.last())
        val first = picks.last()!!
        now = ring(1210)
        compose.waitForIdle()
        dial.performTouchInput { moveTo(Offset(center.x, center.y - height * 0.4f)) }
        compose.waitForIdle()
        assertTrue("moved on: $picks", picks.last()!! > first + 0.1f)
        now = ring(1220)
        compose.waitForIdle()
        dial.performTouchInput { up() }
        compose.waitForIdle()
        assertNull("lifted: $picks", picks.last())
        assertEquals("let go once, at the end: $picks", 1, picks.count { it == null })
    }
}
