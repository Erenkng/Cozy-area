package com.eren.muzik.together

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import com.eren.muzik.share.NextSong
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.share.ShareFile
import com.eren.muzik.share.ShareLibrary
import com.eren.muzik.share.ShareChoice
import com.eren.muzik.share.ShareSong
import com.eren.muzik.library.SavedAudio
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.io.InputStream
import kotlin.math.abs

/** Telefondaki dosyalar; çevrimiçi şarkının tamamı önbellekteyse o da dosya gibi gönderilir. */
class PhoneTogetherShelf(private val library: LibraryRepo, private val share: ShareLibrary, private val saved: () -> SavedAudio, /** Şarkının küçük kapağı. */ private val art: (coverKey: String) -> File) : TogetherShelf {
    override suspend fun song(id: Long): Pair<ShareSong, ShareFile?>? {
        val song = library.playable(listOf(id)).firstOrNull() ?: return null
        val described = share.offer(listOf(ShareChoice(song.title, listOf(id)))).first.songs.firstOrNull()
        val file = if (song.online) cached(song) else share.file(id)
        val about = described ?: ShareSong(song.title, song.artist, song.album, song.durationMs, 0, "")
        return about.copy(size = file?.size ?: 0) to file
    }

    private suspend fun cached(song: PlayableSong): ShareFile? {
        val source = saved().open(song.mediaUri) ?: return null
        val size = source.size
        source.close()
        if (size <= 0) return null
        return ShareFile(size, { kotlinx.coroutines.runBlocking { saved().open(song.mediaUri) }?.let(::reading) ?: throw IOException("Önbellekten silinmiş") }, null)
    }

    private fun reading(source: android.media.MediaDataSource) = object : InputStream() {
        private var at = 0L

        override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) == 1) it[0].toInt() and 0xFF else -1 }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = source.readAt(at, buffer, offset, length).also { if (it > 0) at += it }

        override fun close() = source.close()
    }

    override suspend fun free(): Long = share.free()

    override suspend fun brief(ids: List<Long>): Map<Long, NextSong> = withContext(Dispatchers.IO) {
        library.playable(ids).associate { song -> song.id to NextSong(song.title, song.artist, song.durationMs, guest = false, song.coverKey?.takeIf { it.isNotEmpty() }?.let { tiny(art(it)) }) }
    }

    /** Sırada 46 dp görünür; bütün sıra birkaç on kilobayt tutsun. */
    private fun tiny(file: File): ByteArray? {
        val image = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 2 }) ?: return null
        return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray().takeIf { it.size <= NextSong.MOST_ART }
    }

    override suspend fun mine(song: ShareSong): String? {
        if (song.size <= 0 || song.onlineKey != null) return null
        val near = library.songs("").first().filter { !it.online && !it.missing && it.title == song.title && abs(it.durationMs - song.durationMs) < 50 }.map { it.id }
        return library.playable(near).firstOrNull { it.sizeBytes == song.size }?.mediaUri
    }
}
