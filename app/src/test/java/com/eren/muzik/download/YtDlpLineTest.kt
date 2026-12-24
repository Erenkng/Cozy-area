package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Test

/** Satırlar yt-dlp 2026.12.12 ile yerel sunucudan indirme sırasında alındı. */
class YtDlpLineTest {
    private fun check(expected: YtDlpLine, line: String) = assertEquals(expected, YtDlpLine.parse(line))

    @Test
    fun `ilerleme`() {
        check(YtDlpLine.Progress(1024, 648262, null), "DL|1024|648262|NA")
        check(YtDlpLine.Progress(1024, null, 3), "DL|1024|NA|3.7")
    }

    @Test
    fun `son islem adimi ve dosya`() {
        check(YtDlpLine.PostProcess("EmbedThumbnail", "finished"), "PP|abcdefghijk|EmbedThumbnail|finished")
        check(YtDlpLine.Output("/data/a|b.m4a"), "FILE|/data/a|b.m4a")
    }

    @Test
    fun `secilen bicim`() =
        check(YtDlpLine.ChosenFormat("abcdefghijk", "140"), "[info] abcdefghijk: Downloading 1 format(s): 140")

    @Test
    fun `baslikta dikey cizgi olabilir`() =
        check(YtDlpLine.Info("abcdefghijk", "140", "m4a", 213, "Şarkı | Canlı"), "INFO|abcdefghijk|140|m4a|213|Şarkı | Canlı")

    @Test
    fun `eski motor uyarisi`() =
        check(YtDlpLine.UnsupportedClient, "WARNING: [youtube] Skipping unsupported client \"visionos\"")

    @Test
    fun `taninmayan ve yarim satirlar oldugu gibi kalir`() {
        check(YtDlpLine.Other("[youtube] abc: Downloading webpage"), "[youtube] abc: Downloading webpage")
        check(YtDlpLine.Other("DL|12"), "DL|12")
    }
}
