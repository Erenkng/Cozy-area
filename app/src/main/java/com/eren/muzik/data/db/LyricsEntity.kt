package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Şarkının sözü; bir kez bulununca internetsiz okunur. */
@Entity(
    tableName = "lyrics",
    foreignKeys = [ForeignKey(SongEntity::class, ["id"], ["song_id"], onDelete = ForeignKey.CASCADE)],
)
data class LyricsEntity(
    @PrimaryKey @ColumnInfo(name = "song_id") val songId: Long,
    val state: String,
    val source: String,
    @ColumnInfo(name = "source_id") val sourceId: Long? = null,
    val content: String? = null,
    @ColumnInfo(name = "offset_ms", defaultValue = "0") val offsetMs: Long = 0,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
    val translation: String? = null,
    /** Kullanıcı en az bir satırı elle düzeltti; kendiliğinden silinmez. */
    @ColumnInfo(name = "translation_edited", defaultValue = "0") val translationEdited: Boolean = false,
    /** TranslationModel.source; null: telefon kendiliğinden çevirdi. */
    @ColumnInfo(name = "translation_source") val translationSource: String? = null,
)

data class LyricsStamp(val songId: Long, val fetchedAt: Long)
data class LyricsText(val songId: Long, val fetchedAt: Long, val content: String?)

/** Dosyası telefonda olan şarkının bulunan sözü. */
data class LyricsOnPhone(
    val title: String,
    val artist: String?,
    val folder: String,
    @ColumnInfo(name = "media_uri") val mediaUri: String,
    val content: String?,
    @ColumnInfo(name = "offset_ms") val offsetMs: Long,
)

/** Sözü aranacak şarkı. */
data class LyricsTarget(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "title_raw") val titleRaw: String,
    val artist: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE song_id = :songId")
    fun observe(songId: Long): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyrics WHERE song_id = :songId")
    suspend fun get(songId: Long): LyricsEntity?

    @Upsert
    suspend fun save(lyrics: LyricsEntity)

    /** Aynı sözün başka bir kayıttaki çevirisi: çevrimiçi dinlenen şarkı sonradan inmiş olabilir. */
    @Query("SELECT * FROM lyrics WHERE content = :content AND song_id != :songId AND translation IS NOT NULL ORDER BY translation_edited DESC, translation_source IS NULL LIMIT 1")
    suspend fun sameTranslated(songId: Long, content: String): LyricsEntity?

    @Query("UPDATE lyrics SET translation = :translation, translation_source = :source WHERE song_id = :songId")
    suspend fun setTranslation(songId: Long, translation: String, source: String?)

    /** Söz bu sırada değiştiyse yazılmaz. */
    @Query("UPDATE lyrics SET translation = :translation, translation_source = :source, translation_edited = 0 WHERE song_id = :songId AND content = :content")
    suspend fun replaceTranslation(songId: Long, content: String?, translation: String, source: String)

    @Query("UPDATE lyrics SET translation = :translation, translation_edited = 1 WHERE song_id = :songId")
    suspend fun editTranslation(songId: Long, translation: String)

    @Query("UPDATE lyrics SET translation = NULL WHERE translation_edited = 0")
    suspend fun clearTranslations()

    @Query("UPDATE lyrics SET offset_ms = :offsetMs WHERE song_id = :songId")
    suspend fun setOffset(songId: Long, offsetMs: Long)

    @Query("SELECT s.id, s.title, s.title_raw, ar.name AS artist, s.duration_ms FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id WHERE s.id = :songId")
    suspend fun target(songId: Long): LyricsTarget?

    /** Sözü hiç aranmamış şarkılar; çok dinlenen önce. Konuşma kaydı ve çok uzun parça aranmaz. */
    @Query(
        """SELECT s.id, s.title, s.title_raw, ar.name AS artist, s.duration_ms FROM songs s JOIN artists ar ON ar.id = s.artist_id
        LEFT JOIN lyrics l ON l.song_id = s.id
        WHERE l.song_id IS NULL AND s.missing = 0 AND s.duration_ms BETWEEN 40000 AND 900000
        ORDER BY s.liked DESC, s.play_count DESC, s.added_at DESC LIMIT :limit""",
    )
    suspend fun unsearched(limit: Int): List<LyricsTarget>
}
