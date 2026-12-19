package com.example.data.battery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock

internal fun batteryBroadcast(context: Context): Intent? =
    context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

internal fun Intent?.toCycleSample(): ChargeSample {
    val level = this?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = this?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val plug = this?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
    return ChargeSample(batteryPercent(level, scale), plug.takeIf { it >= 0 }?.let { it > 0 },
        SystemClock.elapsedRealtime(), System.currentTimeMillis())
}
