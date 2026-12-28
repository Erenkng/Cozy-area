package com.eren.muzik.player

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Şarkının çaldığı yer. Sesi [RoomSpec]'teki ölçü ve malzemelerden hesaplanır. */
enum class RoomPlace {
    OFF, CAR, BATHROOM, LIVING, STAIRS, CLUB, HALL, DOME, TUNNEL, STADIUM;

    internal val spec: RoomSpec by lazy {
        when (this) {
            // Dört kişilik kabin: cam, kumaş koltuk, halı taban; sac kapılar pesi yutar.
            CAR -> RoomSpec(1.45, 2.4, 1.2, Surface.CARPET, Surface.CARPET, Surface.GLASS, Surface.GLASS, Surface.SEATS, 2.8, Surface.SEATS, 3.0, 0.3, 0.55, 0.95)
            // Dört yanı fayans; içeride bir kişi, havlu, kapı ve dolap.
            BATHROOM -> RoomSpec(2.2, 2.8, 2.5, Surface.TILE, Surface.PLASTER, Surface.TILE, Surface.TILE, Surface.TILE, 1.9, Surface.CURTAIN, 8.0, 0.12, 1.3, 1.6)
            // Halı, koltuk takımı, perde, dolaplar.
            LIVING, OFF -> RoomSpec(5.0, 6.5, 2.7, Surface.CARPET, Surface.PLASTER, Surface.BOARD, Surface.BOARD, Surface.GLASS, 20.0, Surface.SEATS, 22.0, 0.35, 1.0, 1.2)
            // Beton apartman boşluğu; daire kapıları.
            STAIRS -> RoomSpec(3.0, 6.0, 12.0, Surface.CONCRETE, Surface.CONCRETE, Surface.PLASTER, Surface.PLASTER, Surface.PLASTER, 2.0, Surface.CURTAIN, 24.0, 0.4, 1.2, 1.6)
            // Kalabalık pist, ahşap kaplama.
            CLUB -> RoomSpec(16.0, 22.0, 5.0, Surface.CROWD, Surface.PANEL, Surface.PANEL, Surface.CURTAIN, Surface.PANEL, 40.0, Surface.SEATS, 80.0, 0.4, 2.6, 1.7)
            // Dolu konser salonu: ahşap yan duvarlar, sıva tavan, balkonlar.
            HALL -> RoomSpec(24.0, 44.0, 16.0, Surface.AUDIENCE, Surface.PLASTER, Surface.WOOD, Surface.WOOD, Surface.PLASTER, 40.0, Surface.AUDIENCE, 100.0, 0.35, 2.5, 1.2)
            // Taş duvarlı, halı zeminli büyük kubbe altı; pencereler, ahşap kapılar, avlu kemerleri.
            DOME -> RoomSpec(34.0, 48.0, 26.0, Surface.CARPET, Surface.PLASTER, Surface.ROUGH, Surface.ROUGH, Surface.ROUGH, 150.0, Surface.AUDIENCE, 1_300.0, 0.3, 2.5, 1.2)
            // İki ucu açık beton tünel; kablo kanalları, levhalar.
            TUNNEL -> RoomSpec(8.0, 70.0, 6.0, Surface.CONCRETE, Surface.ROUGH, Surface.ROUGH, Surface.OPEN, Surface.OPEN, 0.0, Surface.SEATS, 90.0, 0.12, 1.5, 1.7)
            // Üstü açık, tribünleri dolu stat; ses kuleleri yüksekte.
            STADIUM -> RoomSpec(110.0, 160.0, 34.0, Surface.CROWD, Surface.OPEN, Surface.ROUGH, Surface.ROUGH, Surface.ROUGH, 1_500.0, Surface.CROWD, 1_000.0, 0.45, 14.0, 1.7)
        }
    }

    val wide: Double get() = spec.wide
    val deep: Double get() = spec.deep

    /** Duvardan dönen sesin payı, 1 kHz; plandaki çizgilerin parlaklığı. */
    val bounce: Double get() = sqrt(1 - spec.sides.absorbs[4])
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

/** Ses efektlerinin yanında duran odalar, eskiden yeniye; yeri ve payıyla. En çok [MOST] tane. */
data class RoomShelf(val rooms: List<RoomTuning> = READY) {
    fun has(place: RoomPlace) = rooms.any { it.place == place }

