package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion

private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Telefonun üstünden ışık iner, onaylanınca bilgisayara geçer; kapaklar telefondaki listeden bilgisayardakine akar. */
@Composable
internal fun PcShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val top = maxHeight * (if (big) 0.17f else 0.135f)
    val pcW = minOf(maxWidth * 0.62f, maxHeight * 0.52f)
    val pcH = pcW * 0.62f
    val phoneW = pcW * 0.30f
    val phoneH = phoneW * 2.05f
    val gap = pcW * 0.07f
    val left = (maxWidth - pcW - phoneW - gap) / 2
    val phoneTop = top + pcH * 0.16f
    val pcLeft = left + phoneW + gap
    // 0,3-1,4 ışık telefona iner; 1,9'da onay; 2-3 ışık bilgisayara geçer; sonra kapaklar akar.
    fun lit() = if (!Motion.enabled) 1f else ease((time.value - 0.3f) / 1.1f) * (1 - ease((time.value - 7.2f) / 0.7f))
    fun there() = if (!Motion.enabled) 1f else ease((time.value - 2f) / 0.9f) * (1 - ease((time.value - 7.2f) / 0.7f))
    val blue = Color(0xFF7FB2FF)
    Canvas(Modifier.fillMaxSize()) {
        val pc = Rect(Offset(pcLeft.toPx(), top.toPx()), Size(pcW.toPx(), pcH.toPx()))
        val phone = Rect(Offset(left.toPx(), phoneTop.toPx()), Size(phoneW.toPx(), phoneH.toPx()))
        fun glow(at: Rect, level: Float) {
            if (level <= 0.01f) return
            val center = Offset(at.center.x, at.top)
            drawCircle(Brush.radialGradient(listOf(blue.copy(alpha = 0.55f * level), Color.Transparent), center, at.width * 0.95f), at.width * 0.95f, center)
        }
        glow(phone, lit())
        glow(pc, there())
        fun screen(at: Rect, corner: Float, level: Float) {
            drawRoundRect(Color(0xFF17171B), at.topLeft, at.size, CornerRadius(corner))
            // Işık ekranın üstünden içeri yayılır.
            drawRoundRect(Brush.verticalGradient(0f to blue.copy(alpha = 0.75f * level), 0.55f to Color.Transparent, startY = at.top, endY = at.bottom), at.topLeft, at.size, CornerRadius(corner))
            drawRoundRect(Color(0xFF5B5B66), at.topLeft, at.size, CornerRadius(corner), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
        }
        screen(pc, 10.dp.toPx(), there())
        val foot = Size(pc.width * 1.12f, 7.dp.toPx())
        drawRoundRect(Color(0xFF5B5B66), Offset(pc.center.x - foot.width / 2, pc.bottom + 3.dp.toPx()), foot, CornerRadius(foot.height / 2))
        // Omurga: bilgisayardaki uygulamanın ortasındaki sütun.
        drawRect(Color.White.copy(alpha = 0.10f), Offset(pc.left + pc.width * 0.60f, pc.top + 2.dp.toPx()), Size(pc.width * 0.09f, pc.height - 4.dp.toPx()))
        screen(phone, 14.dp.toPx(), lit())
        drawCircle(Color.Black, 3.5.dp.toPx(), Offset(phone.center.x, phone.top + 10.dp.toPx()))
    }
    // Aynı üç şarkı iki yerde.
    val small = phoneW * 0.30f
    val row = phoneH * 0.24f
    repeat(3) { i ->
        fun go() = if (!Motion.enabled) 1f else ease((time.value - 2.9f - i * 0.45f) / 0.9f) * (1 - ease((time.value - 7.2f) / 0.7f))
        val fromX = left + phoneW * 0.14f
        val fromY = phoneTop + phoneH * 0.24f + row * i
        val toX = pcLeft + pcW * 0.07f
        val toY = top + pcH * 0.16f + pcH * 0.265f * i
        Art(covers, i, Modifier.padding(start = fromX, top = fromY).size(small), 6)
        Art(covers, i, Modifier.padding(start = fromX, top = fromY).size(small).graphicsLayer {
            val part = go()
            translationX = (toX - fromX).toPx() * part
            translationY = (toY - fromY).toPx() * part - 26.dp.toPx() * 4 * part * (1 - part)
            alpha = if (part <= 0f) 0f else 1f
        }, 6)
        Canvas(Modifier.fillMaxSize()) {
            fun line(x: Float, y: Float, w: Float, level: Float) = drawRoundRect(Color.White.copy(alpha = 0.42f * level), Offset(x, y - 3.dp.toPx()), Size(w, 5.dp.toPx()), CornerRadius(3.dp.toPx()))
            line((fromX + small + 7.dp).toPx(), (fromY + small / 2).toPx(), (phoneW * 0.36f).toPx(), 1f)
            line((toX + small + 9.dp).toPx(), (toY + small / 2).toPx(), (pcW * (0.30f - 0.05f * i)).toPx(), ease((go() - 0.8f) / 0.2f))
        }
    }
}
