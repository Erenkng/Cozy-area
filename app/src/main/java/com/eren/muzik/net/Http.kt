package com.eren.muzik.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

class HttpResponse(val code: Int, val body: ByteArray) {
    val text: String get() = body.decodeToString()
}

/**
 * Yalnız GET. Hiçbir şey günlüğe yazılmaz; hata iletilerine adres ve başlık konmaz (gizli anahtar başlıkta gider).
 * Hata kodu istisna değildir, [HttpResponse.code] içinde döner. Bağlanılamazsa IOException.
 */
class Http(private val allowPlain: Boolean = false) {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), limit: Int = 4_000_000): HttpResponse =
        runInterruptible(Dispatchers.IO) { request(url, headers, limit) }

    private fun request(url: String, headers: Map<String, String>, limit: Int): HttpResponse {
        require(url.startsWith("https://") || allowPlain) { "Yalnız https" }
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach(connection::setRequestProperty)
            val code = connection.responseCode
            val stream = if (code < 400) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readNBytes(limit + 1) } ?: ByteArray(0)
            if (body.size > limit) throw IOException("Beklenenden büyük cevap")
            return HttpResponse(code, body)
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
