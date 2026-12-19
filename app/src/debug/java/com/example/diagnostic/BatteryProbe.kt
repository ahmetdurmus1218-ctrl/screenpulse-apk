package com.example.diagnostic

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal enum class Stage(val label: String) {
    PAIR("Eşleştirme"), CONNECT("Bağlantı"), READ("Pil verisini okuma")
}

internal sealed interface Diagnostic {
    data class Success(val reading: CycleReading, val source: BatterySource = BatterySource.BATTERY) : Diagnostic
    data class Failed(val at: Stage, val denied: Boolean = false, val timeout: Boolean = false) : Diagnostic
    data object NoData : Diagnostic
}

/** Collect one bounded response. A broken or incomplete stream must never become a measurement. */
internal fun readReport(input: InputStream, source: BatterySource = BatterySource.BATTERY): Diagnostic {
    val buffer = ByteArray(4096)
    val out = ByteArrayOutputStream()
    while (true) {
        val n = input.read(buffer)
        if (n == -1) break
        if (n <= 0 || out.size() + n > 65_536) return Diagnostic.Failed(Stage.READ)
        out.write(buffer, 0, n)
    }
    val parsed = CycleDump.parse(out.toString("UTF-8"))
    if (parsed.ambiguous) return Diagnostic.Failed(Stage.READ)
    val result = if (source == BatterySource.HEALTH) CycleReading(parsed.count, null) else parsed
    return if (result.count == null && result.samsungEstimate == null) Diagnostic.NoData
    else Diagnostic.Success(result, source)
}

/** The Health HAL is only considered after an unambiguous but empty primary report. */
internal fun readOneShot(primary: () -> Diagnostic, health: () -> Diagnostic): Diagnostic {
    val result = primary()
    return if (result == Diagnostic.NoData) health() else result
}

internal fun statusLine(stage: Stage, result: Diagnostic?, active: Stage): String {
    val state = when {
        result is Diagnostic.Failed -> when {
            stage < result.at -> "Tamamlandı"
            stage > result.at -> "Denenmedi"
            result.timeout -> "Zaman aşımı"
            result.denied -> "Erişim reddedildi"
            else -> "Tamamlanamadı"
        }
        result == Diagnostic.NoData && stage == Stage.READ -> "Geçerli sayaç bulunamadı"
        result != null || stage < active -> "Tamamlandı"
        stage == active -> "Sürüyor…"
        else -> "Bekliyor"
    }
    return "${stage.label} · $state"
}
