package com.eren.muzik.download

import com.eren.muzik.net.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LosslessTest {
    private val sha = "a".repeat(40)

    private fun file(name: String, title: String?, length: String, format: String = "Flac", source: String = "original", extra: String = "") =
        """{"name":${Json.quote(name)},"title":${Json.quote(title)},"format":"$format","length":"$length","size":"100","sha1":"$sha","source":"$source"$extra}"""

    private fun item(vararg files: String, about: String = """"collection":["netlabels"]""") =
        Json.parse("""{"metadata":{$about},"files":[${files.joinToString(",")}]}""")

    private fun pick(json: com.eren.muzik.net.JsonObject, title: String = "Gece Yolu", album: String? = null) =
        ArchiveLossless.pick("kayit-1", json, LosslessWanted(title, "Mavi Kedi", album, 200_000), "https://archive.org")?.url?.substringAfterLast('/')

    @Test
    fun `dogru sarkinin en iyi flaci secilir`() {
        assertEquals(
            "02%20Gece.flac",
            pick(item(file("a.mp3", "Gece Yolu", "200", "VBR MP3"), file("01.flac", "Gece Yolu", "199.5"), file("02 Gece.flac", "2 Gece Yolu", "03:21", "24bit Flac"), file("03.flac", "Başka", "200"))),
        )
        assertEquals("adı dosya adından", "Mavi%20Kedi%20-%20Gece%20Yolu.flac", pick(item(file("Mavi Kedi - Gece Yolu.flac", null, "200"))))
    }

    @Test
    fun `baska surum, baska sure ve cevrilmis dosya alinmaz`() {
        assertNull(pick(item(file("a.flac", "Gece Yolu (Live)", "200"))))
        assertNull(pick(item(file("a.flac", "Gece Yolu (Remix)", "200"))))
        assertNull(pick(item(file("a.flac", "Gece Yolu (Drumless Edition)", "200"))))
        assertEquals("a.flac", pick(item(file("a.flac", "Gece Yolu (feat. Ay)", "200"))))
        assertNull(pick(item(file("a.flac", "Gece Yolu", "204"))))
        assertNull(pick(item(file("a.flac", "Gece Yolu", "200", source = "derivative"))))
        assertNull(pick(item(file("a.flac", "Gece Yolu", "200", extra = ""","private":"true""""))))
    }

    @Test
    fun `izni belli olmayan kayit alinmaz`() {
        val song = file("a.flac", "Gece Yolu", "200")
        for (about in listOf(
            """"collection":["opensource_audio"]""", """"collection":["etree"]""", """"collection":["netlabels","stream_only"]""",
            // Herkesin yükleyebildiği yerde lisans etiketi kanıt değildir.
            """"licenseurl":"https://creativecommons.org/licenses/by/4.0/","collection":["opensource_audio","community"]""",
        )) assertNull(about, pick(item(song, about = about)))
        assertEquals("a.flac", pick(item(song, about = """"collection":"netlabels"""")))
        assertEquals("canlı isteniyorsa konser kaydı olur", "a.flac", pick(item(song, about = """"collection":["etree"]"""), album = "Canlı 2004"))
    }
}
