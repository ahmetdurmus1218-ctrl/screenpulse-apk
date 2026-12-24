package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Keeps the widgets' screen-on time current without the lock-screen notification: an inexact
 * alarm about once a minute. It never wakes the phone: with the screen off it waits, and
 * Android delivers it when the screen comes on. Set with every widget update, so a reboot or an
 * app update brings it back; it stops itself once no widget is left.
 */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (!ScreenPulseWidgetProvider.hasWidgets(app)) {
            cancel(app)
            return
        }
        val screenOn = (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
        if (!screenOn) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScreenPulseWidgetProvider.refreshAll(app, minAgeMs = 20_000L)
            } finally {
                try { pending.finish() } catch (_: Throwable) {}
            }
        }
    }

    companion object {
        private const val INTERVAL_MS = 60_000L

        private fun intent(context: Context) = PendingIntent.getBroadcast(
            context, 0, Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun schedule(context: Context) {
            try {
                (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setInexactRepeating(
                    AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + INTERVAL_MS, INTERVAL_MS, intent(context)
                )
            } catch (_: Throwable) {
                // The 15-minute worker still refreshes the widgets.
            }
        }

        private fun cancel(context: Context) {
            try {
                (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(intent(context))
            } catch (_: Throwable) {
            }
        }
    }
}
