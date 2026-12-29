package com.eren.muzik.ui.theme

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

    /** Material 3 Expressive: renkler duvar kâğıdından, yüzeyler düz, ek efekt yok. */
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

    /** Düz görünüşün renkleri. */
    var colors by mutableStateOf<ColorScheme?>(null)
        private set
    fun wear(theme: AppTheme, colors: ColorScheme) {
        this.colors = colors
        this.theme = theme
    }
    internal val paint: ColorScheme? get() = if (flat) colors else null
}

/** Yazı ve simge: kapak renginin üstünde beyaz, düz görünüşte yüzeyin yazı rengi. Saydamı ([Color.copy]) ince zemindir. */
val Ink: Color get() = Skin.paint?.onSurface ?: Color.White

/** Dolu düğme ve seçili hap; yazısı [OnSolid]. */
val Solid: Color get() = Skin.paint?.primary ?: Color.White
val OnSolid: Color get() = Skin.paint?.onPrimary ?: BrandInk

/** Kapağın üstüne binen koyu kart; düz görünüşte bir kat yüksek yüzey. */
fun plate(alpha: Float): Color = Skin.paint?.surfaceContainerHigh ?: Color.Black.copy(alpha = alpha)
