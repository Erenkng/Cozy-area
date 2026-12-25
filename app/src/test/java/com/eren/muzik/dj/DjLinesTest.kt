package com.eren.muzik.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Sözler elle yazılıyor: yer tutucusu yanlış bir söz DJ konuşurken uygulamayı düşürür. */
class DjLinesTest {
    private val arrays: Map<String, List<String>> = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/strings.xml")).getElementsByTagName("string-array").let { nodes ->
        (0 until nodes.length).map { nodes.item(it) as Element }.filter { it.getAttribute("name").startsWith("dj_") }.associate { array ->
            array.getAttribute("name") to array.getElementsByTagName("item").let { items -> (0 until items.length).map { items.item(it).textContent } }
        }
    }

    @Test
    fun `her soz elindeki bilgiyle kurulur`() {
        val args = mapOf(
            "dj_now" to arrayOf<Any>("Mavi Kedi"), "dj_repeat" to arrayOf<Any>("Gece Treni", 7), "dj_throwback" to arrayOf<Any>("Mavi Kedi", 3), "dj_artist" to arrayOf<Any>("Mavi Kedi"), "dj_decade" to arrayOf<Any>(1990),
            "dj_discover" to arrayOf<Any>("Mavi Kedi"), "dj_release" to arrayOf<Any>("Mavi Kedi"), "dj_request" to arrayOf<Any>("Mavi Kedi"), "dj_about_place" to arrayOf<Any>("Mavi Kedi", 1994, "İzmir"), "dj_about_year" to arrayOf<Any>("Mavi Kedi", 1994),
        )
        assertEquals(21, arrays.size)
        for ((name, lines) in arrays) {
            assertTrue("$name: ${lines.size}", lines.size >= 3)
            assertEquals("$name yineleniyor", lines.size, lines.toSet().size)
            for (line in lines) {
                val said = String.format(java.util.Locale.forLanguageTag("tr"), line, *args[name].orEmpty())
                assertTrue("$name: $said", '%' !in said && said.length <= 130 && said.last() in ".?")
            }
        }
    }
}
