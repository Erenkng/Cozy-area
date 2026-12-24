package com.eren.muzik.library

import com.eren.muzik.core.TitleRules

/** Dosya etiketlerinden gösterilecek ad, sanatçı ve albüm. */
data class TrackNaming(val title: String, val titleRaw: String, val artist: String?, val album: String?) {
    companion object {
        private const val UNKNOWN = "<unknown>"

        fun of(file: AudioFile): TrackNaming {
            val raw = file.title.known() ?: file.displayName.substringBeforeLast('.')
            val artist = file.artist.known()
            if (artist != null) {
                // Sanatçı etiketi varsa ada karışma: "Gece - Gündüz" şarkının adı olabilir.
                return TrackNaming(TitleRules.clean(raw).ifEmpty { raw }, raw, artist, file.album.known())
            }
            val split = TitleRules.split(raw, channel = "")
            // "01 - Gece Treni" dosya adındaki sıra numarası sanatçı değildir.
            val guessed = split.artist.takeIf { name -> name.any(Char::isLetter) }
            // Etiketsiz dosyada MediaStore albüm yerine klasör adını verir.
            val album = file.album.known()?.takeIf { it != file.folder.substringAfterLast('/') }
            return TrackNaming(split.title.ifEmpty { raw }, raw, guessed, album)
        }

        private fun String?.known() = this?.trim()?.takeIf { it.isNotEmpty() && it != UNKNOWN }
    }
}
