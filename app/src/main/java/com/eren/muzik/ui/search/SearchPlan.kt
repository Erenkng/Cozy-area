package com.eren.muzik.ui.search

import androidx.annotation.StringRes
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.SongListItem
import com.eren.muzik.stream.OnlineResults
import com.eren.muzik.stream.SearchRank
import com.eren.muzik.ui.library.LyricRowItem
import com.eren.muzik.youtube.YouTubeVideo

/** Sonuçların hangisi görünsün. */
enum class SearchPart(@param:StringRes val label: Int) {
    ALL(R.string.part_all), PHONE(R.string.part_phone), SONGS(R.string.section_songs), ARTISTS(R.string.section_artists),
    ALBUMS(R.string.section_albums), LISTS(R.string.part_lists), LYRICS(R.string.part_words),
}

/** En üstteki kart. [line] dolu ise şarkı sözünden bulundu. */
sealed interface Best {
    data class Mine(val song: SongListItem, val line: String? = null) : Best
    data class Online(val video: YouTubeVideo, val line: String? = null) : Best
    data class Artist(val artist: CatalogList) : Best
}

object SearchPlan {
    fun best(query: String, mine: List<SongListItem>, words: List<LyricRowItem>, found: OnlineResults): Best? {
        if (query.isBlank()) return null
        val online = found.ranked.firstOrNull()
        val named = online?.score?.whole == true
        // Yalnız sanatçının adı yazılmışsa aranan odur; o adda bir şarkı daha iyi tutuyorsa şarkı.
        val artist = found.artists.firstOrNull { SearchRank.names(query, it.title) }
        if (artist != null && (online == null || TextKey.norm(artist.title) in TextKey.norm(online.video.channel.orEmpty()))) return Best.Artist(artist)
        val own = mine.firstOrNull()
        // Telefondakinin adı tam tutuyorsa ünlü adaşından önce gelir: zaten onun, hemen ve internetsiz çalar.
        if (own != null && (!named || !online.score.exact || SearchRank.score(query, own.title, own.artist.orEmpty(), 0.0).exact)) return Best.Mine(own)
        if (named) return Best.Online(online.video)
        words.firstOrNull { it.sure }?.let { return Best.Mine(it.song, it.line) }
        found.spoken.firstOrNull()?.let { (video, line) -> return Best.Online(video, line) }
        words.firstOrNull()?.takeIf { online == null }?.let { return Best.Mine(it.song, it.line) }
        return online?.let { Best.Online(it.video) }
    }

    /** Satırda aranan sözcüklerin yeri; o harfler koyu yazılır. */
    fun marks(query: String, line: String): List<IntRange> {
        val typed = TextKey.norm(query).split(' ').filter { it.isNotEmpty() }
        return WORD.findAll(line).filter { found -> TextKey.norm(found.value).let { word -> typed.withIndex().any { (i, one) -> SearchRank.likeness(one, word, i == typed.lastIndex) >= 0.7 } } }.map { it.range }.toList()
    }

    private val WORD = Regex("[\\p{L}\\p{N}]+")
}
