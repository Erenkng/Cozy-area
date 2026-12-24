package com.eren.muzik.translate

import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.db.LyricsDao
import com.eren.muzik.data.db.LyricsEntity
import com.eren.muzik.data.db.LyricsTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Sözler bu test için uyduruldu. */
class LyricsTranslationTest {
    private val rows = mutableMapOf<Long, LyricsEntity>()
    private val dao = object : LyricsDao {
        override fun observe(songId: Long): Flow<LyricsEntity?> = flowOf(rows[songId])
        override suspend fun get(songId: Long) = rows[songId]
        override suspend fun save(lyrics: LyricsEntity) { rows[lyrics.songId] = lyrics }
        override suspend fun setTranslation(songId: Long, translation: String) { rows[songId] = rows.getValue(songId).copy(translation = translation) }
        override suspend fun setOffset(songId: Long, offsetMs: Long) = Unit
        override suspend fun target(songId: Long): LyricsTarget? = null
        override suspend fun unsearched(limit: Int) = emptyList<LyricsTarget>()
    }
    private var language: String? = "en"
    private val have = mutableListOf("tr")
    private var calls = 0
    private var during: () -> Unit = {}
    private val translator = object : Translator {
        override suspend fun languageOf(text: String) = language
        override suspend fun missing(from: String, to: String) = listOf(from, to).filter { it != "en" && it !in have }
        override suspend fun download(language: String) { have += language }
        override suspend fun translate(lines: List<String>, from: String, to: String): List<String> {
            calls++
            during()
            return lines.map { if (it.isBlank()) "" else "tr:$it" }
        }
        override suspend fun downloaded() = have
        override suspend fun delete(language: String) { have -= language }
    }
    private val translation = LyricsTranslation(dao, translator)
    private val lyrics = Lyrics.parse("[00:01.00]Rain on the window\n[00:03.00]\n[00:05.00]Cats on the roof")!!

    private fun ensure() = runBlocking { translation.ensure(1, lyrics) }

    init {
        rows[1] = LyricsEntity(1, "found", "lrclib", content = lyrics.toText(), fetchedAt = 0)
    }

    @Test
    fun `satirlar ayni sirada cevrilir ve bir kez yapilir`() {
        assertEquals(LyricsTranslation.Result.Done, ensure())
        assertEquals(listOf("tr:Rain on the window", "", "tr:Cats on the roof"), rows[1]!!.translation!!.split('\n'))
        ensure()
        assertEquals(1, calls)
    }

    @Test
    fun `turkce ya da anlasilmayan soz cevrilmez`() {
        listOf("tr", null).forEach {
            language = it
            assertEquals(LyricsTranslation.Result.NotNeeded, ensure())
        }
        assertEquals(0, calls)
    }

    @Test
    fun `dil inmemisse hangisi oldugu soylenir`() {
        language = "es"
        have.clear()
        assertEquals(LyricsTranslation.Result.Missing(listOf("es", "tr")), ensure())
        runBlocking { listOf("es", "tr").forEach { translator.download(it) } }
        assertEquals(LyricsTranslation.Result.Done, ensure())
    }

    @Test
    fun `bu sirada baska soz secildiyse eskisinin cevirisi yazilmaz`() {
        during = { rows[1] = rows.getValue(1).copy(content = "başka") }
        ensure()
        assertNull(rows[1]!!.translation)
    }

    /** Eren'in onayı bu şartla verildi; satırlar silinirse test kalır. */
    @Test
    fun `istatistik gonderen parcalar manifestte cikarilir`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        listOf("TransportBackendDiscovery", "JobInfoSchedulerService", "AlarmManagerSchedulerBroadcastReceiver").forEach {
            assertTrue(it, Regex("$it\"\\s+tools:node=\"remove\"").containsMatchIn(manifest))
        }
        assertFalse(File("build.gradle.kts").readText().contains("analytics"))
    }
}
