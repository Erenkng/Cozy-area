package com.eren.muzik.ui.sound

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.eren.muzik.R
import com.eren.muzik.player.RoomPlace
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Yerin adı, bir satırlık anlatımı ve renkleri: zemin, duvar, eşya. */
internal class RoomLook(@param:StringRes val name: Int, @param:StringRes val note: Int, val ground: Color, val deep: Color, val item: Color)

internal val RoomPlace.look: RoomLook
    get() = when (this) {
        RoomPlace.OFF -> RoomLook(R.string.room_off, R.string.room_off_note, Color(0xFF2B2B31), Color(0xFF1B1B20), Color(0xFF45454F))
        RoomPlace.CAR -> RoomLook(R.string.room_car, R.string.room_car_note, Color(0xFF3C4A66), Color(0xFF1B2233), Color(0xFF7D92BE))
        RoomPlace.BATHROOM -> RoomLook(R.string.room_bath, R.string.room_bath_note, Color(0xFF4FB3BF), Color(0xFF1D5F73), Color(0xFFE4F7F8))
        RoomPlace.LIVING -> RoomLook(R.string.room_living, R.string.room_living_note, Color(0xFFB9774A), Color(0xFF5E3220), Color(0xFFF0C48F))
        RoomPlace.STAIRS -> RoomLook(R.string.room_stairs, R.string.room_stairs_note, Color(0xFF8A8F9C), Color(0xFF3B3E49), Color(0xFFD4D8E2))
        RoomPlace.CLUB -> RoomLook(R.string.room_club, R.string.room_club_note, Color(0xFF5B1E8C), Color(0xFF1C0838), Color(0xFFFF4FA3))
        RoomPlace.HALL -> RoomLook(R.string.room_hall, R.string.room_hall_note, Color(0xFF9A2B36), Color(0xFF3D0C16), Color(0xFFFFC98A))
        RoomPlace.DOME -> RoomLook(R.string.room_dome, R.string.room_dome_note, Color(0xFF2B6E8F), Color(0xFF0E2A44), Color(0xFFFFDD9A))
        RoomPlace.TUNNEL -> RoomLook(R.string.room_tunnel, R.string.room_tunnel_note, Color(0xFF6B5A3A), Color(0xFF241D12), Color(0xFFFFB84D))
        RoomPlace.SUBWAY -> RoomLook(R.string.room_subway, R.string.room_subway_note, Color(0xFF5C6B73), Color(0xFF1E252A), Color(0xFFFFD23F))
        RoomPlace.STUDIO -> RoomLook(R.string.room_studio, R.string.room_studio_note, Color(0xFF6A4A35), Color(0xFF24170F), Color(0xFFE8B98A))
        RoomPlace.CINEMA -> RoomLook(R.string.room_cinema, R.string.room_cinema_note, Color(0xFF4A1420), Color(0xFF16060A), Color(0xFFD8404F))
        RoomPlace.GYM -> RoomLook(R.string.room_gym, R.string.room_gym_note, Color(0xFFD08A45), Color(0xFF7A4418), Color(0xFFFFF1DC))
        RoomPlace.THEATRE -> RoomLook(R.string.room_theatre, R.string.room_theatre_note, Color(0xFF3B4C7A), Color(0xFF141B33), Color(0xFFE9D6B0))
        RoomPlace.POOL -> RoomLook(R.string.room_pool, R.string.room_pool_note, Color(0xFFB9D6DD), Color(0xFF4E7F92), Color(0xFFF4FBFD))
        RoomPlace.STADIUM -> RoomLook(R.string.room_stadium, R.string.room_stadium_note, Color(0xFF2F8F4E), Color(0xFF11331F), Color(0xFFE9FFE9))
    }

