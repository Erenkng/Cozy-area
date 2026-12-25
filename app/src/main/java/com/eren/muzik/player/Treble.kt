package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Kayıplı sıkıştırma yer kazanmak için en tiz sesleri düz keser (128 kb/s'de 16 kHz üstü). Kesik, şarkının tayfından
 * bulunur: bir noktadan sonra ses birden biter. Kesilen yer bilinmediği için geri getirilemez, benzeri üretilir: hemen
 * altındaki bant yukarı taşınır, yüksekliği de şarkının kendi eğimine göre ayarlanır. Kesik yoksa ses hiç değişmez.
 */
object Treble {
    const val FFT = 2_048
    const val TOP = 20_500.0

    /** [cut] kesiğin yeri, [gain] taşınan bandın çarpanı. */
    class Shape(val cut: Double, val gain: Double) {
        fun width(rate: Int) = minOf(TOP, rate * 0.49) - cut
    }

    /** [power] ortalama güç tayfı. Ses çok kısıksa ya da kesik yoksa null. */
    fun find(power: DoubleArray, rate: Int): Shape? {
        val step = rate.toDouble() / FFT
        // Aralık ortalamaları hızlı alınsın diye birikimli toplam.
        val sum = DoubleArray(power.size + 1)
        for (i in power.indices) sum[i + 1] = sum[i] + power[i]
        fun level(from: Double, to: Double): Double {
            val a = (from / step).toInt().coerceIn(0, power.size - 1)
            val b = (to / step).toInt().coerceIn(a + 1, power.size)
            return 10 * log10((sum[b] - sum[a]) / (b - a) + 1e-20)
        }
        val top = minOf(TOP, rate * 0.49)
        var best = 0.0
        var cut = 0.0
        var hz = LOWEST
        while (hz <= top - 1_000) {
            val below = level(hz - 1_300, hz - 150)
            val drop = below - level(hz + 150, minOf(hz + 1_000, top))
            // Üstünde başka ses de olmamalı; yoksa bu bir çukurdur, kesik değil.
            if (drop > best && below > QUIET_DB && below - level(hz + 150, top) > DROP_DB) {
                best = drop
                cut = hz
            }
            hz += 50
        }
        if (best < DROP_DB) return null
        val width = top - cut
        // Kesiğin altındaki oktavın iki yarısı: sesin oktav başına ne kadar indiği.
        val perOctave = 2 * (level(cut * 0.707, cut - 150) - level(cut * 0.5, cut * 0.707))
        val slope = perOctave * log2((cut + width / 2) / (cut - width / 2))
        return Shape(cut, 10.0.pow((slope - SHY_DB).coerceIn(-20.0, -3.0) / 20))
    }

    /** İkinci dereceden Butterworth parçası; dördüncü derece için iki tane. */
    internal fun highPass(hz: Double, rate: Int, q: Double): Equalizer.Filter {
        val w = 2 * PI * hz / rate
        val alpha = sin(w) / (2 * q)
        val a0 = 1 + alpha
        return Equalizer.Filter((1 + cos(w)) / 2 / a0, -(1 + cos(w)) / a0, (1 + cos(w)) / 2 / a0, -2 * cos(w) / a0, (1 - alpha) / a0)
    }

    /** Yerinde hızlı Fourier dönüşümü. */
    internal fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            for (k in 0 until half) {
                val c = cos(-2 * PI * k / size)
                val s = sin(-2 * PI * k / size)
                var i = k
                while (i < n) {
                    val x = re[i + half] * c - im[i + half] * s
                    val y = re[i + half] * s + im[i + half] * c
                    re[i + half] = re[i] - x
                    im[i + half] = im[i] - y
                    re[i] += x
                    im[i] += y
                    i += size
                }
            }
            size *= 2
        }
    }

    /** Doğal eğimin bu kadar altında kalır; fazlası yapay duyulur. */
    private const val SHY_DB = 1.5
    private const val LOWEST = 11_000.0
    private const val DROP_DB = 22.0
    private const val QUIET_DB = -95.0
}

/** [Treble]'ın oynatıcıdaki yeri. [report] kesiğin yerini, onarım durunca null verir. */
@OptIn(UnstableApi::class)
class TrebleProcessor(private val report: (Int?) -> Unit = {}) : BaseAudioProcessor() {
    @Volatile var enabled = true

    // Ölçüm: iki kanalın ortalaması, art arda pencereler.
    private val window = DoubleArray(Treble.FFT) { 0.5 - 0.5 * cos(2 * PI * it / Treble.FFT) }
    private val block = DoubleArray(Treble.FFT)
    private val re = DoubleArray(Treble.FFT)
    private val im = DoubleArray(Treble.FFT)
    private val power = DoubleArray(Treble.FFT / 2)
    private var filled = 0
    private var skip = 0
    private var measured = 0
    private var agree = 0
    private var last: Treble.Shape? = null

