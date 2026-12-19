package com.example.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Line shapes from public descriptions of Samsung's *#9900# report (Battery-Plus README:
 * "mSavedBatteryUsage : 25340"; CycleCount README: "mSavedBatteryUsages", 33248 -> 332.48;
 * a Medium write-up: mSavedBatteryUsage 25206, mSavedBatteryAsoc 99). The surrounding text is
 * made up: no real report with personal data is used.
 */
class SamsungLogTest {
    private val report = """
        ------ DUMPSYS (/system/bin/dumpsys) ------
        DUMP OF SERVICE battery:
        Current Battery Service state:
          AC powered: false
          level: 43
          mSavedBatteryAsoc : 92
          mSavedBatteryUsage : 25340
          mSavedBatteryMaxTemp : 455
        ------ 0.012s was the duration of 'DUMPSYS' ------
    """.trimIndent()

    private fun bytes(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    @Test fun spaceBeforeColonFormat() {
        val r = SamsungLog.parse(ByteArrayInputStream(bytes(report)), "dumpState_SM-S921B_202612191602.log")!!
        assertEquals(25340L, r.usageHundredths)
        assertEquals(253, r.cycles)
        assertEquals(92, r.healthPercent)
    }

    @Test fun bracketFormatAndPluralName() {
        assertEquals(252, SamsungLog.parseLines(sequenceOf("  mSavedBatteryUsage: [25206]", "  mSavedBatteryAsoc: [99]"))!!.cycles)
        assertEquals(332, SamsungLog.parseLines(sequenceOf("mSavedBatteryUsages: 33248"))!!.cycles)
        assertEquals(332, SamsungLog.parseLines(sequenceOf("mSavedBatteryUsage=33248"))!!.cycles)
    }

    @Test fun repeatedSectionTakesTheLargestUsage() {
        val r = SamsungLog.parseLines(sequenceOf("mSavedBatteryUsage : 25100", "x", "mSavedBatteryUsage : 25340"))!!
        assertEquals(25340L, r.usageHundredths)
    }

    @Test fun noCounterOrZeroIsNothing() {
        assertNull(SamsungLog.parseLines(sequenceOf("level: 43", "mSavedBatteryAsoc : 92")))
        assertNull(SamsungLog.parseLines(sequenceOf("mSavedBatteryUsage : 0")))
        assertNull(SamsungLog.parseLines(sequenceOf("mSavedBatteryUsage : 50"))) // under one cycle
    }

    @Test fun gzipReport() {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes(report)) }
        assertEquals(253, SamsungLog.parse(ByteArrayInputStream(out.toByteArray()), "dumpState_X.log.gz")!!.cycles)
    }

    @Test fun zippedReport() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("FS/data/misc/x.bin")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
            z.putNextEntry(ZipEntry("dumpstate.txt")); z.write(bytes(report)); z.closeEntry()
        }
        assertEquals(253, SamsungLog.parse(ByteArrayInputStream(out.toByteArray()), "dumpState_X.zip")!!.cycles)
    }

    @Test fun bigReportWithBinaryNoise() {
        val noise = ByteArray(3_000_000) { (it * 31).toByte() }
        val all = noise + bytes("\n$report\n") + noise
        assertEquals(253, SamsungLog.parse(ByteArrayInputStream(all), "dumpState_X.log")!!.cycles)
    }

    @Test fun reportNamesAndNewestFirst() {
        assertTrue(SamsungLog.isReportName("dumpState_SM-A556B_202612191602.log"))
        assertTrue(SamsungLog.isReportName("dumpstate_2026-12-19.zip"))
        assertFalse(SamsungLog.isReportName("dumpstate_board.log"))
        assertFalse(SamsungLog.isReportName("logcat.txt"))
        val files = listOf("dumpState_a.log" to 10L, "notes.txt" to 99L, "dumpState_b.log" to 20L)
        assertEquals(listOf("dumpState_b.log", "dumpState_a.log"), SamsungLog.newestReports(files, { it.first }, { it.second }).map { it.first })
    }
}
