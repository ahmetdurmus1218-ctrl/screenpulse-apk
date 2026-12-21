package com.example.notification

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

private const val PERIODIC_WORK_NAME = "lock_screen_notification_periodic"

object LockScreenNotificationController {

    /** "off" | "continuous" | "periodic" */
    fun applyMode(context: Context, mode: String) {
        val workManager = WorkManager.getInstance(context)

        // Set up whichever mode is active. The service is only stopped when leaving "continuous":
        // stopping it and starting it again right away (the app, its view model and the boot
        // receiver all call this at start) could stop a start that hadn't reached
        // startForeground() yet, and Android then kills the app with
        // ForegroundServiceDidNotStartInTimeException (seen in Play, build 2.1).
        workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
        if (mode != "continuous") {
            context.stopService(Intent(context, LockScreenNotificationService::class.java))
        }

        when (mode) {
            "continuous" -> {
                try {
                    androidx.core.content.ContextCompat.startForegroundService(
                        context, Intent(context, LockScreenNotificationService::class.java)
                    )
                } catch (_: IllegalStateException) {
                    // Android 12+ refuses a foreground start from the background
                    // (ForegroundServiceStartNotAllowedException); the next app start retries.
                }
            }
            "periodic" -> {
                val request = PeriodicWorkRequestBuilder<LockScreenNotificationWorker>(
                    15, TimeUnit.MINUTES
                ).build()
                workManager.enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.REPLACE,
                    request
                )
            }
            else -> {
                NotificationManagerCompat.from(context).cancel(NotificationHelper.NOTIFICATION_ID)
            }
        }
    }
}
