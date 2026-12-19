package com.example.diagnostic

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BatterySnapshotTest {
    @Test fun validResultIsTypedStoredRestoredAndRetainedOnFailures() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val saved = BatteryResult(null, 307.35, BatterySource.BATTERY, 12345L)
        BatterySession.record(app, saved)
        assertEquals(saved, BatterySession.latest.value)
        assertTrue(BatterySession.latest.value!!.summary().contains("≈307,35"))
        assertEquals("BATTERY|12345||307.35", java.io.File(app.noBackupFilesDir, "one-shot-battery-result").readText())
        BatterySession.record(app, null)
        BatterySession.record(app, BatteryResult(null, 307.35, BatterySource.HEALTH, 999999L))
        BatterySession.latest.value = null
        BatterySession.restore(app)
        assertEquals(saved, BatterySession.latest.value)
        assertNull(BatteryResult.parse("HEALTH|12345||307.35"))
        assertNull(BatteryResult.parse("BATTERY|0|307|"))
        assertNull(BatteryResult.parse("BATTERY|12345||NaN"))
        val hardware = BatteryResult(307, null, BatterySource.HEALTH, 54321L)
        BatterySession.record(app, hardware)
        BatterySession.latest.value = null
        BatterySession.restore(app)
        assertEquals(hardware, BatterySession.latest.value)
    }
}
