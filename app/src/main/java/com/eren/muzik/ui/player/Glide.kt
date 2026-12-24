package com.eren.muzik.ui.player

import kotlin.math.abs
import kotlin.math.exp

/**
 * Elle gezdikten sonra söylenen satıra dönüş: hızlı başlar, yaklaştıkça yavaşlar. [remaining] kalan yol, piksel;
 * bu karede gidilecek kadarını verir. Saniyede en çok [SCREENS] ekran boyu.
 */
internal fun glideStep(remaining: Float, dtMs: Long, screen: Float): Float {
    val dt = dtMs.coerceIn(1, 40) / 1000f
    val most = screen * SCREENS * dt
    val step = (remaining * (1f - exp(-EASE * dt))).coerceIn(-most, most)
    // Son pikselleri sürüklemesin.
    return if (abs(remaining) < 2f) remaining else if (abs(step) < 1f) if (remaining > 0) 1f else -1f else step
}

private const val EASE = 7.5f
private const val SCREENS = 6f
