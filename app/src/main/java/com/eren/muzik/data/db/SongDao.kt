package com.eren.muzik.data.db

import com.eren.muzik.data.SongRef
import com.eren.muzik.data.AlbumMark
import com.eren.muzik.data.SongMood
import androidx.room.Upsert
import com.eren.muzik.mix.SongShape
import com.eren.muzik.player.Loudness
import com.eren.muzik.data.RecentAlbum
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CoverCandidate
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.KnownSong
import com.eren.muzik.data.OnlineRow
import com.eren.muzik.data.OnlineSong
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.SongDraft
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.TagTarget
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

data class SongYear(val id: Long, val year: Int)

data class SongSounds(val songId: Long, val sound: String)

@Dao
abstract class SongDao {
    // cover_key '' : kapak arandı, yok.
    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL ORDER BY s.search_text, s.id")
    abstract fun observeAll(): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE s.media_uri LIKE 'youtube:%' ORDER BY s.last_played_at DESC, s.id DESC LIMIT :most")
    abstract suspend fun onlineSongs(most: Int): List<SongListItem>

    @Query("SELECT EXISTS(SELECT 1 FROM songs WHERE media_uri LIKE 'youtube:%' AND last_played_at > :since)")
    abstract fun playsOnline(since: Long): Flow<Boolean>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.id IN (SELECT docid FROM songs_fts WHERE songs_fts MATCH :fts) ORDER BY s.search_text, s.id")
    abstract fun observeMatches(fts: String): Flow<List<SongListItem>>

    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.id IN (SELECT docid FROM songs_fts WHERE songs_fts MATCH :fts) ORDER BY s.search_text, s.id")
    abstract suspend fun matches(fts: String): List<SongListItem>

    @Query(
        """SELECT al.id, al.name AS title, ar.name AS artist, COUNT(*) AS count, MAX(NULLIF(s.cover_key, '')) AS cover_key, s.cover_color,
        (SELECT MAX(x.added_at) FROM songs x WHERE x.album_id = al.id AND x.missing = 0) AS added_at
        FROM songs s JOIN albums al ON al.id = s.album_id LEFT JOIN artists ar ON ar.id = al.artist_id
        WHERE $LOCAL AND s.missing = 0 GROUP BY al.id HAVING COUNT(*) >= 2 ORDER BY added_at DESC LIMIT :limit""",
    )
    abstract fun observeRecentAlbums(limit: Int): Flow<List<RecentAlbum>>

    /** "Son eklenenler"in tek duran şarkıları: albümünden telefonda başka şarkı olmayanlar. */
    @Query("$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND (s.album_id IS NULL OR (SELECT COUNT(*) FROM songs x WHERE x.album_id = s.album_id AND x.missing = 0 AND x.media_uri NOT LIKE 'youtube:%') < 2) ORDER BY s.added_at DESC, s.id DESC LIMIT :limit")
    abstract fun observeRecentlyAdded(limit: Int): Flow<List<SongListItem>>

    /** "Son döndürdüklerin" */
    @Query("$SONG_LIST_COLUMNS WHERE s.missing = 0 AND s.last_played_at IS NOT NULL ORDER BY s.last_played_at DESC LIMIT :limit")
    abstract fun observeRecentlyPlayed(limit: Int): Flow<List<SongListItem>>

    /** "Bir süredir çalmadın": eskiden çok çalınan, [before]'dan beri çalınmayan. */
    @Query(
        """$SONG_LIST_COLUMNS WHERE $LOCAL AND s.missing = 0 AND s.never_play = 0 AND s.last_played_at < :before
        ORDER BY s.play_count DESC, s.last_played_at LIMIT :limit""",
    )
    abstract fun observeForgotten(before: Long, limit: Int): Flow<List<SongListItem>>

    @Query("$PLAYABLE_COLUMNS WHERE s.id IN (:ids)")
    abstract suspend fun playable(ids: List<Long>): List<PlayableSong>

    @Query("$PLAYABLE_COLUMNS WHERE s.id = :id")
    abstract fun observePlayable(id: Long): Flow<PlayableSong?>

