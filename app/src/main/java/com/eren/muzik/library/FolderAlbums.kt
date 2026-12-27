package com.eren.muzik.library

import com.eren.muzik.core.TextKey

/**
 * Albüm etiketi olmayan dosyada MediaStore albüm yerine klasörün adını verir. Farklı farklı şarkıların atıldığı klasörler
 * böyle, üstelik her sanatçı için ayrı ayrı, "albüm" oluyordu. Tek sanatçının klasörü gerçekten albüm olabilir; ona dokunulmaz.
 */
object FolderAlbums {
    private val GUEST = Regex("\\s*(?:,|;|&|/|\\bfeat\\b|\\bft\\b).*", RegexOption.IGNORE_CASE)

    /** Albümü klasör adından gelmiş olabilecek dosyaların adresleri; kesinleşmesi için dosyanın kendi etiketine bakılır. */
    fun suspects(files: List<AudioFile>): Set<String> {
        val mixed = files.groupBy { it.folder }.filterValues { all ->
            all.asSequence().mapNotNull { it.artist?.replace(GUEST, "")?.let(TextKey::norm)?.ifEmpty { null } }.filter { it != "unknown" }.distinct().take(2).count() > 1
        }.keys
        return files.filter { it.folder in mixed && it.trackNo == null && it.albumArtist.isNullOrBlank() && it.album == it.folder.substringAfterLast('/') }.mapTo(HashSet()) { it.uri }
    }
}
