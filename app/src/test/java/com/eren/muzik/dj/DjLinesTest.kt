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
            "dj_back" to arrayOf<Any>(5), "dj_restless" to arrayOf<Any>(4), "dj_streak" to arrayOf<Any>(8), "dj_set_on" to arrayOf<Any>(24), "dj_story" to arrayOf<Any>("Bir şarkıdır."), "dj_journey" to arrayOf<Any>("Gece Treni"), "dj_journey_on" to arrayOf<Any>("Gece Treni"), "dj_journey_near" to arrayOf<Any>("Gece Treni"), "dj_habit" to arrayOf<Any>("Mavi Kedi"), "dj_period" to arrayOf<Any>("Mavi Kedi"),
        )
        assertEquals(45, arrays.size)
        assertTrue("toplam ${arrays.values.sumOf { it.size }}", arrays.values.sumOf { it.size } >= 2_000)
        assertEquals("başka kümede yinelenen", emptyList<String>(), arrays.values.flatten().groupBy { it }.filterValues { it.size > 1 }.keys.toList())
        for ((name, lines) in arrays) {
            assertTrue("$name: ${lines.size}", lines.size >= 15)
            assertEquals("$name yineleniyor", lines.size, lines.toSet().size)
            for (line in lines) {
                val said = String.format(java.util.Locale.forLanguageTag("tr"), line, *args[name].orEmpty())
                assertTrue("$name: $said", '%' !in said && said.length <= 130 && said.last() in ".?")
            }
        }
    }

    @Test
    fun `soylenen kumesi bitene kadar yinelenmez kapanip acilinca da`() {
        val file = File.createTempFile("dj-soz", ".txt").apply { delete() }
        val first = SaidLines(file, kotlin.random.Random(1))
        val said = List(30) { first.next("now", 50) }
        // Uygulama yeniden açıldı.
        val second = SaidLines(file, kotlin.random.Random(2))
        val rest = List(20) { second.next("now", 50) }
        assertEquals((0 until 50).toSet(), (said + rest).toSet())
        // Baştan başlarken son söylenenler hemen gelmez.
        assertTrue(second.next("now", 50) !in rest.takeLast(5))
        assertEquals(0, second.next("tek", 1))
        assertEquals(0, second.next("tek", 1))
        file.delete()
    }
}