    @Query("UPDATE songs SET liked = NOT liked WHERE id = :id")
    abstract suspend fun toggleLiked(id: Long)

    @Query("UPDATE songs SET liked = :liked WHERE id = :id")
    abstract suspend fun setLiked(id: Long, liked: Boolean)

    @Query("UPDATE songs SET never_play = NOT never_play WHERE id = :id")
    abstract suspend fun toggleNeverPlay(id: Long)

    @Query("SELECT id, media_uri, size_bytes, modified_at, duration_ms, missing FROM songs s WHERE $LOCAL")
    abstract suspend fun known(): List<KnownSong>

    @Query("UPDATE songs SET missing = :missing WHERE id IN (:ids)")
    abstract suspend fun setMissing(ids: List<Long>, missing: Boolean)

    @Query("SELECT id, media_uri FROM songs s WHERE $UNMEASURED AND missing = 0 AND id IN (:ids)")
    abstract suspend fun unmeasured(ids: List<Long>): List<CoverTarget>

    /** Çok dinlenenler önce ölçülür. */
    @Query("SELECT id, media_uri FROM songs s WHERE $LOCAL AND $UNMEASURED AND missing = 0 ORDER BY play_count DESC, id LIMIT :most")
    abstract suspend fun unmeasured(most: Int): List<CoverTarget>

    @Query("UPDATE songs SET lufs = :lufs, peak_db = :peakDb WHERE id = :id")
    abstract suspend fun setLoudness(id: Long, lufs: Double, peakDb: Double)

    @Query("SELECT id, media_uri FROM songs s WHERE missing = 0 AND id IN (:ids)")
    abstract suspend fun files(ids: List<Long>): List<CoverTarget>

    @Upsert
    abstract suspend fun saveShape(shape: SongShapeEntity)

    @Transaction
    open suspend fun setMeasure(id: Long, loudness: Loudness, shape: SongShape?) {
        setLoudness(id, loudness.lufs, loudness.peakDb)
        saveShape(SongShapeEntity.of(id, shape))
    }

    /** Tınısı ölçülmemiş ama başka her şeyi ölçülmüş şarkılar; çok dinlenenler önce. */
    @Query("SELECT s.id, s.media_uri FROM songs s JOIN song_shapes sh ON sh.song_id = s.id WHERE $LOCAL AND s.missing = 0 AND sh.sound IS NULL ORDER BY s.play_count DESC, s.id LIMIT :most")
    abstract suspend fun withoutSound(most: Int): List<CoverTarget>

    /** Bunlardan nakaratı daha aranmamış ya da son nakaratı bilinmeyen (0.58.1 ve öncesi) olanlar. */
    @Query("SELECT s.id, s.media_uri FROM songs s LEFT JOIN song_shapes sh ON sh.song_id = s.id WHERE s.id IN (:ids) AND s.missing = 0 AND (sh.hook IS NULL OR (sh.hook != '' AND sh.hook NOT LIKE '%;%;%;%;%;%'))")
    abstract suspend fun withoutHook(ids: List<Long>): List<CoverTarget>

    /** Nakaratı bilinen şarkılar; DJ şarkının ne kadarını çalacağını bununla kestirir. */
    @Query("SELECT * FROM song_shapes WHERE hook LIKE '%;%;%;%;%;_%'")
    abstract suspend fun hooked(): List<SongShapeEntity>

    @Query("SELECT song_id AS songId, sound FROM song_shapes WHERE sound IS NOT NULL AND sound != ''")
    abstract suspend fun sounds(): List<SongSounds>

    @Query("SELECT * FROM song_shapes WHERE song_id IN (:ids)")
    abstract fun shapes(ids: List<Long>): Flow<List<SongShapeEntity>>

    @Query("DELETE FROM song_shapes WHERE song_id = :id")
    protected abstract suspend fun dropShape(id: Long)

    @Query("SELECT COALESCE(SUM(NOT $UNMEASURED), 0) AS done, COUNT(*) AS total FROM songs s WHERE $LOCAL AND missing = 0")
    abstract fun measuredCount(): Flow<MeasuredCount>

