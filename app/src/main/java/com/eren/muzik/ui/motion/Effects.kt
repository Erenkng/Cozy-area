package com.eren.muzik.ui.motion

import com.eren.muzik.ui.theme.Skin
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.delay

/** Görsel efektlerin ağırlığı. Hiçbirinde efekt kapanmaz: aynı görüntü, telefonu daha az yorarak çizilir. */
enum class EffectsLevel(
    /** Kendi kendine akan zeminlerin iki karesi arası, milisaniye. Kaydırma ve geçişler hep ekranın hızında kalır. */
    val gap: Long,
    /** Akan zeminler bu kadar kat küçük çizilip büyütülür. */
    val coarse: Int,
    /** Yağan tanelerin payı. */
    val dust: Float,
) {
    FULL(16, 1, 1f),
    BALANCED(25, 1, 0.75f),
    LIGHT(40, 2, 0.5f),
}

/** Şu anki ağırlık; ayardan ya da "Otomatik"te telefonun haline göre değişir. */
object Effects {
    private var own by mutableStateOf(EffectsLevel.FULL)

    /** Pil tasarrufu seçilenden daha hafifini isteyebilir; kapanınca seçim geri gelir. */
    var level: EffectsLevel
        get() = EffectsLevel.entries[maxOf(own.ordinal, Power.saver.lightness)]
        set(value) { own = value }

    /** Odak dışı söz satırlarının ve geçişlerin bulanıklığı. */
    val softens get() = level != EffectsLevel.LIGHT && !Skin.flat
}

/**
 * Akan zeminlerin karesi. Ekran saniyede 120 kare tazelense de ağır akan renge bu kadarı gerekmez. Bütün akışlar aynı anda
 * uyanır ki ekran her biri için ayrı ayrı yeniden çizilmesin.
 */
suspend fun <R> flowFrame(least: Long = 0, onFrame: (Long) -> R): R {
    // Pil tasarrufunda bütün akışlar oldukları yerde bekler.
    if (!Power.saver.flows) snapshotFlow { Power.saver.flows }.first { it }
    val gap = maxOf(Effects.level.gap, least)
    delay((gap - System.nanoTime() / 1_000_000 % gap - 2).coerceAtLeast(1))
    return withFrameMillis(onFrame)
}

/** İçerik [by] kat küçük çizilip büyütülür; akan renkte fark edilmez, işi karesi kadar azalır. */
fun Modifier.coarse(by: Int): Modifier = if (by <= 1) this else layout { measurable, limits ->
    val small = measurable.measure(Constraints.fixed((limits.maxWidth + by - 1) / by, (limits.maxHeight + by - 1) / by))
    layout(limits.maxWidth, limits.maxHeight) {
        small.placeWithLayer(0, 0) {
            scaleX = by.toFloat()
            scaleY = by.toFloat()
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
