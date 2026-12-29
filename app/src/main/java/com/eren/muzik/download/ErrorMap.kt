package com.eren.muzik.download

import androidx.annotation.StringRes
import com.eren.muzik.R

/** docs/mimari.md bölüm 5 "Hatalar" tablosu. Adlar CSV'ye ve günlüğe olduğu gibi yazılır. */
enum class DownloadError(@param:StringRes val message: Int) {
    FORMAT_YOK(R.string.error_format_yok),
    HTTP_403(R.string.error_http_403),
    JS_YOK(R.string.error_js_yok),
    BOT_KONTROLU(R.string.error_bot_kontrolu),
    HIZ_SINIRI(R.string.error_hiz_siniri),
    YAS(R.string.error_yas),
    BOLGE(R.string.error_bolge),
    YOK(R.string.error_yok),
    HENUZ_YOK(R.string.error_henuz_yok),
    YER_YOK(R.string.error_yer_yok),
    AG_YOK(R.string.error_ag_yok),
    /** Ses adresi süresinde bulunamadı. */
    ZAMAN_ASIMI(R.string.error_zaman_asimi),

    /** Katalog şarkısının YouTube'da güvenilir bir karşılığı yok. */
    ESLESMEDI(R.string.error_eslesmedi),

    /** Ücretsiz müzikte sanatçı yalnız dinlemeye izin veriyor. */
    IZIN_YOK(R.string.error_izin_yok),

    /** İnen dosyanın süresi tutmuyor ya da açılmıyor. */
    BOZUK(R.string.error_bozuk),

    /** Motor açılamadı ya da güncellenemedi. */
    MOTOR_YOK(R.string.error_motor_yok),
    BILINMEYEN(R.string.error_bilinmeyen),
}

object ErrorMap {
    /**
     * Sıra önemli, dar olan önce gelir:
     * - "Sign in to confirm your age", bot hatasının "Sign in to confirm you" kalıbını da içerir.
     * - Hız sınırı ve bölge hataları "Video unavailable" ile başlayabilir.
     */
    private val rules: List<Pair<DownloadError, List<String>>> = listOf(
        DownloadError.YER_YOK to listOf("No space left on device"),
        DownloadError.HIZ_SINIRI to listOf("rate-limited by YouTube"),
        DownloadError.YAS to listOf("confirm your age"),
        DownloadError.BOT_KONTROLU to listOf("Sign in to confirm you"),
        DownloadError.BOLGE to listOf("not made this video available in your country"),
        DownloadError.HENUZ_YOK to listOf("premieres in"),
        DownloadError.YOK to listOf("Private video", "Video unavailable"),
        DownloadError.HTTP_403 to listOf("HTTP Error 403"),
        DownloadError.FORMAT_YOK to listOf("Requested format is not available"),
        DownloadError.JS_YOK to listOf("No supported JavaScript runtime"),
        // Tahmin: gerçek metinler telefonda görüldükçe düzeltilecek.
        DownloadError.AG_YOK to listOf(
            "No address associated with hostname",
            "Temporary failure in name resolution",
            "Name or service not known",
            "Failed to resolve",
            "Network is unreachable",
            "No route to host",
            "Connection refused",
            "Connection reset by peer",
            "Connection aborted",
            "Software caused connection abort",
            "timed out",
        ),
    )

    /** [lines] yt-dlp'nin tüm çıktısı. Asıl neden ERROR satırındadır; uyarılar yalnız o yetmezse sayılır. */
    fun classify(lines: List<String>): DownloadError {
        val fromErrors = match(lines.filter { it.startsWith("ERROR:") })
        // JS motoru yoksa yt-dlp bunu uyarı olarak yazar, hata olarak "biçim yok" der.
        if (fromErrors == DownloadError.FORMAT_YOK && match(lines, only = DownloadError.JS_YOK) != null) {
            return DownloadError.JS_YOK
        }
        return fromErrors ?: match(lines) ?: DownloadError.BILINMEYEN
    }

    private fun match(lines: List<String>, only: DownloadError? = null): DownloadError? =
        rules.firstOrNull { (error, patterns) ->
            (only == null || error == only) &&
                lines.any { line -> patterns.any { line.contains(it, ignoreCase = true) } }
        }?.first
}
