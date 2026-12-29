package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor

/** Çalan şarkının kapak rengi; alttan açılan paneller bununla boyanır. */
val LocalSongColor = compositionLocalOf<Int?> { null }

/** Açık katlanabilirde alttan açılan panel kıvrımı kesmez, parmağın olduğu yanda açılır. Başka ekranda [side] null. */
class Fold {
    enum class Side { LEFT, RIGHT }

    var side by mutableStateOf<Side?>(null)

    /** Köşe sekmelerinin eni; sekmeler solda ise artı. İki sayfa bundan kalan yeri paylaşır. */
    var tabs by mutableStateOf(0.dp)

    /** Masada yarı açık duruyor: panel yalnız alt yarıda açılır. */
    var tabletop by mutableStateOf(false)
}

val LocalFold = staticCompositionLocalOf { Fold() }

private const val WHITE = 0xFFFFFFFF.toInt()
private const val NIGHT = 0xFF17171A.toInt()

/** Çalan şarkının renkleriyle koyu zemin; panellerde ve oynatıcının yayılan yarısında. */
@Composable
fun WithSongColors(/** Renkli zeminin üstünde: düğmeler ve taşınan satır kendi rengini değil zemininkini alır. */ glass: Boolean = false, content: @Composable () -> Unit) {
    val song = LocalSongColor.current
    val old = MaterialTheme.colorScheme
    val flat = Skin.flat
    val colors = remember(song, old, glass, flat) {
        if (flat) return@remember old
        val base = ReadableColor.mix(NIGHT, ReadableColor.background(song ?: 0xFF4A4946.toInt()), 0.62)
        fun lifted(amount: Double) = Color(ReadableColor.mix(base, WHITE, amount))
        old.copy(
            surface = Color(base), surfaceContainer = Color(base), surfaceContainerHigh = lifted(0.10), surfaceContainerHighest = lifted(0.14), surfaceVariant = lifted(0.12),
            onSurface = Ink, onSurfaceVariant = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA),
            // Vurgu: şarkının renginin beyaza yakın hali, koyu zeminde okunur.
            primary = Color(ReadableColor.mix(song ?: WHITE, WHITE, 0.72)), onPrimary = Color(base),
            secondaryContainer = lifted(0.18), onSecondaryContainer = Ink,
        ).let { if (glass) it.copy(surfaceContainerHighest = Ink.copy(alpha = 0.18f), secondaryContainer = Ink.copy(alpha = 0.18f), primary = Ink) else it }
    }
    MaterialTheme(colors, if (Motion.enabled) MotionScheme.expressive() else MotionScheme.standard(), MaterialTheme.shapes, MaterialTheme.typography) { content() }
}

/**
 * Alttan yaylanarak çıkan panel, çalan şarkının renginde. İçeriği arkasından gelir. İçeriği kadar yer kaplar; yarım
 * açılıp sonra yer değiştirmez.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SongSheet(onDismiss: () -> Unit, gesturesEnabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    WithSongColors {
        // Açıldığı yan, açıkken değişmesin.
        SinkBehind()
        val fold = LocalFold.current
        // Telefon panel açıkken katlanırsa yarım kalmasın.
        val side = remember(fold.side == null) { fold.side }
        val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.let { it.width.toDp() to it.height.toDp() } }
        val half = (screen.first - maxOf(fold.tabs, -fold.tabs)) / 2
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            modifier = if (side == null) Modifier else Modifier.offset(x = fold.tabs / 2 + if (side == Fold.Side.LEFT) -half / 2 else half / 2),
            sheetMaxWidth = if (side == null) BottomSheetDefaults.SheetMaxWidth else half - 16.dp,
            sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
            sheetGesturesEnabled = gesturesEnabled,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            // Arkadaki ekran bulanıklaşır, panel onun üstünde renkli camdır.
            containerColor = Skin.paint?.surfaceContainerLow ?: MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            contentColor = Ink,
            scrimColor = Color.Black.copy(alpha = if (Skin.flat) 0.5f else 0.24f),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Ink.copy(alpha = 0.4f)) },
        ) {
            val rise = remember { Animatable(0f) }
            LaunchedEffect(Unit) { rise.animateTo(1f, if (Motion.enabled) spring(dampingRatio = 0.8f, stiffness = 190f) else tween(150)) }
            Column(
                Modifier.then(if (fold.tabletop) Modifier.heightIn(max = screen.second / 2 - 56.dp) else Modifier).graphicsLayer {
                    alpha = rise.value.coerceIn(0f, 1f)
                    translationY = (1f - rise.value) * 56.dp.toPx()
                },
                content = content,
            )
        }
    }
}
