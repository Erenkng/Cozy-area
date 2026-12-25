package com.eren.muzik.artist

import com.eren.muzik.net.Json
import com.eren.muzik.net.webSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Örnekler gerçek cevaplardan kısaltıldı (24.12.2026). */
class WebArtistSourceTest {
    private fun sample(name: String) = Json.parse(webSample(name))

    @Test
    fun `arama adaylari okunur ve Turkiyeli Duman secilir`() {
        val candidates = WebArtistSource.parseCandidates(sample("mb-artist-search.json"))
        assertEquals("TR", ArtistMatcher.pick("Duman", candidates)?.country)
    }

    @Test
    fun `sanatci bilgisi okunur`() {
        val facts = WebArtistSource.parseFacts(sample("mb-artist.json"))
        assertEquals(false, facts.isGroup)
        assertEquals("İstanbul", facts.place)
        assertEquals(1943 to 1999, facts.beginYear to facts.endYear)
        assertEquals("anatolian rock", facts.genres.first())
        assertEquals("Q442656", facts.wikidataId)
    }

    @Test
    fun `albumler yeniden eskiye`() {
        val years = WebArtistSource.parseAlbums(sample("mb-albums.json")).mapNotNull { it.year }
        assertTrue(years.isNotEmpty())
        assertEquals(years.sortedDescending(), years)
    }

    @Test
    fun `madde, baglanti ve fotograf okunur`() {
        assertEquals("Barış Manço", WebArtistSource.parseSitelinks(sample("wikidata.json"))["trwiki"])
        assertTrue(WebArtistSource.parseArticle(sample("wiki-article.json"))!!.text.startsWith("Mehmet Barış Manço"))
        assertTrue(WebArtistSource.parsePhoto(sample("wiki-summary.json"))!!.startsWith("https://upload.wikimedia.org/"))
    }

    @Test
    fun `imza ve kucuk resim fotograf sayilmaz`() {
        fun photo(url: String, width: Int, height: Int) =
            WebArtistSource.parsePhoto(Json.parse("""{"originalimage":{"source":"$url","width":$width,"height":$height}}"""))
        assertNull(photo("https://x/Manço_imza.png", 600, 600))
        assertNull(photo("https://x/a.jpg", 1000, 300))
        assertNull(photo("https://x/a.jpg", 200, 200))
        assertEquals("https://x/a.jpg", photo("https://x/a.jpg", 600, 800))
    }
}
