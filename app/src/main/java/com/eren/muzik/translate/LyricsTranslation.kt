package com.eren.muzik.translate

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.db.LyricsEntity
import java.io.IOException
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.db.LyricsDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Şarkı sözünün çevirisi; bir kez yapılır, sözle birlikte saklanır. */
class LyricsTranslation(private val dao: LyricsDao, private val translator: Translator, private val cloud: CloudTranslator? = null, private val model: suspend () -> TranslationModel = { TranslationModel.QUALITY }, private val target: String = "tr") {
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
        val chosen = model()
        // Kullanıcının yenilediği çeviri olduğu gibi kalır; yalnız telefonun kendiliğinden yaptığı DeepL ile iyileşir.
        val half = saved.translationSource == HALF
        val improves = !saved.translationEdited && (saved.translation == null || saved.translationSource == null || half)
        val better = cloud?.takeIf { chosen != TranslationModel.PHONE && improves && it.ready() }
        if (saved.translation != null && better == null && !half) return@withLock Result.Done
        if (saved.translation == null) saved.content?.let { dao.sameTranslated(songId, it) }?.takeIf { it.translationSource != HALF }?.let {
            store(songId, saved, it.translation!!, it.translationSource)
            return@withLock Result.Done
        }
        val lines = lyrics.texts()
        // Sözün yeni sürümünde duran satırların çevirisi elde; yalnız kalanlar çevrilir.
        val kept = if (half) saved.translation!!.split('\n') else emptyList()
        val languages = languagesOf(lines)
        val foreign = languages.filterNotNull().distinct() - target
        if (foreign.isEmpty()) return@withLock Result.NotNeeded
        if (better != null) {
            val done = try {
                fill(lines, languages, foreign, kept) { some, from -> better.translate(some, from, target, lines.joinToString("\n"), chosen == TranslationModel.FAST) }
            } catch (_: IOException) {
                // İnternet yok ya da hak bitti: telefondaki çevirmen sürer.
                null
            }
            if (done != null) {
                store(songId, saved, done, chosen.source)
                return@withLock Result.Done
            }
            if (saved.translation != null && !half) return@withLock Result.Done
        }
        val missing = foreign.flatMap { translator.missing(it, target) }.distinct()
        if (missing.isNotEmpty()) return@withLock Result.Missing(missing)
        store(songId, saved, fill(lines, languages, foreign, kept) { some, from -> translator.translate(some, from, target) }, null)
        Result.Done
    }

    /**
     * Kullanıcı istedi: söz [chosen] ile yeniden çevrilir, elle düzeltilenler dahil eskisinin yerini alır. Olmazsa
     * IOException; eski çeviri yerinde kalır.
     */
    suspend fun redo(songId: Long, lyrics: Lyrics, chosen: TranslationModel): Result = turn.withLock {
        val saved = dao.get(songId) ?: return@withLock Result.NotNeeded
        val lines = lyrics.texts()
        val languages = languagesOf(lines)
        val foreign = languages.filterNotNull().distinct() - target
        if (foreign.isEmpty()) return@withLock Result.NotNeeded
        val done = if (chosen == TranslationModel.PHONE) {
            val missing = foreign.flatMap { translator.missing(it, target) }.distinct()
            if (missing.isNotEmpty()) return@withLock Result.Missing(missing)
            fill(lines, languages, foreign) { some, from -> translator.translate(some, from, target) }
        } else {
            val online = cloud ?: throw DeepLException(DeepLProblem.NO_KEY)
            fill(lines, languages, foreign) { some, from -> online.translate(some, from, target, lines.joinToString("\n"), chosen == TranslationModel.FAST) }
        }
        dao.replaceTranslation(songId, saved.content, done, chosen.source)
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

    /** Her dil kendi satırlarıyla çevrilir; Türkçe satırın altı boş kalır. */
    private suspend fun fill(lines: List<String>, languages: List<String?>, foreign: List<String>, kept: List<String> = emptyList(), translate: suspend (List<String>, String) -> List<String>): String {
        val done = Array(lines.size) { kept.getOrElse(it) { "" } }
        foreign.forEach { from ->
            val at = lines.indices.filter { languages[it] == from && done[it].isBlank() }
            if (at.isNotEmpty()) translate(at.map(lines::get), from).forEachIndexed { i, text -> done[at[i]] = text.replace('\n', ' ') }
        }
        return done.joinToString("\n")
    }

    /** Bu sırada başka sürüm seçilmiş ya da satır elle düzeltilmiş olabilir; o zaman yazılmaz. */
    private suspend fun store(songId: Long, before: LyricsEntity, translation: String, source: String?) {
        val now = dao.get(songId)
        if (now?.content == before.content && now?.translationEdited == false) dao.setTranslation(songId, translation, source)
    }

    private suspend fun languagesOf(lines: List<String>): List<String?> {
        val known = HashMap<String, String?>()
        val guesses = lines.map { line ->
            val text = line.trim()
            if (text.count(Char::isLetter) < MIN_LETTERS) null else known.getOrPut(text) { translator.languageOf(text) }
        }
        return LineLanguages.assign(lines, guesses, translator.languageOf(lines.joinToString("\n")))
    }

    companion object {
        /** Daha kısa satırın dili anlaşılmaz ("oh yeah"). */
        private const val MIN_LETTERS = 10

        /** Çevirinin kaynağı yerine: satırların bir kısmı önceki sürümden kaldı, gerisi bekliyor. */
        const val HALF = "yarim"

        /**
         * Sözün yerine yenisi gelirken çeviri atılmaz: aynı kalan satırlar çevirisini korur. Hepsi aynıysa çeviri
         * tamdır, değilse [HALF]; hiçbiri tutmuyorsa yoktur.
         */
        fun carry(old: LyricsEntity?, fresh: LyricsEntity): LyricsEntity {
            val had = old?.translation?.split('\n') ?: return fresh
            val before = old.content?.let(Lyrics::parse)?.texts() ?: return fresh
            val after = fresh.content?.let(Lyrics::parse)?.texts() ?: return fresh
            val known = HashMap<String, String>()
            before.forEachIndexed { i, line -> known.putIfAbsent(TextKey.norm(line), had.getOrElse(i) { "" }) }
            val lines = after.map { known[TextKey.norm(it)] }
            if (lines.none { !it.isNullOrBlank() }) return fresh
            val whole = after.indices.all { lines[it] != null || after[it].none(Char::isLetter) } && old.translationSource != HALF
            return fresh.copy(translation = lines.joinToString("\n") { it.orEmpty() }, translationEdited = old.translationEdited && whole, translationSource = if (whole) old.translationSource else HALF)
        }
    }
}

/** Çevrilecek satırlar, ekrandaki sırayla. */
fun Lyrics.texts(): List<String> = if (timed) lines.map { it.text } else plain.orEmpty().split('\n')
