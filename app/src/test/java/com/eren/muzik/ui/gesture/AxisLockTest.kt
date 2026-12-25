package com.eren.muzik.ui.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Sentetik parmak yolları: [degrees] yataydan sapma, adım adım 3'er piksel. */
class AxisLockTest {
    private fun path(degrees: Double, length: Int, lock: AxisLock = AxisLock(60f)): Axis? {
        val angle = Math.toRadians(degrees)
        var axis: Axis? = null
        repeat(length / 3) { axis = lock.add(-3 * cos(angle).toFloat(), 3 * sin(angle).toFloat()) }
        return axis
    }

    /** [Q37] */
    @Test
    fun `yataydan 20 derece sapan kaydirma yataydir`() {
        assertEquals(Axis.HORIZONTAL, path(20.0, 200))
        assertEquals(Axis.HORIZONTAL, path(-20.0, 200))
    }

    @Test
    fun `dikeyden 20 derece sapan kaydirma dikeydir`() {
        assertEquals(Axis.VERTICAL, path(70.0, 200))
        assertEquals(Axis.VERTICAL, path(-110.0, 200))
    }

    @Test
    fun `capraz hareket hicbir is yapmaz`() = assertNull(path(45.0, 200))

    @Test
    fun `esikten once karar yok`() = assertNull(path(0.0, 57))

    @Test
    fun `karar verildikten sonra yon degismez`() {
        val lock = AxisLock(60f)
        assertEquals(Axis.HORIZONTAL, path(5.0, 90, lock))
        assertEquals(Axis.HORIZONTAL, path(90.0, 900, lock))
    }
}

class SwipePagesTest {
    /** [Q09] */
    @Test
    fun `yuzde 20 cekilip birakilinca yerine doner`() {
        assertEquals(0, swipePages(-0.2f, 0f))
        assertEquals(0, swipePages(0.34f, 100f))
    }

    @Test
    fun `esik asilinca ya da firlatilinca degisir`() {
        assertEquals(1, swipePages(-0.35f, 0f))
        assertEquals(-1, swipePages(0.4f, 0f))
        assertEquals(1, swipePages(-0.1f, -900f))
        assertEquals(-1, swipePages(0.1f, 900f))
    }

    @Test
    fun `geri firlatmak vazgecmektir`() = assertEquals(0, swipePages(-0.6f, 900f))
}