    @Query("SELECT id, lufs, peak_db, duration_ms FROM songs WHERE id IN (:ids)")
    abstract fun loudness(ids: List<Long>): Flow<List<SongLoudness>>

    @Query("SELECT lufs FROM songs WHERE lufs IS NOT NULL")
    abstract suspend fun allLoudness(): List<Double>

    @Query("SELECT id, media_uri FROM songs s WHERE $LOCAL AND cover_key IS NULL AND missing = 0 ORDER BY id")
    abstract suspend fun withoutCover(): List<CoverTarget>

    @Query("UPDATE songs SET cover_key = :key, cover_color = :color WHERE id = :id")
    protected abstract suspend fun setCover(id: Long, key: String, color: Int?)

    @Transaction
    open suspend fun setCovers(covers: List<CoverResult>) =
        covers.forEach { setCover(it.songId, it.key.orEmpty(), it.color) }

    @Query("SELECT s.id, al.year FROM songs s JOIN albums al ON al.id = s.album_id WHERE al.year BETWEEN 1900 AND 2100")
    abstract suspend fun years(): List<SongYear>

    @Query(
        """SELECT s.id, s.lufs, CASE WHEN sh.method >= ${SongShapeEntity.METHOD} AND sh.tail_trust >= 0.75 THEN 60.0 / sh.tail_period_s END AS bpm, sh.music_key AS musicKey
        FROM songs s LEFT JOIN song_shapes sh ON sh.song_id = s.id WHERE s.lufs IS NOT NULL AND $LOCAL AND s.missing = 0""",
    )
    abstract suspend fun moods(): List<SongMood>

    /**
     * Aynı video ya da katalog şarkısı varsa onun kimliği verilir, satır bozulmaz. Katalog şarkısı telefonda dosya
     * olarak duruyorsa o çalınır.
     */
    @Transaction
    open suspend fun saveOnline(songs: List<OnlineSong>, now: Long): List<Long> = songs.map { song ->
        val catalog = OnlineUri.isCatalog(song.key)
        val existing = (if (catalog) sameLocal(song) else findVideo(song.key)) ?: findUri(OnlineUri.of(song.key))
        if (existing != null) {
            touchOnline(existing, now)
            return@map existing
        }
        val artistId = song.artist?.let { artistId(it) }
        insertSong(
            SongEntity(
                title = song.title,
                titleRaw = song.titleRaw,
                artistId = artistId,
                albumId = song.album?.let { albumId(it, artistId, null) },
                trackNo = null,
                durationMs = song.durationMs,
                mediaUri = OnlineUri.of(song.key),
                folder = "",
                sizeBytes = 0,
                modifiedAt = 0,
                codec = null,
                bitrate = null,
                searchText = TextKey.norm(listOfNotNull(song.title, song.artist).joinToString(" ")),
                videoId = song.key.takeIf { !catalog },
                channelTitle = song.channel,
                addedAt = now,
            ),
        )
    }

    private suspend fun sameLocal(song: OnlineSong): Long? {
        val artist = song.artist ?: return null
        val title = TextKey.norm(song.title)
        return localBy(TextKey.norm(artist)).firstOrNull { it.name == title && (song.durationMs == 0L || abs(it.durationMs - song.durationMs) < 5_000) }?.id
    }

    private suspend fun localBy(artistKey: String) = localOf(artistKey).map { it.copy(name = TextKey.norm(it.name)) }

    @Query("SELECT s.id, s.title AS name, s.duration_ms FROM songs s JOIN artists ar ON ar.id = s.artist_id WHERE $LOCAL AND s.missing = 0 AND ar.name_key = :artistKey")
    protected abstract suspend fun localOf(artistKey: String): List<LocalSong>

    @Query(
        """SELECT s.id, s.title, ar.name AS artist, al.name AS album, s.duration_ms, s.video_id, s.cover_key, s.cover_color FROM songs s
        LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id WHERE s.media_uri = :uri""",
    )
    abstract suspend fun onlineRow(uri: String): OnlineRow?

    /** Video başka satırdaysa dokunmaz. */
    @Query("UPDATE OR IGNORE songs SET video_id = :videoId WHERE id = :id")
    abstract suspend fun setVideo(id: Long, videoId: String)

