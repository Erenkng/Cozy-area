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
        val from = translator.languageOf(lines.joinToString("\n"))
        if (from == null || from == target) return@withLock Result.NotNeeded
        val missing = translator.missing(from, target)
        if (missing.isNotEmpty()) return@withLock Result.Missing(missing)
        val translated = translator.translate(lines, from, target).joinToString("\n") { it.replace('\n', ' ') }
        // Bu sırada başka sürüm seçilmiş olabilir; eski sözün çevirisi yeniye yazılmaz.
        if (dao.get(songId)?.content == saved.content) dao.setTranslation(songId, translated)
        Result.Done
    }
}

/** Çevrilecek satırlar, ekrandaki sırayla. */
fun Lyrics.texts(): List<String> = if (timed) lines.map { it.text } else plain.orEmpty().split('\n')
