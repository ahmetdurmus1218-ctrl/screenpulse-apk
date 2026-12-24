package com.example

import android.app.Application
import com.example.data.database.ScreenPulseDatabase
import com.example.data.datastore.SettingsManager
import com.example.data.repository.UsageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ScreenPulseApplication : Application() {

    lateinit var repository: UsageRepository
        private set

    lateinit var settingsManager: SettingsManager
        private set

    override fun onCreate() {
        super.onCreate()
        com.example.i18n.L10n.init(this)

        // Register crash logger FIRST, before anything else can throw. Debug builds only: it
        // writes to the public Downloads folder; Play shows release crashes in its console.
        if (BuildConfig.DEBUG) {
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler(CrashLogger(this, previousHandler))
        }

        val database = ScreenPulseDatabase.getDatabase(this)
        settingsManager = SettingsManager(this)
        repository = UsageRepository(this, database.usageDao(), settingsManager)

        schedulePeriodicBatteryStateCheck()
        reapplyLockScreenNotificationMode()
        refreshWidgetsWithTheScreen()
        com.example.data.battery.PowerLog.start(this)
    }

    /** While the process is alive: the widgets are current the moment the screen comes on, and
     *  every minute it stays on (TIME_TICK only comes then). WidgetTickReceiver covers the rest. */
    private fun refreshWidgetsWithTheScreen() {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                val minAge = if (intent.action == android.content.Intent.ACTION_TIME_TICK) 20_000L else 2_000L
                kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.widget.ScreenPulseWidgetProvider.refreshAll(this@ScreenPulseApplication, minAge)
                }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
            addAction(android.content.Intent.ACTION_TIME_TICK)
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
        } catch (_: Throwable) {
            // The alarm and the worker still refresh them.
        }
    }

    private fun reapplyLockScreenNotificationMode() {
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val mode = settingsManager.lockScreenNotificationMode.first()
                if (mode != "off") {
                    com.example.notification.LockScreenNotificationController.applyMode(this@ScreenPulseApplication, mode)
                }
            } catch (_: Throwable) {
                // Non-critical — worst case the person re-toggles it from the app.
            }
        }
    }

    private fun schedulePeriodicBatteryStateCheck() {
        val request = androidx.work.PeriodicWorkRequestBuilder<com.example.worker.BatteryStateWorker>(
            15, java.util.concurrent.TimeUnit.MINUTES
        ).build()

        androidx.work.WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "battery_state_check",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
