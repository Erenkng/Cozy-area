package com.eren.muzik.ui.components

import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.mutableStateOf
import android.os.Build
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import kotlin.math.roundToInt

/**
 * Camın altındaki içerik. Android 17.2'de sistem bunu kendisi bilir; ilk Android 17'de içerik bir katmana da kaydedilir ve
 * cam o katmanın bulanık kopyasını çizer.
 */
@Stable
class Backdrop(internal val layer: GraphicsLayer, internal val ground: Color) {
    internal var origin = Offset.Zero
}

/** Sistemin arka plan etkisi varsa null: kopyaya gerek yok. [ground] içeriğin arkasındaki renk. */
@Composable
fun rememberBackdrop(ground: Color = MaterialTheme.colorScheme.background): Backdrop? {
    if (Glass.native) return null
    val layer = rememberGraphicsLayer()
    return remember(layer, ground) { Backdrop(layer, ground) }
}

/** Bu öğenin çizdikleri [backdrop] üstündeki camlardan görünür. */
fun Modifier.feeds(backdrop: Backdrop?): Modifier = if (backdrop == null) this else onGloballyPositioned { backdrop.origin = it.positionInRoot() }.drawWithContent {
    backdrop.layer.record { this@drawWithContent.drawContent() }
    drawLayer(backdrop.layer)
}

/**
 * [at] alanının altını [effect] ile bulanık çizer; [corner] doluysa yuvarlak köşeli kırpar. Çizemediyse false. Kopya
 * [shrink] kat küçük tutulur: bulanık resimde ayrıntı zaten yoktur, iş ise o katın karesi kadar azalır.
 */
private class Under(private val copy: GraphicsLayer?, private val shrink: Int = 1) {
    private val node = RenderNode("cam")
    private val shape = Path()

    fun draw(scope: DrawScope, at: Rect, corner: Float, alpha: Float, effect: RenderEffect, backdrop: Backdrop?, root: Offset): Boolean = with(scope) {
        val width = at.width.roundToInt()
        val height = at.height.roundToInt()
        val left = at.left.roundToInt()
        val top = at.top.roundToInt()
        // Yazılım tuvalinde (ekran görüntüsü araçları) etki yoktur.
        if (width < 1 || height < 1 || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@with false
        if (Glass.native && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2) {
            node.setPosition(left, top, left + width, top + height)
            node.setOutline(Outline().apply { setRoundRect(0, 0, width, height, corner) })
            node.clipToOutline = corner > 0f
            node.alpha = alpha
            node.setBackdropRenderEffect(effect)
            node.beginRecording()
            node.endRecording()
            drawContext.canvas.nativeCanvas.drawRenderNode(node)
            return@with true
        }
        if (backdrop == null || copy == null) return@with false
        copy.record(IntSize(ceilDiv(width, shrink), ceilDiv(height, shrink))) {
            // İçeriğin boş yerleri saydamdır; doldurulmazsa alttaki yazı bulanık kopyanın arasından net sızar.
            drawRect(backdrop.ground)
            scale(1f / shrink, Offset.Zero) { translate(backdrop.origin.x - root.x - left, backdrop.origin.y - root.y - top) { drawLayer(backdrop.layer) } }
        }
        copy.renderEffect = effect.asComposeRenderEffect()
        copy.alpha = alpha
        copy.clip = true
        shape.rewind()
        shape.addRoundRect(RoundRect(left.toFloat(), top.toFloat(), (left + width).toFloat(), (top + height).toFloat(), CornerRadius(corner)))
        clipPath(shape) { translate(left.toFloat(), top.toFloat()) { scale(shrink.toFloat(), Offset.Zero) { drawLayer(copy) } } }
        true
    }
}

private fun ceilDiv(a: Int, b: Int) = (a + b - 1) / b

/**
 * Bulanık cam. Altında o an ne çizildiyse onu bulanıklaştırır (bkz. [Backdrop]); yazı okunsun diye üstüne ink sürülür.
 */
@Stable
class Glass internal constructor(radiusPx: Float, copy: GraphicsLayer?, private val backdrop: Backdrop?) {
    private val shrink = if (native) 1 else SHRINK
    private val under = Under(copy, shrink)
    private val effect = run {
        val radius = radiusPx / shrink
        // Bulanıklaşan renk solar; biraz canlandırılır.
        val vivid = ColorMatrix().apply { setSaturation(1.55f) }
        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(vivid), RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }

    /** Camı çizen öğenin ekrandaki yeri. */
    var root by mutableStateOf(Offset.Zero)

