package com.eren.muzik.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    private val digest = "a".repeat(64)

    private fun json(tag: String = "v0.21.0", url: String = "https://github.com/kim/depo/releases/download/v0.21.0/muzik.apk", digest: String? = "sha256:${this.digest}", draft: Boolean = false) =
        """{"tag_name":"$tag","draft":$draft,"prerelease":false,"body":"Yenilikler","assets":[{"name":"not.txt"},{"name":"muzik.apk","size":104,"digest":${digest?.let { "\"$it\"" }},"browser_download_url":"$url"}]}"""

    @Test
    fun `surum okunur`() = assertEquals(
        Release("0.21.0", "https://github.com/kim/depo/releases/download/v0.21.0/muzik.apk", 104, digest, "Yenilikler"), Release.parse(json(), "kim/depo"),
    )

    @Test
    fun `parmak izi olmayan, taslak ya da baska yerden gelen dosya kurulmaz`() {
        assertNull(Release.parse(json(digest = null), "kim/depo"))
        assertNull(Release.parse(json(draft = true), "kim/depo"))
        assertNull(Release.parse(json(url = "https://github.com/baska/depo/releases/download/v0.21.0/muzik.apk"), "kim/depo"))
        assertNull(Release.parse(json(tag = "deneme"), "kim/depo"))
    }

    @Test
    fun `github adresi buyuk harfle verince de taninir`() {
        assertEquals("0.21.0", Release.parse(json(url = "https://github.com/Kim/Depo/releases/download/v0.21.0/muzik.apk"), "kim/depo")?.version)
    }

    @Test
    fun `surumler sayi olarak karsilastirilir`() {
        val release = Release.parse(json(), "kim/depo")!!
        assertTrue(release.isNewerThan("0.9.9"))
        assertTrue(release.isNewerThan("0.20"))
        assertFalse(release.isNewerThan("0.21.0"))
        assertFalse(release.isNewerThan("1.0.0"))
    }
}
