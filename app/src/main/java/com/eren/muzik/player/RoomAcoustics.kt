package com.eren.muzik.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Oda akustiğinin hesapları; Android'siz. Basınç, noktasal kaynağın bir metredeki sesi 1 olacak biçimde ölçülür, bütün
 * parçalar (yansıma, dağınık yankı, rezonans) aynı birimdedir. Kaynaklar docs/mimari.md 0.48.0 bölümünde.
 */
internal object Acoustics {
    /** Ses hızı, 20 °C. */
    const val C = 343.0

    /** Oktav bantlarının ortaları. */
    val BANDS = doubleArrayOf(63.0, 125.0, 250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0, 16_000.0)

    /** Havanın yuttuğu, enerji için 1/metre (ISO 9613-1; 20 °C, %50 nem, 1 atm). */
    fun air(hz: Double): Double {
        val t = 293.15
        val t0 = 293.15
        val steam = 10.0.pow(-6.8346 * (273.16 / t).pow(1.261) + 4.6151)
        val h = 50 * steam
        val oxygen = 24 + 4.04e4 * h * (0.02 + h) / (0.391 + h)
        val nitrogen = (t / t0).pow(-0.5) * (9 + 280 * h * exp(-4.170 * ((t / t0).pow(-1.0 / 3) - 1)))
        val db = 8.686 * hz * hz * (
            1.84e-11 * sqrt(t / t0) + (t / t0).pow(-2.5) *
                (0.01275 * exp(-2_239.1 / t) / (oxygen + hz * hz / oxygen) + 0.1068 * exp(-3_352.0 / t) / (nitrogen + hz * hz / nitrogen))
            )
        return db / 4.343
    }

    /** Hoparlörün yöneltmesi: pes her yana, tiz öne. [front] çıkış yönünün kosinüsü. */
    fun beam(hz: Double, front: Double): Double {
        val focus = focus(hz)
        return (1 - focus) + focus * ((1 + front) / 2).pow(1.5)
    }

    private fun focus(hz: Double) = ((log2(hz / 200)) / 4.5).coerceIn(0.0, 0.92)

    /** Hoparlörün bütün yönlere verdiği enerjinin, önüne verdiğine oranı (1/Q). */
    fun spill(hz: Double): Double {
        var sum = 0.0
        val n = 60
        for (i in 0 until n) beam(hz, (i + 0.5) / n * 2 - 1).let { sum += it * it }
        return sum / n
    }

    /** [hz]'in bantlardaki payı: komşu iki bant arasında yumuşak geçer, toplamı hep 1. */
    fun share(band: Int, hz: Double): Double {
        val at = log2(hz.coerceAtLeast(1.0) / BANDS[0]).coerceIn(0.0, BANDS.size - 1.0)
        val off = abs(at - band)
        return if (off >= 1) 0.0 else cos(PI / 2 * off).let { it * it }
    }

    /** Bantlarda verilen değerin [hz]'deki hali. */
    fun at(values: DoubleArray, hz: Double): Double {
        var sum = 0.0
        for (b in values.indices) sum += values[b] * share(b, hz)
        return sum
    }
}

/** Yüzeylerin ölçülmüş yutma katsayıları, 125-8000 Hz (Vorländer, Auralization; Pyroomacoustics tablosundan). */
internal enum class Surface(vararg measured: Double) {
    TILE(0.01, 0.01, 0.01, 0.02, 0.02, 0.02, 0.02),
    CONCRETE(0.01, 0.01, 0.02, 0.02, 0.02, 0.05, 0.05),
    ROUGH(0.02, 0.03, 0.03, 0.03, 0.04, 0.07, 0.07),
    PLASTER(0.01, 0.02, 0.02, 0.03, 0.03, 0.04, 0.04),
    BOARD(0.15, 0.10, 0.06, 0.04, 0.04, 0.05, 0.05),
    WOOD(0.18, 0.12, 0.10, 0.09, 0.08, 0.07, 0.07),
    PANEL(0.27, 0.23, 0.22, 0.15, 0.10, 0.07, 0.06),
    GLASS(0.10, 0.05, 0.04, 0.03, 0.03, 0.03, 0.03),
    CARPET(0.03, 0.09, 0.25, 0.31, 0.33, 0.44, 0.44),
    SEATS(0.44, 0.60, 0.77, 0.89, 0.82, 0.70, 0.70),
    AUDIENCE(0.60, 0.74, 0.88, 0.96, 0.93, 0.85, 0.85),
    CROWD(0.26, 0.46, 0.87, 0.99, 0.99, 0.99, 0.99),
    CURTAIN(0.06, 0.10, 0.38, 0.63, 0.70, 0.73, 0.73),

    /** Havuzun yüzeyi: ses neredeyse olduğu gibi döner. */
    WATER(0.01, 0.01, 0.01, 0.02, 0.02, 0.02, 0.03),

