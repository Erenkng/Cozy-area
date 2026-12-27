package com.eren.muzik.library

import android.media.MediaMetadataRetriever
import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

class MediaStoreAudioSource(private val resolver: ContentResolver) : AudioSource {
    private val collection: Uri = Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    override suspend fun files(): List<AudioFile> = withContext(Dispatchers.IO) {
        // null: MediaStore cevap veremedi. Boş liste sanılırsa bütün kütüphane "eksik" görünebilir.
        val cursor = resolver.query(collection, COLUMNS, null, null, null)
            ?: throw IOException("MediaStore cevap vermedi")
        cursor.use { row -> buildList { while (row.moveToNext()) add(row.toAudioFile()) } }
    }

    override suspend fun exists(uri: String): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.openFileDescriptor(uri.toUri(), "r")?.use { true } ?: false
        } catch (_: FileNotFoundException) {
            false
        } catch (_: SecurityException) {
            true
        }
    }

    override suspend fun hasAlbum(uri: String): Boolean = withContext(Dispatchers.IO) {
        try {
            // MediaStore'un dediği değil, dosyanın içindeki.
            resolver.openFileDescriptor(uri.toUri(), "r")?.use { file ->
                MediaMetadataRetriever().use { reader ->
                    reader.setDataSource(file.fileDescriptor)
                    !reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).isNullOrBlank()
                }
            } ?: true
        } catch (_: IOException) {
            true
        } catch (_: RuntimeException) {
            true
        }
    }

    private fun Cursor.toAudioFile() = AudioFile(
        uri = ContentUris.withAppendedId(collection, long(Media._ID)).toString(),
        displayName = text(Media.DISPLAY_NAME).orEmpty(),
        title = text(Media.TITLE),
        artist = text(Media.ARTIST),
        album = text(Media.ALBUM),
        albumArtist = text(Media.ALBUM_ARTIST),
        year = long(Media.YEAR).toInt().takeIf { it > 0 },
        trackNo = long(Media.TRACK).toInt().takeIf { it > 0 },
        durationMs = long(Media.DURATION),
        folder = text(Media.RELATIVE_PATH).orEmpty().trimEnd('/'),
        sizeBytes = long(Media.SIZE),
        modifiedAt = long(Media.DATE_MODIFIED) * 1000,
        addedAt = long(Media.DATE_ADDED) * 1000,
        mimeType = text(Media.MIME_TYPE),
        bitrate = long(Media.BITRATE).toInt().takeIf { it > 0 },
        isSystemSound = SYSTEM_SOUND_FLAGS.any { long(it) != 0L },
    )

    private fun Cursor.text(column: String): String? = getString(getColumnIndexOrThrow(column))

    /** Değer yoksa 0. */
    private fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))

    private companion object {
        val SYSTEM_SOUND_FLAGS = listOf(Media.IS_RECORDING, Media.IS_RINGTONE, Media.IS_NOTIFICATION, Media.IS_ALARM)
        val COLUMNS = arrayOf(
            Media._ID, Media.DISPLAY_NAME, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ARTIST, Media.YEAR,
            Media.TRACK, Media.DURATION, Media.RELATIVE_PATH, Media.SIZE, Media.DATE_MODIFIED, Media.DATE_ADDED,
            Media.MIME_TYPE, Media.BITRATE,
        ) + SYSTEM_SOUND_FLAGS
    }
}