    /** [rim] false ise ince kenar çizilmez: köşeleri birbirinden farklı olan öğe kenarını kendi biçimiyle çizer. */
    fun draw(scope: DrawScope, at: Rect, corner: Float, ink: Color, alpha: Float = 1f, rim: Boolean = true) = with(scope) {
        if (alpha <= 0.01f || at.width < 1f || at.height < 1f) return@with
        under.draw(this, at, corner, alpha, effect, backdrop, root)
        drawRoundRect(ink, at.topLeft, at.size, CornerRadius(corner), alpha = alpha)
        if (!rim) return@with
        // Camın ışığı yakalayan ince kenarı.
        val line = 1.dp.toPx()
        drawRoundRect(Color.White.copy(alpha = 0.13f * alpha), at.topLeft + Offset(line / 2, line / 2), Size(at.width - line, at.height - line), CornerRadius(corner - line / 2), style = Stroke(line))
    }

    companion object {
        private const val SHRINK = 4

        /** `RenderNode.setBackdropRenderEffect` Android 17.2 ile geldi. */
        internal var native = Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2
    }
}

@Composable
fun rememberGlass(radius: Dp = 22.dp, backdrop: Backdrop? = null): Glass {
    val px = with(LocalDensity.current) { radius.toPx() }
    val copy = if (backdrop == null) null else rememberGraphicsLayer()
    return remember(px, copy, backdrop) { Glass(px, copy, backdrop) }
}

/**
 * Öğenin zemini cam olur. [backdrop] altındaki içerik; verilmezse ilk Android 17'de bulanıklık olmaz, yalnız yarı saydam
 * zemin kalır. Arkası zaten bulanıkken (panel, basılı tutma) böylesi yeter.
 */
@Composable
fun Modifier.glass(corner: Dp, ink: Color = GlassInk, radius: Dp = 22.dp, backdrop: Backdrop? = null): Modifier {
    val glass = rememberGlass(radius, backdrop)
    return onGloballyPositioned { glass.root = it.positionInRoot() }.drawBehind { glass.draw(this, Rect(0f, 0f, size.width, size.height), minOf(corner.toPx(), size.minDimension / 2), ink) }
}

/** Köşeleri birbirinden farklı cam; kırpması, zemini ve kenarı aynı [shape]'i izler. */
@Composable
fun Modifier.glass(shape: Shape, ink: Color): Modifier {
    val glass = rememberGlass()
    return clip(shape).drawBehind { glass.draw(this, Rect(0f, 0f, size.width, size.height), 0f, ink, rim = false) }.border(1.dp, Color.White.copy(alpha = 0.13f), shape)
}

/** Koyu cam. */
val GlassInk = Color(0xFF1E1B19).copy(alpha = 0.46f)

/** Bir kenara doğru aşama aşama artan bulanıklık; sert kenarı yoktur. */
@Stable
class Haze internal constructor(private val radiusPx: Float, private val toBottom: Boolean, copy: GraphicsLayer?, private val backdrop: Backdrop?) {
    private val under = Under(copy)
    private var made: Pair<Float, RenderEffect>? = null

    /** Çizen öğenin ekrandaki yeri. */
    var root by mutableStateOf(Offset.Zero)

    fun draw(scope: DrawScope, at: Rect, alpha: Float = 1f) {
        if (alpha <= 0.01f || at.height < 1f) return
        val effect = made?.takeIf { it.first == at.height }?.second ?: effect(at.height).also { made = at.height to it }
        under.draw(scope, at, 0f, alpha, effect, backdrop, root)
    }

    private fun effect(height: Float): RenderEffect {
        fun pass(x: Float, y: Float) = RenderEffect.createRuntimeShaderEffect(
            RuntimeShader(HAZE).apply {
                setFloatUniform("way", x, y)
                setFloatUniform("reach", radiusPx)
                setFloatUniform("top", 0f, if (toBottom) 0f else height)
                setFloatUniform("bottom", 0f, if (toBottom) height else 0f)
            },
            "under",
        )
        return RenderEffect.createChainEffect(pass(0f, 1f), pass(1f, 0f))
    }
}

@Composable
fun rememberHaze(radius: Dp, toBottom: Boolean, backdrop: Backdrop?): Haze {
    val px = with(LocalDensity.current) { radius.toPx() }
    val copy = if (backdrop == null) null else rememberGraphicsLayer()
    return remember(px, copy, backdrop) { Haze(px, toBottom, copy, backdrop) }
}

/** İçeriğin iki kenarı aşama aşama bulanıklaşır: [topPx] ve [bottomPx] kenarların boyu, [endPx] içeriğin görünen sonu. */
fun edgeHaze(radiusPx: Float, topPx: Float, bottomPx: Float, endPx: Float): RenderEffect {
    fun pass(x: Float, y: Float) = RuntimeShader(HAZE).apply {
        setFloatUniform("way", x, y)
        setFloatUniform("reach", radiusPx)
        setFloatUniform("top", topPx, 0f)
        setFloatUniform("bottom", endPx - bottomPx, endPx)
        setFloatUniform("both", 1f)
    }
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(pass(0f, 1f), "under"), RenderEffect.createRuntimeShaderEffect(pass(1f, 0f), "under"))
}

