package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.KnownSong
import com.eren.muzik.data.OnlineSong
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.SongDraft
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SongDao {
    // cover_key '' : kapak arandı, yok.
    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL ORDER BY s.search_text, s.id")
    abstract fun observeAll(): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.id IN (SELECT docid FROM songs_fts WHERE songs_fts MATCH :fts) ORDER BY s.search_text, s.id")
    abstract fun observeMatches(fts: String): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.id IN (SELECT docid FROM songs_fts WHERE songs_fts MATCH :fts) ORDER BY s.search_text, s.id")
    abstract suspend fun matches(fts: String): List<SongListItem>

    /** "Son eklenenler" */
    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 ORDER BY s.added_at DESC, s.id DESC LIMIT :limit")
    abstract fun observeRecentlyAdded(limit: Int): Flow<List<SongListItem>>

    /** "Son döndürdüklerin" */
    @Query("$SONG_LIST_COLUMNS WHERE s.missing = 0 AND s.last_played_at IS NOT NULL ORDER BY s.last_played_at DESC LIMIT :limit")
    abstract fun observeRecentlyPlayed(limit: Int): Flow<List<SongListItem>>

    /** "Bir süredir çalmadın": eskiden çok çalınan, [before]'dan beri çalınmayan. */
    @Query(
        """$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND s.never_play = 0 AND s.last_played_at < :before
        ORDER BY s.play_count DESC, s.last_played_at LIMIT :limit""",
    )
    abstract fun observeForgotten(before: Long, limit: Int): Flow<List<SongListItem>>

    @Query("$PLAYABLE_COLUMNS WHERE s.id IN (:ids)")
    abstract suspend fun playable(ids: List<Long>): List<PlayableSong>

    @Query("$PLAYABLE_COLUMNS WHERE s.id = :id")
    abstract fun observePlayable(id: Long): Flow<PlayableSong?>

    @Query("UPDATE songs SET liked = NOT liked WHERE id = :id")
    abstract suspend fun toggleLiked(id: Long)

    @Query("UPDATE songs SET never_play = NOT never_play WHERE id = :id")
    abstract suspend fun toggleNeverPlay(id: Long)

    @Query("SELECT id, media_uri, size_bytes, modified_at, duration_ms, missing FROM songs s WHERE $LOCAL")
    abstract suspend fun known(): List<KnownSong>

    @Query("UPDATE songs SET missing = :missing WHERE id IN (:ids)")
    abstract suspend fun setMissing(ids: List<Long>, missing: Boolean)

    @Query("SELECT id, media_uri FROM songs s WHERE $LOCAL AND cover_key IS NULL AND missing = 0 ORDER BY id")
    abstract suspend fun withoutCover(): List<CoverTarget>

    @Query("UPDATE songs SET cover_key = :key, cover_color = :color WHERE id = :id")
    protected abstract suspend fun setCover(id: Long, key: String, color: Int?)

    @Transaction
    open suspend fun setCovers(covers: List<CoverResult>) =
        covers.forEach { setCover(it.songId, it.key.orEmpty(), it.color) }

    /** Aynı video varsa (indirilmiş ya da çevrimiçi) onun kimliği verilir, satır bozulmaz. */
    @Transaction
    open suspend fun saveOnline(songs: List<OnlineSong>, now: Long): List<Long> = songs.map { song ->
        val existing = findVideo(song.videoId)
        if (existing != null) {
            touchOnline(existing, now)
            return@map existing
        }
        insertSong(
            SongEntity(
                title = song.title,
                titleRaw = song.titleRaw,
                artistId = song.artist?.let { artistId(it) },
                albumId = null,
                trackNo = null,
                durationMs = song.durationMs,
                mediaUri = OnlineUri.of(song.videoId),
                folder = "",
                sizeBytes = 0,
                modifiedAt = 0,
                codec = null,
                bitrate = null,
                searchText = TextKey.norm(listOfNotNull(song.title, song.artist).joinToString(" ")),
                videoId = song.videoId,
                channelTitle = song.channel,
                addedAt = now,
            ),
        )
    }

    @Query("SELECT id FROM songs WHERE video_id = :videoId")
    protected abstract suspend fun findVideo(videoId: String): Long?

    @Query("UPDATE songs SET added_at = :now WHERE id = :id AND media_uri LIKE 'youtube:%'")
    protected abstract suspend fun touchOnline(id: Long, now: Long)

    @Query("UPDATE songs SET duration_ms = :durationMs WHERE id = :id AND duration_ms = 0")
    abstract suspend fun fillDuration(id: Long, durationMs: Long)

    /** Beğenilmemiş, listede ve sırada olmayan eski çevrimiçi satırlar. Dosyası olan şarkıya dokunmaz. */
    @Query(
        """DELETE FROM songs WHERE media_uri LIKE 'youtube:%' AND liked = 0 AND never_play = 0 AND added_at < :before
        AND id NOT IN (SELECT song_id FROM playlist_songs) AND id NOT IN (SELECT song_id FROM queue_items)""",
    )
    abstract suspend fun deleteOldOnline(before: Long)

    @Transaction
    open suspend fun save(drafts: List<SongDraft>) = drafts.forEach { saveOne(it) }

    /**
     * İndirilen şarkı. Aynı video çevrimiçi çalınmışsa onun satırı dosyaya döner; beğeni, listeler ve söz kalır.
     * Tarama dosyayı önce gördüyse iki satır birleşir.
     */
    @Transaction
    open suspend fun importDownload(draft: SongDraft, videoId: String, channel: String?): Long {
        val known = findVideo(videoId)
        val scanned = findUri(draft.mediaUri)
        if (known != null && scanned != null && known != scanned) deleteSong(scanned)
        val id = saveOne(draft.copy(existingId = known ?: scanned))
        setSource(id, videoId, channel, draft.addedAt)
        return id
    }

    @Query("SELECT id FROM songs WHERE media_uri = :uri")
    protected abstract suspend fun findUri(uri: String): Long?

    /** Yalnız satır; dosyaya dokunmaz. */
    @Query("DELETE FROM songs WHERE id = :id")
    protected abstract suspend fun deleteSong(id: Long)

    @Query("UPDATE songs SET video_id = :videoId, channel_title = :channel, added_at = :addedAt WHERE id = :id")
    protected abstract suspend fun setSource(id: Long, videoId: String, channel: String?, addedAt: Long)

    private suspend fun saveOne(draft: SongDraft): Long {
        val artistId = draft.artist?.let { artistId(it) }
        val albumArtistId = (draft.albumArtist ?: draft.artist)?.let { artistId(it) }
        val albumId = draft.album?.let { albumId(it, albumArtistId, draft.year) }
        val searchText = TextKey.norm(listOfNotNull(draft.title, draft.artist, draft.album).joinToString(" "))
        // Tarama sürerken indirme aynı dosyayı eklemiş olabilir.
        val existing = draft.existingId ?: findUri(draft.mediaUri)
        if (existing == null) {
            return insertSong(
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
            return existing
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
        const val PLAYABLE_COLUMNS = """SELECT s.id, s.title, ar.name AS artist, al.name AS album, s.artist_id,
            s.duration_ms, s.media_uri, NULLIF(s.cover_key, '') AS cover_key, s.cover_color, s.missing, s.liked,
            s.never_play, s.codec, s.bitrate, s.folder, s.size_bytes
            FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id"""
    }
}

data class CoverTarget(val id: Long, @ColumnInfo(name = "media_uri") val mediaUri: String)

/** Şarkı satırı için sütunlar; ardından WHERE ya da ORDER BY gelir. */
internal const val SONG_LIST_COLUMNS = """SELECT s.id, s.title, ar.name AS artist, al.name AS album, s.duration_ms,
    NULLIF(s.cover_key, '') AS cover_key, s.cover_color, s.missing, s.added_at, s.play_count,
    s.media_uri LIKE 'youtube:%' AS online
    FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id"""

/** Telefonda dosyası olan şarkılar; çevrimiçi çalınanlar kütüphanede görünmez. */
internal const val LOCAL = "s.media_uri NOT LIKE 'youtube:%'"
