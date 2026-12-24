package com.eren.muzik.lyrics

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.db.LyricsTarget
import kotlin.math.abs

/** Doğru şarkının doğru sürümünü seçer. Zamanlı söz yalnız süre tutuyorsa kullanılır; yoksa kayar. */
object LyricsMatcher {
    private const val SAME_LENGTH_MS = 3_000
    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")
    private val GUEST = Regex("\\s(?:feat|ft|featuring)\\b.*$", RegexOption.IGNORE_CASE)

    class Choice(val sourceId: Long, val instrumental: Boolean, val lyrics: Lyrics?)

    /** En uygun önce. "Başka sürüm" sırayla bunları gezer. */
    fun rank(target: LyricsTarget, candidates: List<LyricsCandidate>): List<Choice> {
        val same = candidates.filter { sameSong(target, it) }
        val fits = same.filter { it.lyrics?.timed == true && target.durationMs > 0 && abs(it.durationMs - target.durationMs) <= SAME_LENGTH_MS }
        val timed = fits.sortedByDescending { candidate ->
            // Aynı şarkının kötü zamanlanmış kopyaları var; başlangıcı çoğunlukla aynı olan güvenilirdir.
            val agree = fits.count { abs(it.start() - candidate.start()) < 1_500 }
            val words = candidate.lyrics!!.lines.any { it.words.isNotEmpty() }
            agree + (if (words) 3.0 else 0.0) - abs(candidate.durationMs - target.durationMs) / 1_000.0
        }.map { Choice(it.id, false, it.lyrics) }
        val plain = same.filter { it !in fits && it.plain != null }
            .sortedBy { abs(it.durationMs - target.durationMs) }
            .map { Choice(it.id, false, Lyrics(emptyList(), it.plain)) }
        val silent = same.filter { it.instrumental && it.lyrics == null }.map { Choice(it.id, true, null) }
        return (timed + plain + silent).distinctBy { it.lyrics?.toText() }
    }

    private fun LyricsCandidate.start() = lyrics?.lines?.firstOrNull { it.text.isNotBlank() }?.startMs ?: 0

    private fun sameSong(target: LyricsTarget, candidate: LyricsCandidate): Boolean {
        val everything = TextKey.norm(listOfNotNull(target.artist, target.title, target.titleRaw).joinToString(" "))
        val artist = TextKey.norm(candidate.artist)
        val own = target.artist?.let(TextKey::norm).orEmpty()
        val artistFits = artist.isNotEmpty() && (artist == own || " $artist " in " $everything " || own.length >= 3 && " $own " in " $artist ")
        if (!artistFits) return false
        val title = base(target.title)
        // Kayıtlarda "Sanatçı - Şarkı" diye yazılmış adlar da var.
        val names = listOf(candidate.title, candidate.title.substringAfter(" - "))
        return title.isNotEmpty() && names.any { base(it) == title }
    }

    private fun base(title: String) = TextKey.norm(title.replace(GUEST, "").replace(BRACKETS, "")).ifEmpty { TextKey.norm(title) }
}
