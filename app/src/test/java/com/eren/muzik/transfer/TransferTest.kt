package com.eren.muzik.transfer

import com.eren.muzik.data.CatalogTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferTest {
    @Test
    fun `baglantilar taninir`() {
        assertEquals(TransferLink.Deezer("3155776842"), TransferLink.find("Şuna bak https://www.deezer.com/tr/playlist/3155776842?utm=1"))
        assertEquals(TransferLink.Spotify("37i9dQZF1DXcBWIGoYBM5M"), TransferLink.find("https://open.spotify.com/intl-tr/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"))
        assertEquals(TransferLink.Apple("https://music.apple.com/tr/playlist/yaz/pl.u-abc123"), TransferLink.find("https://music.apple.com/tr/playlist/yaz/pl.u-abc123?ls"))
        assertEquals(TransferLink.Short("https://link.deezer.com/s/abc"), TransferLink.find("https://link.deezer.com/s/abc"))
        assertNull(TransferLink.find("https://open.spotify.com/track/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(TransferLink.find("https://sahte.example/playlist/1"))
    }

    @Test
    fun `csv ve duz satirlar okunur`() {
        val csv = "\uFEFF\"Track URI\",\"Track Name\",\"Artist Name(s)\",\"Track Duration (ms)\"\r\n\"x\",\"Deniz, \"\"Mavi\"\"\",\"Kum Saati,Defne Ay\",\"201000\"\r\n"
        assertEquals(listOf(TransferTrack("Deniz, \"Mavi\"", "Kum Saati", 201_000)), SongText.parse(csv))
        assertEquals(listOf(TransferTrack("Gece", "Mavi Kedi")), SongText.parse("Şarkı;Sanatçı\nGece;Mavi Kedi\n"))
        assertEquals(
            listOf(TransferTrack("Gece Treni", "Mavi Kedi"), TransferTrack("Yol - Canlı", "Uzak Şehir")),
            SongText.parse("1. Mavi Kedi - Gece Treni\n\nyalnız başlık\n2) Uzak Şehir – Yol - Canlı"),
        )
    }

    @Test
    fun `spotify ve apple sayfasindaki liste okunur`() {
        val spotify = """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Yaz","trackList":[
            {"title":"Gece","subtitle":"Mavi Kedi,\u00a0Defne Ay","duration":201000}]}}}}}}</script></html>"""
        assertEquals(TransferList("Yaz", listOf(TransferTrack("Gece", "Mavi Kedi, Defne Ay", 201_000))), PlaylistReader.parseSpotify(spotify))
        val item = """{"id":"track-1","title":"Gece","artistName":"Mavi Kedi","duration":201000,"menu":{"title":"Paylaş"}}"""
        listOf("""{"data":[{"sections":[{"items":[$item]}]}]}""", """[{"data":{"sections":[{"items":[$item]}]}}]""").forEach { data ->
            val apple = """<meta property="og:title" content="Yaz &amp; Kış on Apple Music"><script type="application/json" id="serialized-server-data">$data</script>"""
            assertEquals(TransferList("Yaz & Kış", listOf(TransferTrack("Gece", "Mavi Kedi", 201_000))), PlaylistReader.parseApple(apple))
        }
        org.junit.Assert.assertThrows(TransferException::class.java) { PlaylistReader.parseSpotify("<html>giriş yap</html>") }
    }

    @Test
    fun `kopyalanan sarki baglantilari ve birden cok liste`() {
        val copied = "https://open.spotify.com/track/3h5T5JypYU7aaaaaaaaaaa\nhttps://open.spotify.com/intl-tr/track/3h5T5JypYU7bbbbbbbbbbb?si=1\nspotify:track:3h5T5JypYU7ccccccccccc\nhttps://open.spotify.com/track/3h5T5JypYU7aaaaaaaaaaa"
        assertEquals(listOf("3h5T5JypYU7aaaaaaaaaaa", "3h5T5JypYU7bbbbbbbbbbb", "3h5T5JypYU7ccccccccccc"), TransferLink.songs(copied))
        assertEquals(emptyList<TransferLink>(), TransferLink.all(copied))
        assertEquals(
            listOf(TransferLink.Spotify("37i9dQZF1DXcBWIGoYBM5M"), TransferLink.Deezer("3155776842")),
            TransferLink.all("Birinci: https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=a\nhttps://www.deezer.com/tr/playlist/3155776842"),
        )
        val page = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Gece","artists":[{"name":"Mavi Kedi"},{"name":"Defne Ay"}],"duration":201000}}}}}}</script>"""
        assertEquals(TransferTrack("Gece", "Mavi Kedi, Defne Ay", 201_000), PlaylistReader.parseSong(page))
        assertNull(PlaylistReader.parseSong("<html></html>"))
    }

    private fun track(key: String, title: String, artist: String, seconds: Long) = CatalogTrack(key, title, artist, null, seconds * 1000, null)

    @Test
    fun `dogru surum secilir, baska sanatcininki alinmaz`() {
        val found = listOf(track("1", "Gece Treni (Live)", "Mavi Kedi", 260), track("2", "Gece Treni", "Karaoke Star", 200), track("3", "Gece Treni", "Mavi Kedi", 201))
        assertEquals("3", TransferMatcher.pick(TransferTrack("Gece Treni - Remastered 2011", "MAVİ KEDİ, Defne Ay", 200_000), found)?.key)
        assertEquals("süre bilinmiyorsa canlı olmayan", "3", TransferMatcher.pick(TransferTrack("Gece Treni", "Mavi Kedi"), found)?.key)
        assertNull(TransferMatcher.pick(TransferTrack("Gece Treni", "Uzak Şehir"), found))
        assertNull(TransferMatcher.pick(TransferTrack("Sabah Treni", "Mavi Kedi"), found))
    }
}
