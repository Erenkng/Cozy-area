package com.eren.muzik.ui.onboarding

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Power
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.Liquid
import com.eren.muzik.ui.player.rememberCoverClock
import kotlinx.coroutines.flow.drop

/** Gösteri sürerken saat ve gezinme çubukları gizlenir; kenardan çekince bir süre görünür. */
@Composable
internal fun HidesBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** Yeniliğin rengiyle dört tonluk zemin: üstte ışık, altta gece. */
private fun tones(color: Long): List<Color> {
    val own = Color(color)
    return listOf(lerp(own, Color.Black, 0.46f), lerp(own, Color(0xFF1B0B3A), 0.66f), lerp(own, Color(0xFF07131F), 0.80f), lerp(own, Color.Black, 0.30f))
}

/**
 * Bütün sayfaların arkasında tek bir akan zemin: kaydırdıkça bir yeniliğin rengi ötekininkine erir, yeni sayfa yerine
 * oturunca kabarır. Yazının durduğu alt yarı koyudur.
 */
@Composable
internal fun NewsGround(news: List<News>, first: Int, pager: PagerState, ground: Color) {
    val liquid = remember { Liquid() }
    val beat = remember { BeatFlow() }
    val swell = remember { Animatable(0f) }
    val clock = rememberCoverClock(running = true, restMs = 24)
    val haptics = rememberHaptics()
    val all = remember(news) { news.map { tones(it.color) } }
    // Kapak sayfası ilk yeniliğin rengindedir.
    val colors: List<State<Color>> = remember(all, pager) {
        List(4) { tone ->
            derivedStateOf {
                val at = (pager.currentPage + pager.currentPageOffsetFraction - first).coerceIn(0f, all.lastIndex.toFloat())
                val left = at.toInt().coerceAtMost(all.lastIndex)
                lerp(all[left][tone], all[minOf(left + 1, all.lastIndex)][tone], at - left)
            }
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect {
            haptics.tick()
            swell.snapTo(0f)
            swell.animateTo(0.9f, tween(140))
            swell.animateTo(0f, tween(900))
        }
    }
    val plain = Power.saver.black
    Spacer(Modifier.fillMaxSize().drawBehind {
        if (!plain) {
            beat.pulse.floatValue = swell.value
            liquid.draw(this, Rect(0f, 0f, size.width, size.height), 0f, colors, clock.value, beat)
        }
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.36f to ground.copy(alpha = 0.10f), 0.62f to ground.copy(alpha = 0.72f), 1f to ground.copy(alpha = 0.96f)))
    })
}
