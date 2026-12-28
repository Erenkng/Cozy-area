package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test

class DeviceBookTest {
    private val phone = SoundDevice("", SoundDevice.Kind.PHONE)
    private val buds = SoundDevice("Buds", SoundDevice.Kind.BLUETOOTH)
    private val car = SoundDevice("Araba", SoundDevice.Kind.BLUETOOTH)
    private val bass = SoundTuning(true, SoundPreset.BASS.gains)
    private val vocal = SoundTuning(true, SoundPreset.VOCAL.gains)
    private val flat = SoundTuning()
    private val none = HearingProfile()
    private fun tested(name: String) = HearingProfile(true, 75, List(7) { -60.0 }, List(7) { -55.0 }, name, 3)

    @Test
    fun `her aygit kendi sesine doner`() {
        var (book, now) = DeviceBook().move(phone, bass, none, 1)
        assertEquals(bass, now.sound)
        // Yeni kulaklık o anki sesle başlar.
        book.move(buds, bass, none, 2).let { book = it.first; now = it.second }
        assertEquals(bass, now.sound)
        // Kulaklıkta ayar değişti, test yapıldı; sonra kulaklık çıktı.
        book.move(phone, vocal, tested("Buds"), 3).let { book = it.first; now = it.second }
        assertEquals(bass, now.sound)
        assertFalse(now.hearing.tested)
        book.move(buds, bass, none, 4).let { book = it.first; now = it.second }
        assertEquals(vocal, now.sound)
        assertTrue(now.hearing.tested)
        assertEquals(listOf(buds, phone), book.sounds.map { it.device })
    }

    @Test
    fun `kulak testi yeni kulakliga tasinmaz`() {
        val (book, _) = DeviceBook().move(buds, vocal, tested("Buds"), 1)
        val (_, now) = book.move(car, vocal, tested("Buds"), 2)
        assertEquals(vocal, now.sound)
        assertFalse(now.hearing.tested)
    }

    @Test
    fun `eski surumden kalan test kendi kulakligina yazilir`() {
        // Güncelleme sonrası uygulama hoparlörde açıldı; test Buds ile yapılmıştı.
        val (book, now) = DeviceBook().move(phone, bass, tested("Buds"), 5)
        assertFalse(now.hearing.tested)
        val (_, later) = book.move(buds, bass, none, 6)
        assertTrue(later.hearing.tested)
        assertTrue(DeviceBook().move(buds, bass, tested("Buds"), 5).second.hearing.tested)
    }

    @Test
    fun `ayni aygitta kalinca ayarlar degismez`() {
        val (book, _) = DeviceBook().move(buds, flat, none, 1)
        val (after, now) = book.move(buds, bass, tested("Buds"), 2)
        assertEquals(bass, now.sound)
        assertTrue(now.hearing.tested)
        assertEquals(1, after.sounds.size)
    }

    @Test
    fun `unutulan silinir, takili olan silinmez, cok eskiler dusar`() {
        var book = DeviceBook().move(phone, flat, none, 1).first
        book = book.move(buds, flat, none, 2).first
        assertEquals(book, book.forget(buds.key))
        assertNull(book.forget(phone.key).find(phone.key))
        repeat(40) { i -> book = book.move(SoundDevice("K$i", SoundDevice.Kind.WIRED), flat, none, 10L + i).first }
        assertEquals(DeviceBook.MOST, book.sounds.size)
        assertEquals("WIRED|K39", book.current)
    }

    @Test
    fun `kulak testi sonucu silinir, ekolayzir kalir`() {
        var book = DeviceBook().move(buds, vocal, tested("Buds"), 1).first
        // Taşınırken verilen, o ana dek çalan aygıtın sesidir.
        book = book.move(car, vocal, tested("Buds"), 2).first
        book = book.move(phone, bass, tested("Araba"), 3).first
        assertEquals(2, book.sounds.count { it.hearing.tested })
        val one = book.clearHearing(buds.key)
        assertFalse(one.find(buds.key)!!.hearing.tested)
        assertEquals(vocal, one.find(buds.key)!!.sound)
        assertTrue(one.find(car.key)!!.hearing.tested)
        assertTrue(book.clearHearing(null).sounds.none { it.hearing.tested })
        // Silinen, kulaklık yeniden takılınca geri gelmez.
        assertFalse(one.move(buds, bass, none, 4).second.hearing.tested)
    }

    @Test
    fun `ayar yazilinca yeniden tasinmaz, yalniz aygit ya da anahtar degisince`() = runBlocking {
        val on = MutableSharedFlow<Boolean>(replay = 1)
        val device = MutableStateFlow<SoundDevice?>(null)
        val moved = mutableListOf<SoundDevice>()
        val job = launch(Dispatchers.Unconfined) { DeviceSounds.moves(device, on).collect(moved::add) }
        on.emit(true)
        device.value = buds
        // DataStore her yazmada aynı değeri yeniden verir.
        repeat(20) { on.emit(true); yield() }
        yield()
        assertEquals(listOf(buds), moved)
        on.emit(false); yield(); yield()
        on.emit(true); yield(); yield()
        device.value = car; yield(); yield()
        assertEquals(listOf(buds, buds, car), moved)
        job.cancel()
    }

    @Test
    fun `yazilir ve okunur, bozuk satir atlanir`() {
        val odd = SoundDevice("Mutfak; hoparlör|2", SoundDevice.Kind.OTHER)
        var book = DeviceBook().move(odd, bass, tested("Mutfak; hoparlör|2"), 7).first
        book = book.move(buds, vocal, none, 8).first
        assertEquals(book, DeviceBook.restore(book.save()))
        assertEquals(DeviceBook(), DeviceBook.restore(null))
        assertEquals(1, DeviceBook.restore("BLUETOOTH|Buds\nbozuk\n" + book.save().lines()[1]).sounds.size)
    }
}
