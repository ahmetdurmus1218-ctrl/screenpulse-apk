package com.example.cycle

import android.os.Process
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Shizuku owns authorization. This one-shot AIDL exposes no input and no command transport. */
class CycleUserService : ICycleService.Stub() {
    private val used = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun destroy() { kotlin.system.exitProcess(0) }

    override fun readBattery(): String {
        // Refuse to run with root; restrict this test to the phone owner's authorized adb shell.
        if (Process.myUid() != 2000) return "UID"
        if (!used.compareAndSet(false, true)) return "USED"
        val process = try { ProcessBuilder("/system/bin/dumpsys", "battery").redirectErrorStream(true).start() }
            catch (_: Exception) { return "ERROR" }
        val task = FutureTask {
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buf = CharArray(16_385)
                var count = 0
                while (count < buf.size) {
                    val n = reader.read(buf, count, buf.size - count)
                    if (n < 0) break
                    if (n == 0) continue
                    count += n
                }
                if (count >= buf.size) "ERROR" else BatteryDump.parse(String(buf, 0, count))
            }
        }
        Thread(task, "screenpulse-battery-read").apply { isDaemon = true; start() }
        return try { task.get(8, TimeUnit.SECONDS) }
        catch (_: TimeoutException) { "TIMEOUT" }
        catch (_: Exception) { "ERROR" }
        finally { process.destroyForcibly(); task.cancel(true) }
    }
}

internal object BatteryDump {
    private val direct = Regex("""(?im)^\s*(?:battery\s+cycle\s+count|cycle\s+count|cycle_count|mBatteryCycleCount)\s*[:=]\s*(\d+)\s*$""")
    private val saved = Regex("""(?im)^\s*mSavedBatteryUsage\s*[:=]\s*(?:(\d+)|\[(\d+)\])\s*$""")
    fun parse(dump: String): String {
        if (Regex("""(?i)permission denial|permission denied|securityexception""").containsMatchIn(dump)) return "DENIED"
        fun value(pattern: Regex) = pattern.findAll(dump).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let(::positiveCount)
        }.toSet().singleOrNull()
        return "DATA:${value(direct) ?: ""}:${value(saved) ?: ""}"
    }
}
