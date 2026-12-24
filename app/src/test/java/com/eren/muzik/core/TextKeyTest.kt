package com.eren.muzik.core

import com.eren.muzik.testRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class TextKeyTest(private val input: String, private val expected: String) {
    @Test
    fun norm() = assertEquals(input, expected, TextKey.norm(input))

    companion object {
        @JvmStatic
        @Parameterized.Parameters
        fun rows() = testRows("arama.tsv")
    }
}

class FtsQueryTest {
    @Test
    fun `her sozcuk on ek olur`() = assertEquals("isik* gec*", TextKey.ftsQuery("IŞIK  gec"))

    /** FTS'in özel karakterleri ve büyük harfli işleçleri sorguyu bozamaz. */
    @Test
    fun `ozel karakterler etkisiz`() {
        assertEquals("a* or* b*", TextKey.ftsQuery("a\" OR (b*"))
        assertNull(TextKey.ftsQuery(" \"*- "))
    }
}
