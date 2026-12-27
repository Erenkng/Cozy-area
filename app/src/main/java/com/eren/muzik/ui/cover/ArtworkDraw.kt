package com.eren.muzik.ui.cover

import com.eren.muzik.ui.components.drawReady
import com.eren.muzik.ui.components.paint
import com.eren.muzik.ui.components.CoverRecipe
import android.graphics.BlurMaskFilter
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Ölçülerin birimi: kapağın kenarı 360. Önizleme ile kaydedilen resim aynı çizimdir. */
internal const val DESIGN_SIDE = 360f

/** Çizimin dışarıdan aldıkları: okunmuş resimler, listenin kapakları ve yazıyı ölçen. */
internal class ArtKit(val images: Map<String, ImageBitmap>, val covers: List<ImageBitmap>, private val measurer: TextMeasurer, private val family: FontFamily?) {
    /** [unit]: bir birim kaç piksel. */
    fun words(layer: Layer, unit: Float): TextLayoutResult {
        val label = layer.kind == LayerKind.LABEL
        val face = if (label) Face.BOLD else Face.entries.find { it.name == layer.style } ?: Face.BOLD
        val high = (if (label) 11f + 44f * layer.size else 14f + 130f * layer.size) * unit
        val style = TextStyle(
            fontSize = high.sp, lineHeight = (high * 1.08f).sp, textAlign = TextAlign.Center, letterSpacing = (if (label) 0f else -0.02f * high).sp,
            fontFamily = when (face) { Face.BOLD, Face.THIN -> family; Face.SERIF -> FontFamily.Serif; Face.HAND -> FontFamily.Cursive; Face.MONO -> FontFamily.Monospace },
            fontWeight = when (face) { Face.BOLD -> if (label) FontWeight.Bold else FontWeight.ExtraBold; Face.THIN -> FontWeight.Light; else -> FontWeight.Bold },
        )
        return measurer.measure(layer.text.ifEmpty { " " }, style, TextOverflow.Ellipsis, maxLines = if (label) 1 else 6, constraints = Constraints(maxWidth = (344 * unit).roundToInt()), density = Density(1f))
    }

    /** Katmanın döndürülmemiş boyu. */
    fun sizeOf(layer: Layer, unit: Float): Size = when (layer.kind) {
        LayerKind.GROUND -> Size(DESIGN_SIDE, DESIGN_SIDE) * unit
        LayerKind.TEXT -> words(layer, unit).size.let { Size(it.width.toFloat(), it.height.toFloat()) }
        LayerKind.LABEL -> words(layer, unit).size.let { Size(it.width + it.height * 0.95f, it.height * 1.5f) }
        LayerKind.STICKER -> Size(1f, 1f) * ((26f + 270f * layer.size) * unit)
        LayerKind.IMAGE -> {
            // Kenarlarının ortalaması boyu verir; daire her zaman eş kenarlı.
            val side = (30f + 528f * layer.size) * unit
            val image = images[layer.text]
            if (image == null || layer.style == ImageShape.CIRCLE.name) Size(side, side)
            else max(image.width, image.height).let { Size(side * image.width / it, side * image.height / it) }
        }
    }

    /** [at] (piksel) katmanın içinde mi? Küçük katmana parmakla dokunulabilsin diye çevresi biraz geniştir. */
    fun hit(layer: Layer, at: Offset, side: Float, slack: Float): Boolean {
        val half = sizeOf(layer, side / DESIGN_SIDE) / 2f
        val away = at - Offset(layer.x * side, layer.y * side)
        val turn = -layer.turn * PI.toFloat() / 180f
        val x = away.x * cos(turn) - away.y * sin(turn)
        val y = away.x * sin(turn) + away.y * cos(turn)
        return abs(x) <= half.width + slack && abs(y) <= half.height + slack
    }
}

/** Çözülmüş çizimler; yalnız ekran iş parçacığında kullanılır. */
private val paths = HashMap<String, Path>()

/** 24 birimlik çizimi [side] piksele büyütür. */
private fun pathOf(data: String, side: Float): Path {
    val source = paths.getOrPut(data) { PathParser().parsePathString(data).toPath() }
    return Path().apply {
        addPath(source)
        fillType = PathFillType.EvenOdd
        transform(Matrix().apply { scale(side / 24f, side / 24f) })
    }
}

