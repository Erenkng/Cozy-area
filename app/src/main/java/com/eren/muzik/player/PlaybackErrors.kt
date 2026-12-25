package com.eren.muzik.player

import androidx.media3.common.PlaybackException

/** [cause] zincirinde çevrimiçi kaynağın kendi hatası varsa o geçerlidir. */
fun ProblemKind.Companion.of(errorCode: Int, cause: Throwable?): ProblemKind =
    generateSequence(cause) { it.cause }.take(10).filterIsInstance<OnlineAudioException>().firstOrNull()?.kind ?: of(errorCode)

fun ProblemKind.Companion.of(errorCode: Int): ProblemKind = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> ProblemKind.MISSING
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    -> ProblemKind.UNSUPPORTED
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    -> ProblemKind.OFFLINE
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> ProblemKind.ONLINE_FAILED
    else -> ProblemKind.BROKEN
}
