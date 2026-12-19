package com.example.cycle

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class SamsungEquivalentStoreTest {
    @Test fun lastGoodReadIsKeptAndNonSamsungIsNotUsed() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNull(SamsungEquivalentStore.read(context, "samsung"))
        val saved = SamsungEquivalentStore.save(context, 30735, 12345L, "samsung")
        assertEquals(SamsungEquivalent(30735, 12345L), saved)
        assertEquals("307,35", saved?.valueLabel())
        assertNull(SamsungEquivalentStore.save(context, null, 54321L, "samsung"))
        assertNull(SamsungEquivalentStore.save(context, Int.MAX_VALUE, 54321L, "samsung"))
        assertEquals(saved, SamsungEquivalentStore.read(context, "samsung"))
        assertNull(SamsungEquivalentStore.read(context, "vivo"))
        assertNull(SamsungEquivalentStore.save(context, 42, 54321L, "vivo"))
        assertEquals(saved, SamsungEquivalentStore.read(context, "samsung"))
    }
}
