package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Sesi 48 kHz iki kanala getirir. Karışan iki şarkının aynı biçimde olması gerekir; biçim değişirse Android çıkışı
 * yeniden kurar ve arada boşluk duyulur. Oranı tam sayıdır, zamanla kaymaz.
 */
class Resampler(private val rate: Int, private val channels: Int) {
    private val shared = gcd(rate, Pcm.RATE)
    private val up = Pcm.RATE / shared
    private val down = rate / shared

    /** Her ara konum için süzgeç. */
    private val table = Array(up) { phase ->
        val part = phase.toDouble() / up
        val cut = minOf(1.0, Pcm.RATE.toDouble() / rate) * 0.97
        val taps = DoubleArray(TAPS) { tap ->
            val x = tap - (HALF - 1) - part
            val w = if (abs(x) >= HALF) 0.0 else 0.42 + 0.5 * cos(PI * x / HALF) + 0.08 * cos(2 * PI * x / HALF)
            (if (abs(x) < 1e-9) cut else sin(PI * x * cut) / (PI * x)) * w
        }
        val sum = taps.sum()
        FloatArray(TAPS) { (taps[it] / sum).toFloat() }
    }

    /** Son örnekler, iki kanal; halka. */
    private val left = FloatArray(TAPS * 2)
    private val right = FloatArray(TAPS * 2)
    private var head = 0

    /** Sıradaki çıkış karesinin girişteki yeri: tam ve kesirli bölüm. */
    private var next = 0L
    private var phase = 0
    private var taken = 0L

    val direct get() = rate == Pcm.RATE

    fun reset() {
        left.fill(0f)
        right.fill(0f)
        head = 0
        next = 0
        phase = 0
        taken = 0
    }

    /** Bu kadar girişten en çok kaç kare çıkar? */
    fun most(frames: Int): Int = (frames.toLong() * up / down + 2).toInt()

    /** Bir giriş karesi; hazır olan çıkış kareleri [out]'a verilir. */
    inline fun add(frame: (Int) -> Short, out: (Short, Short) -> Unit) {
        val l = frame(0)
        val r = if (inputChannels > 1) frame(1) else l
        if (direct) return out(l, r)
        push(l.toFloat(), r.toFloat())
        while (ready()) {
            pull()
            out(outLeft, outRight)
        }
    }

    /** Süzgecin içinde kalan son kareler. */
    fun finish(out: (Short, Short) -> Unit) {
        if (direct || taken == 0L) return
        repeat(HALF) {
            push(0f, 0f)
            while (ready()) {
                pull()
                out(outLeft, outRight)
            }
        }
    }

    @PublishedApi internal val inputChannels get() = channels
    @PublishedApi internal var outLeft: Short = 0
    @PublishedApi internal var outRight: Short = 0

    @PublishedApi
    internal fun push(l: Float, r: Float) {
        // İki kez yazılır ki okurken halkanın ucuna bakılmasın.
        left[head] = l
        left[head + TAPS] = l
        right[head] = r
        right[head + TAPS] = r
        head = (head + 1) % TAPS
        taken++
    }

    @PublishedApi internal fun ready() = next + HALF < taken

    @PublishedApi
    internal fun pull() {
        val taps = table[phase]
        // Halkadaki en eski örnek taken - TAPS'tir; süzgeç next - HALF + 1'den başlar.
        val from = head + (next - HALF + 1 - (taken - TAPS)).toInt()
        var l = 0f
        var r = 0f
        for (tap in 0 until TAPS) {
            val i = (from + tap).mod(TAPS)
            l += left[i] * taps[tap]
            r += right[i] * taps[tap]
        }
        outLeft = l.roundToInt().coerceIn(-32_768, 32_767).toShort()
        outRight = r.roundToInt().coerceIn(-32_768, 32_767).toShort()
        phase += down
        next += phase / up
        phase %= up
    }

    private companion object {
        const val HALF = 24
        const val TAPS = 2 * HALF
        fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
