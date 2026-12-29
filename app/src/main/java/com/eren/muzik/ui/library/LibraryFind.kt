package com.eren.muzik.ui.library

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.WordBook
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.SongListItem
import com.eren.muzik.stream.SearchRank

/**
 * Telefondaki şarkılarda arama; internetsiz. Ad, sanatçı ve albüm birlikte aranır, sıra çevrimiçi sonuçlardakiyle aynı
 * ölçüye göredir. Kitaplık değişince bir kez kurulur; yazılan her harfte yalnız tutan şarkılar puanlanır.
 */
class LibraryIndex private constructor(private val songs: List<SongListItem>, private val words: Words) {
    constructor(songs: List<SongListItem>) : this(songs, Words(songs))

    private class Words(songs: List<SongListItem>) {
        val book = WordBook()
        val names: List<IntArray>
        val albums: List<IntArray?>

        /** Boşluksuz yazan için: "kuzukuzu", "blackpink". */
        val glued: List<Pair<String, String>>

        init {
            // Sanatçı ve albüm adı binlerce şarkıda aynıdır; bir kez sadeleştirilir.
            val known = HashMap<String, String>()
            fun norm(text: String?) = if (text == null) "" else known.getOrPut(text) { TextKey.norm(text) }
            names = songs.map { book.line("${TextKey.norm(it.title)} ${norm(it.artist)}") }
            albums = songs.map { song -> song.album?.let { book.line("${norm(it)} ${norm(song.artist)}") } }
            glued = songs.map { TextKey.norm(it.title).replace(" ", "") to norm(it.artist).replace(" ", "") }
        }
    }

    private val book get() = words.book
    private val names get() = words.names
    private val albums get() = words.albums
    private val glued get() = words.glued
    private val most = songs.maxOfOrNull { it.playCount }?.coerceAtLeast(1) ?: 1

    /** Aynı adlar, yeni sayaçlar: sözcükler yeniden dizilmez. Adlar değiştiyse baştan. */
    fun renewed(songs: List<SongListItem>) = if (sameNames(this.songs, songs)) LibraryIndex(songs, words) else LibraryIndex(songs)

    /** Çok dinlenen ve beğenilen öne; 0-1. */
    fun fame(song: SongListItem) = song.playCount.toDouble() / most * 0.6 + if (song.liked) 0.4 else 0.0

    fun find(text: String): List<SongListItem> {
        val typed = WordBook.split(TextKey.norm(text))
        if (typed.isEmpty()) return emptyList()
        val like = typed.mapIndexed { i, word -> book.like(word, i == typed.lastIndex) }
        val whole = typed.joinToString("")
        fun holds(line: IntArray) = like.all { one -> line.any { one[it] } }
        return songs.indices.mapNotNull { i ->
            val song = songs[i]
            when {
                holds(names[i]) -> song to SearchRank.score(text, song.title, song.artist.orEmpty(), fame(song)).total
                whole.length >= 4 && (glued[i].first.startsWith(whole) || glued[i].second.startsWith(whole)) -> song to 100 + 46 * fame(song)
                // Albümün adı yazılmışsa şarkıları da çıkar, ama adı tutanların altında.
                albums[i]?.let(::holds) == true -> song to SearchRank.score(text, song.album!!, song.artist.orEmpty(), 0.0).total - 45
                else -> null
            }
        }.sortedByDescending { it.second }.take(MOST).map { it.first }
    }

    private companion object {
        const val MOST = 200
    }
}

internal object LibraryFind {
    fun shelf(text: String, shelf: List<ShelfEntry>): List<ShelfEntry> {
        if (TextKey.norm(text).isEmpty()) return emptyList()
        return shelf.mapNotNull { one -> SearchRank.score(text, one.title, one.owner.orEmpty(), 0.0).takeIf { it.whole }?.let { one to it.total } }
            .sortedByDescending { it.second }.map { it.first }.take(24)
    }
}
