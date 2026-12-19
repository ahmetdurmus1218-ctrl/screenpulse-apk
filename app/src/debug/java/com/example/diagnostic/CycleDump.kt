package com.example.diagnostic

/** A real field and a throughput-based estimate are never interchangeable. */
internal data class CycleReading(val count: Int?, val samsungEstimate: Double?)

internal object CycleDump {
    private val exact = Regex(
        """^\s*(?:cycle count|cycle_count|batteryCycleCount|battery cycle count)\s*[:=]\s*(\d+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val samsung = Regex(
        """^\s*mSavedBatteryUsage\s*[:=]\s*(?:\[(\d+)]|(\d+))\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    fun parse(text: String): CycleReading {
        val count = exact.findAll(text)
            .mapNotNull { it.groupValues[1].toIntOrNull()?.takeIf { v -> v in 1 until Int.MAX_VALUE } }
            .distinct().toList().singleOrNull()
        val usage = samsung.findAll(text).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull(String::isNotEmpty)?.toLongOrNull()
                ?.takeIf { it in 1 until Int.MAX_VALUE.toLong() }
        }.distinct().toList().singleOrNull()
        return CycleReading(count, usage?.div(100.0))
    }
}