    /** Açık yan: giden ses dönmez. */
    OPEN(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0),
    ;

    /** [Acoustics.BANDS] sırasında; ölçülmeyen iki uç komşusunun değerini alır. */
    val absorbs = DoubleArray(9) { measured[(it - 1).coerceIn(0, 6)] }
}

/**
 * Bir hoparlör: yeri odanın payı olarak ([x] soldan sağa, [y] önden arkaya), yüksekliği metre. [side] hangi kanalı çaldığı,
 * [faceX] ve [faceY] baktığı yön, [wait] elektronik gecikmesi (saniye): arkadaki kule öndekini bekler.
 */
internal class Speaker(val x: Double, val y: Double, val high: Double, val side: Int, val gain: Double = 1.0, val faceX: Double = 0.0, val faceY: Double = 1.0, val wait: Double = 0.0) {
    fun copy(gain: Double) = Speaker(x, y, high, side, gain, faceX, faceY, wait)
}

/**
 * Bir yerin fiziği. Ölçüler metre. [soft] içindeki yumuşak eşya ve insanlar, metrekare; [softness] onların cinsi.
 * [stiff] kapı, pencere, dolap gibi hafif yapılar, metrekare.
 * [rough] duvarların sesi ne kadar dağıttığı. Hoparlörler ön duvarda, dinleyen onlara dönük.
 */
internal class RoomSpec(
    val wide: Double, val deep: Double, val high: Double,
    val floor: Surface, val ceiling: Surface, val sides: Surface, val front: Surface, val back: Surface,
    val soft: Double, val softness: Surface, val stiff: Double, val rough: Double, speakerHigh: Double, val earHigh: Double,
    /** Böyle yerlerde ölçülmüş 60 dB sönme süreleri, [Acoustics.BANDS] sırasında; varsa eşyanın yuttuğu buna göre bulunur. */
    measured: DoubleArray? = null,
    speakers: List<Speaker>? = null,
    /** Derin basın kaç dB açık olduğu: kulüp ve stadyum sistemleri böyle ayarlanır. */
    private val bass: Double = 0.0,
) {
    val volume = wide * deep * high

    /** Her kanalın toplam gücü 1'dir. */
    val speakers: List<Speaker> = (speakers ?: listOf(Speaker(0.22, 0.04, speakerHigh, 0), Speaker(0.78, 0.04, speakerHigh, 1))).let { all ->
        all.map { one -> one.copy(one.gain / sqrt(all.filter { it.side == one.side }.sumOf { it.gain * it.gain })) }
    }

    /** Basın [hz]'deki kazancı: 60 Hz altında tam, 200 Hz'de biter. */
    fun boost(hz: Double) = if (bass == 0.0) 1.0 else 10.0.pow(bass / 20 * ((log2(200 / hz.coerceAtLeast(1.0))) / log2(200 / 60.0)).coerceIn(0.0, 1.0))

    /** Odada kalan ses enerjisi, bant bant. */
    val fading: List<RoomFading> by lazy {
        val walls = RoomFading.trace(this, bare = measured != null)
        if (measured == null) walls else walls.mapIndexed { b, one -> one.steeper(furniture[b] * Acoustics.C / (4 * volume)) }
    }

    /** Ölçülen süreye varmak için eşyanın yutması gereken alan; duvarlar zaten çabuk söndürüyorsa sıfır. */
    private val furniture: DoubleArray by lazy {
        if (measured == null) DoubleArray(9) { soft * softness.absorbs[it] + stiff * Surface.PANEL.absorbs[it] }
        else RoomFading.trace(this, bare = true).mapIndexed { b, one -> one.extra(measured[b]) * 4 * volume / Acoustics.C }.toDoubleArray()
    }

    /** Bantlarda yankının 60 dB sönme süresi; ölçümlerdeki gibi 5-35 dB arasından. */
    val decay: DoubleArray by lazy { DoubleArray(9) { fading[it].time } }

    /** Eşyanın, insanların ve kapı, pencere, dolap gibi hafif yapıların yuttuğu alan. Hafif yapılar pesi yutar. */
    fun objects(band: Int) = furniture[band]

    /** Tek tek yansımaların yerini dağınık yankıya bıraktığı an, saniye (Polack: √V ms); küçük odada en az 40 ms, arabada 22 ms. */
    val mixing = (sqrt(volume) / 1_000 * 1.2).coerceIn(if (volume < 8) 0.022 else 0.040, 0.60)

    /** Tek tek yansımaların bittiği an: en arkadakine ses vardıktan [mixing] sonra. */
    val shown: Double by lazy { mixing + RoomSeat(this, 0.5, 1.0).first }

    /** Bunun altında oda tek tek rezonanslarla çalışır (Schroeder), Hz; büyük yerde 0. */
    val modal: Double by lazy {
        val schroeder = 2_000 * sqrt(decay[3] / volume)
        // Yanı açık yerde duran dalga kurulamaz.
        if (schroeder < 55 || front == Surface.OPEN || back == Surface.OPEN || ceiling == Surface.OPEN) return@lazy 0.0
        // Rezonans sayısı hacim ve frekansın küpüyle artar; hesap sınırlı tutulur.
        val most = (3 * MODES * Acoustics.C.pow(3) / (4 * PI * volume)).pow(1.0 / 3) / 1.25
        minOf(schroeder, 250.0, most)
    }

    companion object {
        const val MODES = 90
    }
}

