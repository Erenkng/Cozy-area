package com.eren.muzik.library

import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.KnownSong
import com.eren.muzik.data.LibraryStore
import com.eren.muzik.data.SongDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface ScanProgress {
    data object Listing : ScanProgress
    data class Songs(val done: Int, val total: Int) : ScanProgress
    data class Covers(val done: Int, val total: Int) : ScanProgress
    data class Done(val added: Int, val updated: Int, val missing: Int) : ScanProgress
}

data class Cover(val key: String, val color: Int?)

interface CoverMaker {
    /** Kapağı çıkarıp küçültür. Dosyada kapak yoksa null; geçici hata istisna atar. */
    suspend fun make(uri: String): Cover?
}

/** MediaStore ile veritabanını eşitler (mimari bölüm 4). Hiçbir dosyayı ve satırı silmez. */
class LibraryScanner(
    private val source: AudioSource,
    private val store: LibraryStore,
    private val covers: CoverMaker,
    /** Kapak çözmek ağır; oynatma ve arayüz için çekirdek boş kalsın. */
    private val coverDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2),
) {
    fun scan(): Flow<ScanProgress> = flow {
        emit(ScanProgress.Listing)
        val files = source.files().filter(AudioFilter::accepts)
        val known = store.known().associateBy { it.mediaUri }
        val changed = files.filter { file -> known[file.uri]?.sameContentAs(file) != true }

        val seen = files.mapTo(HashSet()) { it.uri }
        val gone = known.values.filter { it.mediaUri !in seen && !source.exists(it.mediaUri) }
        // Taşınan dosya MediaStore'dan yeni adresle gelir; eski satıra bağlanır ki beğeni ve listeler kalsın.
        val orphans = gone.groupByTo(HashMap()) { it.sizeBytes to it.durationMs }

        val suspects = FolderAlbums.suspects(files)
        val changedUris = changed.mapTo(HashSet()) { it.uri }
        val wrong = changed.filter { it.uri in suspects && !source.hasAlbum(it.uri) }.mapTo(HashSet()) { it.uri }

        val drafts = changed.map { file ->
            val existing = known[file.uri]?.id ?: orphans[file.sizeBytes to file.durationMs]?.removeFirstOrNull()?.id
            file.toDraft(existing).let { if (file.uri in wrong) it.copy(album = null) else it }
        }
        // İlk parça küçük: liste hemen dolmaya başlasın.
        var done = 0
        for (part in listOf(drafts.take(FIRST_BATCH)) + drafts.drop(FIRST_BATCH).chunked(BATCH)) {
            store.save(part)
            done += part.size
            emit(ScanProgress.Songs(done, drafts.size))
        }

        // Eskiden klasör adıyla girmiş olanlar da toplanır.
        val old = store.folderAlbums().filter { it.mediaUri in suspects && it.mediaUri !in changedUris && !source.hasAlbum(it.mediaUri) }
        if (old.isNotEmpty()) store.dropAlbums(old.map { it.id })

        // Eskiden kabının adıyla ("ogg") yazılmışlar.
        val opus = files.filter { codecOf(it.mimeType, it.displayName) == "opus" }.mapTo(HashSet()) { it.uri }
        store.markOpus(known.values.filter { it.mediaUri in opus }.map { it.id })

        val reused = drafts.mapNotNullTo(HashSet()) { it.existingId }
        val nowMissing = gone.filter { !it.missing && it.id !in reused }
        store.setMissing(nowMissing.map { it.id }, true)
        val back = known.values.filter { it.missing && it.mediaUri in seen && it.id !in reused }
        store.setMissing(back.map { it.id }, false)

        val targets = store.withoutCover()
        done = 0
        for (part in targets.chunked(COVER_BATCH)) {
            store.setCovers(makeCovers(part.map { it.id to it.mediaUri }))
            done += part.size
            emit(ScanProgress.Covers(done, targets.size))
        }
        emit(
            ScanProgress.Done(
                added = drafts.count { it.existingId == null },
                updated = reused.size,
                missing = nowMissing.size,
            ),
        )
    }

    private suspend fun makeCovers(songs: List<Pair<Long, String>>): List<CoverResult> = coroutineScope {
        songs.map { (id, uri) ->
            async(coverDispatcher) {
                try {
                    val cover = covers.make(uri)
                    CoverResult(id, cover?.key, cover?.color)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null // Satıra dokunma; sonraki taramada yeniden denenir.
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun KnownSong.sameContentAs(file: AudioFile) =
        sizeBytes == file.sizeBytes && modifiedAt == file.modifiedAt

    private fun AudioFile.toDraft(existingId: Long?): SongDraft {
        val naming = TrackNaming.of(this)
        return SongDraft(
            existingId = existingId,
            title = naming.title,
            titleRaw = naming.titleRaw,
            artist = naming.artist,
            album = naming.album,
            albumArtist = albumArtist?.trim()?.takeIf { it.isNotEmpty() },
            year = year,
            trackNo = trackNo,
            durationMs = durationMs,
            mediaUri = uri,
            folder = folder,
            sizeBytes = sizeBytes,
            modifiedAt = modifiedAt,
            codec = codecOf(mimeType, displayName),
            bitrate = bitrate,
            addedAt = addedAt,
        )
    }

    private companion object {
        const val FIRST_BATCH = 50
        const val BATCH = 250
        const val COVER_BATCH = 24
    }
}
