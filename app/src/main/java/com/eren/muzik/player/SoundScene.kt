package com.eren.muzik.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Şarkının nerede ya da neyde çaldığı. Yalnız duyulanı değiştirir, dosyaya dokunmaz. */
enum class SoundScene {
    OFF,

    /** Cepteki eski MP3 çalar. */
    POCKET, VINYL, TAPE, RADIO,

    /** Sahnenin önü. */
    STAGE,

    /** Uzaktan, başka bir yerden gelen ses. */
    FAR,
    WATER,

    /** Ses başın çevresinde döner; kulaklıkla. */
    ORBIT,
}

/** En çok iki efekt birden. [amount] 0-100. [scene] boşsa [second] de boştur; ikisi hiç aynı olmaz. */
data class SceneTuning(val scene: SoundScene = SoundScene.OFF, val amount: Int = USUAL, val second: SoundScene = SoundScene.OFF, val secondAmount: Int = USUAL) {
    /** Duyulanlar, sesin geçtiği sırayla: önce çalan alet, sonra bulunulan yer. */
    val heard: List<Pair<SoundScene, Int>> get() = listOf(scene to amount, second to secondAmount).filter { (scene, amount) -> scene != SoundScene.OFF && amount > 0 }.sortedBy { it.first }
    val on: Boolean get() = heard.isNotEmpty()

    fun has(one: SoundScene) = one != SoundScene.OFF && (one == scene || one == second)

    /** Dokunulan efekt: seçiliyse kalkar, değilse eklenir; ikisi doluysa önce seçilen yerini verir. */
    fun tap(one: SoundScene): SceneTuning = when {
        one == SoundScene.OFF -> SceneTuning()
        one == scene -> SceneTuning(second, secondAmount)
        one == second -> SceneTuning(scene, amount)
        scene == SoundScene.OFF -> SceneTuning(one)
        second == SoundScene.OFF -> copy(second = one, secondAmount = USUAL)
        else -> SceneTuning(second, secondAmount, one)
    }

    fun with(one: SoundScene, amount: Int): SceneTuning = if (one == scene) copy(amount = amount) else if (one == second) copy(secondAmount = amount) else this

    fun save(): String = "${scene.name};$amount" + if (second == SoundScene.OFF) "" else ";${second.name};$secondAmount"

    companion object {
        const val USUAL = 70

        fun restore(text: String?): SceneTuning {
            val parts = text?.split(';')?.takeIf { it.size == 2 || it.size == 4 } ?: return SceneTuning()
            val all = parts.chunked(2).mapNotNull { (name, amount) -> SoundScene.entries.find { it.name == name && it != SoundScene.OFF }?.let { it to (amount.toIntOrNull()?.coerceIn(0, 100) ?: USUAL) } }.distinctBy { it.first }
            val (scene, amount) = all.firstOrNull() ?: return SceneTuning()
            return all.getOrNull(1)?.let { SceneTuning(scene, amount, it.first, it.second) } ?: SceneTuning(scene, amount)
        }
    }
}

