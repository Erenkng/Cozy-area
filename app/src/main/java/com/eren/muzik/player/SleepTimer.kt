package com.eren.muzik.player

import com.eren.muzik.core.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface SleepPlan {
    /** [endsAt] Clock.elapsedMs cinsinden. */
    /** [meltMs] sesin eriyeceği son bölüm; sıfırsa yalnız son yarım dakikada kısılır. */
    data class At(val endsAt: Long, val meltMs: Long = 0) : SleepPlan
    data object EndOfSong : SleepPlan

    /** Çalanla birlikte [left] şarkı daha; sonuncusunda [EndOfSong] olur. */
    data class AfterSongs(val left: Int) : SleepPlan
}

/**
 * Uyku zamanlayıcı. Sistem sesine dokunmaz; son 30 saniyede yalnız oynatıcının kendi sesi kısılır.
 * Durum bellektedir: uygulama tamamen kapanırsa zaten çalan bir şey de kalmaz.
 */
class SleepTimer(private val clock: Clock) {
    private val _plan = MutableStateFlow<SleepPlan?>(null)
    val plan: StateFlow<SleepPlan?> = _plan

    fun start(minutes: Int, melts: Boolean = false) {
        _plan.value = SleepPlan.At(clock.elapsedMs() + minutes * MINUTE, if (melts) SleepCurve.window(minutes) else 0)
    }

    private val _preview = MutableStateFlow<Long?>(null)

    /** Erimenin denendiği an; denenmiyorsa null. */
    val preview: StateFlow<Long?> = _preview

    fun tryMelt() {
        _preview.value = clock.elapsedMs()
    }

    fun endPreview() {
        _preview.value = null
    }

    /** Sesin şu anki erime derinliği, 0-1. */
    fun depth(): Float {
        val tried = _preview.value?.let { SleepCurve.preview(clock.elapsedMs() - it) } ?: 0f
        val plan = _plan.value as? SleepPlan.At ?: return tried
        return maxOf(tried, SleepCurve.depth(plan.endsAt - clock.elapsedMs(), plan.meltMs))
    }

    fun atEndOfSong() {
        _plan.value = SleepPlan.EndOfSong
    }

    fun afterSongs(count: Int) {
        _plan.value = if (count <= 1) SleepPlan.EndOfSong else SleepPlan.AfterSongs(count)
    }

    /** Şarkı kendiliğinden bitti; elle geçilen sayılmaz. */
    fun songEnded() {
        (_plan.value as? SleepPlan.AfterSongs)?.let { afterSongs(it.left - 1) }
    }

    /** Süren sayaca ekler; sayaç yoksa bir şey yapmaz. */
    fun extend(minutes: Int) {
        val current = _plan.value as? SleepPlan.At ?: return
        _plan.value = current.copy(endsAt = current.endsAt + minutes * MINUTE)
    }

    fun cancel() {
        _plan.value = null
    }

    /** Kalan süre; "şarkı sonu"nda ya da kapalıyken null. */
    fun remainingMs(): Long? = (_plan.value as? SleepPlan.At)?.let { (it.endsAt - clock.elapsedMs()).coerceAtLeast(0) }

    /** 0 ile 1 arasında; kulak düz azalmayı ani duyduğu için karesiyle kısılır. */
    fun volume(): Float {
        val left = remainingMs() ?: return 1f
        (_plan.value as? SleepPlan.At)?.takeIf { it.meltMs > 0 }?.let { return SleepCurve.volume(left, it.meltMs) }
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
