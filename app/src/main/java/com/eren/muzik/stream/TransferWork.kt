package com.eren.muzik.stream

import java.io.IOException
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.SongListItem
import com.eren.muzik.transfer.TransferMatcher
import com.eren.muzik.transfer.TransferTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Aktarılacak şarkı: telefondaki ([owned]) ya da katalogdaki ([online]) karşılığı; ikisi de yoksa bulunamadı. */
data class TransferRow(val wanted: TransferTrack, val owned: SongListItem? = null, val online: YouTubeVideo? = null) {
    val found get() = owned != null || online != null
}

/** Başka uygulamadan okunan şarkıların karşılığını bulur ve liste yapar. */
class TransferWork(private val library: LibraryRepo, private val catalog: CatalogRepo, private val online: OnlineSongs, private val lists: CollectionRepo) {
    suspend fun match(tracks: List<TransferTrack>, onEach: (done: Int, total: Int) -> Unit): List<TransferRow> {
        val mine = library.songs("").first().filter { !it.online && !it.missing }.associateBy { TransferMatcher.key(it.title, it.artist.orEmpty()) }
        val rows = ArrayList<TransferRow>(tracks.size)
        onEach(0, tracks.size)
        tracks.chunked(TOGETHER).forEach { some ->
            var asked = false
            rows += coroutineScope {
                some.map { wanted ->
                    val owned = mine[TransferMatcher.key(wanted.title, wanted.artist)]
                    if (owned == null && wanted.track == null) asked = true
                    async {
                        when {
                            owned != null -> TransferRow(wanted, owned = owned)
                            wanted.track != null -> TransferRow(wanted, online = wanted.track.toVideo())
                            else -> TransferRow(wanted, online = find(wanted))
                        }
                    }
                }.awaitAll()
            }
            onEach(rows.size, tracks.size)
            // Kataloğun sınırı 5 saniyede 50 istek.
            if (asked) delay(700)
        }
        return rows
    }

    /** Tek şarkı: kitaplıkta, yoksa katalogda, o da olmazsa [key] ile çevrimiçi. Kitaplıktaki kimliği; bulunamazsa null. */
    suspend fun one(wanted: TransferTrack, key: String?): Long? {
        val row = try { match(listOf(wanted)) { _, _ -> }.single() } catch (_: IOException) { TransferRow(wanted) }
        row.owned?.let { return it.id }
        val video = row.online ?: key?.takeIf(KEY::matches)?.let { YouTubeVideo(it, wanted.title, wanted.artist, null, wanted.durationMs) } ?: return null
        val ids = online.save(listOf(video))
        online.smallCovers(listOf(video), ids)
        return ids.single()
    }

    /** Bulunamazsa null; bağlantı koparsa IOException, yoksa bütün liste "bulunamadı" görünürdü. */
    private suspend fun find(wanted: TransferTrack): YouTubeVideo? {
        val query = "${TransferMatcher.base(wanted.title)} ${wanted.artist.substringBefore(',')}".trim()
        return TransferMatcher.pick(wanted, catalog.search(query).tracks)?.toVideo()
    }

    /**
     * Bulunanlar aynı sırayla listeye girer; telefonda olmayanlar çevrimiçi çalınır, istenirse listeden indirilir. [into]
     * verilirse o listenin eksikleri tamamlanır. [onSaved] liste hazır olunca, kapaklar daha inmeden.
     */
    suspend fun save(name: String, rows: List<TransferRow>, into: Long? = null, onSaved: (Long) -> Unit = {}) {
        val videos = rows.mapNotNull { it.online }
        val saved = videos.zip(online.save(videos)).toMap()
        val ids = rows.mapNotNull { row -> row.owned?.id ?: row.online?.let(saved::get) }.distinct()
        val list = into ?: lists.create(name)
        lists.add(list, ids)
        onSaved(list)
        online.smallCovers(videos, videos.map(saved::getValue))
    }

    private companion object {
        const val TOGETHER = 5

        /** Katalog şarkısı ya da video. */
        val KEY = Regex("deezer/\\d{1,20}|[A-Za-z0-9_-]{11}")
    }
}