/** Kuşbakışı oda; [area] odanın iç duvarları. Küçük karede de sahnede de aynı çizim. */
internal fun DrawScope.roomPlan(place: RoomPlace, area: Rect) {
    val look = place.look
    val w = area.width
    val h = area.height
    val u = min(w, h) / 100f
    fun at(x: Float, y: Float) = Offset(area.left + w * x, area.top + h * y)
    fun block(x: Float, y: Float, wide: Float, high: Float, round: Float, color: Color) =
        drawRoundRect(color, at(x, y), Size(w * wide, h * high), CornerRadius(round * u))
    val round = CornerRadius(if (place == RoomPlace.CAR) 26 * u else 10 * u)
    val item = look.item
    drawRoundRect(Brush.verticalGradient(listOf(look.ground, look.deep), area.top, area.bottom), area.topLeft, area.size, round)
    val line = Stroke(1.2f * u)
    when (place) {
        RoomPlace.OFF -> Unit
        RoomPlace.CAR -> {
            block(0.12f, 0.03f, 0.76f, 0.1f, 8f, item.copy(alpha = 0.35f))
            for ((x, y) in listOf(0.14f to 0.3f, 0.56f to 0.3f)) { block(x, y, 0.3f, 0.2f, 7f, item.copy(alpha = 0.5f)); block(x + 0.03f, y + 0.19f, 0.24f, 0.06f, 4f, item.copy(alpha = 0.75f)) }
            block(0.12f, 0.68f, 0.76f, 0.17f, 7f, item.copy(alpha = 0.5f))
            block(0.12f, 0.85f, 0.76f, 0.06f, 4f, item.copy(alpha = 0.75f))
            drawCircle(item, 9 * u, at(0.29f, 0.22f), style = Stroke(2.4f * u))
        }
        RoomPlace.BATHROOM -> {
            val tile = w / 7
            for (i in 1..6) drawLine(item.copy(alpha = 0.16f), Offset(area.left + tile * i, area.top), Offset(area.left + tile * i, area.bottom), u * 0.7f)
            var y = area.top + tile
            while (y < area.bottom) { drawLine(item.copy(alpha = 0.16f), Offset(area.left, y), Offset(area.right, y), u * 0.7f); y += tile }
            block(0.06f, 0.6f, 0.36f, 0.34f, 16f, item.copy(alpha = 0.9f))
            block(0.1f, 0.63f, 0.28f, 0.28f, 12f, Color(0xFF7FD9E6))
            block(0.68f, 0.68f, 0.26f, 0.2f, 12f, item.copy(alpha = 0.9f))
            drawCircle(Color(0xFF7FD9E6), 5 * u, at(0.81f, 0.78f))
        }
        RoomPlace.LIVING -> {
            drawOval(item.copy(alpha = 0.28f), at(0.2f, 0.3f), Size(w * 0.6f, h * 0.36f))
            drawOval(item.copy(alpha = 0.4f), at(0.26f, 0.335f), Size(w * 0.48f, h * 0.29f), style = line)
            block(0.18f, 0.76f, 0.64f, 0.15f, 7f, Color(0xFF9C3F3A))
            for (i in 0..2) block(0.215f + i * 0.195f, 0.75f, 0.175f, 0.09f, 4f, Color(0xFFC9655B))
            drawCircle(Color(0xFF4E8A54), 7 * u, at(0.9f, 0.12f)); drawCircle(Color(0xFF6BB072), 4 * u, at(0.88f, 0.105f))
        }
        RoomPlace.STAIRS -> {
            for (i in 0..11) block(0.05f, 0.14f + i * 0.07f, 0.4f, 0.055f, 1f, item.copy(alpha = 0.22f + i * 0.045f))
            for (i in 0..11) block(0.55f, 0.14f + i * 0.07f, 0.4f, 0.055f, 1f, item.copy(alpha = 0.75f - i * 0.045f))
            drawLine(item, at(0.5f, 0.14f), at(0.5f, 0.97f), 2 * u, StrokeCap.Round)
        }
        RoomPlace.CLUB -> {
            for (x in 0..4) for (y in 0..5) if ((x + y) % 2 == 0) block(0.14f + x * 0.145f, 0.28f + y * 0.1f, 0.135f, 0.09f, 2f, if ((x * 3 + y) % 4 < 2) item.copy(alpha = 0.5f) else Color(0xFF4FC3FF).copy(alpha = 0.45f))
            for ((x, color) in listOf(0.2f to item, 0.5f to Color(0xFF4FC3FF), 0.8f to Color(0xFFFFD84F))) {
                val beam = Path().apply { at(x, 0.02f).let { moveTo(it.x, it.y) }; at(x - 0.13f, 0.62f).let { lineTo(it.x, it.y) }; at(x + 0.13f, 0.62f).let { lineTo(it.x, it.y) }; close() }
                drawPath(beam, Brush.verticalGradient(listOf(color.copy(alpha = 0.5f), Color.Transparent), area.top, area.top + h * 0.62f))
            }
        }
        RoomPlace.HALL -> clipRect(area.left, area.top, area.right, area.bottom) {
            drawOval(item.copy(alpha = 0.55f), at(0.14f, -0.1f), Size(w * 0.72f, h * 0.26f))
            for (row in 0..7) {
                val r = w * (0.42f + row * 0.1f)
                for (i in -9..9) {
                    val turn = (90 + i * (7.6f - row * 0.45f)) * PI.toFloat() / 180
                    val spot = at(0.5f, -0.08f) + Offset(cos(turn) * r, sin(turn) * r * (h / w) * 0.86f)
                    if (area.deflate(4 * u).contains(spot)) drawCircle(item.copy(alpha = 0.35f + 0.05f * (row % 2)), 1.9f * u, spot)
                }
            }
        }
        RoomPlace.DOME -> {
            val center = at(0.5f, 0.52f)
            for (i in 1..4) drawCircle(item.copy(alpha = 0.5f - i * 0.07f), min(w, h) * 0.115f * i, center, style = line)
            for (i in 0 until 16) {
                val turn = i * PI.toFloat() / 8
                val r = min(w, h)
                drawLine(item.copy(alpha = 0.3f), center + Offset(cos(turn), sin(turn)) * (r * 0.115f), center + Offset(cos(turn), sin(turn)) * (r * 0.46f), u)
                drawCircle(item, 1.7f * u, center + Offset(cos(turn), sin(turn)) * (r * 0.46f))
            }
            drawCircle(Brush.radialGradient(listOf(item, item.copy(alpha = 0f)), center, 18 * u), 18 * u, center)
        }
        RoomPlace.TUNNEL -> {
            for (i in 0..7) block(0.48f, 0.05f + i * 0.12f, 0.04f, 0.065f, 1f, Color.White.copy(alpha = 0.75f))
            for (i in 0..5) for (x in listOf(0.07f, 0.93f)) {
                val spot = at(x, 0.1f + i * 0.16f)
                drawCircle(Brush.radialGradient(listOf(item.copy(alpha = 0.6f), Color.Transparent), spot, 17 * u), 17 * u, spot)
                drawCircle(item, 2 * u, spot)
            }
        }
        RoomPlace.SUBWAY -> {
            // İki yanda raylar, kenarda sarı çizgi, ortada sütunlar.
            for (x in listOf(0.02f, 0.82f)) {
                block(x, 0.02f, 0.16f, 0.96f, 2f, Color(0xFF14181B))
                for (i in 0..15) block(x + 0.015f, 0.04f + i * 0.0605f, 0.13f, 0.018f, 0f, Color(0xFF3B444A))
                for (rail in listOf(0.035f, 0.115f)) block(x + rail, 0.02f, 0.012f, 0.96f, 0f, Color(0xFFB8C4CB))
            }
            for (x in listOf(0.195f, 0.785f)) block(x, 0.02f, 0.02f, 0.96f, 0f, item)
            for (i in 0..3) for (x in listOf(0.31f, 0.63f)) block(x, 0.2f + i * 0.2f, 0.06f, 0.035f, 1.5f, Color(0xFFD5DEE3))
            for (i in 0..1) block(0.445f, 0.34f + i * 0.34f, 0.11f, 0.05f, 1.5f, Color(0xFF8A5A33))
        }
        RoomPlace.STUDIO -> {
            // Yan duvarlarda paneller, önde mikser, arkada kanepe.
            for (x in listOf(0.015f, 0.925f)) for (i in 0..6) block(x, 0.12f + i * 0.115f, 0.06f, 0.085f, 1.5f, if (i % 2 == 0) item.copy(alpha = 0.75f) else Color(0xFF8C5A3A))
            for (i in 0..5) block(0.11f + i * 0.133f, 0.965f - 0.03f, 0.115f, 0.035f, 1f, if (i % 2 == 0) Color(0xFF8C5A3A) else item.copy(alpha = 0.6f))
            block(0.24f, 0.31f, 0.52f, 0.12f, 4f, Color(0xFF1B1B20))
            for (i in 0..11) { drawLine(Color.White.copy(alpha = 0.3f), at(0.275f + i * 0.041f, 0.335f), at(0.275f + i * 0.041f, 0.405f), 0.8f * u); block(0.264f + i * 0.041f, 0.345f + ((i * 5) % 7) * 0.007f, 0.022f, 0.012f, 1f, if (i % 4 == 0) Color(0xFFFF6B5E) else Color(0xFF8BE8A4)) }
            block(0.26f, 0.8f, 0.48f, 0.1f, 6f, Color(0xFF3C5A6B))
            for (i in 0..2) block(0.285f + i * 0.147f, 0.79f, 0.135f, 0.07f, 4f, Color(0xFF5B8196))
        }
        RoomPlace.CINEMA -> {
            block(0.1f, 0.012f, 0.8f, 0.03f, 1f, Color.White)
            val beam = Path().apply { at(0.1f, 0.04f).let { moveTo(it.x, it.y) }; at(0.9f, 0.04f).let { lineTo(it.x, it.y) }; at(0.53f, 0.98f).let { lineTo(it.x, it.y) }; at(0.47f, 0.98f).let { lineTo(it.x, it.y) }; close() }
            drawPath(beam, Brush.verticalGradient(listOf(Color(0xFFBFD9FF).copy(alpha = 0.34f), Color(0xFFBFD9FF).copy(alpha = 0.05f)), area.top, area.bottom))
            for (row in 0..8) for (i in 0..11) if (i != 3 && i != 8) block(0.075f + i * 0.0715f, 0.24f + row * 0.08f, 0.058f, 0.05f, 2f, item.copy(alpha = 0.55f + 0.05f * (row % 3)))
        }
        RoomPlace.GYM -> {
            for (i in 1..13) drawLine(Color(0xFF8A5020).copy(alpha = 0.35f), at(i / 14f, 0f), at(i / 14f, 1f), 0.6f * u)
            val field = Stroke(1.3f * u)
            drawRect(item, at(0.09f, 0.1f), Size(w * 0.82f, h * 0.8f), style = field)
            drawLine(item, at(0.09f, 0.5f), at(0.91f, 0.5f), field.width)
            drawCircle(item, 13 * u, at(0.5f, 0.5f), style = field)
            for ((y, up) in listOf(0.1f to 1, 0.9f to -1)) {
                val key = if (up == 1) at(0.36f, y) else at(0.36f, y - 0.2f)
                drawRect(Color(0xFFC2432F).copy(alpha = 0.75f), key, Size(w * 0.28f, h * 0.2f))
                drawRect(item, key, Size(w * 0.28f, h * 0.2f), style = field)
                drawArc(item, if (up == 1) 0f else 180f, 180f, false, at(0.17f, y) - Offset(0f, w * 0.33f), Size(w * 0.66f, w * 0.66f), style = field)
                drawCircle(Color(0xFFFF7A3D), 3 * u, at(0.5f, y + up * 0.035f), style = Stroke(1.4f * u))
            }
        }
        RoomPlace.THEATRE -> clipRect(area.left, area.top, area.right, area.bottom) {
            // Yarım çember basamaklar, ortada orkestra, üstte sahne binası ve yıldızlar.
            val center = at(0.5f, 0.24f)
            for (i in 9 downTo 1) {
                val r = w * (0.13f + i * 0.055f)
                drawArc(item.copy(alpha = 0.16f + 0.05f * (i % 2)), 0f, 180f, true, center - Offset(r, r * 1.12f), Size(2 * r, 2.24f * r))
                drawArc(item.copy(alpha = 0.5f), 0f, 180f, false, center - Offset(r, r * 1.12f), Size(2 * r, 2.24f * r), style = Stroke(0.8f * u))
            }
            for (i in 0..6) { val turn = (15 + i * 25) * PI.toFloat() / 180; drawLine(item.copy(alpha = 0.55f), center + Offset(cos(turn) * w * 0.19f, sin(turn) * w * 0.21f), center + Offset(cos(turn) * w * 0.62f, sin(turn) * w * 0.7f), 1.3f * u) }
            drawCircle(Color(0xFFC9B48A), w * 0.125f, center)
            block(0.08f, 0.02f, 0.84f, 0.105f, 1f, Color(0xFFB79F74))
            for (i in 0..10) block(0.11f + i * 0.0735f, 0.1f, 0.026f, 0.045f, 1f, Color(0xFFF3E7CB))
            for (i in 0..13) drawCircle(Color.White.copy(alpha = 0.7f), (0.5f + (i % 3) * 0.3f) * u, at(((i * 37) % 97) / 97f, 0.8f + ((i * 23) % 19) / 100f))
        }
        RoomPlace.POOL -> {
            block(0.12f, 0.2f, 0.76f, 0.72f, 3f, Color(0xFF1E9CC4))
            block(0.12f, 0.2f, 0.76f, 0.1f, 3f, Color.White.copy(alpha = 0.16f))
            for (i in 1..4) for (k in 0..15) block(0.12f + i * 0.152f - 0.007f, 0.215f + k * 0.0435f, 0.014f, 0.026f, 1f, if (k % 2 == 0) Color(0xFFE8504A) else item)
            for (i in 0..4) block(0.165f + i * 0.152f, 0.155f, 0.062f, 0.04f, 1.5f, item)
            for (i in 0..4) drawLine(Color.White.copy(alpha = 0.22f), at(0.19f + i * 0.152f, 0.42f + (i % 3) * 0.12f), at(0.23f + i * 0.152f, 0.42f + (i % 3) * 0.12f), 1.6f * u, StrokeCap.Round)
        }
        RoomPlace.STADIUM -> {
            for (i in 0..7) if (i % 2 == 0) block(0.1f, 0.12f + i * 0.095f, 0.8f, 0.095f, 0f, Color.White.copy(alpha = 0.07f))
            val field = Stroke(1.1f * u)
            drawRect(item.copy(alpha = 0.7f), at(0.1f, 0.12f), Size(w * 0.8f, h * 0.76f), style = field)
            drawLine(item.copy(alpha = 0.7f), at(0.1f, 0.5f), at(0.9f, 0.5f), field.width)
            drawCircle(item.copy(alpha = 0.7f), 14 * u, at(0.5f, 0.5f), style = field)
            for (y in listOf(0.12f, 0.76f)) drawRect(item.copy(alpha = 0.7f), at(0.3f, y), Size(w * 0.4f, h * 0.12f), style = field)
        }
    }
    drawRoundRect(Color.White.copy(alpha = 0.22f), area.topLeft, area.size, round, Stroke(1.4f * u))
}

/** Odanın duvarları, çizim alanının ortasında; gerçek oranına yakın, uç oranlar yumuşatılmış. */
internal fun roomArea(place: RoomPlace, size: Size, edge: Float): Rect {
    val ratio = (place.wide / place.deep).toFloat().coerceIn(0.52f, 0.95f)
    val high = min(size.height - 2 * edge, (size.width - 2 * edge) / ratio)
    val wide = high * ratio
    return Rect(Offset((size.width - wide) / 2, (size.height - high) / 2), Size(wide, high))
}
