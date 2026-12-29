package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import java.util.Collections
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.AnimationSpec
import com.eren.muzik.ui.theme.Harmony
import kotlin.math.abs
import android.graphics.RuntimeShader
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Spacer
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Listenin sayfasını boyayan renkler: dördü başlıktaki ağ, [ground] sayfanın zemini. */
class ListColors(val mesh: List<Color>, val ground: Color, raw: List<Color> = mesh) {
    /** Ağın en canlı rengi, zeminin üstünde okunacak açıklıkta: sanatçının adı ve çal düğmesi. */
    val accent: Color = Color(accentOn(raw.map { it.toArgb() }, ground.toArgb()))
}

internal fun accentOn(colors: List<Int>, ground: Int): Int {
    fun parts(color: Int) = listOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
    val base = parts(ground)
    // Canlı ve zeminden uzak olan kazanır: yeşil sayfada turuncu, mavi sayfada mercan.
    fun score(color: Int): Double {
        val own = parts(color)
        val top = own.max().coerceAtLeast(1)
        // Yalnız tonu karşılaştırılır; zemin aynı rengin koyusu da olabilir.
        val hue = own.zip(base).sumOf { (a, b) -> abs(a * 255 / top - b * 255 / base.max().coerceAtLeast(1)) } / 765.0
        return (own.max() - own.min()) / 255.0 * (0.25 + hue)
    }
    var color = colors.maxBy(::score)
    var step = 0
    while (ReadableColor.contrast(color, ground) < 5.0 && step++ < 20) color = ReadableColor.mix(color, WHITE, 0.1)
    return color
}

private const val WHITE = 0xFFFFFFFF.toInt()
private const val NIGHT = 0xFF0E0E11.toInt()
private val CALM = listOf(0xFF5C5B58, 0xFF403F3D, 0xFF4B4A47, 0xFF2B2A28).map { it.toInt() }

/** Son açılan sayfaların renkleri; ikinci açılışta kapak yeniden okunmaz. */
private val known: MutableMap<List<File>, List<Int>> = Collections.synchronizedMap(object : LinkedHashMap<List<File>, List<Int>>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<File>, List<Int>>?) = size > 96
})

/** Tek kapakta dört köşesi, çok kapakta her birinin en canlı köşesi. */
@Composable
fun rememberListColors(covers: List<File>): ListColors {
    // Düz görünüşte sayfa temanın yüzeyidir; vurgu da temadan gelir.
    Skin.paint?.let { paint -> return remember(paint) { ListColors(List(4) { paint.surface }, paint.surface, List(4) { paint.primary }) } }
    val read by produceState(CALM, covers) {
        value = known[covers] ?: withContext(Dispatchers.IO) {
            val each = covers.take(4).mapNotNull { MeshColors.read(it) }
            when {
                each.isEmpty() -> CALM
                // Tek kapak: kapakta gerçekten görünen renkler.
                each.size == 1 -> CoverPalette.read(covers.first()) ?: each[0]
                else -> List(4) { i -> each[i % each.size][i] }
            }
        }.also { if (it !== CALM) known[covers] = it }
    }
    val found = known[covers] ?: read
    // İlk renkler doğrudan gelir: açılan sayfa kayarken her karede baştan boyanırsa geçiş takılır. Kapak sonradan değişirse akar.
    val before = remember { arrayOf(CALM) }
    val change: AnimationSpec<Color> = if (before[0] === CALM) snap() else Motion.colorFlow()
    SideEffect { before[0] = found }
    // Birkaç kapağın renkleri çatışabilir, tek kapağınkiler zaten bir aradadır.
    val family = remember(found) { if (covers.size == 1) found.map(ReadableColor::behindLyrics) else Harmony.of(found) }
    val mesh = List(4) { animateColorAsState(Color(family[it]), change, label = "liste rengi").value }
    val ground = remember(mesh) { Color(ReadableColor.mix(NIGHT, ReadableColor.background(mesh[3].toArgb()), 0.5)) }
    return remember(mesh, ground) { ListColors(mesh, ground, found.map(::Color)) }
}

/** Sayfanın geri kalanı zeminle aynı tonda. */
@Composable
fun ListTheme(colors: ListColors, content: @Composable () -> Unit) {
    val old = MaterialTheme.colorScheme
    val light = ReadableColor.mix(colors.mesh[0].toArgb(), WHITE, 0.6)
    MaterialTheme(if (Skin.flat) old else old.copy(background = colors.ground, surface = colors.ground, onSurfaceVariant = Color(light), primary = Color(ReadableColor.mix(light, WHITE, 0.25)), onPrimary = colors.ground), content = content)
}

/**
 * Liste sayfasının başı: listenin renklerinden akan geniş bir alan, sol üstte büyük ad, altta bilgi ve düğmeler.
 * [art] verilirse (albüm) ortada kapak durur, ad onun altına iner. [extra] sağdaki yuvarlak düğme.
 */
/** Tepedeki düğmelerin satırı, saatin altından. */
internal val HERO_BAR = 60.dp

@Composable
internal fun HeroBar(onBack: () -> Unit, modifier: Modifier = Modifier, menu: @Composable () -> Unit) = Row(modifier.fillMaxWidth().padding(12.dp, 6.dp), Arrangement.SpaceBetween) {
    IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.onMesh(), tint = Ink)
    menu()
}

/** İçeriği [above] piksel aşağı iter, üstünde o kadar yer açar. */
internal fun Modifier.lowered(above: () -> Float) = layout { inside, room ->
    val down = above().roundToInt()
    inside.measure(room).run { layout(width, height + down) { place(0, down) } }
}

