package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EngineUnpackerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root get() = File(folder.root, "motor")

    private fun archive(name: String, vararg files: Pair<String, String>, shebang: String = "#!/usr/bin/env python3\n"): File {
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { out ->
            files.forEach { (path, text) ->
                out.putNextEntry(ZipEntry(path))
                out.write(text.toByteArray())
            }
        }
        return File(folder.root, name).apply { writeBytes(shebang.toByteArray() + zip.toByteArray()) }
    }

    @Test
    fun `basinda python satiri olan zip acilir`() {
        val dir = EngineUnpacker(root).unpack(archive("a", "__main__.py" to "ana", "yt_dlp/version.py" to "1"))
        assertEquals("ana", File(dir, "__main__.py").readText())
        assertEquals("1", File(dir, "yt_dlp/version.py").readText())
    }

    @Test
    fun `duz zip de acilir`() {
        val dir = EngineUnpacker(root).unpack(archive("a", "x.py" to "1", shebang = ""))
        assertTrue(File(dir, "x.py").isFile)
    }

    @Test
    fun `ayni arsiv yeniden acilmaz ki derlenmis dosyalar kalsin`() {
        val zip = archive("a", "x.py" to "1")
        val dir = EngineUnpacker(root).unpack(zip)
        File(dir, "x.pyc").writeText("derlenmiş")
        assertEquals(dir, EngineUnpacker(root).unpack(zip))
        assertTrue(File(dir, "x.pyc").isFile)
    }

    @Test
    fun `yeni surum acilinca eskisi silinir`() {
        EngineUnpacker(root).unpack(archive("a", "x.py" to "1"))
        val new = EngineUnpacker(root).unpack(archive("b", "x.py" to "daha uzun bir içerik"))
        assertEquals(listOf(new), root.listFiles()?.toList())
    }

    @Test
    fun `bozuk arsiv ve klasor disina cikan yol reddedilir`() {
        val broken = File(folder.root, "bozuk").apply { writeText("#! zip değil\nxx") }
        assertThrows(IOException::class.java) { EngineUnpacker(root).unpack(broken) }
        val escaping = archive("c", "../../kacak.py" to "1")
        assertThrows(IOException::class.java) { EngineUnpacker(root).unpack(escaping) }
    }
}
