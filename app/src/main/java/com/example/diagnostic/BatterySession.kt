package com.example.diagnostic

import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import androidx.compose.runtime.mutableStateOf
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal enum class BatterySource(val label: String) {
    BATTERY("Pil raporu"), HEALTH("Android pil donanımı raporu")
}

/** A hardware count and a throughput-derived value are independently labeled. */
internal data class BatteryResult(
    val hardware: Int?,
    val equivalent: Double?,
    val source: BatterySource,
    val readAtMillis: Long,
) {
    fun summary(): String {
        val tr = Locale.forLanguageTag("tr-TR")
        val whenRead = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, tr).format(Date(readAtMillis))
        return listOf(
            "Donanım sayacı · " + (hardware?.toString() ?: "Bildirilmedi"),
            "Samsung eşdeğer döngüsü · " + (equivalent?.let { "≈" + String.format(tr, "%.2f", it) } ?: "Bildirilmedi"),
            "Kayıtlı son okuma · $whenRead · ${source.label}",
        ).joinToString("\n")
    }

    fun asIntent() = Intent().apply {
        hardware?.let { putExtra("cycle.direct", it) }
        equivalent?.let { putExtra("cycle.equivalent", it) }
        putExtra("cycle.source", source.name)
        putExtra("cycle.timestamp", readAtMillis)
    }

    internal fun serialize(): String = "${source.name}|$readAtMillis|${hardware ?: ""}|${equivalent ?: ""}"

    companion object {
        fun fromIntent(data: Intent?): BatteryResult? = validated(
            data?.getIntExtra("cycle.direct", 0)?.takeIf { it != 0 },
            data?.getDoubleExtra("cycle.equivalent", 0.0)?.takeIf { it != 0.0 },
            data?.getStringExtra("cycle.source"),
            data?.getLongExtra("cycle.timestamp", 0L) ?: 0L,
        )

        fun parse(text: String): BatteryResult? {
            val fields = text.split('|')
            if (fields.size != 4) return null
            val hardware = fields[2].takeIf(String::isNotEmpty)?.let { it.toIntOrNull() ?: return null }
            val equivalent = fields[3].takeIf(String::isNotEmpty)?.let { it.toDoubleOrNull() ?: return null }
            return validated(hardware, equivalent, fields[0], fields[1].toLongOrNull() ?: 0L)
        }

        private fun validated(hardware: Int?, equivalent: Double?, sourceName: String?, millis: Long): BatteryResult? {
            val source = BatterySource.entries.firstOrNull { it.name == sourceName } ?: return null
            if (millis <= 0 || (hardware == null && equivalent == null)) return null
            if (hardware != null && hardware !in 1 until Int.MAX_VALUE) return null
            if (equivalent != null && (source == BatterySource.HEALTH || equivalent !in 0.01..<Int.MAX_VALUE / 100.0)) return null
            return BatteryResult(hardware, equivalent, source, millis)
        }
    }
}

/** No backup or device transfer; the sole file stores a validated result and its read time only. */
internal object BatterySession {
    val latest = mutableStateOf<BatteryResult?>(null)
    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "one-shot-battery-result"))

    fun restore(context: Context) {
        latest.value = runCatching {
            file(context).openRead().use { input ->
                val buffer = ByteArray(129)
                var size = 0
                while (size < buffer.size) {
                    val n = input.read(buffer, size, buffer.size - size)
                    if (n < 0) break
                    if (n == 0) return@use null
                    size += n
                }
                if (size > 128) null else BatteryResult.parse(String(buffer, 0, size, Charsets.UTF_8))
            }
        }.getOrNull()
    }

    fun record(context: Context, result: BatteryResult?) {
        val value = result?.let { BatteryResult.parse(it.serialize()) } ?: return
        val target = file(context)
        val stream = runCatching { target.startWrite() }.getOrNull() ?: return
        try {
            stream.write(value.serialize().toByteArray(Charsets.UTF_8))
            target.finishWrite(stream)
            latest.value = value
        } catch (_: Exception) {
            target.failWrite(stream)
        }
    }
}