/** Bir sahnenin hesabı. Açıklanmayan değerler etkisizdir. */
internal data class SceneRecipe(
    val low: Double = 20.0,
    val high: Double = 20_000.0,
    /** Üst kesik iki kat dik. */
    val steep: Boolean = false,
    val bumpHz: Double = 1_000.0,
    val bumpDb: Double = 0.0,
    /** 0 tek kanal, 1 olduğu gibi, fazlası geniş. */
    val width: Double = 1.0,
    val drive: Double = 0.0,
    /** Kaç bitlik ses; 16 etkisiz. */
    val bits: Double = 16.0,
    /** Yavaş ve hızlı perde oynaması, milisaniye. */
    val wow: Double = 0.0,
    val flutter: Double = 0.0,
    val hiss: Double = 0.0,
    val crackle: Double = 0.0,
    /** Yankı: ne kadar, ne kadar büyük, ne kadar boğuk. */
    val wet: Double = 0.0,
    val room: Double = 0.8,
    val damp: Double = 0.4,
    val waitMs: Double = 0.0,
    /** Yankı çoğaldıkça doğrudan gelen sesin azalması. */
    val away: Double = 0.0,
    val orbit: Double = 0.0,
    /** Sesin yavaşça açılıp kısılması. */
    val sway: Double = 0.0,
    val gainDb: Double = 0.0,
) {
    /** Etkinin [amount] kadarı, 0-1. Kesikler kulağın duyduğu gibi oranla açılır. */
    fun at(amount: Double): SceneRecipe {
        fun hz(open: Double, closed: Double) = exp(ln(open) + (ln(closed) - ln(open)) * amount)
        return copy(
            low = hz(20.0, low), high = hz(20_000.0, high), bumpDb = bumpDb * amount, width = 1 + (width - 1) * amount, drive = drive * amount, bits = 16 + (bits - 16) * amount,
            wow = wow * amount, flutter = flutter * amount, hiss = hiss * amount, crackle = crackle * amount, wet = wet * amount, away = away * amount, orbit = orbit * amount, sway = sway * amount,
            gainDb = gainDb * amount,
        )
    }

    companion object {
        fun of(scene: SoundScene): SceneRecipe = when (scene) {
            SoundScene.OFF -> SceneRecipe()
            SoundScene.POCKET -> SceneRecipe(low = 170.0, high = 7_500.0, steep = true, bumpHz = 2_900.0, bumpDb = 5.0, width = 0.6, drive = 0.5, bits = 7.5, hiss = 0.0009, gainDb = 1.5)
            SoundScene.VINYL -> SceneRecipe(low = 45.0, high = 9_500.0, bumpHz = 190.0, bumpDb = 3.5, width = 0.8, drive = 0.35, wow = 1.1, hiss = 0.0011, crackle = 1.0)
            SoundScene.TAPE -> SceneRecipe(low = 70.0, high = 6_500.0, bumpHz = 110.0, bumpDb = 3.0, width = 0.75, drive = 1.1, wow = 1.7, flutter = 0.07, hiss = 0.0035)
            SoundScene.RADIO -> SceneRecipe(low = 420.0, high = 3_100.0, steep = true, bumpHz = 1_500.0, bumpDb = 5.0, width = 0.0, drive = 2.2, hiss = 0.006, crackle = 0.35, sway = 0.22, gainDb = 3.0)
            SoundScene.STAGE -> SceneRecipe(low = 28.0, high = 15_000.0, bumpHz = 95.0, bumpDb = 4.0, width = 1.35, drive = 0.25, wet = 0.42, room = 0.86, damp = 0.35, waitMs = 32.0, away = 0.12, gainDb = -1.0)
            SoundScene.FAR -> SceneRecipe(low = 140.0, high = 950.0, steep = true, bumpHz = 330.0, bumpDb = 3.0, width = 0.25, wet = 0.8, room = 0.84, damp = 0.65, waitMs = 45.0, away = 0.6, gainDb = 6.5)
            SoundScene.WATER -> SceneRecipe(low = 30.0, high = 520.0, steep = true, bumpHz = 260.0, bumpDb = 4.0, width = 1.2, wow = 5.0, wet = 0.4, room = 0.78, damp = 0.8, waitMs = 12.0, away = 0.2, sway = 0.18, gainDb = 3.5)
            SoundScene.ORBIT -> SceneRecipe(width = 0.35, wet = 0.16, room = 0.7, damp = 0.45, waitMs = 10.0, orbit = 1.0, gainDb = 2.5)
        }
    }
}

/** İkinci dereceden süzgeç: alçak geçiren, yüksek geçiren ya da tepe. */
internal class Pole(rate: Int, hz: Double, q: Double, kind: Int, db: Double = 0.0) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double
    private var x1 = 0.0
    private var x2 = 0.0

    init {
        val w = 2 * PI * hz.coerceAtMost(rate * 0.45) / rate
        val c = cos(w)
        val alpha = sin(w) / (2 * q)
        val a = 10.0.pow(db / 40)
        val a0 = if (kind == BUMP) 1 + alpha / a else 1 + alpha
        when (kind) {
            LOW_PASS -> { b0 = (1 - c) / 2 / a0; b1 = (1 - c) / a0; b2 = b0 }
            HIGH_PASS -> { b0 = (1 + c) / 2 / a0; b1 = -(1 + c) / a0; b2 = b0 }
            else -> { b0 = (1 + alpha * a) / a0; b1 = -2 * c / a0; b2 = (1 - alpha * a) / a0 }
        }
        a1 = -2 * c / a0
        a2 = (if (kind == BUMP) 1 - alpha / a else 1 - alpha) / a0
    }

    fun pass(x: Double): Double {
        val y = b0 * x + x1
        x1 = b1 * x - a1 * y + x2
        x2 = b2 * x - a2 * y
        return y
    }

    companion object {
        const val LOW_PASS = 0
        const val HIGH_PASS = 1
        const val BUMP = 2
    }
}

/** Sahnenin çalan sese uygulanması, iki kanal, -1 ile 1 arası. */
internal class SceneVoice(private val recipe: SceneRecipe, private val rate: Int, seed: Int = 1) {
    var left = 0.0
        private set
    var right = 0.0
        private set

