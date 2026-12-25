package com.eren.muzik.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarIdTest {
    @Test
    fun `kimlik yazilip okunur`() {
        for (id in listOf(CarId("ana"), CarId("liste|album|12", 7), CarId("liste|folder|Music/Eski: #1:2", 40), CarId("ara|a:b"))) assertEquals(id, CarId.restore(id.save()))
    }

    @Test
    fun `baska kimlik taninmaz`() {
        assertNull("sıranın öğesi", CarId.restore("42"))
        assertNull(CarId.restore(""))
        assertNull(CarId.restore("oto:ana"))
        assertNull(CarId.restore("oto:x:ana"))
    }
}
