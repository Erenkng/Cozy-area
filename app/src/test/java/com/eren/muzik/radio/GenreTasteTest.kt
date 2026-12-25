package com.eren.muzik.radio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreTasteTest {
    private val names = Regex("<string-array name=\"radio_genres\">(.*?)</string-array>", RegexOption.DOT_MATCHES_ALL).find(File("src/main/res/values/strings.xml").readText())!!.groupValues[1]
        .let { Regex("<item>(.*?)</item>").findAll(it).map { item -> item.groupValues[1].replace("&amp;", "&") }.toList() }

    private fun top(vararg artists: ArtistTaste, most: Int = 3) = GenreTaste.of(artists.toList()).order.take(most).map(names::get)

    @Test
    fun `yabanci dinleyene yabanci turler gelir`() {
        val taste = GenreTaste.of(listOf(
            ArtistTaste("Charli xcx", 6.0, "Cambridge", listOf("electropop", "hyperpop", "pop")), ArtistTaste("PinkPantheress", 4.0, "Bath", listOf("alternative pop", "bedroom pop")),
            ArtistTaste("Zombr3x Phonk", 5.0, titles = listOf("MONTAGEM CARREGADO", "MONTAGEM XYZ")), ArtistTaste("Duman", 0.5, "İstanbul", listOf("rock")),
        ))
        val order = taste.order.map(names::get)
        assertTrue("$order", order.take(3).toSet() == setOf("Hyperpop", "Phonk", "Pop"))
        assertTrue("Türkçeler arkada", order.take(10).none { "Türk" in it || it == "Arabesk" })
        assertTrue(taste.turkish < 0.1)
        assertEquals("Charli xcx", taste.artists.first())
    }

    @Test
    fun `turkce dinleyene turkceler, bilinmeyende dil yeter`() {
        assertEquals("Türkçe rock", top(ArtistTaste("Duman", 5.0, "İstanbul", listOf("rock", "alternative rock")), ArtistTaste("Mor ve Ötesi", 3.0, "Istanbul, Turkey", listOf("alternative rock"))).first())
        assertTrue(top(ArtistTaste("Barış", 3.0, titles = listOf("Dağlar", "Gülpembe"))).all { it in listOf("Türkçe pop", "Türkçe rap", "Türkçe rock") })
        assertTrue(top(ArtistTaste("Someone", 3.0, titles = listOf("Blue Night", "Run"))).first() == "Pop")
    }

    @Test
    fun `dil dogru anlasilir`() {
        assertTrue(GenreTaste.isTurkish(ArtistTaste("Sezen Aksu", 1.0, titles = listOf("Gülümse", "Hadi Bakalım", "Şinanay"))))
        assertFalse("Almanca", GenreTaste.isTurkish(ArtistTaste("Die Ärzte", 1.0, titles = listOf("Schrei nach Liebe", "Männer sind Schweine", "Für immer"))))
        assertFalse(GenreTaste.isTurkish(ArtistTaste("Rammstein", 1.0, "Berlin", titles = listOf("Du hast"))))
    }

    @Test
    fun `her kart bir kez, kitaplik bosken eldeki sira`() {
        assertEquals(names.size, GenreTaste.PLAIN.order.size)
        assertEquals(names.indices.toSet(), GenreTaste.of(listOf(ArtistTaste("X", 1.0))).order.toSet())
        assertEquals(GenreTaste.PLAIN, GenreTaste.of(emptyList()))
    }
}
