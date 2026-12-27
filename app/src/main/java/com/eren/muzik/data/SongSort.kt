package com.eren.muzik.data

import java.text.Collator
import java.util.Locale

enum class SongSort {
    TITLE, ARTIST, ADDED, PLAYED,

    /** Kullanıcının elle dizdiği. */
    OWN;

    /** Adlar Türkçe alfabeyle: ç c'den, ı i'den önce gelir. SQLite bunu bilmediği için burada sıralanır. */
    fun apply(songs: List<SongListItem>, /** [OWN] için dizilmiş kimlikler. */ own: List<Long> = emptyList()): List<SongListItem> {
        val turkish = Collator.getInstance(TURKISH)
        return when (this) {
            TITLE -> songs.sortedBy { turkish.getCollationKey(it.title) }
            // Sanatçısı bilinmeyenler sonda.
            ARTIST -> songs.map { Triple(it, it.artist?.let(turkish::getCollationKey), turkish.getCollationKey(it.title)) }
                .sortedWith(compareBy({ it.second == null }, { it.second }, { it.third })).map { it.first }
            ADDED -> songs.sortedByDescending { it.addedAt }
            // Dizildikten sonra gelen şarkı en başta; kendi arasında yenisi önce.
            OWN -> {
                val places = own.withIndex().associate { it.value to it.index }
                songs.sortedWith(compareBy<SongListItem> { places[it.id] ?: -1 }.thenByDescending { it.addedAt })
            }
            PLAYED -> songs.sortedWith(compareByDescending<SongListItem> { it.playCount }.thenBy { turkish.getCollationKey(it.title) })
        }
    }

    /** Harf çubuğu için her harfin ilk yeri; harfe göre sıralı değilse boş. */
    fun letters(songs: List<SongListItem>): List<Pair<String, Int>> {
        if (this != TITLE && this != ARTIST) return emptyList()
        return songs.withIndex()
            .map { (index, song) -> letterOf(if (this == TITLE) song.title else song.artist.orEmpty()) to index }
            .distinctBy { it.first }
    }

    companion object {
        private val TURKISH = Locale.forLanguageTag("tr")

        internal fun letterOf(text: String): String =
            text.firstOrNull { !it.isWhitespace() }?.takeIf(Char::isLetter)?.toString()?.uppercase(TURKISH) ?: "#"
    }
}
