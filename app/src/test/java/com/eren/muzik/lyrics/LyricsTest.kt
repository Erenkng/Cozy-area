package com.eren.muzik.lyrics

import com.eren.muzik.core.Clock
import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.LyricWord
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.db.LyricsDao
import com.eren.muzik.data.db.LyricsEntity
import com.eren.muzik.data.db.LyricsTarget
import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.player.EmbeddedLyrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val DAY = 24 * 60 * 60 * 1000L

/** Sözler bu test için uyduruldu. */
class LyricsTest {
    private val file = """
        version: '1.0'
        metadata:
          title: Test
          duration_ms: 60000
        lines:
        - text: Masada bardak, camda buğu
          start_ms: 10000
          end_ms: 13000
          words:
          - text: 'Masada '
            start_ms: 10000
          - text: 'bardak, '
            start_ms: 11000
          - text: 'camda '
            start_ms: 12000
          - text: buğu
            start_ms: 12500
        - text: 'Kedi: "miyav", ''mırr'''
          start_ms: 13200
          end_ms: 15000
        - text: ''
          start_ms: 15000
          end_ms: 30000
        - text: Son satır
          start_ms: 30000
          end_ms: 33000

        plain: |-
          Masada bardak, camda buğu
          lines: bu satır alan değil
    """.trimIndent()

    @Test
    fun `lrclib dosyasi kelime zamanlariyla okunur`() {
        val lines = LyricsFile.parse(file)!!.lines
        assertEquals(listOf("Masada bardak, camda buğu", "Kedi: \"miyav\", 'mırr'", "", "Son satır", ""), lines.map { it.text })
        assertEquals(LyricWord(11_000, "bardak, "), lines[0].words[1])
        assertEquals(listOf(10_000L, 13_200L, 15_000L, 30_000L, 33_000L), lines.map { it.startMs })
        assertNull(LyricsFile.parse("version: '1.0'\nplain: |-\n  düz"))
    }

    @Test
    fun `kaydedilen metin ayni sozu geri verir`() {
        val lyrics = LyricsFile.parse(file)!!
        assertEquals(lyrics, Lyrics.parse(lyrics.toText()))
    }

    @Test
    fun `lrc cesitleri okunur`() {
        val lyrics = Lyrics.parse("[ar:Biri]\n[01:02.50]İki\n[00:01.5][00:09:25] Bir \n[00:05]")!!
        assertEquals(listOf(1_500L to "Bir", 5_000L to "", 9_250L to "Bir", 62_500L to "İki"), lyrics.lines.map { it.startMs to it.text })
        assertEquals("Düz\nsöz", Lyrics.parse("[ti:Ad]\nDüz\nsöz\n")!!.plain)
        assertNull(Lyrics.parse("  \n"))
        assertNull(Lyrics.parse("[00:01.00]\n[00:02.00]"))
    }

    private fun candidate(id: Long, title: String = "Pencere", artist: String = "Kum Saati", seconds: Int = 200, start: Long? = 10_000, words: Boolean = false) =
        LyricsCandidate(
            id, title, artist, seconds * 1000L, false,
            start?.let { Lyrics(listOf(LyricLine(it, "satır $id", if (words) listOf(LyricWord(it, "satır $id")) else emptyList())), null) } ?: Lyrics(emptyList(), "düz $id"),
            "düz $id",
        )

    private fun target(title: String = "Pencere", artist: String? = "Kum Saati", ms: Long = 200_500, raw: String = title) = LyricsTarget(1, title, raw, artist, ms)
    private fun best(target: LyricsTarget, vararg candidates: LyricsCandidate) = LyricsMatcher.rank(target, candidates.toList()).firstOrNull()

    @Test
    fun `baska sarki ya da sanatci kabul edilmez`() {
        assertNull(best(target(), candidate(1, title = "Pencereler"), candidate(2, artist = "Mavi Kedi")))
        assertEquals(1L, best(target("PENCERE (Akustik)", "KUM SAATİ"), candidate(1, title = "Kum Saati - Pencere"))?.sourceId)
        assertEquals(1L, best(target("Pencere", "Bir Plak Şirketi", raw = "Kum Saati - Pencere (Official Video)"), candidate(1))?.sourceId)
    }

    @Test
    fun `sure tutmuyorsa zaman kullanilmaz`() {
        val choice = best(target(), candidate(1, seconds = 230))!!
        assertFalse(choice.lyrics!!.timed)
        assertTrue(best(target(), candidate(1, seconds = 230), candidate(2, seconds = 201))!!.lyrics!!.timed)
        assertFalse("süre bilinmiyor", best(target(ms = 0), candidate(1))!!.lyrics!!.timed)
    }

    @Test
    fun `kelime zamanli olan ve cogunlukla uyusan secilir`() {
        assertEquals(2L, best(target(), candidate(1), candidate(2, words = true), candidate(3))?.sourceId)
        assertEquals(3L, best(target(), candidate(1, start = 40_000), candidate(3, start = 10_200), candidate(4, start = 10_000, seconds = 202))?.sourceId)
    }

