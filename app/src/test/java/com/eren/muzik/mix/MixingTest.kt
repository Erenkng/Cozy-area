package com.eren.muzik.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MixingTest {
    private val mixing = Mixing(from = 1, to = 2, fromMs = 100_000, lengthMs = 16_000, joinMs = 20_000)

    @Test
    fun `gidende basindan, gelende sonundan olculur`() {
        assertNull(mixing.progress(1, 99_000))
        assertEquals(0f, mixing.progress(1, 100_000)!!, 0.001f)
        assertEquals(0.5f, mixing.progress(1, 108_000)!!, 0.001f)
        assertEquals("şarkı ortada değişir, ilerleme sürer", 0.5f, mixing.progress(2, 12_000)!!, 0.001f)
        assertEquals(0.75f, mixing.progress(2, 16_000)!!, 0.001f)
        assertNull("bitti", mixing.progress(2, 20_000))
        assertNull("gelen baştan dinleniyor", mixing.progress(2, 1_000))
        assertNull(mixing.progress(3, 104_000))
        assertNull(mixing.progress(null, 104_000))
    }
}
