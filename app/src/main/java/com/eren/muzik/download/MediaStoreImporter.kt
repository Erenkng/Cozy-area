package com.eren.muzik.download

import com.eren.muzik.library.codecOf
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.DownloadJob
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineRow
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.SongDraft
import com.eren.muzik.library.CoverStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.abs

/**
 * İnen sesi `Music/Muzik` altına koyar. Dosya bitene dek `IS_PENDING` ile gizlidir; yarım kalırsa kimse görmez ve
 * silinir. Süre kopyalamadan önce denetlenir.
 */
class MediaStoreImporter(private val context: Context, private val library: LibraryRepo, private val covers: CoverStore) : SongImporter {
    private val resolver: ContentResolver = context.contentResolver

    override suspend fun import(job: DownloadJob, audio: File, info: VideoInfo, cover: File?): Long {
        // Katalogdan geldiyse adı, sanatçısı, albümü ve kapağı zaten temiz; videonunkiler kullanılmaz.
        // Başka kaynaktan inen dosyanın adı ve kapağı da satırdan alınır.
        val known = if (OnlineUri.isCatalog(job.videoId) || audio.nameWithoutExtension == DownloadEngine.OTHER) library.onlineRow(OnlineUri.of(job.videoId)) else null
        if (known != null) return import(job, audio, info.copy(title = known.title, artist = known.artist, album = known.album ?: info.album, durationMs = info.durationMs ?: known.durationMs.takeIf { it > 0 && audio.nameWithoutExtension == DownloadEngine.OTHER }), cover, known)
        return import(job, audio, info, cover, null)
    }

    private suspend fun import(job: DownloadJob, audio: File, info: VideoInfo, cover: File?, known: OnlineRow?): Long {
        val details = withContext(Dispatchers.IO) { AudioInspector.inspect(audio) } ?: throw ImportException(DownloadError.BOZUK)
        val duration = details.durationMs ?: 0
        if (duration <= 0 || info.durationMs != null && abs(duration - info.durationMs) > TOLERANCE_MS) throw ImportException(DownloadError.BOZUK)
        // Yayınlama ile satır arasında kesilmesin.
        return withContext(NonCancellable) {
            val id = withContext(Dispatchers.IO) { publish(audio, info) }
            val songId = library.importDownload(draft(id, info, duration), job.videoId, info.channel)
            val ready = known?.coverKey?.takeIf { it.isNotEmpty() }
            if (ready != null) library.setCovers(listOf(CoverResult(songId, ready, known.coverColor)))
            else withContext(Dispatchers.IO) { cover?.let { read(it) }?.let { covers.makeFrom(it, square = true) } }
                ?.let { library.setCovers(listOf(CoverResult(songId, it.key, it.color))) }
            songId
        }
    }

    /** Başka telefondan gelen dosya. Adı, sanatçısı ve albümü orada düzeltilmiş haliyle; yılı ve sırası dosyanın etiketinden. */
    suspend fun importShared(audio: File, title: String, artist: String?, album: String?, cover: ByteArray?): Long {
        val details = withContext(Dispatchers.IO) { AudioInspector.inspect(audio) }
        val duration = details?.durationMs?.takeIf { it > 0 } ?: throw ImportException(DownloadError.BOZUK)
        val info = VideoInfo(title, null, title, artist, album, null, duration)
        return withContext(NonCancellable) {
            val id = withContext(Dispatchers.IO) { publish(audio, info) }
            val songId = library.importFile(draft(id, info, duration))
            withContext(Dispatchers.IO) { cover?.let { covers.makeFrom(it) } }?.let { library.setCovers(listOf(CoverResult(songId, it.key, it.color))) }
            songId
        }
    }

    private fun publish(audio: File, info: VideoInfo): Long {
        deletePending()
        // Silinebilir önbellekler de boş yer sayılır; gerektiğinde Android onları boşaltır.
        val free = context.getSystemService(StorageManager::class.java).getAllocatableBytes(StorageManager.UUID_DEFAULT)
        if (free < audio.length() + SPARE_BYTES) throw ImportException(DownloadError.YER_YOK)
        val values = ContentValues().apply {
            // Tür verilmez: MediaStore uzantıdan bulur, yanlış tür verilirse ada ikinci bir uzantı ekliyor.
            put(Media.DISPLAY_NAME, "${info.fileName()}.${audio.extension}")
            put(Media.RELATIVE_PATH, FOLDER)
            put(Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: throw ImportException(DownloadError.BILINMEYEN)
        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("Yazılamadı")
            val copied = out.use { target -> audio.inputStream().use { it.copyTo(target) } }
            if (copied != audio.length()) throw IOException("Eksik kopya")
            resolver.update(uri, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null)
            return ContentUris.parseId(uri)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            if (e is CancellationException) throw e
            val full = generateSequence<Throwable>(e) { it.cause }.any { it.message?.contains("ENOSPC") == true }
            throw ImportException(if (full) DownloadError.YER_YOK else DownloadError.BILINMEYEN)
        }
    }

    /** Taramanın göreceği değerlerle; yoksa ilk taramada dosya "değişmiş" sayılırdı. */
    private suspend fun draft(id: Long, info: VideoInfo, durationMs: Long): SongDraft = withContext(Dispatchers.IO) {
        val uri = ContentUris.withAppendedId(Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
        val columns = arrayOf(Media.SIZE, Media.DATE_MODIFIED, Media.MIME_TYPE, Media.BITRATE, Media.DATE_ADDED, Media.RELATIVE_PATH, Media.YEAR, Media.TRACK, Media.DISPLAY_NAME)
        resolver.query(uri, columns, null, null, null).use { row ->
            val found = row != null && row.moveToFirst()
            SongDraft(
                existingId = null,
                title = info.title,
                titleRaw = info.rawTitle,
                artist = info.artist,
                album = info.album,
                albumArtist = null,
                year = info.year ?: if (found) row.getInt(6).takeIf { it > 0 } else null,
                trackNo = if (found) row.getInt(7).takeIf { it > 0 } else null,
                durationMs = durationMs,
                mediaUri = uri.toString(),
                folder = (if (found) row.getString(5) else null)?.trimEnd('/') ?: FOLDER,
                sizeBytes = if (found) row.getLong(0) else 0,
                modifiedAt = if (found) row.getLong(1) * 1000 else 0,
                codec = if (found) codecOf(row.getString(2), row.getString(8).orEmpty()) else null,
                bitrate = if (found) row.getInt(3).takeIf { it > 0 } else null,
                addedAt = if (found) row.getLong(4) * 1000 else System.currentTimeMillis(),
            )
        }
    }

    /** Uygulama kopyalarken öldüyse kalan gizli yarım dosyalar; yalnız kendi klasörümüzde ve kendi yazdıklarımız. */
    private fun deletePending() {
        val query = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${Media.RELATIVE_PATH} = ? AND ${Media.OWNER_PACKAGE_NAME} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("$FOLDER/", context.packageName))
        }
        val collection: Uri = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val ids = resolver.query(collection, arrayOf(Media._ID), query, null)?.use { row -> buildList { while (row.moveToNext()) add(row.getLong(0)) } }
        ids.orEmpty().forEach { resolver.delete(ContentUris.withAppendedId(collection, it), null, null) }
    }

    private fun read(file: File): ByteArray? = try {
        file.readBytes()
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val FOLDER = com.eren.muzik.data.FOLDER
        const val TOLERANCE_MS = 2_000
        const val SPARE_BYTES = 5_000_000L
    }
}