/**
 * Odadaki enerjinin zamanla azalması. Sabine ve Eyring formülleri sesin yönünü bilmez; oysa dolu salonda aşağı giden ses
 * hemen yutulur, yan duvarlar arasındaki uzun yaşar. Bunun için ışın izleme kullanılır: hoparlörden her yöne ses ışını
 * çıkar, duvardan duvara gider, her çarpmada yüzeyin yuttuğu kadar azalır, pürüzlü yüzeyde Lambert yasasıyla saçılır.
 * [all] kalan enerjinin, [clean] hiç saçılmamış olanın doğal logaritması; [step] saniyede bir, başta sıfır.
 */
internal class RoomFading(private val step: Double, private val all: DoubleArray, private val clean: DoubleArray) {
    fun all(t: Double) = read(all, t)
    fun clean(t: Double) = read(clean, t)

    private fun read(line: DoubleArray, t: Double): Double {
        val at = t / step
        val i = at.toInt().coerceIn(0, line.size - 2)
        return line[i] + (line[i + 1] - line[i]) * (at - i)
    }

    /** 60 dB sönme süresi. */
    val time: Double = lasts(0.0)

    /** Saniyede [slope] daha hızlı sönerse 60 dB süresi: 5 ile 35 dB arasından. */
    private fun lasts(slope: Double): Double {
        val db = ln(10.0) / 10
        fun at(level: Double): Double {
            for (i in 1 until all.size) {
                val now = all[i] - slope * i * step
                if (now < level) { val before = all[i - 1] - slope * (i - 1) * step; return (i - 1 + (before - level) / (before - now)) * step }
            }
            return all.size * step
        }
        return (at(-35 * db) - at(-5 * db)) * 2
    }

    /** Süreyi [wanted] yapan ek sönme. */
    fun extra(wanted: Double): Double {
        if (time <= wanted) return 0.0
        var low = 0.0
        var high = 60 * ln(10.0) / 10 / wanted * 2
        repeat(40) { val middle = (low + high) / 2; if (lasts(middle) > wanted) low = middle else high = middle }
        return high
    }

    fun steeper(slope: Double) = if (slope == 0.0) this else RoomFading(step, DoubleArray(all.size) { all[it] - slope * it * step }, DoubleArray(clean.size) { clean[it] - slope * it * step })