    // Üretim.
    private var shape: Treble.Shape? = null
    private var wanted: Treble.Shape? = null
    private var filters = emptyArray<Equalizer.Filter>()
    private var memory = DoubleArray(0)
    private var gain = 0.0
    private var turnCos = 1.0
    private var turnSin = 0.0
    private var stepCos = 1.0
    private var stepSin = 0.0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.sampleRate in 40_000..50_000) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val channels = inputAudioFormat.channelCount
        // Açılıp kapanma ve kesiğin yer değiştirmesi 100 milisaniyeye yayılır.
        val ramp = 1.0 / (inputAudioFormat.sampleRate * 0.1)
        while (inputBuffer.remaining() >= 2 * channels) {
            val at = inputBuffer.position()
            var sum = 0
            for (channel in 0 until channels) sum += inputBuffer.getShort(at + 2 * channel)
            measure(sum / (32_768.0 * channels))
            val target = if (enabled && wanted != null && wanted === shape) wanted!!.gain else 0.0
            if (gain != target) gain = if (abs(target - gain) <= ramp) target else gain + if (target > gain) ramp else -ramp
            if (gain == 0.0 && wanted !== shape) adopt(wanted)
            if (gain == 0.0) {
                for (channel in 0 until channels) out.putShort(inputBuffer.short)
                continue
            }
            val c = turnCos * stepCos - turnSin * stepSin
            turnSin = turnSin * stepCos + turnCos * stepSin
            turnCos = c
            for (channel in 0 until channels) {
                val sample = inputBuffer.short
                // Kesiğin altındaki bant alınır, yukarı taşınır; çarpımın aşağı düşen eşi ikinci süzgeçte kalır.
                var x = run(1, channel, run(0, channel, sample.toDouble())) * 2 * turnCos
                x = run(3, channel, run(2, channel, x))
                out.putShort((sample + x * gain).roundToInt().coerceIn(-32_768, 32_767).toShort())
            }
        }
        // Salınım yuvarlamayla büyüyüp küçülmesin.
        val length = sqrt(turnCos * turnCos + turnSin * turnSin)
        turnCos /= length
        turnSin /= length
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    private fun measure(sample: Double) {
        if (skip > 0) {
            skip--
            return
        }
        block[filled++] = sample
        if (filled < Treble.FFT) return
        filled = 0
        skip = Treble.FFT
        var loud = 0.0
        for (i in block.indices) {
            re[i] = block[i] * window[i]
            im[i] = 0.0
            loud += block[i] * block[i]
        }
        // Sessizlik kararı değiştirmez.
        if (loud / Treble.FFT < 1e-6) return
        Treble.fft(re, im)
        measured++
        val share = maxOf(1.0 / measured, 0.08)
        for (i in power.indices) power[i] += ((re[i] * re[i] + im[i] * im[i]) / (Treble.FFT * Treble.FFT / 4) - power[i]) * share
        if (measured < 6) return
        val found = Treble.find(power, inputAudioFormat.sampleRate)
        val before = last
        agree = if (if (found == null || before == null) found == before else abs(found.cut - before.cut) < 300) agree + 1 else 0
        last = found
        if (agree < 4) return
        val now = wanted
        if (found == null) {
            if (now != null) want(null)
        } else if (now == null || abs(found.cut - now.cut) > 400 || abs(20 * log10(found.gain / now.gain)) > 3) want(found)
    }

    private fun want(next: Treble.Shape?) {
        wanted = next
        report(next?.cut?.roundToInt()?.takeIf { enabled })
    }

    private fun adopt(next: Treble.Shape?) {
        shape = next ?: return
        val rate = inputAudioFormat.sampleRate
        val width = next.width(rate)
        filters = arrayOf(
            Treble.highPass(next.cut - width, rate, 0.5412), Treble.highPass(next.cut - width, rate, 1.3066),
            Treble.highPass(next.cut, rate, 0.5412), Treble.highPass(next.cut, rate, 1.3066),
        )
        memory = DoubleArray(4 * inputAudioFormat.channelCount * 2)
        stepCos = cos(2 * PI * width / rate)
        stepSin = sin(2 * PI * width / rate)
        turnCos = 1.0
        turnSin = 0.0
    }

    private fun run(i: Int, channel: Int, x: Double): Double {
        val f = filters[i]
        val at = (i * inputAudioFormat.channelCount + channel) * 2
        val y = f.b0 * x + memory[at]
        memory[at] = f.b1 * x - f.a1 * y + memory[at + 1]
        memory[at + 1] = f.b2 * x - f.a2 * y
        return y
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        // Sarmada karar kalır; ölçüm yeni yerden sürer. Biçim değiştiyse süzgeçler yeniden kurulur.
        filled = 0
        skip = 0
        gain = 0.0
        shape = null
    }

    override fun onReset() {
        wanted = null
        shape = null
        last = null
        measured = 0
        agree = 0
        power.fill(0.0)
        report(null)
    }
}
