package com.eren.muzik.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackProblemTest {
    @Test
    fun `hata kodu kullaniciya soylenecek nedene cevrilir`() {
        assertEquals(ProblemKind.MISSING, ProblemKind.of(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))
        assertEquals(ProblemKind.UNSUPPORTED, ProblemKind.of(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED))
        assertEquals(ProblemKind.UNSUPPORTED, ProblemKind.of(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED))
        assertEquals(ProblemKind.BROKEN, ProblemKind.of(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED))
    }
}
