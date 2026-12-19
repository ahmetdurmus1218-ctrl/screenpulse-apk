package com.example.cycle

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

internal data class SamsungEquivalent(val rawHundredths: Int, val readAtMillis: Long) {
    fun valueLabel(): String = NumberFormat.getNumberInstance(TURKISH).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(java.math.BigDecimal.valueOf(rawHundredths.toLong(), 2))
    fun timeLabel(): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, TURKISH)
        .format(Date(readAtMillis))
}

private val TURKISH = Locale.forLanguageTag("tr-TR")

internal object SamsungEquivalentStore {
    private const val FILE = "samsung_equivalent_cycle"
    private const val RAW = "hundredths"
    private const val TIME = "read_at"
    internal fun isSamsung(manufacturer: String = Build.MANUFACTURER) = manufacturer.equals("samsung", true)

    internal fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    internal fun read(context: Context, manufacturer: String = Build.MANUFACTURER): SamsungEquivalent? {
        if (!isSamsung(manufacturer)) return null
        val prefs = preferences(context)
        return validated(prefs.getInt(RAW, 0), prefs.getLong(TIME, 0L))
    }

    /** Only called after the user explicitly initiates and authorizes a successful read. */
    internal fun save(context: Context, raw: Int?, readAtMillis: Long, manufacturer: String = Build.MANUFACTURER): SamsungEquivalent? {
        if (!isSamsung(manufacturer)) return null
        val data = validated(raw, readAtMillis) ?: return null
        if (!preferences(context).edit().putInt(RAW, data.rawHundredths).putLong(TIME, data.readAtMillis).commit()) return null
        return data
    }

    private fun validated(raw: Int?, readAtMillis: Long): SamsungEquivalent? =
        raw?.takeIf { it in 1 until Int.MAX_VALUE && readAtMillis > 0L }?.let { SamsungEquivalent(it, readAtMillis) }
}
