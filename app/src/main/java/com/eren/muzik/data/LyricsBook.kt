package com.eren.muzik.data

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.WordBook

/** Sözünde aranan geçen şarkı ve geçtiği satır. [sure] sözcüklerin neredeyse hepsi, sırasıyla orada. */
data class LyricHit(val songId: Long, val line: String, val sure: Boolean = false)

/**
 * Sözlerin içinde arama. Yanlış ya da eksik hatırlanan söz de bulunur: üç ve daha çok sözcükte dörtte biri tutmasa da olur,
 * söz iki satıra bölünmüş olabilir. Bir iki sözcükte ise yan yana ve olduğu gibi geçmeleri istenir; yoksa her şarkı çıkardı.
 */
class LyricsBook(songs: List<Pair<Long, List<String>>>) {
    private class Page(val songId: Long, val lines: List<String>, val words: List<IntArray>)

    private val book = WordBook()
    private val pages = songs.map { (id, lines) -> lines.filter { it.isNotBlank() }.let { own -> Page(id, own, own.map { book.line(TextKey.norm(it)) }) } }

    fun find(query: String, most: Int = 20): List<LyricHit> {
        val typed = WordBook.split(TextKey.norm(query))
        if (typed.sumOf { it.length } < 3) return emptyList()
        val few = typed.size < 3
        val like = typed.mapIndexed { i, word -> book.like(word, i == typed.lastIndex, if (few) 0.85 else WordBook.LIKE) }
        val weights = typed.map { if (it.length >= 4) 1.0 else if (it.length == 3) 0.6 else 0.35 }
        val whole = weights.sum()
        return pages.mapNotNull { page ->
            var best = 0.0
            var hit: LyricHit? = null
            for (i in page.words.indices) {
                val score = if (few) phrase(page.words[i], like) else spread(page.words[i], page.words.getOrNull(i + 1), like, weights, whole)
                if (score <= best) continue
                best = score
                hit = LyricHit(page.songId, if (few) page.lines[i] else shown(page, i, like, weights, whole), sure = if (few) score > 1 else score >= SURE)
            }
            hit?.let { it to best }
        }.sortedByDescending { it.second }.take(most).map { it.first }
    }

    /** Yan yana geçiyorsa 1; satırın başındaysa az fazlası. */
    private fun phrase(line: IntArray, like: List<BooleanArray>): Double {
        for (at in 0..line.size - like.size) if (like.indices.all { like[it][line[at + it]] }) return if (at == 0) 1.1 else 1.0
        return 0.0
    }

    /** Sözcüklerin payı ve sırası; yetmiyorsa 0. Bir satır ile ardındaki birlikte okunur. */
    private fun spread(line: IntArray, next: IntArray?, like: List<BooleanArray>, weights: List<Double>, whole: Double): Double {
        val both = if (next == null) line else line + next
        val share = like.indices.sumOf { i -> if (both.any { like[i][it] }) weights[i] else 0.0 } / whole
        if (share < LEAST) return 0.0
        // En uzun ortak sıra: aynı sözcükler başka düzende geçiyorsa başka bir sözdür.
        var row = IntArray(both.size + 1)
        for (one in like) {
            val now = IntArray(both.size + 1)
            for (j in both.indices) now[j + 1] = if (one[both[j]]) row[j] + 1 else maxOf(row[j + 1], now[j])
            row = now
        }
        val order = row[both.size].toDouble() / like.size
        return if (order < 0.5) 0.0 else share + order
    }

    /** İki satırdan hangisi yetiyorsa o; ikisi de gerekiyorsa ikisi. */
    private fun shown(page: Page, i: Int, like: List<BooleanArray>, weights: List<Double>, whole: Double): String {
        fun share(line: IntArray) = like.indices.sumOf { k -> if (line.any { like[k][it] }) weights[k] else 0.0 } / whole
        val next = page.words.getOrNull(i + 1) ?: return page.lines[i]
        val first = share(page.words[i])
        val second = share(next)
        val both = share(page.words[i] + next)
        return if (first >= both - 0.01) page.lines[i] else if (second >= both - 0.01) page.lines[i + 1] else "${page.lines[i]} / ${page.lines[i + 1]}"
    }

    private companion object {
        const val LEAST = 0.72
        const val SURE = 1.75
    }
}
