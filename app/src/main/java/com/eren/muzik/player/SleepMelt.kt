package com.eren.muzik.player

import com.eren.muzik.mix.Room
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.tan

/**
 * Uykuya dalarken duyulan ses: tizler yavaşça kapanır, müzik ağırlaşır (perde biraz iner), uzak bir odadan gelir gibi
 * yankıya karışır. [depth] 0 iken örnekler aynen geçer, 1 en derini. Süre değişmez: şarkı aynı hızda akar, yalnız perdesi iner.
 */
internal class SleepMelt(private val rate: Int, private val channels: Int) {
    @Volatile var depth = 0f

    private var now = 0.0
    private var room = Room()
    private val low = DoubleArray(2 * channels)
    private val line = Array(channels) { FloatArray(SIZE) }
    private val boom = DoubleArray(2 * channels)
    private val rumble = 1 - exp(-2 * PI * 260 / rate)
    private var written = 0

    /** Perdeyi indiren okuma kafasının yazılanın kaç örnek gerisinde olduğu. */
    private var behind = 0.0
    private val slew = 1.0 / (rate * EASE_S)

    val idle: Boolean get() = depth <= 0f && now <= 0.0

    fun pass(frame: DoubleArray) {
        val wanted = depth.toDouble().coerceIn(0.0, 1.0)
        now = if (abs(wanted - now) <= slew) wanted else now + if (wanted > now) slew else -slew
        val g = tan(PI * (OPEN * (SHUT / OPEN).pow(now)).coerceAtMost(rate * 0.45) / rate)
        val heavy = ((now - 0.2) / 0.8).coerceIn(0.0, 1.0)
        behind += DROP * heavy
        if (behind >= GRAIN) behind -= GRAIN
        val part = behind / GRAIN
        val wet = 0.40 * now
        for (c in 0 until channels) {
            line[c][written] = frame[c].toFloat()
            // İki kafa yarım tur arayla okur; biri başa dönerken öteki duyulur, dikiş yeri kapanır.
            val lowered = if (heavy <= 0.0 && behind == 0.0) frame[c] else read(c, behind) * near(part) + read(c, (behind + GRAIN / 2) % GRAIN) * (1 - near(part))
            // Derinleşmeye başlarken kısacık bir geçiş: bekleyen kafaya birden atlanmaz.
            val blend = (now / 0.05).coerceAtMost(1.0)
            val x = frame[c] * (1 - blend) + lowered * blend
            val v3 = x - low[2 * c + 1]
            val a1 = 1 / (1 + g * (g + 1.41421356))
            val v1 = a1 * low[2 * c] + g * a1 * v3
            val v2 = low[2 * c + 1] + g * a1 * low[2 * c] + g * g * a1 * v3
            low[2 * c] = 2 * v1 - low[2 * c]
            low[2 * c + 1] = 2 * v2 - low[2 * c + 1]
            // Süzgeç açıkken bile tizi hafifçe törpüler; başlangıçta asıl sesle karışır ki geçiş duyulmasın.
            val dark = x * (1 - blend) + v2 * blend
            // Yankıya bas girmez: tarak süzgeçlerde birikip gürlerdi.
            for (k in 0..1) boom[2 * c + k] += rumble * ((if (k == 0) dark else boom[2 * c]) - boom[2 * c + k])
            frame[c] = (dark * (1 - 0.5 * wet) + room.run(c, dark - boom[2 * c] - (boom[2 * c] - boom[2 * c + 1])) * wet) * (1 - 0.18 * now)
        }
        written = (written + 1) % SIZE
        if (idle) {
            // Bir dahaki sefere eski yankı duyulmasın.
            room = Room()
            low.fill(0.0)
            boom.fill(0.0)
            behind = 0.0
        }
    }

    private fun read(c: Int, back: Double): Double {
        val whole = floor(back).toInt()
        val part = back - whole
        fun at(d: Int) = line[c][(written - d).mod(SIZE)].toDouble()
        return at(whole) * (1 - part) + at(whole + 1) * part
    }

    /** Kafa ortadayken tam, uçlarda sessiz. */
    private fun near(part: Double) = (1 - abs(2 * part - 1)).let { it * it * (3 - 2 * it) }

    private companion object {
        const val OPEN = 19_000.0
        const val SHUT = 620.0

        /** En derinde perde yüzde sekiz, bir buçuk yarım ses iner. */
        const val DROP = 0.08
        const val GRAIN = 4_800.0
        const val SIZE = 8_192

        /** Sıfırdan sona en çabuk geçiş; iptal edince ses birden açılmasın. */
        const val EASE_S = 4.0
    }
}

/** Uyku zamanlayıcının son dakikaları. [leftMs] kalan süre, [windowMs] erimenin süresi. */
object SleepCurve {
    /** Kaç dakika erisin: en çok sekiz, kısa sayaçta sayacın yarısı. */
    fun window(minutes: Int): Long = minOf(8 * SleepTimer.MINUTE, minutes * SleepTimer.MINUTE / 2)

    /** Başta belli belirsiz, sona doğru derin. */
    fun depth(leftMs: Long, windowMs: Long): Float = if (windowMs <= 0) 0f else (1 - leftMs / windowMs.toFloat()).coerceIn(0f, 1f).pow(1.25f)

    /** Erirken ses son üçte birde kısılır; sonunda çoktan duyulmaz olduğu için kesildiği fark edilmez. */
    fun volume(leftMs: Long, windowMs: Long): Float = (leftMs / (windowMs / 3f).coerceAtLeast(1f)).coerceIn(0f, 1f).let { it * it }

    /** Deneme: on saniyede erir, üç saniyede geri gelir. */
    fun preview(passedMs: Long): Float = when {
        passedMs < 0 || passedMs >= PREVIEW_MS -> 0f
        passedMs < 10_000 -> passedMs / 10_000f
        else -> 1 - (passedMs - 10_000) / (PREVIEW_MS - 10_000f)
    }

    const val PREVIEW_MS = 13_000L
}
