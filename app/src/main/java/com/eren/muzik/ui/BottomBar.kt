package com.eren.muzik.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.eren.muzik.data.NavLabels
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion

internal enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME(R.string.tab_home, R.drawable.ic_home),
    SEARCH(R.string.tab_search, R.drawable.ic_search),
    LIBRARY(R.string.tab_library, R.drawable.ic_library),

    /** Artık çubukta değil, Kitaplık'ta. Güncellemeden önceki ekranın kaydı okunabilsin diye adı duruyor. */
    DOWNLOADS(R.string.tab_downloads, R.drawable.ic_download);

    companion object {
        val shown = listOf(HOME, SEARCH, LIBRARY)
    }
}

private fun rowHeight(labels: NavLabels) = if (labels == NavLabels.NEVER) 56.dp else 66.dp

/** Alt çubuğun zemini: gezinmenin ortasında dolu, yukarı doğru eriyip listeye karışır. Çizgi görünmez. */
@Composable
internal fun Modifier.bottomFade(labels: NavLabels): Modifier {
    val color = MaterialTheme.colorScheme.background
    val inset = WindowInsets.navigationBars
    return drawBehind {
        val solid = size.height - inset.getBottom(this) - rowHeight(labels).toPx() / 2
        val top = -28.dp.toPx()
        val stops = Array(9) { step -> (step / 8f).let { t -> t to color.copy(alpha = t * t * (3 - 2 * t)) } }
        drawRect(Brush.verticalGradient(*stops, startY = top, endY = solid), Offset(0f, top), Size(size.width, size.height - top))
    }
}

/** Üç sekme. Seçilenin arkasındaki hap sekmeden sekmeye kayar ve çalan şarkının rengini alır. */
@Composable
internal fun NavigationRow(selected: Tab, accent: Color, labels: NavLabels, modifier: Modifier, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val place by animateFloatAsState(selected.ordinal.toFloat(), Motion.defaultSpatial(), label = "seçili sekme")
    val height = rowHeight(labels)
    // Yazı varken simge yukarıda durur; hap yalnız simgeyi sarar.
    val iconRow = if (labels == NavLabels.NEVER) height else 42.dp
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().height(height).drawBehind {
            val cell = size.width / Tab.shown.size
            val pill = Size(60.dp.toPx(), 34.dp.toPx())
            val at = Offset(cell * (place + 0.5f) - pill.width / 2, (iconRow.toPx() - pill.height) / 2)
            drawRoundRect(accent, at, pill, CornerRadius(pill.height / 2))
            drawRoundRect(Color.White.copy(alpha = 0.10f), at, pill, CornerRadius(pill.height / 2))
        },
    ) {
        Tab.shown.forEach { tab ->
            val isOn = tab == selected
            val tint by animateColorAsState(if (isOn) Color.White else colors.onSurfaceVariant, Motion.defaultEffects(), label = "sekme rengi")
            val scale by animateFloatAsState(if (isOn) 1.06f else 1f, Motion.fastSpatial(), label = "sekme boyu")
            val shown by animateFloatAsState(if (labels == NavLabels.ALWAYS || isOn) 1f else 0f, Motion.defaultEffects(), label = "sekme adı")
            val name = stringResource(tab.label)
            Column(
                Modifier.weight(1f).height(height).selectable(isOn, interactionSource = null, indication = null, role = Role.Tab) { onSelect(tab) }
                    .semantics { contentDescription = name },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(iconRow), Alignment.Center) {
                    Icon(painterResource(tab.icon), null, Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, tint = tint)
                }
                if (labels != NavLabels.NEVER) {
                    Text(
                        name,
                        Modifier.clearAndSetSemantics {}.graphicsLayer { alpha = shown },
                        color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}
