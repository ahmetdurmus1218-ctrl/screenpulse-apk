package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.worker.BatteryStateWorker

/**
 * Enqueues an immediate run of BatteryStateWorker when the cable is plugged in or pulled
 * out, so the battery curve and charge periods start at the real moment.
 *
 * NOTE: ACTION_POWER_CONNECTED / ACTION_POWER_DISCONNECTED are NOT on Android's list of
 * implicit broadcasts exempt from the Android 8+ restrictions, so this manifest receiver
 * only fires on Android 7.x and below. On newer versions the same broadcasts are received
 * by live registrations in MediaNotificationListenerService (whenever Notification Access
 * is on), LockScreenNotificationService and MainActivity.
 */
class PowerConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_POWER_CONNECTED &&
            intent.action != Intent.ACTION_POWER_DISCONNECTED
        ) {
            return
        }
        val request = OneTimeWorkRequestBuilder<BatteryStateWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            "battery_state_immediate",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
