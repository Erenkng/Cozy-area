package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "queue_items",
    foreignKeys = [ForeignKey(SongEntity::class, ["id"], ["song_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("position"), Index("song_id")],
)
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "song_id") val songId: Long,
    val position: Double,
    val origin: String,
    @ColumnInfo(name = "source_index") val sourceIndex: Int?,
)

/** Tek satırlık tablo: id hep 1'dir. */
@Entity(tableName = "player_state")
data class PlayerStateEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "queue_item_id") val queueItemId: Long?,
    @ColumnInfo(name = "position_ms", defaultValue = "0") val positionMs: Long = 0,
    @ColumnInfo(defaultValue = "0") val shuffle: Boolean = false,
    @ColumnInfo(name = "repeat_mode", defaultValue = "0") val repeatMode: Int = 0,
    @ColumnInfo(name = "context_type") val contextType: String?,
    @ColumnInfo(name = "context_id") val contextId: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    init {
        // sema.sql'deki CHECK (id = 1); Room CHECK yazamıyor.
        require(id == 1) { "player_state tek satırdır" }
    }
}

@Entity(
    tableName = "play_events",
    foreignKeys = [ForeignKey(SongEntity::class, ["id"], ["song_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("song_id", "started_at")],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "song_id") val songId: Long,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "listened_ms") val listenedMs: Long,
    @ColumnInfo(name = "end_reason") val endReason: String,
    /** Neden bırakıldığı ve çalarken yapılanlar; [com.eren.muzik.dj.DjSignal] bitleri. */
    @ColumnInfo(name = "signals", defaultValue = "0") val signals: Int = 0,
    /** Sesin çıktığı aygıt. */
    @ColumnInfo(name = "device") val device: String? = null,
)
