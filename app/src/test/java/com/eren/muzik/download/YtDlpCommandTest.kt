package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class YtDlpCommandTest {
    private val cacheDir = File("onbellek")

    /** Komut belgeden okunur: biri diğerinden habersiz değişirse test kalır. */
    private val documented: String = File("../docs/mimari.md").readText()
        .substringAfter("### Komut").substringAfter("```\n").substringBefore("```")
        .replace(Regex("←.*"), "")
        .replace("<cacheDir>", cacheDir.path)
        .replace("<downloadId>", "7")

    private fun squash(text: String) = text.filterNot { it.isWhitespace() }.replace('\\', '/')

    @Test
    fun `fast komutu mimari belgesiyle ayni`() {
        val args = YtDlpCommand.download(ResolveMode.FAST, cacheDir, "7")
        assertEquals(squash(documented), squash(args.joinToString(" ")))
    }

    @Test
    fun `compat yalniz istemci secenegini cikarir`() {
        val fast = YtDlpCommand.download(ResolveMode.FAST, cacheDir, "7")
        val compat = YtDlpCommand.download(ResolveMode.COMPAT, cacheDir, "7")
        assertEquals(fast - setOf("--extractor-args", "youtube:player_client=visionos"), compat)
    }

    @Test
    fun `cozme dosya yazan secenek icermez`() {
        val args = YtDlpCommand.resolve(ResolveMode.FAST, cacheDir)
        assertFalse(args.any { it in setOf("-o", "-x", "--no-simulate", "--write-thumbnail", "--write-info-json") })
    }
}
