package com.eren.muzik.youtube

import com.eren.muzik.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Küçük resimler önbellek klasöründe durur; telefon yer açmak isterse siler. */
class Thumbnails(private val dir: File, private val http: Http) {
    /** Dosyası; inemezse null. */
    suspend fun file(url: String): File? {
        val file = File(dir, MessageDigest.getInstance("SHA-1").digest(url.encodeToByteArray()).joinToString("") { "%02x".format(it) })
        if (withContext(Dispatchers.IO) { file.isFile }) return file
        return try {
            val answer = http.get(url, limit = 1_000_000)
            if (answer.code != 200) return null
            withContext(Dispatchers.IO) {
                dir.mkdirs()
                val temp = File.createTempFile("resim", null, dir)
                temp.writeBytes(answer.body)
                if (temp.renameTo(file)) file else null.also { temp.delete() }
            }
        } catch (_: IOException) {
            null
        }
    }
}
