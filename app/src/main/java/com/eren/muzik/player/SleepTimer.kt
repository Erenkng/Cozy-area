package com.eren.muzik.player

import com.eren.muzik.core.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface SleepPlan {
    /** [endsAt] Clock.elapsedMs cinsinden. */
    data class At(val endsAt: Long) : SleepPlan
    data object EndOfSong : SleepPlan
}

/**
 * Uyku zamanlayıcı. Sistem sesine dokunmaz; son 30 saniyede yalnız oynatıcının kendi sesi kısılır.
 * Durum bellektedir: uygulama tamamen kapanırsa zaten çalan bir şey de kalmaz.
 */
class SleepTimer(private val clock: Clock) {
    private val _plan = MutableStateFlow<SleepPlan?>(null)
    val plan: StateFlow<SleepPlan?> = _plan

    fun start(minutes: Int) {
        _plan.value = SleepPlan.At(clock.elapsedMs() + minutes * MINUTE)
    }

    fun atEndOfSong() {
        _plan.value = SleepPlan.EndOfSong
    }

    /** Süren sayaca ekler; sayaç yoksa bir şey yapmaz. */
    fun extend(minutes: Int) {
        val current = _plan.value as? SleepPlan.At ?: return
        _plan.value = SleepPlan.At(current.endsAt + minutes * MINUTE)
    }

    fun cancel() {
        _plan.value = null
    }

    /** Kalan süre; "şarkı sonu"nda ya da kapalıyken null. */
    fun remainingMs(): Long? = (_plan.value as? SleepPlan.At)?.let { (it.endsAt - clock.elapsedMs()).coerceAtLeast(0) }

    /** 0 ile 1 arasında; kulak düz azalmayı ani duyduğu için karesiyle kısılır. */
    fun volume(): Float {
        val left = remainingMs() ?: return 1f
        val share = (left / FADE_MS.toFloat()).coerceIn(0f, 1f)
        return share * share
    }

    companion object {
        const val MINUTE = 60_000L
        const val FADE_MS = 30_000L

        /** Ekranda yazan dakika; 1 dakikanın altında da "1" görünür. */
        fun minutesLeft(remainingMs: Long): Int = ((remainingMs + MINUTE - 1) / MINUTE).toInt()
    }
}
