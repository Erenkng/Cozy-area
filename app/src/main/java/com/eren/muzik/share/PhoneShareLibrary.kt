package com.eren.muzik.share

import android.os.storage.StorageManager
import android.content.Context
import android.provider.MediaStore
import androidx.core.net.toUri
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.ImportException
import com.eren.muzik.download.MediaStoreImporter
import com.eren.muzik.library.CoverStore
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** Paylaşmanın kitaplığa dokunan yanı. */
class PhoneShareLibrary(
    private val context: Context,
    private val library: LibraryRepo,
    private val collections: CollectionRepo,
    private val covers: CoverStore,
    private val importer: MediaStoreImporter,
    private val online: OnlineSongs,
) : ShareLibrary {
    override suspend fun free(): Long = withContext(Dispatchers.IO) { context.getSystemService(StorageManager::class.java).getAllocatableBytes(StorageManager.UUID_DEFAULT) }

    override suspend fun offer(choices: List<ShareChoice>): Pair<ShareOffer, List<Long>> {
        val found = library.playable(choices.flatMap { it.songIds }).filter { !it.missing }.mapNotNull { song -> describe(song)?.let { song.id to it } }
        val places = found.withIndex().associate { (at, song) -> song.first to at }
        val lists = choices.map { choice -> ShareList(choice.name, choice.songIds.mapNotNull(places::get)) }.filter { it.songs.isNotEmpty() }
        return ShareOffer(lists, found.map { it.second }) to found.map { it.first }
    }

    private suspend fun describe(song: PlayableSong): ShareSong? {
        OnlineUri.key(song.mediaUri)?.let { return ShareSong(song.title, song.artist, song.album, song.durationMs, 0, "", it) }
        val (name, size) = withContext(Dispatchers.IO) {
            context.contentResolver.query(song.mediaUri.toUri(), arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0).orEmpty() to it.getLong(1) else null
            }
        } ?: return null
        val extension = name.substringAfterLast('.', "").lowercase()
        return if (extension in EXTENSIONS && size > 0) ShareSong(song.title, song.artist, song.album, song.durationMs, size, extension) else null
    }

    override suspend fun file(songId: Long): ShareFile? = withContext(Dispatchers.IO) {
        val song = library.playable(listOf(songId)).firstOrNull() ?: return@withContext null
        val uri = song.mediaUri.toUri()
        val size = try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        } catch (_: IOException) {
            null
        }
        if (size == null || size <= 0) return@withContext null
        val cover = song.coverKey?.takeIf { it.isNotEmpty() }?.let(covers::large)?.takeIf { it.length() in 1..ShareTalk.MOST_COVER }?.readBytes()
        ShareFile(size, { context.contentResolver.openInputStream(uri) ?: throw IOException("Açılamadı") }, cover)
    }

    override suspend fun owned(offer: ShareOffer): List<Long?> {
        val mine = library.songs("").first().filter { !it.online && !it.missing }.groupBy { key(it.title, it.artist) }
        val here = offer.songs.map { song -> mine[key(song.title, song.artist)]?.find { abs(it.durationMs - song.durationMs) < SAME_MS }?.id }
        // Çevrimiçi olanların dosyası yok; karşıda da internetten çalınacak satır açılır.
        val streamed = offer.songs.indices.filter { here[it] == null && offer.songs[it].onlineKey != null }
        val saved = online.save(streamed.map { at -> offer.songs[at].let { YouTubeVideo(it.onlineKey!!, it.title, it.artist, null, it.durationMs, album = it.album) } })
        return here.mapIndexed { at, id -> id ?: streamed.indexOf(at).takeIf { it >= 0 }?.let(saved::getOrNull) }
    }

    override suspend fun save(song: ShareSong, audio: File, cover: ByteArray?): Long? = try {
        if (song.extension in EXTENSIONS) importer.importShared(audio, song.title, song.artist, song.album, cover) else null
    } catch (e: ImportException) {
        if (e.error == DownloadError.YER_YOK) throw ShareException(ShareProblem.NO_SPACE)
        null
    }

    override suspend fun finish(offer: ShareOffer, ids: List<Long?>, peer: Peer) {
        val names = collections.playlists.first().map { it.name }.toMutableSet()
        offer.lists.forEach { list ->
            val songs = list.songs.mapNotNull(ids::get).distinct()
            if (songs.isEmpty()) return@forEach
            val name = if (list.name in names) "${list.name} (${peer.name})" else list.name
            names += name
            collections.add(collections.create(name), songs)
        }
    }

    private fun key(title: String, artist: String?) = TextKey.norm(title) + "|" + TextKey.norm(artist.orEmpty())

    private companion object {
        val EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "oga", "wav", "mka", "webm", "mp4")
        const val SAME_MS = 3_000
    }
}