internal fun DrawScope.drawSticker(sticker: Sticker, side: Float, color: Color, rim: Boolean) {
    val unit = side / 24f
    val fill = sticker.fill.takeIf { it.isNotEmpty() }?.let { pathOf(it, side) }
    val line = sticker.stroke.takeIf { it.isNotEmpty() }?.let { pathOf(it, side) }
    if (rim) {
        // Kesilmiş çıkartma gibi: altında beyaz, yuvarlak köşeli bir kenar; ortasındaki delik de dolar.
        fill?.let { drawPath(Path().apply { addPath(it); fillType = PathFillType.NonZero }, Color.White); drawPath(it, Color.White, style = Stroke(3.4f * unit, join = StrokeJoin.Round, cap = StrokeCap.Round)) }
        line?.let { drawPath(it, Color.White, style = Stroke((sticker.wide + 3.4f) * unit, join = StrokeJoin.Round, cap = StrokeCap.Round)) }
    }
    fill?.let { drawPath(it, color) }
    line?.let { drawPath(it, color, style = Stroke(sticker.wide * unit, join = StrokeJoin.Round, cap = StrokeCap.Round)) }
}

internal fun DrawScope.drawArtwork(art: Artwork, kit: ArtKit) = clipRect {
    // Zemin gizliyken koyu kalır: kapak saydam olmaz.
    drawRect(Color(DARK_INK))
    art.layers.forEach { if (!it.hidden) drawLayer(it, kit) }
}

internal fun DrawScope.drawLayer(layer: Layer, kit: ArtKit) {
    val unit = size.width / DESIGN_SIDE
    if (layer.kind == LayerKind.GROUND) return drawGround(layer, kit.covers, unit)
    val own = kit.sizeOf(layer, unit)
    withTransform({
        translate(layer.x * size.width - own.width / 2, layer.y * size.height - own.height / 2)
        rotate(layer.turn, Offset(own.width / 2, own.height / 2))
    }) {
        val room = 40f * unit
        if (layer.alpha < 1f) drawContext.canvas.saveLayer(Rect(-room, -room, own.width + room, own.height + room), Paint().apply { alpha = layer.alpha })
        when (layer.kind) {
            LayerKind.TEXT -> drawText(kit.words(layer, unit), Color(layer.color), shadow = if (layer.extra) Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2.5f * unit), 9f * unit) else null)
            LayerKind.LABEL -> drawLabel(layer, kit.words(layer, unit), own)
            LayerKind.STICKER -> drawSticker(Sticker.entries.find { it.name == layer.style } ?: Sticker.HEART, own.width, Color(layer.color), layer.extra)
            else -> drawPicture(layer, kit.images[layer.text], own, unit)
        }
        if (layer.alpha < 1f) drawContext.canvas.restore()
    }
}

private fun DrawScope.drawLabel(layer: Layer, words: TextLayoutResult, own: Size) {
    val color = Color(layer.color)
    val at = Offset((own.width - words.size.width) / 2, (own.height - words.size.height) / 2)
    when (layer.style) {
        LabelStyle.OUTLINE.name -> {
            val line = own.height * 0.07f
            drawRoundRect(color, Offset(line / 2, line / 2), Size(own.width - line, own.height - line), CornerRadius(own.height / 2), Stroke(line))
            drawText(words, color, at)
        }
        LabelStyle.TICKET.name -> {
            // Kenarlarından yarım daire koparılmış bilet.
            val bite = own.height * 0.17f
            val ticket = Path().apply {
                fillType = PathFillType.EvenOdd
                addRoundRect(RoundRect(Rect(Offset.Zero, own), CornerRadius(own.height * 0.14f)))
            }
            val holes = Path().apply { listOf(0f, own.width).forEach { x -> addOval(Rect(Offset(x, own.height / 2), bite)) } }
            drawPath(Path.combine(PathOperation.Difference, ticket, holes), color)
            drawText(words, Color(inkOn(layer.color)), at)
        }
        else -> {
            drawRoundRect(color, size = own, cornerRadius = CornerRadius(own.height / 2))
            drawText(words, Color(inkOn(layer.color)), at)
        }
    }
}

private fun DrawScope.drawPicture(layer: Layer, image: ImageBitmap?, own: Size, unit: Float) {
    val corner = when (layer.style) { ImageShape.CIRCLE.name -> own.minDimension / 2; ImageShape.ROUND.name -> own.minDimension * 0.13f; else -> 0f }
    if (layer.extra) drawIntoCanvas {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x80000000.toInt()
            maskFilter = BlurMaskFilter(12f * unit, BlurMaskFilter.Blur.NORMAL)
        }
        it.nativeCanvas.drawRoundRect(0f, 5f * unit, own.width, own.height + 5f * unit, corner, corner, paint)
    }
    if (image == null) return drawRoundRect(Color.White.copy(alpha = 0.16f), size = own, cornerRadius = CornerRadius(corner))
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, own), CornerRadius(corner))) }) {
        val target = IntSize(own.width.roundToInt().coerceAtLeast(1), own.height.roundToInt().coerceAtLeast(1))
        if (layer.style == ImageShape.CIRCLE.name) {
            val side = minOf(image.width, image.height)
            drawImage(image, IntOffset((image.width - side) / 2, (image.height - side) / 2), IntSize(side, side), dstSize = target)
        } else drawImage(image, dstSize = target)
    }
}

