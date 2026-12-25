package com.eren.muzik.radio

import org.junit.Assert.assertEquals
import org.junit.Test

class PastMixesTest {
    @Test
    fun `son mixler yenisi basta durur ve yinelenmez`() {
        var text = ""
        fun add(mix: PastMix) { text = PastMixes.add(text, mix) }
        add(PastMix("Türkçe rock", null, "türkçe rock"))
        add(PastMix("Gece\tTreni\nCanlı", 7))
        add(PastMix("Caz", null, "jazz classics"))
        add(PastMix("Türkçe rock", null, "türkçe rock"))
        val all = PastMixes.parse(text)
        assertEquals(listOf("Türkçe rock", "Caz", "Gece Treni Canlı"), all.map { it.name })
        assertEquals(RadioSeed.Text("Caz", "jazz classics"), all[1].seed)
        assertEquals(RadioSeed.Song(7, "Gece Treni Canlı"), all[2].seed)
        repeat(30) { add(PastMix("Mix $it")) }
        assertEquals(14, PastMixes.parse(text).size)
        assertEquals(emptyList<PastMix>(), PastMixes.parse("bozuk\nx\ty\tz\ns\tad\tharf"))
    }
}