    private fun poles(): List<Pole> = buildList {
        if (recipe.low > 21) add(Pole(rate, recipe.low, 0.7, Pole.HIGH_PASS))
        if (recipe.high < 19_500) add(Pole(rate, recipe.high, if (recipe.steep) 0.54 else 0.7, Pole.LOW_PASS))
        if (recipe.high < 19_500 && recipe.steep) add(Pole(rate, recipe.high, 1.3, Pole.LOW_PASS))
        if (abs(recipe.bumpDb) > 0.1) add(Pole(rate, recipe.bumpHz, 0.8, Pole.BUMP, recipe.bumpDb))
    }

    private val leftPoles = poles().toTypedArray()
    private val rightPoles = poles().toTypedArray()

    /** Geçmişi tutan halka; kesirli yerden okunur. */
    private class Line(size: Int) {
        private val data = DoubleArray(size.coerceAtLeast(4))
        private var at = 0

        fun put(x: Double) {
            data[at] = x
            if (++at == data.size) at = 0
        }

        fun get(back: Double): Double {
            val whole = back.toInt()
            val part = back - whole
            val first = data[Math.floorMod(at - 1 - whole, data.size)]
            return first + (data[Math.floorMod(at - 2 - whole, data.size)] - first) * part
        }
    }

    private val moves = recipe.wow > 0 || recipe.flutter > 0
    private val middle = (recipe.wow + recipe.flutter) * rate / 1_000 + 2
    private val leftTape = Line((middle * 2 + 8).toInt())
    private val rightTape = Line((middle * 2 + 8).toInt())

    /** Yankı: her kanalda sekiz geri beslemeli, dört yayıcı gecikme (Schroeder). */
    private inner class Room(private val spread: Int) {
        private inner class Comb(length: Int) {
            private val data = DoubleArray((length + spread) * rate / 44_100)
            private var at = 0
            private var dull = 0.0

            fun pass(x: Double): Double {
                val y = data[at]
                dull = y * (1 - recipe.damp) + dull * recipe.damp
                data[at] = x + dull * recipe.room
                if (++at == data.size) at = 0
                return y
            }
        }

        private inner class Spread(length: Int) {
            private val data = DoubleArray((length + spread) * rate / 44_100)
            private var at = 0

            fun pass(x: Double): Double {
                val old = data[at]
                data[at] = x + old * 0.5
                if (++at == data.size) at = 0
                return old - x
            }
        }

        private val combs = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617).map { Comb(it) }.toTypedArray()
        private val spreads = intArrayOf(556, 441, 341, 225).map { Spread(it) }.toTypedArray()

