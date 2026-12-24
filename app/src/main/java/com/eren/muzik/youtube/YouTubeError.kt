package com.eren.muzik.youtube

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException

enum class YouTubeProblem {
    /** Anahtar girilmemiş. */
    NO_KEY,

    /** Anahtar tanınmadı. */
    BAD_KEY,

    /** Anahtar doğru, projede YouTube Data API v3 açık değil. */
    API_DISABLED,

    /** Anahtarın kısıtlarında YouTube Data API v3 seçili değil. */
    KEY_BLOCKED,

    /** Günlük hak bitti. */
    QUOTA,

    /** Kısa sürede çok istek. */
    BUSY,

    /** Liste ya da video yok, gizli. */
    NOT_FOUND,
    OFFLINE,
    OTHER,
}

/** İletisinde yalnız türü ve HTTP kodu yazar; adres, sorgu ve anahtar asla. */
class YouTubeException(val problem: YouTubeProblem, val code: Int? = null) :
    Exception("YouTube: $problem" + if (code == null) "" else " ($code)")

internal object YouTubeErrors {
    /**
     * Neden iki yerde olabilir: errors[].reason ve details[].reason. Hatalı anahtarda ilki yalnız "badRequest"
     * der, asıl neden ikincidedir (gerçek cevapla görüldü); bu yüzden ikisine de bakılır.
     */
    fun classify(code: Int, body: String): YouTubeProblem {
        val reasons = try {
            val error = Json.parse(body).obj("error")
            (error?.objects("details").orEmpty() + error?.objects("errors").orEmpty()).mapNotNull { it.text("reason") }.toSet()
        } catch (_: JsonException) {
            emptySet()
        }
        fun any(vararg names: String) = names.any(reasons::contains)
        return when {
            any("API_KEY_INVALID", "keyInvalid", "API_KEY_EXPIRED", "keyExpired") -> YouTubeProblem.BAD_KEY
            any("API_KEY_SERVICE_BLOCKED", "API_KEY_ANDROID_APP_BLOCKED", "API_KEY_IP_ADDRESS_BLOCKED", "API_KEY_HTTP_REFERRER_BLOCKED") ->
                YouTubeProblem.KEY_BLOCKED
            any("SERVICE_DISABLED", "accessNotConfigured") -> YouTubeProblem.API_DISABLED
            any("quotaExceeded", "dailyLimitExceeded") -> YouTubeProblem.QUOTA
            any("rateLimitExceeded", "userRateLimitExceeded", "RATE_LIMIT_EXCEEDED") || code == 429 || code == 503 -> YouTubeProblem.BUSY
            any("playlistNotFound", "videoNotFound", "playlistItemsNotAccessible") || code == 404 -> YouTubeProblem.NOT_FOUND
            else -> YouTubeProblem.OTHER
        }
    }
}
