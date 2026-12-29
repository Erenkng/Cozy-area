package com.eren.muzik.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.eren.muzik.ui.collection.SeekPull
import org.junit.Assert.assertEquals
import org.junit.Test

class SeekPullTest {
    private fun SeekPull.drag(y: Float, by: NestedScrollSource = NestedScrollSource.UserInput) = onPostScroll(Offset.Zero, Offset(0f, y), by)

    @Test
    fun `az cekince kapanir, cok cekince acik kalir`() {
        assertEquals(0f, SeekPull(100f, null).apply { drag(50f) }.rest(0f), 0f)
        assertEquals(100f, SeekPull(100f, null).apply { drag(100f) }.rest(0f), 0f)
        assertEquals("yukarı savrulursa kapanır", 0f, SeekPull(100f, null).apply { drag(100f) }.rest(-2_000f), 0f)
    }

    @Test
    fun `savrulan liste ve kapali ayar acmaz`() {
        assertEquals(0f, SeekPull(100f, null).apply { drag(300f, NestedScrollSource.SideEffect) }.shown, 0f)
        assertEquals(0f, SeekPull(100f, null).apply { enabled = false; drag(300f) }.shown, 0f)
    }

    @Test
    fun `yukari kayinca once arama kapanir, yazarken kapanmaz`() {
        val pull = SeekPull(100f, null).apply { drag(500f) }
        assertEquals(100f, pull.shown, 0f)
        assertEquals("fazlası listeye kalır", -100f, pull.onPreScroll(Offset(0f, -160f), NestedScrollSource.UserInput).y, 0f)
        assertEquals(0f, pull.shown, 0f)
        val writing = SeekPull(100f, null, open = true)
        assertEquals(0f, writing.onPreScroll(Offset(0f, -160f), NestedScrollSource.UserInput).y, 0f)
        assertEquals(100f, writing.shown, 0f)
    }
}
