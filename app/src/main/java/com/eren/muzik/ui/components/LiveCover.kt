package com.eren.muzik.ui.components

import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.theme.CoverShape

/** Kapağı seçilmemiş listelerde hazır kapak mı durur, şarkıların kapakları mı? Ayardan. */
val LocalReadyCovers = compositionLocalOf { true }

fun CoverRecipe.paint(): List<Color> = colors.map { Color(it) }

/** Sayfa da kapağın renginde olsun. [paint] kapağın dört rengi. */
fun readyListColors(paint: List<Color>): ListColors = ListColors(listOf(paint[1], paint[2], paint[3], paint[0]), lerp(Color(0xFF0E0E11), paint[0], 0.62f), listOf(paint[2], paint[3]))

/** Saniye. Bütün hareketler bu sürede kendi başına döner ki başa sarınca sıçramasın; animasyonlar kapalıyken ve [moving] değilken durur. */
@Composable
private fun rememberCoverClock(moving: Boolean): State<Float> {
    val clock = remember { mutableFloatStateOf(if (moving && Motion.enabled) System.nanoTime() / 1_000_000 % (LOOP * 1_000).toLong() / 1_000f else STILL) }
    // Saat telefonun kendi saatidir: yan yana duran kapaklar aynı karede yenilenir.
    LaunchedEffect(moving) { while (moving && Motion.enabled) flowFrame(33) { clock.floatValue = it % (LOOP * 1_000).toLong() / 1_000f } }
    return clock
}

/** Bir katmanın bir ailesi: kendi küçük programı. İlk kez gerekince çözülür, bütün kapaklar paylaşır. */
private enum class Pass(val source: String, val families: Int) {
    GROUND(COVER_GROUND, CoverRecipe.FAMILIES), LINE(COVER_LINE, CoverRecipe.FAMILIES), ELEMENT(COVER_ELEMENT, CoverRecipe.ELEMENTS), SPECK(COVER_SPECK, CoverRecipe.FAMILIES);

    private val made = arrayOfNulls<RuntimeShader>(families)

    // Hepsi tek programda olsaydı ekran kartının onu hazırlaması ilk açılışta saniyeler sürerdi.
    @Synchronized
    fun program(index: Int): RuntimeShader {
        val kind = index % families
        return made[kind] ?: RuntimeShader("const float KIND = $kind.0;\n$SHADE$COVER_COMMON$source").also { made[kind] = it }
    }
}

/** Kapaklar takılmadan gelsin diye programlar önden, arkada çözülür. */
fun warmReadyCovers() = Pass.entries.forEach { pass -> repeat(pass.families, pass::program) }

/** Dokulu zeminle sık çizgi birlikte kalabalık durur; çizgi geri çekilir. */
private val BUSY_GROUNDS = setOf(2, 5, 7, 9)
private val DENSE_LINES = setOf(1, 2, 4, 5, 8)

/**
 * [recipe] kapağını çizer. [titled]: sol üstte ad yazacak, öğe sağ altta durur ve ad her birleşimde okunur kalır.
 * [fade] verilirse alt kısım o renge iner. [small]: küçük karede çizgi ve parçacık karalama gibi durur, çizilmez.
 */
