package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.player.PhoneLook
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.tablet.LargeLook
import kotlin.math.abs
import kotlin.math.sin

/** Küçük resimde kullanılan renkler ve çalan kapak. */
internal class LookInk(val tone: Color, val accent: Color, val cover: Painter?, val tiles: List<Color>)

/** Resmin en boy oranı: açık katlanabilir. */
internal const val LOOK_WIDE = 724f
internal const val LOOK_HIGH = 784f

private val Ground = Color(0xFF121214)
private val Surface = Color(0xFF242429)
private val Soft = Color.White.copy(alpha = 0.16f)
private val Word = Color.White.copy(alpha = 0.78f)
private val Dim = Color.White.copy(alpha = 0.34f)

/**
 * Düzenin küçük, sade resmi; gerçek ölçülerden çizilir. [p] telefonun açılması, 0-1; [open] oynatıcının açılması, 0-1.
 * [seen] kapalıyken görünen yarı: 0 iken yalnız telefonun boyu, 1 iken bütün ekran.
 */
internal fun DrawScope.drawLook(look: LargeLook, ink: LookInk, p: Float, open: Float) {
    val u = size.width / LOOK_WIDE
    scale(u, Offset.Zero) {
        val left = 362f * (1f - segment(p, 0f, 0.9f))
        val frame = Path().apply { addRoundRect(RoundRect(Rect(left, 0f, LOOK_WIDE, LOOK_HIGH), CornerRadius(44f))) }
        clipPath(frame) {
            drawRect(Ground, size = Size(LOOK_WIDE, LOOK_HIGH))
            when (look) {
                LargeLook.PAGES -> pages(ink, p, open)
                LargeLook.SLEEVE -> sleeve(ink, p, open)
                LargeLook.ROW -> row(ink, p, open)
                LargeLook.EVENING -> evening(ink, p, open)
                LargeLook.RULER -> ruler(ink, p, open)
            }
        }
    }
}

private fun DrawScope.block(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float = 0f, alpha: Float = 1f) {
    if (alpha > 0f) drawRoundRect(color, Offset(x, y), Size(w.coerceAtLeast(0f), h.coerceAtLeast(0f)), CornerRadius(r), alpha = alpha)
}

private fun DrawScope.cover(ink: LookInk, x: Float, y: Float, side: Float, r: Float = 0f, fade: Boolean = false) {
    val path = Path().apply { addRoundRect(RoundRect(Rect(x, y, x + side, y + side), CornerRadius(r))) }
    clipPath(path) {
        drawRect(ink.accent, Offset(x, y), Size(side, side))
        ink.cover?.let { art -> translate(x, y) { with(art) { draw(Size(side, side)) } } }
        if (fade) drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to ink.tone, startY = y + side * 0.58f, endY = y + side), Offset(x, y), Size(side, side + 1f))
    }
}

private fun DrawScope.play(x: Float, y: Float, r: Float) {
    drawCircle(Color.White, r, Offset(x, y))
    for (one in listOf(-0.3f, 0.08f)) block(Color.Black, x + r * one, y - r * 0.34f, r * 0.22f, r * 0.68f, 2f)
    for (side in listOf(-1, 1)) drawCircle(Color.White.copy(alpha = 0.8f), r * 0.2f, Offset(x + side * r * 1.9f, y))
}

private fun DrawScope.line(x: Float, y: Float, w: Float, alpha: Float = 1f) {
    block(Color.White, x, y, w, 5f, 2.5f, 0.24f * alpha)
    block(Color.White, x, y, w * 0.32f, 5f, 2.5f, alpha)
}

