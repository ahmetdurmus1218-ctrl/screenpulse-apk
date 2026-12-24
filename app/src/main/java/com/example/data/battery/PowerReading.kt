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
 *  number that can only be microamps before. [factor]: what this phone's current has to be
 *  multiplied by, measured by [PowerCalibrator]. */
internal fun powerReading(rawCurrent: Int, microamps: Boolean, milliVolts: Int, plugged: Boolean, status: Int, percent: Int?, factor: Float = 1f): PowerReading {
    val idle = plugged && status != BatteryManager.BATTERY_STATUS_CHARGING && status != BatteryManager.BATTERY_STATUS_DISCHARGING
    val size = abs(rawCurrent.toLong())
    val micro = microamps || size > MICROAMPS_FROM
    val told = when {
        rawCurrent == Int.MIN_VALUE || rawCurrent == 0 -> null // "not supported"
        micro -> size / 1_000_000f
        idle -> null // a few thousand: a trickle in microamps or a lot in milliamps, can't tell
        else -> size / 1_000f
    }
    val amps = told?.times(factor)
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

/** Reads the battery's power now, and learns on the way how much of it this phone tells. */
object PowerMeter {
    private const val PREFS = "power_meter"
    private const val KEY_MICROAMPS = "microamps"
    @Volatile private var microamps: Boolean? = null
    private var designMah: Float? = null
    private var designRead = false
    private var calibrator: PowerCalibrator? = null
    private var calibratorKey = ""
    private var factor = 1f
    private var measured = false

    /** The battery's capacity in the phone's own power profile (not in the public API: may be missing). */
    private fun design(context: Context): Float? {
        if (!designRead) {
            designRead = true
            designMah = runCatching {
                val profile = Class.forName("com.android.internal.os.PowerProfile")
                val it = profile.getConstructor(Context::class.java).newInstance(context)
                (profile.getMethod("getBatteryCapacity").invoke(it) as Double).toFloat()
            }.getOrNull()?.takeIf { it in 1_500f..30_000f }
        }
        return designMah
    }

    /** The phone's own numbers, untouched, for the test build's line on the Widgets page: watts
     *  that look wrong on a phone can only be judged from these. max_charging_*: what the charger
     *  offers, sent with the battery broadcast though not in the public API. */
    fun raw(context: Context): String {
        val app = context.applicationContext
        val b = batteryBroadcast(app)
        val m = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        fun property(id: Int) = runCatching { m.getIntProperty(id) }.getOrDefault(Int.MIN_VALUE).let { if (it == Int.MIN_VALUE) "yok" else "$it" }
        fun extra(key: String) = b?.getIntExtra(key, -1) ?: -1
        val (now, known) = synchronized(this) { factor to measured }
        return "akım ${property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)} · ortalama ${property(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)}\n" +
            "gerilim ${extra(BatteryManager.EXTRA_VOLTAGE)} · sayaç ${property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)}\n" +
            "adaptör ${extra("max_charging_voltage")} / ${extra("max_charging_current")}\n" +
            "pil %${extra(BatteryManager.EXTRA_LEVEL)} · durum ${extra(BatteryManager.EXTRA_STATUS)} · fiş ${extra(BatteryManager.EXTRA_PLUGGED)}\n" +
            "kapasite ${synchronized(this) { design(app) } ?: "yok"} · çarpan ${"%.2f".format(java.util.Locale.ROOT, now)} ${if (known) "(ölçüldü)" else "(ölçülüyor)"}"
    }

    @Synchronized
    fun read(context: Context): PowerReading {
        val app = context.applicationContext
        val battery = batteryBroadcast(app)
        val manager = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        fun property(id: Int) = try { manager.getIntProperty(id) } catch (_: Throwable) { Int.MIN_VALUE }
        val raw = property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val known = microamps ?: prefs.getBoolean(KEY_MICROAMPS, false).also { microamps = it }
        if (!known && raw != Int.MIN_VALUE && abs(raw.toLong()) > MICROAMPS_FROM) {
            microamps = true
            prefs.edit().putBoolean(KEY_MICROAMPS, true).apply()
        }
        val sample = battery.toCycleSample()
        fun reading(factor: Float) = powerReading(
            rawCurrent = raw,
            microamps = microamps == true,
            milliVolts = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0,
            plugged = sample.plugged == true,
            status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1,
            percent = sample.level,
            factor = factor
        )
        val told = reading(1f)
        val counter = property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).takeIf { it > 0 }?.let { it / 1000f }
        calibrate(app, prefs, told, sample.level, counter, battery?.getIntExtra("max_charging_voltage", 0) ?: 0)
        val result = if (factor == 1f) told else reading(factor)
        PowerLog.add(app, result, (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f, counter, design(app))
        return result
    }

    /** Charging and battery use each have a factor of their own, and so has each kind of charger:
     *  a plain 5 V one goes round the charge pump. The last one measured counts until the next. */
    private fun calibrate(app: Context, prefs: android.content.SharedPreferences, told: PowerReading, level: Int?, counterMah: Float?, chargerMicroVolts: Int) {
        val key = when (told.state) {
            PowerReading.State.BATTERY -> "factor_out"
            PowerReading.State.CHARGING, PowerReading.State.FAST, PowerReading.State.SUPER_FAST -> "factor_in_${chargerMicroVolts / 1_000_000}"
            else -> { calibrator = null; calibratorKey = ""; return }
        }
        val design = design(app)
        if (key != calibratorKey) {
            calibratorKey = key
            calibrator = PowerCalibrator(design)
            measured = false
            // Never measured yet: only the certain part, a counter that holds one of two cells.
            factor = prefs.getFloat(key, 0f).takeIf { it > 0f }?.let(PowerCalibrator::settle) ?: PowerCalibrator.cells(design, counterMah, level)
        }
        val amps = told.amps ?: return
        val found = calibrator?.add(PowerCalibrator.Sample(android.os.SystemClock.elapsedRealtime(), level, counterMah, amps)) ?: return
        if (abs(found - factor) > 0.02f || !measured) prefs.edit().putFloat(key, found).apply()
        factor = found
        measured = true
    }
}
