package com.eren.muzik.ui

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.tablet.CoverSpot
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverSpotTest {
    private val phone = DpSize(384.dp, 800.dp)
    private val open = DpSize(750.dp, 900.dp)

    @Test
    fun `eski yer yeni ekranda ortalanir`() {
        val mini = CoverSpot(DpOffset(42.dp, 700.dp), 46.dp)
        val moved = mini.movedTo(phone, open)
        assertEquals(225f, moved.center.x.value, 0.01f)
        assertEquals(787.5f, moved.center.y.value, 0.01f)
        assertEquals(46.dp, moved.side)
        val back = moved.movedTo(open, phone)
        assertEquals(42f, back.center.x.value, 0.01f)
        assertEquals(700f, back.center.y.value, 0.01f)
    }
}
