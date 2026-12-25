package com.eren.muzik.tags

import com.eren.muzik.data.PlayableSong
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.TagTarget
import com.eren.muzik.library.Cover
import com.eren.muzik.data.CatalogTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Eksik ve bozuk etiketleri düzeltir: önce adı kendi içinde temizler, sonra şarkının kimliğini katalogla bulur
 * ([SongIdentity]), sanatçıyı, albümü ve kapağı ona göre koyar. Yalnız uygulamanın veritabanı değişir, müzik dosyası değişmez; ham ad saklanır.
 */
class SongTagger(
    private val library: LibraryRepo,
    private val catalog: CatalogRepo,
    private val clock: Clock,
    /** Adresteki kapağı indirip saklar. */
    private val loadCover: suspend (url: String) -> Cover?,
    private val allowed: suspend () -> Boolean,
    /** Kapak küçük ya da kare değil mi (video görüntüsü)? */
    private val isPoor: suspend (key: String) -> Boolean = { false },
) {
    private val turn = Mutex()

    /** İnternetsiz kısım; her taramadan sonra. Düzelen şarkı sayısı. */
    suspend fun cleanNames(): Int = turn.withLock {
        val songs = library.tagTargets()
        val known = songs.mapNotNull { it.artist }.groupingBy { it }.eachCount().entries.sortedBy { it.value }.associate { TextKey.norm(it.key) to it.key }
        // İki ve daha çok şarkısı olan isim gerçekten sanatçıdır; tek şarkılık olan kanal da olabilir.
        val sure = songs.mapNotNull { it.artist }.groupingBy(TextKey::norm).eachCount().filterValues { it >= 2 }.keys
        val fixed = songs.mapNotNull { song ->
            val names = NameCleaner.clean(song.title, song.artist, known, sure)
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

    /**
     * Kapağı olmayan, küçük ya da kare olmayan şarkılara katalogdan yenisini koyar. [all] değilse yalnız daha önce
     * denenmemişler. Eşleşme kesin değilse eski kapak kalır. Değişen kapak sayısı.
     */
    suspend fun refreshCovers(limit: Int, all: Boolean, isPoor: suspend (key: String) -> Boolean, onEach: () -> Unit = {}): Int = turn.withLock {
        if (!allowed()) return@withLock 0
        var changed = 0
        val songs = library.coverTargets(all).asFlow().filter { it.coverKey.isNullOrEmpty() || it.fromVideo || isPoor(it.coverKey) }.take(limit)
        try {
            songs.collect { row ->
                val song = TagTarget(row.id, row.title, row.titleRaw, row.artist, null, row.durationMs, false)
                if (match(song)?.takeIf { it.sameLength }?.let { cover(song.id, it.track) } == true) changed++
                library.markTagged(row.id, clock.wallMs())
                onEach()
                delay(GAP_MS)
            }
        } catch (_: IOException) {
            // Kalanlar sonraki sefere.
        }
        changed
    }

    /** Çalan çevrimiçi şarkının büyük albüm kapağı. */
    suspend fun coverUrl(song: PlayableSong): String? =
        match(TagTarget(song.id, song.title, song.title, song.artist, song.album, song.durationMs, true))?.track?.coverUrl?.replace("250x250", "1000x1000")

    private suspend fun match(song: TagTarget): SongIdentity.Match? {
        val found = ArrayList<CatalogTrack>()
        for (query in SongIdentity.queries(song)) {
            found += catalog.search(query).tracks
            SongIdentity.pick(song, found)?.let { return it }
        }
        return null
    }

    private suspend fun cover(songId: Long, match: CatalogTrack): Boolean {
        val cover = match.coverUrl?.let { loadCover(it.replace("250x250", "1000x1000")) } ?: return false
        library.setCovers(listOf(CoverResult(songId, cover.key, cover.color)))
        return true
    }

    private suspend fun complete(song: TagTarget) {
        val match = match(song)
        if (match != null) {
            val names = SongIdentity.settle(song, match)
            // Süre tutmuyorsa başka bir kayıttır: kimin, hangi şarkı olduğu bellidir ama albümü ve kapağı onun olmayabilir.
            library.retag(song.id, names.title, names.artist, match.track.album.takeIf { match.sameLength })
            if (match.sameLength && (!song.hasCover || song.coverKey?.let { isPoor(it) } == true)) cover(song.id, match.track)
        }
        library.markTagged(song.id, clock.wallMs())
    }

    private companion object {
        /** Servisin sınırı 5 saniyede 50 istek; çok altında kal. */
        const val GAP_MS = 350L
    }
}
