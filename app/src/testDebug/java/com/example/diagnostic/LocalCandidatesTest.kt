package com.example.diagnostic

import org.junit.Assert.*
import org.junit.Test

class LocalCandidatesTest {
    private val device = setOf("own-v4", "own-v6")
    private fun resolve(gate: LocalCandidates, role: AdbService, name: String, port: Int, host: Set<String>, now: Long) {
        val id = checkNotNull(gate.found(role, name, now))
        gate.resolved(role, name, id, host, device, port, now + 1)
    }

    @Test fun connectMayArriveBeforePairAndPairMayVanishAfterAuth() {
        val gate = LocalCandidates(10)
        resolve(gate, AdbService.CONNECT, "connect", 45678, device, 20)
        assertNull(gate.select(1_000))
        resolve(gate, AdbService.PAIR, "pair", 56789, setOf("own-v4"), 1_100)
        assertNull(gate.select(1_101))
        assertEquals(NsdPorts(56789, 45678), gate.select(2_000))
        gate.lost(AdbService.PAIR, "pair", 2_001)
        assertTrue(gate.connectionStillSelected(45678, 2_001))
        gate.lost(AdbService.CONNECT, "connect", 2_002)
        assertFalse(gate.connectionStillSelected(45678, 2_003))
    }

    @Test fun staleForeignAmbiguousUnresolvedAndSamePortNeverOpenGate() {
        val gate = LocalCandidates(10)
        resolve(gate, AdbService.PAIR, "foreign", 56567, setOf("elsewhere"), 15)
        resolve(gate, AdbService.CONNECT, "candidate", 43434, device, 20)
        assertNull(gate.select(2_000))
        resolve(gate, AdbService.PAIR, "mixed", 45454, setOf("own-v4", "elsewhere"), 2_020)
        assertNull(gate.select(3_000))
        resolve(gate, AdbService.PAIR, "same", 43434, device, 3_020)
        assertNull(gate.select(4_000))
        gate.lost(AdbService.PAIR, "same", 4_001)
        resolve(gate, AdbService.PAIR, "one", 54545, device, 4_002)
        resolve(gate, AdbService.PAIR, "two", 56565, device, 4_003)
        assertNull(gate.select(5_000))
        gate.lost(AdbService.PAIR, "two", 5_001)
        assertNotNull(gate.select(6_000))
        val old = checkNotNull(gate.found(AdbService.CONNECT, "pending", 6_001))
        assertNull(gate.select(7_000))
        assertFalse(gate.connectionStillSelected(43434, 7_000))
        gate.lost(AdbService.CONNECT, "pending", 7_001)
        val fresh = checkNotNull(gate.found(AdbService.CONNECT, "pending", 7_002))
        assertNotEquals(old, fresh)
        gate.resolved(AdbService.CONNECT, "pending", old, setOf("elsewhere"), device, 45454, 7_003)
        assertNull(gate.select(8_000))
        assertNull(gate.select(90_011))
    }
}
