package com.eren.muzik.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import android.animation.ValueAnimator
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** Bütün yaylar ve süreler burada (mimari bölüm 8). Sistem animasyonları kapalıysa hepsi 150 ms'lik geçişe döner. */
object Motion {
    /** false ise sürekli dönen, dalgalanan ve uçan hiçbir şey gösterilmez. */
    val enabled: Boolean get() = Power.saver.transitions && ValueAnimator.areAnimatorsEnabled()

    fun <T> fastSpatial(): FiniteAnimationSpec<T> = pick(0.6f, 800f)
    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = pick(0.8f, 380f)
    fun <T> slowSpatial(): FiniteAnimationSpec<T> = pick(0.8f, 200f)
    fun <T> pager(): FiniteAnimationSpec<T> = pick(0.9f, 700f)
    fun <T> defaultEffects(): FiniteAnimationSpec<T> = pick(1f, 1600f)

    /** Kapak rengi değişimi [M07]. */
    fun <T> colorFlow(): FiniteAnimationSpec<T> = tween(if (enabled) 450 else 150)

    /** Şarkı değişince ad: kapağın karışmasıyla aynı ağırlıkta, eskisi sönmeden yenisi binmez. */
    fun <T> songIn(): FiniteAnimationSpec<T> = tween(if (enabled) 620 else 150, if (enabled) 200 else 0)
    fun <T> songOut(): FiniteAnimationSpec<T> = tween(if (enabled) 300 else 150)
    fun <T> songSlide(): FiniteAnimationSpec<T> = tween(if (enabled) 820 else 0, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f))

    /** Çal ve duraklat simgesinin dönüşümü [M04]. */
    fun <T> iconMorph(): FiniteAnimationSpec<T> = tween(if (enabled) 200 else 0)

    /** Çalan çubukların durulması, sıraya uçan kapak [M11]. */
    fun <T> wave(): FiniteAnimationSpec<T> = tween(300)
    fun <T> flight(): FiniteAnimationSpec<T> = tween(350)

    /** Sekme değişimi ve yüklenen kapak [M15, M17]. */
    fun <T> fade(): FiniteAnimationSpec<T> = tween(150)

    private fun <T> pick(damping: Float, stiffness: Float): FiniteAnimationSpec<T> =
        if (enabled) spring(damping, stiffness) else tween(150)
}

fun lerp(from: Float, to: Float, amount: Float): Float = from + (to - from) * amount

/** [amount] değerinin [from]..[to] arasındaki payı, 0 ile 1 arasında. */
fun segment(amount: Float, from: Float, to: Float): Float = ((amount - from) / (to - from)).coerceIn(0f, 1f)
