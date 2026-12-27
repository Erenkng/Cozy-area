package com.eren.muzik.deck

import com.eren.muzik.mix.Pcm
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.tanh

/** Basılı tutulan tuşlar. */
enum class DeckPad { STUTTER, REVERSE, SCRATCH, ECHO }

/**
 * Elle çevrilen plak. Ses iş parçacığı [render] ile çeker; denetimler başka parçacıktan değişebilir. Yerler şarkının kare
 * numarasıdır (48 kHz). [beat] bir vuruşun karesi, [first] bir vuruşun yeri, [gainDb] eşit sesin kazancı.
 */
class DeckEngine(@Volatile private var tape: Pcm, at: Double, private val beat: Double, private val first: Double, private val length: Long, gainDb: Double = 0.0) {
    private val scale = 10.0.pow(gainDb / 20) / 32_768

    /** Motor dönüyor mu? Durunca plak yavaşlayarak durur. */
    @Volatile var motor = true

    /** -1 yalnız bas, 0 süzgeç yok, 1 yalnız tiz. */
    @Volatile var filter = 0f

    /** Döngünün vuruşu; sıfırsa döngü yok. */
    @Volatile var loop = 0.0
    @Volatile private var held: Set<DeckPad> = emptySet()

    /** Parmak plaktayken plağın olması gereken yer. */
    @Volatile private var hand: Double? = null
    @Volatile private var fresh: Pcm? = null

    /** Kulağa giden yer; ekran da buradan çizer. */
    @Volatile var place = at
        private set
    @Volatile var speed = 1.0
        private set

    fun grab() {
        hand = place
    }

    /** Parmağın plağı [frames] kare çevirmesi; geri çevirmek eksidir. */
    fun turn(frames: Double) {
        hand = ((hand ?: return) + frames).coerceIn(0.0, length - 1.0)
    }

    fun letGo() {
        hand = null
    }

    @Synchronized
    fun press(pad: DeckPad, down: Boolean) {
        held = if (down) held + pad else held - pad
    }

    /** Şarkının başka bir bölümü; aynı yerden, duyulmadan devralır. */
    fun swap(next: Pcm) {
        fresh = next
    }

    private var pos = at

    /** Tuş basılıyken şarkının asıl olacağı yer; bırakınca oraya dönülür. */
    private var ghost = -1.0
    private var due = false
    private var pad: DeckPad? = null
    private var padAt = 0L
    private var from = 0.0
    private var span = 0.0
    private var looped = 0.0

    /** Atlama yerlerinde eski kafanın kısa ömrü. */
    private var old = 0.0
    private var oldLeft = 0
    private var swapLeft = 0
    private val sound = DoubleArray(2)
    private val state = DoubleArray(4)
    private var tilt = 0.0
    private var g = 0.0
    private val line = DoubleArray(2 * (beat * 0.75).toInt().coerceIn(2_000, 60_000))
    private var tick = 0L

    /** Önceki atlamanın izi silinmeden yenisi yapılmaz, yoksa çıtlar; bir sonraki karede yeniden denenir. */
    private fun jump(to: Double) {
        if (oldLeft > 0) return
        old = pos
        oldLeft = SEAM
        pos = to
    }

    private fun grid(at: Double, step: Double) = first + floor((at - first) / step) * step

    fun render(out: ShortArray, frames: Int = out.size / 2) {
        fresh?.let { if (swapLeft == 0) swapLeft = SWAP }
        for (n in 0 until frames) {
            read(tape, pos)
            var l = sound[0]
            var r = sound[1]
            if (swapLeft > 0) {
                val next = fresh!!
                val part = 1 - --swapLeft / SWAP.toDouble()
                read(next, pos)
                l += (sound[0] - l) * part
                r += (sound[1] - r) * part
                if (swapLeft == 0) {
                    tape = next
                    if (fresh === next) fresh = null
                }
            }
            if (oldLeft > 0) {
                val part = --oldLeft / SEAM.toDouble()
                read(tape, old)
                old += speed
                l += (sound[0] - l) * part
                r += (sound[1] - r) * part
            }
            // İğne plağın hızını duyar: duran plak ses vermez.
            val drive = (abs(speed) / 0.12).coerceAtMost(1.0)
            sift(0, l * drive).let { l = it }
            sift(1, r * drive).let { r = it }
            val i = ((tick * 2) % line.size).toInt()
            val send = if (DeckPad.ECHO in held) 0.75 else 0.0
            val backL = line[i]
            val backR = line[i + 1]
            // Yankı yanlara sıçrar.
            line[i] = l * send + backR * 0.58
            line[i + 1] = r * send + backL * 0.58
            out[2 * n] = bend(l + backL)
            out[2 * n + 1] = bend(r + backR)
            tick++
            steer()
        }
        place = pos
    }

