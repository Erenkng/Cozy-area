package com.eren.muzik.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame

/** Düz görünüşte bir kartın iki rengi: zemini ve yazısı. Rafta yan yana duranlar birbirinden ayrılsın diye sırayla değişir. */
internal fun ColorScheme.card(index: Int): Pair<Color, Color> = when (index.mod(3)) {
    0 -> primaryContainer to onPrimaryContainer
    1 -> tertiaryContainer to onTertiaryContainer
    else -> secondaryContainer to onSecondaryContainer
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val Shapes by lazy {
    listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Flower, MaterialShapes.Cookie6Sided, MaterialShapes.SoftBurst, MaterialShapes.Clover8Leaf, MaterialShapes.Pentagon)
}

/** Bir biçimin durduğu ve ötekine dönüştüğü süre; hepsi [TURN] içinde başa döner. */
private const val STAY = 6f
private const val TURN = STAY * 4

private fun soft(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/**
 * Düz kartın kapağı: Material'ın biçimlerinden ikisi, büyüğü sağ altta yarısı dışarıda, küçüğü üstünde. [alive] ise ağır ağır
 * döner ve birbirine dönüşürler; yalnız "Sana özel" rafı böyledir, öteki kapaklar durur.
 */
@Composable
internal fun Modifier.flatArt(colors: ColorScheme, index: Int, alive: Boolean = false): Modifier {
    val clock = remember { mutableFloatStateOf(0f) }
    if (alive) LaunchedEffect(Unit) { while (Motion.enabled) flowFrame(33) { clock.floatValue = it % (TURN * 1_000).toLong() / 1_000f } }
    return drawWithCache {
        val (ground, ink) = colors.card(index)
        val first = Shapes[index.mod(Shapes.size)]
        val second = Shapes[(index + 3).mod(Shapes.size)]
        val there = Morph(first, second)
        val side = minOf(size.width, size.height) * 0.88f
        val at = Offset(size.width - side * 0.30f, size.height - side * 0.28f)
        val shade = lerp(ground, ink, 0.16f)
        val bright = lerp(ground, ink, 0.34f)
        val big = Path()
        val small = Path()
        onDrawBehind {
            val time = clock.floatValue
            // Bir biçimde durur, ötekine yaylanmadan geçer; iki geçişte başa döner.
            val part = time / STAY
            val go = when (part.toInt()) { 0 -> 0f; 1 -> soft((part - 1f) * 1.4f); 2 -> 1f; else -> 1f - soft((part - 3f) * 1.4f) }
            there.toPath(go, big.asAndroidPath())
            there.toPath(1f - go, small.asAndroidPath())
            val angle = time / TURN * 360f
            drawRect(ground)
            fun piece(path: Path, center: Offset, wide: Float, turn: Float, color: Color) = translate(center.x - wide / 2, center.y - wide / 2) {
                rotate(turn, Offset(wide / 2, wide / 2)) { scale(wide, wide, Offset.Zero) { drawPath(path, color) } }
            }
            piece(big, at, side, angle, shade)
            piece(small, at - Offset(side * 0.10f, side * 0.12f), side * 0.42f, -angle, bright)
        }
    }
}