/** Sayfa: başlık ve altında kapaklar ya da satırlar. */
private fun DrawScope.page(ink: LookInk, x: Float, w: Float, h: Float, grid: Boolean, alpha: Float = 1f) = clipRect(x, 0f, x + w, h) {
    block(Word, x + 26, 46f, minOf(150f, w * 0.4f), 26f, 8f, alpha)
    if (grid) {
        val count = if (w > 500) 4 else 2
        val side = (w - 52 - (count - 1) * 16) / count
        for (i in 0 until count * 4) {
            val at = Offset(x + 26 + (i % count) * (side + 16), 104f + (i / count) * (side + 52))
            if (at.y > h) break
            block(ink.tiles[i % ink.tiles.size], at.x, at.y, side, side, 18f, alpha)
            block(Dim, at.x, at.y + side + 12, side * 0.6f, 10f, 5f, alpha)
        }
    } else for (i in 0 until 12) {
        val y = 104f + i * 64
        if (y > h) break
        block(ink.tiles[(i + 2) % ink.tiles.size], x + 26, y, 46f, 46f, 10f, alpha)
        block(Word, x + 88, y + 8, w * 0.36f, 12f, 6f, alpha)
        block(Dim, x + 88, y + 29, w * 0.22f, 9f, 4.5f, alpha)
    }
}

private fun DrawScope.words(x: Float, y: Float, w: Float, alpha: Float) = listOf(0.62f, 0.5f, 0.86f, 0.58f, 0.44f).forEachIndexed { i, part ->
    val big = i == 2
    block(Color.White, x, y + i * 54 - if (big) 5 else 0, w * part, if (big) 30f else 20f, 10f, alpha * if (big) 1f else 0.3f)
}

private fun DrawScope.tabs(x: Float, y: Float, w: Float, ground: Float = 1f, alpha: Float = 1f) {
    block(Surface, x, y, w, 64f, 32f, ground * alpha)
    block(Color.White, x + w / 4 * 2 + 4, y + 5, w / 4 - 8, 54f, 27f, 0.16f * alpha)
    for (i in 0..3) drawCircle(Color.White, 9f, Offset(x + w / 8 * (2 * i + 1), y + 32), alpha = alpha * if (i == 2) 1f else 0.5f)
}

private fun DrawScope.pages(ink: LookInk, p: Float, open: Float) {
    val shift = 320f * open
    page(ink, 42f - shift, 320f, LOOK_HIGH, grid = false)
    clipRect(362f - shift, 0f, LOOK_WIDE, LOOK_HIGH) { drawRect(Ground); page(ink, 362f - shift, if (p < 1f) 362f else 320f, LOOK_HIGH, grid = true) }
    // Oynatıcı: mini oynatıcı kenara kayar, sonra kenar boyunca yükselir.
    val a = segment(p, 0f, 0.5f)
    val b = segment(p, 0.4f, 1f)
    val x = lerp(374f, 682f, a) - shift
    val y = lerp(630f, 0f, b)
    val w = lerp(338f, 320f, a)
    val h = lerp(56f, LOOK_HIGH, b)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(x, y, x + w, y + h), CornerRadius(28f * (1 - segment(p, 0.3f, 0.9f))))) }) {
        drawRect(ink.tone, size = Size(LOOK_WIDE * 2, LOOK_HIGH))
        cover(ink, lerp(380f, 682f, a) - shift, lerp(636f, 48f, b), lerp(44f, 320f, b), fade = true)
        val seen = segment(open, 0.15f, 0.5f)
        block(Color.White, 1024f - 622f + 300f - shift, 452f, 190f, 26f, 8f, seen)
        line(702f - shift, 530f, 280f, seen)
        if (open > 0.1f) play(842f - shift, 612f, 38f * seen)
    }
    if (open < 0.6f) for (i in 0..2) drawCircle(Color.White, if (i == 0) 15f else 8f, Offset(lerp(684f, 703f, a), 676f - 56f * i), alpha = (if (i == 0) 1f else segment(p, 0.4f, 0.8f)) * (1 - segment(open, 0.2f, 0.6f)))
    // Örtü çekilir, yerine sekmelerin şeridi kalır.
    block(Color(0xFF0C0C0E), 0f, 0f, lerp(362f, 42f, p), LOOK_HIGH)
    for (i in 0..3) drawCircle(Color.White, 8f, Offset(21f, 560f + i * 56), alpha = segment(p, 0.5f, 0.9f) * if (i == 2) 1f else 0.45f)
}

