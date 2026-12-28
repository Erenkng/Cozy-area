package com.eren.muzik.player

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Şarkının çaldığı yer. Ölçüler metre; ses bunlardan hesaplanır. */
enum class RoomPlace(
    val wide: Double, val deep: Double,
    /** Duvardan dönen sesin payı. */
    val bounce: Double,
    /** Dönerken tizin ne kadarı kalır, 0-1. */
    internal val bright: Double,
    /** Yankının sönme süresi, saniye. */
    internal val tail: Double,
    /** Yankının doğrudan sese göre gücü. */
    internal val wet: Double,
    /** Yankı ilerledikçe tizin sönmesi. */
    internal val damp: Double,
    internal val bassDb: Double = 0.0, internal val highHz: Double = 20_000.0,
) {
    OFF(4.0, 4.0, 0.0, 1.0, 0.0, 0.0, 0.0),
    CAR(1.5, 2.4, 0.45, 0.45, 0.09, 0.16, 0.55, bassDb = 5.0, highHz = 13_000.0),
    BATHROOM(2.2, 2.8, 0.88, 0.95, 1.0, 0.62, 0.12),
    LIVING(5.0, 6.5, 0.45, 0.5, 0.42, 0.22, 0.5),
    STAIRS(3.0, 9.0, 0.85, 0.85, 2.4, 0.7, 0.2),
    CLUB(16.0, 22.0, 0.4, 0.4, 0.95, 0.34, 0.55, bassDb = 6.0, highHz = 14_000.0),
    HALL(26.0, 42.0, 0.62, 0.65, 2.1, 0.5, 0.35),
    DOME(34.0, 48.0, 0.8, 0.6, 5.5, 0.85, 0.38),
    TUNNEL(8.0, 70.0, 0.9, 0.6, 3.2, 0.9, 0.42),
    STADIUM(110.0, 160.0, 0.75, 0.4, 2.6, 0.4, 0.6, bassDb = 2.5, highHz = 11_000.0),
}

/** [x] soldan sağa, [y] hoparlörden arkaya, 0-1. [amount] 0-100. */
data class RoomTuning(val place: RoomPlace = RoomPlace.OFF, val x: Float = 0.5f, val y: Float = 0.45f, val amount: Int = USUAL) {
    val on: Boolean get() = place != RoomPlace.OFF && amount > 0

    fun save(): String = "${place.name};${(x * 100).toInt()};${(y * 100).toInt()};$amount"

    companion object {
        const val USUAL = 80

        fun restore(text: String?): RoomTuning {
            val parts = text?.split(';')?.takeIf { it.size == 4 } ?: return RoomTuning()
            val place = RoomPlace.entries.find { it.name == parts[0] } ?: return RoomTuning()
            val (x, y, amount) = parts.drop(1).map { it.toIntOrNull()?.coerceIn(0, 100) ?: return RoomTuning() }
            return RoomTuning(place, x / 100f, y / 100f, amount)
        }
    }
}

/** Bir hoparlörden bir kulağa varan bir ses. */
internal class RoomPath(val speaker: Int, val ear: Int, val delay: Int, val gain: Double, val bounced: Boolean)

/**
 * Dikdörtgen bir oda: önünde iki hoparlör, içinde sen. Duvardan dönen sesler, hoparlörün duvardaki aynadaki eşinden
 * gelir gibi hesaplanır (görüntü kaynağı yöntemi); uzaklık gecikmeyi ve gücü, yön iki kulağın farkını verir.
 */
internal object RoomPaths {
    private const val SOUND = 343.0

