package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Each Watt widget keeps the look it was added with. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36], application = android.app.Application::class)
class PowerLooksTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun look(id: Int, chosen: PowerLook) = PowerLooks.of(context, id, chosen)

    @Test fun aLaterChoiceIsForTheNextWidget() {
        assertEquals(PowerLook.RING, look(1, PowerLook.RING))
        assertEquals(PowerLook.RING, look(1, PowerLook.BOLT))
        assertEquals(PowerLook.BOLT, look(2, PowerLook.BOLT))
        PowerLooks.set(context, 2, PowerLook.WAVE) // the launcher's answer came later
        assertEquals(PowerLook.WAVE, look(2, PowerLook.FILL)); assertEquals(PowerLook.RING, look(1, PowerLook.FILL))
    }

    @Test fun widgetsFromBeforeTheUpdateKeepWhatTheyShow() {
        PowerLooks.settle(context, listOf(5, 6), PowerLook.FILL)
        assertEquals(PowerLook.FILL, look(5, PowerLook.RING)); assertEquals(PowerLook.FILL, look(6, PowerLook.WAVE))
    }

    @Test fun aRemovedWidgetsIdStartsAfresh() {
        look(7, PowerLook.WAVE); look(8, PowerLook.WAVE); look(9, PowerLook.WAVE)
        PowerLooks.forget(context, listOf(7))
        assertEquals(PowerLook.BOLT, look(7, PowerLook.BOLT))
        PowerLooks.settle(context, emptyList(), PowerLook.RING) // the system didn't say: nothing is lost
        assertEquals(PowerLook.WAVE, look(8, PowerLook.RING))
        PowerLooks.settle(context, listOf(7, 8), PowerLook.RING)
        assertEquals(PowerLook.BOLT, look(7, PowerLook.RING)); assertEquals(PowerLook.RING, look(9, PowerLook.RING))
    }

    @Test fun theLauncherCanWriteTheNewWidgetsId() {
        val sent = PowerLook.entries.map { WidgetPinnedReceiver.callback(context, it) }
        assertEquals(PowerLook.entries.size, sent.map { shadowOf(it).requestCode }.toSet().size)
        sent[2].send(context, 0, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42))
        val got = shadowOf(context).broadcastIntents.last()
        assertEquals(42, got.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)); assertEquals("bolt", got.getStringExtra("look"))
        assertTrue(got.component!!.className.endsWith("WidgetPinnedReceiver"))
    }
}
