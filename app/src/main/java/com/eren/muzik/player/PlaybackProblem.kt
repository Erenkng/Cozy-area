package com.eren.muzik.player

import androidx.media3.common.PlaybackException

enum class ProblemKind {
    /** Dosya yerinde yok. */
    MISSING,

    /** Dosya var ama telefon bu ses biçimini çözemiyor. */
    UNSUPPORTED,

    /** Bozuk dosya ya da başka bir hata. */
    BROKEN,

    /** Çevrimiçi şarkı, internet yok. */
    OFFLINE,

    /** YouTube bir süre istek istemiyor. */
    ONLINE_BUSY,

    /** Video kaldırılmış, gizli ya da kısıtlı. */
    ONLINE_GONE,

    /** Katalog şarkısının YouTube'da güvenilir karşılığı yok. */
    ONLINE_NO_MATCH,

    /** Motor açılamadı ya da güncellenemedi. */
    ONLINE_ENGINE,

    /** Ses adresi alınamadı ya da geri çevrildi. */
    ONLINE_FAILED;

    companion object {
        /** [cause] zincirinde çevrimiçi kaynağın kendi hatası varsa o geçerlidir. */
        fun of(errorCode: Int, cause: Throwable?): ProblemKind =
            generateSequence(cause) { it.cause }.take(10).filterIsInstance<OnlineAudioException>().firstOrNull()?.kind ?: of(errorCode)

        fun of(errorCode: Int): ProblemKind = when (errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> MISSING
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            -> UNSUPPORTED
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> OFFLINE
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> ONLINE_FAILED
            else -> BROKEN
        }
    }
}

/** Çalınamayan şarkı; ekranda bir kez söylenir. */
data class PlaybackProblem(val title: String, val kind: ProblemKind)
