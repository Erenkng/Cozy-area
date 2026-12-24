package com.eren.muzik.ui.cover

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.eren.muzik.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CoverPattern(@param:StringRes val label: Int) {
    PLAIN(R.string.pattern_plain), RECORD(R.string.pattern_record), ARCS(R.string.pattern_arcs), BARS(R.string.pattern_bars), RAYS(R.string.pattern_rays),
    DOTS(R.string.pattern_dots), WAVE(R.string.pattern_wave), COVERS(R.string.pattern_covers), PHOTO(R.string.pattern_photo),
}

/** Listenin tasarlanan kapağı. Düz renkler; geçiş yok. [photo] saklanan resmin anahtarı. */
data class CoverDesign(val pattern: CoverPattern, val ground: Int, val accent: Int, val text: Boolean, val photo: String? = null) {
    fun save(): String = listOf("1", pattern.name, ground, accent, text, photo.orEmpty()).joinToString("|")

    companion object {
        fun restore(text: String?): CoverDesign? {
            val parts = text?.split('|')?.takeIf { it.size == 6 && it[0] == "1" } ?: return null
            return CoverDesign(
                CoverPattern.entries.find { it.name == parts[1] } ?: return null, parts[2].toIntOrNull() ?: return null, parts[3].toIntOrNull() ?: return null,
                parts[4] == "true", parts[5].ifEmpty { null },
            )
        }
    }
}

/** Çizimin birimi: kenarı 360. Önizleme ile kaydedilen resim aynı çizimdir. */
internal const val DESIGN_SIDE = 360f

/** Yazının rengi: zeminde okunan. Resmin üstünde hep beyaz. */
internal fun CoverDesign.ink(): Color =
    if (pattern == CoverPattern.COVERS || pattern == CoverPattern.PHOTO || Color(ground).luminance() < 0.42f) Color(0xFFF6F1E7) else Color(0xFF1D1D1F)

internal fun DrawScope.drawDesign(design: CoverDesign, covers: List<ImageBitmap>, photo: ImageBitmap?, title: TextLayoutResult?) = clipRect {
    val ground = Color(design.ground)
    val accent = Color(design.accent)
    scale(size.width / DESIGN_SIDE, Offset.Zero) {
        drawRect(ground, size = Size(DESIGN_SIDE, DESIGN_SIDE))
        // Yazı altta durur; desen yukarıda ve sağda.
        when (design.pattern) {
            CoverPattern.PLAIN -> Unit
            CoverPattern.RECORD -> {
                val at = Offset(246f, 128f)
                drawCircle(accent, 168f, at)
                listOf(118f, 82f).forEach { r -> drawArc(ground, -90f, 180f, false, at - Offset(r, r), Size(r * 2, r * 2), style = Stroke(16f)) }
                drawCircle(ground, 50f, at)
            }
            CoverPattern.ARCS -> repeat(5) { i ->
                val r = 76f + i * 58f
                drawArc(accent, 90f, 90f, false, Offset(DESIGN_SIDE - r, -r), Size(r * 2, r * 2), style = Stroke(27f))
            }
            CoverPattern.BARS -> floatArrayOf(0.34f, 0.62f, 0.9f, 0.5f, 0.74f, 0.4f, 0.24f).forEachIndexed { i, part ->
                val x = 42f + i * 46f
                drawLine(accent, Offset(x, 128f - part * 100f), Offset(x, 128f + part * 100f), 26f, StrokeCap.Round)
            }
            CoverPattern.RAYS -> repeat(9) { i ->
                val a = (i * 20 + 5) * PI.toFloat() / 180f
                val b = a + 10 * PI.toFloat() / 180f
                drawPath(
                    Path().apply {
                        moveTo(180f, 236f)
                        lineTo(180f - 520f * cos(a), 236f - 520f * sin(a))
                        lineTo(180f - 520f * cos(b), 236f - 520f * sin(b))
                        close()
                    },
                    accent,
                )
            }
            CoverPattern.DOTS -> repeat(5) { row -> repeat(7) { i -> drawCircle(accent, 6f + (4 - row) * 4.2f, Offset(30f + i * 50f, 30f + row * 47f)) } }
            CoverPattern.WAVE -> repeat(5) { row ->
                val path = Path()
                for (x in -10..370 step 4) {
                    val y = 40f + row * 42f + 15f * sin(x / 360f * 4 * PI.toFloat() + row * 0.7f)
                    if (x == -10) path.moveTo(x.toFloat(), y) else path.lineTo(x.toFloat(), y)
                }
                drawPath(path, accent, style = Stroke(15f, cap = StrokeCap.Round))
            }
            CoverPattern.COVERS -> {
                val shown = covers.take(if (covers.size >= 4) 4 else 1)
                val side = if (shown.size == 4) 180 else 360
                shown.forEachIndexed { i, image -> drawImage(image, dstOffset = IntOffset(i % 2 * side, i / 2 * side), dstSize = IntSize(side, side)) }
            }
            CoverPattern.PHOTO -> photo?.let { drawImage(it, dstSize = IntSize(360, 360)) }
        }
        if (title != null) {
            val top = DESIGN_SIDE - 26f - title.size.height
            if (design.pattern == CoverPattern.COVERS || design.pattern == CoverPattern.PHOTO) {
                // Resmin üstünde yazı kendi şeridinde okunur.
                drawRect(ground.takeIf { it.luminance() < 0.3f } ?: Color(0xFF1D1D1F), Offset(0f, top - 22f), Size(DESIGN_SIDE, DESIGN_SIDE - top + 22f))
            }
            drawText(title, design.ink(), Offset(26f, top))
        }
    }
}