    /** Varsa çıkar, yoksa ekler; yer kalmadıysa en eskisi çıkar. */
    fun toggle(room: RoomTuning): RoomShelf = when {
        room.place == RoomPlace.OFF -> this
        has(room.place) -> RoomShelf(rooms.filter { it.place != room.place })
        else -> RoomShelf((rooms + room).takeLast(MOST))
    }

    /** Raftaki odada gezilince yeni yer hatırlanır. */
    fun keep(room: RoomTuning): RoomShelf = if (!has(room.place) || room in rooms) this else RoomShelf(rooms.map { if (it.place == room.place) room else it })

    fun save(): String = rooms.joinToString("|") { it.save() }

    companion object {
        const val MOST = 3
        private val READY = listOf(RoomPlace.BATHROOM, RoomPlace.CLUB, RoomPlace.HALL).map { RoomTuning(it) }

        /** Hiç yazılmadıysa hazır üçü; hepsi çıkarıldıysa boş kalır. */
        fun restore(text: String?): RoomShelf = if (text == null) RoomShelf() else RoomShelf(text.split('|').map(RoomTuning::restore).filter { it.place != RoomPlace.OFF }.distinctBy { it.place }.take(MOST))
    }
}

/** Odanın çalmaya hazır hali: parça parça dönüştürülmüş cevap ve rezonanslar. Hazırlanınca değişmez. */
internal class RoomKernel(val tuning: RoomTuning, val response: RoomResponse, val levels: Array<Array<Array<FloatArray>>>, val modes: Array<DoubleArray>, val level: Double, /** Doğrudan sesin gecikmesi. */ val wait: Int)

/** Bir yerin değişmeyen kısmı (yankı ve rezonanslar) bir kez, yerine göre değişen yansımalar her taşınmada hesaplanır. */
internal class RoomMaker(private val place: RoomPlace, private val rate: Int) {
    private val response = RoomResponse(place.spec, rate)

    /** Sesin odadaki en yakın yere varması kadar öne alınır ki müzik boşuna gecikmesin; rezonanslı küçük odada zaman baştan sayılır. */
    private val skip: Int = if (response.modes.isNotEmpty()) 0 else (firstAt(RoomSeat(place.spec, RoomTuning(place, 0.18f, 0f))) - 24).coerceAtLeast(0)

    private fun firstAt(seat: RoomSeat) = (seat.speakers.minOf { s -> sqrt((s.x - seat.me.x).let { it * it } + (s.y - seat.me.y).let { it * it } + (s.z - seat.me.z).let { it * it }) } / Acoustics.C * rate).toInt()

    private val late: Array<Array<Array<FloatArray>>> by lazy { response.late(skip).let { all -> Array(RoomConvolver.LEVELS.size) { cut(all, it) } } }
    private val usual: Double by lazy { energy(RoomTuning(place, 0.5f, 0.45f), make0(RoomSeat(place.spec, RoomTuning(place, 0.5f, 0.45f)))) }

    fun make(tuning: RoomTuning): RoomKernel {
        val seat = RoomSeat(place.spec, tuning)
        val levels = make0(seat)
        val own = energy(tuning, levels)
        // Uzaklaştıkça az kısılır (farkın dörtte biri kalır); yerler arasında yükseklik aynıdır.
        val gain = CALM / sqrt(usual.pow(0.25) * own.pow(0.75))
        return RoomKernel(tuning, response, levels, shapes(seat), gain, RoomConvolver.DELAY + RoomResponse.LEAD + firstAt(seat) - skip)
    }

    private fun make0(seat: RoomSeat): Array<Array<Array<FloatArray>>> {
        val early = response.early(seat, skip)
        return Array(late.size) { l -> add(cut(early, l), late[l]) }
    }

    private fun shapes(seat: RoomSeat): Array<DoubleArray> = Array(3) { i ->
        val at = if (i < 2) seat.speakers[i] else seat.me
        DoubleArray(response.modes.size) { m -> response.shape(response.modes[m], at) }
    }

    private fun add(a: Array<Array<FloatArray>>, b: Array<Array<FloatArray>>): Array<Array<FloatArray>> = Array(maxOf(a.size, b.size)) { p ->
        val x = a.getOrNull(p)
        val y = b.getOrNull(p)
        if (x == null) y!! else if (y == null) x else Array(4) { c -> FloatArray(x[c].size) { x[c][it] + y[c][it] } }
    }

