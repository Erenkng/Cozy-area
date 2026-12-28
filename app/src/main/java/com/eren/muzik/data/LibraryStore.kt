package com.eren.muzik.data

import androidx.room.ColumnInfo

/** Taramanın bulduğu, yazılmaya hazır şarkı. */
data class SongDraft(
    /** Doluysa bu satır güncellenir, boşsa yeni satır açılır. */
    val existingId: Long?,
    val title: String,
    val titleRaw: String,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val year: Int?,
    val trackNo: Int?,
    val durationMs: Long,
    val mediaUri: String,
    val folder: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val codec: String?,
    val bitrate: Int?,
    val addedAt: Long,
)

/** Veritabanındaki şarkının dosya bilgisi; taramada karşılaştırmak için. */
data class KnownSong(
    val id: Long,
    @ColumnInfo(name = "media_uri") val mediaUri: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "modified_at") val modifiedAt: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val missing: Boolean,
)

data class SongListItem(
    val id: Long,
    val title: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
    val missing: Boolean,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "play_count") val playCount: Int,
    /** Telefonda yok, YouTube'dan çalınır. */
    val online: Boolean = false,
    val liked: Boolean = false,
    /** Çevrimiçi şarkının anahtarı; telefondakilerde null. */
    @ColumnInfo(name = "online_key") val onlineKey: String? = null,
)

/** Çalmak ve oynatıcıda göstermek için gereken her şey. */
/** En az iki şarkısı telefonda olan albüm; "Son eklenenler"de şarkıları yerine kendisi durur. */
data class RecentAlbum(
    val id: Long,
    val title: String,
    val artist: String?,
    val count: Int,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

data class PlayableSong(
    val id: Long,
    val title: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "artist_id") val artistId: Long?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "media_uri") val mediaUri: String,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
    val missing: Boolean,
    val liked: Boolean,
    @ColumnInfo(name = "never_play") val neverPlay: Boolean,
    val codec: String?,
    val bitrate: Int?,
    val folder: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "play_count") val playCount: Int = 0,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long? = null,
    @ColumnInfo(name = "added_at") val addedAt: Long = 0,
    @ColumnInfo(name = "album_id") val albumId: Long? = null,
) {
    val online: Boolean get() = OnlineUri.key(mediaUri) != null
}

/** Etiketi düzeltilebilecek şarkı. */
data class TagTarget(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "title_raw") val titleRaw: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "has_cover") val hasCover: Boolean,
    @ColumnInfo(name = "cover_key") val coverKey: String? = null,
)

/** Kapağı yenilenebilecek şarkı. */
data class CoverCandidate(
    val id: Long,
    val title: String,
    @ColumnInfo(name = "title_raw") val titleRaw: String,
    val artist: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    /** YouTube'dan indirildi; kapağı video resmidir. */
    @ColumnInfo(name = "from_video") val fromVideo: Boolean,
)

data class SongRef(val id: Long, val mediaUri: String)

/** [key] null ise kapak arandı ve bulunamadı; dosya değişene dek yeniden aranmaz. */
data class CoverResult(val songId: Long, val key: String?, val color: Int?)

/** Taramanın veritabanından istedikleri. Testte sahtesi kullanılır. */
interface LibraryStore {
    suspend fun known(): List<KnownSong>
    suspend fun save(drafts: List<SongDraft>)
    suspend fun setMissing(ids: List<Long>, missing: Boolean)
    suspend fun withoutCover(): List<SongRef>
    suspend fun setCovers(covers: List<CoverResult>)

    /** Albümünün adı klasörünün adıyla aynı olanlar; elle düzenlenenler hariç. */
    suspend fun folderAlbums(): List<SongRef>

    /** "ogg" yazılmış olanlar "opus" olur. */
    suspend fun markOpus(ids: List<Long>)

    /** Şarkılar kalır, albümleri boşalır. */
    suspend fun dropAlbums(ids: List<Long>)
}

/** Toplu albüm düzenlemesinden önceki hal; geri almak için. */
data class AlbumMark(val id: Long, @ColumnInfo(name = "album_id") val albumId: Long?, @ColumnInfo(name = "artist_id") val artistId: Long?, @ColumnInfo(name = "user_edited") val edited: Boolean)
