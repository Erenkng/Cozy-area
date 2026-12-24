package com.eren.muzik.youtube

/** Paylaşılan metnin içinden YouTube video ve liste kimliği. Kaynak: docs/ornek/TextRules.java. */
object LinkParser {
    private val VIDEO = Regex(
        "(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:[^\\s#]*&)?v=|shorts/|embed/|live/)|" +
            "music\\.youtube\\.com/watch\\?(?:[^\\s#]*&)?v=)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])",
    )
    private val HOST = Regex("(?:youtube\\.com|youtu\\.be)/")
    private val PLAYLIST = Regex("[?&]list=([A-Za-z0-9_-]{13,})")

    fun videoId(text: String): String? = VIDEO.find(text)?.groupValues?.get(1)

    fun playlistId(text: String): String? =
        if (HOST.containsMatchIn(text)) PLAYLIST.find(text)?.groupValues?.get(1) else null
}
