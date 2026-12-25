package com.eren.muzik.download

import com.eren.muzik.core.TitleRules
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException

/** yt-dlp'nin yazdığı info.json'dan bize gerekenler. */
data class VideoInfo(
    val rawTitle: String,
    val channel: String?,
    val title: String,
    val artist: String?,
    val album: String?,
    val year: Int?,
    val durationMs: Long?,
) {
    /** "Sanatçı - Ad": dosya sisteminde sorun çıkaracak harfler ve aşırı uzunluk olmadan. */
    fun fileName(): String {
        val name = listOfNotNull(artist, title).joinToString(" - ").replace(FORBIDDEN, " ").replace(Regex("\\s+"), " ").trim(' ', '.')
        // Sınır bayt üzerinden; Türkçe harf 2, emoji 4 bayt. Harfin ortasından kesme.
        var bytes = 0
        val cut = buildString {
            var i = 0
            while (i < name.length) {
                val point = name.codePointAt(i)
                val text = String(Character.toChars(point))
                bytes += text.encodeToByteArray().size
                if (bytes > 180) break
                append(text)
                i += text.length
            }
        }
        return cut.trim(' ', '.').ifEmpty { "Adsız" }
    }

    companion object {
        private val FORBIDDEN = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

        /** [json] okunamazsa eldeki ad ve kanalla yetinir. */
        fun of(json: String?, title: String, channel: String?): VideoInfo {
            val info = try {
                json?.let(Json::parse)
            } catch (_: JsonException) {
                null
            }
            val raw = info?.text("title") ?: title
            val owner = info?.text("channel") ?: info?.text("uploader") ?: channel
            val track = info?.text("track")
            val artist = info?.text("artist")
            // YouTube müzik bilgisini verdiyse o doğrudur; yoksa video adından ayrılır.
            val names = if (track != null && artist != null) TitleRules.Split(artist, track) else TitleRules.split(raw, owner.orEmpty())
            return VideoInfo(
                rawTitle = raw,
                channel = owner,
                title = names.title.ifEmpty { raw },
                artist = names.artist.ifEmpty { null },
                album = info?.text("album"),
                year = info?.int("release_year"),
                durationMs = info?.double("duration")?.times(1000)?.toLong(),
            )
        }
    }
}
