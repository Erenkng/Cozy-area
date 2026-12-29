package com.eren.muzik.data

import kotlinx.coroutines.flow.Flow
import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.PlayEventEntity
import com.eren.muzik.data.db.PlaybackDao
import com.eren.muzik.data.db.PlayerStateEntity
import com.eren.muzik.data.db.QueueItemEntity

/** Kaydedilmiş sıra. Kuralları bilmez; player paketi yorumlar. */
data class SavedQueue(
    val items: List<QueueItemEntity>,
    val currentItemId: Long?,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
    val contextType: String?,
    val contextId: String?,
)

class QueueRepo(private val dao: PlaybackDao, private val clock: Clock) {
    suspend fun load(): SavedQueue? {
        val state = dao.state() ?: return null
        return SavedQueue(
            dao.queue(), state.queueItemId, state.positionMs, state.shuffle, state.repeatMode, state.contextType,
            state.contextId,
        )
    }

    suspend fun save(queue: SavedQueue) = dao.replace(
        queue.items,
        PlayerStateEntity(
            queueItemId = queue.currentItemId,
            positionMs = queue.positionMs,
            shuffle = queue.shuffle,
            repeatMode = queue.repeatMode,
            contextType = queue.contextType,
            contextId = queue.contextId,
            updatedAt = clock.wallMs(),
        ),
    )

    /** Son [days] günün dinlemeleri; çoğu iş için dört ay yeter. */
    fun plays(days: Long = 120): Flow<List<PlayRow>> = dao.plays(clock.wallMs() - days * 24 * 60 * 60 * 1000)

    /** Son çalınanlar, en yenisi başta. */
    fun recent(): Flow<List<PlayRow>> = dao.recent(300)

    suspend fun savePosition(itemId: Long, positionMs: Long) = dao.savePosition(itemId, positionMs, clock.wallMs())

    suspend fun recordPlay(songId: Long, startedAt: Long, listenedMs: Long, endReason: String, counts: Boolean, signals: Int = 0, device: String? = null) =
        dao.recordPlay(
            PlayEventEntity(songId = songId, startedAt = startedAt, listenedMs = listenedMs, endReason = endReason, signals = signals, device = device),
            counts,
        )
}
