package com.eren.muzik.data

import androidx.room.ColumnInfo
import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.CollectionDao
import com.eren.muzik.data.db.PlaylistEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/** [dbName] sıranın nereden geldiği olarak player_state'e de yazılır. */
enum class CollectionType(val dbName: String) {
    PLAYLIST("playlist"), LIKED("liked"), ALBUM("album"), ARTIST("artist"), FOLDER("folder");

    companion object {
        fun of(dbName: String?): CollectionType? = entries.find { it.dbName == dbName }
    }
}

data class CollectionRow(
    val id: String,
    val title: String,
    val subtitle: String?,
    val count: Int,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
)

data class PlaylistRow(val id: Long, val name: String, val count: Int)

data class PlaylistCover(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "cover_key") val coverKey: String,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
)

data class Playlist(val id: Long, val name: String, val count: Int, val covers: List<PlaylistCover>)

class CollectionRepo(private val dao: CollectionDao, private val clock: Clock) {
    val albums = dao.albums()
    val artists = dao.artists()
    val folders = dao.folders()
    val likedCount = dao.likedCount()

    /** Son değişen üstte; her birinin ilk dört kapağıyla. */
    val playlists: Flow<List<Playlist>> = combine(dao.playlists(), dao.playlistCovers()) { rows, covers ->
        val byList = covers.groupBy { it.playlistId }
        rows.map { Playlist(it.id, it.name, it.count, byList[it.id].orEmpty().distinctBy(PlaylistCover::coverKey).take(4)) }
    }

    fun albumsOf(artistId: Long): Flow<List<CollectionRow>> = dao.albumsOf(artistId)

    fun songs(type: CollectionType, id: String): Flow<List<SongListItem>> = when (type) {
        CollectionType.PLAYLIST -> dao.playlistSongs(id.toLong())
        CollectionType.LIKED -> dao.likedSongs()
        CollectionType.ALBUM -> dao.albumSongs(id.toLong())
        CollectionType.ARTIST -> dao.artistSongs(id.toLong())
        CollectionType.FOLDER -> dao.folderSongs(id)
    }

    /** Beğenilenlerin adı ekranda yazılır; null döner. */
    fun name(type: CollectionType, id: String?): Flow<String?> = when (type) {
        CollectionType.PLAYLIST -> dao.playlistName(id?.toLongOrNull() ?: -1)
        CollectionType.ALBUM -> dao.albumName(id?.toLongOrNull() ?: -1)
        CollectionType.ARTIST -> dao.artistName(id?.toLongOrNull() ?: -1)
        CollectionType.FOLDER -> flowOf(id?.substringAfterLast('/'))
        CollectionType.LIKED -> flowOf(null)
    }

    suspend fun create(name: String): Long =
        clock.wallMs().let { now -> dao.insert(PlaylistEntity(name = name.trim(), createdAt = now, updatedAt = now)) }

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim(), clock.wallMs())

    /** Yalnız liste silinir; şarkılar ve dosyaları kalır. */
    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun add(playlistId: Long, songIds: List<Long>): Int = dao.add(playlistId, songIds, clock.wallMs())

    suspend fun remove(playlistId: Long, songIds: List<Long>) = dao.remove(playlistId, songIds, clock.wallMs())

    suspend fun reorder(playlistId: Long, songIds: List<Long>) = dao.reorder(playlistId, songIds)
}
