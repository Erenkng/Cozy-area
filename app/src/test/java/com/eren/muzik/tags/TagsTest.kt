package com.eren.muzik.tags

import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.TagTarget
import com.eren.muzik.tags.NameCleaner.Names
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagsTest {
    private val known = mapOf("mavi kedi" to "Mavi Kedi", "duman" to "Duman")
    private fun clean(title: String, artist: String? = null) = NameCleaner.clean(title, artist, known)

    @Test
    fun `addaki sanatci silinir`() {
        listOf("Mavi Kedi - Gece Treni", "Gece Treni - MAVİ KEDİ", "Mavi Kedi | Gece Treni", "Gece Treni (Mavi Kedi)", "03 - Mavi Kedi - Gece Treni", "Mavi Kedi: Gece Treni", "Mavi Kedi - Gece Treni (Resmi Klip)")
            .forEach { assertEquals(it, Names("Gece Treni", "Mavi Kedi"), clean(it, "Mavi Kedi")) }
        assertEquals("Gece Treni", clean("Kum Saati - Gece Treni", "Mavi Kedi & Kum Saati").title)
    }

    @Test
    fun `sarkinin kendi adi bozulmaz`() {
        listOf("Duman" to "Duman", "Gece - Gündüz" to "Mavi Kedi", "7 Yıl" to "Mavi Kedi", "Gece Treni (Akustik)" to "Mavi Kedi", "Mavi Kedi Masalı" to "Mavi Kedi")
            .forEach { (title, artist) -> assertEquals(title, clean(title, artist).title) }
    }

    @Test
    fun `eksik sanatci addan bulunur`() {
        assertEquals(Names("Gece Treni", "Mavi Kedi"), clean("mavi kedi - Gece Treni"))
        assertEquals(Names("Gece Treni", "Mavi Kedi"), clean("Gece Treni - Mavi Kedi"))
        assertEquals(Names("Gece Treni", "Mavi Kedi"), clean("Mavi Kedi Gece Treni"))
        assertEquals(Names("Yeni Şarkı", "Tanınmayan Biri"), clean("Tanınmayan Biri - Yeni Şarkı"))
        assertEquals("tek sözcüklü ad şarkının parçası olabilir", Names("Duman Altı", null), clean("Duman Altı"))
        assertEquals(Names("Gece Treni", null), clean("07. Gece Treni"))
    }

    private fun song(title: String, artist: String? = null, raw: String = title, seconds: Int = 200) = TagTarget(1, title, raw, artist, null, seconds * 1000L, false)
    private fun track(title: String, artist: String, seconds: Int = 200) = CatalogTrack("deezer/$title$artist", title, artist, "Raylar", seconds * 1000L, null)

    @Test
    fun `sanatcisi dosyada gecen eslesme kesindir`() {
        val found = listOf(track("Gece Treni", "Kum Saati"), track("Gece Treni", "Mavi Kedi", 202))
        assertEquals("Mavi Kedi", TagMatcher.pick(song("mavi kedi gece treni official"), found)?.artist)
        assertEquals("Mavi Kedi", TagMatcher.pick(song("mavikedi-gecetreni"), found)?.artist)
        assertEquals("Mavi Kedi", TagMatcher.pick(song("Gece Treni", "Mavi Kedi"), found)?.artist)
    }

    @Test
    fun `emin olunamayinca etiketlenmez`() {
        val two = listOf(track("Gece Treni", "Kum Saati"), track("Gece Treni", "Mavi Kedi"))
        assertNull("aynı adlı iki şarkı", TagMatcher.pick(song("Gece Treni"), two))
        assertEquals("Kum Saati", TagMatcher.pick(song("Gece Treni"), two.take(1))?.artist)
        assertNull("süre tutmuyor", TagMatcher.pick(song("Gece Treni", "Mavi Kedi", seconds = 300), two))
        assertNull("başka sanatçı", TagMatcher.pick(song("Gece Treni", "Uzak Şehir"), two))
        assertNull(TagMatcher.pick(song("Sabah"), two))
    }
}
