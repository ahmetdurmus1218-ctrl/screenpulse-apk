package com.example.diagnostic

/** A real field and a throughput-based estimate are never interchangeable. */
internal data class CycleReading(val count: Int?, val samsungEstimate: Double?, val ambiguous: Boolean = false)

internal object CycleDump {
    private val exact = Regex(
        """^[ \t]*(?:cycle[ \t]+count|cycle_count|m?batteryCycleCount|battery[ \t]+cycle[ \t]+count)[ \t]*[:=][ \t]*(\d+)[ \t]*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val samsung = Regex(
        """^[ \t]*mSavedBatteryUsage[ \t]*[:=][ \t]*(?:\[(\d+)]|(\d+))[ \t]*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val denied = Regex("permission denial|permission denied|securityexception|requires android\\.permission\\.DUMP", RegexOption.IGNORE_CASE)
    fun parse(text: String): CycleReading {
        if (denied.containsMatchIn(text)) throw SecurityException()
        val count = exact.findAll(text)
            .mapNotNull { it.groupValues[1].toIntOrNull()?.takeIf { v -> v in 1 until Int.MAX_VALUE } }
            .distinct().toList()
        val usage = samsung.findAll(text).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull(String::isNotEmpty)?.toLongOrNull()
                ?.takeIf { it in 1 until Int.MAX_VALUE.toLong() }
        }.distinct().toList()
        return CycleReading(count.singleOrNull(), usage.singleOrNull()?.div(100.0), count.size > 1 || usage.size > 1)
    }
}