    fun of(tuning: RoomTuning, rate: Int): List<RoomPath> {
        val place = tuning.place
        val meX = place.wide * (0.06 + 0.88 * tuning.x)
        val meY = place.deep * (0.2 + 0.74 * tuning.y)
        val close = (place.deep * 0.16).coerceAtLeast(0.6)
        // Odanın ortasında duran biri için doğrudan ses 1'dir: uzaklaşınca kısılır, yankı aynı kalır.
        val usual = place.deep * 0.5
        class Raw(val speaker: Int, val ear: Int, val seconds: Double, val gain: Double, val bounces: Int)
        val raw = mutableListOf<Raw>()
        for (speaker in 0..1) for (nx in -2..2) for (ny in -2..2) {
            val bounces = abs(nx) + abs(ny)
            if (bounces > 2) continue
            val atX = place.wide * (if (speaker == 0) 0.22 else 0.78)
            val atY = place.deep * 0.04
            val x = nx * place.wide + (if (nx % 2 == 0) atX else place.wide - atX) - meX
            val y = ny * place.deep + (if (ny % 2 == 0) atY else place.deep - atY) - meY
            val far = hypot(x, y).coerceAtLeast(close)
            val gain = (usual / far).coerceAtMost(2.2) * place.bounce.pow(bounces)
            // Yüz hoparlöre dönük: sağ artı, arkadan gelen de kendi yanından duyulur.
            val side = (x / hypot(x, y).coerceAtLeast(0.01)).coerceIn(-1.0, 1.0)
            for (ear in 0..1) {
                val toward = if (ear == 0) -side else side
                val late = 0.00026 * (sin(asin(side)) * (if (ear == 0) 1 else -1) + 1)
                raw += Raw(speaker, ear, far / SOUND + late, gain * sqrt((1 + 0.8 * toward) / 2), bounces)
            }
        }
        val first = raw.minOf { it.seconds }
        val loud = raw.maxOf { it.gain }
        return raw.filter { it.gain > loud * 0.025 && it.seconds - first < LONGEST }
            .map { RoomPath(it.speaker, it.ear, ((it.seconds - first) * rate).toInt(), it.gain, it.bounces > 0) }
    }

    /** Hesaba katılan en geç yansıma, saniye. */
    const val LONGEST = 0.85
}

/** Bir odanın sesi. Yer değişince yankı kesilmez: yalnız yansımalar yenisine kayar. */
internal class RoomVoice(tuning: RoomTuning, private val rate: Int) {
    val place = tuning.place
    var left = 0.0
        private set
    var right = 0.0
        private set

    private class Set(paths: List<RoomPath>, val amount: Double, val even: Double) {
        val ear = IntArray(paths.size) { paths[it].ear }
        val line = IntArray(paths.size) { paths[it].speaker + if (paths[it].bounced) 2 else 0 }
        val delay = IntArray(paths.size) { paths[it].delay }
        val gain = DoubleArray(paths.size) { paths[it].gain }
    }

    private fun set(tuning: RoomTuning): Set {
        val paths = RoomPaths.of(tuning, rate)
        val direct = paths.sumOf { it.gain * it.gain } / 2
        // Neresi seçilirse seçilsin aynı yükseklikte duyulsun.
        return Set(paths, tuning.amount / 100.0, 1 / sqrt(direct + place.wet * place.wet))
    }

    private var now = set(tuning)
    private var next: Set? = null
    private var slide = 0.0
    private val slideStep = 1.0 / (rate * 0.07)

    /** Yalnız konum ya da miktar değişti. Önceki kayma bitmediyse false; yine denenir. */
    fun move(tuning: RoomTuning): Boolean {
        if (next != null) return false
        next = set(tuning)
        slide = 0.0
        return true
    }

    /** Dört geçmiş: iki hoparlörün sesi ve duvarda boğulmuş hâli. */
    private val size = (rate * (RoomPaths.LONGEST + 0.01)).toInt()
    private val past = Array(4) { FloatArray(size) }
    private var at = 0
    private val dull = DoubleArray(2)

    // Yankı: sekiz gecikme, birbirine Householder matrisiyle bağlı.
    private val stretch = (sqrt(place.wide * place.deep) / 9.0).coerceIn(0.32, 2.6)
    private val lines = Array(8) { DoubleArray((LENGTHS[it] * stretch * rate / 48_000).toInt().coerceAtLeast(8)) }
    private val spots = IntArray(8)
    private val soft = DoubleArray(8)
    private val out = DoubleArray(8)
    private val keep = DoubleArray(8) { 10.0.pow(-3.0 * lines[it].size / rate / place.tail.coerceAtLeast(0.02)) }
    private val feed = DoubleArray(8) { sqrt((1 - keep[it] * keep[it]).coerceAtLeast(0.0001) / 4) }
    private val poles = Array(2) {
        listOfNotNull(
            Pole(rate, 75.0, 0.8, Pole.BUMP, place.bassDb).takeIf { place.bassDb > 0 },
            Pole(rate, place.highHz, 0.7, Pole.LOW_PASS).takeIf { place.highHz < 19_000 },
        ).toTypedArray()
    }

