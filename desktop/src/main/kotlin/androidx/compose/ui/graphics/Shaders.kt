package androidx.compose.ui.graphics

import android.graphics.RuntimeShader
import androidx.compose.ui.geometry.Size

/** Değerleri her çizimde değişen gölgelendirici; telefondaki ShaderBrush(RuntimeShader) gibi davranır. */
fun ShaderBrush(shader: RuntimeShader): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader = shader.make().asComposeShader()

    // Aynı fırça yeniden kullanılınca Compose eski gölgelendiriciyi saklardı.
    override fun equals(other: Any?) = false
    override fun hashCode() = System.identityHashCode(this)
}

fun android.graphics.RenderEffect.asComposeRenderEffect(): RenderEffect = filter.asComposeRenderEffect()
