package com.example.data.battery

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Reads Samsung's own battery counters from its diagnostic report: in the Phone app,
 * *#9900# > "Run dumpstate/logcat" > "Copy to sdcard" writes dumpState_<model>_*.log (sometimes
 * zipped) into the "log" folder of internal storage. Inside, the battery section has lines like
 * "mSavedBatteryUsage : 25340" or "mSavedBatteryUsage: [25340]" (charge used, in hundredths of a
 * cycle: 25340 = 253.40 cycles) and "mSavedBatteryAsoc" (health %). Some builds write
 * "mSavedBatteryUsages". Formats from public descriptions (Battery-Plus and CycleCount READMEs,
 * valley4techs); written here from those descriptions, no code copied. Plain Kotlin, unit-tested.
 */
object SamsungLog {
    data class Reading(val usageHundredths: Long, val healthPercent: Int?) {
        /** Whole cycles, as the tile shows them. */
        val cycles: Int get() = (usageHundredths / 100).toInt()
    }

    private val USAGE = Regex("""mSavedBatteryUsages?\s*[:=]\s*\[?\s*(\d{1,9})""")
    private val ASOC = Regex("""mSavedBatteryAsoc\s*[:=]\s*\[?\s*(\d{1,3})""")

    /** Looks like one of Samsung's report files (not the board log, which has no battery section). */
    fun isReportName(name: String): Boolean {
        val n = name.lowercase()
        return n.startsWith("dumpstate") && !n.startsWith("dumpstate_board") &&
            (n.endsWith(".log") || n.endsWith(".txt") || n.endsWith(".zip") || n.endsWith(".gz"))
    }

    /**
     * The counters from the report's lines, or null when the report has none.
     * If a value appears more than once (the report can hold the battery section twice), the
     * largest usage is taken: the counter only grows, so the largest is the newest.
     */
    fun parseLines(lines: Sequence<String>): Reading? {
        var usage = -1L
        var asoc: Int? = null
        for (line in lines) {
            if (!line.contains("mSavedBattery")) continue
            USAGE.find(line)?.groupValues?.get(1)?.toLongOrNull()?.let { if (it > usage) usage = it }
            ASOC.find(line)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..100 }?.let { asoc = it }
        }
        if (BatteryCycles.plausible((usage / 100).toInt().takeIf { usage > 0 }) == null) return null
        return Reading(usage, asoc)
    }

    /** Reads a report file of any of Samsung's shapes: plain text, .gz, or .zip with the report inside. */
    fun parse(input: InputStream, name: String): Reading? {
        val n = name.lowercase()
        return when {
            n.endsWith(".gz") -> parseText(GZIPInputStream(input))
            n.endsWith(".zip") -> {
                val zip = ZipInputStream(input)
                var found: Reading? = null
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val inner = entry.name.substringAfterLast('/')
                    if (!inner.lowercase().startsWith("dumpstate") && !inner.lowercase().endsWith(".txt")) continue
                    val r = parseText(zip, closeStream = false)
                    if (r != null && (found == null || r.usageHundredths > found.usageHundredths)) found = r
                }
                found
            }
            else -> parseText(input)
        }
    }

    private fun parseText(input: InputStream, closeStream: Boolean = true): Reading? {
        // Latin-1 never fails on odd bytes; the lines we need are plain ASCII.
        val reader = BufferedReader(InputStreamReader(input, Charsets.ISO_8859_1), 64 * 1024)
        return try {
            parseLines(generateSequence { reader.readLine() })
        } finally {
            if (closeStream) reader.close()
        }
    }

    /** Newest report first. [files] are (name, lastModifiedMillis). */
    fun <T> newestReports(files: List<T>, name: (T) -> String, modified: (T) -> Long): List<T> =
        files.filter { isReportName(name(it)) }.sortedByDescending(modified)
}