private fun DrawScope.drawGround(layer: Layer, covers: List<ImageBitmap>, unit: Float) {
    val ground = Color(layer.color)
    val accent = lerp(ground, Color(layer.second), layer.alpha)
    val side = size.width
    drawRect(ground)
    when (CoverPattern.entries.find { it.name == layer.style } ?: CoverPattern.PLAIN) {
        CoverPattern.PLAIN -> Unit
        CoverPattern.READY -> (CoverRecipe.restore(layer.text) ?: CoverRecipe.of(layer.text)).let { drawReady(it, it.paint()) }
        CoverPattern.BLEND -> {
            // Açı neyse geçiş köşeden köşeye uzanır.
            val angle = (layer.turn + 90f) * PI.toFloat() / 180f
            val way = Offset(cos(angle), sin(angle)) * (side / 2 * (abs(cos(angle)) + abs(sin(angle))))
            val middle = Offset(side / 2, side / 2)
            drawRect(Brush.linearGradient(listOf(ground, accent), middle - way, middle + way))
        }
        CoverPattern.GLOW -> {
            val angle = (layer.turn - 45f) * PI.toFloat() / 180f
            val at = Offset(side / 2 + side * 0.46f * cos(angle), side / 2 + side * 0.46f * sin(angle))
            drawRect(Brush.radialGradient(0f to accent, 0.45f to lerp(accent, ground, 0.55f), 1f to ground, center = at, radius = side * 0.95f))
        }
        CoverPattern.RECORD -> {
            val at = Offset(246f, 128f) * unit
            drawCircle(accent, 168f * unit, at)
            listOf(118f, 82f).forEach { r -> drawArc(ground, -90f, 180f, false, at - Offset(r, r) * unit, Size(r * 2, r * 2) * unit, style = Stroke(16f * unit)) }
            drawCircle(ground, 50f * unit, at)
        }
        CoverPattern.ARCS -> repeat(5) { i ->
            val r = (76f + i * 58f) * unit
            drawArc(accent, 90f, 90f, false, Offset(side - r, -r), Size(r * 2, r * 2), style = Stroke(27f * unit))
        }
        CoverPattern.BARS -> floatArrayOf(0.34f, 0.62f, 0.9f, 0.5f, 0.74f, 0.4f, 0.24f).forEachIndexed { i, part ->
            val x = 42f + i * 46f
            drawLine(accent, Offset(x, 128f - part * 100f) * unit, Offset(x, 128f + part * 100f) * unit, 26f * unit, StrokeCap.Round)
        }
        CoverPattern.RAYS -> repeat(18) { i ->
            val a = (i * 20 + 5) * PI.toFloat() / 180f
            val b = a + 10 * PI.toFloat() / 180f
            drawPath(
                Path().apply {
                    moveTo(180f * unit, 236f * unit)
                    lineTo((180f - 520f * cos(a)) * unit, (236f - 520f * sin(a)) * unit)
                    lineTo((180f - 520f * cos(b)) * unit, (236f - 520f * sin(b)) * unit)
                    close()
                },
                accent,
            )
        }
        CoverPattern.DOTS -> repeat(8) { row -> repeat(8) { i -> drawCircle(accent, (3f + (7 - row) * 2.6f) * unit, Offset(22.5f + i * 45f, 22.5f + row * 45f) * unit) } }
        CoverPattern.WAVE -> repeat(9) { row ->
            val path = Path()
            for (x in -10..370 step 4) {
                val y = 12f + row * 42f + 15f * sin(x / 360f * 4 * PI.toFloat() + row * 0.7f)
                if (x == -10) path.moveTo(x * unit, y * unit) else path.lineTo(x * unit, y * unit)
            }
            drawPath(path, accent, style = Stroke(15f * unit, cap = StrokeCap.Round))
        }
        CoverPattern.COVERS -> {
            val shown = covers.take(if (covers.size >= 4) 4 else 1)
            val half = side.roundToInt().let { if (shown.size == 4) (it + 1) / 2 else it }
            shown.forEachIndexed { i, image -> drawImage(image, dstOffset = IntOffset(i % 2 * half, i / 2 * half), dstSize = IntSize(half, half), alpha = layer.alpha) }
        }
    }
}
