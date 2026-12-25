package com.eren.muzik.core

import com.eren.muzik.testRows
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class TitleRulesTest(
    private val title: String,
    private val channel: String,
    private val artist: String,
    private val song: String,
) {
    @Test
    fun split() = assertEquals(title, TitleRules.Split(artist, song), TitleRules.split(title, channel))

    companion object {
        @JvmStatic
        @Parameterized.Parameters
        fun rows() = testRows("baslik.tsv")
    }
}

class TitleRulesTurkishTest {
    @Test
    fun `buyuk harfli turkce ekler`() {
        assertEquals("Gece Treni", TitleRules.clean("Gece Treni (RESMİ KLİP)"))
        assertEquals("Gece Treni", TitleRules.clean("Gece Treni (ŞARKI SÖZLERİ)"))
        assertEquals("Gece Treni (CANLI)", TitleRules.clean("Gece Treni (CANLI)"))
    }
}
