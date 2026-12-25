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
        override suspend fun replaceTranslation(songId: Long, content: String?, translation: String, source: String) { rows.computeIfPresent(songId) { _, row -> if (row.content == content) row.copy(translation = translation, translationSource = source, translationEdited = false) else row } }
        override suspend fun sameTranslated(songId: Long, content: String) = rows.values.find { it.songId != songId && it.content == content && it.translation != null }
        override suspend fun setTranslation(songId: Long, translation: String, source: String?) { rows[songId] = rows.getValue(songId).copy(translation = translation, translationSource = source) }
        override suspend fun editTranslation(songId: Long, translation: String) { rows[songId] = rows.getValue(songId).copy(translation = translation, translationEdited = true) }
        override suspend fun clearTranslations() = rows.keys.toList().forEach { rows[it] = rows.getValue(it).copy(translation = null) }
        override suspend fun setOffset(songId: Long, offsetMs: Long) = Unit
        override suspend fun target(songId: Long): LyricsTarget? = null
        override suspend fun unsearched(limit: Int) = emptyList<LyricsTarget>()
    }
    private var language: String? = "en"
    private val have = mutableListOf("tr")
    private var byLine: ((String) -> String?)? = null
    private var calls = 0
    private var during: () -> Unit = {}
    private val translator = object : Translator {
        override suspend fun languageOf(text: String) = byLine?.invoke(text) ?: language
        override fun all() = listOf("tr", "es")
        override suspend fun missing(from: String, to: String) = listOf(from, to).filter { it != "en" && it !in have }
        override suspend fun download(language: String) { have += language }
        override suspend fun translate(lines: List<String>, from: String, to: String): List<String> {
            calls++
            during()
            return lines.map { if (it.isBlank()) "" else "$from:$it" }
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
        assertEquals(listOf("en:Rain on the window", "", "en:Cats on the roof"), rows[1]!!.translation!!.split('\n'))
        ensure()
        assertEquals(1, calls)
    }

    @Test
    fun `soz yenilenince ayni satirlar yeniden cevrilmez`() {
        ensure()
        val fresh = Lyrics.parse("[00:01.00]Rain on the window!\n[00:03.00]A brand new line here\n[00:05.00]Cats on the roof")!!
        rows[1] = LyricsTranslation.carry(rows[1], LyricsEntity(1, "found", "lrclib", content = fresh.toText(), fetchedAt = 1))
        assertEquals(listOf("en:Rain on the window", "", "en:Cats on the roof"), rows[1]!!.translation!!.split('\n'))
        assertEquals(LyricsTranslation.HALF, rows[1]!!.translationSource)
        runBlocking { translation.ensure(1, fresh) }
        assertEquals("yalnız yeni satır", listOf("en:Rain on the window", "en:A brand new line here", "en:Cats on the roof"), rows[1]!!.translation!!.split('\n'))
        assertNull(rows[1]!!.translationSource)
        runBlocking { translation.ensure(1, fresh) }
        assertEquals(2, calls)
        // Yalnız zamanları değişen söz çevirisini olduğu gibi taşır.
        val moved = Lyrics.parse("[00:02.00]Rain on the window!\n[00:04.00]A brand new line here\n[00:06.00]Cats on the roof")!!
        val kept = LyricsTranslation.carry(rows[1], LyricsEntity(1, "found", "dosya", content = moved.toText(), fetchedAt = 2))
        assertEquals(rows[1]!!.translation, kept.translation)
        assertNull(kept.translationSource)
        assertNull("bambaşka söz", LyricsTranslation.carry(rows[1], LyricsEntity(1, "found", "x", content = "[00:01.00]Nothing in common", fetchedAt = 3)).translation)
    }

    @Test
    fun `sonradan inen ayni sarki cevirisini hazir bulur`() {
        ensure()
        rows[2] = rows[1]!!.copy(songId = 2, translation = null)
        runBlocking { translation.ensure(2, lyrics) }
        assertEquals(rows[1]!!.translation, rows[2]!!.translation)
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

    private val mixed = Lyrics.parse(
        """[00:01.00]Pencerede yağmur sesi var
[00:02.00]Rain keeps falling on my window
[00:03.00]Hiç uyumadım bu gece yine
[00:04.00]Every little drop is a drum
[00:05.00]Oh yeah
[00:06.00]Lluvia sobre los tejados rojos
[00:07.00]I will count them until the morning
[00:08.00]Sabah olunca susar belki""",
    )!!

    @Test
    fun `iki dilli sarkida her satir kendi dilinden cevrilir`() {
        val english = setOf("Rain", "Every", "I will")
        byLine = { text -> if ('\n' in text) "tr" else if (english.any(text::startsWith)) "en" else if (text.startsWith("Lluvia")) "es" else "tr" }
        rows[1] = LyricsEntity(1, "found", "lrclib", content = mixed.toText(), fetchedAt = 0)
        assertEquals(LyricsTranslation.Result.Done, runBlocking { translation.ensure(1, mixed) })
        val result = rows[1]!!.translation!!.split('\n')
        assertEquals("Türkçe satırın altı boş", "", result[0])
        assertEquals("en:Rain keeps falling on my window", result[1])
        assertEquals("", result[2])
        assertEquals("kısa satır öncekinin dilinde", "en:Oh yeah", result[4])
        assertEquals("tek satırlık tahmine güvenilmez, dil indirtmez", "en:Lluvia sobre los tejados rojos", result[5])
    }

    @Test
    fun `elle duzeltilen satir kalir, otekiler degismez`() {
        ensure()
        runBlocking { translation.edit(1, 2, " Damdaki kediler\n") }
        assertEquals(listOf("en:Rain on the window", "", "Damdaki kediler"), rows[1]!!.translation!!.split('\n'))
        assertTrue(rows[1]!!.translationEdited)
        assertEquals(LyricsTranslation.Result.Done, ensure())
        assertEquals(1, calls)
    }

    private var cloudWorks = true
    private val cloud = object : CloudTranslator {
        var ready = true
        var asked = 0
        override suspend fun ready() = ready
        override suspend fun translate(lines: List<String>, from: String?, to: String, context: String, fast: Boolean): List<String> {
            asked++
            if (!cloudWorks) throw java.io.IOException("yok")
            return lines.map { if (it.isBlank()) "" else "${if (fast) "hızlı" else "bulut"}:$it" }
        }
    }
    private val both = LyricsTranslation(dao, translator, cloud)
    private fun ensureBoth() = runBlocking { both.ensure(1, lyrics) }

    @Test
    fun `bulut varsa telefondaki cevirinin yerini alir, bir kez sorulur`() {
        ensure()
        assertEquals(LyricsTranslation.Result.Done, ensureBoth())
        assertEquals("bulut:Rain on the window", rows[1]!!.translation!!.lines().first())
        ensureBoth()
        assertEquals(1, cloud.asked)
    }

    @Test
    fun `bulut calismazsa telefonda cevrilir, elle duzeltilene dokunulmaz`() {
        cloudWorks = false
        ensureBoth()
        assertEquals("en:Rain on the window", rows[1]!!.translation!!.lines().first())
        runBlocking { both.edit(1, 0, "Benim çevirim") }
        cloudWorks = true
        ensureBoth()
        assertEquals("Benim çevirim", rows[1]!!.translation!!.lines().first())
    }

    @Test
    fun `yenileme secilen modelle yapilir, kendiliginden degismez, olmazsa eskisi kalir`() {
        fun redo(model: TranslationModel) = runBlocking { both.redo(1, lyrics, model) }
        ensureBoth()
        runBlocking { both.edit(1, 0, "Benim çevirim") }
        redo(TranslationModel.FAST)
        assertEquals("hızlı:Rain on the window", rows[1]!!.translation!!.lines().first())
        assertFalse(rows[1]!!.translationEdited)
        redo(TranslationModel.PHONE)
        ensureBoth()
        assertEquals("en:Rain on the window", rows[1]!!.translation!!.lines().first())
        cloudWorks = false
        org.junit.Assert.assertThrows(java.io.IOException::class.java) { redo(TranslationModel.QUALITY) }
        assertEquals("en:Rain on the window", rows[1]!!.translation!!.lines().first())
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
