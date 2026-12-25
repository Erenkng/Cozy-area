package com.eren.muzik.ui.gesture

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class Axis { HORIZONTAL, VERTICAL }

/**
 * Parmağın yönüne bir kez karar verir (mimari bölüm 7): [thresholdPx] kadar bekler, eksenden en çok 30 derece
 * sapan harekete kilitlenir. Çapraz harekette karar vermez; böylece eğik kaydırma yanlış işi yapmaz [Q37].
 */
class AxisLock(private val thresholdPx: Float) {
    private var x = 0f
    private var y = 0f
    var axis: Axis? = null
        private set

    fun add(dx: Float, dy: Float): Axis? {
        x += dx
        y += dy
        if (axis == null && hypot(x, y) >= thresholdPx) {
            val degrees = Math.toDegrees(atan2(abs(y), abs(x)).toDouble())
            axis = when {
                degrees <= TOLERANCE -> Axis.HORIZONTAL
                degrees >= 90 - TOLERANCE -> Axis.VERTICAL
                else -> null
            }
        }
        return axis
    }

    private companion object {
        const val TOLERANCE = 30.0
    }
}

/**
 * Kapak bırakılınca kaç sayfa gidileceği: -1, 0 ya da 1. [dragged] kapağın genişliğine göre çekilen pay
 * (sola eksi), [velocity] saniyedeki dp. %35 ya da hızlı fırlatma; ters yöne fırlatmak vazgeçmektir [Q09].
 */
fun swipePages(dragged: Float, velocity: Float): Int = when {
    velocity <= -FLING_DP && dragged < 0 -> 1
    velocity >= FLING_DP && dragged > 0 -> -1
    abs(velocity) >= FLING_DP -> 0
    dragged <= -SWIPE_THRESHOLD -> 1
    dragged >= SWIPE_THRESHOLD -> -1
    else -> 0
}

const val SWIPE_THRESHOLD = 0.35f
private const val FLING_DP = 500f
