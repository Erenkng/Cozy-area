package com.eren.muzik.data

import java.text.Collator
import java.util.Locale

/** Bir listedeki şarkıların dizilişi. */
enum class ListSort {
    /** Kullanıcının elle dizdiği. */
    OWN,

    /** Listeye son eklenen üstte. */
    ADDED, TITLE, ARTIST, ALBUM, PLAYS, LENGTH;

    companion object {
        /** Kümenin dizilebileceği biçimler, ilki kendi dizilişi; boşsa sırası değişmez (albüm, kendini güncelleyen liste). */
        fun choices(type: CollectionType, id: String): List<ListSort> = when (type) {
            CollectionType.PLAYLIST -> entries
            CollectionType.LIKED, CollectionType.FOLDER -> listOf(TITLE, ADDED, ARTIST, ALBUM, PLAYS, LENGTH)
            CollectionType.SMART -> if (id == SmartList.DOWNLOADED.name) listOf(ADDED, TITLE, ARTIST, ALBUM, PLAYS, LENGTH) else emptyList()
            else -> emptyList()
        }
    }
}

data class ListOrder(val sort: ListSort, val reversed: Boolean = false) {
    fun save() = sort.name + if (reversed) "-" else ""

    /** [added] şarkının listeye eklendiği an; yoksa kitaplığa eklendiği an sayılır. Verilen liste kendi sırasındadır. */
    fun apply(songs: List<SongListItem>, added: Map<Long, Long> = emptyMap()): List<SongListItem> {
        val turkish = Collator.getInstance(Locale.forLanguageTag("tr"))
        fun name(text: String?) = turkish.getCollationKey(text.orEmpty())
        val sorted = when (sort) {
            ListSort.OWN -> songs
            // Birlikte eklenenler kendi aralarında listedeki sıranın tersinde: son eklenen yine en üstte.
            ListSort.ADDED -> songs.asReversed().sortedByDescending { added[it.id] ?: it.addedAt }
            ListSort.TITLE -> songs.sortedBy { name(it.title) }
            ListSort.ARTIST -> byText(songs, SongListItem::artist, ::name)
            ListSort.ALBUM -> byText(songs, SongListItem::album, ::name)
            ListSort.PLAYS -> songs.sortedByDescending { it.playCount }
            ListSort.LENGTH -> songs.sortedBy { it.durationMs }
        }
        return if (reversed) sorted.asReversed() else sorted
    }

    /** Bilinmeyenler sonda; aynı olanlar listedeki sırasında. */
    private fun byText(songs: List<SongListItem>, text: (SongListItem) -> String?, name: (String?) -> java.text.CollationKey) =
        songs.map { it to text(it)?.let(name) }.sortedWith(compareBy({ it.second == null }, { it.second })).map { it.first }

    companion object {
        fun restore(text: String): ListOrder? = ListSort.entries.find { it.name == text.removeSuffix("-") }?.let { ListOrder(it, text.endsWith("-")) }
    }
}

/** Kitaplıktaki çalma listelerinin dizilişi. */
enum class ShelfSort {
    RECENT, ADDED, TITLE, OWN;

    /** [own] elle dizilen kimlikler; sonradan açılan liste en üste gelir. */
    fun apply(lists: List<ShelfEntry>, own: List<String>): List<ShelfEntry> = when (this) {
        RECENT -> lists.sortedByDescending { it.usedAt }
        ADDED -> lists.sortedByDescending { it.id.toLongOrNull() ?: 0 }
        TITLE -> Collator.getInstance(Locale.forLanguageTag("tr")).let { turkish -> lists.sortedBy { turkish.getCollationKey(it.title) } }
        OWN -> own.withIndex().associate { it.value to it.index }.let { places -> lists.sortedByDescending { it.id.toLongOrNull() ?: 0 }.sortedBy { places[it.id] ?: -1 } }
    }
}
