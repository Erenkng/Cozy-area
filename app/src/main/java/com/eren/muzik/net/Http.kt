package com.eren.muzik.net

import java.security.MessageDigest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/** [url]: yönlendirmelerden sonraki son adres. */
class HttpResponse(val code: Int, val body: ByteArray, val url: String = "") {
    val text: String get() = body.decodeToString()
}

/**
 * GET ve JSON gönderen POST. Hiçbir şey günlüğe yazılmaz; hata iletilerine adres ve başlık konmaz (gizli anahtar başlıkta gider).
 * Hata kodu istisna değildir, [HttpResponse.code] içinde döner. Bağlanılamazsa IOException.
 */
class Http(private val allowPlain: Boolean = false) {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), limit: Int = 4_000_000): HttpResponse =
        runInterruptible(Dispatchers.IO) { request(url, headers, limit, null) }

    suspend fun post(url: String, json: String, headers: Map<String, String> = emptyMap(), limit: Int = 4_000_000): HttpResponse =
        runInterruptible(Dispatchers.IO) { request(url, headers, limit, json) }

    /** Büyük dosyayı [to] içine indirir; tam [size] bayt değilse IOException. Parmak izini döndürür. */
    suspend fun download(url: String, to: File, size: Long, algorithm: String = "SHA-256", onProgress: (Long) -> Unit): String = runInterruptible(Dispatchers.IO) {
        require(url.startsWith("https://") || allowPlain) { "Yalnız https" }
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode != 200) throw IOException("Cevap ${connection.responseCode}")
            val digest = MessageDigest.getInstance(algorithm)
            var done = 0L
            var told = 0L
            connection.inputStream.use { from ->
                to.outputStream().use { out ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val count = from.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > size || Thread.interrupted()) throw IOException("Beklenenden büyük ya da durduruldu")
                        digest.update(buffer, 0, count)
                        out.write(buffer, 0, count)
                        if (done - told > size / 100) {
                            told = done
                            onProgress(done)
                        }
                    }
                }
            }
            if (done != size) throw IOException("Eksik indi")
            digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun request(url: String, headers: Map<String, String>, limit: Int, json: String?): HttpResponse {
        require(url.startsWith("https://") || allowPlain) { "Yalnız https" }
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach(connection::setRequestProperty)
            if (json != null) {
                val body = json.encodeToByteArray()
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code < 400) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readNBytes(limit + 1) } ?: ByteArray(0)
            if (body.size > limit) throw IOException("Beklenenden büyük cevap")
            return HttpResponse(code, body, connection.url.toString())
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Kişisel bilgi içermez. */
        private const val USER_AGENT = "Muzik/0.6 (Android music player)"

        fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    }
}
