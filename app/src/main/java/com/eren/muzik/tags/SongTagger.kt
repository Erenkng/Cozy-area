package com.eren.muzik.tags

import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.TagTarget
import com.eren.muzik.library.Cover
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Eksik ve bozuk etiketleri düzeltir: önce adı kendi içinde temizler, sonra katalogdan sanatçı, albüm ve kapağı
 * tamamlar. Yalnız uygulamanın veritabanı değişir, müzik dosyası değişmez; ham ad saklanır.
 */
class SongTagger(
    private val library: LibraryRepo,
    private val catalog: CatalogRepo,
    private val clock: Clock,
    /** Adresteki kapağı indirip saklar. */
    private val loadCover: suspend (url: String) -> Cover?,
    private val allowed: suspend () -> Boolean,
) {
    private val turn = Mutex()

    /** İnternetsiz kısım; her taramadan sonra. Düzelen şarkı sayısı. */
    suspend fun cleanNames(): Int = turn.withLock {
        val songs = library.tagTargets()
        val known = songs.mapNotNull { it.artist }.groupingBy { it }.eachCount().entries.sortedBy { it.value }.associate { TextKey.norm(it.key) to it.key }
        val fixed = songs.mapNotNull { song ->
            val names = NameCleaner.clean(song.title, song.artist, known)
            if (names.title == song.title && names.artist == song.artist) null else song.id to names
        }
        fixed.forEach { (id, names) -> library.retag(id, names.title, names.artist, album = null) }
        fixed.size
    }

    /** Eksiği olan en çok [limit] şarkıyı katalogda arar. Bağlantı koparsa durur. Aranan sayısı. */
    suspend fun complete(limit: Int, onEach: () -> Unit = {}): Int = turn.withLock {
        if (!allowed()) return@withLock 0
        val songs = library.untagged(limit, clock.wallMs())
        songs.forEachIndexed { i, song ->
            try {
                complete(song)
            } catch (_: IOException) {
                return@withLock i
            }
            onEach()
            delay(GAP_MS)
        }
        songs.size
    }

    private suspend fun complete(song: TagTarget) {
        val query = listOfNotNull(song.artist, song.title).joinToString(" ").replace(Regex("[_\\-–.()\\[\\]|]+"), " ").trim()
        val match = if (query.length < 3) null else TagMatcher.pick(song, catalog.search(query).tracks)
        if (match != null) {
            // Dosyanın kendi sanatçısı doğruysa yazılışına dokunma; adı yalnız sanatçı eksikse katalogdan al.
            library.retag(song.id, if (song.artist == null) match.title else song.title, song.artist ?: match.artist, match.album)
            if (!song.hasCover) match.coverUrl?.let { loadCover(it.replace("250x250", "1000x1000")) }?.let { library.setCovers(listOf(CoverResult(song.id, it.key, it.color))) }
        }
        library.markTagged(song.id, clock.wallMs())
    }

    private companion object {
        /** Servisin sınırı 5 saniyede 50 istek; çok altında kal. */
        const val GAP_MS = 350L
    }
}
