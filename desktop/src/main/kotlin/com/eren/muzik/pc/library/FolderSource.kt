package com.eren.muzik.pc.library

import com.eren.muzik.data.KnownSong
import com.eren.muzik.library.AudioFile
import com.eren.muzik.library.AudioSource
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.pc.audio.fileOf
import java.io.File
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Seçilen klasörlerdeki müzik. Değişmemiş dosyanın etiketi yeniden okunmaz; ilk taramadan sonrası saniyeler sürmez.
 * Hiçbir dosyaya yazmaz, hiçbirini silmez.
 */
class FolderSource(private val tools: Tools, private val folders: suspend () -> List<File>, private val known: suspend () -> List<KnownSong>) : AudioSource {
    /** Kitaplığa girmeyen kısa sesler de her taramada yeniden okunmasın. */
    private val read = ConcurrentHashMap<String, AudioFile>()
    private val reading = Dispatchers.IO.limitedParallelism(6)

    override suspend fun files(): List<AudioFile> {
        val have = known().associateBy { it.mediaUri }
        val found = withContext(Dispatchers.IO) { folders().flatMap { root -> list(root) }.distinctBy { it.uri } }
        return coroutineScope {
            found.map { file ->
                val same = have[file.uri]?.takeIf { it.sizeBytes == file.size && it.modifiedAt == file.modified }
                async(reading) {
                    if (same != null) file.plain(same.durationMs)
                    else read[file.uri]?.takeIf { it.sizeBytes == file.size && it.modifiedAt == file.modified } ?: tags(tools, file.file, file.folder)?.also { read[file.uri] = it }
                }
            }.awaitAll().filterNotNull()
        }
    }

    /** Takılı olmayan diskteki şarkı için "eksik" denmez; disk takılınca yerindedir. */
    override suspend fun exists(uri: String): Boolean = withContext(Dispatchers.IO) {
        val file = fileOf(uri) ?: return@withContext true
        file.isFile || generateSequence(file.parentFile) { it.parentFile }.last().let { !it.exists() }
    }

    private class Found(val file: File, val folder: String, val size: Long, val modified: Long) {
        val uri = file.toURI().toString()
        fun plain(durationMs: Long) = AudioFile(uri, file.name, null, null, null, null, null, null, durationMs, folder, size, modified, modified, null, null, false)
    }

    private fun list(root: File): List<Found> = buildList {
        if (!root.isDirectory) return@buildList
        Files.walkFileTree(root.toPath(), object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult =
                if (dir != root.toPath() && dir.fileName.toString().startsWith(".")) FileVisitResult.SKIP_SUBTREE else FileVisitResult.CONTINUE

            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val file = path.toFile()
                if (attrs.isRegularFile && file.extension.lowercase() in EXTENSIONS) add(Found(file, folder(root, file), attrs.size(), attrs.lastModifiedTime().toMillis()))
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, e: java.io.IOException) = FileVisitResult.CONTINUE
        })
    }

    companion object {
        val EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "oga", "wav", "wma", "aiff", "aif", "mka", "webm", "ape", "wv")

        /** "Müzik/Albüm": seçilen klasörün adıyla başlar. */
        fun folder(root: File, file: File): String = listOf(root.name.ifEmpty { root.path.trimEnd('\\', '/') }).plus(file.parentFile.toRelativeString(root).split('\\', '/').filter { it.isNotEmpty() }).joinToString("/")

        /** Etiketleri okur; ses dosyası değilse null. */
        fun tags(tools: Tools, file: File, folder: String): AudioFile? = tools.probe(file)?.let { parse(it, file, folder) }

        internal fun parse(json: String, file: File, folder: String): AudioFile? {
            val root = try {
                Json.parse(json)
            } catch (_: JsonException) {
                return null
            }
            val stream = root.objects("streams").firstOrNull { it.text("codec_type") == "audio" } ?: return null
            val format = root.obj("format")
            // MP3, M4A ve FLAC'ta dosyada, Ogg'da akışta durur.
            val tags = listOfNotNull(format?.obj("tags"), stream.obj("tags"))
            fun tag(vararg names: String) = names.firstNotNullOfOrNull { name -> tags.firstNotNullOfOrNull { tag -> tag.find(name)?.trim()?.ifEmpty { null } } }
            fun number(text: String?) = text?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 }
            val duration = (format?.text("duration") ?: stream.text("duration"))?.toDoubleOrNull() ?: return null
            val disc = number(tag("disc", "discnumber"))
            val track = number(tag("track", "tracknumber"))
            val codec = stream.text("codec_name").orEmpty()
            return AudioFile(
                uri = file.toURI().toString(), displayName = file.name,
                title = tag("title"), artist = tag("artist"), album = tag("album"), albumArtist = tag("album_artist", "albumartist"),
                year = tag("date", "year", "originaldate")?.let { Regex("\\d{4}").find(it)?.value?.toInt() },
                trackNo = track?.let { if (disc != null && disc > 1) disc * 1_000 + it else it },
                durationMs = (duration * 1_000).toLong(), folder = folder, sizeBytes = file.length(), modifiedAt = file.lastModified(), addedAt = file.lastModified(),
                mimeType = "audio/" + when { codec == "mp3" -> "mpeg"; codec == "aac" -> "mp4a-latm"; codec.startsWith("pcm") -> "wav"; else -> codec },
                bitrate = (stream.text("bit_rate") ?: format?.text("bit_rate"))?.toIntOrNull(), isSystemSound = false,
            )
        }

        private fun JsonObject.find(name: String): String? = text(name) ?: text(name.uppercase()) ?: text(name.replaceFirstChar(Char::uppercase))
    }
}

/** Dosyadaki kapak, yoksa aynı klasördeki resim. */
fun coverOf(tools: Tools, uri: String): ByteArray? {
    val file = fileOf(uri) ?: return null
    tools.cover(file)?.let { return it }
    return file.parentFile?.listFiles()?.firstOrNull { it.isFile && it.nameWithoutExtension.lowercase() in setOf("cover", "folder", "front", "album", "kapak") && it.extension.lowercase() in setOf("jpg", "jpeg", "png") && it.length() < 20_000_000 }?.readBytes()
}