    @Query("SELECT id FROM songs WHERE video_id = :videoId")
    protected abstract suspend fun findVideo(videoId: String): Long?

    @Query("UPDATE songs SET added_at = :now WHERE id = :id AND media_uri LIKE 'youtube:%'")
    protected abstract suspend fun touchOnline(id: Long, now: Long)

    @Query("UPDATE songs SET duration_ms = :durationMs WHERE id = :id AND duration_ms = 0")
    abstract suspend fun fillDuration(id: Long, durationMs: Long)

    /** Beğenilmemiş, listede ve sırada olmayan eski çevrimiçi satırlar. Dosyası olan şarkıya dokunmaz. */
    @Query(
        """DELETE FROM songs WHERE media_uri LIKE 'youtube:%' AND liked = 0 AND never_play = 0 AND added_at < :before
        AND id NOT IN (SELECT song_id FROM playlist_songs) AND id NOT IN (SELECT song_id FROM queue_items)""",
    )
    abstract suspend fun deleteOldOnline(before: Long)

    /** Kullanıcının elle düzenlediği şarkıya dokunulmaz. */
    @Query("$TAG_COLUMNS WHERE $LOCAL AND s.user_edited = 0")
    abstract suspend fun tagTargets(): List<TagTarget>

    /** Kimlik bulucu yenilenince herkes bir kez daha sorulur; elle düzenlenene dokunulmaz. */
    @Query("UPDATE songs SET tagged_at = NULL WHERE user_edited = 0 AND media_uri NOT LIKE 'youtube:%'")
    abstract suspend fun forgetTagged()

    /** Sanatçısı, albümü ya da kapağı eksik ya da şüpheli olup [before]'dan beri aranmamışlar; çok dinlenen önce. */
    @Query(
        """$TAG_COLUMNS WHERE $LOCAL AND s.user_edited = 0 AND s.missing = 0 AND s.duration_ms BETWEEN 40000 AND 900000
        AND (s.artist_id IS NULL OR s.album_id IS NULL OR s.cover_key = '' OR $SUSPECT) AND (s.tagged_at IS NULL OR s.tagged_at < :before)
        ORDER BY s.artist_id IS NOT NULL, s.play_count DESC, s.id DESC LIMIT :limit""",
    )
    abstract suspend fun untagged(before: Long, limit: Int): List<TagTarget>

    @Query(
        """SELECT COUNT(*) FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id WHERE $LOCAL AND s.user_edited = 0 AND s.missing = 0 AND s.duration_ms BETWEEN 40000 AND 900000
        AND (s.artist_id IS NULL OR s.album_id IS NULL OR s.cover_key = '' OR $SUSPECT) AND s.tagged_at IS NULL""",
    )
    abstract fun untaggedCount(): Flow<Int>

    @Query(
        """SELECT s.id, s.title, s.title_raw, ar.name AS artist, s.duration_ms, s.cover_key, s.video_id IS NOT NULL AS from_video
        FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id
        WHERE $LOCAL AND s.user_edited = 0 AND s.missing = 0 AND s.duration_ms BETWEEN 40000 AND 900000 AND (:all OR s.tagged_at IS NULL)
        ORDER BY s.play_count DESC, s.id DESC""",
    )
    abstract suspend fun coverTargets(all: Boolean): List<CoverCandidate>

    @Query("UPDATE songs SET tagged_at = :at WHERE id = :id")
    abstract suspend fun markTagged(id: Long, at: Long)

    /** [album] null ise eskisi kalır. Adı değişen şarkının bulunamamış sözü yeniden aranır. */
    @Transaction
    open suspend fun retag(id: Long, title: String, artist: String?, album: String?) {
        val old = tagTarget(id) ?: return
        val artistId = artist?.let { artistId(it) }
        val shownAlbum = old.album ?: album
        val albumId = if (shownAlbum == null) null else albumOf(id) ?: albumId(shownAlbum, artistId, null)
        updateNames(id, title, old.titleRaw, artistId, albumId, trackOf(id), TextKey.norm(listOfNotNull(title, artist, shownAlbum).joinToString(" ")))
        forgetMissingLyrics(id)
    }