    /** Müzikteki enerjinin frekansa dağılımı, oktav başına: en güçlüsü bas, tize doğru azalır. */
    private fun music(hz: Double) = 1 / (1 + (hz / 180).pow(0.9))

    /** Müzik çalarken kulağa varan enerjinin olduğu gibisine oranı. */
    private fun energy(tuning: RoomTuning, levels: Array<Array<Array<FloatArray>>>): Double {
        var sum = 0.0
        levels.forEachIndexed { l, parts ->
            val block = RoomConvolver.LEVELS[l]
            for (part in parts) for (channel in part) for (k in 1..block) {
                val hz = k * rate / (2.0 * block)
                if (hz in 50.0..12_000.0) sum += (channel[2 * k] * channel[2 * k] + channel[2 * k + 1] * channel[2 * k + 1]) * music(hz) / hz * (rate / (2.0 * block))
            }
        }
        val seat = RoomSeat(place.spec, tuning)
        // Bas kayıtlarda iki kanalda aynıdır: hoparlörlerin payı önce toplanır, sonra karesi alınır.
        for (mode in response.modes) if (mode.hz >= 40) {
            val a = mode.strength * seat.speakers.sumOf { response.shape(mode, it) } * response.shape(mode, seat.me)
            // Sönen sinüsün enerjisi, iki kulakta aynı.
            sum += 2 * a * a / (4 * mode.slow / rate) * rate / 2 * music(mode.hz) / mode.hz
        }
        return (sum / WHOLE / 2).coerceAtLeast(1e-9)
    }

