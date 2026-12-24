package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.KnownSong
import com.eren.muzik.data.SongDraft
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SongDao {
    // cover_key '' : kapak arandı, yok.
    @Query("$LIST_COLUMNS ORDER BY s.search_text, s.id")
    abstract fun observeAll(): Flow<List<SongListItem>>

    @Query("$LIST_COLUMNS WHERE s.id IN (SELECT docid FROM songs_fts WHERE songs_fts MATCH :fts) ORDER BY s.search_text, s.id")
    abstract fun observeMatches(fts: String): Flow<List<SongListItem>>

    @Query("$LIST_COLUMNS WHERE s.id IN (SELECT docid FROM songs_fts WHERE songs_fts MATCH :fts) ORDER BY s.search_text, s.id")
    abstract suspend fun matches(fts: String): List<SongListItem>

    @Query("SELECT id, media_uri, size_bytes, modified_at, duration_ms, missing FROM songs")
    abstract suspend fun known(): List<KnownSong>

    @Query("UPDATE songs SET missing = :missing WHERE id IN (:ids)")
    abstract suspend fun setMissing(ids: List<Long>, missing: Boolean)

    @Query("SELECT id, media_uri FROM songs WHERE cover_key IS NULL AND missing = 0 ORDER BY id")
    abstract suspend fun withoutCover(): List<CoverTarget>

    @Query("UPDATE songs SET cover_key = :key, cover_color = :color WHERE id = :id")
    protected abstract suspend fun setCover(id: Long, key: String, color: Int?)

    @Transaction
    open suspend fun setCovers(covers: List<CoverResult>) =
        covers.forEach { setCover(it.songId, it.key.orEmpty(), it.color) }

    @Transaction
    open suspend fun save(drafts: List<SongDraft>) = drafts.forEach { save(it) }

    private suspend fun save(draft: SongDraft) {
        val artistId = draft.artist?.let { artistId(it) }
        val albumArtistId = (draft.albumArtist ?: draft.artist)?.let { artistId(it) }
        val albumId = draft.album?.let { albumId(it, albumArtistId, draft.year) }
        val searchText = TextKey.norm(listOfNotNull(draft.title, draft.artist, draft.album).joinToString(" "))
        val existing = draft.existingId
        if (existing == null) {
            insertSong(
                SongEntity(
                    title = draft.title,
                    titleRaw = draft.titleRaw,
                    artistId = artistId,
                    albumId = albumId,
                    trackNo = draft.trackNo,
                    durationMs = draft.durationMs,
                    mediaUri = draft.mediaUri,
                    folder = draft.folder,
                    sizeBytes = draft.sizeBytes,
                    modifiedAt = draft.modifiedAt,
                    codec = draft.codec,
                    bitrate = draft.bitrate,
                    searchText = searchText,
                    addedAt = draft.addedAt,
                ),
            )
        } else {
            updateFile(
                existing, draft.durationMs, draft.mediaUri, draft.folder, draft.sizeBytes, draft.modifiedAt,
                draft.codec, draft.bitrate,
            )
            updateNames(existing, draft.title, draft.titleRaw, artistId, albumId, draft.trackNo, searchText)
        }
    }

    private suspend fun artistId(name: String): Long {
        val key = TextKey.norm(name).ifEmpty { name }
        return findArtist(key) ?: insertArtist(ArtistEntity(name = name, nameKey = key))
    }

    private suspend fun albumId(name: String, artistId: Long?, year: Int?): Long {
        val key = TextKey.norm(name).ifEmpty { name }
        return findAlbum(key, artistId)
            ?: insertAlbum(AlbumEntity(name = name, nameKey = key, artistId = artistId, year = year))
    }

    @Insert
    protected abstract suspend fun insertSong(song: SongEntity): Long

    @Insert
    protected abstract suspend fun insertArtist(artist: ArtistEntity): Long

    @Insert
    protected abstract suspend fun insertAlbum(album: AlbumEntity): Long

    @Query("SELECT id FROM artists WHERE name_key = :key")
    protected abstract suspend fun findArtist(key: String): Long?

    /** Sanatçısı bilinmeyen albümde artist_id NULL'dır; UNIQUE bunu yakalamaz, IS yakalar. */
    @Query("SELECT id FROM albums WHERE name_key = :key AND artist_id IS :artistId")
    protected abstract suspend fun findAlbum(key: String, artistId: Long?): Long?

    /** Dosya değişti: kapak yeniden aranır, beğeni ve sayaçlar kalır. */
    @Query(
        """UPDATE songs SET duration_ms = :durationMs, media_uri = :mediaUri, folder = :folder,
        size_bytes = :sizeBytes, modified_at = :modifiedAt, codec = :codec, bitrate = :bitrate,
        cover_key = NULL, cover_color = NULL, missing = 0 WHERE id = :id""",
    )
    protected abstract suspend fun updateFile(
        id: Long,
        durationMs: Long,
        mediaUri: String,
        folder: String,
        sizeBytes: Long,
        modifiedAt: Long,
        codec: String?,
        bitrate: Int?,
    )

    /** Kullanıcının düzenlediği ad ezilmez. */
    @Query(
        """UPDATE songs SET title = :title, title_raw = :titleRaw, artist_id = :artistId, album_id = :albumId,
        track_no = :trackNo, search_text = :searchText WHERE id = :id AND user_edited = 0""",
    )
    protected abstract suspend fun updateNames(
        id: Long,
        title: String,
        titleRaw: String,
        artistId: Long?,
        albumId: Long?,
        trackNo: Int?,
        searchText: String,
    )

    private companion object {
        const val LIST_COLUMNS = """SELECT s.id, s.title, ar.name AS artist, al.name AS album, s.duration_ms,
            NULLIF(s.cover_key, '') AS cover_key, s.cover_color, s.missing
            FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id"""
    }
}

data class CoverTarget(val id: Long, @ColumnInfo(name = "media_uri") val mediaUri: String)
