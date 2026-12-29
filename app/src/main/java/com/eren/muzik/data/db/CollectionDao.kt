package com.eren.muzik.data.db

import com.eren.muzik.mix.MixSong
import androidx.room.Upsert
import com.eren.muzik.data.ListAdded
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionUse
import com.eren.muzik.data.PlaylistCover
import com.eren.muzik.data.PlaylistRow
import com.eren.muzik.data.SmartRow
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.Flow

/** Şarkıların kümeleri: çalma listeleri, beğenilenler, albümler, sanatçılar, klasörler. */
@Dao
abstract class CollectionDao {
    // MAX(kapak) olan satırın rengi alınır; SQLite tek MAX'ta öteki sütunları o satırdan okur.
    @Query(
        """SELECT CAST(al.id AS TEXT) AS id, al.name AS title, ar.name AS subtitle, COUNT(*) AS count,
        MAX(NULLIF(s.cover_key, '')) AS cover_key, s.cover_color
        FROM songs s JOIN albums al ON al.id = s.album_id LEFT JOIN artists ar ON ar.id = al.artist_id
        WHERE $LOCAL GROUP BY al.id ORDER BY al.name_key""",
    )
    abstract fun albums(): Flow<List<CollectionRow>>

    @Query(
        """SELECT CAST(al.id AS TEXT) AS id, al.name AS title, ar.name AS subtitle, COUNT(*) AS count,
        MAX(NULLIF(s.cover_key, '')) AS cover_key, s.cover_color
        FROM songs s JOIN albums al ON al.id = s.album_id LEFT JOIN artists ar ON ar.id = al.artist_id
        WHERE $LOCAL AND s.artist_id = :artistId GROUP BY al.id ORDER BY al.year DESC, al.name_key""",
    )
    abstract fun albumsOf(artistId: Long): Flow<List<CollectionRow>>

    /** Fotoğrafı varsa o, yoksa bir şarkısının kapağı. */
    @Query(
        """SELECT CAST(ar.id AS TEXT) AS id, ar.name AS title, NULL AS subtitle, COUNT(*) AS count,
        COALESCE(i.image_key, MAX(NULLIF(s.cover_key, ''))) AS cover_key,
        CASE WHEN i.image_key IS NULL THEN s.cover_color ELSE i.image_color END AS cover_color
        FROM songs s JOIN artists ar ON ar.id = s.artist_id LEFT JOIN artist_info i ON i.artist_id = ar.id
        WHERE $LOCAL GROUP BY ar.id ORDER BY ar.name_key""",
    )
    abstract fun artists(): Flow<List<CollectionRow>>

    @Query(
        """SELECT s.folder AS id, s.folder AS title, NULL AS subtitle, COUNT(*) AS count,
        MAX(NULLIF(s.cover_key, '')) AS cover_key, s.cover_color
        FROM songs s WHERE $LOCAL GROUP BY s.folder ORDER BY s.folder COLLATE NOCASE""",
    )
    abstract fun folders(): Flow<List<CollectionRow>>

    /** Kümelerin en son ne zaman çalındığı, çalınmadıysa eklendiği. */
    @Query(
        """SELECT 'album' AS type, CAST(s.album_id AS TEXT) AS id, MAX(MAX(COALESCE(s.last_played_at, 0), s.added_at)) AS used_at
        FROM songs s WHERE $LOCAL AND s.album_id IS NOT NULL GROUP BY s.album_id
        UNION ALL SELECT 'artist', CAST(s.artist_id AS TEXT), MAX(MAX(COALESCE(s.last_played_at, 0), s.added_at))
        FROM songs s WHERE $LOCAL AND s.artist_id IS NOT NULL GROUP BY s.artist_id
        UNION ALL SELECT 'playlist', CAST(p.id AS TEXT), MAX(p.updated_at, COALESCE((SELECT MAX(COALESCE(s.last_played_at, 0))
        FROM playlist_songs ps JOIN songs s ON s.id = ps.song_id WHERE ps.playlist_id = p.id), 0)) FROM playlists p""",
    )
    abstract fun uses(): Flow<List<CollectionUse>>

