package com.eren.muzik.ui

import com.eren.muzik.ui.tablet.TabletShape
import org.junit.Assert.assertEquals
import org.junit.Test

class TabletShapeTest {
    private fun of(width: Int, height: Int, tabletop: Boolean = false, book: Boolean = false) = TabletShape.of(width.toFloat(), height.toFloat(), tabletop, book)

    @Test
    fun `her ekran kendi duzenini alir`() {
        assertEquals("telefon", null, of(384, 832))
        assertEquals("yatay telefon", null, of(832, 384))
        assertEquals("kapalı katlanabilir", null, of(411, 960))
        assertEquals("kapaklı telefon masada", null, of(411, 960, tabletop = true))
        for ((width, height) in listOf(750 to 832, 832 to 750, 690 to 829, 851 to 882)) assertEquals("$width x $height", TabletShape.BOOK, of(width, height))
        assertEquals("yarı açık, dikey kıvrım", TabletShape.BOOK, of(750, 832, book = true))
        assertEquals("masada", TabletShape.TABLETOP, of(832, 750, tabletop = true))
        assertEquals("yatay tablet", TabletShape.WIDE, of(1280, 800))
        assertEquals("dik tablet", TabletShape.WIDE, of(800, 1280))
        assertEquals("dar tablet dik", TabletShape.PORTRAIT, of(600, 960))
        assertEquals("dar tablet yatay", TabletShape.WIDE, of(960, 600))
        assertEquals("üçe katlanan", TabletShape.WIDE, of(1100, 800))
    }
}
