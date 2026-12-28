package com.eren.muzik.ui.tablet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StageShapeTest {
    private fun shape(width: Int, height: Int, tabletop: Boolean = false, upright: Boolean = false) = TabletShape.of(width.toFloat(), height.toFloat(), tabletop, book = false, upright)

    @Test
    fun `genis acilan katlanabilir kivrimdan bolunur, ayni olcudeki tablet bolunmez`() {
        assertEquals(TabletShape.BOOK, shape(1024, 768, upright = true))
        assertEquals(TabletShape.BOOK, shape(816, 616, upright = true))
        assertEquals(TabletShape.WIDE, shape(1024, 768))
        assertEquals("kareye yakın olan bildirilmese de", TabletShape.BOOK, shape(750, 832))
        assertNull("yan çevrilmiş kapaklı telefon", shape(915, 412, upright = true))
    }

    @Test
    fun `masada kapak vardir, duz acikken yerini soz alir`() {
        assertEquals(TabletShape.TABLETOP, shape(616, 816, tabletop = true))
        assertEquals(StageView.COVER, StageView.shown(StageView.COVER, TabletShape.TABLETOP))
        assertEquals(StageView.LYRICS, StageView.shown(StageView.COVER, TabletShape.BOOK))
        assertEquals(StageView.QUEUE, StageView.shown(StageView.QUEUE, TabletShape.BOOK))
    }
}
