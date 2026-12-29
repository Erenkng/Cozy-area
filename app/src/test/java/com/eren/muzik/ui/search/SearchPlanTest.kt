package com.eren.muzik.ui.search

import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.RecentFind
import com.eren.muzik.data.SongListItem
import com.eren.muzik.stream.OnlineResults
import com.eren.muzik.ui.library.LyricRowItem
import com.eren.muzik.youtube.YouTubeVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPlanTest {
    private var id = 0
    private fun track(title: String, artist: String, rank: Int) = CatalogTrack("deezer/${++id}", title, artist, null, 200_000L + id * 7_000, null, rank)
    private fun song(title: String, artist: String, plays: Int = 0) = SongListItem((++id).toLong(), title, artist, null, 200_000, null, null, false, 0, plays)
    private val far = LyricRowItem(song("Uzak", "Biri"), "başka bir satır", sure = false)

    @Test
    fun `telefondaki sarki one gecer, alakasizi gecmez`() {
        val mine = song("Yalan", "Defne Ay", 12)
        assertEquals(Best.Mine(mine), SearchPlan.best("yalan", listOf(mine), emptyList(), OnlineResults("yalan", listOf(track("Yalan", "Ünlü Biri", 900_000)))))
        val loose = song("Yalan Dünyanın Sonunda Bir Yaz Günü", "Biri")
        val exact = OnlineResults("yalan dünya", listOf(track("Yalan Dünya", "Ünlü Biri", 900_000)))
        assertEquals("tam adı tutan internetteki", "Yalan Dünya", (SearchPlan.best("yalan dünya", listOf(loose), emptyList(), exact) as Best.Online).video.title)
        assertEquals("internet yokken", Best.Mine(loose), SearchPlan.best("yalan dünya", listOf(loose), emptyList(), OnlineResults("yalan dünya", offline = true)))
        assertNull(SearchPlan.best(" ", listOf(mine), emptyList(), OnlineResults()))
    }

    @Test
    fun `sanatcinin adi yazilinca sanatci, soz yazilinca sozu gecen`() {
        val artist = CatalogList("deezer/artist-1", "Kum Saati", null)
        val found = OnlineResults("kum saati", listOf(track("Kapında", "Kum Saati", 700_000)), artists = listOf(artist))
        assertEquals(Best.Artist(artist), SearchPlan.best("kum saati", emptyList(), emptyList(), found))
        assertTrue("şarkısı yazılınca şarkı", SearchPlan.best("kum saati kapında", emptyList(), emptyList(), found.copy(query = "kum saati kapında")) is Best.Online)
        val query = "şehrin ışıkları sönerken ben"
        val sure = LyricRowItem(song("Kapında", "Kum Saati"), "Şehrin ışıkları sönerken", sure = true)
        assertEquals(Best.Mine(sure.song, sure.line), SearchPlan.best(query, emptyList(), listOf(sure), OnlineResults(query)))
        val video = YouTubeVideo("v1", "Kapında", "Kum Saati", null, 200_000)
        assertEquals("internetteki kesin, telefondaki zayıf", Best.Online(video, "Şehrin ışıkları"), SearchPlan.best(query, emptyList(), listOf(far), OnlineResults(query, videos = listOf(video), spoken = listOf(video to "Şehrin ışıkları"))))
    }

    @Test
    fun `satirda aranan sozcukler isaretlenir`() {
        val line = "Şehrin ışıkları, sönerken"
        assertEquals(listOf("Şehrin", "sönerken"), SearchPlan.marks("sehrin sonerkn", line).map { line.substring(it) })
    }

    @Test
    fun `son acilanlar saklanip okunur, yazisi yerini actigina birakir`() {
        val word = RecentFind.word("yalan")
        val video = RecentFind(RecentFind.Kind.ONLINE, "deezer/1", "Yalan\nDünya", "Biri", "https://x/y.jpg", 200_000)
        val list = RecentFind.add(listOf(word, RecentFind.word("başka")), video, "Yalan")
        assertEquals(listOf("deezer/1", "başka"), list.map { it.id })
        assertEquals("satır bozulmaz", listOf(video.copy(title = "Yalan Dünya"), RecentFind.word("başka")), RecentFind.read(list.joinToString("\n") { it.toLine() }))
        assertEquals("eski sürümün yazıları", listOf(RecentFind.word("sezen firuze")), RecentFind.read("sezen firuze"))
        assertEquals("aynısı başa gelir", 2, RecentFind.add(list, video).size)
        assertEquals(RecentFind.MOST, (1..40).fold(emptyList<RecentFind>()) { all, i -> RecentFind.add(all, RecentFind.word("$i")) }.size)
        assertEquals(emptyList<RecentFind>(), RecentFind.read("BILINMEYEN\u001Fx\u001Fy") + RecentFind.read(null))
    }
}