    companion object {
        /** Yankı tepeleri yükseltir; pay bırakılır ki sınıra dayanmasın. */
        private const val CALM = 0.95

        /** [music]'in 50 Hz ile 12 kHz arasındaki toplamı. */
        private val WHOLE: Double = (0 until 2_000).sumOf { i -> val hz = 50 * (240.0).pow((i + 0.5) / 2_000); 1 / (1 + (hz / 180).pow(0.9)) } * ln(240.0) / 2_000

        /** Cevabın [level] boyuna düşen kısmı, parçaları dönüştürülmüş: [parça][kanal] gerçel ve sanal art arda. */
        fun cut(all: Array<FloatArray>, level: Int): Array<Array<FloatArray>> {
            val block = RoomConvolver.LEVELS[level]
            val from = RoomConvolver.STARTS[level]
            val to = minOf(all[0].size, RoomConvolver.STARTS.getOrElse(level + 1) { Int.MAX_VALUE })
            if (to <= from) return emptyArray()
            val fft = FloatFft(2 * block)
            return Array((to - from + block - 1) / block) { p ->
                val packed = Array(2) { pair ->
                    val re = FloatArray(2 * block)
                    val im = FloatArray(2 * block)
                    val at = from + p * block
                    val count = minOf(block, to - at)
                    all[2 * pair].copyInto(re, 0, at, at + count)
                    all[2 * pair + 1].copyInto(im, 0, at, at + count)
                    fft.run(re, im)
                    re to im
                }
                // İki gerçel kanal tek dönüşümden ayrılır.
                Array(4) { channel ->
                    val (re, im) = packed[channel / 2]
                    FloatArray(2 * (block + 1)).also { out ->
                        for (k in 0..block) {
                            val j = (2 * block - k) % (2 * block)
                            if (channel % 2 == 0) {
                                out[2 * k] = (re[k] + re[j]) / 2
                                out[2 * k + 1] = (im[k] - im[j]) / 2
                            } else {
                                out[2 * k] = (im[k] + im[j]) / 2
                                out[2 * k + 1] = (re[j] - re[k]) / 2
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Uzun cevapla gerçek zamanda çarpma: baş kısım küçük, devamı büyük parçalarla ki hem çabuk hem hafif olsun
 * (parçalı örtüşme-saklama). Cevap değişince eskisiyle yenisi bir parça boyunca birbirine geçer, çıtlamaz.
 */
internal class RoomConvolver {
    private class Level(val block: Int, val start: Int) {
        val fft = FloatFft(2 * block)
        val input = Array(2) { FloatArray(2 * block) }
        var filled = 0

        /** Ses akarken yeni bellek istenmesin diye hazır yerler: 0-3 ara toplam, 4-5 eski, 6-7 yeni sonuç. */
        val work = Array(8) { FloatArray(2 * block) }

        /** Son girişlerin dönüşümü; en yenisi [head]'de. */
        var past = Array(0) { FloatArray(0) }
        var head = 0
        var now: RoomKernel? = null
    }

    private val levels = Array(LEVELS.size) { Level(LEVELS[it], STARTS[it]) }
    private val ring = Array(2) { FloatArray(RING) }
    private var time = 0L
    private var kernel: RoomKernel? = null

    fun use(next: RoomKernel?) { kernel = next }

    var left = 0f
        private set
    var right = 0f
        private set

    fun pass(l: Float, r: Float) {
        for (level in levels) {
            level.input[0][level.block + level.filled] = l
            level.input[1][level.block + level.filled] = r
            if (++level.filled == level.block) {
                level.filled = 0
                turn(level)
            }
        }
        // Çıkış girişten DELAY kadar geriden gelir; ilk parça o zamana yetişir.
        val at = (time and MASK).toInt()
        left = ring[0][at]
        right = ring[1][at]
        ring[0][at] = 0f
        ring[1][at] = 0f
        time++
    }

    private fun turn(level: Level) {
        val block = level.block
        val size = 2 * block
        val index = LEVELS.indexOf(block)
        val old = level.now
        val fresh = kernel
        val need = maxOf(old?.levels?.get(index)?.size ?: 0, fresh?.levels?.get(index)?.size ?: 0, 1)
        if (level.past.size < need) {
            // Geçmiş büyür; en yeniden eskiye dizilir.
            val before = level.past
            val head = level.head
            level.past = Array(need) { i -> if (i < before.size) before[(head + i) % before.size] else FloatArray(4 * (block + 1)) }
            level.head = 0
        }
        level.head = (level.head - 1 + level.past.size) % level.past.size
        val spectrum = level.past[level.head]
        val re = level.work[4]
        val im = level.work[5]
        level.input[0].copyInto(re)
        level.input[1].copyInto(im)
        level.fft.run(re, im)
        // Sol ve sağ girişin ayrı dönüşümleri yan yana saklanır.
        for (k in 0..block) {
            val j = (size - k) % size
            spectrum[4 * k] = (re[k] + re[j]) / 2
            spectrum[4 * k + 1] = (im[k] - im[j]) / 2
            spectrum[4 * k + 2] = (im[k] + im[j]) / 2
            spectrum[4 * k + 3] = (re[j] - re[k]) / 2
        }
        for (c in 0..1) level.input[c].copyInto(level.input[c], 0, block, size)
        // Girişin bu parçası [time - block + 1, time]; çıktısı start + DELAY sonra duyulur.
        val from = time - block + 1 + level.start + DELAY
        val same = old === fresh
        val a = if (old != null && !same) heard(level, old.levels[index], 4) else null
        val b = if (fresh != null) heard(level, fresh.levels[index], 6) else null
        if (a == null && b == null) { level.now = fresh; return }
        // Her oda kendi ses ayarıyla çalar: eski yankı yenisinin ayarıyla çarpılsaydı geçişte ses patlardı.
        val loudA = old?.level?.toFloat() ?: 0f
        val loudB = fresh?.level?.toFloat() ?: 0f
        for (i in 0 until block) {
            val part = if (same) 1f else (i + 1f) / block
            val at = ((from + i) and MASK).toInt()
            ring[0][at] += (a?.get(0)?.get(block + i) ?: 0f) * (1 - part) * loudA + (b?.get(0)?.get(block + i) ?: 0f) * part * loudB
            ring[1][at] += (a?.get(1)?.get(block + i) ?: 0f) * (1 - part) * loudA + (b?.get(1)?.get(block + i) ?: 0f) * part * loudB
        }
        level.now = fresh
    }

    private fun heard(level: Level, parts: Array<Array<FloatArray>>, into: Int): Array<FloatArray>? {
        if (parts.isEmpty()) return null
        val block = level.block
        val size = 2 * block
        val lr = level.work[0].apply { fill(0f) }
        val li = level.work[1].apply { fill(0f) }
        val rr = level.work[2].apply { fill(0f) }
        val ri = level.work[3].apply { fill(0f) }
        for (p in parts.indices) {
            val x = level.past[(level.head + p) % level.past.size]
            val (ll, lright, rl, rright) = parts[p]
            for (k in 0..block) {
                val i = 2 * k
                val ar = x[4 * k]; val ai = x[4 * k + 1]; val br = x[4 * k + 2]; val bi = x[4 * k + 3]
                lr[k] += ar * ll[i] - ai * ll[i + 1] + br * rl[i] - bi * rl[i + 1]
                li[k] += ar * ll[i + 1] + ai * ll[i] + br * rl[i + 1] + bi * rl[i]
                rr[k] += ar * lright[i] - ai * lright[i + 1] + br * rright[i] - bi * rright[i + 1]
                ri[k] += ar * lright[i + 1] + ai * lright[i] + br * rright[i + 1] + bi * rright[i]
            }
        }
        val re = level.work[into]
        val im = level.work[into + 1]
        for (k in 0..block) {
            re[k] = lr[k] - ri[k]
            im[k] = li[k] + rr[k]
            if (k != 0 && k != block) {
                re[size - k] = lr[k] + ri[k]
                im[size - k] = rr[k] - li[k]
            }
        }
        level.fft.back(re, im)
        return arrayOf(re, im)
    }

    companion object {
        /** Parça boyları ve cevabın neresinden başladıkları. */
        val LEVELS = intArrayOf(256, 2_048, 16_384)
        val STARTS = intArrayOf(0, 4_096, 32_768)
        const val DELAY = 256
        private const val RING = 1 shl 17
        private const val MASK = (RING - 1).toLong()
    }
}

/** Odanın rezonansları, her biri sönen bir tel gibi. Yer değişince güçleri kayar. */
private class RoomModes(private val response: RoomResponse, rate: Int, /** Odanın ses ayarı; taşınınca kayar. */ private var level: Double) {
    private val n = response.modes.size
    private val a1 = DoubleArray(n) { response.modes[it].let { m -> 2 * exp(-m.slow / rate) * cos(2 * PI * m.hz / rate) } }
    private val a2 = DoubleArray(n) { -exp(-2 * response.modes[it].slow / rate) }
    private val into = DoubleArray(n) { response.modes[it].let { m -> m.strength * sin(2 * PI * m.hz / rate) } }
    private val y1 = DoubleArray(n)
    private val y2 = DoubleArray(n)
    private val left = DoubleArray(n)
    private val right = DoubleArray(n)
    private val ear = DoubleArray(n)
    private var wanted: Array<DoubleArray>? = null
    private var loud = level
    private val glide = 1 - exp(-1 / (0.05 * rate))

    fun move(shapes: Array<DoubleArray>, level: Double) {
        loud = level
        if (wanted == null) {
            shapes[0].copyInto(left)
            shapes[1].copyInto(right)
            shapes[2].copyInto(ear)
        }
        wanted = shapes
    }

    fun pass(l: Double, r: Double): Double {
        val w = wanted ?: return 0.0
        var sum = 0.0
        for (i in 0 until n) {
            left[i] += (w[0][i] - left[i]) * glide
            right[i] += (w[1][i] - right[i]) * glide
            ear[i] += (w[2][i] - ear[i]) * glide
            val y = a1[i] * y1[i] + a2[i] * y2[i] + into[i] * (l * left[i] + r * right[i])
            y2[i] = y1[i]
            y1[i] = y
            sum += y2[i] * ear[i]
        }
        level += (loud - level) * glide
        return sum * level
    }

    fun owns(other: RoomResponse) = other === response
}

/**
 * İleri bakan sınırlayıcı: tepe gelmeden [AHEAD] önce ses yumuşakça kısılır, geçince yavaşça açılır. Tepeyi kesmez, bu
 * yüzden bozulma yapmaz. Çıkış girişten [delay] örnek geridedir ve hiçbir zaman [CEILING]'i aşmaz.
 */
internal class PeakLimiter(rate: Int) {
    val delay = (rate * AHEAD).toInt()
    private val left = DoubleArray(delay)
    private val right = DoubleArray(delay)
    private val held = DoubleArray(delay)

    /** Penceredeki en küçük değerin sırası: değerler ve geldikleri an. */
    private val low = DoubleArray(delay + 1)
    private val when0 = LongArray(delay + 1)
    private var head = 0
    private var count = 0
    private var time = 0L
    private var env = 1.0
    private var sum = delay.toDouble()
    private val open = 1 - exp(-1 / (RELEASE * rate))
    private var at = 0
    var outLeft = 0.0
        private set
    var outRight = 0.0
        private set

    /** O an ne kadar kısılıyor, 0-1; 1 hiç. */
    var gain = 1.0
        private set

    init { held.fill(1.0) }

    fun pass(l: Double, r: Double) {
        val top = maxOf(abs(l), abs(r))
        val need = if (top <= CEILING) 1.0 else CEILING / top
        while (count > 0 && low[(head + count - 1) % low.size] >= need) count--
        low[(head + count) % low.size] = need
        when0[(head + count) % low.size] = time
        count++
        if (when0[head] <= time - delay) { head = (head + 1) % low.size; count-- }
        val least = low[head]
        env = if (least < env) least else env + (least - env) * open
        // Penceredeki ortalama: kısılma tepeye varana dek tamamlanır, basamak yapmaz.
        sum += env - held[at]
        held[at] = env
        gain = sum / delay
        outLeft = left[at] * gain
        outRight = right[at] * gain
        left[at] = l
        right[at] = r
        at = (at + 1) % delay
        time++
        // Toplamanın yuvarlama hatası birikmesin.
        if (at == 0) sum = held.sum()
    }

    companion object {
        const val CEILING = 0.96
        private const val AHEAD = 0.005
        private const val RELEASE = 0.18
    }
}

/**
 * Odadan çıkan sesi girenle aynı yükseklikte tutar. Hesap ortalama müziğe göredir; bir şarkının bası odanın rezonansına
 * denk gelince ses yine de yükselirdi. Ağır davranır: şarkının kendi iniş çıkışına karışmaz, sessizlikte bekler.
 */
internal class SameLoudness(private val rate: Int) {
    private var given = 0.0
    private var heard = 0.0
    private var lowIn = 0.0
    private var lowOut = 0.0
    private var age = 0
    private val pole = 1 - exp(-2 * PI * 90 / rate)

    /** Çabuk kısılır, ağır açılır: yer değişirken eski yerin kazancı yeni yeri yükseltmez. */
    private val down = 1 - exp(-1 / (0.03 * rate))
    private val up = 1 - exp(-1 / (0.8 * rate))
    var gain = 1.0
        private set

    /** Yer değişti: yeni sesi çabucak öğrensin. */
    fun fresh() {
        age = 0
        gain = minOf(gain, 1.0)
    }

    fun pass(input: Double, output: Double) {
        // Derin bas kulağa olduğundan az gelir; ölçüde de az sayılır.
        lowIn += (input - lowIn) * pole
        lowOut += (output - lowOut) * pole
        val x = input - 0.7 * lowIn
        val y = output - 0.7 * lowOut
        age++
        // İlk saniyede çabuk, sonra üç saniyelik ortalama.
        val slow = 1.0 / (minOf(age / 2 + rate / 12, rate * 3))
        given += (x * x - given) * slow
        heard += (y * y - heard) * slow
        if (given > QUIET && heard > QUIET / 100) {
            val wish = (TARGET * sqrt(given / heard)).coerceIn(0.35, 1.4)
            gain += (wish - gain) * if (wish < gain) down else up
        }
    }

    private companion object {
        const val QUIET = 1e-5

        /** Yankılı ses aynı ölçüde biraz daha dolgun gelir. */
        const val TARGET = 0.9
    }
}

/**
 * Odanın çalan sese uygulanması. Cevap arka planda hazırlanır, ses beklemez: hazır olana dek eskisi sürer, sonra yenisine
 * erir. Kapalıyken örneklere dokunulmaz.
 */
class RoomFlow(private val rate: Int, private val channels: Int, private val worker: Executor = SHARED) {
    @Volatile private var ready: RoomKernel? = null
    @Volatile private var busy = false
    private var asked: RoomTuning? = null
    private var maker: Pair<RoomPlace, RoomMaker>? = null
    private var used: RoomKernel? = null
    private var convolver: RoomConvolver? = null
    private var modes: RoomModes? = null
    private var oldModes: RoomModes? = null
    private var modesFade = 1.0

    /** Odanın payı, 0-1; açılırken ve kapanırken kayar. */
    private var share = 0.0
    private var amount = 0.0
    private var target = false
    private val step = 1.0 / (rate * 0.2)
    private val glide = 1 - exp(-1 / (0.06 * rate))
    private val dry = Array(2) { DoubleArray(DRY) }
    private var at = 0
    private val limiter = PeakLimiter(rate)
    private val same = SameLoudness(rate)

    /** Doğrudan sesin gecikmesi. Kaydırılsaydı ses eğilip bükülürdü; eskisinden yenisine erir. */
    private var wait = 0
    private var waitFrom = 0
    private var waitPart = 1.0

    /** Ses hiç değişmeyecekse true. */
    fun idle(wanted: RoomTuning): Boolean {
        if (wanted.on) {
            if (!busy && (asked == null || asked!!.copy(amount = 0) != wanted.copy(amount = 0))) {
                asked = wanted
                busy = true
                worker.execute {
                    try {
                        val made = maker?.takeIf { it.first == wanted.place } ?: (wanted.place to RoomMaker(wanted.place, rate)).also { maker = it }
                        ready = made.second.make(wanted)
                    } finally {
                        busy = false
                    }
                }
            }
            val fresh = ready
            if (fresh != null && fresh !== used) adopt(fresh)
            target = used != null
            if (share == 0.0) amount = wanted.amount / 100.0
            wish = wanted.amount / 100.0
        } else {
            target = false
            if (share == 0.0) {
                // Kapandı: bellek geri verilir, yeniden açılınca baştan hazırlanır.
                if (convolver != null) { convolver = null; modes = null; oldModes = null; used = null }
                if (!busy) { asked = null; ready = null }
            }
        }
        return !target && share == 0.0
    }

    private var wish = 0.0

    private fun adopt(fresh: RoomKernel) {
        val first = used == null
        if (first || used?.tuning?.place != fresh.tuning.place) same.fresh()
        used = fresh
        val convolver = convolver ?: RoomConvolver().also { convolver = it }
        convolver.use(fresh)
        if (modes?.owns(fresh.response) != true) {
            oldModes = modes
            modes = if (fresh.modes[0].isEmpty()) null else RoomModes(fresh.response, rate, fresh.level)
            modesFade = if (first) 1.0 else 0.0
        }
        modes?.move(fresh.modes, fresh.level)
        if (first) {
            wait = fresh.wait
            waitFrom = fresh.wait
        }
    }

    /** [frame] bir karenin örnekleri; yerinde değişir. */
    fun pass(frame: DoubleArray) {
        val convolver = convolver ?: return
        val now = used ?: return
        val l = frame[0] / FULL
        val r = if (channels > 1) frame[1] / FULL else l
        dry[0][at] = l
        dry[1][at] = r
        convolver.pass(l.toFloat(), r.toFloat())
        // Rezonanslar yansımalarla aynı anda başlar.
        val early = RoomConvolver.DELAY + RoomResponse.LEAD
        val ml = dry[0][(at - early + DRY) and (DRY - 1)]
        val mr = dry[1][(at - early + DRY) and (DRY - 1)]
        var low = modes?.pass(ml, mr) ?: 0.0
        if (modesFade < 1) {
            low = low * modesFade + (oldModes?.pass(ml, mr) ?: 0.0) * (1 - modesFade)
            modesFade += step
            if (modesFade >= 1) { modesFade = 1.0; oldModes = null }
        }
        amount += (wish - amount) * glide
        if (waitPart >= 1.0 && now.wait != wait) {
            waitFrom = wait
            wait = now.wait
            waitPart = 0.0
        }
        if (waitPart < 1.0) waitPart = (waitPart + step * 3).coerceAtMost(1.0)
        fun straight(c: Int): Double {
            val new = dry[c][(at - wait + DRY) and (DRY - 1)]
            return if (waitPart >= 1.0) new else new * waitPart + dry[c][(at - waitFrom + DRY) and (DRY - 1)] * (1 - waitPart)
        }
        val a = straight(0) * (1 - amount) + (convolver.left + low) * amount
        val b = straight(1) * (1 - amount) + (convolver.right + low) * amount
        at = (at + 1) and (DRY - 1)
        share = if (target) (share + step).coerceAtMost(1.0) else (share - step).coerceAtLeast(0.0)
        same.pass((l + r) / 2, (a + b) / 2)
        limiter.pass(a * same.gain, b * same.gain)
        val x = l + (limiter.outLeft - l) * share
        val y = r + (limiter.outRight - r) * share
        if (channels > 1) {
            frame[0] = x * FULL
            frame[1] = y * FULL
        } else frame[0] = (x + y) / 2 * FULL
    }

    private companion object {
        const val FULL = 32_768.0
        const val DRY = 1 shl 15
        val SHARED: Executor by lazy { Executors.newSingleThreadExecutor { Thread(it, "oda").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } } }
    }
}
