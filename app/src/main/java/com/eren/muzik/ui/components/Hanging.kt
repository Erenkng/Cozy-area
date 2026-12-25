package com.eren.muzik.ui.components

import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Hesap bu adımla yürür; kare aralığı ne olursa olsun sonuç aynıdır ve sarsıntı patlamaz. */
private const val STEP = 1 / 120f

/** Geçen süreyi eşit adımlara böler. Uzun aradan sonra en çok onda bir saniye yürür. */
internal class Pace {
    private var last = -1f
    private var left = 0f
    fun run(now: Float, step: (Float) -> Unit) {
        if (last >= 0f) left += (now - last).coerceIn(0f, 0.1f)
        last = now
        while (left >= STEP) { left -= STEP; step(STEP) }
    }
}

/** Yan yana asılı sarkaçlar. Açı radyan, 0 dik aşağı. [pull] yerçekiminin boya oranı, [drag] havanın yavaşlatması. */
internal class Swings(val count: Int, private val pull: (Int) -> Float, private val drag: Float) {
    val angle = FloatArray(count)
    private val speed = FloatArray(count)

    fun push(i: Int, by: Float) { speed[i] = (speed[i] + by).coerceIn(-FASTEST, FASTEST) }

    fun step(dt: Float) {
        for (i in 0 until count) {
            speed[i] += (-pull(i) * sin(angle[i]) - drag * speed[i]) * dt
            angle[i] += speed[i] * dt
        }
    }

    private companion object { const val FASTEST = 9f }
}

/**
 * İki ucundan asılı ip: noktalar kendi hızıyla sürer, yerçekimi çeker, komşu aralıkları sabit kalır. Ölçüler piksel.
 * [sag] dururken ortasının ne kadar sarktığı.
 */
internal class Rope(private val left: Float, private val right: Float, private val top: Float, sag: Float, val parts: Int, private val gravity: Float) {
    val x = FloatArray(parts + 1) { left + (right - left) * it / parts }
    val y = FloatArray(parts + 1) { val k = it / parts.toFloat(); top + 4 * k * (1 - k) * sag }
    private val oldX = x.copyOf()
    private val oldY = y.copyOf()
    private val rest = (right - left).let { it * (1 + 8f / 3 * (sag / it) * (sag / it)) } / parts

    /** Noktanın hızına ekler; saniyede piksel. */
    fun push(i: Int, vx: Float, vy: Float) {
        if (i == 0 || i == parts) return
        oldX[i] -= vx * STEP
        oldY[i] -= vy * STEP
    }

    fun step(dt: Float) {
        for (i in 1 until parts) {
            val nx = x[i] + (x[i] - oldX[i]) * SLOW
            val ny = y[i] + (y[i] - oldY[i]) * SLOW + gravity * dt * dt
            oldX[i] = x[i]; oldY[i] = y[i]
            x[i] = nx; y[i] = ny
        }
        // Az yinelenirse ip lastik gibi uzar.
        repeat(24) {
            for (i in 0 until parts) {
                val dx = x[i + 1] - x[i]
                val dy = y[i + 1] - y[i]
                val long = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
                val fix = (long - rest) / long
                val a = if (i == 0) 0f else if (i == parts - 1) 1f else 0.5f
                x[i] += dx * fix * a; y[i] += dy * fix * a
                x[i + 1] -= dx * fix * (1 - a); y[i + 1] -= dy * fix * (1 - a)
            }
        }
    }

    /** Noktanın yatay hızı; ucundaki ampul bununla geride kalır. */
    fun speed(i: Int) = (x[i] - oldX[i]) / STEP
    fun still() = (1 until parts).all { abs(x[it] - oldX[it]) < 0.02f && abs(y[it] - oldY[it]) < 0.02f }

    private companion object { const val SLOW = 0.986f }
}
