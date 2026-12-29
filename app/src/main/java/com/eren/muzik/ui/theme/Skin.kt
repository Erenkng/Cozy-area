package com.eren.muzik.ui.theme

import kotlinx.coroutines.delay
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.eren.muzik.R

/** Uygulamanın görünüşü. */
enum class AppTheme(@param:StringRes val label: Int, @param:StringRes val note: Int) {
    /** İlk tasarım: her şey çalan kapağın renginde; cam, akan zemin, ışık. */
    COVER(R.string.theme_cover, R.string.theme_cover_note),

    /** Material 3 Expressive: renkler çalan kapaktan ya da duvar kâğıdından, yüzeyler düz, ek efekt yok. */
    MATERIAL(R.string.theme_material, R.string.theme_material_note);

    companion object {
        fun of(name: String?) = entries.find { it.name == name } ?: COVER
    }
}

/**
 * Şu anki görünüş. Bileşenlerin çoğu iki görünüşte de aynıdır, yalnız rengini buradan alır; cam, bulanıklık, akan zemin ve
 * kar gibi efektler [flat] iken hiç çizilmez.
 */
object Skin {
    var theme by mutableStateOf(AppTheme.COVER)
        private set
    val flat get() = theme == AppTheme.MATERIAL

    /** Düz görünüşün şu anki renkleri. */
    var colors by mutableStateOf<ColorScheme?>(null)
        private set

    /** Duvar kâğıdının renkleri; bir şey çalmıyorken ya da kapaktan renk alınmıyorken bunlar giyilir. */
    var wall: ColorScheme? = null
        private set
    fun wear(theme: AppTheme, wall: ColorScheme) {
        this.wall = wall
        if (colors == null) colors = wall
        this.theme = theme
    }

    /**
     * Renkleri çalan kapağa çevirir; [cover] null ise duvar kâğıdına döner. Renkler birkaç adımda değişir: her adımda bütün
     * ekran baştan boyanır, kare kare akıtmak şarkı değişimini takardı.
     */
    suspend fun tint(cover: Int?, steps: Int = STEPS) {
        val to = cover?.let(::coverScheme) ?: wall ?: return
        val from = colors ?: to
        if (!flat || from == to) {
            colors = to
            return
        }
        for (i in 1..steps) {
            colors = lerp(from, to, i / steps.toFloat())
            if (i < steps) delay(STEP_MS)
        }
    }

    private const val STEPS = 7
    private const val STEP_MS = 45L
    internal val paint: ColorScheme? get() = if (flat) colors else null
}

/** Yazı ve simge: kapak renginin üstünde beyaz, düz görünüşte yüzeyin yazı rengi. Saydamı ([Color.copy]) ince zemindir. */
val Ink: Color get() = Skin.paint?.onSurface ?: Color.White

/** Dolu düğme ve seçili hap; yazısı [OnSolid]. */
val Solid: Color get() = Skin.paint?.primary ?: Color.White
val OnSolid: Color get() = Skin.paint?.onPrimary ?: BrandInk

/** Kapağın üstüne binen koyu kart; düz görünüşte bir kat yüksek yüzey. */
fun plate(alpha: Float): Color = Skin.paint?.surfaceContainerHigh ?: Color.Black.copy(alpha = alpha)
