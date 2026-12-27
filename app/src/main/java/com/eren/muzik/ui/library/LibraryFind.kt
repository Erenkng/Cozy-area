package com.eren.muzik.ui.library

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.SongListItem
import com.eren.muzik.stream.SearchRank

/** Kitaplıkta arama; internetsiz. Ad, sanatçı ve albüm birlikte aranır, sıra Ara sekmesindekiyle aynı ölçüye göredir. */
internal object LibraryFind {
    private const val MOST = 200

    fun songs(text: String, songs: List<SongListItem>): List<SongListItem> {
        if (TextKey.norm(text).isEmpty()) return emptyList()
        val most = songs.maxOfOrNull { it.playCount }?.coerceAtLeast(1) ?: return emptyList()
        return songs.mapNotNull { song ->
            val own = SearchRank.score(text, song.title, song.artist.orEmpty(), song.playCount.toDouble() / most * 0.6 + if (song.liked) 0.4 else 0.0)
            // Albümün adı yazılmışsa şarkıları da çıkar, ama adı tutanların altında.
            val album = song.album?.let { SearchRank.score(text, it, song.artist.orEmpty(), 0.0) }
            when {
                own.whole -> song to own.total
                album?.whole == true -> song to album.total - 45
                else -> null
            }
        }.sortedByDescending { it.second }.take(MOST).map { it.first }
    }

    fun shelf(text: String, shelf: List<ShelfEntry>): List<ShelfEntry> {
        if (TextKey.norm(text).isEmpty()) return emptyList()
        return shelf.mapNotNull { one -> SearchRank.score(text, one.title, one.owner.orEmpty(), 0.0).takeIf { it.whole }?.let { one to it.total } }
            .sortedByDescending { it.second }.map { it.first }.take(24)
    }
}
