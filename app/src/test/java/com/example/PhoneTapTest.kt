package com.example

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.ui.components.PhoneTapArea
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A tap on the home card's phone opens its detail view with the values of now, not of the start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w400dp-h800dp-port-hdpi")
class PhoneTapTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theTapSeesTheNewestValues() {
        var minutes by mutableStateOf(74)
        val opened = mutableListOf<Int>()
        compose.setContent {
            val now = minutes
            PhoneTapArea("open", { opened += now }, Modifier.size(200.dp).testTag("phone"))
        }
        compose.onNodeWithTag("phone").performTouchInput { click() }
        compose.waitForIdle()
        minutes = 75
        compose.waitForIdle()
        compose.onNodeWithTag("phone").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf(74, 75), opened)
    }
}
