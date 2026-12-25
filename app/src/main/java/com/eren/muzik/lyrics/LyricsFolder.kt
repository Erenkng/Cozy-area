package com.eren.muzik.lyrics

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.util.Log
import androidx.core.net.toUri
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.db.CareDao
import com.eren.muzik.data.db.LyricsOnPhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Şarkının yanında duracak söz dosyası. [folder] sonunda eğik çizgi yok. */
data class LyricsPaper(val folder: String, val name: String, val text: String)

/**
 * Bulunan sözleri şarkının durduğu klasöre, onunla aynı adla yazar ("Sanatçı - Ad.lrc"); başka oynatıcılar da okur,
 * uygulama silinse de kalır. Hangi dosyaların yazıldığı ayrıca tutulmaz: her seferinde klasöre bakılır, eksik ya da
 * değişmiş olan yazılır. Kendi yazmadığı dosyaya dokunmaz, hiçbir dosyayı silmez.
 */
class LyricsFolder(private val context: Context, private val dao: CareDao, private val allowed: suspend () -> Boolean) {
    private val files by lazy { MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) }

    private class Written(val id: Long, val size: Long)

    suspend fun sync() {
        if (!allowed()) return
        val songs = dao.onPhone()
        if (songs.isEmpty()) return
        withContext(Dispatchers.IO) {
            val mine = written()
            val used = HashSet<Long>()
            songs.forEach { song ->
                val paper = paperOf(song, fileName(song.mediaUri) ?: return@forEach) ?: return@forEach
                val bytes = paper.text.encodeToByteArray()
                // Klasöre izin verilmediyse yedek yere yazılmış olabilir.
                val old = names(paper).firstNotNullOfOrNull { mine[it]?.takeIf { file -> used.add(file.id) } }
                if (old == null) write(paper, bytes) else if (old.size != bytes.size.toLong()) fill(old.id, bytes)
            }
        }
    }

    private fun write(paper: LyricsPaper, bytes: ByteArray) {
        for (folder in listOf(paper.folder, FALLBACK).distinct()) {
            val values = ContentValues().apply {
                put(FileColumns.DISPLAY_NAME, paper.name)
                put(FileColumns.MIME_TYPE, MIME)
                put(FileColumns.RELATIVE_PATH, folder)
            }
            val uri = try {
                context.contentResolver.insert(files, values)
            } catch (_: IllegalArgumentException) {
                null // Android bu klasöre söz dosyası koydurmuyor.
            } catch (_: IllegalStateException) {
                null
            } catch (_: SecurityException) {
                null
            } ?: continue
            if (fill(ContentUris.parseId(uri), bytes)) return
        }
    }

    private fun fill(id: Long, bytes: ByteArray): Boolean = try {
        context.contentResolver.openOutputStream(ContentUris.withAppendedId(files, id), "wt")?.use { it.write(bytes) } != null
    } catch (e: IOException) {
        Log.w("Sozler", "Yazılamadı: ${e.javaClass.simpleName}")
        false
    } catch (_: SecurityException) {
        false
    }

    /** Bu uygulamanın daha önce yazdıkları. */
    private fun written(): Map<String, Written> {
        val columns = arrayOf(FileColumns._ID, FileColumns.DISPLAY_NAME, FileColumns.RELATIVE_PATH, FileColumns.SIZE)
        val found = HashMap<String, Written>()
        context.contentResolver.query(files, columns, "${FileColumns.OWNER_PACKAGE_NAME} = ? AND ${FileColumns.DISPLAY_NAME} LIKE '%.lrc'", arrayOf(context.packageName), null)?.use { row ->
            while (row.moveToNext()) found[key(row.getString(2).orEmpty(), row.getString(1).orEmpty())] = Written(row.getLong(0), row.getLong(3))
        }
        return found
    }

    private fun fileName(uri: String): String? = try {
        context.contentResolver.query(uri.toUri(), arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (_: SecurityException) {
        null
    }

    companion object {
        private const val MIME = "application/lrc"
        private const val FALLBACK = "Documents/Muzik"

        internal fun key(folder: String, name: String) = folder.trim('/').lowercase() + "/" + name.lowercase()

        /**
         * Dosyanın durabileceği yerler. Aynı adda başkasının dosyası varsa Android sonuna "(1)" ekler; o da bizimkidir,
         * yoksa her seferinde bir yenisi yazılırdı.
         */
        internal fun names(paper: LyricsPaper): List<String> = listOf(paper.folder, FALLBACK).flatMap { folder ->
            listOf(key(folder, paper.name)) + (1..3).map { key(folder, paper.name.removeSuffix(".lrc") + " ($it).lrc") }
        }

        /** Söz okunamıyorsa null. Kaydırılmış zaman dosyaya işlenir. */
        internal fun paperOf(song: LyricsOnPhone, fileName: String): LyricsPaper? {
            val lyrics = song.content?.let(Lyrics::parse) ?: return null
            return LyricsPaper(song.folder.trim('/'), fileName.substringBeforeLast('.') + ".lrc", lyrics.toFile(song.title, song.artist, song.offsetMs))
        }
    }
}
