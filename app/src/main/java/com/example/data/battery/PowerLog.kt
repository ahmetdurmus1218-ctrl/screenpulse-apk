package com.example.data.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import com.example.ScreenPulseApplication
import com.example.data.database.PowerSampleEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the battery's power for the Analytics page. Fed by every [PowerMeter.read]; [start] sees
 *  to it that there is one often enough while the app's process is alive. */
object PowerLog {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val steps = PowerSteps()
    private var charge: Job? = null
    private const val READ_MS = 5_000L
    private const val READ_FULL_MS = 60_000L

    internal fun add(app: Context, reading: PowerReading, temperature: Float) {
        val repository = (app as? ScreenPulseApplication)?.repository ?: return
        val level = reading.percent ?: return
        val charging = reading.fromCharger
        val still = reading.state == PowerReading.State.FULL || reading.state == PowerReading.State.NOT_CHARGING
        val watts = reading.watts ?: if (still) 0f else return
        // Asleep, a phone only answers when something woke it: that isn't what it uses meanwhile.
        if (!charging && !screenOn(app)) return
        val now = PowerSampleEntity(System.currentTimeMillis(), watts, watts, level, temperature, charging)
        val samples = synchronized(steps) { steps.add(now) }
        if (samples.isNotEmpty()) scope.launch { runCatching { samples.forEach { repository.savePowerSample(it) } } }
    }

    private fun screenOn(app: Context) = (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

    /** On the charger a reading every few seconds, also with the screen off (as far as the phone
     *  lets the process run: every battery message wakes it too). On battery only the messages. */
    fun start(app: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                if (!plugged) { charge?.cancel(); charge = null }
                if (!plugged && !screenOn(app)) return
                if (plugged && charge?.isActive != true) charge = scope.launch {
                    while (true) {
                        val full = runCatching { PowerMeter.read(app).state == PowerReading.State.FULL }.getOrDefault(false)
                        delay(if (full) READ_FULL_MS else READ_MS)
                    }
                } else scope.launch { runCatching { PowerMeter.read(app) } }
            }
        }
        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else app.registerReceiver(receiver, filter)
        } catch (_: Throwable) {
            // Then only the widgets' and the open pages' own readings are kept.
        }
    }
}
