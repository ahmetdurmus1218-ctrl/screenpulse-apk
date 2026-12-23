package com.example.data.battery

import android.content.Context
import android.os.BatteryManager
import kotlin.math.abs

/**
 * What goes into the battery (charging) or out of it (on battery) right now. Android gives the
 * battery's current and voltage, not the charger's: a 90 W charger shows less here.
 * null = the phone doesn't say; nothing is made up for it.
 */
data class PowerReading(val state: State, val watts: Float?, val amps: Float?, val volts: Float?, val percent: Int?) {
    enum class State { BATTERY, CHARGING, FAST, SUPER_FAST, FULL, NOT_CHARGING }

    /** On the charger's side: "charging power", not "power use". */
    val fromCharger: Boolean get() = state != State.BATTERY
}

/** From here on a charge is called fast / super fast (the app's own limits, watts into the battery). */
internal const val FAST_WATTS = 10f
internal const val SUPER_FAST_WATTS = 25f

/** Android says microamps, some phones send milliamps. No phone charges with 30 A, so a bigger
 *  number can only be microamps. */
internal const val MICROAMPS_FROM = 30_000

/** [rawCurrent]: BATTERY_PROPERTY_CURRENT_NOW, whose sign means different things on different
 *  phones, so the direction comes from [plugged] and [status]. [microamps]: this phone has sent a
 *  number that can only be microamps before. */
internal fun powerReading(rawCurrent: Int, microamps: Boolean, milliVolts: Int, plugged: Boolean, status: Int, percent: Int?): PowerReading {
    val idle = plugged && status != BatteryManager.BATTERY_STATUS_CHARGING && status != BatteryManager.BATTERY_STATUS_DISCHARGING
    val size = abs(rawCurrent.toLong())
    val micro = microamps || size > MICROAMPS_FROM
    val amps = when {
        rawCurrent == Int.MIN_VALUE || rawCurrent == 0 -> null // "not supported"
        micro -> size / 1_000_000f
        idle -> null // a few thousand: a trickle in microamps or a lot in milliamps, can't tell
        else -> size / 1_000f
    }
    val volts = (milliVolts / 1000f).takeIf { it in 2f..25f }
    val watts = if (amps != null && volts != null) (amps * volts).takeIf { it < 300f } else null
    val state = when {
        !plugged || status == BatteryManager.BATTERY_STATUS_DISCHARGING -> PowerReading.State.BATTERY
        status == BatteryManager.BATTERY_STATUS_FULL -> PowerReading.State.FULL
        idle -> PowerReading.State.NOT_CHARGING
        (watts ?: 0f) >= SUPER_FAST_WATTS -> PowerReading.State.SUPER_FAST
        (watts ?: 0f) >= FAST_WATTS -> PowerReading.State.FAST
        else -> PowerReading.State.CHARGING
    }
    return PowerReading(state, watts, amps.takeIf { watts != null }, volts, percent)
}

/** Reads the battery's power now. Cheap: two calls to the system, nothing is stored but the unit. */
object PowerMeter {
    private const val PREFS = "power_meter"
    private const val KEY_MICROAMPS = "microamps"
    @Volatile private var microamps: Boolean? = null

    /** The phone's own numbers, untouched, for the test build's line on the Widgets page: watts
     *  that look wrong on a phone can only be judged from these. max_charging_*: what the charger
     *  offers, sent with the battery broadcast though not in the public API. */
    fun raw(context: Context): String {
        val app = context.applicationContext
        val b = batteryBroadcast(app)
        val m = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        fun property(id: Int) = runCatching { m.getIntProperty(id) }.getOrDefault(Int.MIN_VALUE).let { if (it == Int.MIN_VALUE) "yok" else "$it" }
        fun extra(key: String) = b?.getIntExtra(key, -1) ?: -1
        return "akım ${property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)} · ortalama ${property(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)}\n" +
            "gerilim ${extra(BatteryManager.EXTRA_VOLTAGE)} · sayaç ${property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)}\n" +
            "adaptör ${extra("max_charging_voltage")} / ${extra("max_charging_current")}\n" +
            "pil %${extra(BatteryManager.EXTRA_LEVEL)} · durum ${extra(BatteryManager.EXTRA_STATUS)} · fiş ${extra(BatteryManager.EXTRA_PLUGGED)}"
    }

    fun read(context: Context): PowerReading {
        val app = context.applicationContext
        val battery = batteryBroadcast(app)
        val raw = try {
            (app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        } catch (_: Throwable) {
            Int.MIN_VALUE
        }
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val known = microamps ?: prefs.getBoolean(KEY_MICROAMPS, false).also { microamps = it }
        if (!known && raw != Int.MIN_VALUE && abs(raw.toLong()) > MICROAMPS_FROM) {
            microamps = true
            prefs.edit().putBoolean(KEY_MICROAMPS, true).apply()
        }
        val sample = battery.toCycleSample()
        return powerReading(
            rawCurrent = raw,
            microamps = microamps == true,
            milliVolts = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0,
            plugged = sample.plugged == true,
            status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1,
            percent = sample.level
        )
    }
}