    /** Kullanıcının yazdığı ad; bundan sonra tarama ve etiket tamamlama bu şarkıya dokunmaz. */
    @Transaction
    open suspend fun edit(id: Long, title: String, artist: String?, album: String?) {
        val artistId = artist?.let { artistId(it) }
        val same = album != null && tagTarget(id)?.album?.let(TextKey::norm) == TextKey.norm(album)
        val albumId = if (album == null) null else if (same) albumOf(id) else albumId(album, artistId, null)
        writeEdit(id, title, artistId, albumId, TextKey.norm(listOfNotNull(title, artist, album).joinToString(" ")))
        forgetMissingLyrics(id)
    }

    @Query("UPDATE songs SET title = :title, artist_id = :artistId, album_id = :albumId, search_text = :searchText, user_edited = 1 WHERE id = :id")
    protected abstract suspend fun writeEdit(id: Long, title: String, artistId: Long?, albumId: Long?, searchText: String)

    @Query("$TAG_COLUMNS WHERE s.id = :id")
    protected abstract suspend fun tagTarget(id: Long): TagTarget?

    @Query("SELECT album_id FROM songs WHERE id = :id")
    protected abstract suspend fun albumOf(id: Long): Long?

    @Query("SELECT track_no FROM songs WHERE id = :id")
    protected abstract suspend fun trackOf(id: Long): Int?

    @Query("DELETE FROM lyrics WHERE song_id = :id AND state = 'none'")
    protected abstract suspend fun forgetMissingLyrics(id: Long)

    @Transaction
    open suspend fun save(drafts: List<SongDraft>) = drafts.forEach { saveOne(it) }

    /**
     * İndirilen şarkı. Aynı video çevrimiçi çalınmışsa onun satırı dosyaya döner; beğeni, listeler ve söz kalır.
     * Tarama dosyayı önce gördüyse iki satır birleşir.
     */
    @Transaction
    open suspend fun importDownload(draft: SongDraft, key: String, channel: String?): Long {
        val catalog = OnlineUri.isCatalog(key)
        val known = if (catalog) findUri(OnlineUri.of(key)) else findVideo(key)
        val scanned = findUri(draft.mediaUri)
        if (known != null && scanned != null && known != scanned) deleteSong(scanned)
        val id = saveOne(draft.copy(existingId = known ?: scanned))
        if (!catalog) setVideo(id, key)
        setSource(id, channel, draft.addedAt)
        return id
    }

    @Transaction
    open suspend fun importFile(draft: SongDraft): Long = saveOne(draft)

    @Query("SELECT id FROM songs WHERE media_uri = :uri")
    protected abstract suspend fun findUri(uri: String): Long?

    /** Yalnız satır; dosyaya dokunmaz. */
    @Query("DELETE FROM songs WHERE id = :id")
    protected abstract suspend fun deleteSong(id: Long)

    @Query("UPDATE songs SET channel_title = :channel, added_at = :addedAt WHERE id = :id")
    protected abstract suspend fun setSource(id: Long, channel: String?, addedAt: Long)

    private suspend fun saveOne(draft: SongDraft): Long {
        val artistId = draft.artist?.let { artistId(it) }
        val albumArtistId = (draft.albumArtist ?: draft.artist)?.let { artistId(it) }
        val albumId = draft.album?.let { albumId(it, albumArtistId, draft.year) }
        val searchText = TextKey.norm(listOfNotNull(draft.title, draft.artist, draft.album).joinToString(" "))
        // Tarama sürerken indirme aynı dosyayı eklemiş olabilir.
        val existing = draft.existingId ?: findUri(draft.mediaUri)
        if (existing == null) {
            return insertSong(
                SongEntity(
                    title = draft.title,
                    titleRaw = draft.titleRaw,
                    artistId = artistId,
                    albumId = albumId,
                    trackNo = draft.trackNo,
                    durationMs = draft.durationMs,
                    mediaUri = draft.mediaUri,
                    folder = draft.folder,
                    sizeBytes = draft.sizeBytes,
                    modifiedAt = draft.modifiedAt,
                    codec = draft.codec,
                    bitrate = draft.bitrate,
                    searchText = searchText,
                    addedAt = draft.addedAt,
                ),
            )
        } else {
            dropShape(existing)
            updateFile(
                existing, draft.durationMs, draft.mediaUri, draft.folder, draft.sizeBytes, draft.modifiedAt,
                draft.codec, draft.bitrate,
            )
            updateNames(existing, draft.title, draft.titleRaw, artistId, albumId, draft.trackNo, searchText)
            return existing
        }
    }

