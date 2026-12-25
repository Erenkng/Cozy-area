package com.eren.muzik.data.db

import androidx.room.Embedded
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Kuyruk satırı ve şarkının kitaplıktaki kapağı. */
data class DownloadRow(@Embedded val download: DownloadEntity, @ColumnInfo(name = "cover_key") val coverKey: String?, @ColumnInfo(name = "cover_color") val coverColor: Int?)

/** Durum adları: DownloadState. */
@Dao
interface DownloadDao {
    /** İnmeden önce de çevrimiçi satırı vardır; inince [DownloadEntity.songId]. */
    @Query(
        """SELECT d.*, s.cover_key, s.cover_color FROM downloads d
        LEFT JOIN songs s ON s.id = COALESCE(d.song_id, (SELECT id FROM songs WHERE media_uri = 'youtube:' || d.video_id))
        ORDER BY d.created_at, d.rowid""",
    )
    fun observe(): Flow<List<DownloadRow>>

    /** Aynı video sırada varsa eklenmez, -1 döner. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(download: DownloadEntity): Long

    /** Ağ yüzünden bekleyen, yeniden çağrıldığında bağlantı geldiği için hazırdır. */
    @Query("SELECT * FROM downloads WHERE state IN ('QUEUED', 'WAITING_NETWORK', 'WAITING_RETRY') ORDER BY created_at, rowid LIMIT 1")
    suspend fun next(): DownloadEntity?

    @Query("SELECT MAX(retry_at) FROM downloads WHERE state = 'WAITING_RETRY' AND retry_at > :now")
    suspend fun waitUntil(now: Long): Long?

    @Query("SELECT id FROM downloads WHERE state NOT IN ('DONE', 'FAILED')")
    suspend fun unfinishedIds(): List<String>

    @Query("UPDATE downloads SET state = 'QUEUED', updated_at = :now WHERE state NOT IN ('QUEUED', 'WAITING_NETWORK', 'WAITING_RETRY', 'DONE', 'FAILED')")
    suspend fun recover(now: Long)

    @Query("UPDATE downloads SET state = 'ACTIVE', client_mode = :mode, error_code = NULL, retry_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun start(id: String, mode: String, now: Long)

    @Query("UPDATE downloads SET state = :state, error_code = :error, retry_at = :retryAt, updated_at = :now WHERE id = :id")
    suspend fun setState(id: String, state: String, error: String?, retryAt: Long?, now: Long)

    @Query("UPDATE downloads SET state = 'WAITING_NETWORK', error_code = :error, attempt = attempt + 1, updated_at = :now WHERE id = :id")
    suspend fun waitNetwork(id: String, error: String, now: Long)

    @Query("UPDATE downloads SET state = 'FAILED', error_code = :error, error_log = :log, updated_at = :now WHERE id = :id")
    suspend fun fail(id: String, error: String, log: String, now: Long)

    @Query("UPDATE downloads SET state = 'DONE', song_id = :songId, progress = 1, error_code = NULL, error_log = NULL, updated_at = :now WHERE id = :id")
    suspend fun done(id: String, songId: Long, now: Long)

    @Query("UPDATE downloads SET state = 'QUEUED', attempt = 0, retry_at = NULL, error_code = NULL, error_log = NULL, updated_at = :now WHERE id = :id")
    suspend fun reset(id: String, now: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM downloads WHERE video_id = :videoId AND state IN ('DONE', 'FAILED')")
    suspend fun removeFinished(videoId: String)

    @Query("DELETE FROM downloads WHERE state = 'DONE'")
    suspend fun clearDone()

    /** Katalog anahtarı songs içinde kalmaz; bağ, biten indirmenin satırındadır. */
    @Query(
        """SELECT s.id FROM songs s WHERE missing = 0 AND $LOCAL
        AND (video_id = :videoId OR s.id = (SELECT song_id FROM downloads WHERE video_id = :videoId AND state = 'DONE')) LIMIT 1""",
    )
    suspend fun songOf(videoId: String): Long?

    @Query("SELECT video_id FROM songs s WHERE video_id IS NOT NULL AND missing = 0 AND $LOCAL")
    fun observeOwned(): Flow<List<String>>
}
