package com.eren.muzik.translate

import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.db.LyricsDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Şarkı sözünün çevirisi; bir kez yapılır, sözle birlikte saklanır. */
class LyricsTranslation(private val dao: LyricsDao, private val translator: Translator, private val target: String = "tr") {
    sealed interface Result {
        data object Done : Result

        /** Söz zaten Türkçe ya da dili anlaşılmıyor. */
        data object NotNeeded : Result

        /** Önce bu diller inmeli. */
        data class Missing(val languages: List<String>) : Result
    }

    private val turn = Mutex()

    suspend fun ensure(songId: Long, lyrics: Lyrics): Result = turn.withLock {
        val saved = dao.get(songId) ?: return@withLock Result.NotNeeded
        if (saved.translation != null) return@withLock Result.Done
        val lines = lyrics.texts()
        val languages = languagesOf(lines)
        val foreign = languages.filterNotNull().distinct() - target
        if (foreign.isEmpty()) return@withLock Result.NotNeeded
        val missing = foreign.flatMap { translator.missing(it, target) }.distinct()
        if (missing.isNotEmpty()) return@withLock Result.Missing(missing)
        // Her dil kendi satırlarıyla çevrilir; Türkçe satırın altı boş kalır.
        val done = Array(lines.size) { "" }
        foreign.forEach { from ->
            val at = lines.indices.filter { languages[it] == from }
            translator.translate(at.map(lines::get), from, target).forEachIndexed { i, text -> done[at[i]] = text.replace('\n', ' ') }
        }
        val translated = done.joinToString("\n")
        // Bu sırada başka sürüm seçilmiş olabilir; eski sözün çevirisi yeniye yazılmaz.
        if (dao.get(songId)?.content == saved.content) dao.setTranslation(songId, translated)
        Result.Done
    }

    /** Bir satırın çevirisini elle değiştirir; ötekiler kalır. */
    suspend fun edit(songId: Long, line: Int, text: String) = turn.withLock {
        val saved = dao.get(songId) ?: return@withLock
        val lyrics = saved.content?.let(Lyrics::parse) ?: return@withLock
        val now = saved.translation?.split('\n').orEmpty()
        val lines = lyrics.texts().indices.map { now.getOrElse(it) { "" } }.toMutableList()
        if (line !in lines.indices) return@withLock
        lines[line] = text.replace('\n', ' ').trim()
        dao.editTranslation(songId, lines.joinToString("\n"))
    }

    /** Saklanan çeviriler silinir; elle düzeltilenler kalır; ekrana gelen söz yeniden çevrilir. */
    suspend fun clear() = dao.clearTranslations()

    private suspend fun languagesOf(lines: List<String>): List<String?> {
        val known = HashMap<String, String?>()
        val guesses = lines.map { line ->
            val text = line.trim()
            if (text.count(Char::isLetter) < MIN_LETTERS) null else known.getOrPut(text) { translator.languageOf(text) }
        }
        return LineLanguages.assign(lines, guesses, translator.languageOf(lines.joinToString("\n")))
    }

    private companion object {
        /** Daha kısa satırın dili anlaşılmaz ("oh yeah"). */
        const val MIN_LETTERS = 10
    }
}

/** Çevrilecek satırlar, ekrandaki sırayla. */
fun Lyrics.texts(): List<String> = if (timed) lines.map { it.text } else plain.orEmpty().split('\n')
