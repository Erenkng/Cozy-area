package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class CareSong(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "title_raw") val titleRaw: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "media_uri") val mediaUri: String,
    @ColumnInfo(name = "video_id") val videoId: String?,
    val folder: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    val codec: String?,
    val bitrate: Int?,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
    val missing: Boolean,
    val liked: Boolean,
    @ColumnInfo(name = "never_play") val neverPlay: Boolean,
    @ColumnInfo(name = "play_count") val playCount: Int,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long?,
    @ColumnInfo(name = "user_edited") val userEdited: Boolean,
)

data class ListedSong(@ColumnInfo(name = "playlist_id") val playlistId: Long, @ColumnInfo(name = "song_id") val songId: Long)
data class LyricText(@ColumnInfo(name = "song_id") val songId: Long, val content: String)

/** Yedek, kopya şarkılar, elle düzenleme ve sözlerde arama. */
@Dao
abstract class CareDao {
    @Query(
        """SELECT s.id, s.title, s.title_raw, ar.name AS artist, al.name AS album, s.duration_ms, s.media_uri, s.video_id, s.folder, s.size_bytes, s.codec, s.bitrate,
        NULLIF(s.cover_key, '') AS cover_key, s.cover_color, s.missing, s.liked, s.never_play, s.play_count, s.last_played_at, s.user_edited
        FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id ORDER BY s.id""",
    )
    abstract suspend fun songs(): List<CareSong>

    @Query("SELECT * FROM playlists ORDER BY created_at, id")
    abstract suspend fun playlists(): List<PlaylistEntity>

    @Query("SELECT playlist_id, song_id FROM playlist_songs ORDER BY playlist_id, position")
    abstract suspend fun listed(): List<ListedSong>

    @Query("SELECT * FROM playlists ORDER BY created_at, id")
    abstract fun playlistsNow(): Flow<List<PlaylistEntity>>

    @Query("SELECT playlist_id, song_id FROM playlist_songs ORDER BY playlist_id, position")
    abstract fun listedNow(): Flow<List<ListedSong>>

    @Query("SELECT id FROM songs WHERE liked = 1 ORDER BY id")
    abstract fun likedNow(): Flow<List<Long>>

    @Query("SELECT id FROM songs WHERE liked = 1 ORDER BY id")
    abstract suspend fun likedIds(): List<Long>

    @Query("SELECT id FROM songs")
    abstract suspend fun songIds(): List<Long>

    @Query("SELECT * FROM play_events ORDER BY started_at")
    abstract suspend fun events(): List<PlayEventEntity>

    /** Aynı anda başlayan aynı dinleme yeniden eklenmez. */
    @Transaction
    open suspend fun addEvents(events: List<PlayEventEntity>) {
        val have = events().mapTo(HashSet()) { it.songId to it.startedAt }
        insertEvents(events.filter { have.add(it.songId to it.startedAt) })
    }

    @Insert
    protected abstract suspend fun insertEvents(events: List<PlayEventEntity>)

    /** Yedekteki işaretler var olanların üstüne eklenir, hiçbir şey geri alınmaz. */
    @Query(
        """UPDATE songs SET liked = liked OR :liked, never_play = never_play OR :never, play_count = MAX(play_count, :plays),
        last_played_at = NULLIF(MAX(COALESCE(last_played_at, 0), COALESCE(:last, 0)), 0) WHERE id = :id""",
    )
    abstract suspend fun mark(id: Long, liked: Boolean, never: Boolean, plays: Int, last: Long?)

    /** [from] şarkısının listelerdeki yeri, geçmişi ve sayaçları [to] şarkısına geçer; [from] satırı silinir. */
    @Transaction
    open suspend fun merge(from: Long, to: Long) {
        moveLists(from, to)
        moveEvents(from, to)
        moveQueue(from, to)
        addMarks(from, to)
        delete(listOf(from))
    }

    /** İkisi de aynı listedeyse eskisi satırıyla birlikte gider. */
    @Query("UPDATE OR IGNORE playlist_songs SET song_id = :to WHERE song_id = :from")
    protected abstract suspend fun moveLists(from: Long, to: Long)

    @Query("UPDATE play_events SET song_id = :to WHERE song_id = :from")
    protected abstract suspend fun moveEvents(from: Long, to: Long)

    @Query("UPDATE queue_items SET song_id = :to WHERE song_id = :from")
    protected abstract suspend fun moveQueue(from: Long, to: Long)

    @Query(
        """UPDATE songs SET liked = liked OR (SELECT liked FROM songs WHERE id = :from), play_count = play_count + (SELECT play_count FROM songs WHERE id = :from),
        last_played_at = NULLIF(MAX(COALESCE(last_played_at, 0), COALESCE((SELECT last_played_at FROM songs WHERE id = :from), 0)), 0) WHERE id = :to""",
    )
    protected abstract suspend fun addMarks(from: Long, to: Long)

    /** Yalnız satırlar; dosyayı kullanıcının onayıyla Android siler. */
    @Query("DELETE FROM songs WHERE id IN (:ids)")
    abstract suspend fun delete(ids: List<Long>)

    @Query("SELECT COUNT(*) || '-' || COALESCE(MAX(fetched_at), 0) FROM lyrics WHERE state = 'found'")
    abstract suspend fun lyricsMark(): String

    @Query("SELECT song_id, content FROM lyrics WHERE state = 'found' AND content IS NOT NULL")
    abstract suspend fun lyrics(): List<LyricText>

    @Query(
        """SELECT s.title, ar.name AS artist, s.folder, s.media_uri, l.content, l.offset_ms FROM lyrics l JOIN songs s ON s.id = l.song_id
        LEFT JOIN artists ar ON ar.id = s.artist_id WHERE l.state = 'found' AND l.content IS NOT NULL AND s.missing = 0 AND s.media_uri LIKE 'content:%' ORDER BY s.id""",
    )
    abstract suspend fun onPhone(): List<LyricsOnPhone>

    /** Yazılacak bir şey değişince değişir: yeni söz, kaydırma ya da yeni inen şarkı. */
    @Query("SELECT COUNT(*) || '-' || COALESCE(MAX(l.fetched_at), 0) || '-' || COALESCE(SUM(l.offset_ms), 0) FROM lyrics l JOIN songs s ON s.id = l.song_id WHERE l.state = 'found' AND s.missing = 0 AND s.media_uri LIKE 'content:%'")
    abstract fun onPhoneMark(): Flow<String>
}
