package com.eren.muzik.catalog

import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import java.io.IOException

/** Apple'ın herkese açık liste yayını: Türkiye'de en çok dinlenen 50 şarkı. Süre vermez. */
class AppleCharts(private val http: Http, private val base: String = "https://rss.marketingtools.apple.com/api/v2/tr/music") {
    suspend fun songs(): String {
        val answer = http.get("$base/most-played/50/songs.json")
        if (answer.code != 200) throw IOException("Liste: ${answer.code}")
        return answer.text
    }

    companion object {
        fun parse(json: String): List<CatalogTrack> = Json.parse(json).obj("feed")?.objects("results").orEmpty().mapNotNull { song ->
            CatalogTrack(
                key = "apple/${song.text("id") ?: return@mapNotNull null}",
                title = song.text("name") ?: return@mapNotNull null,
                artist = song.text("artistName") ?: return@mapNotNull null,
                album = null,
                durationMs = 0,
                coverUrl = song.text("artworkUrl100")?.replace("100x100", "300x300"),
            )
        }.distinctBy { it.key }
    }
}
