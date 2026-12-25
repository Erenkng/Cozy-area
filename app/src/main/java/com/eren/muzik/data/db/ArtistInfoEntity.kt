package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.eren.muzik.data.ArtistRef
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.Flow

/** İnternetten alınan sanatçı bilgisi; bir kez alınınca çevrimdışı okunur. */
@Entity(
    tableName = "artist_info",
    foreignKeys = [ForeignKey(ArtistEntity::class, ["id"], ["artist_id"], onDelete = ForeignKey.CASCADE)],
)
data class ArtistInfoEntity(
    @PrimaryKey @ColumnInfo(name = "artist_id") val artistId: Long,
    val state: String,
    val mbid: String? = null,
    val bio: String? = null,
    @ColumnInfo(name = "bio_url") val bioUrl: String? = null,
    @ColumnInfo(name = "is_group") val isGroup: Boolean? = null,
    val place: String? = null,
    @ColumnInfo(name = "begin_year") val beginYear: Int? = null,
    @ColumnInfo(name = "end_year") val endYear: Int? = null,
    val genres: String? = null,
    val discography: String? = null,
    @ColumnInfo(name = "image_key") val imageKey: String? = null,
    @ColumnInfo(name = "image_color") val imageColor: Int? = null,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

/** Sanatçının zevke bakarken gerekenleri. */
data class ArtistTraits(val name: String, val place: String?, val genres: String?)

@Dao
interface ArtistInfoDao {
    @Query("SELECT a.name, i.place, i.genres FROM artist_info i JOIN artists a ON a.id = i.artist_id WHERE i.place IS NOT NULL OR i.genres IS NOT NULL")
    suspend fun traits(): List<ArtistTraits>

    @Query("SELECT * FROM artist_info WHERE artist_id = :artistId")
    fun observe(artistId: Long): Flow<ArtistInfoEntity?>

    @Query("SELECT * FROM artist_info WHERE artist_id = :artistId")
    suspend fun get(artistId: Long): ArtistInfoEntity?

    @Upsert
    suspend fun save(info: ArtistInfoEntity)

    @Query("SELECT id, name FROM artists WHERE id = :id")
    suspend fun artist(id: Long): ArtistRef?

    /**
     * Yenilenmesi gerekenler: hiç bakılmamış, bulunup [foundBefore]'dan eski ya da bulunamayıp [missingBefore]'dan
     * eski. Çok şarkısı olan önce. Kullanıcının "yanlış" dediği (hidden) bir daha sorulmaz.
     */
    @Query(
        """SELECT ar.id, ar.name FROM artists ar JOIN songs s ON s.artist_id = ar.id AND $LOCAL
        LEFT JOIN artist_info i ON i.artist_id = ar.id
        WHERE i.artist_id IS NULL OR (i.state = 'found' AND i.fetched_at < :foundBefore)
        OR (i.state = 'none' AND i.fetched_at < :missingBefore)
        GROUP BY ar.id ORDER BY i.artist_id IS NOT NULL, COUNT(*) DESC LIMIT :limit""",
    )
    suspend fun stale(foundBefore: Long, missingBefore: Long, limit: Int): List<ArtistRef>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.artist_id = :artistId AND s.play_count > 0 ORDER BY s.play_count DESC, s.last_played_at DESC LIMIT 5")
    fun mostPlayed(artistId: Long): Flow<List<SongListItem>>
}
