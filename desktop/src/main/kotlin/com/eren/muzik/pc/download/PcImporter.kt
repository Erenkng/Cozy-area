package com.eren.muzik.pc.download

import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.DownloadJob
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineRow
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.SongDraft
import com.eren.muzik.download.DownloadEngine
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.ImportException
import com.eren.muzik.download.SongImporter
import com.eren.muzik.download.VideoInfo
import com.eren.muzik.library.CoverStore
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.pc.library.FolderSource
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** İnen sesi seçilen klasöre koyar. Dosya bitene dek adı ".yarim" ile biter; yarım kalan kitaplığa girmez. */
class PcImporter(private val tools: Tools, private val library: LibraryRepo, private val covers: CoverStore, private val folder: suspend () -> File) : SongImporter {
    override suspend fun import(job: DownloadJob, audio: File, info: VideoInfo, cover: File?): Long {
        // Katalogdan geldiyse adı, sanatçısı, albümü ve kapağı zaten temiz; videonunkiler kullanılmaz.
        val other = audio.nameWithoutExtension == DownloadEngine.OTHER
        val known = if (OnlineUri.isCatalog(job.videoId) || other) library.onlineRow(OnlineUri.of(job.videoId)) else null
        val named = if (known == null) info else info.copy(title = known.title, artist = known.artist, album = known.album ?: info.album, durationMs = info.durationMs ?: known.durationMs.takeIf { it > 0 && other })
        return import(job, audio, named, cover, known)
    }

    private suspend fun import(job: DownloadJob, audio: File, info: VideoInfo, cover: File?, known: OnlineRow?): Long {
        val found = withContext(Dispatchers.IO) { FolderSource.tags(tools, audio, "") } ?: throw ImportException(DownloadError.BOZUK)
        if (found.durationMs <= 0 || info.durationMs != null && abs(found.durationMs - info.durationMs) > TOLERANCE_MS) throw ImportException(DownloadError.BOZUK)
        // Dosya ile satır arasında kesilmesin.
        return withContext(NonCancellable) {
            val root = folder()
            val file = withContext(Dispatchers.IO) { place(audio, root, info.fileName()) }
            val draft = SongDraft(
                existingId = null, title = info.title, titleRaw = info.rawTitle, artist = info.artist, album = info.album, albumArtist = null, year = info.year, trackNo = found.trackNo,
                durationMs = found.durationMs, mediaUri = file.toURI().toString(), folder = root.name, sizeBytes = file.length(), modifiedAt = file.lastModified(),
                codec = found.mimeType?.substringAfter('/'), bitrate = found.bitrate, addedAt = System.currentTimeMillis(),
            )
            val songId = library.importDownload(draft, job.videoId, info.channel)
            val ready = known?.coverKey?.takeIf { it.isNotEmpty() }
            if (ready != null) library.setCovers(listOf(CoverResult(songId, ready, known.coverColor)))
            else withContext(Dispatchers.IO) { cover?.takeIf { it.isFile }?.let { covers.makeFrom(it.readBytes(), square = true) } }?.let { library.setCovers(listOf(CoverResult(songId, it.key, it.color))) }
            songId
        }
    }

    private fun place(audio: File, root: File, name: String): File = try {
        root.mkdirs()
        if (root.usableSpace < audio.length() + SPARE) throw ImportException(DownloadError.YER_YOK)
        val target = generateSequence(1) { it + 1 }.map { File(root, (if (it == 1) name else "$name ($it)") + ".${audio.extension}") }.first { !it.exists() }
        val part = File(root, target.name + ".yarim")
        Files.copy(audio.toPath(), part.toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.move(part.toPath(), target.toPath())
        target
    } catch (_: IOException) {
        throw ImportException(DownloadError.BILINMEYEN)
    }

    private companion object {
        const val TOLERANCE_MS = 2_000L
        const val SPARE = 50_000_000L
    }
}
