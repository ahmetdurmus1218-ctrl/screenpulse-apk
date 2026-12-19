package com.example.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import java.io.ByteArrayInputStream
import java.io.IOException

class CycleDumpTest {
    @Test fun directAndEstimateStaySeparate() {
        assertEquals(CycleReading(307, 307.09), CycleDump.parse(
            "Current Battery Service state:\n  cycle count: 307\n  mSavedBatteryUsage: [30709]\n"))
    }
    @Test fun samsungFallbackIsNeverPromotedToDirect() {
        val reading = CycleDump.parse("  batteryCycleCount: 0\n  mSavedBatteryUsage: 30700\n")
        assertNull(reading.count)
        assertEquals(307.0, reading.samsungEstimate ?: -1.0, 0.0001)
    }
    @Test fun ambiguousOrMalformedValuesAreNotReported() {
        assertEquals(CycleReading(null, null, ambiguous = true), CycleDump.parse(
            "cycle count: 307\ncycle_count: 308\nmSavedBatteryUsage: [30700] [39100]\n"))
        assertEquals(CycleReading(null, null), CycleDump.parse(
            "Charging status: 3\nbatteryCycleCount: 2147483647\nmSavedBatteryUsage: -1\n"))
    }

    @Test fun plainAndBracketedAndWindowsLineEndings() {
        listOf("54728", "[54728]").forEach { value ->
            val bytes = "mBatteryCycleCount: 398\r\nmSavedBatteryUsage = $value\r\n"
            val parsed = readReport(bytes.byteInputStream())
            assertEquals(Diagnostic.Success(CycleReading(398, 547.28)), parsed)
        }
    }

    @Test fun partialOrInvalidValuesDoNotProduceReadings() {
        listOf("0", "-4", "2147483647", "[2517", "[[2517]]", "2517]", "[2517] text",
            "\n2517").forEach { value ->
            assertEquals(Diagnostic.NoData, readReport("mSavedBatteryUsage: $value".byteInputStream()))
        }
        assertEquals(Diagnostic.NoData, readReport("".byteInputStream()))
    }

    @Test(expected = SecurityException::class)
    fun denialWinsEvenWhenItContainsAValue() {
        readReport("Permission Denial: battery\nmSavedBatteryUsage: 4355".byteInputStream())
    }

    @Test(expected = IOException::class)
    fun doNotAcceptPartialOutputAfterTransportFailure() {
        readReport(object : ByteArrayInputStream("mSavedBatteryUsage: [54329]\n".toByteArray()) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (available() == 0) throw IOException()
                return super.read(b, off, len)
            }
        })
    }

    @Test fun sizeLimitDoesNotReturnTruncatedCount() {
        val input = "cycle count: 43\n".padEnd(65536, 'x')
        assertEquals(Diagnostic.Success(CycleReading(43, null)), readReport(input.byteInputStream()))
        assertEquals(Diagnostic.Failed(Stage.READ), readReport((input + "x").byteInputStream()))
    }

    @Test fun optionalHalReadOnlyOnEmptyValidPrimary() {
        var halCalls = 0
        fun hal() = readReport("cycle count: 307".byteInputStream(), BatterySource.HEALTH).also { halCalls++ }
        assertEquals(Diagnostic.Success(CycleReading(307, null), BatterySource.HEALTH),
            readOneShot({ readReport("AC powered: false".byteInputStream()) }, ::hal))
        assertEquals(Diagnostic.Failed(Stage.READ),
            readOneShot({ readReport("cycle count: 307\ncycle count: 308".byteInputStream()) }, ::hal))
        assertEquals(Diagnostic.Success(CycleReading(null, 307.35)),
            readOneShot({ readReport("mSavedBatteryUsage: [30735]".byteInputStream()) }, ::hal))
        assertEquals(1, halCalls)
        assertEquals(Diagnostic.NoData,
            readReport("mSavedBatteryUsage: [30735]".byteInputStream(), BatterySource.HEALTH))
        assertEquals(Diagnostic.Failed(Stage.READ),
            readReport("cycle count: 307\ncycle count: 308".byteInputStream(), BatterySource.HEALTH))
    }

    @Test fun deniedHealthIsNeverTreatedAsAReading() {
        var denied = false
        try {
            readOneShot({ Diagnostic.NoData }, {
                readReport("Permission Denial: battery\ncycle count: 307".byteInputStream(), BatterySource.HEALTH)
            })
        } catch (_: SecurityException) { denied = true }
        assertTrue(denied)
    }

    @Test fun statesAreDistinctAndDoNotBlameTheCode() {
        val error = Diagnostic.Failed(Stage.CONNECT)
        assertTrue(statusLine(Stage.PAIR, error, Stage.CONNECT).contains("Tamamlandı"))
        assertTrue(statusLine(Stage.CONNECT, error, Stage.CONNECT).contains("Tamamlanamadı"))
        assertTrue(statusLine(Stage.READ, error, Stage.CONNECT).contains("Denenmedi"))
        assertTrue(statusLine(Stage.READ, Diagnostic.NoData, Stage.READ).contains("bulunamadı"))
        assertFalse(statusLine(Stage.READ, Diagnostic.NoData, Stage.READ).contains("reddedildi"))
        assertTrue(statusLine(Stage.READ, Diagnostic.Failed(Stage.READ, denied=true), Stage.READ).contains("reddedildi"))
        assertTrue(statusLine(Stage.PAIR, Diagnostic.Failed(Stage.PAIR, timeout=true), Stage.PAIR).contains("Zaman aşımı"))
        assertTrue(BatteryResult(null, 442.7, BatterySource.BATTERY, 12345L).summary().contains("≈442,70"))
        assertTrue(BatteryResult(null, 442.7, BatterySource.BATTERY, 12345L).summary().contains("Donanım sayacı · Bildirilmedi"))
    }
}