fun DrawScope.drawReady(recipe: CoverRecipe, paint: List<Color>, time: Float = STILL, titled: Boolean = false, fade: Color? = null, small: Boolean = false) {
    if (size.minDimension < 1f) return
    val busy = recipe.ground >= 0 && recipe.ground % CoverRecipe.FAMILIES in BUSY_GROUNDS
    val dense = recipe.line >= 0 && recipe.line % CoverRecipe.FAMILIES in DENSE_LINES
    val calm = if (busy && dense) 0.42f else if (busy || dense) 0.8f else 1f

    fun lay(pass: Pass, index: Int, force: Float) {
        if (index < 0 || force <= 0f) return
        val shader = pass.program(index)
        val m = CoverRecipe.measures(index, pass.families)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("turn", time / LOOP * TAU)
        shader.setFloatUniform("titled", if (titled) 1f else 0f)
        shader.setFloatUniform("melt", if (fade == null) 0f else 1f)
        shader.setFloatUniform("calm", calm)
        shader.setFloatUniform("force", force)
        shader.setFloatUniform("grow", 0.6f + 0.8f * recipe.elementSize)
        shader.setFloatUniform("m0", m[0], m[1], m[2], m[3])
        shader.setFloatUniform("m1", m[4], m[5], m[6], m[7])
        shader.setColorUniform("page", (fade ?: Color.Black).toArgb())
        for (i in 0..3) shader.setColorUniform("c$i", paint[i].toArgb())
        drawRect(ShaderBrush(shader))
    }
    if (recipe.ground < 0) {
        drawRect(lerp(paint[0], paint[1], 0.55f))
        if (fade != null) drawRect(Brush.verticalGradient(0.34f to Color.Transparent, 0.92f to fade))
    }
    lay(Pass.GROUND, recipe.ground, 1f)
    if (!small) lay(Pass.LINE, recipe.line, recipe.lineForce)
    // Parçacıkların bir kısmı öğenin önünde uçuşur; nokta dizisi hep arkada kalır.
    val front = recipe.speck >= 0 && CoverRecipe.measures(recipe.speck, CoverRecipe.FAMILIES)[7] >= 0.6f && recipe.speck % CoverRecipe.FAMILIES != 8
    if (!small && !front) lay(Pass.SPECK, recipe.speck, recipe.speckForce)
    lay(Pass.ELEMENT, recipe.element, 1f)
    if (!small && front) lay(Pass.SPECK, recipe.speck, recipe.speckForce)
}

@Composable
fun Modifier.readyCover(recipe: CoverRecipe, paint: List<Color> = remember(recipe) { recipe.paint() }, titled: Boolean = false, fade: Color? = null, moving: Boolean = true, small: Boolean = false): Modifier {
    val clock = rememberCoverClock(moving)
    // Duran kapak bir kez çizilir, kaydırırken yeniden hesaplanmaz.
    return (if (moving) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }).drawBehind { drawReady(recipe, paint, clock.value, titled, fade, small) }
}

/** Resmi olmayan şeyin adından çıkan kapağı. [moving] yalnız büyük karelerde; satırdaki küçük kare durur. */
@Composable
fun ReadyArt(name: String, modifier: Modifier = Modifier, shape: Shape = CoverShape, moving: Boolean = false, heart: Boolean = false) {
    val recipe = remember(name, heart) { CoverRecipe.of(name).let { if (heart) it.shaped(CoverRecipe.HEART) else it } }
    Spacer(modifier.clip(shape).readyCover(recipe, moving = moving, small = !moving))
}

/** Adı üstünde yazan kapak: desen ve sol üstte adı. [picture] sanatçınınki; sağ altta yuvarlak durur, o zaman öğe çizilmez. */
@Composable
fun LiveCover(name: String, modifier: Modifier = Modifier, paint: List<Color>? = null, corner: Int = 24, picture: (@Composable (Modifier) -> Unit)? = null) {
    val recipe = remember(name, picture == null) { CoverRecipe.of(name).let { if (picture == null) it else it.copy(element = CoverRecipe.OFF) } }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(corner.dp)).readyCover(recipe, paint ?: remember(recipe) { recipe.paint() }, titled = true)) {
        val part = maxWidth / 212.dp
        if (picture != null) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp * part).size(maxWidth * 0.5f)) { picture(Modifier.fillMaxSize().clip(CircleShape)) }
        Text(
            name, Modifier.padding(16.dp * part, 13.dp * part), Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = (25 * part).sp, lineHeight = (27 * part).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        )
    }
}

/** Bir döngü, saniye. */
private const val LOOP = 48f
private const val TAU = 6.2831855f

/** Durduğunda gösterilen an. */
private const val STILL = 7f
