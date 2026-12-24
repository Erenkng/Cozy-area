package com.eren.muzik.lyrics

import com.eren.muzik.data.Lyrics
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import java.io.IOException

/** Bir kaydın sözü. [lyrics] null ise yalnız sözsüz olduğu biliniyordur. */
class LyricsCandidate(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val instrumental: Boolean,
    val lyrics: Lyrics?,
    /** Zamanlı söz başka sürümün süresine aitse kullanılacak düz metin. */
    val plain: String?,
)

class LyricsBusy : IOException("Söz servisi meşgul")

interface LyricsSource {
    suspend fun search(artist: String, title: String): List<LyricsCandidate>
    suspend fun search(text: String): List<LyricsCandidate>
}

/** lrclib.net: hesapsız, anahtarsız. Yalnız şarkının ve sanatçının adı gider. */
class LrcLib(private val http: Http, private val base: String = "https://lrclib.net/api") : LyricsSource {
    override suspend fun search(artist: String, title: String) =
        get("search?artist_name=${Http.encode(artist)}&track_name=${Http.encode(title)}")

    override suspend fun search(text: String) = get("search?q=${Http.encode(text)}")

    private suspend fun get(path: String): List<LyricsCandidate> {
        val answer = http.get("$base/$path")
        return when (answer.code) {
            // Cevap çıplak dizidir.
            200 -> Json.parse("{\"a\":${answer.text}}").objects("a").mapNotNull(::candidate)
            404 -> emptyList()
            429, 503 -> throw LyricsBusy()
            else -> throw IOException("Söz servisi: ${answer.code}")
        }
    }

    internal fun candidate(entry: JsonObject): LyricsCandidate? {
        val timed = entry.text("lyricsfile")?.let(LyricsFile::parse) ?: entry.text("syncedLyrics")?.let(Lyrics::parse)?.takeIf { it.timed }
        val plain = entry.text("plainLyrics")
        return LyricsCandidate(
            id = entry.int("id")?.toLong() ?: return null,
            title = entry.text("trackName") ?: return null,
            artist = entry.text("artistName").orEmpty(),
            durationMs = entry.int("duration")?.times(1000L) ?: 0,
            instrumental = entry.bool("instrumental"),
            lyrics = timed ?: plain?.let { Lyrics(emptyList(), it) },
            plain = plain,
        )
    }
}
