package com.eren.muzik.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.motion.lerp
import kotlin.math.PI
import kotlin.math.sin

/** Logodaki M'nin çubukları: üst ve alt uç, yüksekliğe oranla. ic_launcher_foreground ile aynı. */
private val LOGO = listOf(0f to 1f, 0.06f to 0.62f, 0.32f to 0.88f, 0.06f to 0.62f, 0f to 1f)

/** En / boy oranı; [Modifier] buna uymalı. */
const val LOGO_ASPECT = 522f / 480f

/**
 * Logo, canlı ses çubukları olarak. [dance] 0 iken M, 1 iken oynayan çubuklar; [time] saniye. [appear] 0'dan 1'e
 * çubukları soldan sağa büyütür. Değerler yalnız çizimde okunur.
 */
@Composable
fun LogoBars(color: Color, modifier: Modifier, dance: () -> Float = { 0f }, time: () -> Float = { 0f }, appear: () -> Float = { 1f }) =
    Canvas(modifier) {
        val unit = size.width / 522f
        val width = 82 * unit
        LOGO.forEachIndexed { i, (top, bottom) ->
            val wave = 0.5f + 0.5f * sin(time() * 2 * PI.toFloat() * 1.15f + i * 1.25f)
            val half = lerp(0.14f, 0.5f, wave)
            val from = lerp(top, 0.5f - half, dance())
            val to = lerp(bottom, 0.5f + half, dance())
            val shown = ((appear() * 1.8f) - i * 0.2f).coerceIn(0f, 1f)
            val center = (from + to) / 2
            val y0 = lerp(center, from, shown) * size.height
            val y1 = lerp(center, to, shown) * size.height
            val height = maxOf(y1 - y0, width * shown)
            drawRoundRect(color, Offset(i * (82 + 28) * unit, (y0 + y1 - height) / 2), Size(width, height), CornerRadius(width / 2), alpha = shown)
        }
    }
