package com.eren.muzik.ui.player

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Sözlerin kayması. Liste yeni yerine hemen geçer; her satır kendi yayıyla arkadan gelir, alttakiler biraz geç kalkar.
 * Hareket sürerken yeni satır gelirse kimse başa dönmez: her satır o anki yerinden ve hızından devam eder. Satırlar
 * sıklaştıkça yay sertleşir, gecikme kısalır; hızlı sözde de akış yetişir.
 */
internal class LyricSprings(count: Int) {
    private class Step(val at: Long, val total: Float, val first: Int, val delayMs: Float)

    /** Listenin şimdiye dek kaydığı toplam yol; satırlar buna yetişmeye çalışır. */
    private var total = 0f
    private val place = FloatArray(count)
    private val speed = FloatArray(count)
    private val steps = ArrayDeque<Step>()
    private var stiffness = SLOW
    private var last = 0L

    /** Satırın durması gereken yerden uzaklığı, piksel. */
    fun offset(row: Int): Float = if (row in place.indices) total - place[row] else 0f

    val settled: Boolean get() = steps.isEmpty() && place.indices.none { abs(offset(it)) > 0.5f || abs(speed[it]) > 5f }

    /** Liste [px] kaydı; öne gelen satır [active], bir sonrakine [untilNextMs] var. */
    fun move(px: Float, active: Int, untilNextMs: Long, nowMs: Long) {
        total += px
        val hurry = ((CALM_MS - untilNextMs).toFloat() / (CALM_MS - FAST_MS)).coerceIn(0f, 1f)
        stiffness = SLOW + (FAST - SLOW) * hurry
        steps.addLast(Step(nowMs, total, active, DELAY_MS * (1f - 0.75f * hurry)))
    }

    /** Uzağa atlandı ya da animasyon kapalı: herkes yerinde. */
    fun jump() {
        steps.clear()
        place.fill(total)
        speed.fill(0f)
    }

    fun advance(nowMs: Long) {
        val dt = (nowMs - last).coerceIn(0, 48) / 1000f
        last = nowMs
        if (dt == 0f || settled) return
        val slowest = steps.maxOfOrNull { it.at + (it.delayMs * MAX_ORDER).toLong() } ?: 0
        for (row in place.indices) {
            // Satırın sırası gelen en son adım hedefidir.
            var target = steps.firstOrNull()?.let { place[row] } ?: total
            for (step in steps) if (nowMs - step.at >= step.delayMs * (row - step.first + 1).coerceIn(0, MAX_ORDER)) target = step.total
            repeat(PARTS) {
                val h = dt / PARTS
                speed[row] += (stiffness * stiffness * (target - place[row]) - 2 * DAMPING * stiffness * speed[row]) * h
                place[row] += speed[row] * h
            }
        }
        if (nowMs > slowest) steps.clear()
        if (steps.isEmpty()) for (row in place.indices) if (abs(offset(row)) < 0.3f && abs(speed[row]) < 5f) {
            place[row] = total
            speed[row] = 0f
        }
    }

    private companion object {
        const val SLOW = 9f
        const val FAST = 17f
        const val CALM_MS = 2_600L
        const val FAST_MS = 700L
        const val DELAY_MS = 36f
        const val MAX_ORDER = 8
        const val PARTS = 4

        /** Hafifçe geçip yumuşak oturur. */
        val DAMPING = sqrt(0.72f)
    }
}
