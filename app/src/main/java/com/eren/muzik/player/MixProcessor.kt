package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.eren.muzik.mix.Mix
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.Resampler
import java.nio.ByteBuffer
import kotlin.math.sqrt

/** DJ geçişi açıkken bütün sesi 48 kHz iki kanala getirir; kapalıyken ve yüksek çözünürlüklü dosyada devre dışıdır. */
@OptIn(UnstableApi::class)
class RateProcessor : BaseAudioProcessor() {
    /** Yeni şarkının biçimi kurulurken okunur. */
    @Volatile var wanted = false
    private var resampler: Resampler? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val fits = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.sampleRate in 8_000..Pcm.RATE && inputAudioFormat.channelCount in 1..2
        val same = inputAudioFormat.sampleRate == Pcm.RATE && inputAudioFormat.channelCount == 2
        return if (wanted && fits && !same) AudioProcessor.AudioFormat(Pcm.RATE, 2, C.ENCODING_PCM_16BIT) else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val resampler = resampler ?: return
        val channels = inputAudioFormat.channelCount
        val frames = inputBuffer.remaining() / 2 / channels
        if (frames == 0) return
        val out = replaceOutputBuffer(resampler.most(frames) * 4)
        val start = inputBuffer.position()
        for (n in 0 until frames) resampler.add({ inputBuffer.getShort(start + 2 * (n * channels + it)) }) { l, r -> out.putShort(l).putShort(r) }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onQueueEndOfStream() {
        val rest = ArrayList<Short>()
        resampler?.finish { l, r -> rest += l; rest += r }
        // Oynatıcı bunu birkaç kez çağırabilir; kalan yalnız bir kez verilir, yoksa şarkı hiç bitmez.
        resampler = null
        if (rest.isEmpty()) return
        val out = replaceOutputBuffer(rest.size * 2)
        rest.forEach(out::putShort)
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        resampler = Resampler(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
    }

    override fun onReset() {
        resampler = null
    }
}

/**
 * Hazır karışımı yerine oturtur. Giden şarkı karışımın başına gelince onun örneklerinin yerine [Mix.sound] verilir;
 * bitince gidenin kalanı ve gelenin karışımda çalınmış başı atılır, ses gelenin tam o örneğinden sürer.
 *
 * Karışım başka bir çözücüden geldiği için iki tarafta da yer, seslerin kendisi karşılaştırılarak bulunur. Gidenin
 * sesi karışımdakine benzemiyorsa hiç karıştırılmaz, şarkı olduğu gibi çalar.
 */
@OptIn(UnstableApi::class)
class MixProcessor(private val started: (from: String, to: String) -> Unit = { _, _ -> }) : BaseAudioProcessor() {
    class Ready(val from: String, val to: String, val mix: Mix)

    /** Sıradaki geçiş; çalan şarkı değişince ya da sıra değişince yenilenir. */
    @Volatile var ready: Ready? = null

    /** Bu akışta oynatmadan atılan kare sayısı; oynatıcı konumu buna göre düzeltir. */
    @Volatile var dropped = 0L
        private set

    /** Bir önceki akışta atılan. Ses kuyruktan duyulana dek konum hâlâ o akıştadır. */
    @Volatile var droppedBefore = 0L
        private set
    private var passedSinceFlush = false

    private enum class Step { PASS, PLAY, DROP }

    private var step = Step.PASS
    private var now: Ready? = null
    private var song: String? = null

    /** Gelen karelerin şarkıdaki yeri. */
    private var place = 0L
    private var placed = false
    private var played = 0

    /** Bu şarkıda bir kez denendi; yeri tutmadıysa bir daha denenmez. */
    private var refused = false

    /** Son [KEEP] kare: yer bunların içinde aranır. */
    private val past = ShortArray(KEEP * 2)
    private var pastAt = 0
    private var pastSize = 0

    /** Gelenin kaçıncı karesinden sonra canlı sese geçilecek; daha aranmadıysa -1. */
    private var live = -1L

    /** Karışım sürerken gelen şarkının o an duyulan yeri (öğe, milisaniye); "sonraki" denirse oradan sürülür. */
    @Volatile var coming: Pair<String, Long>? = null
        private set

    /** Bir sonraki tamponun ilk karesinin şarkıdaki yeri, 48 kHz'te. */
    fun arrive(frame: Long) {
        if (placed) return
        placed = true
        place = frame
    }

    fun begin(mediaId: String?) {
        val again = mediaId == song
        song = mediaId
        placed = false
        refused = false
        pastSize = 0
        // Beklenen şarkı gelmediyse karışımın gerisi anlamsızdır.
        if (step != Step.PASS && (again || mediaId != now?.to)) stop()
    }

    /** Kullanıcı sardı ya da çalma baştan kuruldu. */
    fun seek() {
        stop()
        dropped = 0
        droppedBefore = 0
        passedSinceFlush = false
        placed = false
        refused = false
        pastSize = 0
    }

