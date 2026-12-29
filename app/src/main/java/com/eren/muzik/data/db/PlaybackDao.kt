package com.eren.muzik.data.db

import com.eren.muzik.data.PlayRow
import kotlinx.coroutines.flow.Flow
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

data class SongLists(val songId: Long, val lists: Int)

@Dao
abstract class PlaybackDao {
    @Query("SELECT * FROM queue_items ORDER BY position")
    abstract suspend fun queue(): List<QueueItemEntity>

    @Query("SELECT * FROM player_state WHERE id = 1")
    abstract suspend fun state(): PlayerStateEntity?

    @Transaction
    open suspend fun replace(items: List<QueueItemEntity>, state: PlayerStateEntity) {
        clearQueue()
        insertQueue(items)
        upsertState(state)
    }

    @Query("UPDATE player_state SET queue_item_id = :itemId, position_ms = :positionMs, updated_at = :now WHERE id = 1")
    abstract suspend fun savePosition(itemId: Long, positionMs: Long, now: Long)

    @Transaction
    open suspend fun recordPlay(event: PlayEventEntity, counts: Boolean) {
        insertEvent(event)
        if (counts) countPlay(event.songId, event.startedAt)
    }

    /** Yarıda bırakılmayan dinlemeler. */
    @Query(
        """SELECT e.song_id, s.title, ar.name AS artist, NULLIF(s.cover_key, '') AS cover_key, s.cover_color, e.started_at, e.listened_ms
        FROM play_events e JOIN songs s ON s.id = e.song_id LEFT JOIN artists ar ON ar.id = s.artist_id
        WHERE e.started_at > :since AND e.listened_ms > 15000 ORDER BY e.started_at""",
    )
    abstract fun plays(since: Long): Flow<List<PlayRow>>

    /** Son çalınanlar, en yenisi başta: yarıda bırakılanlar da var, yalnız üstünden geçilenler yok. Dosyası kaybolan çalınamaz, görünmez. */
    @Query(
        """SELECT e.song_id, s.title, ar.name AS artist, NULLIF(s.cover_key, '') AS cover_key, s.cover_color, e.started_at, e.listened_ms
        FROM play_events e JOIN songs s ON s.id = e.song_id LEFT JOIN artists ar ON ar.id = s.artist_id
        WHERE e.listened_ms > 5000 AND s.missing = 0 ORDER BY e.started_at DESC, e.id DESC LIMIT :most""",
    )
    abstract fun recent(most: Int): Flow<List<PlayRow>>

    /** Atlananlar dahil bütün dinlemeler. */
    @Query("SELECT * FROM play_events WHERE started_at > :since ORDER BY started_at")
    abstract suspend fun events(since: Long): List<PlayEventEntity>

    /** Sözlerin ne zaman bulunduğu ve kendileri; konusu çıkarılsın diye. */
    @Query("SELECT song_id AS songId, fetched_at AS fetchedAt FROM lyrics WHERE content IS NOT NULL")
    abstract suspend fun stamps(): List<LyricsStamp>

    @Query("SELECT song_id AS songId, fetched_at AS fetchedAt, content FROM lyrics WHERE song_id IN (:ids)")
    abstract suspend fun contents(ids: List<Long>): List<LyricsText>

    /** Şarkıların kaç listede olduğu. */
    @Query("SELECT song_id AS songId, COUNT(*) AS lists FROM playlist_songs GROUP BY song_id")
    abstract suspend fun listCounts(): List<SongLists>

    @Query("DELETE FROM queue_items")
    protected abstract suspend fun clearQueue()

    @Insert
    protected abstract suspend fun insertQueue(items: List<QueueItemEntity>)

    @Upsert
    protected abstract suspend fun upsertState(state: PlayerStateEntity)

    @Insert
    protected abstract suspend fun insertEvent(event: PlayEventEntity)

    @Query("UPDATE songs SET play_count = play_count + 1, last_played_at = :at WHERE id = :songId")
    protected abstract suspend fun countPlay(songId: Long, at: Long)
}
