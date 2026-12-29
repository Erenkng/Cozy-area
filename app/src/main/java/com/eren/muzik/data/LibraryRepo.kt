package com.eren.muzik.data

import kotlinx.coroutines.flow.combine
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.db.SongDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn

class LibraryRepo(private val dao: SongDao, scope: CoroutineScope) : LibraryStore {
    /**
     * Bütün şarkılar, ekranların ortak listesi: kaç yer izlerse izlesin veritabanından bir kez okunur, bellekte bir kez durur.
     * Şarkı değişmediyse haber verilmez. Bir değişikliğin hemen ardından okuyacak olan [songs] kullanır; burada eskisi bir an daha durabilir.
     */
    val all: Flow<List<SongListItem>> = dao.observeAll().distinctUntilChanged().flowOn(Dispatchers.Default).shareIn(scope, SharingStarted.WhileSubscribed(10_000), 1)

    /** [query] boşsa bütün şarkılar. */
    fun songs(query: String): Flow<List<SongListItem>> =
        TextKey.ftsQuery(query)?.let(dao::observeMatches) ?: dao.observeAll()

    /** Yeniden eskiye; birden çok şarkısı inmiş albüm tek parça. */
    fun recentlyAdded(): Flow<List<RecentItem>> = combine(dao.observeRecentAlbums(SHELF_SIZE), dao.observeRecentlyAdded(SHELF_SIZE)) { albums, songs ->
        (albums.map { RecentItem.Album(it) } + songs.map { RecentItem.Song(it) }).sortedByDescending { it.addedAt }.take(SHELF_SIZE)
    }

    /** Dosyası telefonda olmayanlar; son dinlenen başta. */
    suspend fun onlineSongs(most: Int): List<SongListItem> = dao.onlineSongs(most)

    /** [since] anından beri çevrimiçi bir şarkı dinlendi mi? */
    fun playsOnline(since: Long): Flow<Boolean> = dao.playsOnline(since).distinctUntilChanged()

    fun recentlyPlayed(): Flow<List<SongListItem>> = dao.observeRecentlyPlayed(SHELF_SIZE)

    fun forgotten(now: Long): Flow<List<SongListItem>> = dao.observeForgotten(now - FORGOTTEN_MS, SHELF_SIZE)

    /** Sonuç [ids] sırasındadır; veritabanında olmayanlar atlanır. */
    suspend fun playable(ids: List<Long>): List<PlayableSong> {
        val found = ids.distinct().chunked(500).flatMap { dao.playable(it) }.associateBy { it.id }
        return ids.mapNotNull(found::get)
    }

    fun song(id: Long): Flow<PlayableSong?> = dao.observePlayable(id)

    suspend fun toggleLiked(id: Long) = dao.toggleLiked(id)

    /** "Bir daha çalma": otomatik sıraya girmez, dokununca yine çalar. */
    suspend fun toggleNeverPlay(id: Long) = dao.toggleNeverPlay(id)

    /** YouTube şarkıları için satır açar ya da var olanı bulur; kimlikler aynı sırada. */
    suspend fun saveOnline(songs: List<OnlineSong>, now: Long): List<Long> = dao.saveOnline(songs, now)

    /** Başka telefondan gelen dosyanın satırı. */
    suspend fun importFile(draft: SongDraft): Long = dao.importFile(draft)

    suspend fun importDownload(draft: SongDraft, key: String, channel: String?): Long = dao.importDownload(draft, key, channel)

    /** Şarkının albümünün yılı; bilinenler. */
    suspend fun years(): Map<Long, Int> = dao.years().associate { it.id to it.year }

    /** Ölçülmüş şarkıların hareketliliği; [Mood]. */
    suspend fun moods(): Map<Long, Double> = Mood.of(dao.moods())

    /** Ölçülmüş şarkıların hızı ve tonu. */
    suspend fun sounding(): Map<Long, SongMood> = dao.moods().associateBy { it.id }