    companion object {
        private const val RAYS = 3_000
        private const val STEPS = 600

        /** Işınların yolu bütün bantlar için birdir; her bant kendi yutulmasını taşır. */
        /** [bare]: eşyasız, yalnız duvarlar ve hava. */
        fun trace(spec: RoomSpec, rays: Int = RAYS, bare: Boolean = false): List<RoomFading> {
            val size = doubleArrayOf(spec.wide, spec.deep, spec.high)
            val near = listOf(spec.sides, spec.front, spec.floor)
            val far = listOf(spec.sides, spec.back, spec.ceiling)
            val stays = Array(6) { w -> DoubleArray(9) { 1 - (if (w < 3) near[w] else far[w - 3]).absorbs[it] } }
            val constant = DoubleArray(9) { Acoustics.C * ((if (bare) 0.0 else spec.objects(it)) / (4 * spec.volume) + Acoustics.air(Acoustics.BANDS[it])) }
            // Süre, en uzun yankının kabaca 50 dB'ine yeter (Eyring).
            val area = 2 * (size[0] * size[1] + size[0] * size[2] + size[1] * size[2])
            val longest = (0 until 9).maxOf { b ->
                val walls = size[0] * size[1] * (2 - stays[2][b] - stays[5][b]) + size[1] * size[2] * (2 - stays[0][b] - stays[3][b]) + size[0] * size[2] * (2 - stays[1][b] - stays[4][b])
                1 / (Acoustics.C * area / (4 * spec.volume) * -ln(1 - (walls / area).coerceAtMost(0.98)) + constant[b])
            } * 13
            val step = longest / STEPS
            val all = Array(9) { DoubleArray(STEPS) }
            val clean = Array(9) { DoubleArray(STEPS) }
            val dice = java.util.SplittableRandom(11)
            val at = DoubleArray(3)
            val way = DoubleArray(3)
            val energy = DoubleArray(9)
            for (ray in 0 until rays) {
                val from = spec.speakers[ray % spec.speakers.size]
                at[0] = spec.wide * from.x
                at[1] = spec.deep * from.y
                at[2] = from.high
                // Küreye eşit dağılan yönler (Fibonacci).
                way[2] = 1 - 2 * (ray + 0.5) / rays
                val turn = ray * 2.399963229728653
                sqrt(1 - way[2] * way[2]).let { way[0] = it * cos(turn); way[1] = it * sin(turn) }
                energy.fill(1.0)
                var straight = true
                var time = 0.0
                var tick = 0
                while (tick < STEPS) {
                    var hit = 0
                    var far0 = Double.MAX_VALUE
                    for (a in 0..2) {
                        val d = if (way[a] > 1e-9) (size[a] - at[a]) / way[a] else if (way[a] < -1e-9) -at[a] / way[a] else Double.MAX_VALUE
                        if (d < far0) { far0 = d; hit = a }
                    }
                    time += far0 / Acoustics.C
                    while (tick < STEPS && tick * step <= time) {
                        for (b in 0 until 9) {
                            all[b][tick] += energy[b]
                            if (straight) clean[b][tick] += energy[b]
                        }
                        tick++
                    }
                    for (a in 0..2) at[a] = (at[a] + way[a] * far0).coerceIn(0.0, size[a])
                    val up = way[hit] > 0
                    val keeps = stays[if (up) hit + 3 else hit]
                    var most = 0.0
                    for (b in 0 until 9) { energy[b] *= keeps[b]; if (energy[b] > most) most = energy[b] }
                    if (most < 1e-9) break
                    way[hit] = -way[hit]
                    if (dice.nextDouble() < spec.rough) {
                        straight = false
                        val out = sqrt(dice.nextDouble())
                        val side = sqrt(1 - out * out)
                        val round = dice.nextDouble() * 2 * PI
                        way[hit] = if (up) -out else out
                        way[(hit + 1) % 3] = side * cos(round)
                        way[(hit + 2) % 3] = side * sin(round)
                    }
                }
            }
            return List(9) { b ->
                fun left(sums: DoubleArray, i: Int) = ln((sums[i] / rays).coerceAtLeast(1e-300)) - constant[b] * i * step
                val whole = DoubleArray(STEPS) { left(all[b], it) }
                // Birkaç ışının kaldığı dipte eğri titrer; oradan sonrası önceki eğimle uzatılır.
                val calm = whole.indexOfFirst { it < -10.4 }.takeIf { it > 0 } ?: (STEPS - 1)
                val before = whole.indexOfFirst { it < -5.8 }.takeIf { it in 0 until calm } ?: (calm / 2)
                val slope = (whole[calm] - whole[before]) / (calm - before)
                val end = maxOf(STEPS, calm + (12 / -slope).toInt().coerceAtMost(4 * STEPS))
                RoomFading(step, DoubleArray(end) { if (it <= calm) whole[it] else whole[calm] + slope * (it - calm) }, DoubleArray(end) { if (it < STEPS) left(clean[b], it) else -700.0 })
            }
        }
    }
}

/**
 * Kulak kepçesi, kafa ve omuzun sese yaptığı: York Üniversitesi'nin SADIE ölçümleri (KEMAR manken, Apache 2.0). Tabloda 400
 * yönün sol kulak cevabı ve kafanın ortasına göre gecikmesi vardır; sağ kulak aynadaki yöndür. Dağınık seste ortalaması
 * düzdür ki kulaklığın rengi üstüne binmesin. Hazırlayan betik docs/arastirma/bas.py.
 */
internal class Head private constructor(rate: Int) {
    private val count: Int
    private val x: DoubleArray
    private val y: DoubleArray
    private val z: DoubleArray

    /** Gecikme, saniye. */
    val late: DoubleArray

    /** [SIZE] boyundaki dönüşümün ilk yarısı, gerçel ve sanal art arda. */
    val tones: Array<DoubleArray>
    private val alike: DoubleArray

