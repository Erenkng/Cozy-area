package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Takip edilen sanatçı. Kitaplıkta şarkısı olmayabilir, bu yüzden artists tablosuna bağlı değildir. */
@Entity(tableName = "followed_artists")
data class FollowedArtistEntity(
    @PrimaryKey @ColumnInfo(name = "name_key") val nameKey: String,
    val name: String,
    /** Katalogdaki numarası; ilk bakışta bulunur. */
    val number: String? = null,
    @ColumnInfo(name = "followed_at") val followedAt: Long,
)

@Dao
interface FollowedArtistDao {
    @Query("SELECT * FROM followed_artists ORDER BY followed_at DESC")
    fun observe(): Flow<List<FollowedArtistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(artist: FollowedArtistEntity)

    @Query("DELETE FROM followed_artists WHERE name_key = :nameKey")
    suspend fun remove(nameKey: String)
}