private fun DrawScope.sleeve(ink: LookInk, p: Float, open: Float) {
    val a = segment(p, 0f, 0.6f)
    page(ink, 362f * (1 - p), LOOK_WIDE, 584f, grid = true)
    val top = lerp(lerp(630f, 584f, a), 0f, open)
    val x = lerp(374f, 0f, a)
    val w = lerp(338f, LOOK_WIDE, a)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(x, top, x + w, if (open > 0f) LOOK_HIGH else top + lerp(56f, 200f, a)), CornerRadius(28f * (1 - a)))) }) {
        drawRect(ink.tone, size = Size(LOOK_WIDE, LOOK_HIGH))
        cover(ink, x, top, lerp(56f, LOOK_WIDE, a))
        val from = lerp(494f, 374f, open)
        drawRect(Brush.verticalGradient(0f to ink.tone.copy(alpha = 0f), 0.5f to ink.tone.copy(alpha = 0.8f), 1f to ink.tone, startY = from, endY = from + 250f), size = Size(LOOK_WIDE, LOOK_HIGH), alpha = a)
        val low = segment(open, 0.6f, 1f)
        block(Color.White, 28f, 610f, 190f, 20f, 8f, a * (1 - segment(open, 0f, 0.3f)))
        block(Color.White, 386f, 582f, 210f, 28f, 8f, low)
        block(Dim, 386f, 622f, 120f, 14f, 7f, low)
        block(Color.White, 28f, 598f, 230f, 20f, 8f, low * 0.9f)
        line(28f, 666f, 668f, segment(p, 0.6f, 0.95f))
    }
    play(lerp(lerp(684f, 584f, a), 541f, open), lerp(658f, 728f, a), lerp(lerp(22f, 32f, a), 38f, open))
    tabs(lerp(374f, 20f, a), 698f, 326f, 1 - a, 1 - segment(open, 0f, 0.3f))
}

private fun DrawScope.row(ink: LookInk, p: Float, open: Float) {
    page(ink, 362f * (1 - p), LOOK_WIDE, 608f, grid = true, alpha = 1 - segment(open, 0f, 0.5f))
    val list = segment(open, 0.2f, 0.8f)
    if (list > 0f) {
        block(Word, 28f, 46f, 190f, 26f, 8f, list)
        for (i in 0..4) {
            val y = 324f - 48 * i
            block(ink.tiles[i % ink.tiles.size], 28f, y + 6, 36f, 36f, 8f, list)
            block(Word, 78f, y + 18, 150f, 12f, 6f, list)
            block(Dim, 386f, y + 18, 96f, 11f, 5f, list)
            block(Dim, 552f, y + 18, 80f, 11f, 5f, list)
        }
        block(ink.tiles[1], 28f, 654f, 36f, 36f, 8f, list)
        block(Word, 78f, 666f, 130f, 12f, 6f, list)
    }
    val top = lerp(lerp(630f, 608f, p), 372f, open)
    val high = lerp(lerp(56f, 96f, p), 276f, open)
    val x = lerp(374f, 0f, p)
    val w = lerp(338f, LOOK_WIDE, p)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(x, top, x + w, top + high), CornerRadius(28f * (1 - p)))) }) {
        drawRect(ink.tone, size = Size(LOOK_WIDE, LOOK_HIGH))
        cover(ink, x, top, high)
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, ink.tone), x + high * 0.64f, x + high), Offset(x + high * 0.64f, top), Size(high * 0.36f + 1, high), alpha = open)
        block(Color.White, 112f, top + 32, 170f, 18f, 8f, segment(p, 0.6f, 0.9f) * (1 - segment(open, 0f, 0.3f)))
        block(Color.White, 386f, top + 26, 210f, 28f, 8f, segment(open, 0.5f, 1f))
        line(386f, top + lerp(80f, 140f, open), 310f, segment(p, 0.6f, 1f))
        play(lerp(lerp(684f, 462f, p), 541f, open), top + lerp(lerp(28f, 40f, p), 216f, open), lerp(lerp(22f, 26f, p), 38f, open))
    }
    block(Ground, 0f, 704f, LOOK_WIDE, 80f, alpha = p)
    tabs(lerp(374f, 20f, p), lerp(698f, 712f, p), 326f, 1 - p)
}

