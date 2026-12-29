package com.eren.muzik.data.db

import com.eren.muzik.mix.MixStyle
import com.eren.muzik.mix.MixChoice
import com.eren.muzik.mix.BeatGrid
import com.eren.muzik.mix.Hook
import com.eren.muzik.mix.SongShape
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

// Tek kaynak docs/sema.sql. Alanların anlamı orada yazar; farkı SchemaTest yakalar.

@Entity(tableName = "artists", indices = [Index("name_key", unique = true)])
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
)

@Entity(
    tableName = "albums",
    foreignKeys = [
        ForeignKey(ArtistEntity::class, ["id"], ["artist_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("name_key", "artist_id", unique = true)],
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "artist_id") val artistId: Long?,
    val year: Int?,
)

@Entity(
    tableName = "songs",
    foreignKeys = [
        ForeignKey(ArtistEntity::class, ["id"], ["artist_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AlbumEntity::class, ["id"], ["album_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("artist_id"),
        Index("album_id"),
        Index("added_at"),
        Index("last_played_at"),
        Index("media_uri", unique = true),
        Index("video_id", unique = true),
    ],
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(name = "title_raw") val titleRaw: String,
    @ColumnInfo(name = "user_edited", defaultValue = "0") val userEdited: Boolean = false,
    @ColumnInfo(name = "artist_id") val artistId: Long?,
    @ColumnInfo(name = "album_id") val albumId: Long?,
    @ColumnInfo(name = "track_no") val trackNo: Int?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "media_uri") val mediaUri: String,
    val folder: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "modified_at") val modifiedAt: Long,
    val codec: String?,
    val bitrate: Int?,
    val lufs: Double? = null,
    @ColumnInfo(name = "peak_db") val peakDb: Double? = null,
    @ColumnInfo(name = "cover_key") val coverKey: String? = null,
    @ColumnInfo(name = "cover_color") val coverColor: Int? = null,
    @ColumnInfo(name = "search_text") val searchText: String,
    @ColumnInfo(name = "video_id") val videoId: String? = null,
    @ColumnInfo(name = "channel_title") val channelTitle: String? = null,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(defaultValue = "0") val missing: Boolean = false,
    @ColumnInfo(defaultValue = "0") val liked: Boolean = false,
    @ColumnInfo(name = "never_play", defaultValue = "0") val neverPlay: Boolean = false,
    @ColumnInfo(name = "play_count", defaultValue = "0") val playCount: Int = 0,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long? = null,
    @ColumnInfo(name = "resume_ms", defaultValue = "0") val resumeMs: Long = 0,
    @ColumnInfo(name = "tagged_at") val taggedAt: Long? = null,
)

@Fts4(contentEntity = SongEntity::class)
@Entity(tableName = "songs_fts")
data class SongFtsEntity(
    @ColumnInfo(name = "search_text") val searchText: String,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Tasarlanan kapak; yoksa şarkıların kapaklarından oluşur. */
    @ColumnInfo(name = "cover_key") val coverKey: String? = null,
    @ColumnInfo(name = "cover_color") val coverColor: Int? = null,
    /** CoverDesign.save(); yeniden düzenlemek için. */
    @ColumnInfo(name = "cover_design") val coverDesign: String? = null,
    /** Mix açık: bu listede şarkılar her zaman birbirine karışır. */
    @ColumnInfo(name = "mix", defaultValue = "0") val mix: Boolean = false,
)

/** Listede art arda gelen iki şarkı için elle kurulan geçiş. Satır yoksa geçişi uygulama seçer. */
@Entity(
    tableName = "mix_choices",
    primaryKeys = ["playlist_id", "from_song", "to_song"],
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, ["id"], ["playlist_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SongEntity::class, ["id"], ["from_song"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SongEntity::class, ["id"], ["to_song"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("from_song"), Index("to_song")],
)
data class MixChoiceEntity(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "from_song") val fromSong: Long,
    @ColumnInfo(name = "to_song") val toSong: Long,
    /** MixStyle adı; "NONE" geçiş yok. */
    val style: String,
    /** Üst üste binende vuruş, sade geçişte saniye. */
    val length: Int,
    @ColumnInfo(name = "leave_s") val leave: Double,
    @ColumnInfo(name = "enter_s") val enter: Double,
) {
    /** Bilinmeyen efekt (yeni sürümün yedeği) null: uygulama seçer. */
    fun choice(): MixChoice? = if (style == NONE) MixChoice(null, length, leave, enter) else MixStyle.entries.find { it.name == style }?.let { MixChoice(it, length, leave, enter) }

    companion object {
        const val NONE = "NONE"
        fun of(list: Long, from: Long, to: Long, choice: MixChoice) = MixChoiceEntity(list, from, to, choice.style?.name ?: NONE, choice.length, choice.leave, choice.enter)
    }
}

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlist_id", "song_id"],
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, ["id"], ["playlist_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SongEntity::class, ["id"], ["song_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("song_id")],
)
data class PlaylistSongEntity(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "song_id") val songId: Long,
    val position: Double,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(
    tableName = "song_shapes",
    foreignKeys = [ForeignKey(SongEntity::class, ["id"], ["song_id"], onDelete = ForeignKey.CASCADE)],
)
data class SongShapeEntity(
    @PrimaryKey @ColumnInfo(name = "song_id") val songId: Long,
    @ColumnInfo(name = "start_s") val start: Double,
    @ColumnInfo(name = "end_s") val end: Double,
    @ColumnInfo(name = "body_start_s") val bodyStart: Double,
    @ColumnInfo(name = "body_end_s") val bodyEnd: Double,
    @ColumnInfo(name = "head_first_s") val headFirst: Double?,
    @ColumnInfo(name = "head_period_s") val headPeriod: Double?,
    @ColumnInfo(name = "head_trust") val headTrust: Double?,
    @ColumnInfo(name = "tail_first_s") val tailFirst: Double?,
    @ColumnInfo(name = "tail_period_s") val tailPeriod: Double?,
    @ColumnInfo(name = "tail_trust") val tailTrust: Double?,
    @ColumnInfo(name = "music_key") val key: Int?,
    /** Ölçü başının doğru olma ihtimali. */
    @ColumnInfo(name = "head_bar") val headBar: Double? = null,
    @ColumnInfo(name = "tail_bar") val tailBar: Double? = null,
    /** Ölçen yöntem; [METHOD]'dan eskiler yeniden ölçülür. */
    @ColumnInfo(name = "method", defaultValue = "0") val method: Int = METHOD,
    /** Sesin tınısı, virgülle; boş: çıkarılamadı, NULL: daha ölçülmedi. */
    @ColumnInfo(name = "sound") val sound: String? = null,
    /** Nakarat: "nakarat;baş;son;baştaki vuruş;sondaki vuruş;son nakaratın bitişi". Boş: bulunamadı, NULL: daha aranmadı. */
    @ColumnInfo(name = "hook") val hook: String? = null,
) {
    /** Ölçülemeyen dosyada null. */
    fun shape(): SongShape? {
        // Eski yöntemin güveni başka ölçektedir; yenisi gelene dek vuruşlarına güvenilmez.
        fun grid(first: Double?, period: Double?, trust: Double?, bar: Double?) = if (first == null || period == null || trust == null || method < METHOD) null else BeatGrid(first, period, trust, bar ?: 0.0)
        return if (end <= start) null else SongShape(start, end, bodyStart, bodyEnd, grid(headFirst, headPeriod, headTrust, headBar), grid(tailFirst, tailPeriod, tailTrust, tailBar), key, hook = readHook(hook))
    }

    companion object {
        fun of(songId: Long, shape: SongShape?) = SongShapeEntity(
            songId, shape?.start ?: 0.0, shape?.end ?: 0.0, shape?.bodyStart ?: 0.0, shape?.bodyEnd ?: 0.0,
            shape?.head?.first, shape?.head?.period, shape?.head?.trust, shape?.tail?.first, shape?.tail?.period, shape?.tail?.trust, shape?.key, shape?.head?.bar, shape?.tail?.bar,
            sound = shape?.sound?.joinToString(",") { "%.3f".format(java.util.Locale.ROOT, it) }.orEmpty(),
            hook = shape?.hook?.let { h -> listOf(h.chorus, h.from, h.to).joinToString(";", transform = ::fine) + ";" + grid(h.head) + ";" + grid(h.tail) + ";" + (h.last?.let(::fine) ?: "") }.orEmpty(),
        )

        private fun fine(x: Double) = "%.4f".format(java.util.Locale.ROOT, x)
        private fun grid(of: BeatGrid?) = of?.let { listOf(it.first, it.period, it.trust, it.bar).joinToString(",") }.orEmpty()
        private fun readGrid(text: String) = text.split(',').mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == 4 }?.let { (first, period, trust, bar) -> BeatGrid(first, period, trust, bar) }
        internal fun readHook(text: String?): Hook? {
            val parts = text?.split(';')?.takeIf { it.size in 5..6 } ?: return null
            return Hook(parts[0].toDoubleOrNull() ?: return null, parts[1].toDoubleOrNull() ?: return null, parts[2].toDoubleOrNull() ?: return null, readGrid(parts[3]), readGrid(parts[4]), parts.getOrNull(5)?.toDoubleOrNull())
        }

        const val METHOD = 1
    }
}
