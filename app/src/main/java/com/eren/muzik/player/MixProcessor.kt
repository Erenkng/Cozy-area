package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.eren.muzik.mix.Mix
import com.eren.muzik.mix.ReadyMix
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.Resampler
import java.nio.ByteBuffer
import kotlin.math.sqrt

/** DJ geçişi açıkken bütün sesi 48 kHz iki kanala getirir; kapalıyken ve yüksek çözünürlüklü dosyada devre dışıdır. */
@OptIn(UnstableApi::class)
class RateProcessor : BaseAudioProcessor() {
    /** Yeni şarkının biçimi kurulurken okunur. */
    @Volatile var wanted = false

    /** Çalan şarkı, karışım kapalıyken kuruldu: açılsa da bu şarkı karışamaz, yeniden kurulmalı. */
    @Volatile var missed = false
        private set
    private var resampler: Resampler? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val fits = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.sampleRate in 8_000..Pcm.RATE && inputAudioFormat.channelCount in 1..2
        val same = inputAudioFormat.sampleRate == Pcm.RATE && inputAudioFormat.channelCount == 2
        missed = !wanted && fits && !same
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
 * bitince ses gelenin tam o örneğinden sürer. Gidenin kalanı ve gelenin karışımda çalınmış başı bir dakikayı bulur;
 * çözülüp atılsa ses boşalır. Karışımın yarısında [SongRenderer] bunları çözmeden atlar ([leap]), yalnız çözücüye girmiş
 * olanlar burada atılır. Çalan şarkı da o yarıda gelene döner.
 *
 * Karışım başka bir çözücüden geldiği için iki tarafta da yer, seslerin kendisi karşılaştırılarak bulunur. Gidenin
 * sesi karışımdakine benzemiyorsa hiç karıştırılmaz, şarkı olduğu gibi çalar.
 */
@OptIn(UnstableApi::class)
class MixProcessor(
    /** Geçen süre, milisaniye. */
    private val clockMs: () -> Long = { 0 },
    /** Karışım başlayınca kendisi, yarıda kesilince null; oynatma iş parçacığında. */
    private val onMix: (ReadyMix?) -> Unit = {},
) : BaseAudioProcessor() {
    /** Sıradaki geçiş; çalan şarkı değişince ya da sıra değişince yenilenir. */
    @Volatile var ready: ReadyMix? = null

    /** Çalma hızı; atarken çıkışa o kadar hızlı ses gerekir. */
    @Volatile var speed = 1f

    /** Bu akışta duyulan yer, verilen kare sayısından bu kadar ileridedir; oynatıcı konumu buna göre düzeltir. */
    @Volatile var dropped = 0L
        private set

    /** Bir önceki akıştaki. Ses kuyruktan duyulana dek konum hâlâ o akıştadır. */
    @Volatile var droppedBefore = 0L
        private set
    private var passedSinceFlush = false

    /** Hiç çözülmeden atlanan ses, bu akış başlarken; [SongBounds] verir. */
    var leapt = 0L
    private var counted = false

    private enum class Step { PASS, PLAY, DROP }

    private var step = Step.PASS
    private var now: ReadyMix? = null
    private var song: String? = null

    private var ends = 0L

    /** Gelen karelerin şarkıdaki yeri. */
    private var place = 0L
    private var placed = false
    private var played = 0

    /** Atmanın başladığı an ve o andaki [played]; başlamadıysa -1. */
    private var hurryAt = -1L
    private var hurryFrom = 0

    /** Ses sürerken atılıyor: çözücü boş durmasın. Yalnız oynatma iş parçacığında. */
    val hurrying: Boolean get() = hurryAt >= 0

    /**
     * Atılacak ses çözülmeden geçilsin: [mediaId] şarkısında okunacak bir sonraki yer, µs. Gidenin kalanı bütünüyle atlanır;
     * gelende yerin aranacağı ve çözücünün ısınacağı kadarı bırakılır. Atlanacak bir şey yoksa null.
     */
    fun leap(mediaId: String?): Long? {
        val mixing = now?.takeIf { hurrying } ?: return null
        return when (mediaId) {
            null -> null
            mixing.from -> A_DAY_US
            mixing.to -> (mixing.mix.join * 1_000 / 48 - LEAP_ROOM_US).takeIf { it > LEAP_ROOM_US && live < 0 }
            else -> null
        }
    }

    /** Gidenin konumu, oynatıcı sıradakine geçsin diye bu kadar ileri alındı; ekranda duyulan yer bundan çıkarılır. */
    @Volatile var aheadMs = 0L
        private set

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

    /** [end] şarkının bittiği kare; bilinmiyorsa 0. */
    fun begin(mediaId: String?, end: Long = 0) {
        val again = mediaId == song
        // Aynı şarkıda sarmak geçmek değildir.
        if (again) tail = null
        ends = end
        song = mediaId
        placed = false
        refused = false
        pastSize = 0
        // Beklenen şarkı gelmediyse karışımın gerisi anlamsızdır.
        if (step != Step.PASS && (again || mediaId != now?.to)) stop()
    }

    /** Şarkı elle geçilince son vuruşu yankılanıp sönsün mü? Yalnız DJ usta gibi çalarken. */
    @Volatile var spills = false
    private var tail: FloatArray? = null
    private var tailAt = 0

    /**
     * Geçilen şarkının son [GAP] karesi: tizi ve ortası, her yinelenişte azalarak yeni şarkının başına biner. Böylece "sonraki"
     * deyince ses bıçak gibi kesilmez; DJ'in yankıyla bırakması gibi olur.
     */
    private fun spill(): FloatArray? {
        if (!spills || pastSize < KEEP) return null
        val out = FloatArray(GAP * REPEATS * 2)
        val low = FloatArray(2)
        for (n in 0 until out.size / 2) {
            val at = n % GAP
            val turn = n / GAP
            val i = (pastAt - GAP + at).mod(KEEP)
            val edge = minOf(at, GAP - 1 - at, EDGE).toFloat() / EDGE
            for (c in 0..1) {
                val x = past[2 * i + c].toFloat()
                low[c] += 0.045f * (x - low[c])
                out[2 * n + c] = (x - low[c]) * 0.46f * FADES[turn] * edge
            }
        }
        return out
    }

    /** Kullanıcı sardı ya da çalma baştan kuruldu. */
    fun seek() {
        tail = spill()
        tailAt = 0
        // Karışım işlenmiş ama daha duyuluyor olabilir; sarınca o da biter.
        if (now == null) onMix(null)
        stop()
        dropped = 0
        droppedBefore = 0
        leapt = 0
        aheadMs = 0
        passedSinceFlush = false
        placed = false
        refused = false
        pastSize = 0
    }

    private fun stop(finished: Boolean = false) {
        if (now != null && !finished) onMix(null)
        step = Step.PASS
        hurryAt = -1
        now = null
        live = -1
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.sampleRate == Pcm.RATE && inputAudioFormat.channelCount == 2) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val frames = inputBuffer.remaining() / 4
        if (frames == 0) return
        if (!passedSinceFlush) {
            passedSinceFlush = true
            dropped = leapt
            counted = false
        }
        val waiting = ready
        val mixing = now
        val arriving = mixing != null && step != Step.PASS && song == mixing.to
        // Gelenin ilk karesi: karışımın kalanı çalınca tam [Mix.join] noktasında olunacak.
        if (arriving && !counted) {
            counted = true
            dropped = leapt + mixing.mix.join - place - (mixing.mix.length - played).coerceAtLeast(0)
        }
        // Gelenin yerine varıldıysa karışımın kalanı bir kerede verilir.
        val rest = if (arriving && step == Step.PLAY && place + frames >= mixing.mix.join - REACH) mixing.mix.length - played else 0
        val out = replaceOutputBuffer((frames + rest) * 4)
        var due = due(frames)
        coming = mixing?.takeIf { step == Step.PLAY && played > 0 && song == it.from }?.let { it.to to (it.mix.join - it.mix.length + played).coerceAtLeast(0) / 48 }
        for (n in 0 until frames) {
            val l = inputBuffer.short
            val r = inputBuffer.short
            if (step == Step.PASS && waiting != null && !refused && waiting.from == song && place == waiting.mix.from - EARLY) begin(waiting)
            when (step) {
                Step.PASS -> pass(out, l, r)
                Step.PLAY -> if (arrived()) {
                    val mix = now!!.mix
                    out.asShortBuffer().put(mix.sound, 2 * played, 2 * (mix.length - played))
                    out.position(out.position() + 4 * (mix.length - played))
                    played = mix.length
                    step = Step.DROP
                    drop(out, l, r)
                } else if (hurryAt < 0) play(out, l, r) else if (due > 0) {
                    due--
                    play(out, l, r)
                }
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

    /**
     * Atarken bu tamponda kaç kare duyurulmalı? Duyulan kadar: çıkışta birikmiş ses ne azalır ne artar. Başta [ROOM_MS]
     * hiç verilmez; çıkış ağzına kadar doluyken her tampon yer açılmasını bekler, atma ağırlaşırdı.
     */
    private fun due(frames: Int): Int {
        val mix = now?.mix
        if (mix == null || step != Step.PLAY || played < mix.length / 2 && song == now?.from) return frames
        val at = clockMs()
        if (hurryAt < 0) {
            hurryAt = at + ROOM_MS
            hurryFrom = played
            // Oynatıcı, çalan şarkının bitmesine on saniyeden çok varken sıradakini okumaya başlamaz; ses o kadar susardı.
            // Giden burada bitmiş sayılır: konumu, çıkışta bekleyen ses duyulunca sonuna varacak kadar ileri alınır.
            if (song == now?.from) {
                val more = (ends - place - END_ROOM).coerceAtLeast(0)
                dropped += more
                aheadMs = more / 48
            }
        }
        val heard = ((at - hurryAt) * 48 * speed).toLong()
        val behind = heard - (played - hurryFrom)
        // Arada duraklatıldıysa saat yürümüş, ses yürümemiştir.
        if (behind > Pcm.RATE) hurryAt += ((behind - Pcm.RATE) / (48 * speed)).toLong()
        return behind.coerceIn(0L, frames.toLong()).toInt()
    }

    /** Gelen şarkı, karışımın bittiği yerine vardı mı? */
    private fun arrived(): Boolean {
        val next = now!!
        if (song != next.to) return false
        seekLive(next.mix)
        return live in 0..place
    }

    /** Gelenin yerine yaklaşınca tam yeri bir kez aranır. */
    private fun seekLive(mix: Mix) {
        if (live >= 0 || place < mix.join - EARLY) return
        val shift = find(mix.markB, (Mix.MARK_LEAD - EARLY + (place - (mix.join - EARLY))).toInt()) ?: 0
        live = mix.join + shift
        dropped += shift
    }

    /** Oynatıcı yeni akışa geçerken konumu baştan kurar; sayaç da onunla başlar. Arada ses geçmeden iki kez gelebilir. */
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (!passedSinceFlush) return
        passedSinceFlush = false
        droppedBefore = dropped
        dropped = 0
    }

    /** Karışımın başındayız. [played] eksiyse o kadar kare daha giden olduğu gibi çalar. */
    private fun begin(next: ReadyMix) {
        val shift = find(next.mix.markA, (Mix.MARK_LEAD - EARLY).toInt())
        if (shift == null) {
            refused = true
            return
        }
        now = next
        aheadMs = 0
        played = -(EARLY.toInt() + shift)
        live = -1
        step = Step.PLAY
        hurryAt = -1
        onMix(next)
    }

    private fun pass(out: ByteBuffer, l: Short, r: Short) {
        val rest = tail
        if (rest == null) {
            out.putShort(l).putShort(r)
            return
        }
        fun with(x: Short, c: Int) = (x + rest[2 * tailAt + c]).toInt().coerceIn(-32_768, 32_767).toShort()
        out.putShort(with(l, 0)).putShort(with(r, 1))
        if (++tailAt == rest.size / 2) tail = null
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
            seekLive(mix)
            if (live >= 0 && place >= live) {
                // Karışımın sonundaki devam, canlı sesle üst üste kapanır.
                val tail = mix.length + (place - live).toInt()
                if (place - live < BLEND && tail < mix.sound.size / 2) blend(out, l, r, mix.sound, tail, 1 - (place - live).toFloat() / BLEND)
                else {
                    out.putShort(l).putShort(r)
                    stop(finished = true)
                }
            }
        }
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

        /** Yankının aralığı (375 milisaniye: dakikada 160 yarım vuruş) ve kaç kez döndüğü. */
        const val GAP = 18_000
        const val REPEATS = 5
        const val EDGE = 480
        val FADES = floatArrayOf(1f, 0.58f, 0.33f, 0.18f, 0.09f)
        const val BLEND = Mix.BLEND

        /** Yer, karışımdan bu kadar kare önce aranır. */
        const val EARLY = 4_800L

        const val ROOM_MS = 150L

        /** Gidenin sonu geçilip gelen erkenden "çalıyor" görünmesin. */
        const val END_ROOM = 14_400L
        const val LEAP_ROOM_US = 1_000_000L
        const val A_DAY_US = 86_400_000_000L

        /** Çözücüler arasındaki en büyük kayma: 65 milisaniye. */
        const val REACH = 3_100
        const val LIKE = 0.9f
        const val QUIET = 400f
    }
}