    /** Şarkıların tınısı. */
    suspend fun sounds(): Map<Long, FloatArray> = dao.sounds().associate { row -> row.songId to row.sound.split(',').mapNotNull(String::toFloatOrNull).toFloatArray() }

    /** Minör tonda olduğu bilinenler true, majörler false. */
    suspend fun minors(): Map<Long, Boolean> = dao.moods().mapNotNull { row -> row.musicKey?.let { row.id to (it >= 12) } }.toMap()

    suspend fun onlineRow(uri: String): OnlineRow? = dao.onlineRow(uri)

    /** Katalog şarkısının YouTube'daki karşılığı. */
    suspend fun setVideo(id: Long, videoId: String) = dao.setVideo(id, videoId)

    /** Süresi bilinmeden açılan çevrimiçi şarkı, çalınca öğrenilir. */
    suspend fun fillDuration(id: Long, durationMs: Long) = dao.fillDuration(id, durationMs)

    /** 30 gündür dokunulmamış, beğenilmemiş ve listelenmemiş çevrimiçi satırları siler; müzik dosyası silmez. */
    suspend fun deleteOldOnline(now: Long) = dao.deleteOldOnline(now - FORGOTTEN_MS)

    suspend fun tagTargets(): List<TagTarget> = dao.tagTargets()

    /** Bulunamayanlar bir ay sonra yeniden denenir. */
    suspend fun untagged(limit: Int, now: Long): List<TagTarget> = dao.untagged(now - FORGOTTEN_MS, limit)

    suspend fun forgetTagged() = dao.forgetTagged()

    fun untaggedCount(): Flow<Int> = dao.untaggedCount()

    suspend fun coverTargets(all: Boolean): List<CoverCandidate> = dao.coverTargets(all)

    suspend fun edit(id: Long, title: String, artist: String?, album: String?) = dao.edit(id, title, artist, album)

    suspend fun markTagged(id: Long, at: Long) = dao.markTagged(id, at)

    suspend fun retag(id: Long, title: String, artist: String?, album: String?) = dao.retag(id, title, artist, album)

    override suspend fun known() = dao.known()

    override suspend fun save(drafts: List<SongDraft>) = dao.save(drafts)

    // SQLite'ın değişken sınırına takılmamak için parça parça.
    override suspend fun setMissing(ids: List<Long>, missing: Boolean) =
        ids.chunked(500).forEach { dao.setMissing(it, missing) }

    override suspend fun withoutCover() = dao.withoutCover().map { SongRef(it.id, it.mediaUri) }

    override suspend fun setCovers(covers: List<CoverResult>) = dao.setCovers(covers)

    override suspend fun markOpus(ids: List<Long>) = ids.chunked(500).forEach { dao.markOpus(it) }

    override suspend fun folderAlbums() = dao.folderAlbums()

    override suspend fun dropAlbums(ids: List<Long>) {
        dao.setAlbum(ids, null, null)
    }

    /** Albümlerin şarkıları, albüm albüm ve parça sırasıyla. */
    suspend fun albumSongs(albums: List<Long>): List<AlbumMark> = albums.chunked(500).flatMap { dao.albumSongs(it) }

    /** Seçilen albümler tek albüm olur; bütün şarkılar aynı sanatçınınsa albüm de onundur. Tarama bunu geri almaz. */
    suspend fun mergeAlbums(songs: List<AlbumMark>, name: String) = dao.setAlbum(songs.map { it.id }, name, songs.map { it.artistId }.distinct().singleOrNull())

    suspend fun undoAlbums(songs: List<AlbumMark>) = dao.restoreAlbums(songs)

    private companion object {
        const val SHELF_SIZE = 20
        const val FORGOTTEN_MS = 30L * 24 * 60 * 60 * 1000
    }
}

sealed interface RecentItem {
    val addedAt: Long

    data class Album(val album: RecentAlbum) : RecentItem {
        override val addedAt get() = album.addedAt
    }

    data class Song(val song: SongListItem) : RecentItem {
        override val addedAt get() = song.addedAt
    }
}
