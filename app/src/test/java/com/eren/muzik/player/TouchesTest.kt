package com.eren.muzik.player

import com.eren.muzik.core.Clock
import com.eren.muzik.core.clockAfter
import com.eren.muzik.core.listAsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class TouchesTest {
    private var time = 0L

    @Test
    fun `kulaklik cabuk geri takilirsa surer, kullanici durdurduysa surmez`() {
        val plug = Unplugged { time }
        assertFalse("hiç çıkmadı", plug.returned())
        plug.paused()
        time += 60_000
        assertTrue(plug.returned())
        assertFalse("bir kez", plug.returned())
        plug.paused()
        time += Unplugged.KEEPS_MS
        assertFalse("çok geç", plug.returned())
        plug.paused()
        plug.forget()
        assertFalse(plug.returned())
    }

    @Test
    fun `sayili sarki bitince durur, elle gecilen sayilmaz`() {
        val timer = SleepTimer(object : Clock { override fun wallMs() = time; override fun elapsedMs() = time })
        timer.afterSongs(3)
        assertEquals(SleepPlan.AfterSongs(3), timer.plan.value)
        assertNull(timer.remainingMs())
        assertEquals(1f, timer.volume())
        timer.songEnded()
        assertEquals(SleepPlan.AfterSongs(2), timer.plan.value)
        timer.songEnded()
        assertEquals("sonuncusu çalıyor", SleepPlan.EndOfSong, timer.plan.value)
        timer.afterSongs(1)
        assertEquals(SleepPlan.EndOfSong, timer.plan.value)
        timer.start(20)
        timer.songEnded()
        assertTrue("süre sayacına karışmaz", timer.plan.value is SleepPlan.At)
    }

    @Test
    fun `saat ve paylasilan yazi`() {
        assertEquals("00:10", clockAfter(20 * 60_000, 85_800_000, ZoneId.of("UTC")))
        assertEquals("Yol\n\n1. Sis – Ayaz\n2. Kıyıda", listAsText("Yol", listOf("Sis" to "Ayaz", "Kıyıda" to null)))
    }
}
