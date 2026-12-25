package com.eren.muzik.transfer

import com.eren.muzik.core.TextKey

/** Yapıştırılan ya da dosyadan gelen şarkı listesi: başlıklı CSV ya da her satırda "Sanatçı - Şarkı". */
object SongText {
    private val TITLE = setOf("track name", "track", "title", "song", "song name", "name", "sarki", "sarki adi", "parca")
    private val ARTIST = setOf("artist name s", "artist names", "artist name", "artist", "artists", "sanatci", "sanatci adi")
    private val LENGTH = setOf("track duration ms", "duration ms")
    private val NUMBER = Regex("^\\s*\\d{1,4}\\s*[.)]\\s+")
    private val DASH = Regex("\\s+[-–—]\\s+")

    fun parse(text: String): List<TransferTrack> {
        val lines = text.removePrefix("\uFEFF")
        val separator = lines.lineSequence().firstOrNull().orEmpty().let { head -> listOf(',', ';', '\t').maxBy { sign -> head.count { it == sign } } }
        val rows = rows(lines, separator)
        val head = rows.firstOrNull().orEmpty().map(TextKey::norm)
        val title = head.indexOfFirst { it in TITLE }
        val artist = head.indexOfFirst { it in ARTIST }
        if (title < 0 || artist < 0) return plain(lines)
        val length = head.indexOfFirst { it in LENGTH }
        return rows.drop(1).mapNotNull { row ->
            val name = row.getOrNull(title)?.trim().orEmpty()
            // Exportify birden çok sanatçıyı noktalı virgül ya da virgülle ayırır; ilki yeter.
            val who = row.getOrNull(artist)?.split(';', ',')?.first()?.trim().orEmpty()
            if (name.isEmpty()) null else TransferTrack(name, who, row.getOrNull(length)?.trim()?.toLongOrNull() ?: 0)
        }
    }

    private fun plain(text: String): List<TransferTrack> = text.lines().mapNotNull { line ->
        val parts = line.replace(NUMBER, "").trim().split(DASH, limit = 2)
        if (parts.size == 2 && parts.all { it.isNotBlank() }) TransferTrack(parts[1].trim(), parts[0].trim()) else null
    }

    /** Tırnak içinde ayraç, satır sonu ve çift tırnak olabilir. */
    private fun rows(text: String, separator: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i++]
            when {
                quoted && c == '"' && text.getOrNull(i) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                quoted -> cell.append(c)
                c == separator -> { row += cell.toString(); cell.clear() }
                c == '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = mutableListOf() }
                c != '\r' -> cell.append(c)
            }
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) rows += row + cell.toString()
        return rows
    }
}
