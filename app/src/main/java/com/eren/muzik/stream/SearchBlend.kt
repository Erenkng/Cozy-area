package com.eren.muzik.stream

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlin.math.abs

/** Ekrandaki bütün çevrimiçi satırlar aynı türdendir; katalog şarkısının kimliği "deezer/123" biçimindedir. */
fun CatalogTrack.toVideo() = YouTubeVideo(key, title, artist, coverUrl, durationMs.takeIf { it > 0 }, album = album)

/** Katalog sonuçlarıyla YouTube'dakileri tek listede birleştirir; aynı şarkı iki kez görünmez. */
object SearchBlend {
    /** Aranan sözcüklerin hepsini içerenler; onların içinde katalog önce, sonra geldiği sıra. */
    fun merge(query: String, tracks: List<CatalogTrack>, videos: List<YouTubeVideo>): List<YouTubeVideo> {
        val catalog = tracks.map { it.toVideo() }
        val fresh = videos.filter { video -> video.available && catalog.none { same(it, video) } }
        val (matching, rest) = (catalog + fresh).distinctBy { it.id }.partition { matches(query, it.title, it.channel) }
        // Katalog yazım hatasını düzeltmek için benzer adlar da verir; doğrusu varken onlara gerek yok.
        return if (matching.size >= 3) matching else matching + rest
    }

    /** Aranan her sözcük adda ya da sanatçıda geçiyor mu? Yazarken son sözcük yarım olabilir: başlangıcı yeter. */
    fun matches(query: String, vararg texts: String?): Boolean {
        val text = " ${TextKey.norm(texts.filterNotNull().joinToString(" "))}"
        return TextKey.norm(query).split(' ').filter { it.isNotEmpty() }.all { " $it" in text }
    }

    private fun same(track: YouTubeVideo, video: YouTubeVideo): Boolean {
        val names = TitleRules.split(video.title, video.channel.orEmpty())
        if (TextKey.norm(names.title) != TextKey.norm(track.title)) return false
        val artist = TextKey.norm(track.channel.orEmpty())
        val fits = artist in TextKey.norm("${names.artist} ${video.channel.orEmpty()}") || TextKey.norm(names.artist) in artist
        val gap = abs((track.durationMs ?: 0) - (video.durationMs ?: 0))
        // Canlı ya da uzatılmış sürüm ayrı şarkıdır.
        return fits && (track.durationMs == null || video.durationMs == null || gap < 30_000)
    }
}
