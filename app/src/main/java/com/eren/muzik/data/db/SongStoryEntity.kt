package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Şarkının ansiklopediden kısa hikâyesi. [text] NULL: bakıldı, yoktu. */
@Entity(tableName = "song_stories", foreignKeys = [ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["song_id"], onDelete = ForeignKey.CASCADE)])
data class SongStoryEntity(
    @PrimaryKey @ColumnInfo(name = "song_id") val songId: Long,
    @ColumnInfo(name = "text") val text: String?,
    @ColumnInfo(name = "url") val url: String?,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

@Dao
interface SongStoryDao {
    @Query("SELECT * FROM song_stories WHERE song_id = :id")
    fun observe(id: Long): Flow<SongStoryEntity?>

    @Query("SELECT * FROM song_stories WHERE song_id = :id")
    suspend fun get(id: Long): SongStoryEntity?

    @Upsert
    suspend fun save(story: SongStoryEntity)
}
