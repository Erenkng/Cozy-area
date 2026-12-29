package com.eren.muzik.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

class DjKnowTest {
    /** Salı, 08.30. */
    private val now = LocalDateTime.of(2026, 12, 29, 8, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val hour = 60 * 60 * 1000L
    private val day = 24 * hour
    private val songs = (1L..60L).map { DjSong(it, "Şarkı $it", "Sanatçı ${it % 6}", durationMs = 200_000, playCount = 2, year = if (it <= 30) 1994 else 2015) }
    private val next = DjSignal.KNOWN or DjSignal.NEXT

    private fun full(id: Long, at: Long, device: String? = null) = DjPlay(id, at, 200_000, true, DjSignal.KNOWN, device)
    private fun cut(id: Long, at: Long, ms: Long, signals: Int = next) = DjPlay(id, at, ms, false, signals)
    private fun know(plays: List<DjPlay>, feels: Map<Long, DjFeel> = emptyMap(), device: String? = null, sounds: DjSounds = DjSounds(emptyMap()), songs: List<DjSong> = this.songs) = DjKnow(songs, plays, now, ZoneOffset.UTC, feels, sounds, device = device)

    @Test
    fun `gecmenin anlami nerede gecildigine bagli`() {
        fun value(ms: Long, signals: Int = next) = cut(1, now, ms, signals).value(200_000)
        assertEquals(-1.0, value(5_000)!!, 1e-9)
        assertTrue(value(20_000)!! < value(60_000)!!)
        assertTrue(value(60_000)!! < 0 && value(150_000)!! > 0 && value(185_000)!! > 0.5)
        assertNull("başka liste açıldı, şarkıyla ilgisi yok", value(20_000, DjSignal.KNOWN))
        assertTrue(full(1, now).value(200_000)!! > 0.6)
        assertEquals("sarıp yeniden dinlemek en güçlüsü", 1.0, DjPlay(1, now, 200_000, true, DjSignal.KNOWN or DjSignal.REPLAYED).value(200_000)!!, 1e-9)
        assertTrue("eski satır eskisi gibi", cut(1, now, 10_000, 0).value(200_000)!! < 0 && cut(1, now, 60_000, 0).value(200_000)!! > 0)
    }

    @Test
    fun `cok sevilip sik gecilmeye baslayan dinlenir, sonra yeniden denenir`() {
        val loved = (1..8).map { full(1, now - (60 - it) * day) }
        assertTrue(1L !in know(loved).tired)
        assertTrue(1L !in know(loved + cut(1, now - 5 * day, 9_000)).tired)
        val bored = loved + cut(1, now - 6 * day, 9_000) + cut(1, now - 5 * day, 9_000)
        assertTrue(1L in know(bored).tired)
        assertTrue("üç hafta sonra yeniden", 1L !in know(bored.map { it.copy(startedAt = it.startedAt - 20 * day) }).tired)
        assertTrue("yine tutmazsa daha uzun", 1L in know(bored.map { it.copy(startedAt = it.startedAt - 20 * day) } + cut(1, now - 25 * day + 5 * hour, 9_000)).tired)
        assertTrue("hiç sevilmeyen bıkılmış sayılmaz", 2L !in know(listOf(cut(2, now - 2 * day, 9_000), cut(2, now - day, 9_000))).tired)
    }

    @Test
    fun `yan yana dinlenenler ve sirasi ogrenilir`() {
        // Beş akşam 1 → 2; 1 → 3 hep geçildi.
        val plays = (1..5).flatMap { listOf(full(1, now - it * day), full(2, now - it * day + 210_000)) } + (6..9).flatMap { listOf(full(1, now - it * day), cut(3, now - it * day + 210_000, 6_000)) } + full(9, now - 20 * day)
        val know = know(plays)
        assertTrue("${know.together(1, 2)}", know.together(1, 2) > 0.5)
        assertEquals(0.0, know.together(1, 9), 1e-9)
        assertTrue(know.follows(1, 2) > 0.4 && know.follows(1, 3) < -0.5)
        assertEquals(2L, know.companion(songs[0])!!.first.id)
    }

    @Test
    fun `salı sabahı ile cumartesi sabahı ayrılır`() {
        // İş günü sabahları Sanatçı 1, hafta sonu sabahları Sanatçı 2.
        val plays = (1..60).flatMap { back ->
            val at = now - back * day
            val weekend = java.time.Instant.ofEpochMilli(at).atZone(ZoneOffset.UTC).dayOfWeek.value >= 6
            listOf(full(if (weekend) 2 + 6 * (back % 5L) else 1 + 6 * (back % 5L), at), full(3 + 6 * (back % 5L), at + 12 * hour))
        }
        val know = know(plays)
        assertEquals("Sanatçı 1", know.habit!!.artist)
        assertTrue("${know.time(songs[0])} ${know.time(songs[1])} ${know.time(songs[2])}", know.time(songs[0]) > 0.4 && know.time(songs[1]) < 0.1 && know.time(songs[2]) < 0)
        val slots = know.portrait(DjGuess()).habits.associate { it.first to it.second.artist }
        assertEquals("Sanatçı 1", slots[DjPortrait.Slot.WORKDAY_MORNING])
        assertEquals("Sanatçı 3", slots[DjPortrait.Slot.WORKDAY_EVENING])
    }

    @Test
    fun `arabada baska, kulaklikta baska`() {
        val plays = (1..40).flatMap { listOf(full(1 + 6 * (it % 4L), now - it * day, "CAR"), full(2 + 6 * (it % 4L), now - it * day + 5 * hour, "BLUETOOTH|Kulaklık")) }
        assertTrue(know(plays, device = "CAR").let { it.place(songs[0]) > 0.3 && it.place(songs[1]) < 0 })
        assertTrue(know(plays, device = "BLUETOOTH|Kulaklık").let { it.place(songs[1]) > 0.3 && it.place(songs[0]) < 0 })
        assertEquals("tanımadığı aygıtta karışmaz", 0.0, know(plays, device = "WIRED|").place(songs[0]), 1e-9)
    }

    @Test
    fun `son haftalarin donemi fark edilir`() {
        val old = (22..120).map { full(31L + it % 25, now - it * day) }
        val new = (1..20).flatMap { listOf(full(1 + 6 * (it % 5L), now - it * day), full(1 + 6 * ((it + 2) % 5L), now - it * day + 6 * hour)) }
        val period = know(old + new).period
        assertEquals("Sanatçı 1" to 1990, period.artist to period.decade)
        assertEquals("az veriyle dönem uydurulmaz", DjPeriod(), know(new.take(6)).period)
    }

    @Test
    fun `bu gece gecilenin benzeri geriler, tutanin benzeri one gecer`() {
        val feels = songs.associate { it.id to DjFeel(if (it.id % 2 == 0L) 1.2 else -1.2) }
        val know = know(emptyList(), feels, songs = songs.map { it.copy(artist = "S${it.id}") })
        val tonight = listOf(2L to -1.0, 4L to -1.0, 5L to 0.7)
        assertTrue(know.tonight(songs[9], tonight) < -0.1)
        assertTrue(know.tonight(songs[10], tonight) > know.tonight(songs[9], tonight) + 0.3)
        assertEquals(0.0, know.tonight(songs[9], emptyList()), 1e-9)
    }

    @Test
    fun `hic dinlenmemis sarkinin sesi sevilenlere benziyorsa umut vardir`() {
        val random = Random(3)
        fun near(base: Float) = FloatArray(8) { base + random.nextFloat() * 0.3f }
        val sounds = DjSounds((1L..60L).associateWith { near(if (it % 2 == 0L) 1f else -1f) })
        val strangers = songs.map { it.copy(artist = null, year = null, playCount = 0) }
        val plays = (2L..40L step 2).map { full(it, now - it * day) }
        val know = know(plays, sounds = sounds, songs = strangers)
        assertTrue("${know.kin(strangers[49])} ${know.kin(strangers[50])}", know.kin(strangers[49]) > know.kin(strangers[50]) + 0.4)
        assertNull("ölçülmemiş şarkı benzetilmez", sounds.near(1, 999))
        assertEquals(1.0, sounds.near(1, 1)!!, 1e-6)
    }

    @Test
    fun `oturumun genelde ne kadar surdugu bilinir`() {
        // Her sabah 6 şarkı, yirmi dakika.
        val plays = (1..12).flatMap { back -> (0..5).map { full(1L + it, now - back * day + it * 200_000L) } }
        assertEquals(20, know(plays).usualMinutes)
        assertNull(know(plays.take(12)).usualMinutes)
    }

    @Test
    fun `nedenler yalniz bilinenleri soyler`() {
        val plays = (1..5).flatMap { listOf(full(1, now - it * day), full(2, now - it * day + 210_000)) } + full(3, now - 100 * day) + full(3, now - 101 * day)
        val brain = DjBrain(songs.map { if (it.id == 3L) it.copy(liked = true) else if (it.id == 50L) it.copy(playCount = 0) else it }, plays, now, ZoneOffset.UTC, 3)
        assertTrue(brain.why(2, 1, DjKind.NOW, DjFacts()).any { it.kind == DjWhy.Kind.AFTER && it.name == "Şarkı 1" })
        assertEquals(DjWhy(DjWhy.Kind.MISSED, number = 3), brain.why(3, null, DjKind.THROWBACK, DjFacts()).first())
        assertTrue(brain.why(50, null, DjKind.UNHEARD, DjFacts()).any { it.kind == DjWhy.Kind.UNHEARD })
        assertEquals(listOf(DjWhy(DjWhy.Kind.FOUND, "Duman")), brain.why(999, 1, DjKind.DISCOVER, DjFacts("Duman")))
        assertTrue(brain.why(3, null, null, null).size <= 3)
    }

    @Test
    fun `sozlerin konusu sayilarak bulunur, belirsizse bos kalir`() {
        val rain = "[00:10.00]Yağmur yağıyor camlara\n[00:14.00]Bulutlar indi yine\nBir kış daha geçti\nSokaklar bomboş\nElimde fincan\nRadyoda eski bir ses\nSaat üçü geçiyor\nKar başladı sonra"
        assertEquals(setOf(DjTopic.RAIN), DjTopics.of(rain))
        assertTrue(DjTopic.BREAKUP in DjTopics.of("Gittin ve bitti\nAyrılık böyle miydi\nBir masa iki sandalye\nKapı aralık kaldı\nTerk ettin bu evi\nSesim çıkmıyor\nPencere açık\nYol uzun"))
        assertTrue(DjTopics.of("La la la\nNa na na\nHey hey\nOh oh\nMasa üstünde bir kitap\nSandalye boş duruyor\nBardak dolu\nDuvar beyaz").isEmpty())
        assertTrue("nakarat bir kez sayılır", DjTopics.of(List(20) { "Yağmur yağmur" }.joinToString("\n")).isEmpty())
    }

    @Test
    fun `tahmin ogrenir, kaydedilir, bozuk kayit bastan baslar`() {
        // Bu dinleyici için yalnız saat önemli; sanatçı hiç.
        val random = Random(5)
        var guess = DjGuess()
        fun signs() = DjSigns(artist = random.nextDouble(-1.0, 1.0), time = random.nextDouble(-1.0, 1.0))
        repeat(900) { signs().let { guess = guess.learn(it, if (it.time > 0) 0.7 else -0.9) } }
        assertTrue(guess.of(DjSigns(time = 0.9, artist = -0.6)) > 0.6 && guess.of(DjSigns(time = -0.9, artist = 0.6)) < 0.45)
        val (right, all) = guess.score!!
        assertTrue("$right/$all", right >= all * 0.85)
        val back = DjGuess.restore(guess.save())
        assertEquals(guess.of(DjSigns(time = 0.5)), back.of(DjSigns(time = 0.5)), 0.01)
        assertEquals(DjGuess(), DjGuess.restore("bozuk"))
        assertEquals(DjGuess(), DjGuess.restore("1,2;50:50:50"))
        assertNull("az tahminle övünmez", DjGuess().learn(signs(), 0.7).score)
    }

    @Test
    fun `yaniltan dinleyicide bastaki agirliklara donulur`() {
        // Önce bir yönde öğretilir, sonra rastgele: öğrenilen baştakinden kötüleşirse dinlenmez.
        val random = Random(9)
        var guess = DjGuess()
        repeat(300) { guess = guess.learn(DjSigns(love = 0.8), -1.0) }
        repeat(60) { guess = guess.learn(DjSigns(love = random.nextDouble(0.2, 1.0)), 0.8) }
        assertTrue("${guess.of(DjSigns(love = 0.8))}", guess.of(DjSigns(love = 0.8)) > 0.6)
        assertFalse(DjGuess.PRIOR.isEmpty())
        assertNotNull(guess.score)
    }
}