    private val clock = object : Clock {
        var now = 1_000 * DAY
        override fun elapsedMs() = now
        override fun wallMs() = now
    }
    private val rows = mutableMapOf<Long, LyricsEntity>()
    private val dao = object : LyricsDao {
        override fun observe(songId: Long): Flow<LyricsEntity?> = flowOf(rows[songId])
        override suspend fun get(songId: Long) = rows[songId]
        override suspend fun save(lyrics: LyricsEntity) { rows[lyrics.songId] = lyrics }
        override suspend fun setOffset(songId: Long, offsetMs: Long) { rows[songId] = rows.getValue(songId).copy(offsetMs = offsetMs) }
        override suspend fun editTranslation(songId: Long, translation: String) = Unit
            override suspend fun clearTranslations() = Unit
            override suspend fun replaceTranslation(songId: Long, content: String?, translation: String, source: String) = Unit
            override suspend fun setTranslation(songId: Long, translation: String, source: String?) { rows[songId] = rows.getValue(songId).copy(translation = translation) }
        override suspend fun sameTranslated(songId: Long, content: String) = null
        override suspend fun target(songId: Long) = this@LyricsTest.target()
        override suspend fun unsearched(limit: Int) = listOf(target().copy(id = 1), target().copy(id = 2)).take(limit)
    }
    private var answers = listOf(candidate(1), candidate(2, start = 20_000))
    private var failure: IOException? = null
    private var asked = 0
    private var allowed = true
    private val source = object : LyricsSource {
        override suspend fun search(artist: String, title: String) = search(title)
        override suspend fun search(text: String): List<LyricsCandidate> {
            asked++
            failure?.let { throw it }
            return answers
        }
    }
    private val repo = LyricsRepo(dao, source, clock) { allowed }
    private suspend fun saved() = repo.lyrics(1).first()

    @Test
    fun `bir kez bulunur, sonra internetsiz okunur`() = runBlocking {
        repo.fetch(1)
        failure = IOException("çevrimdışı")
        repo.fetch(1)
        assertEquals(1, asked)
        assertTrue(saved()!!.lyrics!!.timed)
        repo.setOffset(1, 500)
        assertEquals(500, saved()!!.offsetMs)
    }

    @Test
    fun `bulunamayan iki hafta sonra yeniden aranir, baglanti hatasi bulunamadi sayilmaz`() = runBlocking {
        failure = IOException()
        assertThrows(IOException::class.java) { runBlocking { repo.fetch(1) } }
        assertNull(saved())
        failure = null
        answers = emptyList()
        repo.fetch(1)
        assertEquals(LyricsState.NONE, saved()!!.state)
        val before = asked
        repo.fetch(1)
        assertEquals(before, asked)
        clock.now += 15 * DAY
        repo.fetch(1)
        assertTrue(asked > before)
    }

    @Test
    fun `izin yoksa istek gitmez, yanlis denen geri gelmez`() = runBlocking {
        allowed = false
        repo.fetch(1)
        repo.fill(5)
        assertEquals(0, asked)
        allowed = true
        repo.fetch(1)
        repo.hide(1)
        clock.now += 100 * DAY
        repo.fetch(1)
        assertNull(saved()!!.lyrics)
        repo.fetch(1, force = true)
        assertTrue(saved()!!.lyrics!!.timed)
    }

    @Test
    fun `baska surum sirayla gezilir`() = runBlocking {
        repo.fetch(1)
        val first = rows[1]!!.sourceId
        assertTrue(repo.nextVersion(1))
        assertTrue(rows[1]!!.sourceId != first)
        answers = answers.take(0)
        assertFalse(repo.nextVersion(1))
    }

    @Test
    fun `dosyadaki duz metin internetteki zamanli sozu ezmez, zamanlisi ezer`() = runBlocking {
        repo.saveEmbedded(1, "dosyadaki söz")
        assertEquals("dosyadaki söz", saved()!!.lyrics!!.plain)
        rows.clear()
        repo.fetch(1)
        repo.saveEmbedded(1, "dosyadaki söz")
        assertFalse(saved()!!.fromFile)
    }

    @Test
    fun `mp3 etiketindeki soz cozulur`() {
        fun frame(encoding: Int, charset: java.nio.charset.Charset, zero: Int) =
            byteArrayOf(encoding.toByte()) + "tur".toByteArray() + "açıklama".toByteArray(charset) + ByteArray(zero) + "Çay ılık".toByteArray(charset)
        assertEquals("Çay ılık", EmbeddedLyrics.decode(frame(3, Charsets.UTF_8, 1)))
        assertEquals("Çay ılık", EmbeddedLyrics.decode(frame(1, Charsets.UTF_16, 2)))
        assertNull(EmbeddedLyrics.decode(byteArrayOf(3, 1)))
    }

    @Test
    fun `servis cevabi okunur, hatasi ayrilir`() {
        val lyricsFile = "lines:\\n- text: Bir iki\\n  start_ms: 1000\\n  end_ms: 2000\\n"
        var answer = 200 to """[{"id":7,"trackName":"Ad","artistName":"Biri","duration":201.4,"instrumental":false,"plainLyrics":"Bir iki","lyricsfile":"$lyricsFile"},{"id":8,"trackName":"Ad","artistName":"Biri","duration":1.0,"instrumental":true}]"""
        FakeServer { answer }.use { server ->
            val api = LrcLib(Http(allowPlain = true), server.url)
            val found = runBlocking { api.search("Çay & Şeker", "Ad") }
            assertEquals(listOf(7L, 8L), found.map { it.id })
            assertTrue(found[0].lyrics!!.timed && found[1].instrumental && found[1].lyrics == null)
            assertEquals("/search?artist_name=%C3%87ay%20%26%20%C5%9Eeker&track_name=Ad", server.requests[0].path)
            answer = 429 to ""
            assertThrows(LyricsBusy::class.java) { runBlocking { api.search("x") } }
        }
        assertNull(LrcLib(Http()).candidate(Json.parse("{}")))
    }
}
