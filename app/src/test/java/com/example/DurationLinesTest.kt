package com.example

import com.example.i18n.Fmt
import org.junit.Assert.assertEquals
import org.junit.Test

/** The hours and minutes that stand over each other in the ring and the tall widgets. */
class DurationLinesTest {
    @Test
    fun splitsBeforeTheMinutes() {
        assertEquals(listOf("3sa", "25dk"), Fmt.durationLines("3sa 25dk"))
        assertEquals(listOf("3 godz.", "25 min"), Fmt.durationLines("3 godz. 25 min"))
        assertEquals(listOf("12時間", "5分"), Fmt.durationLines("12時間5分"))
    }

    @Test
    fun minutesAloneStayOneLine() {
        assertEquals(listOf("25dk"), Fmt.durationLines("25dk"))
        assertEquals(listOf("5 min"), Fmt.durationLines("5 min"))
    }
}
