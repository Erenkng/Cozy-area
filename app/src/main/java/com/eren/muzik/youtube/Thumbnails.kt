package com.eren.muzik.youtube

import com.eren.muzik.net.CoverSize
import com.eren.muzik.net.DataSaver
import com.eren.muzik.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** İnternetteki kapaklar önbellek klasöründe durur; telefon yer açmak isterse siler. Ne boyda ineceğini [saver] söyler. */
class Thumbnails(private val dir: File, private val http: Http, private val saver: suspend () -> DataSaver = { DataSaver.OFF }) {
    /** Dosyası; inemezse ya da tasarruf izin vermezse daha önce inmiş küçüğü, o da yoksa null. */
    suspend fun file(url: String): File? {
        val name = MessageDigest.getInstance("SHA-1").digest(url.encodeToByteArray()).joinToString("") { "%02x".format(it) }
        val side = wanted(url, saver())
        val kept = withContext(Dispatchers.IO) { SIDES.map { it to File(dir, "$name-$it") }.filter { it.second.isFile } }
        // Aynı boyda ya da daha büyüğü varsa yeniden inmez.
        kept.lastOrNull { side > 0 && it.first >= side }?.let { return it.second }
        if (side > 0) for (one in CoverSize.tries(url, side)) fetch(one, File(dir, "$name-$side"))?.let { return it }
        // En büyüğü; boysuz ad eski sürümün indirdiğidir.
        return kept.firstOrNull()?.second ?: File(dir, name).takeIf { withContext(Dispatchers.IO) { it.isFile } }
    }

    private suspend fun fetch(url: String, to: File): File? = try {
        val answer = http.get(url, limit = 2_500_000)
        if (answer.code != 200) null else withContext(Dispatchers.IO) {
            dir.mkdirs()
            val temp = File.createTempFile("resim", null, dir)
            temp.writeBytes(answer.body)
            if (temp.renameTo(to)) to else null.also { temp.delete() }
        }
    } catch (_: IOException) {
        null
    }

    internal companion object {
        /** Büyükten küçüğe, [wanted]'ın verebileceği boylar. */
        val SIDES = DataSaver.entries.flatMap { listOf(it.shelfSide * 2, it.shelfSide) }.filter { it > 0 }.distinct().sortedDescending()

        /** Sayfa başlığı gibi büyük resim istenen yerde iki katı. */
        fun wanted(url: String, saver: DataSaver): Int = saver.shelfSide * if ((CoverSize.own(url) ?: 0) >= 800) 2 else 1
    }
}
