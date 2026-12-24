package com.example.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.PowerSampleEntity
import com.example.data.database.ScreenPulseDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The update must keep the installed app's history: a version 3 database opened by this version. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class PowerSamplesMigrationTest {
    @Test fun theHistorySurvivesTheUpdate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = System.currentTimeMillis()
        context.openOrCreateDatabase("screenpulse_database", Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TABLE `usage_history` (`date` TEXT NOT NULL, `screenOnTimeMs` INTEGER NOT NULL, `screenOffTimeMs` INTEGER NOT NULL, `batteryUsedPct` INTEGER NOT NULL, `totalTimeSinceChargeMs` INTEGER NOT NULL, PRIMARY KEY(`date`))")
            db.execSQL("CREATE TABLE `battery_logs` (`timestamp` INTEGER NOT NULL, `batteryLevel` INTEGER NOT NULL, `isCharging` INTEGER NOT NULL, PRIMARY KEY(`timestamp`))")
            db.execSQL("CREATE TABLE `background_media_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `packageName` TEXT NOT NULL, `startTime` INTEGER NOT NULL, `endTime` INTEGER)")
            db.execSQL("CREATE TABLE `discharge_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startTime` INTEGER NOT NULL, `startLevel` INTEGER NOT NULL, `endTime` INTEGER, `endLevel` INTEGER, `screenOnMs` INTEGER NOT NULL, `screenOffMs` INTEGER NOT NULL)")
            db.execSQL("INSERT INTO battery_logs VALUES ($now, 77, 0)")
            db.version = 3
        }
        val dao = ScreenPulseDatabase.getDatabase(context).usageDao()
        assertEquals(77, dao.getLatestBatteryLog()!!.batteryLevel)
        dao.insertPowerSample(PowerSampleEntity(now, 30.6f, 61f, 54, 34.2f, true))
        dao.insertPowerSample(PowerSampleEntity(now - 1000, 3.9f, 4f, 53, 31f, false))
        dao.deleteOldPowerSamples(now - 500)
        assertEquals(listOf(PowerSampleEntity(now, 30.6f, 61f, 54, 34.2f, true)), dao.getPowerSamples(0))
    }
}