    @Query("UPDATE songs SET codec = 'opus' WHERE codec = 'ogg' AND id IN (:ids)")
    abstract suspend fun markOpus(ids: List<Long>)

    /** Albüm adı klasör adıyla aynı; LIKE yerine substr, adında % ya da _ olabilir. */
    @Query(
        """SELECT s.id, s.media_uri AS mediaUri FROM songs s JOIN albums al ON al.id = s.album_id WHERE $LOCAL AND s.user_edited = 0 AND s.missing = 0
        AND (s.folder = al.name OR substr(s.folder, -length(al.name) - 1) = '/' || al.name)""",
    )
    abstract suspend fun folderAlbums(): List<SongRef>

    @Query("SELECT id, album_id, artist_id, user_edited FROM songs WHERE album_id IN (:albums) ORDER BY album_id, track_no IS NULL, track_no, id")
    abstract suspend fun albumSongs(albums: List<Long>): List<AlbumMark>

    /** [name] null ise albümsüz kalırlar ve doğru albümleri yeniden aranabilir; doluysa kullanıcının seçimidir, korunur. */
    @Transaction
    open suspend fun setAlbum(ids: List<Long>, name: String?, artistId: Long?) {
        val album = name?.let { albumId(it, artistId, null) }
        ids.forEach { id -> tagTarget(id)?.let { song -> writeAlbum(id, album, name != null, TextKey.norm(listOfNotNull(song.title, song.artist, name).joinToString(" "))) } }
    }

    @Transaction
    open suspend fun restoreAlbums(songs: List<AlbumMark>) = songs.forEach { old ->
        writeAlbum(old.id, old.albumId, false, "")
        tagTarget(old.id)?.let { song -> restoreAlbum(old.id, old.edited, TextKey.norm(listOfNotNull(song.title, song.artist, song.album).joinToString(" "))) }
    }

    @Query("UPDATE songs SET album_id = :albumId, user_edited = MAX(user_edited, :edited), search_text = :searchText WHERE id = :id")
    protected abstract suspend fun writeAlbum(id: Long, albumId: Long?, edited: Boolean, searchText: String)

    @Query("UPDATE songs SET user_edited = :edited, search_text = :searchText WHERE id = :id")
    protected abstract suspend fun restoreAlbum(id: Long, edited: Boolean, searchText: String)

    private suspend fun artistId(name: String): Long {
        val key = TextKey.norm(name).ifEmpty { name }
        return findArtist(key) ?: insertArtist(ArtistEntity(name = name, nameKey = key))
    }

    private suspend fun albumId(name: String, artistId: Long?, year: Int?): Long {
        val key = TextKey.norm(name).ifEmpty { name }
        return findAlbum(key, artistId)
            ?: insertAlbum(AlbumEntity(name = name, nameKey = key, artistId = artistId, year = year))
    }

    @Insert
    protected abstract suspend fun insertSong(song: SongEntity): Long

    @Insert
    protected abstract suspend fun insertArtist(artist: ArtistEntity): Long

    @Insert
    protected abstract suspend fun insertAlbum(album: AlbumEntity): Long

    @Query("SELECT id FROM artists WHERE name_key = :key")
    protected abstract suspend fun findArtist(key: String): Long?

    /** Sanatçısı bilinmeyen albümde artist_id NULL'dır; UNIQUE bunu yakalamaz, IS yakalar. */
    @Query("SELECT id FROM albums WHERE name_key = :key AND artist_id IS :artistId")
    protected abstract suspend fun findAlbum(key: String, artistId: Long?): Long?

