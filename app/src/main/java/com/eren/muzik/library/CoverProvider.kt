package com.eren.muzik.library

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.eren.muzik.MuzikApp
import java.io.File
import java.io.FileNotFoundException
import java.security.SecureRandom

/**
 * Çalan şarkının kapağını saat, araba ve sistemin okuyabildiği bir adresten verir: `content://…kapak/GİZ/ANAHTAR`. Yalnız
 * kapak resmi, yalnız okumaya. Giz bu kuruluma özgü rastgele bir sözcüktür: adresi ancak çalanı zaten görebilen uygulamalar
 * bilir, ötekiler deneyerek hangi şarkıların olduğunu öğrenemez. Listelemez, başka dosyaya ulaştırmaz.
 */
class CoverProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val (secret, key) = uri.pathSegments.takeIf { it.size == 2 } ?: listOf("", "")
        if (secret != secret(context!!) || !KEY.matches(key) || mode != "r") throw FileNotFoundException("Kapak yok")
        val covers = (context!!.applicationContext as MuzikApp).container.coverStore
        val file = covers.large(key).takeIf(File::isFile) ?: covers.small(key).takeIf(File::isFile) ?: throw FileNotFoundException("Kapak yok")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private val KEY = Regex("[A-Za-z0-9_-]{1,80}")

        /** Kapağı yoksa null. */
        fun uri(context: Context, key: String?): Uri? = key?.takeIf(KEY::matches)?.let { Uri.Builder().scheme("content").authority("${context.packageName}.kapak").appendPath(secret(context)).appendPath(it).build() }

        @Volatile private var known: String? = null

        private fun secret(context: Context): String = known ?: synchronized(this) {
            val file = File(context.noBackupFilesDir, "kapak-giz")
            val kept = file.takeIf(File::isFile)?.readText()?.takeIf { it.length == 32 }
            (kept ?: ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }.also(file::writeText)).also { known = it }
        }
    }
}
