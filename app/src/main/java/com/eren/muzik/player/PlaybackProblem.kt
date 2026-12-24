package com.eren.muzik.player

import androidx.media3.common.PlaybackException

enum class ProblemKind {
    /** Dosya yerinde yok. */
    MISSING,

    /** Dosya var ama telefon bu ses biçimini çözemiyor. */
    UNSUPPORTED,

    /** Bozuk dosya ya da başka bir hata. */
    BROKEN;

    companion object {
        fun of(errorCode: Int): ProblemKind = when (errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> MISSING
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            -> UNSUPPORTED
            else -> BROKEN
        }
    }
}

/** Çalınamayan şarkı; ekranda bir kez söylenir. */
data class PlaybackProblem(val title: String, val kind: ProblemKind)