    init {
        val bytes = java.io.DataInputStream(Head::class.java.getResourceAsStream("/bas.bin")!!.buffered())
        bytes.use {
            it.readInt()
            count = it.readShort().toInt()
            val taps = it.readShort().toInt()
            val scale = it.readFloat().toDouble()
            x = DoubleArray(count)
            y = DoubleArray(count)
            z = DoubleArray(count)
            late = DoubleArray(count)
            val half = SIZE / 2
            // Tablo 48 kHz'dedir; tonlar hangi hızda çalınıyorsa onun frekanslarında okunur.
            val cosines = DoubleArray((half + 1) * taps)
            val sines = DoubleArray((half + 1) * taps)
            for (k in 0..half) for (n in 0 until taps) {
                val turn = -2 * PI * minOf(k * rate.toDouble() / SIZE, 23_000.0) / 48_000 * n
                cosines[k * taps + n] = cos(turn)
                sines[k * taps + n] = sin(turn)
            }
            tones = Array(count) { i ->
                z[i] = 1 - 2 * (i + 0.5) / count
                val around = i * 2.399963229728653
                sqrt(1 - z[i] * z[i]).let { r -> x[i] = r * cos(around); y[i] = r * sin(around) }
                late[i] = it.readFloat().toDouble()
                val line = DoubleArray(taps) { _ -> it.readShort() * scale }
                DoubleArray(2 * (half + 1)).also { out ->
                    for (k in 0..half) {
                        var re = 0.0
                        var im = 0.0
                        for (n in 0 until taps) { re += line[n] * cosines[k * taps + n]; im += line[n] * sines[k * taps + n] }
                        out[2 * k] = re
                        out[2 * k + 1] = im
                    }
                }
            }
        }
        // Her yönden eşit gelen seste iki kulağın benzerliği; ölçümden.
        val mirror = IntArray(count) { nearest(-x[it], y[it], z[it]) }
        alike = DoubleArray(SIZE / 2 + 1) { k ->
            var both = 0.0
            var a = 0.0
            var b = 0.0
            for (i in 0 until count) {
                val l = tones[i]
                val r = tones[mirror[i]]
                val turn = 2 * PI * k * rate / SIZE * (late[i] - late[mirror[i]])
                val re = l[2 * k] * r[2 * k] + l[2 * k + 1] * r[2 * k + 1]
                val im = l[2 * k + 1] * r[2 * k] - l[2 * k] * r[2 * k + 1]
                both += re * cos(turn) + im * sin(turn)
                a += l[2 * k] * l[2 * k] + l[2 * k + 1] * l[2 * k + 1]
                b += r[2 * k] * r[2 * k] + r[2 * k + 1] * r[2 * k + 1]
            }
            (both / sqrt(a * b).coerceAtLeast(1e-12)).coerceIn(-1.0, 1.0)
        }
    }

    private val step = rate.toDouble() / SIZE
    fun alike(hz: Double): Double = (hz / step).let { at -> at.toInt().coerceIn(0, SIZE / 2 - 1).let { i -> alike[i] + (alike[i + 1] - alike[i]) * (at - i).coerceIn(0.0, 1.0) } }

    /** Sesin geldiği yöne en yakın ölçüm: [toRight] sağa, [ahead] öne, [up] yukarı. */
    fun nearest(toRight: Double, ahead: Double, up: Double): Int {
        // Yönler yukarıdan aşağı dizilidir; yalnız yakın yüksekliktekilere bakılır.
        val middle = ((1 - up) / 2 * count).toInt()
        val wide = (0.13 * count).toInt()
        var best = 0
        var most = -2.0
        for (i in (middle - wide).coerceAtLeast(0) until (middle + wide).coerceAtMost(count)) {
            val near = x[i] * toRight + y[i] * ahead + z[i] * up
            if (near > most) { most = near; best = i }
        }
        return best
    }

    companion object {
        const val SIZE = 256
        private var last: Pair<Int, Head>? = null

        @Synchronized
        fun at(rate: Int): Head = last?.takeIf { it.first == rate }?.second ?: Head(rate).also { last = rate to it }
    }
}

/** Nokta, metre: sağa, geriye, yukarı. */
internal class Spot(val x: Double, val y: Double, val z: Double)

/** Dinleyenin ve hoparlörlerin yeri. */
internal class RoomSeat(spec: RoomSpec, x: Double, y: Double) {
    constructor(spec: RoomSpec, tuning: RoomTuning) : this(spec, tuning.x.toDouble(), tuning.y.toDouble())

    val me = Spot(spec.wide * (0.06 + 0.88 * x), spec.deep * (0.2 + 0.74 * y), spec.earHigh)
    val speakers = spec.speakers.map { it to Spot(spec.wide * it.x, spec.deep * it.y, it.high) }

    /** İlk sesin varışı, saniye. */
    val first = speakers.minOf { (speaker, at) -> speaker.wait + sqrt((at.x - me.x).pow(2) + (at.y - me.y).pow(2) + (at.z - me.z).pow(2)) / Acoustics.C }
}

/** Odanın bir hoparlörden bir kulağa cevabı, örnek örnek. Kanal: hoparlör × 2 + kulak. */
internal class RoomResponse(val spec: RoomSpec, private val rate: Int) {
    private val bands = Acoustics.BANDS
    private val head = Head.at(rate)
    private val airs = DoubleArray(9) { Acoustics.air(bands[it]) }
    private val dims = doubleArrayOf(spec.wide, spec.deep, spec.high)

    /** Bir duvardan dönen basınç: yutulmayan, dağılmayan pay. */
    private fun wall(surface: Surface) = DoubleArray(9) { sqrt((1 - surface.absorbs[it]) * (1 - spec.rough)) }
    private val sides = wall(spec.sides)
    private val front = wall(spec.front)
    private val back = wall(spec.back)
    private val floor = wall(spec.floor)
    private val ceiling = wall(spec.ceiling)

