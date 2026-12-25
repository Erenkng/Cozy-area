package com.eren.muzik.translate

import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.Json.quote
import java.io.IOException

/** Sözün neyle çevrildiği. [source] veritabanındaki adı; telefondaki eski çevirilerde boştur. */
enum class TranslationModel(val source: String) {
    /** DeepL'in en iyisi, birkaç saniye sürebilir. */
    QUALITY("deepl"),

    /** DeepL'in hızlısı. */
    FAST("deepl-fast"),

    /** Telefondaki ML Kit; internetsiz. */
    PHONE("phone"),
}

/** İnternetteki daha iyi çevirmen. Kullanılamıyorsa telefondakine dönülür. */
interface CloudTranslator {
    /** Anahtar var ve hak bitmemiş. */
    suspend fun ready(): Boolean

    /** [from] iki harfli dil, bilinmiyorsa null. [context] çevrilmez, anlamı anlamaya yarar. Olmazsa IOException. */
    suspend fun translate(lines: List<String>, from: String?, to: String, context: String, fast: Boolean = false): List<String>
}

enum class DeepLProblem { NO_KEY, BAD_KEY, QUOTA, OFFLINE }

class DeepLException(val problem: DeepLProblem) : IOException(problem.name)

/** Ay içinde kullanılan ve toplam karakter. */
data class DeepLUsage(val used: Long, val limit: Long)

/**
 * DeepL, kullanıcının kendi anahtarıyla. Anahtar yalnız istek başlığındadır; adrese, günlüğe ve hataya girmez. Dışarı
 * giden: şarkının sözleri. [base] yalnız testte verilir; ücretsiz anahtarlar ":fx" ile biter ve ayrı adrese gider.
 */
class DeepL(private val http: Http, private val key: suspend () -> String?, private val now: () -> Long, private val base: String? = null) : CloudTranslator {
    /** Hak bitince ya da anahtar geçmeyince bir süre hiç sorulmaz. */
    @Volatile private var restUntil = 0L

    override suspend fun ready(): Boolean = now() >= restUntil && key() != null

    override suspend fun translate(lines: List<String>, from: String?, to: String, context: String, fast: Boolean): List<String> {
        val key = key() ?: throw DeepLException(DeepLProblem.NO_KEY)
        // Nakarat bir kez gönderilir; boş satır hiç.
        val texts = lines.filter { it.isNotBlank() }.distinct()
        val done = HashMap<String, String>()
        texts.chunked(MOST).forEach { some ->
            val body = buildString {
                append("""{"text":[""").append(some.joinToString(",") { quote(it) }).append("""],"target_lang":${quote(to.uppercase())}""")
                if (from != null) append(""","source_lang":${quote(from.uppercase())}""")
                append(""","model_type":"${if (fast) "latency_optimized" else "quality_optimized"}","context":${quote(context.take(CONTEXT))}}""")
            }
            val answer = http.post("${address(key)}/v2/translate", body, header(key))
            check(answer.code)
            val translated = Json.parse(answer.text).objects("translations").map { it.text("text").orEmpty() }
            if (translated.size != some.size) throw IOException("DeepL eksik cevap verdi")
            some.zip(translated).forEach { (text, result) -> done[text] = result }
        }
        return lines.map { done[it].orEmpty() }
    }

    /** Bu ayki kullanım. [testKey] kaydedilmeden önce denenecek anahtar; hak harcamaz. */
    suspend fun usage(testKey: String? = null): DeepLUsage {
        val key = testKey ?: key() ?: throw DeepLException(DeepLProblem.NO_KEY)
        val answer = try {
            http.get("${address(key)}/v2/usage", header(key))
        } catch (_: IOException) {
            throw DeepLException(DeepLProblem.OFFLINE)
        }
        check(answer.code)
        return Json.parse(answer.text).let { DeepLUsage(it.long("character_count") ?: 0, it.long("character_limit") ?: 0) }
    }

    /** Yeni anahtar girildi; bekleme biter. */
    fun wake() {
        restUntil = 0
    }

    private fun check(code: Int) {
        val problem = when (code) {
            200 -> return
            401, 403 -> DeepLProblem.BAD_KEY
            456 -> DeepLProblem.QUOTA
            else -> throw IOException("DeepL: $code")
        }
        restUntil = now() + REST_MS
        throw DeepLException(problem)
    }

    private fun address(key: String) = base ?: if (key.endsWith(":fx")) "https://api-free.deepl.com" else "https://api.deepl.com"

    private fun header(key: String) = mapOf("Authorization" to "DeepL-Auth-Key $key")

    private companion object {
        /** Bir istekteki en çok metin. */
        const val MOST = 50
        const val CONTEXT = 6_000
        const val REST_MS = 6L * 60 * 60 * 1000
    }
}
