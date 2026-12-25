package com.eren.muzik.ui

import com.eren.muzik.R
import com.eren.muzik.ui.home.greeting
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test
    fun `selam saate uyar`() {
        assertEquals(R.string.good_night, greeting(4))
        assertEquals(R.string.good_morning, greeting(5))
        assertEquals(R.string.good_day, greeting(11))
        assertEquals(R.string.good_evening, greeting(18))
        assertEquals(R.string.good_night, greeting(23))
    }
}