    /** Yansımaların süresi, örnek. */
    val earlySize = (spec.shown * rate).toInt()

    /** Yansımaların [t] anında yerini yankıya bırakması: son beşte birinde erir. */
    private fun fade(t: Double) = ((spec.shown - t) / (spec.mixing * 0.4)).coerceIn(0.0, 1.0)

    /**
     * Tek tek yansımalar, görüntü kaynağı yöntemiyle (Allen ve Berkley 1979). Her yansıma, geldiği yönün ölçülmüş baş
     * cevabıyla ([Head]) iki kulağa verilir; duvarların rengi dokuz banttan aynı dönüşümde eklenir. Gerçek duvar kusursuz
     * düz olmadığından ikinci ve sonraki yansımaların yeri birkaç santim oynatılır, yoksa kutu metal gibi öter
     * (De Sena ve ötekiler 2015). [skip] örnek kadar öne alınır.
     */
    fun early(seat: RoomSeat, skip: Int): Array<FloatArray> {
        val size = earlySize + 2 * LEAD + Head.SIZE
        val reach = spec.shown * Acoustics.C
        val limits = IntArray(3) { (reach / (2 * dims[it])).toInt() + 1 }
        val gains = DoubleArray(9)
        val me = seat.me
        val out = Array(4) { FloatArray(size) }
        val fft = FloatFft(Head.SIZE)
        val half = Head.SIZE / 2
        val re = FloatArray(Head.SIZE)
        val im = FloatArray(Head.SIZE)
        val shares = Array(half + 1) { k -> DoubleArray(9) { Acoustics.share(it, k * rate.toDouble() / Head.SIZE) } }
        val before = Head.SIZE / 4
        for ((speaker, spot) in seat.speakers) for (nx in -limits[0]..limits[0]) for (ny in -limits[1]..limits[1]) for (nz in -limits[2]..limits[2]) for (flip in 0..7) {
            val px = flip and 1
            val py = flip shr 1 and 1
            val pz = flip shr 2
            val turns = abs(nx - px) + abs(nx) + abs(ny - py) + abs(ny) + abs(nz - pz) + abs(nz)
            val off = if (turns < 2) 0.0 else minOf(0.02 * turns, 0.12)
            val seed = nx * 73_856_093 xor (ny * 19_349_663) xor (nz * 83_492_791) xor (flip * 2_654_435)
            val dx = 2 * nx * spec.wide + (1 - 2 * px) * spot.x - me.x + off * shake(seed)
            val dy = 2 * ny * spec.deep + (1 - 2 * py) * spot.y - me.y + off * shake(seed + 1)
            val dz = 2 * nz * spec.high + (1 - 2 * pz) * spot.z - me.z + off * shake(seed + 2)
            val r = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.3)
            val t = r / Acoustics.C + speaker.wait
            val keep = fade(t) * speaker.gain
            if (keep <= 0) continue
            // Hoparlörün baktığı yön; aynadaki eşinin çıkış yönü de aynalıdır.
            val front = -dx / r * (1 - 2 * px) * speaker.faceX - dy / r * (1 - 2 * py) * speaker.faceY
            for (b in 0 until 9) {
                gains[b] = keep / r * exp(-(airs[b] / 2 + spec.objects(b) / (8 * spec.volume)) * r) * Acoustics.beam(bands[b], front) *
                    times(sides[b], abs(nx - px) + abs(nx)) * times(this.front[b], abs(ny - py)) * times(back[b], abs(ny)) * times(floor[b], abs(nz - pz)) * times(ceiling[b], abs(nz))
            }
            // Doğrudan sesin binde birinden az olan yansıma duyulmaz, hesaplanmaz.
            if (gains.max() < FAINT) continue
            // Dinleyen öne bakar: y arttıkça geriye gidilir.
            val left = head.nearest(dx / r, -dy / r, dz / r)
            val right = head.nearest(-dx / r, -dy / r, dz / r)
            for (ear in 0..1) {
                val one = if (ear == 0) left else right
                val at = (t + head.late[one]) * rate - skip + LEAD
                val start = at.toInt()
                if (at < before || start - before + Head.SIZE >= size) continue
                val tone = head.tones[one]
                // Örneğin altındaki gecikme de burada: frekansla dönen faz.
                val turn = -2 * PI * (at - start + before) / Head.SIZE
                for (k in 0..half) {
                    var g = 0.0
                    val share = shares[k]
                    for (b in 0 until 9) if (share[b] > 0) g += share[b] * gains[b]
                    val c = cos(turn * k)
                    val s = sin(turn * k)
                    val a = tone[2 * k]
                    val i = tone[2 * k + 1]
                    re[k] = (g * (a * c - i * s)).toFloat()
                    im[k] = (g * (a * s + i * c)).toFloat()
                    if (k == half) im[k] = 0f
                    if (k != 0 && k != half) { re[Head.SIZE - k] = re[k]; im[Head.SIZE - k] = -im[k] }
                }
                fft.back(re, im)
                val line = out[2 * speaker.side + ear]
                for (n in 0 until Head.SIZE) line[start - before + n] += re[n]
            }
        }
        if (spec.modal > 0 || spec.boost(20.0) != 1.0) deep(out)
        return out
    }

    /** Derin sesin payı uzun dönüşümde ayarlanır: rezonansların bölgesi boşaltılır, sistemin bası açılır. */
    private fun deep(lines: Array<FloatArray>) {
        var size = 4_096
        while (size < lines[0].size + 1_024) size *= 2
        val fft = FloatFft(size)
        for (pair in 0..1) {
            val re = lines[2 * pair].copyOf(size)
            val im = lines[2 * pair + 1].copyOf(size)
            fft.run(re, im)
            for (k in 0..size / 2) {
                val hz = k * rate.toDouble() / size
                val g = (above(hz) * spec.boost(hz)).toFloat()
                re[k] *= g
                im[k] *= g
                if (k != 0 && k != size / 2) { re[size - k] *= g; im[size - k] *= g }
            }
            fft.back(re, im)
            re.copyInto(lines[2 * pair], 0, 0, lines[0].size)
            im.copyInto(lines[2 * pair + 1], 0, 0, lines[0].size)
        }
    }

    /** [seed]'e bağlı, -1 ile 1 arasında; aynı duvar hep aynı yerde. */
    private fun shake(seed: Int): Double {
        var x = seed * -1_640_531_527
        x = x xor (x ushr 15)
        x *= -2_048_144_777
        return (x xor (x ushr 13)) / 2_147_483_648.0
    }

    private fun times(base: Double, n: Int): Double {
        var x = 1.0
        repeat(n) { x *= base }
        return x
    }

    /** Rezonansların üstünde kalan pay. */
    private fun above(hz: Double) = 1 - below(hz)

    /** Rezonansların payı: sınırda çeyrek oktavlık yumuşak geçiş. */
    fun below(hz: Double): Double = if (spec.modal == 0.0) 0.0 else (0.5 - 2 * log2(hz.coerceAtLeast(1.0) / spec.modal)).coerceIn(0.0, 1.0)

    /**
     * Dağınık yankı. Aynı anda gelen yansımalar sayılamayacak kadar çoğalınca enerjileri hacimle bilinir: saniyede
     * 4πc/V, her frekans kendi süresinde söner. Bu enerjide gürültü üretilir; iki kulak peste benzer, tizde ayrı duyar.
     */
    fun late(skip: Int, seed: Int = 7): Array<FloatArray> {
        val longest = spec.decay.max()
        val length = (minOf(longest * 1.05, MOST_SECONDS) * rate).toInt().coerceAtLeast(earlySize + BLOCK)
        val out = Array(4) { FloatArray(length + 2 * BLOCK) }
        val fft = FloatFft(2 * BLOCK)
        val half = BLOCK
        // Tek örneğin enerjisi: saniyelik enerji bölü örnek hızı.
        val dense = 4 * PI * Acoustics.C / spec.volume / rate
        val power = DoubleArray(half + 1) { k -> hz(k).let { f -> dense * Acoustics.spill(f) * (above(f) * spec.boost(f)).pow(2) } }
        val alike = DoubleArray(half + 1) { k -> head.alike(hz(k)) }
        val dice = java.util.Random(seed.toLong())
        val window = FloatArray(2 * BLOCK) { sin(PI * (it + 0.5) / (2 * BLOCK)).toFloat() }
        val shares = Array(half + 1) { k -> DoubleArray(9) { Acoustics.share(it, hz(k)) } }
        val all = DoubleArray(9)
        val clean = DoubleArray(9)
        for (s in 0..1) {
            var from = 0
            while (from < length) {
                val t = (from + BLOCK) / rate.toDouble()
                // Tek tek çalınan yansımaların taşıdığı pay düşülür; saçılan enerji yankınındır.
                val shown = fade(t).let { it * it }
                for (b in 0 until 9) {
                    all[b] = spec.fading[b].all(t)
                    clean[b] = spec.fading[b].clean(t)
                }
                val re = FloatArray(2 * BLOCK)
                val im = FloatArray(2 * BLOCK)
                for (k in 1 until half) {
                    var whole = 0.0
                    var plays = 0.0
                    for (b in 0 until 9) {
                        whole += shares[k][b] * all[b]
                        plays += shares[k][b] * clean[b]
                    }
                    val g = sqrt(power[k] * (exp(whole) - shown * exp(plays)).coerceAtLeast(0.0) * BLOCK)
                    val ar = dice.nextGaussian() * g
                    val ai = dice.nextGaussian() * g
                    val own = sqrt((1 - alike[k] * alike[k]).coerceAtLeast(0.0))
                    val br = alike[k] * ar + own * dice.nextGaussian() * g
                    val bi = alike[k] * ai + own * dice.nextGaussian() * g
                    // Sol gerçel, sağ sanal kanalda.
                    re[k] = (ar - bi).toFloat()
                    im[k] = (ai + br).toFloat()
                    re[2 * half - k] = (ar + bi).toFloat()
                    im[2 * half - k] = (br - ai).toFloat()
                }
                fft.back(re, im)
                for (i in 0 until 2 * BLOCK) {
                    val at = from + i - skip + LEAD
                    // Ses gelmeden yankı başlamaz.
                    if (at < LEAD || at >= length) continue
                    out[2 * s][at] += re[i] * window[i]
                    out[2 * s + 1][at] += im[i] * window[i]
                }
                from += BLOCK
            }
        }
        return Array(4) { out[it].copyOf(length) }
    }

    private fun hz(k: Int) = k * rate / (2.0 * BLOCK)

    /** Odanın rezonansları: dalga denkleminin dikdörtgen odadaki çözümü. */
    val modes: List<RoomMode> = if (spec.modal == 0.0) emptyList() else buildList {
        val top = spec.modal * 1.2
        val most = IntArray(3) { (2 * dims[it] * top / Acoustics.C).toInt() + 1 }
        for (x in 0..most[0]) for (y in 0..most[1]) for (z in 0..most[2]) {
            if (x + y + z == 0) continue
            val hz = Acoustics.C / 2 * sqrt((x / dims[0]).pow(2) + (y / dims[1]).pow(2) + (z / dims[2]).pow(2))
            val share = below(hz)
            if (share <= 0) continue
            val twice = (if (x > 0) 2 else 1) * (if (y > 0) 2 else 1) * (if (z > 0) 2 else 1)
            val strength = share * 4 * PI * Acoustics.C * Acoustics.C * twice / (spec.volume * 2 * PI * hz) / rate
            // Laboratuvar değerleri en derin sesi az yutar; gerçek küçük odada kapı, tavan ve duvar titreşip bası yarım saniyede söndürür.
            add(RoomMode(hz, 3 * ln(10.0) / minOf(Acoustics.at(spec.decay, hz), DEEP), strength, intArrayOf(x, y, z)))
        }
    }

    /** Rezonansın [at] noktasındaki genliği: köşede en güçlü, düğümde sıfır. */
    fun shape(mode: RoomMode, at: Spot) = cos(mode.order[0] * PI * at.x / spec.wide) * cos(mode.order[1] * PI * at.y / spec.deep) * cos(mode.order[2] * PI * at.z / spec.high)

    companion object {
        const val BLOCK = 512

        /** Bundan zayıf yansıma atlanır; bir metredeki ses 1. */
        private const val FAINT = 4e-5

        /** Bantların birleşirken biraz önce başlaması için boşluk, örnek. */
        const val LEAD = 128

        /** Rezonansın en uzun sönmesi, saniye. */
        private const val DEEP = 0.45
        private const val MOST_SECONDS = 7.0
    }
}

