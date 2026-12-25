package com.eren.muzik.ui

import com.eren.muzik.ui.components.SnowMode
import com.eren.muzik.ui.settings.SettingText
import com.eren.muzik.ui.settings.SettingsFind
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsFindTest {
    private val texts = SettingsFind.all.take(4).zip(listOf("Şarkıyı çekince" to "Sağa çekince sıraya girer", "Kar yağsın" to "Taneler birikir", "İndirme kalitesi" to "İndirme", "Vuruş" to "Şarkıyla oynar")).map { (entry, text) -> SettingText(entry, text.first, text.second, "Görünüm") }

    @Test
    fun `turkce harf ve buyukluk fark etmez, adinda gecen once gelir`() {
        assertEquals(listOf("Kar yağsın"), SettingsFind.search("KAR yag", texts).map { it.title })
        assertEquals(listOf("Şarkıyı çekince", "Vuruş"), SettingsFind.search("sarki", texts).map { it.title })
        assertEquals(4, SettingsFind.search("görünüm", texts).size)
        assertTrue(SettingsFind.search("  ", texts).isEmpty() && SettingsFind.search("olmayan", texts).isEmpty())
    }

    @Test
    fun `bir ayar iki kez yazilmamis`() = assertEquals(SettingsFind.all.size, SettingsFind.all.map { it.title }.toSet().size)

    @Test
    fun `kar kisin, agac yilbasinda, hic denince ikisi de yok`() {
        assertTrue(SnowMode.WINTER.falls(Month.FEBRUARY) && !SnowMode.WINTER.falls(Month.JULY))
        assertTrue(SnowMode.WINTER.festive(LocalDate.of(2026, 12, 25)) && SnowMode.WINTER.festive(LocalDate.of(2027, 1, 7)))
        assertFalse(SnowMode.WINTER.festive(LocalDate.of(2027, 1, 8)))
        assertTrue(SnowMode.ALWAYS.falls(Month.JULY) && SnowMode.ALWAYS.festive(LocalDate.of(2026, 7, 1)))
        assertFalse(SnowMode.NEVER.falls(Month.JANUARY) || SnowMode.NEVER.festive(LocalDate.of(2026, 12, 31)))
    }
}
