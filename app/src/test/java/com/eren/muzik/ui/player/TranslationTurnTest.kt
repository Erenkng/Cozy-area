package com.eren.muzik.ui.player

import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.SongLyrics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationTurnTest {
    private fun view(id: Long, translation: List<String>? = null) =
        LyricsView(id, SongLyrics(LyricsState.FOUND, Lyrics(listOf(LyricLine(0, "Lights slide over the window")), null), 0, false, translation))

    @Test
    fun `ceviri yalniz istenen sarkida yapilir`() {
        val other = TranslationTurn.of(view(2), on = true, wanted = 1)
        assertFalse("başka şarkıda açılmıştı", other.work || other.shown)
        assertFalse("uygulama yeniden açıldı", TranslationTurn.of(view(2), on = true, wanted = null).work)
        assertTrue(TranslationTurn.of(view(2), on = true, wanted = 2).run { work && shown })
        assertFalse("kapatıldı", TranslationTurn.of(view(2), on = false, wanted = 2).run { work || shown })
    }

    @Test
    fun `eski ceviri gorunur ama yeniden yapilmaz`() {
        val saved = TranslationTurn.of(view(2, listOf("Camdan ışıklar kayıyor")), on = true, wanted = 2)
        assertTrue(saved.shown)
        assertFalse(saved.work)
        assertTrue(TranslationTurn.of(view(2, listOf("Camdan ışıklar kayıyor")), on = true, wanted = null).shown)
    }
}
