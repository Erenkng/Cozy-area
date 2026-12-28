package com.eren.muzik.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockEndingTest {
    @Test
    fun `saatin eki okunusuna uyar`() {
        val right = mapOf(
            "22:34" to "te", "22:10" to "da", "22:00" to "de", "00:40" to "ta", "21:46" to "da", "19:00" to "da", "23:00" to "te", "20:20" to "de", "08:01" to "de",
            "13:50" to "de", "13:30" to "da", "10:00" to "da", "00:00" to "da", "17:09" to "da", "17:07" to "de", "17:05" to "te",
        )
        for ((clock, ending) in right) assertEquals(clock, ending, clockEnding(clock))
    }
}