    private fun steer() {
        val hold = hand
        val now = if (hold != null) null else PADS.firstOrNull { it in held }
        if (now != pad) {
            if (now != null) {
                if (ghost < 0) ghost = pos
                due = false
                padAt = tick
                if (now == DeckPad.STUTTER) {
                    span = beat / 4
                    from = grid(pos, span)
                }
            } else if (hold == null) due = true else ghost = -1.0
            pad = now
        }
        if (due && oldLeft == 0) {
            due = false
            jump(ghost)
            ghost = -1.0
        }
        val want: Double
        val ease: Double
        when {
            hold != null -> {
                want = ((hold - pos) / (0.022 * Pcm.RATE)).coerceIn(-9.0, 9.0)
                ease = 0.006
            }
            pad == DeckPad.SCRATCH -> {
                // Yarım vuruşta bir ileri bir geri: bileğin yaptığı.
                want = 2.6 * sin(2 * PI * (tick - padAt) / (beat / 2))
                ease = 0.02
            }
            pad == DeckPad.REVERSE -> {
                want = -1.0
                ease = 0.004
            }
            motor -> {
                want = 1.0
                ease = 0.0004
            }
            else -> {
                want = 0.0
                ease = 0.00012
            }
        }
        speed += (want - speed) * ease
        // Hız tam bire oturur ki şarkı aynen çalsın.
        if (hold == null && abs(want - speed) < 0.0005) speed = want
        pos += speed
        if (ghost >= 0 && motor) ghost += 1.0
        when {
            hold != null || pad == DeckPad.SCRATCH || pad == DeckPad.REVERSE -> Unit
            pad == DeckPad.STUTTER -> if (pos >= from + span) jump(pos - span)
            loop > 0 -> {
                if (looped != loop) {
                    val size = loop * beat
                    // Süren döngü kısalınca aynı yerden başlar, yeni döngü vuruş başından.
                    if (looped == 0.0) from = grid(pos, minOf(loop, 1.0) * beat)
                    looped = loop
                    span = size
                } else if (span != loop * beat) {
                    // Kekeleme döngünün ölçülerini bozmuş olabilir.
                    span = loop * beat
                    from = grid(pos, minOf(loop, 1.0) * beat)
                }
                if (pos >= from + span) jump(from + (pos - from).mod(span))
                else if (pos < from - beat) from = grid(pos, minOf(loop, 1.0) * beat)
            }
            else -> looped = 0.0
        }
        if (pos < 0) pos = 0.0
        if (pos > length - 1) pos = length - 1.0
        if (ghost > length - 1) ghost = length - 1.0
    }

    /** Dört noktadan geçen eğri; hız birken örneğin kendisi. */
    private fun read(from: Pcm, at: Double) {
        val whole = floor(at)
        val t = at - whole
        val i = (whole - from.start).toInt()
        for (c in 0..1) {
            fun s(k: Int) = if (k in 0 until from.frames) from.samples[2 * k + c] * scale else 0.0
            sound[c] = if (t == 0.0) s(i) else {
                val a = s(i - 1)
                val b = s(i)
                val d = s(i + 1)
                val e = s(i + 2)
                b + 0.5 * t * (d - a + t * (2 * a - 5 * b + 4 * d - e + t * (3 * (b - d) + e - a)))
            }
        }
    }

    private fun sift(c: Int, x: Double): Double {
        if (c == 0 && tick % 32 == 0L) {
            tilt += (filter - tilt) * 0.06
            if (abs(tilt) < 0.004 && filter == 0f) tilt = 0.0
            val hz = if (tilt < 0) 18_000 * 0.012.pow(-tilt) else 24 * 260.0.pow(tilt)
            g = tan(PI * hz.coerceIn(20.0, 20_000.0) / Pcm.RATE)
        }
        val i = 2 * c
        // Kesim yerinde hafif bir tepe: süzgecin süpürülüşü duyulsun.
        val k = 0.9
        val a1 = 1 / (1 + g * (g + k))
        val v3 = x - state[i + 1]
        val v1 = a1 * state[i] + g * a1 * v3
        val v2 = state[i + 1] + g * a1 * state[i] + g * g * a1 * v3
        state[i] = 2 * v1 - state[i]
        state[i + 1] = 2 * v2 - state[i + 1]
        if (tilt == 0.0) return x
        val wet = if (tilt < 0) v2 else x - k * v1 - v2
        return x + (wet - x) * (abs(tilt) / 0.08).coerceAtMost(1.0)
    }

    private fun bend(x: Double): Short {
        val y = if (abs(x) <= 0.9) x else (if (x < 0) -1 else 1) * (0.9 + 0.1 * tanh((abs(x) - 0.9) / 0.1))
        return (y * 32_768).toInt().coerceIn(-32_768, 32_767).toShort()
    }

    companion object {
        /** Plak dakikada 33⅓ döner: bir derecenin karesi. */
        const val DEGREE = Pcm.RATE / 200.0
        private const val SEAM = 192
        private const val SWAP = 960
        private val PADS = listOf(DeckPad.SCRATCH, DeckPad.REVERSE, DeckPad.STUTTER)
    }
}
