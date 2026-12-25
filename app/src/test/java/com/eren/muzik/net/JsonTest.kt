package com.eren.muzik.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonTest {
    @Test
    fun `degerler okunur, olmayan ya da baska turden alan null doner`() {
        val json = Json.parse(""" {"a":"Çay \"sıcak\" \u0131\n","n":-1.5e2,"t":true,"yok":null,"l":[{"x":1},2,[]],"o":{}} """)
        assertEquals("Çay \"sıcak\" ı\n", json.text("a"))
        assertEquals(-150, json.int("n"))
        assertNull(json.text("n"))
        assertNull(json.text("yok"))
        assertNull(json.obj("l"))
        assertEquals(listOf(1), json.objects("l").map { it.int("x") })
        assertEquals(3, json.list("l").size)
    }

    @Test
    fun `bozuk metin hata verir, icerigini sizdirmaz`() {
        listOf("", "{", "[1]", "{\"a\":}", "{\"a\":1,}", "{\"a\":\"gizli", "{\"a\":1} x", "<html>gizli</html>", "{\"a\":\"\\u12\"}", "[".repeat(5000)).forEach {
            val error = assertThrows(it.take(20), JsonException::class.java) { Json.parse(it) }
            assertEquals(false, error.message.orEmpty().contains("gizli"))
        }
    }
}
