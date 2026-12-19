package com.example.diagnostic

import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import java.util.Locale

/** Only the current foreground diagnostic may supply these two numbers.
 * No preferences, backup, automatic refresh or cross-installation data. */
internal data class BatteryResult(val hardware: Int?, val equivalent: Double?) {
    fun summary() = listOf(
        "Donanım sayacı · " + (hardware?.toString() ?: "Bildirilmedi"),
        "Samsung eşdeğer döngüsü · " + (equivalent?.let {
            "≈" + String.format(Locale.forLanguageTag("tr-TR"), "%.2f", it)
        } ?: "Bildirilmedi")
    ).joinToString("\n")

    fun asIntent() = Intent().apply {
        hardware?.let { putExtra("cycle.direct", it) }
        equivalent?.let { putExtra("cycle.equivalent", it) }
    }

    companion object {
        fun fromIntent(data: Intent?): BatteryResult? {
            val hardware = data?.getIntExtra("cycle.direct", 0)?.takeIf { it in 1 until Int.MAX_VALUE }
            val equivalent = data?.getDoubleExtra("cycle.equivalent", 0.0)
                ?.takeIf { it >= 0.01 && it < Int.MAX_VALUE / 100.0 }
            return if (hardware == null && equivalent == null) null else BatteryResult(hardware, equivalent)
        }
    }
}

internal object BatterySession {
    val latest = mutableStateOf<BatteryResult?>(null)
}
