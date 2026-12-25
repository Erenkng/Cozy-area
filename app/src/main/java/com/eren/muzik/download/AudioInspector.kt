package com.eren.muzik.download

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File

data class AudioDetails(
    val mimeType: String?,
    val title: String?,
    val artist: String?,
    val durationMs: Long?,
    /** Gömülü kapağın "en x boy" ölçüsü; kapak yoksa null. */
    val cover: String?,
)

/** İnen dosyayı telefonun kendi okuyucusuyla açar: m4a mı, etiketleri ve kapağı var mı? */
object AudioInspector {
    fun inspect(file: File): AudioDetails? = try {
        MediaMetadataRetriever().use { reader ->
            reader.setDataSource(file.path)
            AudioDetails(
                mimeType = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                title = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                durationMs = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                cover = reader.embeddedPicture?.let { bytes ->
                    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
                    "${size.outWidth}x${size.outHeight}"
                },
            )
        }
    } catch (_: RuntimeException) {
        null // Telefon dosyayı açamadı; ölçümde bu alanlar boş kalır.
    }
}