@Composable
fun ListHero(
    title: String,
    line: String,
    detail: String?,
    colors: ListColors,
    enabled: Boolean,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    art: (@Composable () -> Unit)? = null,
    /** Verilirse arkada renk ağı değil, kapağın hareketli deseni durur. */
    cover: CoverStyle? = null,
    coverColors: List<Color> = cover?.colors.orEmpty(),
    /** Sayfa aşağı çekilince tepede açılan yer, piksel; renkler oraya da uzanır. */
    above: () -> Float = { 0f },
    /** Geri ve menü düğmelerini sayfa kendisi çiziyorsa false; yerleri yine boş kalır. */
    bar: Boolean = true,
    extra: @Composable () -> Unit,
    menu: @Composable () -> Unit,
) {
    // Büyük ad ağın sol üst rengine oturur; açık renkte siyah, koyuda beyaz.
    val ink = if (cover == null && colors.mesh[0].luminance() > 0.32f) Color(0xFF0B0B0D) else Ink
    Column(modifier.fillMaxWidth().then(if (cover == null) Modifier.listMesh(colors) else Modifier.liveCover(cover, coverColors, fade = colors.ground)).statusBarsPadding().lowered(above), horizontalAlignment = Alignment.CenterHorizontally) {
        if (bar) HeroBar(onBack, menu = menu) else Spacer(Modifier.height(HERO_BAR))
        if (art == null) BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Dar sayfada uzun sözcük ortasından bölünmesin.
            val style = MaterialTheme.typography.headlineLarge.copy(fontSize = 46.sp, lineHeight = 50.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val fit = remember(title, constraints.maxWidth, style) {
                val room = constraints.maxWidth - with(density) { 48.dp.toPx() }
                val longest = title.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width }
                (room / longest.coerceAtLeast(1)).coerceIn(0.5f, 1f)
            }
            Text(
                title,
                Modifier.fillMaxWidth().padding(24.dp, 10.dp, 24.dp, 0.dp).height(250.dp),
                color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = style.copy(fontSize = 46.sp * fit, lineHeight = 50.sp * fit),
            )
        } else {
            art()
            Text(
                title, Modifier.padding(24.dp, 18.dp, 24.dp, 0.dp), color = Ink, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall,
            )
        }
        Text(line, Modifier.padding(24.dp, 6.dp, 24.dp, 0.dp), color = Ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (detail != null) {
            Text(detail, Modifier.padding(24.dp, 4.dp), color = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        HeroButtons(colors, enabled, onPlay, onShuffle, extra = extra)
    }
}

/** Karıştır, Çal hapı ve [extra]. */
@Composable
fun HeroButtons(colors: ListColors, enabled: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier, extra: @Composable () -> Unit) {
    Row(modifier.padding(16.dp, 18.dp, 16.dp, 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        RoundAction(R.drawable.ic_shuffle, stringResource(R.string.shuffle_play), enabled, onShuffle)
        Button(
            onPlay, Modifier.weight(1f, fill = false).snowyCard("çal", 27.dp, 8.dp).widthIn(max = 176.dp).fillMaxWidth().height(54.dp), enabled, CircleShape,
            ButtonDefaults.buttonColors(Solid, if (Skin.flat) OnSolid else colors.ground, Ink.copy(alpha = 0.3f), colors.ground),
        ) {
            Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
            Text(stringResource(R.string.play), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
        extra()
    }
}

/** Açık renkli ağın üstünde de görünsün diye düğmenin arkasındaki koyu daire. */
fun Modifier.onMesh(): Modifier = background(Color.Black.copy(alpha = 0.42f), CircleShape)

@Composable
fun RoundAction(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) = Box(Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f }) {
    IconAction(icon, description, { if (enabled) onClick() }, Modifier.background(Ink.copy(alpha = 0.14f), CircleShape), size = 54.dp, tint = Ink)
}

@Composable
internal fun Modifier.listMesh(colors: ListColors): Modifier {
    val shader = remember { RuntimeShader(HERO) }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        colors.mesh.forEachIndexed { i, color -> shader.setColorUniform("c$i", color.toArgb()) }
        shader.setColorUniform("ground", colors.ground.toArgb())
        drawRect(ShaderBrush(shader))
    }
}

private const val HERO = SHADE + """
uniform float2 size;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;
layout(color) uniform half4 ground;

float near(float2 uv, float2 at) {
    float2 d = uv - at;
    return 1.0 / (dot(d, d) * 7.0 + 0.05);
}
half4 main(float2 p) {
    float2 uv = p / size;
    uv += 0.045 * float2(sin(uv.y * 6.0 + 0.7), cos(uv.x * 5.0 + 1.9));
    float w0 = near(uv, float2(0.05, 0.22));
    float w1 = near(uv, float2(0.98, 0.10));
    float w2 = near(uv, float2(0.25, 0.62));
    float w3 = near(uv, float2(0.95, 0.60));
    float3 color = (toEye(c0.rgb) * w0 + toEye(c1.rgb) * w1 + toEye(c2.rgb) * w2 + toEye(c3.rgb) * w3) / (w0 + w1 + w2 + w3);
    // Alta doğru zemine karışır; sınır düz değil, hafif eğik.
    float down = p.y / size.y + 0.06 * (uv.x - 0.5);
    return half4(fromEye(mix(color, toEye(ground.rgb), smoothstep(0.30, 0.92, down))) + half(grain(p)), 1.0);
}
"""
