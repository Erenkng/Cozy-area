package com.eren.muzik.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.eren.muzik.mix.Mixing
import com.eren.muzik.mix.ReadyMix
import com.eren.muzik.mix.Mix
import com.eren.muzik.mix.MixDirector
import com.eren.muzik.mix.MixMode
import com.eren.muzik.mix.MixPair
import com.eren.muzik.mix.MixPlan
import com.eren.muzik.mix.MixRender
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.SongShape
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class MixProcessorTest {
    /** Her yeri birbirinden farklı, altmış saniyelik ses. */
    private fun song(seed: Int): Pcm {
        val random = Random(seed)
        var low = 0.0
        return Pcm(ShortArray(48_000 * 60 * 2).also { out ->
            for (n in 0 until out.size / 2) {
                low += (random.nextDouble() * 2 - 1 - low) * 0.2
                val x = (9_000 * low + 3_000 * sin(2 * PI * (200 + 37 * seed) * n / 48_000)).toInt().toShort()
                out[2 * n] = x
                out[2 * n + 1] = x
            }
        }, 0)
    }

    private val a = song(1)
    private val b = song(2)
    private val plan = MixPlan(52.0, 0.0, 0, 0.0, 0.0)
    private val mix = MixRender.render(plan, a, b, 0.0, 0.0)

    private class Deck(val processor: MixProcessor) {
        val out = ArrayList<Short>()

        /** Şarkının [from]-[to] kareleri, oynatıcının verdiği gibi parça parça; dosya [late] kare geç başlıyor olabilir. */
        fun play(id: String, song: Pcm, from: Int = 0, to: Int = song.frames, late: Int = 0, again: Boolean = true) {
            if (again) processor.begin(id)
            var at = from
            while (at < to) {
                val frames = minOf(1_152, to - at)
                processor.arrive(at.toLong())
                val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
                for (i in 0 until frames * 2) buffer.putShort(song.samples.getOrElse(2 * (at - late) + i) { 0 })
                buffer.flip()
                processor.queueInput(buffer)
                val result = processor.output
                while (result.hasRemaining()) out += result.short
                at += frames
            }
        }
    }

    private fun deck(ready: ReadyMix?) = Deck(MixProcessor().apply {
        configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        flush(AudioProcessor.StreamMetadata.DEFAULT)
        this.ready = ready
    })

    private fun check(out: List<Short>, late: Int, joinLate: Int) {
        val from = mix.from.toInt() + late
        assertEquals("giden, karışım, gelenin kalanı", from + mix.length + (b.frames - mix.join.toInt() - joinLate), out.size / 2)
        for (n in 0 until from step 97) assertEquals(a.samples.getOrElse(2 * (n - late)) { 0 }, out[2 * n])
        for (n in Mix.BLEND until mix.length step 97) assertEquals(mix.sound[2 * n], out[2 * (from + n)])
        for (n in Mix.BLEND until 200_000 step 97) assertEquals(b.samples[2 * (mix.join.toInt() + n)], out[2 * (from + mix.length + n)])
        // Dikişlerde sıçrama yok.
        for (seam in listOf(from, from + mix.length)) for (n in seam - 100 until seam + Mix.BLEND + 100) assertTrue("$n", abs(out[2 * n] - out[2 * n - 2]) < 6_000)
    }

    @Test
    fun `karisim tam yerine oturur, atilanlar sayilir`() {
        val deck = deck(ReadyMix("a", "b", mix))
        deck.play("a", a)
        assertEquals("gidende duyulan yer kaymaz", 0L, deck.processor.dropped)
        deck.processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        deck.processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertEquals(0L to 0L, deck.processor.dropped to deck.processor.droppedBefore)
        val before = deck.out.size / 2
        deck.play("b", b)
        // Konum = verilen kare + atlanan: gelenin sonunda tam şarkının sonu.
        assertEquals(b.frames.toLong(), deck.out.size / 2 - before + deck.processor.dropped)
        check(deck.out, 0, 0)
        deck.processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertEquals("yeni akışta sayaç baştan, eskisi saklı", 0L, deck.processor.dropped)
        assertTrue(deck.processor.droppedBefore > 0)
    }

    @Test
    fun `atarken duyulan kadar ses verilir`() {
        var at = 0L
        val told = ArrayList<String?>()
        val processor = MixProcessor({ at }) { told += it?.to }.apply {
            configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
            ready = ReadyMix("a", "b", mix)
        }
        val deck = Deck(processor)
        val half = mix.from.toInt() + mix.length / 2
        deck.play("a", a, to = half)
        val before = deck.out.size / 2
        // Çözücü dört kat hızlı: 20 milisaniyede 80 milisaniyelik ses gelir, 20 milisaniyelik çıkmalı.
        var n = half
        var steps = 0
        while (n + 3_840 < a.frames && steps < 40) {
            at += 20
            deck.play("a", a, from = n, to = n + 3_840, again = false)
            n += 3_840
            steps++
        }
        val given = deck.out.size / 2 - before
        // Başta 150 milisaniyelik yer açılır.
        assertTrue("verilen $given, duyulan ${steps * 960}", given in steps * 960 - 8_640..steps * 960)
        assertEquals(listOf<String?>("b"), told)
        deck.processor.seek()
        assertEquals("sarınca kesilir", listOf("b", null), told)
    }

    @Test
    fun `yarida kalan cozulmeden atlanir, konum yerinde kalir`() {
        var at = 0L
        val processor = MixProcessor({ at }).apply {
            configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
            ready = ReadyMix("a", "b", mix)
        }
        val deck = Deck(processor)
        val half = mix.from.toInt() + mix.length / 2
        processor.begin("a", 96_000 * 48L)
        deck.play("a", a, to = half - 1_152, again = false)
        assertNull("yarıdan önce atlanmaz", processor.leap("a"))
        deck.play("a", a, from = half - 1_152, to = half + 1_152, again = false)
        assertTrue("gidenin kalanı bütünüyle", processor.leap("a")!! > 3_600_000_000L)
        // Konum, çıkışta bekleyen duyulunca şarkının sonuna 0,3 saniye kala varır.
        assertEquals(96_000.0 - (mix.from + mix.length / 2) / 48.0 - 300, processor.aheadMs.toDouble(), 30.0)
        assertEquals(processor.aheadMs * 48.0, processor.dropped.toDouble(), 48.0)
        assertNull("başka şarkıda atlanmaz", processor.leap("c"))
        processor.begin("b", 0)
        // Gelen kısa yerden başlıyorsa atlamaya değmez.
        assertEquals((mix.join * 1_000 / 48 - 1_000_000).takeIf { it > 1_000_000 }, processor.leap("b"))
        processor.seek()
        assertEquals(0L to null, processor.aheadMs to processor.leap("a"))
    }

    @Test
    fun `atlanan sure cikisa soylenmez, konuma eklenir`() {
        val processor = MixProcessor()
        val bounds = SongBounds(LevelProcessor(), processor)
        assertEquals("atlama yoksa zaman olduğu gibi", listOf(0L, 100_000L, 100_000L), listOf(0L, 100_000L, 100_000L).map { bounds.smooth(it, 100_000) })
        bounds.leapt()
        assertEquals(200_000L, bounds.smooth(60_200_000, 100_000))
        assertEquals("aynı tampon iki kez sayılmaz", 200_000L, bounds.smooth(60_200_000, 100_000))
        assertEquals(300_000L, bounds.smooth(60_300_000, 100_000))
        assertEquals(60L * 48_000, processor.leapt)
        bounds.seek()
        assertEquals(5_000_000L, bounds.smooth(5_000_000, 100_000))
        assertEquals(0L, processor.leapt)
    }

    @Test
    fun `karisimin yarisinda ekrandaki sure ileri ziplamaz`() {
        val mixing = Mixing(1, 2, fromMs = 100_000, lengthMs = 8_000, joinMs = 45_000)
        assertEquals(103_000L, mixing.heard(1, 103_000, 0))
        assertEquals(103_500L, mixing.heard(1, 143_500, 40_000))
        assertEquals("gelen duyulana dek yarıda bekler", 104_000L, mixing.heard(1, 150_000, 40_000))
        assertEquals(41_500L, mixing.heard(2, 41_500, 40_000))
    }

    @Test
    fun `cozucu farkli yerden baslarsa ses dinlenerek bulunur`() {
        val deck = deck(ReadyMix("a", "b", mix))
        deck.play("a", a, late = 1_237)
        deck.play("b", b, late = 529)
        check(deck.out, 1_237, 529)
    }

    @Test
    fun `ses tutmuyorsa karistirmaz, sarinca yeniden dener`() {
        val wrong = deck(ReadyMix("a", "b", MixRender.render(plan, b, a, 0.0, 0.0)))
        wrong.play("a", a)
        wrong.play("b", b)
        assertArrayEquals("iki şarkı olduğu gibi", a.samples + b.samples, wrong.out.toShortArray())
        val deck = deck(ReadyMix("a", "b", mix))
        deck.play("a", a, to = mix.from.toInt() + 48_000)
        deck.processor.seek()
        deck.out.clear()
        deck.play("a", a, from = mix.from.toInt() - 48_000)
        deck.play("b", b)
        assertEquals(48_000 + mix.length + b.frames - mix.join.toInt(), deck.out.size / 2)
    }

    @Test
    fun `sira degisirse yanlis sarki kesilmez`() {
        val deck = deck(ReadyMix("a", "b", mix))
        deck.play("a", a)
        deck.out.clear()
        deck.play("c", b)
        assertArrayEquals("beklenmeyen şarkı baştan çalar", b.samples, deck.out.toShortArray())
        val again = deck(ReadyMix("a", "b", mix))
        again.play("a", a)
        again.processor.ready = null
        again.out.clear()
        again.play("a", a)
        assertArrayEquals("tekrar eden şarkı baştan çalar", a.samples, again.out.toShortArray())
    }

    @Test
    fun `gecilen sarki yankiyla soner, sarinca ve kapaliyken iz kalmaz`() {
        fun run(spills: Boolean, next: String): List<Short> {
            val deck = deck(null)
            deck.processor.spills = spills
            deck.play("1", a, 0, 48_000 * 10)
            deck.processor.seek()
            deck.processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
            deck.out.clear()
            deck.play(next, b, 0, 48_000 * 5)
            return deck.out.toList()
        }
        val plain = b.samples.take(48_000 * 5 * 2)
        val out = run(true, "2")
        assertEquals("ses uzamaz", plain.size, out.size)
        fun extra(from: Int, to: Int) = (from * 2 until to * 2).maxOf { abs(out[it] - plain[it]) }
        assertTrue("başta duyulur ${extra(0, 18_000)}", extra(0, 18_000) > 300)
        assertTrue("gittikçe azalır", extra(36_000, 54_000) < extra(0, 18_000) * 0.6)
        assertEquals("iki saniyede biter", 0, extra(18_000 * 5, 48_000 * 5))
        assertEquals("aynı şarkıda sarmak", plain, run(true, "1"))
        assertEquals("kapalıyken", plain, run(false, "2"))
    }

    @Test
    fun `nerede karisir`() {
        fun state(type: String, shuffle: Boolean = false, repeat: RepeatMode = RepeatMode.OFF, at: Int = 0) = QueueState(
            listOf(QueueItem(1, 10, 1.0, Origin.CONTEXT), QueueItem(2, 20, 2.0, Origin.CONTEXT)), at, shuffle, repeat, PlayContext(type),
        )
        val pair = MixPair("1", 10, "2", 20)
        assertEquals(pair, MixDirector.next(MixMode.DJ, state("dj")))
        assertNull(MixDirector.next(MixMode.DJ, state("playlist")))
        assertEquals(pair, MixDirector.next(MixMode.ALWAYS, state("playlist")))
        assertNull("albüm sırayla", MixDirector.next(MixMode.ALWAYS, state("album")))
        assertEquals(pair, MixDirector.next(MixMode.ALWAYS, state("album", shuffle = true)))
        assertNull(MixDirector.next(MixMode.OFF, state("dj")))
        assertNull(MixDirector.next(MixMode.ALWAYS, state("playlist", repeat = RepeatMode.ONE)))
        assertNull("son şarkı", MixDirector.next(MixMode.ALWAYS, state("playlist", at = 1)))
    }
}