    @Query("SELECT COUNT(*) FROM songs WHERE liked = 1")
    abstract fun likedCount(): Flow<Int>

    @Query("$SONG_LIST_COLUMNS WHERE s.album_id = :id ORDER BY s.track_no IS NULL, s.track_no, s.search_text")
    abstract fun albumSongs(id: Long): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.artist_id = :id ORDER BY al.name_key IS NULL, al.name_key, s.track_no, s.search_text")
    abstract fun artistSongs(id: Long): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE s.folder = :folder ORDER BY s.search_text, s.id")
    abstract fun folderSongs(folder: String): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE s.liked = 1 ORDER BY s.search_text, s.id")
    abstract fun likedSongs(): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE s.missing = 0 AND s.play_count > 1 ORDER BY s.play_count DESC, s.last_played_at DESC LIMIT :limit")
    abstract fun mostPlayed(limit: Int): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND s.added_at > :since ORDER BY s.added_at DESC, s.id DESC")
    abstract fun addedSince(since: Long): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND s.never_play = 0 AND s.last_played_at IS NULL AND s.play_count = 0 ORDER BY s.added_at DESC, s.id DESC")
    abstract fun unheard(): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE s.missing = 0 AND s.liked = 1 AND (s.last_played_at IS NULL OR s.last_played_at < :before) ORDER BY s.last_played_at, s.id")
    abstract fun likedBefore(before: Long): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND (s.codec LIKE '%flac%' OR s.codec LIKE '%wav%' OR s.codec LIKE '%alac%') ORDER BY s.search_text, s.id")
    abstract fun lossless(): Flow<List<SongListItem>>

    /** Uygulamanın indirdikleri: kendi klasöründekiler ve sonradan başka yere taşınmış olanlar. */
    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND (s.folder = :folder OR s.folder LIKE :folder || '/%' OR s.id IN (SELECT song_id FROM downloads WHERE song_id IS NOT NULL)) ORDER BY s.added_at DESC, s.id DESC")
    abstract fun downloaded(folder: String): Flow<List<SongListItem>>

    // Rafta yalnız sayısı ve kapakları görünür; binlerce satır bunun için okunmaz.

    @Query("SELECT NULLIF(s.cover_key, '') AS cover_key, s.cover_color, (SELECT COUNT(*) FROM songs s WHERE s.missing = 0 AND s.play_count > 1) AS count FROM songs s WHERE s.missing = 0 AND s.play_count > 1 ORDER BY s.play_count DESC, s.last_played_at DESC LIMIT 60")
    abstract fun mostPlayedShelf(): Flow<List<SmartRow>>

    @Query("SELECT NULLIF(s.cover_key, '') AS cover_key, s.cover_color, (SELECT COUNT(*) FROM songs s WHERE $LOCAL AND s.missing = 0 AND s.added_at > :since) AS count FROM songs s WHERE $LOCAL AND s.missing = 0 AND s.added_at > :since ORDER BY s.added_at DESC, s.id DESC LIMIT 60")
    abstract fun addedSinceShelf(since: Long): Flow<List<SmartRow>>

    @Query("SELECT NULLIF(s.cover_key, '') AS cover_key, s.cover_color, (SELECT COUNT(*) FROM songs s WHERE $LOCAL AND s.missing = 0 AND s.never_play = 0 AND s.last_played_at IS NULL AND s.play_count = 0) AS count FROM songs s WHERE $LOCAL AND s.missing = 0 AND s.never_play = 0 AND s.last_played_at IS NULL AND s.play_count = 0 ORDER BY s.added_at DESC, s.id DESC LIMIT 60")
    abstract fun unheardShelf(): Flow<List<SmartRow>>

