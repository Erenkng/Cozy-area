package com.eren.muzik.story

import com.eren.muzik.data.db.SongStoryDao
import com.eren.muzik.data.db.SongStoryEntity
import com.eren.muzik.net.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SongStoriesTest {
    private fun page(index: Int, title: String, extract: String, url: String = "https://tr.wikipedia.org/wiki/X$index") = """{"index":$index,"title":${Json.quote(title)},"extract":${Json.quote(extract)},"fullurl":${Json.quote(url)}}"""
    private fun answer(vararg pages: String) = Json.parse("""{"query":{"pages":[${pages.joinToString(",")}]}}""")
    private val text = "Gece Treni, Türk şarkıcı Ada Deniz'in 1998 tarihli Uzak adlı albümünden yayımlanan ilk teklisidir. Sözlerini M. Kaya yazmıştır. Şarkı on hafta listede kaldı."

    @Test
    fun `yalniz bu sarkinin maddesi alinir`() {
        val film = page(1, "Gece Treni", "Gece Treni, 1959 yapımı Polonya filmidir. Yönetmeni başkasıdır, konusu bir tren yolculuğudur.")
        val other = page(2, "Gece Treni (şarkı)", "Gece Treni, Başka Biri tarafından seslendirilen 2004 tarihli bir şarkıdır ve çok sevilmiştir.")
        val right = page(3, "Gece Treni (Ada Deniz şarkısı)", text)
        val story = WikiStorySource.pick(answer(film, other, right), "Gece Treni", "Ada Deniz")!!
        assertEquals("https://tr.wikipedia.org/wiki/X3", story.url)
        assertTrue(story.text.startsWith("Gece Treni, Türk şarkıcı") && story.text.endsWith("."))
        assertNull(WikiStorySource.pick(answer(film, other), "Gece Treni", "Ada Deniz"))
        assertNull("başka adla açılan madde", WikiStorySource.pick(answer(page(1, "Ada Deniz diskografisi", text)), "Gece Treni", "Ada Deniz"))
        assertNull("adres başka yere götürmez", WikiStorySource.pick(answer(page(1, "Gece Treni", text, "https://baska.example/")), "Gece Treni", "Ada Deniz"))
        assertNull(WikiStorySource.pick(Json.parse("{}"), "Gece Treni", "Ada Deniz"))
    }

    @Test
    fun `metin cumle ortasinda kesilmez`() {
        val short = WikiStorySource.shorten(text)!!
        assertEquals("kısaltma cümle sonu sayılmaz", text, short)
        val long = text + " " + "Uzun bir cümle daha gelir ve anlatmaya devam eder durur, bitmek bilmez, sürer gider, yine de sonunda bir yerde noktalanır ve biter."
        assertEquals(text, WikiStorySource.shorten(long))
        assertEquals("Gece Treni, Türk şarkıcı Ada Deniz'in 1998 tarihli Uzak adlı albümünden yayımlanan ilk teklisidir.", WikiStorySource.first(text))
        assertNull(WikiStorySource.shorten("Kısa."))
    }

    private class Dao : SongStoryDao {
        val rows = MutableStateFlow(emptyMap<Long, SongStoryEntity>())
        override fun observe(id: Long) = rows.map { it[id] }
        override suspend fun get(id: Long) = rows.value[id]
        override suspend fun save(story: SongStoryEntity) { rows.value += story.songId to story }
    }

    @Test
    fun `bir kez bakilir, kapaliyken ve internetsiz hic`() = runTest {
        var asked = 0
        var fails = false
        var wall = 1_000L
        val on = MutableStateFlow(false)
        var online = true
        val clock = object : com.eren.muzik.core.Clock {
            override fun wallMs() = wall
            override fun elapsedMs() = wall
        }
        val stories = SongStories(Dao(), { title, _ -> asked++; if (fails) throw IOException() else SongStory(text, "u").takeIf { title == "Var" } }, on, { online }, clock)
        stories.look(1, "Var", "A")
        on.value = true
        online = false
        stories.look(1, "Var", "A")
        stories.look(1, "Var", null)
        assertEquals(0, asked)
        online = true
        fails = true
        stories.look(1, "Var", "A")
        assertEquals("hata yok sayılmaz, sonra yeniden denenir", null, stories.known(1))
        fails = false
        repeat(3) { stories.look(1, "Var", "A") }
        assertEquals(2, asked)
        assertEquals(text, stories.known(1)!!.text)
        repeat(3) { stories.look(2, "Yok", "A") }
        assertEquals("olmayana her çalışta sorulmaz", 3, asked)
        wall += 91L * 24 * 60 * 60_000
        stories.look(2, "Yok", "A")
        assertEquals(4, asked)
        on.value = false
        assertNull(stories.known(1))
    }
}
