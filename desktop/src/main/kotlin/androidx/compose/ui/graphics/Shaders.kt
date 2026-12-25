package androidx.compose.ui.graphics

import android.graphics.RuntimeShader
import androidx.compose.ui.geometry.Size

/**
 * Gölgelendiricinin o anki değerleriyle fırça. Fırça ilk gölgelendiriciyi saklar, bu yüzden ortak kod onu her çizimde
 * yeniden kurar; saklanırsa renk ve hareket burada ilk karede donar.
 */
fun ShaderBrush(shader: RuntimeShader): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader = shader.make().asComposeShader()
}

fun android.graphics.RenderEffect.asComposeRenderEffect(): RenderEffect = filter.asComposeRenderEffect()
