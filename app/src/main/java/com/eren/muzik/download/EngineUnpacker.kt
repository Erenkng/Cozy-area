package com.eren.muzik.download

import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * yt-dlp tek dosyalık bir zip olarak gelir ve python zip'ten çalışırken derlediğini saklayamaz: her indirmede
 * baştan derler. Klasöre açılınca derlenmiş hali (.pyc) kalır ve açılış kısalır (docs/olcumler.md).
 */
class EngineUnpacker(private val root: File) {
    /** Bu [archive] için hazır klasör; yoksa açar. Eski sürümlerin klasörlerini siler. */
    fun unpack(archive: File): File {
        val target = File(root, "yt-dlp-${archive.length()}-${archive.lastModified()}")
        if (!target.isDirectory) {
            // Yarıda kesilirse eksik klasör kullanılmasın diye önce geçici ada açılır.
            val partial = File(root, "yarim").also { it.deleteRecursively() }
            extract(archive, partial)
            if (!partial.renameTo(target)) throw IOException("Klasör adı değiştirilemedi: $target")
        }
        root.listFiles().orEmpty().filter { it != target }.forEach { it.deleteRecursively() }
        return target
    }

    private fun extract(archive: File, into: File) {
        val base = into.canonicalFile
        archive.inputStream().buffered().use { input ->
            // Dosya "#!/usr/bin/env python3" satırıyla başlar, zip ondan sonra gelir.
            input.mark(SHEBANG_LIMIT)
            if (input.read() == '#'.code) {
                while (true) if (input.read().let { it == '\n'.code || it == -1 }) break
            } else {
                input.reset()
            }
            ZipInputStream(input).use { zip ->
                var files = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val file = File(base, entry.name).canonicalFile
                    if (!file.startsWith(base)) throw IOException("Klasör dışına çıkan dosya: ${entry.name}")
                    if (entry.isDirectory) continue
                    file.parentFile?.mkdirs()
                    file.outputStream().use(zip::copyTo)
                    files++
                }
                if (files == 0) throw IOException("yt-dlp arşivi boş ya da bozuk")
            }
        }
    }

    private companion object {
        const val SHEBANG_LIMIT = 1
    }
}
