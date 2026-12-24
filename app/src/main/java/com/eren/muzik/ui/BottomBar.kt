package com.eren.muzik.ui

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
    DOWNLOADS(R.string.tab_downloads, R.drawable.ic_download),
}

private val RowHeight = 58.dp

/** Alt çubuğun zemini: gezinmenin ortasında dolu, yukarı doğru eriyip listeye karışır. Çizgi görünmez. */
@Composable
internal fun Modifier.bottomFade(): Modifier {
    val color = MaterialTheme.colorScheme.background
    val inset = WindowInsets.navigationBars
    return drawBehind {
        val solid = size.height - inset.getBottom(this) - RowHeight.toPx() / 2
        val top = -28.dp.toPx()
        val stops = Array(9) { step -> (step / 8f).let { t -> t to color.copy(alpha = t * t * (3 - 2 * t)) } }
        drawRect(Brush.verticalGradient(*stops, startY = top, endY = solid), Offset(0f, top), Size(size.width, size.height - top))
    }
}

/** Dört sekme. Seçilenin arkasındaki hap sekmeden sekmeye kayar ve çalan şarkının rengini alır. */
@Composable
internal fun NavigationRow(selected: Tab, accent: Color, modifier: Modifier, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val place by animateFloatAsState(selected.ordinal.toFloat(), Motion.defaultSpatial(), label = "seçili sekme")
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().height(RowHeight).drawBehind {
            val cell = size.width / Tab.entries.size
            val pill = Size(64.dp.toPx(), 38.dp.toPx())
            val at = Offset(cell * (place + 0.5f) - pill.width / 2, (size.height - pill.height) / 2)
            drawRoundRect(accent, at, pill, CornerRadius(pill.height / 2))
            drawRoundRect(Color.White.copy(alpha = 0.10f), at, pill, CornerRadius(pill.height / 2))
        },
    ) {
        Tab.entries.forEach { tab ->
            val tint by animateColorAsState(if (tab == selected) Color.White else colors.onSurfaceVariant, Motion.defaultEffects(), label = "sekme rengi")
            val scale by animateFloatAsState(if (tab == selected) 1.08f else 1f, Motion.fastSpatial(), label = "sekme boyu")
            Box(
                Modifier.weight(1f).height(RowHeight).selectable(tab == selected, interactionSource = null, indication = null, role = Role.Tab) { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(tab.icon), stringResource(tab.label), Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, tint = tint)
            }
        }
    }
}