    /** Dosya değişti: kapak yeniden aranır, beğeni ve sayaçlar kalır. */
    @Query(
        """UPDATE songs SET duration_ms = :durationMs, media_uri = :mediaUri, folder = :folder,
        size_bytes = :sizeBytes, modified_at = :modifiedAt, codec = :codec, bitrate = :bitrate,
        cover_key = NULL, cover_color = NULL, missing = 0, tagged_at = NULL, lufs = NULL, peak_db = NULL WHERE id = :id""",
    )
    protected abstract suspend fun updateFile(
        id: Long,
        durationMs: Long,
        mediaUri: String,
        folder: String,
        sizeBytes: Long,
        modifiedAt: Long,
        codec: String?,
        bitrate: Int?,
    )

    /** Kullanıcının düzenlediği ad ezilmez. */
    @Query(
        """UPDATE songs SET title = :title, title_raw = :titleRaw, artist_id = :artistId, album_id = :albumId,
        track_no = :trackNo, search_text = :searchText WHERE id = :id AND user_edited = 0""",
    )
    protected abstract suspend fun updateNames(
        id: Long,
        title: String,
        titleRaw: String,
        artistId: Long?,
        albumId: Long?,
        trackNo: Int?,
        searchText: String,
    )

    private companion object {
        /** Adın içinde sanatçı kalmış ya da sanatçı yerine kanal yazılmış olabilir. */
        const val SUSPECT = """(s.title LIKE '% - %' OR s.title LIKE '% – %' OR s.title LIKE '% — %' OR s.title LIKE '%|%' OR s.title LIKE '%: %' OR s.title LIKE '%"%"%'
            OR s.title LIKE '% by %' OR s.title LIKE '%\_%\_%' ESCAPE '\' OR ar.name LIKE '%VEVO' OR ar.name LIKE '% - Topic')"""
        const val TAG_COLUMNS = """SELECT s.id, s.title, s.title_raw, ar.name AS artist, al.name AS album, s.duration_ms,
            COALESCE(s.cover_key, '') <> '' AS has_cover, s.cover_key
            FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id"""
        const val PLAYABLE_COLUMNS = """SELECT s.id, s.title, ar.name AS artist, al.name AS album, s.artist_id,
            s.duration_ms, s.media_uri, NULLIF(s.cover_key, '') AS cover_key, s.cover_color, s.missing, s.liked,
            s.never_play, s.codec, s.bitrate, s.folder, s.size_bytes, s.play_count, s.last_played_at, s.added_at, s.album_id
            FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id"""
    }
}

data class LocalSong(val id: Long, val name: String, @ColumnInfo(name = "duration_ms") val durationMs: Long)

data class CoverTarget(val id: Long, @ColumnInfo(name = "media_uri") val mediaUri: String)

/** Şarkı satırı için sütunlar; ardından WHERE ya da ORDER BY gelir. */
internal const val SONG_LIST_COLUMNS = """SELECT s.id, s.title, ar.name AS artist, al.name AS album, s.duration_ms,
    NULLIF(s.cover_key, '') AS cover_key, s.cover_color, s.missing, s.added_at, s.play_count,
    s.media_uri LIKE 'youtube:%' AS online, s.liked,
    CASE WHEN s.media_uri LIKE 'youtube:%' THEN substr(s.media_uri, 9) END AS online_key
    FROM songs s LEFT JOIN artists ar ON ar.id = s.artist_id LEFT JOIN albums al ON al.id = s.album_id"""

/** Telefonda dosyası olan şarkılar; çevrimiçi çalınanlar kütüphanede görünmez. */
/** Sesi ya da vuruşları daha ölçülmemiş. */
internal const val UNMEASURED = "(lufs IS NULL OR NOT EXISTS (SELECT 1 FROM song_shapes WHERE song_id = s.id AND method >= ${SongShapeEntity.METHOD}))"

internal const val LOCAL = "s.media_uri NOT LIKE 'youtube:%'"

data class MeasuredCount(val done: Int, val total: Int)

data class SongLoudness(val id: Long, val lufs: Double?, @ColumnInfo(name = "peak_db") val peakDb: Double?, @ColumnInfo(name = "duration_ms") val durationMs: Long)