private fun DrawScope.evening(ink: LookInk, p: Float, open: Float) {
    val top = lerp(630f, 392f, p)
    // Sıradakiler aşağıdan yukarı, çalanın üstünde.
    var y = top
    listOf(58f, 69f, 55f, 65f, 59f, 60f, 60f).forEachIndexed { i, high ->
        y -= high
        block(Color(0xFF17171A), 362f, y + 1, 362f, high - 1)
        block(ink.accent, 386f, y + high / 2 - 7, 40f, 14f, 6f)
        block(Word, 444f, y + high / 2 - 13, 130f, 12f, 6f)
        block(Dim, 444f, y + high / 2 + 6, 84f, 9f, 4f)
        block(ink.tiles[i % ink.tiles.size], 660f, y + high / 2 - 20, 40f, 40f, 8f)
    }
    block(Ground, 362f, 0f, 362f, 92f)
    block(Color.White, 386f, 40f, 170f, 22f, 8f, segment(p, 0.6f, 1f))
    block(Dim, 386f, 70f, 110f, 11f, 5f, segment(p, 0.6f, 1f))
    val slide = 362f * (1 - segment(p, 0f, 0.65f))
    block(Ground, slide, 0f, 362f, LOOK_HIGH)
    page(ink, slide, 362f, LOOK_HIGH, grid = true, alpha = 1 - open)
    block(ink.tone, slide, 0f, 362f, LOOK_HIGH, alpha = open * 0.7f)
    words(28f, 220f, 300f, segment(open, 0.4f, 1f))
    tabs(slide + 12, 698f, 338f)
    val x = lerp(374f, 362f, p)
    val w = lerp(338f, 362f, p)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(x, top, x + w, lerp(686f, LOOK_HIGH, p)), CornerRadius(28f * (1 - p)))) }) {
        drawRect(ink.tone, size = Size(LOOK_WIDE, LOOK_HIGH))
        cover(ink, x, top, lerp(56f, 362f, segment(p, 0f, 0.8f)))
        drawRect(Brush.verticalGradient(0f to ink.tone.copy(alpha = 0f), 0.5f to ink.tone.copy(alpha = 0.82f), 1f to ink.tone, startY = top + 52, endY = top + 282), size = Size(LOOK_WIDE, LOOK_HIGH), alpha = segment(p, 0.35f, 0.7f))
        block(Color.White, 386f, top + 188, 200f, 28f, 8f, segment(p, 0.6f, 0.95f))
        line(386f, top + 263, 310f, segment(p, 0.6f, 0.95f))
        play(lerp(684f, 541f, p), lerp(658f, 728f, segment(p, 0.4f, 1f)), lerp(22f, 38f, p))
    }
}

private fun DrawScope.ruler(ink: LookInk, p: Float, open: Float) {
    drawRect(Brush.verticalGradient(listOf(Ground, ink.tone), 0f, 564f), size = Size(lerp(362f, LOOK_WIDE, open), 564f), alpha = segment(p, 0.4f, 0.9f))
    clipRect(362f, 0f, LOOK_WIDE, 604f) { drawRect(Ground, alpha = 1 - open); page(ink, 362f, 362f, 604f, grid = false, alpha = 1 - segment(open, 0f, 0.4f)) }
    words(392f, 150f, 300f, segment(open, 0.4f, 1f))
    val a = segment(p, 0f, 0.55f)
    val b = segment(p, 0f, 0.25f)
    block(Color(0xFF1A1A1D), lerp(374f, 0f, a), lerp(630f, 564f, b), lerp(338f, LOOK_WIDE, a), lerp(56f, 250f, b), 28f * (1 - a))
    val c = segment(p, 0.04f, 0.7f)
    cover(ink, lerp(380f, 28f, c), lerp(636f, 83f, c), lerp(44f, 306f, c), 16f)
    val late = segment(p, 0.55f, 0.9f)
    block(Color.White, 28f, 586f, 170f, 18f, 8f, late)
    block(Color.White, 386f, 583f, 62f, 22f, 8f, late)
    val from = lerp(386f, 28f, segment(p, 0.25f, 0.8f))
    val wide = LOOK_WIDE - 28 - from
    val seen = segment(p, 0.25f, 0.5f)
    val bars = (wide / 7).toInt()
    for (i in 0 until bars) {
        val tall = 38f * (0.25f + 0.75f * abs(sin(i * 0.9f) * sin(i * 0.23f + 1)))
        block(if (i < bars * 0.32f) ink.accent else Color.White.copy(alpha = 0.28f), from + i * 7, 670f - tall, 3.5f, tall, 1.7f, seen)
    }
    block(Color.White, from + wide * 0.32f, 628f, 3f, 46f, 1.5f, seen)
    tabs(lerp(374f, 28f, segment(p, 0f, 0.5f)), 699f, 310f, 1 - segment(p, 0f, 0.5f))
    val d = segment(p, 0f, 0.6f)
    val mid = Offset(lerp(684f, 541f, d), lerp(658f, 730f, d))
    for (side in listOf(-1, 1)) block(Color(0xFF2A2A2E), mid.x + side * 118.5f - 37, 700f, 74f, 60f, 16f, segment(p, 0.6f, 0.9f))
    val w = lerp(44f, 146f, segment(p, 0.2f, 0.8f))
    val h = lerp(44f, 60f, segment(p, 0.2f, 0.8f))
    block(Color.White, mid.x - w / 2, mid.y - h / 2, w, h, lerp(22f, 16f, d))
    for (one in listOf(-9f, 3f)) block(Color.Black, mid.x + one, mid.y - 11, 6f, 22f, 2f)
}