    @Query("SELECT NULLIF(s.cover_key, '') AS cover_key, s.cover_color, (SELECT COUNT(*) FROM songs s WHERE s.missing = 0 AND s.liked = 1 AND (s.last_played_at IS NULL OR s.last_played_at < :before)) AS count FROM songs s WHERE s.missing = 0 AND s.liked = 1 AND (s.last_played_at IS NULL OR s.last_played_at < :before) ORDER BY s.last_played_at, s.id LIMIT 60")
    abstract fun likedBeforeShelf(before: Long): Flow<List<SmartRow>>

    @Query("SELECT NULLIF(s.cover_key, '') AS cover_key, s.cover_color, (SELECT COUNT(*) FROM songs s WHERE $LOCAL AND s.missing = 0 AND (s.codec LIKE '%flac%' OR s.codec LIKE '%wav%' OR s.codec LIKE '%alac%')) AS count FROM songs s WHERE $LOCAL AND s.missing = 0 AND (s.codec LIKE '%flac%' OR s.codec LIKE '%wav%' OR s.codec LIKE '%alac%') ORDER BY s.search_text, s.id LIMIT 60")
    abstract fun losslessShelf(): Flow<List<SmartRow>>

    @Query("SELECT NULLIF(s.cover_key, '') AS cover_key, s.cover_color, (SELECT COUNT(*) FROM songs s WHERE $LOCAL AND s.missing = 0 AND (s.folder = :folder OR s.folder LIKE :folder || '/%' OR s.id IN (SELECT song_id FROM downloads WHERE song_id IS NOT NULL))) AS count FROM songs s WHERE $LOCAL AND s.missing = 0 AND (s.folder = :folder OR s.folder LIKE :folder || '/%' OR s.id IN (SELECT song_id FROM downloads WHERE song_id IS NOT NULL)) ORDER BY s.added_at DESC, s.id DESC LIMIT 60")
    abstract fun downloadedShelf(folder: String): Flow<List<SmartRow>>

    @Query("$SONG_LIST_COLUMNS JOIN playlist_songs ps ON ps.song_id = s.id WHERE ps.playlist_id = :id ORDER BY ps.position")
    abstract fun playlistSongs(id: Long): Flow<List<SongListItem>>

    /** Şarkıların listeye ne zaman eklendiği. */
    @Query("SELECT song_id AS id, added_at AS at FROM playlist_songs WHERE playlist_id = :id")
    abstract fun playlistAdded(id: Long): Flow<List<ListAdded>>

    @Query(
        """SELECT p.id, p.name, COUNT(ps.song_id) AS count, p.cover_key, p.cover_color FROM playlists p
        LEFT JOIN playlist_songs ps ON ps.playlist_id = p.id GROUP BY p.id ORDER BY p.updated_at DESC""",
    )
    abstract fun playlists(): Flow<List<PlaylistRow>>

    @Query(
        """SELECT ps.playlist_id, s.cover_key, s.cover_color FROM playlist_songs ps JOIN songs s ON s.id = ps.song_id
        WHERE s.cover_key <> '' ORDER BY ps.playlist_id, ps.position""",
    )
    abstract fun playlistCovers(): Flow<List<PlaylistCover>>

    @Query("SELECT updated_at FROM playlists WHERE id = :id")
    abstract fun playlistUpdated(id: Long): Flow<Long?>

    @Query("SELECT cover_key FROM playlists WHERE id = :id")
    abstract fun playlistCover(id: Long): Flow<String?>

    @Query("SELECT cover_design FROM playlists WHERE id = :id")
    abstract suspend fun playlistDesign(id: Long): String?

    @Query("UPDATE playlists SET cover_key = :key, cover_color = :color, cover_design = :design WHERE id = :id")
    abstract suspend fun setPlaylistCover(id: Long, key: String?, color: Int?, design: String?)

    @Query("SELECT COALESCE((SELECT mix FROM playlists WHERE id = :id), 0)")
    abstract fun mixes(id: Long): Flow<Boolean>