    fun pass(l: Double, r: Double) {
        var a = l
        var b = r
        for (pole in poles[0]) a = pole.pass(a)
        for (pole in poles[1]) b = pole.pass(b)
        dull[0] += (a - dull[0]) * place.bright
        dull[1] += (b - dull[1]) * place.bright
        past[0][at] = a.toFloat()
        past[1][at] = b.toFloat()
        past[2][at] = dull[0].toFloat()
        past[3][at] = dull[1].toFloat()

        var sum = 0.0
        for (i in 0 until 8) {
            val heard = lines[i][spots[i]]
            soft[i] = heard * (1 - place.damp) + soft[i] * place.damp
            out[i] = soft[i]
            sum += soft[i]
        }
        val back = sum / 4
        var lateLeft = 0.0
        var lateRight = 0.0
        for (i in 0 until 8) {
            val into = if (i % 2 == 0) dull[0] else dull[1]
            lines[i][spots[i]] = into * feed[i] + (out[i] - back) * keep[i]
            if (++spots[i] == lines[i].size) spots[i] = 0
            if (i % 2 == 0) lateLeft += out[i] * SIGNS[i] else lateRight += out[i] * SIGNS[i]
        }

        gather(now, l, r, lateLeft, lateRight)
        next?.let { fresh ->
            val oldLeft = left
            val oldRight = right
            gather(fresh, l, r, lateLeft, lateRight)
            left = oldLeft + (left - oldLeft) * slide
            right = oldRight + (right - oldRight) * slide
            slide += slideStep
            if (slide >= 1) {
                now = fresh
                next = null
            }
        }
        if (++at == size) at = 0
    }

    private fun gather(set: Set, l: Double, r: Double, lateLeft: Double, lateRight: Double) {
        var a = 0.0
        var b = 0.0
        for (i in set.gain.indices) {
            var spot = at - set.delay[i]
            if (spot < 0) spot += size
            val heard = past[set.line[i]][spot] * set.gain[i]
            if (set.ear[i] == 0) a += heard else b += heard
        }
        val wet = place.wet
        a = (a + lateLeft * wet) * set.even
        b = (b + lateRight * wet) * set.even
        left = limit(l + (a - l) * set.amount)
        right = limit(r + (b - r) * set.amount)
    }

    private companion object {
        /** 48 bin örnekte, dokuz metrelik oda için; ortak bölenleri yok. */
        val LENGTHS = intArrayOf(1031, 1327, 1523, 1801, 2089, 2351, 2687, 3001)
        val SIGNS = doubleArrayOf(1.0, 1.0, -1.0, -1.0, 1.0, -1.0, 1.0, 1.0)
    }
}

/** Tavana yaklaşan ses yumuşar, taşmaz. */
internal fun limit(x: Double): Double {
    val high = abs(x)
    if (high <= KNEE) return x
    val y = KNEE + (1 - KNEE) * tanh((high - KNEE) / (1 - KNEE))
    return if (x < 0) -y else y
}

private const val KNEE = 0.82

/** Odanın çalan sese uygulanması. Oda değişince eskisi yenisine erir; yer değişince kayar. */
class RoomFlow(private val rate: Int, private val channels: Int) {
    private var applied: RoomTuning? = null
    private var voice: RoomVoice? = null
    private var old: RoomVoice? = null
    private var fade = 1.0
    private val step = 1.0 / (rate * 0.2)

    /** Ses hiç değişmeyecekse true. */
    fun idle(wanted: RoomTuning): Boolean {
        val before = applied
        if (fade >= 1 && before != wanted) {
            val voice = voice
            if (voice != null && wanted.on && voice.place == wanted.place) {
                if (voice.move(wanted)) applied = wanted
            } else if (before == null || before.on || wanted.on) {
                old = voice
                fade = if (before == null) 1.0 else 0.0
                this.voice = if (wanted.on) RoomVoice(wanted, rate) else null
                applied = wanted
            }
        }
        return voice == null && fade >= 1
    }

    /** [frame] bir karenin örnekleri; yerinde değişir. */
    fun pass(frame: DoubleArray) {
        val l = frame[0] / FULL
        val r = if (channels > 1) frame[1] / FULL else l
        var a = l
        var b = r
        voice?.let { it.pass(l, r); a = it.left; b = it.right }
        if (fade < 1) {
            var c = l
            var d = r
            old?.let { it.pass(l, r); c = it.left; d = it.right }
            a = c + (a - c) * fade
            b = d + (b - d) * fade
            fade += step
            if (fade >= 1) {
                fade = 1.0
                old = null
            }
        }
        if (channels > 1) {
            frame[0] = a * FULL
            frame[1] = b * FULL
        } else frame[0] = (a + b) / 2 * FULL
    }

    private companion object { const val FULL = 32_768.0 }
}