    private fun stop() {
        step = Step.PASS
        now = null
        live = -1
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.sampleRate == Pcm.RATE && inputAudioFormat.channelCount == 2) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val frames = inputBuffer.remaining() / 4
        if (frames == 0) return
        passedSinceFlush = true
        val out = replaceOutputBuffer(frames * 4)
        val waiting = ready
        coming = now?.takeIf { step == Step.PLAY && played > 0 }?.let { it.to to (it.mix.join - it.mix.length + played).coerceAtLeast(0) / 48 }
        for (n in 0 until frames) {
            val l = inputBuffer.short
            val r = inputBuffer.short
            if (step == Step.PASS && waiting != null && !refused && waiting.from == song && place == waiting.mix.from - EARLY) begin(waiting)
            when (step) {
                Step.PASS -> out.putShort(l).putShort(r)
                Step.PLAY -> play(out, l, r)
                Step.DROP -> drop(out, l, r)
            }
            past[2 * pastAt] = l
            past[2 * pastAt + 1] = r
            pastAt = (pastAt + 1) % KEEP
            if (pastSize < KEEP) pastSize++
            place++
        }
        out.flip()
    }

    /** Oynatıcı yeni akışa geçerken konumu baştan kurar; sayaç da onunla başlar. Arada ses geçmeden iki kez gelebilir. */
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (!passedSinceFlush) return
        passedSinceFlush = false
        droppedBefore = dropped
        dropped = 0
    }

    /** Karışımın başındayız. [played] eksiyse o kadar kare daha giden olduğu gibi çalar. */
    private fun begin(next: Ready) {
        val shift = find(next.mix.markA, (Mix.MARK_LEAD - EARLY).toInt())
        if (shift == null) {
            refused = true
            return
        }
        now = next
        played = -(EARLY.toInt() + shift)
        live = -1
        step = Step.PLAY
        started(next.from, next.to)
    }

    private fun play(out: ByteBuffer, l: Short, r: Short) {
        val mix = now!!.mix
        when {
            played < 0 -> out.putShort(l).putShort(r)
            played < BLEND -> blend(out, l, r, mix.sound, played, played.toFloat() / BLEND)
            else -> out.putShort(mix.sound[2 * played]).putShort(mix.sound[2 * played + 1])
        }
        if (++played == mix.length) step = Step.DROP
    }

    private fun drop(out: ByteBuffer, l: Short, r: Short) {
        val next = now!!
        val mix = next.mix
        if (song == next.to) {
            if (live < 0 && place >= mix.join - EARLY) live = mix.join + (find(mix.markB, (Mix.MARK_LEAD - EARLY + (place - (mix.join - EARLY))).toInt()) ?: 0)
            if (live >= 0 && place >= live) {
                // Karışımın sonundaki devam, canlı sesle üst üste kapanır.
                val tail = mix.length + (place - live).toInt()
                if (place - live < BLEND && tail < mix.sound.size / 2) blend(out, l, r, mix.sound, tail, 1 - (place - live).toFloat() / BLEND)
                else {
                    out.putShort(l).putShort(r)
                    stop()
                }
                return
            }
        }
        dropped++
    }

    private fun blend(out: ByteBuffer, l: Short, r: Short, sound: ShortArray, at: Int, part: Float) {
        out.putShort((l + (sound[2 * at] - l) * part).toInt().toShort()).putShort((r + (sound[2 * at + 1] - r) * part).toInt().toShort())
    }

    /**
     * [mark] geçmişte, beklenen yerinden kaç kare kaymış? [ago] beklenen başının kaç kare önce olduğu. Önce kaba, sonra
     * örneği örneğine aranır. Benzemiyorsa null; sessizse 0.
     */
    private fun find(mark: ShortArray, ago: Int): Int? {
        fun marked(i: Int) = (mark[2 * i] + mark[2 * i + 1]).toFloat()
        val size = mark.size / 2
        var loud = 0f
        for (i in 0 until size) loud += marked(i).let { it * it }
        if (loud / size < QUIET) return 0
        // Eskiden yeniye düz dizi.
        val old = FloatArray(pastSize) { i -> ((pastAt - pastSize + i).mod(KEEP)).let { (past[2 * it] + past[2 * it + 1]).toFloat() } }
        val new = FloatArray(size, ::marked)
        fun match(a: FloatArray, from: Int, b: FloatArray): Float {
            if (from < 0 || from + b.size > a.size) return -1f
            var both = 0f
            var own = 0f
            var base = 0f
            for (i in b.indices) {
                both += a[from + i] * b[i]
                own += a[from + i] * a[from + i]
                base += b[i] * b[i]
            }
            return both / sqrt(own * base + 1f)
        }
        // Önce dört karelik ortalamalarla bütün aralık, sonra örneği örneğine çevresi.
        fun coarse(x: FloatArray) = FloatArray(x.size / 4) { i -> x[4 * i] + x[4 * i + 1] + x[4 * i + 2] + x[4 * i + 3] }
        val base = pastSize - ago
        val oldCoarse = coarse(old)
        val newCoarse = coarse(new)
        val near = (maxOf(0, base - REACH) / 4..(base + REACH) / 4).maxByOrNull { match(oldCoarse, it, newCoarse) } ?: return null
        val best = (4 * near - 8..4 * near + 8).maxBy { match(old, it, new) }
        return (best - base).takeIf { match(old, best, new) > LIKE }
    }

    private companion object {
        const val KEEP = 24_000
        const val BLEND = Mix.BLEND

        /** Yer, karışımdan bu kadar kare önce aranır. */
        const val EARLY = 4_800L

        /** Çözücüler arasındaki en büyük kayma: 65 milisaniye. */
        const val REACH = 3_100
        const val LIKE = 0.9f
        const val QUIET = 400f
    }
}
