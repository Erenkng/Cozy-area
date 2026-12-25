package com.eren.muzik.lyrics

import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.LyricWord
import com.eren.muzik.data.Lyrics

/**
 * LRCLIB'in "lyricsfile" biçimi: YAML'ın küçük bir parçası, kelime zamanlarını da taşır. Yalnız `lines:` bölümü
 * okunur. 161 gerçek cevapla denendi (24.12.2026).
 */
object LyricsFile {
    private val FIELD = Regex("^( *)(- )?([a-z_]+):(?: (.*))?$")

    fun parse(text: String): Lyrics? {
        val lines = mutableListOf<LyricLine>()
        val words = mutableListOf<LyricWord>()
        var line: String? = null
        var lineStart: Long? = null
        var lineEnd: Long? = null
        var word: String? = null
        fun closeLine() {
            val start = lineStart
            val shown = line
            if (start != null && shown != null) {
                // Son satırdan ya da uzun aradan önce sözün bittiği yer boş satırla işaretlenir.
                val previousEnd = lines.lastOrNull()?.takeIf { it.text.isEmpty() }
                if (previousEnd != null && previousEnd.startMs >= start - GAP_MS) lines.removeAt(lines.lastIndex)
                lines += LyricLine(start, if (words.isEmpty()) shown else words.joinToString("") { it.text }.trimEnd(), words.toList())
                lineEnd?.let { if (shown.isNotEmpty() && it > start) lines += LyricLine(it, "") }
            }
            words.clear()
            line = null
            lineStart = null
            lineEnd = null
        }
        var inLines = false
        for (raw in text.lineSequence()) {
            val field = FIELD.find(raw)
            if (field == null) {
                if (inLines && raw.isNotEmpty() && raw[0] != ' ') inLines = false
                continue
            }
            val (indent, dash, name, value) = field.destructured
            val depth = indent.length + dash.length
            if (depth == 0) {
                if (inLines) closeLine()
                inLines = name == "lines"
            } else if (inLines && depth == 2) {
                if (dash.isNotEmpty()) closeLine()
                when (name) {
                    "text" -> line = scalar(value)
                    "start_ms" -> lineStart = value.toLongOrNull()
                    "end_ms" -> lineEnd = value.toLongOrNull()
                }
            } else if (inLines && depth == 4) {
                when (name) {
                    "text" -> word = scalar(value)
                    "start_ms" -> {
                        val shown = word
                        val start = value.toLongOrNull()
                        if (shown != null && start != null) words += LyricWord(start, shown)
                        word = null
                    }
                }
            }
        }
        if (inLines) closeLine()
        return if (lines.any { it.text.isNotBlank() }) Lyrics(lines, null) else null
    }

    private fun scalar(value: String): String = when {
        value.length >= 2 && value.startsWith('\'') && value.endsWith('\'') -> value.substring(1, value.length - 1).replace("''", "'")
        value.length >= 2 && value.startsWith('"') && value.endsWith('"') ->
            value.substring(1, value.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        else -> value
    }

    /** Bundan kısa sözsüz ara gösterilmez. */
    private const val GAP_MS = 4_000
}
