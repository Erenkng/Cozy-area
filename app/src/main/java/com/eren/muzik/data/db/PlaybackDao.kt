package com.eren.muzik.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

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
