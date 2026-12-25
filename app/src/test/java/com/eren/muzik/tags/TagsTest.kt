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

    @Test
    fun `etiketteki kanal yerine tanidik sanatci yazilir`() {
        val sure = setOf("mavi kedi")
        fun clean(title: String, artist: String) = NameCleaner.clean(title, artist, known, sure)
        listOf("Mavi Kedi - Gece Treni", "Gece Treni - Mavi Kedi", "Mavi Kedi | Gece Treni").forEach { assertEquals(it, Names("Gece Treni", "Mavi Kedi"), clean(it, "Ali'nin Kanalı")) }
        assertEquals("kanal adı bitişik", Names("Gece Treni", "Mavi Kedi"), clean("Mavi Kedi - Gece Treni (Official Video)", "MaviKediVEVO"))
        assertEquals(Names("Gece Treni", "Mavi Kedi"), clean("Gece Treni", "Mavi Kedi - Topic"))
        assertEquals("tanınmıyorsa beklenir", Names("Uzak Şehir - Liman", "Ali'nin Kanalı"), clean("Uzak Şehir - Liman", "Ali'nin Kanalı"))
        assertEquals("sanatçısı bilinen ada dokunulmaz", Names("Duman - Kül", "Mavi Kedi"), clean("Duman - Kül", "Mavi Kedi"))
    }

    private fun song(title: String, artist: String? = null, raw: String = title, seconds: Int = 200) = TagTarget(1, title, raw, artist, null, seconds * 1000L, false)
    private fun track(title: String, artist: String, seconds: Int = 200) = CatalogTrack("deezer/$title$artist", title, artist, "Raylar", seconds * 1000L, null)
    private val shelf = listOf(track("Uçan Halı", "Defne Ay"), track("Gece Treni", "Kum Saati", 240), track("Gece Treni", "Mavi Kedi", 202), track("Yukarı & Aşağı", "Ve Bir", 190), track("Kapı (Uzun Yol İçin)", "Mavi Kedi", 230))
    private fun pick(title: String, artist: String? = null, seconds: Int = 200, found: List<CatalogTrack> = shelf) = song(title, artist, seconds = seconds).let { song -> SongIdentity.pick(song, found)?.let { SongIdentity.settle(song, it) } }

    @Test
    fun `kanalin yukledigi sarkinin sanatcisi adindan bulunur`() {
        val right = Names("Gece Treni", "Mavi Kedi")
        listOf(
            "Mavi Kedi - Gece Treni", "Gece Treni - Mavi Kedi", "Mavi Kedi – Gece Treni (Official Video) [4K]", "Mavi Kedi \"Gece Treni\" lyrics", "Gece Treni by Mavi Kedi", "Mavi Kedi | Gece Treni | Resmi Klip",
            "MAVİ KEDİ - GECE TRENİ", "mavi kedi - gece treni", "Mavi Kedi-Gece Treni", "Mavi Kedi Gece Treni HD", "Mavi Kedi - En İyiler - Gece Treni", "Mavi Kedi - Gece Treni [aB3dE6gH1_k]", "07. Mavi Kedi - Gece Treni", "mavi_kedi_gece_treni", "mavikedi-gecetreni",
        ).forEach { assertEquals(it, right, pick(it, "Torrin Anderson")) }
        assertEquals(Names("Yukarı & Aşağı", "Ve Bir"), pick("Ve Bir - Yukarı & Aşağı", "Torrin Anderson", 192))
        assertEquals("parantezli ad", Names("Kapı (Uzun Yol İçin)", "Mavi Kedi"), pick("Mavi Kedi - Kapı (Uzun Yol İçin) (Remastered 2009)", "Müzik Kutusu", 233))
    }

    @Test
    fun `dogru etikete dokunulmaz emin olunamazsa cevap yok`() {
        assertEquals(Names("Gece Treni", "Mavi Kedi"), pick("Gece Treni", "Mavi Kedi"))
        assertEquals("yazılışı kalır", Names("Gece Treni", "MAVİ KEDİ"), pick("Gece Treni", "MAVİ KEDİ"))
        assertEquals("canlı kayıt eki kalır", "Gece Treni (Canlı)", pick("Mavi Kedi - Gece Treni (Canlı)", "Torrin Anderson")?.title)
        assertNull("başkasının yorumu", pick("Mavi Kedi - Gece Treni (Cover)", "Ayşe K"))
        assertNull("başka sanatçı", pick("Gece Treni", "Uzak Şehir"))
        assertNull("iki parçalı ad", pick("Gece Treni - Uçan Halı", "Uzak Şehir"))
        assertNull("süre çok ayrı", pick("Mavi Kedi - Gece Treni", "Torrin Anderson", 400))
        assertNull(pick("Sabah"))
        val two = listOf(track("Gece Treni", "Kum Saati"), track("Gece Treni", "Mavi Kedi"))
        assertNull("aynı adlı iki şarkı", pick("Gece Treni", found = two))
        assertEquals("Kum Saati", pick("Gece Treni", found = two.take(1))?.artist)
    }

    @Test
    fun `once en umutlu soru sorulur`() {
        assertEquals("And One Up & Down".replace("And One", "Ve Bir"), SongIdentity.queries(song("Ve Bir - Up & Down (Official Video)", "Torrin Anderson")).first())
        assertEquals("Mavi Kedi Gece Treni", SongIdentity.queries(song("Gece Treni", "Mavi Kedi - Topic")).first())
        assertEquals("grup adındaki ft konuk değildir", "Daft Kedi Tren", SongIdentity.queries(song("Daft Kedi: Tren", "Kanal")).first())
    }
}
