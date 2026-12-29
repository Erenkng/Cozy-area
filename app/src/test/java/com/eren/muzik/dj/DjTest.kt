package com.eren.muzik.dj

import com.eren.muzik.core.Clock
import com.eren.muzik.player.DJ
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.QueueEngine
import com.eren.muzik.player.QueueSong
import com.eren.muzik.player.QueueState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class DjTest {
    private class Deck : DjDeck {
        override val queue = MutableStateFlow(QueueState())
        val engine = QueueEngine()
        override fun start(songs: List<Long>) { queue.value = engine.playList(queue.value, songs.map { QueueSong(it, null) }, songs[0], DJ, shuffle = false) }
        override fun extend(songs: List<Long>, now: Boolean) {
            val before = queue.value.items.maxOf { it.id }
            val next = engine.extend(queue.value, songs, replace = now)
            queue.value = if (now) engine.setCurrent(next, next.items.first { it.id > before }.id) else next
        }
        override fun swap(songs: List<Long>) { queue.value = engine.extend(queue.value, songs, replace = true) }
        fun next() { queue.value = queue.value.let { it.copy(currentIndex = it.currentIndex + 1) } }
        val song get() = queue.value.current!!.songId
    }

    private class Prefs : DjPrefs {
        override val djVoice = MutableStateFlow(true)
        override val djTaste = MutableStateFlow(DjTaste.BALANCED)
        override val djRest = MutableStateFlow(3)
        override val djMemory = MutableStateFlow(DjMemory())
        override val djBlend = MutableStateFlow(DjBlend())
        override val djGuess = MutableStateFlow(DjGuess())
        override suspend fun setDjGuess(guess: DjGuess) { djGuess.value = guess }
        override suspend fun setDjBlend(blend: DjBlend) { djBlend.value = blend }
        override suspend fun setDjMemory(memory: DjMemory) { djMemory.value = memory }
    }

    private class Voice : DjSpeaker {
        val said = ArrayList<String>()
        override val word = MutableStateFlow(0)
        override suspend fun ready() = true
        override suspend fun say(text: String) { said += text; delay(3_000) }
    }

    private class Source(private val songs: List<DjSong>, var online: Boolean = false, var slow: Long = 0, var stubborn: Boolean = false) : DjSource {
        var asked: DjAsk? = null
        override suspend fun brain(ask: DjAsk) = DjBrain(songs, emptyList(), 0, ZoneOffset.UTC, ask.restDays, Random(4), ask.blend, feels, guess = ask.guess, tonight = ask.tonight, rules = ask.rules, guest = ask.guest).also { asked = ask }
        var feels = emptyMap<Long, DjFeel>()
        fun song(id: Long) = songs.first { it.id == id }
        override suspend fun online() = online
        override suspend fun feeling(blend: DjBlend, heard: Set<String>) = DjBlock(DjKind.REQUEST, listOf(701, 702, 703, 704))
        override suspend fun discover(kind: DjKind, artists: List<String>, heard: Set<String>): DjBlock? { if (stubborn) withContext(NonCancellable) { delay(slow) } else delay(slow); return DjBlock(kind, listOf(901, 902, 903, 904), DjFacts("Duman")) }
        override suspend fun search(text: String, heard: Set<String>): DjBlock? { delay(slow); return if (online && text != "yok") DjBlock(DjKind.REQUEST, listOf(801, 802, 803, 804), DjFacts(text)) else null }
        override suspend fun about(artist: String) = 1999 to "Ankara"
    }

    private val songs = (1L..40L).map { DjSong(it, "Şarkı $it", "Sanatçı ${it % 8}", liked = it % 2 == 0L, year = 1995) }

    private val steps = MutableStateFlow<Int?>(null)
    private var slept = 0
    private var flows = false

    private class Rig(val dj: Dj, val deck: Deck, val prefs: Prefs, val voice: Voice, val source: Source, val settled: IntArray)

    private fun TestScope.set(songs: List<DjSong> = this@DjTest.songs): Rig {
        val deck = Deck(); val prefs = Prefs(); val voice = Voice(); val source = Source(songs); val settled = IntArray(1)
        val scope = this
        val clock = object : Clock {
            override fun wallMs() = 1_000L
            override fun elapsedMs() = scope.currentTime
        }
        val dj = Dj(source, prefs, deck, voice, { block, cue -> "${block.kind}${if (cue.apology) "!" else ""}" to "başlık" }, MutableStateFlow(true), clock, steps = steps, flowed = { flows }, sleep = { slept = it }) { settled[0]++ }
        backgroundScope.launch { dj.watch() }
        runCurrent()
        return Rig(dj, deck, prefs, voice, source, settled)
    }

    private fun long() = (1L..60L).map { DjSong(it, "Şarkı $it", "Sanatçı $it", durationMs = 180_000L + it % 7 * 12_000, liked = it % 3 == 0L, playCount = 2) }
    private fun TestScope.play(set: Rig, ms: Long? = null) {
        val song = set.source.song(set.deck.song)
        advanceTimeBy(ms ?: song.durationMs)
        set.deck.next()
        runCurrent()
    }

    @Test
    fun `sureli set vaktinde biter`() = runTest {
        val set = set(long())
        set.dj.build(DjSet(DjSet.Kind.TIMED, 45))
        runCurrent()
        val from = currentTime
        assertEquals(45 * 60_000L, set.dj.state.value.setLength)
        var songs = 0
        while (songs++ < 40) {
            val queue = set.deck.queue.value
            if (queue.currentIndex == queue.items.lastIndex) break
            play(set)
        }
        val whole = currentTime - from + set.source.song(set.deck.song).durationMs
        assertTrue("$whole", whole in 43 * 60_000L..47 * 60_000L)
        assertTrue("kapanış söylendi", set.dj.state.value.line!!.startsWith("SET"))
    }

    @Test
    fun `sette sarki gecilince sure yeniden hesaplanir`() = runTest {
        val set = set(long())
        set.dj.build(DjSet(DjSet.Kind.TIMED, 30))
        runCurrent()
        val from = currentTime
        var songs = 0
        while (songs++ < 60) {
            val queue = set.deck.queue.value
            if (queue.currentIndex == queue.items.lastIndex) break
            play(set, if (songs % 2 == 0) 8_000 else null)
        }
        val whole = currentTime - from + set.source.song(set.deck.song).durationMs
        assertTrue("$whole", whole in 27 * 60_000L..33 * 60_000L)
    }

    @Test
    fun `yolculuk istenen sarkiyla biter`() = runTest {
        val set = set(long())
        set.dj.build(DjSet(DjSet.Kind.JOURNEY, goal = 42))
        runCurrent()
        var songs = 0
        while (songs++ < 20 && set.deck.song != 42L) play(set, if (songs == 2) 9_000 else null)
        assertEquals(42L, set.deck.song)
        assertEquals("arkasından şarkı gelmez", set.deck.queue.value.items.lastIndex, set.deck.queue.value.currentIndex)
    }

    @Test
    fun `nakarat seti kisa bolumlerle vaktinde biter, zevki bozmaz`() = runTest {
        val set = set(long())
        set.dj.build(DjSet(DjSet.Kind.HOOKS, 10))
        runCurrent()
        val from = currentTime
        val heard = HashSet<Long>()
        while (heard.size < 40) {
            heard += set.deck.song
            val queue = set.deck.queue.value
            if (queue.currentIndex == queue.items.lastIndex) break
            play(set, DjSet.HOOK_MS)
        }
        val whole = currentTime - from + DjSet.HOOK_MS
        assertTrue("$whole", whole in 9 * 60_000L..11 * 60_000L)
        assertTrue("${heard.size}", heard.size in 11..14)
        assertEquals("yalnız nakaratı duyulan şarkıdan tahmin öğrenmez", DjGuess(), set.prefs.djGuess.value)
    }

    @Test
    fun `konugun zevki beyne ulasir, bitince unutulur`() = runTest {
        val set = set(long())
        set.dj.welcome(mapOf("Sanatçı 5" to 100))
        set.dj.start()
        runCurrent()
        assertEquals(mapOf("Sanatçı 5" to 100), set.source.asked!!.guest)
        val playing = set.deck.song
        set.dj.welcome(emptyMap())
        assertEquals("çalan kesilmez", playing, set.deck.song)
        repeat(5) { play(set) }
        assertTrue(set.source.asked!!.guest.isEmpty())
    }

    @Test
    fun `erken birakilan sarki gecilmis sayilmaz, sure yine tutar`() = runTest {
        // DJ her şarkıyı üç dakika yirmi saniyenin iki dakika onunda bırakıyor.
        val set = set((1L..60L).map { DjSong(it, "Şarkı $it", "Sanatçı $it", durationMs = 200_000, leaveMs = 130_000, liked = it % 3 == 0L, playCount = 2) })
        flows = true
        set.dj.build(DjSet(DjSet.Kind.TIMED, 45))
        runCurrent()
        val from = currentTime
        val heard = LinkedHashSet<Long>()
        while (heard.size < 50) {
            heard += set.deck.song
            val queue = set.deck.queue.value
            if (queue.currentIndex == queue.items.lastIndex) break
            play(set, 130_000)
        }
        val whole = currentTime - from + 200_000
        assertTrue("$whole", whole in 42 * 60_000L..48 * 60_000L)
        assertEquals("hiçbiri geçilmiş sayılmadı", heard.toList(), set.dj.setlist())
    }

    @Test
    fun `uykuya inerken konusmaz ve ses erir`() = runTest {
        val set = set(long())
        set.dj.build(DjSet.sleep(30))
        advanceTimeBy(20_000)
        assertEquals(30, slept)
        assertTrue(set.voice.said.isEmpty())
    }

    @Test
    fun `adim degisince siradakiler degisir`() = runTest {
        val set = set(long())
        set.source.feels = (1L..60L).associateWith { DjFeel(0.0, bpm = if (it % 2 == 0L) 150.0 else 180.0) }
        steps.value = 150
        set.dj.build(DjSet(DjSet.Kind.RUN, pace = 150))
        runCurrent()
        assertTrue(set.deck.queue.value.items.all { it.songId % 2 == 0L })
        val playing = set.deck.song
        steps.value = 180
        advanceTimeBy(20_000)
        assertEquals("çalan kesilmez", playing, set.deck.song)
        val waiting = set.deck.queue.value.let { it.items.drop(it.currentIndex + 1) }
        assertTrue("$waiting", waiting.isNotEmpty() && waiting.all { it.songId % 2 == 1L })
    }

    @Test
    fun `oturumun kurali konur, dar kural geri cevrilir`() = runTest {
        val set = set(long())
        set.source.feels = (1L..60L).associateWith { DjFeel(if (it <= 30) -1.0 else 1.0) }
        set.dj.start()
        runCurrent()
        set.dj.ask("bu gece yavaş şarkı yok")
        runCurrent()
        assertEquals(DjOrder(least = -0.2), set.dj.state.value.rules)
        assertTrue(set.deck.queue.value.let { it.items.drop(it.currentIndex) }.all { it.songId > 30 })
        set.dj.ask("Sanatçı 40 dışında")
        runCurrent()
        set.dj.rule(DjOrder(artist = "Sanatçı 40"))
        runCurrent()
        assertEquals(DjProblem.NARROW, set.dj.state.value.problem)
        assertEquals(DjOrder(least = -0.2), set.dj.state.value.rules.copy(without = emptySet()))
        set.dj.start()
        runCurrent()
        assertTrue("yeni oturumda kural kalmaz", set.dj.state.value.rules.empty)
    }

    @Test
    fun `set saklanirken gecilenler alinmaz`() = runTest {
        val set = set(long())
        set.dj.start()
        runCurrent()
        val first = set.deck.song
        play(set)
        val skipped = set.deck.song
        play(set, 5_000)
        val kept = set.dj.setlist()
        assertTrue(first in kept && skipped !in kept && kept.last() == set.deck.song)
    }

    @Test
    fun `gecilen sarkidan sonra bolumun kalani yeniden tartilir, tahmin sinanir`() = runTest {
        // Tekler hareketli, çiftler sakin; hareketli geçilince kalan hareketliler değişmeli.
        val set = set((1L..40L).map { DjSong(it, "Şarkı $it", "Sanatçı $it", durationMs = 200_000, liked = true, playCount = 3) })
        set.source.feels = (1L..40L).associateWith { DjFeel(if (it % 2 == 1L) 1.5 else -1.5) }
        set.prefs.djBlend.value = DjBlend()
        set.dj.start()
        runCurrent()
        var swapped = false
        // İlk çalan hangi havadaysa o havadakiler geçilir.
        val tired = set.deck.song % 2
        repeat(6) {
            val before = set.deck.queue.value.items.map { it.songId }
            val lively = set.deck.song % 2 == tired
            advanceTimeBy(if (lively) 5_000L else 199_000L)
            set.deck.next()
            runCurrent()
            if (lively && set.deck.queue.value.items.map { it.songId } != before) swapped = true
        }
        assertTrue(swapped)
        assertTrue("her biten şarkıda tahmin sınandı", set.prefs.djGuess.value != DjGuess())
        assertTrue("neden sorulunca cevap var", set.dj.why(set.deck.song).isNotEmpty())
        assertTrue("DJ'in seçmediği şarkının nedeni yok", set.dj.why(9_999).isEmpty())
    }

    @Test
    fun `denenen yeni sarki tutmazsa ikincisi beklenmez`() = runTest {
        val set = set()
        set.source.online = true
        set.prefs.djTaste.value = DjTaste.NEW
        set.dj.start()
        runCurrent()
        var tries = 0
        while (set.dj.state.value.line != "DISCOVER" && tries++ < 40) { set.dj.change(); runCurrent() }
        assertEquals("DISCOVER", set.dj.state.value.line)
        advanceTimeBy(4_000)
        set.deck.next()
        runCurrent()
        assertTrue(set.dj.state.value.line!!, !set.dj.state.value.line!!.startsWith("DISCOVER"))
    }

    @Test
    fun `bolum bitmeden siradaki eklenir ve sarki tekrar etmez`() = runTest {
        val set = set()
        set.dj.start()
        runCurrent()
        val heard = ArrayList<Long>()
        repeat(20) {
            heard += set.deck.song
            advanceTimeBy(200_000)
            assertTrue("sırada hep şarkı var", set.deck.queue.value.let { it.currentIndex < it.items.lastIndex })
            set.deck.next()
            runCurrent()
        }
        assertEquals(20, heard.distinct().size)
        assertEquals("her bölümde bir söz", 5, set.voice.said.size.coerceAtMost(5))
        assertTrue(set.voice.said.none { '!' in it })
        assertTrue(set.settled[0] >= 4)
    }

    @Test
    fun `bolum basinda konusur, sarki gecilince susar`() = runTest {
        val set = set()
        set.dj.start()
        runCurrent()
        assertNotNull(set.dj.state.value.line)
        advanceTimeBy(2_000)
        assertTrue(set.dj.talking.value)
        set.deck.next()
        runCurrent()
        assertFalse(set.dj.talking.value)
        set.prefs.djVoice.value = false
        set.dj.change()
        advanceTimeBy(5_000)
        assertEquals(1, set.voice.said.size)
    }

    @Test
    fun `iki sarki ust uste atlaninca bolum degisir`() = runTest {
        val set = set()
        set.dj.start()
        runCurrent()
        val kind = set.voice.said.toString()
        val first = set.deck.queue.value.items.map { it.songId }
        repeat(2) {
            advanceTimeBy(4_000)
            set.deck.next()
            runCurrent()
        }
        advanceTimeBy(5_000)
        assertTrue("$kind ${set.voice.said}", set.voice.said.last().endsWith("!"))
        assertFalse(set.deck.song in first)
        assertTrue(set.prefs.djMemory.value.scores.values.any { it.second > it.first })
    }

    @Test
    fun `baska liste acilinca biter ve karismaz`() = runTest {
        val set = set()
        set.dj.start()
        runCurrent()
        val other = QueueEngine().playList(set.deck.queue.value, (1L..3L).map { QueueSong(it, null) }, 1, PlayContext("all"), shuffle = false)
        set.deck.queue.value = other
        advanceTimeBy(30_000)
        assertNull(set.dj.state.value.title)
        assertEquals(other, set.deck.queue.value)
        assertFalse(set.dj.talking.value)
    }

    @Test
    fun `istek calar, bulunamayan istek muzigi bozmaz`() = runTest {
        val set = set()
        set.dj.start()
        runCurrent()
        val before = set.deck.queue.value
        set.dj.ask("koşu")
        assertEquals(DjProblem.OFFLINE, set.dj.state.value.problem)
        assertEquals(before, set.deck.queue.value)
        set.source.online = true
        set.dj.ask("yok")
        assertEquals(DjProblem.NOT_FOUND, set.dj.state.value.problem)
        set.dj.ask("koşu")
        runCurrent()
        assertEquals(801L, set.deck.song)
        assertNull(set.dj.state.value.problem)
    }

    @Test
    fun `yavas internette yerel sarkiyla surer`() = runTest {
        val set = set()
        set.prefs.djTaste.value = DjTaste.NEW
        set.source.online = true
        set.source.slow = 600_000
        set.dj.start()
        runCurrent()
        advanceTimeBy(30_000)
        assertTrue(set.deck.song <= 40)
    }

    @Test
    fun `beklenen bolum bes saniyeyi asmaz, takilan sunucu beklenmez`() = runTest {
        val set = set()
        set.prefs.djTaste.value = DjTaste.NEW
        set.source.online = true
        // İptale uymayan, uzun süren bir bağlantı gibi.
        set.source.slow = 600_000
        set.source.stubborn = true
        val before = currentTime
        set.dj.start()
        assertTrue("${currentTime - before}", currentTime - before <= 5_000)
        runCurrent()
        assertFalse(set.dj.state.value.working)
        assertTrue(set.deck.song <= 40)
    }

    @Test
    fun `yarida kesilen ya da yanitsiz istek hazirlaniyor durumunda takilmaz`() = runTest {
        val set = set()
        set.dj.start()
        runCurrent()
        set.source.online = true
        set.source.slow = 600_000
        val left = launch { set.dj.ask("koşu") }
        advanceTimeBy(1_000)
        assertTrue(set.dj.state.value.working)
        left.cancel()
        runCurrent()
        assertFalse(set.dj.state.value.working)
        set.dj.ask("koşu")
        assertFalse(set.dj.state.value.working)
        assertEquals(DjProblem.NOT_FOUND, set.dj.state.value.problem)
    }

    @Test
    fun `sarki yoksa sorun gosterir`() = runTest {
        val set = set(emptyList())
        set.dj.start()
        assertEquals(DjProblem.EMPTY, set.dj.state.value.problem)
        assertTrue(set.deck.queue.value.items.isEmpty())
    }

    @Test
    fun `duygu secilince hemen ona gecer ve ona uyanlari calar`() = runTest {
        val set = set()
        // İlk yirmi şarkı sakin, gerisi hareketli.
        set.source.feels = (1L..40L).associateWith { DjFeel(if (it <= 20) -1.2 else 1.3) }
        set.dj.start()
        runCurrent()
        set.dj.feel(DjBlend.of(listOf(DjMood.ENERGETIC)))
        runCurrent()
        val heard = ArrayList<Long>()
        repeat(8) {
            heard += set.deck.song
            advanceTimeBy(200_000)
            set.deck.next()
            runCurrent()
        }
        assertTrue("$heard", heard.count { it > 20 } >= 7)
        set.source.online = true
        set.prefs.djTaste.value = DjTaste.NEW
        set.dj.feel(DjBlend.of(listOf(DjMood.SAD, DjMood.NIGHT)))
        runCurrent()
        repeat(12) { advanceTimeBy(200_000); set.deck.next(); runCurrent(); heard += set.deck.song }
        assertTrue("internetten de duyguya uygun gelir", heard.any { it in 701L..704L })
        assertTrue("duygu varken keşif bölümü gelmez", heard.none { it in 901L..904L })
    }
}
