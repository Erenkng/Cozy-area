package com.eren.muzik.lyrics

import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.db.LyricsOnPhone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFolderTest {
    private fun song(content: String?, offset: Long = 0) = LyricsOnPhone("Gece", "Mavi Kedi", "Music/Muzik", "content://a/1", content, offset)

    @Test
    fun `soz sarkinin yanina ayni adla yazilir`() {
        val paper = LyricsFolder.paperOf(song("[00:10.000]Bir\n[00:12.500]İki", 500), "Mavi Kedi - Gece.v2.flac")!!
        assertEquals("Music/Muzik" to "Mavi Kedi - Gece.v2.lrc", paper.folder to paper.name)
        assertEquals("[ti:Gece]\n[ar:Mavi Kedi]\n[00:09.500]Bir\n[00:12.000]İki\n", paper.text)
        assertEquals(listOf(9_500L, 12_000L), Lyrics.parse(paper.text)!!.lines.map { it.startMs })
        assertNull(LyricsFolder.paperOf(song(null), "a.mp3"))
        assertEquals("zamansız söz de yazılır", "[ti:Gece]\n[ar:Mavi Kedi]\nBir\nİki\n", LyricsFolder.paperOf(song("Bir\nİki"), "a.mp3")!!.text)
    }

    @Test
    fun `androidin yeniden adlandirdigi dosya da taninir`() {
        val names = LyricsFolder.names(LyricsPaper("Music/Muzik/", "A.lrc", ""))
        assertTrue(LyricsFolder.key("Music/Muzik/", "A (1).lrc") in names)
        assertTrue(LyricsFolder.key("Documents/Muzik/", "a.lrc") in names)
        assertEquals(LyricsFolder.key("Music/Muzik", "A.lrc"), names.first())
    }
}
