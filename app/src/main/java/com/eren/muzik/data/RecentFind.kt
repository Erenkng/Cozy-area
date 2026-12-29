package com.eren.muzik.data

/** Aramada açılan son şeyler; arama sayfasında kapağıyla durur. Yalnız telefonda saklanır, yedeğe girmez. */
data class RecentFind(
    val kind: Kind,
    /** [Kind.SONG] şarkının numarası, [Kind.ONLINE] çevrimiçi anahtar, [Kind.ARTIST] ve [Kind.ALBUM] katalog kimliği, [Kind.LIST] YouTube listesi, [Kind.SHELF] "tür:kimlik", [Kind.WORD] yazının kendisi. */
    val id: String,
    val title: String,
    val note: String? = null,
    /** Resmin adresi; telefondakilerin kapağı kitaplıktan okunur. */
    val cover: String? = null,
    val lengthMs: Long? = null,
) {
    enum class Kind { SONG, ONLINE, ARTIST, ALBUM, LIST, SHELF, WORD }

    fun toLine() = listOf(kind.name, id, title, note.orEmpty(), cover.orEmpty(), lengthMs?.toString().orEmpty()).joinToString(SPLIT) { it.replace('\n', ' ').replace(SPLIT, " ") }

    companion object {
        private const val SPLIT = "\u001F"
        const val MOST = 16

        fun word(text: String) = RecentFind(Kind.WORD, text, text)

        /** Bozuk satır atlanır. Ayırıcısız satır, 0.61.0'dan önceki yazılı aramadır. */
        fun read(text: String?): List<RecentFind> = text.orEmpty().lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split(SPLIT)
            if (parts.size == 1) return@mapNotNull word(line)
            val kind = Kind.entries.find { it.name == parts[0] } ?: return@mapNotNull null
            RecentFind(kind, parts.getOrNull(1) ?: return@mapNotNull null, parts.getOrNull(2) ?: return@mapNotNull null, parts.getOrNull(3)?.ifEmpty { null }, parts.getOrNull(4)?.ifEmpty { null }, parts.getOrNull(5)?.toLongOrNull())
        }

        /** [find] başa gelir. [query] yazılıp açıldıysa yazının kendisi artık gerekmez. */
        fun add(before: List<RecentFind>, find: RecentFind, query: String? = null): List<RecentFind> =
            (listOf(find) + before.filterNot { it.kind == find.kind && it.id.equals(find.id, ignoreCase = true) || it.kind == Kind.WORD && it.id.equals(query?.trim(), ignoreCase = true) }).take(MOST)
    }
}
