package com.eren.muzik.artist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtistMatcherTest {
    private fun candidate(id: String, name: String, score: Int = 100, country: String? = null, vararg aliases: String) =
        ArtistCandidate(id, name, aliases.toList(), score, country)

    @Test
    fun `once adin tamami sonra ilk sanatci aranir`() {
        assertEquals(listOf("Perma Band, netd müzik", "Perma Band"), ArtistMatcher.queries("Perma Band, netd müzik"))
        assertEquals(listOf("mor ve ötesi", "mor"), ArtistMatcher.queries("mor ve ötesi"))
        assertEquals(listOf("Tarkan"), ArtistMatcher.queries(" Tarkan "))
        assertEquals(listOf("Ceza feat. Sagopa", "Ceza"), ArtistMatcher.queries("Ceza feat. Sagopa"))
    }

    @Test
    fun `ad ya da takma ad birebir uymali`() {
        assertEquals("1", ArtistMatcher.pick("BARIŞ MANÇO", listOf(candidate("1", "Barış Manço")))?.id)
        assertEquals("1", ArtistMatcher.pick("mfö", listOf(candidate("1", "Mazhar Fuat Özkan", 100, null, "MFÖ")))?.id)
        assertNull(ArtistMatcher.pick("Kum Saati", listOf(candidate("1", "Kum"), candidate("2", "Saat"))))
        assertNull(ArtistMatcher.pick("Duman", listOf(candidate("1", "Duman", score = 60))))
    }

    @Test
    fun `ayni adli sanatcilarda turkiyeli secilir, o da belirsizse hicbiri`() {
        assertEquals("2", ArtistMatcher.pick("Duman", listOf(candidate("1", "Duman", country = "US"), candidate("2", "Duman", 95, "TR")))?.id)
        assertNull(ArtistMatcher.pick("Duman", listOf(candidate("1", "Duman", country = "US"), candidate("2", "Duman", country = "DE"))))
        assertNull(ArtistMatcher.pick("Duman", listOf(candidate("1", "Duman", country = "TR"), candidate("2", "Duman", country = "TR"))))
    }
}