    /** Listedeki şarkıların hızı ve tonu; ölçüldükçe dolar. */
    @Query(
        """SELECT ps.song_id AS id, CASE WHEN sh.method >= ${SongShapeEntity.METHOD} AND sh.tail_trust >= 0.6 THEN 60.0 / sh.tail_period_s END AS bpm, sh.music_key AS `key`
        FROM playlist_songs ps LEFT JOIN song_shapes sh ON sh.song_id = ps.song_id WHERE ps.playlist_id = :id""",
    )
    abstract fun mixSongs(id: Long): Flow<List<MixSong>>

    @Query("UPDATE playlists SET mix = :on WHERE id = :id")
    abstract suspend fun setMix(id: Long, on: Boolean)

    @Query("SELECT * FROM mix_choices WHERE playlist_id = :id")
    abstract fun mixChoices(id: Long): Flow<List<MixChoiceEntity>>

    @Upsert
    abstract suspend fun saveMixChoice(choice: MixChoiceEntity)

    @Query("DELETE FROM mix_choices WHERE playlist_id = :id AND from_song = :from AND to_song = :to")
    abstract suspend fun dropMixChoice(id: Long, from: Long, to: Long)

    @Query("SELECT name FROM playlists WHERE id = :id")
    abstract fun playlistName(id: Long): Flow<String?>

    @Query("SELECT name FROM albums WHERE id = :id")
    abstract fun albumName(id: Long): Flow<String?>

    @Query("SELECT name FROM artists WHERE id = :id")
    abstract fun artistName(id: Long): Flow<String?>

    @Insert
    abstract suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updated_at = :now WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String, now: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    abstract suspend fun delete(id: Long)

    /** Sona ekler; listede olan şarkı ikinci kez eklenmez. Eklenen sayısını verir. */
    @Transaction
    open suspend fun add(playlistId: Long, songIds: List<Long>, now: Long): Int {
        var position = lastPosition(playlistId) ?: 0.0
        val added = songIds.count { insertSong(PlaylistSongEntity(playlistId, it, ++position, now)) != -1L }
        if (added > 0) touch(playlistId, now)
        return added
    }

    @Transaction
    open suspend fun remove(playlistId: Long, songIds: List<Long>, now: Long) {
        songIds.chunked(500).forEach { removeSongs(playlistId, it) }
        touch(playlistId, now)
    }

    /** [songIds] listenin yeni sırası. */
    @Transaction
    open suspend fun reorder(playlistId: Long, songIds: List<Long>) =
        songIds.forEachIndexed { index, songId -> setPosition(playlistId, songId, index + 1.0) }

    /** Listeyi [songIds] yapar; kalan şarkının eklenme zamanı korunur. Liste bu arada silindiyse dokunulmaz. */
    @Transaction
    open suspend fun replace(playlistId: Long, songIds: List<Long>, now: Long) {
        if (!hasPlaylist(playlistId)) return
        val keep = songIds.toHashSet()
        songsOf(playlistId).filter { it !in keep }.chunked(500).forEach { removeSongs(playlistId, it) }
        songIds.forEachIndexed { index, song -> if (insertSong(PlaylistSongEntity(playlistId, song, index + 1.0, now)) == -1L) setPosition(playlistId, song, index + 1.0) }
        touch(playlistId, now)
    }

    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE id = :id)")
    protected abstract suspend fun hasPlaylist(id: Long): Boolean

    @Query("SELECT song_id FROM playlist_songs WHERE playlist_id = :id")
    protected abstract suspend fun songsOf(id: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertSong(song: PlaylistSongEntity): Long

    @Query("SELECT MAX(position) FROM playlist_songs WHERE playlist_id = :playlistId")
    protected abstract suspend fun lastPosition(playlistId: Long): Double?

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :playlistId AND song_id IN (:songIds)")
    protected abstract suspend fun removeSongs(playlistId: Long, songIds: List<Long>)

    @Query("UPDATE playlist_songs SET position = :position WHERE playlist_id = :playlistId AND song_id = :songId")
    protected abstract suspend fun setPosition(playlistId: Long, songId: Long, position: Double)

    @Query("UPDATE playlists SET updated_at = :now WHERE id = :playlistId")
    protected abstract suspend fun touch(playlistId: Long, now: Long)
}
