package android.graphics

import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader

/** Telefondaki gölgelendiriciler (AGSL) burada da olduğu gibi çalışır; ikisi de Skia'nın dilidir. */
class RuntimeShader(text: String) {
    // AGSL'e özgü renk işareti; Skia'nın bu kapısı rengi zaten olduğu gibi alır.
    private val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(text.replace("layout(color) ", "")))

    fun setFloatUniform(name: String, a: Float) = builder.uniform(name, a)
    fun setFloatUniform(name: String, a: Float, b: Float) = builder.uniform(name, a, b)
    fun setFloatUniform(name: String, a: Float, b: Float, c: Float) = builder.uniform(name, a, b, c)
    fun setFloatUniform(name: String, a: Float, b: Float, c: Float, d: Float) = builder.uniform(name, a, b, c, d)
    fun setFloatUniform(name: String, values: FloatArray) = builder.uniform(name, values)
    fun setColorUniform(name: String, color: Int) =
        builder.uniform(name, (color shr 16 and 0xFF) / 255f, (color shr 8 and 0xFF) / 255f, (color and 0xFF) / 255f, (color ushr 24) / 255f)

    /** O anki değerlerle. */
    fun make(): Shader = builder.makeShader()

    internal fun filter(input: String): ImageFilter = ImageFilter.makeRuntimeShader(builder, input, null)
}

class RenderEffect private constructor(val filter: ImageFilter) {
    companion object {
        fun createRuntimeShaderEffect(shader: RuntimeShader, input: String) = RenderEffect(shader.filter(input))

        /** Önce [inner], sonra [outer]. */
        fun createChainEffect(outer: RenderEffect, inner: RenderEffect) = RenderEffect(ImageFilter.makeCompose(outer.filter, inner.filter))
    }
}