/** Açık panel sayısı; sıfır değilse arkadaki ekran bulanıklaşır, cam paneller onun üstünde durur. */
@Stable
class Depth {
    var open by mutableIntStateOf(0)

    /** Panel açıkken bekler; kapanınca hemen döner. Arkada akan her şey bununla durur, panel bütün işlemciyi alır. */
    suspend fun clear() {
        if (open > 0) snapshotFlow { open }.first { it == 0 }
    }
}

val LocalDepth = staticCompositionLocalOf { Depth() }

/** Bu öğe ekrandayken arkası derine çekilir. */
@Composable
fun SinkBehind() {
    val depth = LocalDepth.current
    DisposableEffect(depth) {
        depth.open++
        onDispose { depth.open-- }
    }
}

/**
 * Üstünde panel açılınca bulanıklaşan ekran. Panel açıldığı anda ekranın altıda bir boyunda, bulanık tek bir resmi alınır
 * ve üste belirir; panel açık kaldıkça ne aslı ne resmi yeniden çizilir. Her karede yeniden çizilince altta akan sözler ve
 * sıvı zemin panelin düğmelerini takıyordu.
 */
@Composable
fun Modifier.sinks(depth: Depth): Modifier {
    val amount = animateFloatAsState(if (depth.open > 0) 1f else 0f, tween(if (Motion.enabled) 300 else 120), label = "derinlik")
    val ground = MaterialTheme.colorScheme.background
    val whole = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { 18.dp.toPx() } / SINK
    val blur = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
    // Ekran boyu değişince (katlama, döndürme) resim yenilenir.
    val taken = remember { arrayOfNulls<Size>(1) }
    return drawWithContent {
        val shown = amount.value
        if (shown <= 0.01f) {
            taken[0] = null
            return@drawWithContent drawContent()
        }
        val sinking = depth.open > 0
        if (taken[0] != size) {
            taken[0] = size
            whole.record { this@drawWithContent.drawContent() }
            small.record(IntSize(ceilDiv(size.width.toInt(), SINK), ceilDiv(size.height.toInt(), SINK))) {
                drawRect(ground)
                scale(1f / SINK, Offset.Zero) { drawLayer(whole) }
            }
        }
        // Kapanırken altta canlısı belirir: panelden açılan sayfa hemen görünsün.
        if (!sinking) drawContent() else if (shown < 0.99f) drawLayer(whole)
        small.renderEffect = blur
        small.alpha = shown
        scale(SINK.toFloat(), Offset.Zero) { drawLayer(small) }
    }
}

private const val SINK = 6

private const val HAZE = """
uniform shader under;
uniform float2 way;
uniform float reach;
uniform float2 top;
uniform float2 bottom;
uniform float both;

half4 main(float2 at) {
    // both: iki kenar birden; değilse top.y'den bottom.y'ye doğru artan tek yön.
    float k = both > 0.5
        ? max(smoothstep(top.x, top.y, at.y), smoothstep(bottom.x, bottom.y, at.y))
        : smoothstep(0.0, 1.0, (at.y - top.y) / (bottom.y - top.y));
    float r = reach * k;
    if (r < 0.5) return under.eval(at);
    half4 sum = half4(0.0);
    float weight = 0.0;
    for (int i = -14; i <= 14; i++) {
        float x = float(i) / 14.0;
        float w = exp(-3.2 * x * x);
        sum += under.eval(at + way * (x * r * 1.7)) * half(w);
        weight += w;
    }
    return sum / half(weight);
}
"""

/** Kaydırınca beliren üst çubuk: altından geçenler ([backdrop]) yukarı doğru erir, en üstte [ground] koyulaşır. */
@Composable
fun Modifier.hazeBar(ground: Color, backdrop: Backdrop?, shown: () -> Float): Modifier {
    val haze = rememberHaze(16.dp, toBottom = false, backdrop)
    return onGloballyPositioned { haze.root = it.positionInRoot() }.drawBehind {
        val alpha = shown()
        if (alpha <= 0f) return@drawBehind
        // Erime çubuğun altına biraz taşar; yazının hizasında kenar görünmez.
        val at = Rect(0f, 0f, size.width, size.height + 26.dp.toPx())
        haze.draw(this, at, alpha)
        drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0.92f * alpha), 0.66f to ground.copy(alpha = 0.80f * alpha), 1f to ground.copy(alpha = 0f), endY = at.bottom), size = at.size)
    }
}
