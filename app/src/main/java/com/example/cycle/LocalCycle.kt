package com.example.cycle

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants

internal data class CycleReading(val value: Int?, val state: String)

internal object LocalCycle {
    private val paths = listOf(
        "/sys/class/power_supply/battery/cycle_count",
        "/sys/class/power_supply/bms/cycle_count",
    )

    // No permission change, privileged read, directory scan, manufacturer inference, or network.
    fun read(): CycleReading {
        var denied = false
        for (name in paths) {
            try {
                val fd = Os.open(name, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0)
                val payload = try {
                    val bytes = ByteArray(33)
                    val len = Os.read(fd, bytes, 0, bytes.size)
                    if (len in 1..32) String(bytes, 0, len, Charsets.US_ASCII) else ""
                } finally { Os.close(fd) }
                positiveCount(payload)?.let { return CycleReading(it, "Var ($name)") }
            } catch (e: ErrnoException) {
                denied = denied || e.errno == OsConstants.EACCES || e.errno == OsConstants.EPERM
            } catch (_: SecurityException) { denied = true }
            catch (_: java.io.IOException) { /* No reliable value. */ }
        }
        return CycleReading(null, if (denied) "Erişim reddedildi" else "Yok / geçerli sayaç gelmedi")
    }
}

internal fun positiveCount(value: String?): Int? =
    value?.trim()?.toIntOrNull()?.takeIf { it in 1 until Int.MAX_VALUE }
