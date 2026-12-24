package com.eren.muzik.download

import com.eren.muzik.download.DownloadError.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorMapTest {
    private fun check(expected: DownloadError, vararg lines: String) =
        assertEquals(lines.joinToString("\n"), expected, ErrorMap.classify(lines.toList()))

    /** Mimari bölüm 5 tablosunun ilk sütunu; belgeye satır eklenip koda eklenmezse test kalır. */
    @Test
    fun `belgedeki her metin belgedeki kodu verir`() {
        val rows = java.io.File("../docs/mimari.md").readLines()
            .dropWhile { !it.startsWith("| Çıktıda geçen") }.drop(2).takeWhile { it.startsWith("|") }
            .map { row -> row.split('|').map(String::trim) }
        assertEquals(DownloadError.entries.map { it.name }.toSet(), rows.map { it[2].trim('`') }.toSet())
        rows.forEach { row ->
            val code = DownloadError.valueOf(row[2].trim('`'))
            Regex("`([^`]+)`").findAll(row[1]).forEach { check(code, "ERROR: [youtube] abc: ${it.groupValues[1]}") }
        }
    }

    @Test
    fun `yas hatasi bot kontrolu sanilmaz`() {
        check(YAS, "ERROR: [youtube] abc: Sign in to confirm your age. This video may be inappropriate for some users.")
        check(BOT_KONTROLU, "ERROR: [youtube] abc: Sign in to confirm you’re not a bot. Use --cookies-from-browser")
    }

    @Test
    fun `video unavailable ile baslayan daha dar hatalar`() {
        check(
            HIZ_SINIRI,
            "ERROR: [youtube] abc: Video unavailable. This content isn't available, try again later. " +
                "The current session has been rate-limited by YouTube for up to an hour.",
        )
        check(BOLGE, "ERROR: [youtube] abc: Video unavailable. The uploader has not made this video available in your country")
        check(YOK, "ERROR: [youtube] abc: Video unavailable")
    }

    @Test
    fun `buyuk harf farki onemsiz`() = check(HENUZ_YOK, "ERROR: [youtube] abc: Premieres in 3 hours")

    @Test
    fun `asil neden hata satirindadir`() = check(
        FORMAT_YOK,
        "WARNING: [youtube] abc: Unable to download webpage: HTTP Error 403: Forbidden",
        "ERROR: [youtube] abc: Requested format is not available. Use --list-formats for a list of available formats",
    )

    @Test
    fun `js uyarisi varsa bicim hatasinin nedeni js motorudur`() = check(
        JS_YOK,
        "WARNING: [youtube] No supported JavaScript runtime could be found. Only deno is enabled by default",
        "ERROR: [youtube] abc: Requested format is not available. Use --list-formats for a list of available formats",
    )

    @Test
    fun `ag hatalari`() {
        check(AG_YOK, "ERROR: [youtube] abc: Unable to download API page: [Errno 7] No address associated with hostname")
        check(AG_YOK, "ERROR: unable to download video data: The read operation timed out")
    }

    @Test
    fun `yer kalmamasi`() = check(YER_YOK, "ERROR: unable to write data: [Errno 28] No space left on device")

    @Test
    fun `taninmayan ve bos cikti`() {
        check(BILINMEYEN, "ERROR: başka bir şey")
        check(BILINMEYEN)
    }
}
