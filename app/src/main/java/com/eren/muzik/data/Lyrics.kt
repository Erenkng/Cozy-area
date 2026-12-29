package com.eren.muzik.data

import java.util.Locale

/** [text] sonundaki boşlukla birlikte. */
data class LyricWord(val startMs: Long, val text: String)

/** Boş [text], sözsüz bölümün başıdır. [words] doluysa kelime kelime zamanlıdır ve birleşimi [text] eder. */
data class LyricLine(val startMs: Long, val text: String, val words: List<LyricWord> = emptyList())

/** [lines] boşsa söz zamansızdır, [plain] okunur. */
data class Lyrics(val lines: List<LyricLine>, val plain: String?) {
    val timed get() = lines.isNotEmpty()

    /** Boş olmayan satırlar; söz zamansızsa düz metninkiler. */
    fun rows(): List<String> = (if (timed) lines.map { it.text } else plain.orEmpty().lines()).map { it.trim() }.filter { it.isNotEmpty() }

    /** Yaygın LRC biçimi; kelime zamanı varsa `<dd:ss.xxx>` ile. Böyle saklanır, dosyaya da böyle gömülebilir. */
    fun toText(): String = if (!timed) {
        plain.orEmpty()
    } else {
        lines.joinToString("\n") { line ->
            "[${stamp(line.startMs)}]" + if (line.words.isEmpty()) line.text else line.words.joinToString("") { "<${stamp(it.startMs)}>${it.text}" }
        }
    }

    /** Paylaşılan .lrc dosyası: başında adı, zamanı [offsetMs] kadar erkene alınmış. */
    fun toFile(title: String, artist: String?, offsetMs: Long): String {
        fun early(ms: Long) = (ms - offsetMs).coerceAtLeast(0)
        val moved = if (offsetMs == 0L) this else copy(lines = lines.map { line -> line.copy(startMs = early(line.startMs), words = line.words.map { it.copy(startMs = early(it.startMs)) }) })
        return "[ti:$title]\n[ar:${artist.orEmpty()}]\n${moved.toText()}\n"
    }

    companion object {
        private val STAMP = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        private val WORD = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>")
        private val TAG = Regex("^\\[(?:ar|ti|al|au|by|la|re|ve|length|offset|id|tool|#).*]$", RegexOption.IGNORE_CASE)

        /** LRC ya da düz metin; hiç söz yoksa null. */
        fun parse(text: String): Lyrics? {
            val lines = mutableListOf<LyricLine>()
            for (raw in text.lineSequence()) {
                var rest = raw.trim()
                val starts = mutableListOf<Long>()
                // Nakarat aynı satırda birkaç zamanla yazılabilir.
                while (true) {
                    val stamp = STAMP.matchAt(rest, 0) ?: break
                    starts += stamp.ms()
                    rest = rest.substring(stamp.range.last + 1).trimStart()
                }
                if (starts.isEmpty()) continue
                val words = words(rest)
                val shown = if (words.isEmpty()) rest else words.joinToString("") { it.text }
                // Tekrarlanan satırda kelime zamanı yalnız birine uyar.
                starts.forEach { lines += LyricLine(it, shown, if (starts.size == 1) words else emptyList()) }
            }
            if (lines.any { it.text.isNotBlank() }) return Lyrics(lines.sortedBy { it.startMs }, null)
            val plain = text.lineSequence().map { it.trim() }.filterNot { TAG.matches(it) }.joinToString("\n").trim()
            return if (plain.isEmpty() || lines.isNotEmpty()) null else Lyrics(emptyList(), plain)
        }

        private fun words(text: String): List<LyricWord> {
            val stamps = WORD.findAll(text).toList()
            return stamps.mapIndexedNotNull { i, stamp ->
                val end = stamps.getOrNull(i + 1)?.range?.first ?: text.length
                text.substring(stamp.range.last + 1, end).takeIf { it.isNotEmpty() }?.let { LyricWord(stamp.ms(), it) }
            }
        }

        private fun MatchResult.ms(): Long {
            val (minutes, seconds, fraction) = destructured
            return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + fraction.padEnd(3, '0').toLong()
        }

        private fun stamp(ms: Long) = String.format(Locale.ROOT, "%02d:%02d.%03d", ms / 60_000, ms / 1_000 % 60, ms % 1_000)
    }
}

/** Şarkının kayıtlı sözü. [offsetMs] artıysa söz erken gelir. */
data class SongLyrics(
    val state: LyricsState,
    val lyrics: Lyrics?,
    val offsetMs: Long,
    val fromFile: Boolean,
    /** Türkçesi, sözün satırlarıyla aynı sırada; çevrilmediyse null. */
    val translation: List<String>? = null,
    /** TranslationModel.source; null: telefon. */
    val translatedBy: String? = null,
    val translationEdited: Boolean = false,
)

enum class LyricsState(val dbName: String) {
    FOUND("found"),
    NONE("none"),
    INSTRUMENTAL("instrumental"),

    /** Kullanıcı yanlış dedi; kendiliğinden bir daha aranmaz. */
    HIDDEN("hidden"),
}
