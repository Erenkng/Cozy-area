package com.eren.muzik.ui.components

import androidx.compose.runtime.LaunchedEffect
import com.eren.muzik.ui.motion.Power
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.eren.muzik.R

/** Telefonun karı durduran hali; ekranda söylenir ki "neden yağmıyor" sorusu cevapsız kalmasın. */
enum class SnowStop(@param:StringRes val text: Int) {
    SAVER(R.string.snow_saver),
    STILL(R.string.snow_still);

    companion object {
        fun of(context: Context): SnowStop? = when {
            context.getSystemService(PowerManager::class.java).isPowerSaveMode || !Power.saver.flows -> SAVER
            !ValueAnimator.areAnimatorsEnabled() -> STILL
            else -> null
        }
    }
}

/** Pil tasarrufu ya da animasyonlar açılıp kapanınca kendiliğinden yenilenir. */
@Composable
fun rememberSnowStop(): State<SnowStop?> {
    val context = LocalContext.current.applicationContext
    val stop = remember { mutableStateOf(SnowStop.of(context)) }
    val saver = Power.saver
    LaunchedEffect(saver) { stop.value = SnowStop.of(context) }
    DisposableEffect(context) {
        fun look() { stop.value = SnowStop.of(context) }
        val told = object : BroadcastReceiver() { override fun onReceive(from: Context, intent: Intent) = look() }
        val scale = ValueAnimator.DurationScaleChangeListener { look() }
        context.registerReceiver(told, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        ValueAnimator.registerDurationScaleChangeListener(scale)
        look()
        onDispose { context.unregisterReceiver(told); ValueAnimator.unregisterDurationScaleChangeListener(scale) }
    }
    return stop
}
