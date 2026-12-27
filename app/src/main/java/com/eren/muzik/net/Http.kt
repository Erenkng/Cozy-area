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

    /** Alanları `ad=değer&…` biçiminde gönderir. */
    suspend fun postForm(url: String, form: String): HttpResponse = runInterruptible(Dispatchers.IO) { request(url, emptyMap(), 200_000, form, "application/x-www-form-urlencoded") }

    /** Büyük dosyayı [to] içine indirir; tam [size] bayt değilse IOException; [size] 0 ise sunucunun söylediği boya bakılır. Parmak izini döndürür. */
    suspend fun download(url: String, to: File, size: Long, algorithm: String = "SHA-256", headers: Map<String, String> = emptyMap(), onProgress: (Long) -> Unit): String = runInterruptible(Dispatchers.IO) {
        require(url.startsWith("https://") || allowPlain || isHome(URI(url).host)) { "Yalnız https" }
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach(connection::setRequestProperty)
            // Parola başka bir adrese taşınmasın.
            if (headers.isNotEmpty()) connection.instanceFollowRedirects = false
            if (connection.responseCode != 200) throw IOException("Cevap ${connection.responseCode}")
            val expected = if (size > 0) size else connection.contentLengthLong
            if (expected > MOST_BYTES) throw IOException("Çok büyük dosya")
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
                        if (done > (if (expected > 0) expected else MOST_BYTES) || Thread.interrupted()) throw IOException("Beklenenden büyük ya da durduruldu")
                        digest.update(buffer, 0, count)
                        out.write(buffer, 0, count)
                        if (done - told > expected.coerceAtLeast(1_000_000) / 100) {
                            told = done
                            onProgress(done)
                        }
                    }
                }
            }
            if (done == 0L || expected > 0 && done != expected) throw IOException("Eksik indi")
            digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun request(url: String, headers: Map<String, String>, limit: Int, json: String?, type: String = "application/json"): HttpResponse {
        require(url.startsWith("https://") || allowPlain || isHome(URI(url).host)) { "Yalnız https" }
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
                connection.setRequestProperty("Content-Type", type)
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

        private const val MOST_BYTES = 2_000_000_000L

        /** Evdeki ağ ya da kendi özel ağı: şifresiz bağlantıya yalnız burada izin var. */
        fun isHome(host: String?): Boolean {
            val name = host?.lowercase()?.trim('[', ']')?.ifEmpty { null } ?: return false
            val numbers = name.split('.').map { it.toIntOrNull() }
            if (numbers.size == 4 && numbers.all { it != null && it in 0..255 }) {
                val (a, b) = numbers.map { it!! }
                // 100.64-127: Tailscale gibi özel ağlar.
                return a == 10 || a == 127 || a == 192 && b == 168 || a == 172 && b in 16..31 || a == 169 && b == 254 || a == 100 && b in 64..127
            }
            if (':' in name) return name == "::1" || name.startsWith("fc") || name.startsWith("fd") || name.startsWith("fe80")
            return '.' !in name || listOf(".local", ".lan", ".home", ".home.arpa", ".internal").any(name::endsWith)
        }

        fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    }
}
