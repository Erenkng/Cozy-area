package com.eren.muzik.stream

import com.eren.muzik.data.CatalogTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankTest {
    private var id = 0
    private fun track(title: String, artist: String, rank: Int) = CatalogTrack("deezer/${++id}", title, artist, null, 200_000L + id * 7_000, null, rank)
    private fun first(query: String, vararg tracks: CatalogTrack) = SearchBlend.merge(query, tracks.toList(), emptyList()).first().let { "${it.title} / ${it.channel}" }

    @Test
    fun `asli, karaokeden ve taklitten once gelir`() {
        val all = arrayOf(
            track("Dealer (Originally Performed by Lana Del Rey) [Karaoke]", "Backing Business", 40_000), track("Dealer", "Twinkle Little Rock Star", 18_000),
            track("Dealer (Live)", "Lana Del Rey", 700_000), track("Dealer", "Lana Del Rey", 640_000), track("Cinnamon Girl", "Lana Del Rey", 930_000),
        )
        for (query in listOf("lana del rey dealer", "dealer lana del rey", "lana dealer", "lana del ray dealer", "lana del rey deal", "LANA DEL REY DEALR")) assertEquals(query, "Dealer / Lana Del Rey", first(query, *all))
        assertEquals("açıkça istenirse", "Dealer (Live) / Lana Del Rey", first("lana del rey dealer live", *all))
    }

    @Test
    fun `yalniz ad yazinca cok dinlenen, yalniz sanatci yazinca onun sarkilari`() {
        assertEquals("Blinding Lights / The Weeknd", first("blinding lights", track("Blinding Lights", "Marianne", 500_000), track("Blinding Lights", "The Weeknd", 980_000), track("Uzak", "Blinding Lights", 4_000)))
        assertEquals("Köprüaltı / Duman", first("duman", track("Duman", "Biri", 90_000), track("Köprüaltı", "Duman", 420_000)))
        assertEquals("aynı adlı bilinmeyen sanatçı", "Köprüaltı / Duman", first("koprualti", track("Çok Özel", "Köprüaltı", 9_000), track("Köprüaltı", "Duman", 420_000)))
        assertEquals("Nobody / Mitski", first("nobody", track("Nobody (Make Me Feel)", "Biri", 700_000), track("Nobody", "Mitski", 680_000)))
    }

    @Test
    fun `harf farki hos gorulur, baska sozcuk gorulmez`() {
        assertEquals(1, SearchRank.distance("deaelr", "dealer"))
        assertTrue(SearchRank.likeness("ray", "rey", last = false) > 0.7)
        assertTrue(SearchRank.likeness("cinamon", "cinnamon", last = false) > 0.7)
        assertEquals(0.0, SearchRank.likeness("gece", "gizem", last = true), 0.0)
        assertTrue("ortadaki kısa sözcük tamamlanmaz", SearchRank.likeness("de", "deniz", last = false) == 0.0)
    }
}
