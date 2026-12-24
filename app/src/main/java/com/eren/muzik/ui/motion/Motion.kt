package com.eren.muzik.ui.motion

import android.animation.ValueAnimator
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** Bütün yaylar burada (mimari bölüm 8). Sistem animasyonları kapalıysa hepsi 150 ms'lik geçişe döner. */
object Motion {
    fun <T> fastSpatial() = pick<T>(0.6f, 800f)
    fun <T> defaultSpatial() = pick<T>(0.8f, 380f)
    fun <T> slowSpatial() = pick<T>(0.8f, 200f)
    fun <T> pager() = pick<T>(0.9f, 700f)
    fun <T> defaultEffects() = pick<T>(1f, 1600f)

    private fun <T> pick(damping: Float, stiffness: Float): AnimationSpec<T> =
        if (ValueAnimator.areAnimatorsEnabled()) spring(damping, stiffness) else tween(150)
}