        fun pass(x: Double): Double {
            var sum = 0.0
            for (comb in combs) sum += comb.pass(x)
            for (one in spreads) sum = one.pass(sum)
            return sum
        }
    }

    private val rooms = if (recipe.wet > 0) arrayOf(Room(0), Room(23)) else null
    private val wait = Line((recipe.waitMs * rate / 1_000).toInt() + 4)
    private val waitBack = recipe.waitMs * rate / 1_000

    /** Dönen seste uzak kulağa geç varan ses; en çok 0,65 ms. */
    private val ears = arrayOf(Line(rate / 1_000 + 8), Line(rate / 1_000 + 8))
    private val dull = DoubleArray(2)

    private var time = 0.0
    private var noise = seed * 7_919 + 104_729
    private var hum = 0.0
    private var click = 0.0
    private var clickFade = 0.0
    private val gain = 10.0.pow(recipe.gainDb / 20)
    private val steps = 2.0.pow(recipe.bits - 1)

    private fun random(): Double {
        noise = noise xor (noise shl 13)
        noise = noise xor (noise ushr 17)
        noise = noise xor (noise shl 5)
        return noise / 2_147_483_648.0
    }

    fun pass(l: Double, r: Double) {
        time += 1.0 / rate
        val mid = (l + r) / 2
        val side = (l - r) / 2 * recipe.width
        var a = mid + side
        var b = mid - side
        if (moves) {
            leftTape.put(a)
            rightTape.put(b)
            val bend = (recipe.wow * (0.7 * sin(2 * PI * 0.55 * time) + 0.3 * sin(2 * PI * 0.23 * time + 1)) + recipe.flutter * sin(2 * PI * 6.3 * time)) * rate / 1_000
            a = leftTape.get(middle + bend)
            b = rightTape.get(middle + bend)
        }
        for (pole in leftPoles) a = pole.pass(a)
        for (pole in rightPoles) b = pole.pass(b)
        if (recipe.drive > 0) {
            // Yumuşak ezilme; sessiz yerin yüksekliği aynı kalır.
            val push = 1 + recipe.drive
            a = tanh(a * push) / push * (1 + recipe.drive * 0.35)
            b = tanh(b * push) / push * (1 + recipe.drive * 0.35)
        }
        if (recipe.bits < 15.9) {
            a = Math.rint(a * steps) / steps
            b = Math.rint(b * steps) / steps
        }
        if (recipe.sway > 0) {
            val level = 1 - recipe.sway * (0.5 + 0.5 * sin(2 * PI * 0.17 * time) * cos(2 * PI * 0.071 * time))
            a *= level
            b *= level
        }
        rooms?.let { rooms ->
            wait.put((a + b) / 2)
            val x = wait.get(waitBack) * 0.03
            val direct = 1 - recipe.away
            a = a * direct + rooms[0].pass(x) * recipe.wet
            b = b * direct + rooms[1].pass(x) * recipe.wet
        }
        if (recipe.orbit > 0) orbit(a, b).let { a = left; b = right }
        if (recipe.hiss > 0) {
            // Tiz hışırtı biraz yumuşatılır.
            hum += (random() - hum) * 0.45
            a += hum * recipe.hiss
            b += (hum * 0.6 + random() * 0.4) * recipe.hiss
        }
        if (recipe.crackle > 0) {
            // Saniyede birkaç küçük çıtırtı, arada bir iri.
            if (abs(random()) < 9.0 / rate) {
                val big = random()
                click = (0.006 + 0.05 * big * big * big * big) * (if (random() > 0) 1 else -1)
                clickFade = exp(-1.0 / (rate * (0.00012 + 0.0004 * abs(random()))))
            }
            a += click * recipe.crackle
            b += click * recipe.crackle * 0.8
            click *= -clickFade
        }
        left = soft(a * gain)
        right = soft(b * gain)
    }

    private fun orbit(l: Double, r: Double) {
        val turn = 2 * PI * time / ORBIT_SECONDS
        val aside = sin(turn) * recipe.orbit
        // Arkadayken biraz boğuk ve kısık.
        val behind = (0.5 - 0.5 * cos(turn)) * recipe.orbit
        val mid = (l + r) / 2
        val keep = 1 - recipe.orbit * 0.75
        for (ear in 0..1) {
            val near = if (ear == 0) -aside else aside
            ears[ear].put(mid * (1 - keep) + (if (ear == 0) l else r) * keep)
            val late = ears[ear].get((0.65 * (0.5 - near * 0.5)) * rate / 1_000)
            val open = (0.85 - 0.55 * ((0.5 - near * 0.5) * recipe.orbit) - 0.2 * behind).coerceIn(0.08, 1.0)
            dull[ear] += (late - dull[ear]) * open
            val heard = dull[ear] * sqrt(1 + near * 0.82) * (1 - 0.15 * behind)
            if (ear == 0) left = heard else right = heard
        }
    }

    /** Tavana yaklaşınca yumuşar, taşmaz. */
    private fun soft(x: Double): Double {
        val high = abs(x)
        if (high <= KNEE) return x
        val y = KNEE + (1 - KNEE) * tanh((high - KNEE) / (1 - KNEE))
        return if (x < 0) -y else y
    }

    private companion object {
        const val KNEE = 0.82
        const val ORBIT_SECONDS = 11.0
    }
}

/** Art arda çalışan sahneler; birinin çıkışı ötekine girer. */
private class SceneRack(tuning: SceneTuning, rate: Int) {
    private val voices = tuning.heard.mapIndexed { i, (scene, amount) -> SceneVoice(SceneRecipe.of(scene).at(amount / 100.0), rate, seed = i + 1) }.toTypedArray()
    var left = 0.0
        private set
    var right = 0.0
        private set

    fun pass(l: Double, r: Double) {
        left = l
        right = r
        for (voice in voices) {
            voice.pass(left, right)
            left = voice.left
            right = voice.right
        }
    }
}

/** Sahnelerin çalan sese uygulanması. Değişince eskisi ile yenisi bir süre birlikte hesaplanır, geçiş duyulmaz. */
class SceneFlow(private val rate: Int, private val channels: Int) {
    private var applied: SceneTuning? = null
    private var voice: SceneRack? = null
    private var old: SceneRack? = null
    private var fade = 1.0
    private val step = 1.0 / (rate * FADE_SECONDS)

    /** Ses hiç değişmeyecekse true. */
    fun idle(wanted: SceneTuning): Boolean {
        val same = applied?.let { it == wanted || !it.on && !wanted.on } == true
        // Kaydırıcı çekilirken her adımda değil, süren geçiş bitince.
        if (!same && fade >= 1) {
            old = voice
            fade = if (applied == null) 1.0 else 0.0
            voice = if (wanted.on) SceneRack(wanted, rate) else null
            applied = wanted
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
            a = a * fade + c * (1 - fade)
            b = b * fade + d * (1 - fade)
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

    private companion object {
        const val FULL = 32_768.0
        const val FADE_SECONDS = 0.18
    }
}