/** Telefon resminin en boy oranı. */
internal const val PHONE_WIDE = 360f
internal const val PHONE_HIGH = 760f

/** Telefon oynatıcısının küçük resmi. [open] sözlerin açılması, 0-1; [t] çizgilerin ilerlemesi için saniye. */
internal fun DrawScope.drawPhoneLook(look: PhoneLook, ink: LookInk, open: Float, t: Float) = scale(size.width / PHONE_WIDE, Offset.Zero) {
    val frame = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, PHONE_WIDE, PHONE_HIGH), CornerRadius(40f))) }
    clipPath(frame) {
        val w = PHONE_WIDE
        val h = PHONE_HIGH
        drawRect(if (look == PhoneLook.USUAL || look == PhoneLook.PAGES || look == PhoneLook.SLEEVE) ink.tone else Ground, size = Size(w, h))
        fun name(x: Float, y: Float, wide: Float, seen: Float = 1f) {
            block(Color.White, x, y, wide, 24f, 8f, seen)
            block(Color.White, x, y + 36, wide * 0.6f, 12f, 6f, 0.5f * seen)
        }
        fun keys(x: Float, y: Float, wide: Float, count: Int, seen: Float = 1f) { for (i in 0 until count) drawCircle(Color.White, 8f, Offset(x + wide * (i + 0.5f) / count, y), alpha = 0.6f * seen) }
        when (look) {
            PhoneLook.USUAL -> {
                val rest = 1 - open
                if (rest > 0f) cover(ink, 0f, 0f, w, fade = true)
                words(30f, 120f, 280f, open)
                name(24f, 470f, 190f)
                line(24f, 560f, 312f)
                play(w / 2, 630f, 36f)
                keys(24f, 706f, 312f, 4)
            }
            PhoneLook.PAGES -> {
                val shift = 276f * open
                cover(ink, -shift, 0f, 318f, fade = true)
                name(24f - shift, 430f, 180f)
                line(24f - shift, 530f, 270f)
                play(159f - shift, 612f, 36f)
                keys(24f - shift, 696f, 270f, 3)
                if (open > 0.5f) for (i in 0..3) drawCircle(Color.White, if (i == 0) 15f else 7f, Offset(21f, 650f - i * 56), alpha = segment(open, 0.5f, 1f))
                block(Color(0xFF1C1C21), 318f - shift, 0f, 330f, h)
                for (i in 0..1) block(Color.White, 337f - shift, 230f + i * 130, 5f, 78f, 2.5f, 0.6f * (1 - open))
                words(344f - shift, 160f, 260f, open)
            }
            PhoneLook.SLEEVE -> {
                cover(ink, (w - h) / 2, 0f, h)
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to ink.tone, startY = lerp(330f, 0f, open), endY = lerp(560f, 220f, open)), size = Size(w, h))
                words(28f, 130f, 290f, open)
                name(28f, 480f, 200f)
                line(28f, 566f, 304f)
                play(w / 2, 634f, 36f)
                keys(20f, 708f, 320f, 5)
            }
            PhoneLook.ROW -> {
                val top = lerp(236f, 110f, open)
                val end = lerp(566f, 698f, open)
                for (i in 0 until 9) {
                    val y = if (i < 3) top - 58f * (i + 1) else end + 58f * (i - 3)
                    if (y < 40f || y > h) continue
                    block(ink.tiles[i % ink.tiles.size], 20f, y + 8, 42f, 42f, 9f)
                    block(Word, 76f, y + 14, 130f + (i * 37) % 70, 11f, 5.5f)
                    block(Dim, 76f, y + 33, 90f, 8f, 4f)
                }
                block(Word, 24f, 34f, 120f, 18f, 7f)
                drawRect(ink.tone, Offset(0f, top), Size(w, end - top))
                val side = lerp(124f, 50f, open)
                cover(ink, 20f, top + 18, side, 12f)
                name(34f + side, top + lerp(48f, 24f, open), 150f)
                words(28f, top + 110, 270f, open)
                line(24f, end - 134, 312f)
                play(w / 2, end - 68, 32f)
            }
            PhoneLook.EVENING -> {
                val top = lerp(400f, 540f, open)
                if (open < 1f) for (i in 0..5) {
                    val y = top - 66f * (i + 1)
                    if (y < 90f) break
                    block(Color(0xFF1A1A1E), 0f, y, w, 64f, 0f, 1 - open)
                    block(ink.accent, 22f, y + 24, 40f, 13f, 6f, 1 - open)
                    block(Word, 80f, y + 18, 120f + (i * 53) % 70, 11f, 5.5f, 1 - open)
                    block(Dim, 80f, y + 37, 84f, 8f, 4f, 1 - open)
                    block(ink.tiles[(i + 1) % ink.tiles.size], 298f, y + 12, 40f, 40f, 9f, 1 - open)
                }
                block(Word, 24f, 42f, 190f, 20f, 8f, 1 - open)
                words(28f, 130f, 280f, open)
                clipRect(0f, top, w, h) {
                    drawRect(ink.tone, Offset(0f, top), Size(w, h - top))
                    cover(ink, 0f, top, w)
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to ink.tone, startY = top - 60 + 90 * (1 - open), endY = top + 60 + 130 * (1 - open)), Offset(0f, top), Size(w, h - top))
                }
                name(24f, 562f, 180f)
                line(24f, 640f, 312f)
                play(w / 2, 700f, 32f)
            }
            PhoneLook.RULER -> {
                drawRect(Brush.verticalGradient(listOf(Ground, ink.tone), endY = 490f), size = Size(w, 490f))
                if (open < 1f) cover(ink, 42f, 96f, 276f * (1 - open).coerceAtLeast(0.01f), 16f)
                words(30f, 130f, 280f, open)
                drawRect(Color(0xFF1A1A1D), Offset(0f, 490f), Size(w, 280f))
                block(Word, 22f, 512f, 150f, 14f, 7f)
                block(Color.White, 280f, 510f, 58f, 18f, 7f)
                val part = 0.25f + (t * 0.03f) % 0.5f
                for (i in 0 until 52) {
                    val high = 14f + 34f * (0.5f + 0.5f * kotlin.math.sin(i * 1.7f) * kotlin.math.cos(i * 0.43f))
                    block(if (i / 52f < part) ink.accent else Color.White.copy(alpha = 0.28f), 22f + i * 6.1f, 600f - high, 3.4f, high, 1.7f)
                }
                drawRect(Color.White, Offset(22f + 316f * part, 544f), Size(3f, 62f))
                block(Color(0xFF2A2A2E), 22f, 628f, 74f, 52f, 14f)
                block(Color.White, 104f, 628f, 152f, 52f, 14f)
                block(Color(0xFF2A2A2E), 264f, 628f, 74f, 52f, 14f)
                for (one in listOf(-0.3f, 0.08f)) block(Color.Black, 180f + 34f * one, 642f, 8f, 24f, 2f)
                keys(20f, 720f, 320f, 5)
            }
        }
    }
}
