package com.eren.muzik.player

import android.content.Context
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.library.CoverProvider

/** Sıradaki öğeleri oynatıcının anladığı biçime çevirir. mediaId sıradaki öğenin kimliğidir, şarkının değil. */
class MediaItems(private val library: LibraryRepo, private val context: Context) {
    /** Kütüphaneden silinmiş şarkının öğesi atlanır. */
    suspend fun of(items: List<QueueItem>): List<MediaItem> {
        val songs = library.playable(items.map { it.songId }).associateBy { it.id }
        return items.mapNotNull { item -> songs[item.songId]?.let { of(item, it) } }
    }

    fun of(item: QueueItem, song: PlayableSong): MediaItem {
        val uri = song.mediaUri.toUri()
        return MediaItem.Builder()
            .setMediaId(item.id.toString())
            .setUri(uri)
            // Denetleyiciden servise giderken adres düşer; servis buradan geri koyar.
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(CoverProvider.uri(context, song.coverKey))
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .build(),
            )
            .build()
    }
}
