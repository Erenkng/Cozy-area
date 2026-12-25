package com.eren.muzik.ui

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Test

class PageStacksTest {
    @Test fun `her sekme kendi sayfalarini tutar`() {
        val stacks = PageStacks()
        stacks[Tab.SEARCH] = listOf("c:artist/4", "l:deezer/album-7")
        stacks[Tab.HOME] = listOf("dj")
        assertEquals(listOf("c:artist/4", "l:deezer/album-7"), stacks[Tab.SEARCH])
        stacks[Tab.HOME] = emptyList()
        assertEquals(2, stacks[Tab.SEARCH].size)
        assertEquals(emptyList<String>(), stacks[Tab.LIBRARY])
    }

    @Test fun `ekran yeniden kurulunca sayfalar yerinde`() {
        val stacks = PageStacks(mapOf(Tab.SEARCH to listOf("y:PL 1", "m:gün"), Tab.HOME to listOf("dj")))
        val saved = with(PageStacks.Saver) { SaverScope { true }.save(stacks) }
        val back = PageStacks.Saver.restore(checkNotNull(saved))!!
        assertEquals(listOf("y:PL 1", "m:gün"), back[Tab.SEARCH])
        assertEquals(listOf("dj"), back[Tab.HOME])
    }
}