/** [slow] genliğin saniyede sönmesi. */
internal class RoomMode(val hz: Double, val slow: Double, val strength: Double, val order: IntArray)

/** Yerinde çalışan hızlı Fourier dönüşümü; boyu ikinin kuvveti. */
internal class FloatFft(val size: Int) {
    private val cosines = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sines = FloatArray(size / 2) { sin(2 * PI * it / size).toFloat() }
    private val swap = IntArray(size).also { for (i in 1 until size) it[i] = it[i shr 1] shr 1 or if (i and 1 == 1) size / 2 else 0 }

    fun run(re: FloatArray, im: FloatArray) = turn(re, im, 1f)

    /** Tersi; bölme içindedir. */
    fun back(re: FloatArray, im: FloatArray) {
        turn(re, im, -1f)
        val scale = 1f / size
        for (i in 0 until size) { re[i] *= scale; im[i] *= scale }
    }

    private fun turn(re: FloatArray, im: FloatArray, way: Float) {
        for (i in 0 until size) {
            val j = swap[i]
            if (i < j) {
                var x = re[i]; re[i] = re[j]; re[j] = x
                x = im[i]; im[i] = im[j]; im[j] = x
            }
        }
        var half = 1
        while (half < size) {
            val step = size / (2 * half)
            var start = 0
            while (start < size) {
                var k = 0
                for (i in start until start + half) {
                    val c = cosines[k]
                    val s = -way * sines[k]
                    val j = i + half
                    val x = re[j] * c - im[j] * s
                    val y = re[j] * s + im[j] * c
                    re[j] = re[i] - x
                    im[j] = im[i] - y
                    re[i] += x
                    im[i] += y
                    k += step
                }
                start += 2 * half
            }
            half *= 2
        }
    }
}
