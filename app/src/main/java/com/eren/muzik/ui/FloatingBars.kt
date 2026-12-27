package com.eren.muzik.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.R
import com.eren.muzik.ui.components.snowy
import com.eren.muzik.ui.components.LocalSnow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.fillMaxHeight
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.Liquid
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import com.eren.muzik.ui.components.rememberHaze
import com.eren.muzik.ui.components.Backdrop
import com.eren.muzik.ui.player.MiniMargin
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.components.GlassInk
import com.eren.muzik.ui.components.rememberGlass
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.PlayerSheetState

/**
 * Alttaki mini oynatıcı ve gezinme: aynı ende iki hap. Gezinme tek parçadır: DJ, üç sekme ve artı. Artının dokunuşunu ve
 * açılan seçeneklerini [com.eren.muzik.ui.home.QuickActions] taşır: açılınca bulanık ekranın üstünde kalmalı.
 */
@Composable
internal fun FloatingBars(
    song: PlayableSong?,
    tab: Tab,
    accent: () -> Color,
    /** Mini oynatıcının içinde akan, sözlerin zeminindeki sıvı: kapağın renkleri, saati ve vuruşu. */
    colors: List<State<Color>>,
    clock: State<Float>,
    beat: BeatFlow,
    sheet: PlayerSheetState,
    /** Çubukların altından geçen sayfa. */
    backdrop: Backdrop?,
    onTab: (Tab) -> Unit,
    /** DJ sayfasında ve ayarlarda null: hücre yerinde durur, sönüktür. */
    onDj: (() -> Unit)?,
    /** DJ çalıyor: çubuğun sol ucundan şarkının renkleri yayılır. */
    djOn: Boolean,
    /** DJ sayfası açık. */
    djHere: Boolean,
    mini: @Composable (Modifier) -> Unit,
) {
    val snow = LocalSnow.current
    var miniHeight by remember { mutableFloatStateOf(0f) }
    val miniGlass = rememberGlass(backdrop = backdrop)
    val navGlass = rememberGlass(backdrop = backdrop)
    val liquid = remember { Liquid() }
    val djLiquid = remember { Liquid() }
    val djLight by animateFloatAsState(if (djOn) 1f else 0f, tween(900), label = "dj ışığı")
    val haze = rememberHaze(20.dp, toBottom = true, backdrop)
    val night = MaterialTheme.colorScheme.background
    val inset = WindowInsets.navigationBars
    Column(
        Modifier.fillMaxWidth().onGloballyPositioned {
            val at = it.positionInRoot()
            miniGlass.root = at
            navGlass.root = at
            haze.root = at
        }.drawBehind {
            // Çubukların arkası aşağı doğru aşama aşama erir.
            val top = -44.dp.toPx()
            haze.draw(this, Rect(0f, top, size.width, size.height))
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to night.copy(alpha = 0.30f), 1f to night.copy(alpha = 0.80f), startY = top, endY = size.height), Offset(0f, top), Size(size.width, size.height - top))
            if (song != null && !sheet.visible && miniHeight > 0f) {
                val at = Rect(MiniMargin.toPx(), 0f, size.width - MiniMargin.toPx(), miniHeight)
                miniGlass.draw(this, at, miniHeight / 2, GlassInk.copy(alpha = 0.34f))
                // Kapağın renkleri soldan akar, yarıda eriyip bulanık cama döner.
                liquid.draw(this, at, miniHeight / 2, colors, clock.value, beat, alpha = 0.92f, melts = true)
            }
            // Oynatıcı yükselirken gezinme aşağı çekilir.
            val away = sheet.progress
            val high = NavHeight.toPx()
            val left = MiniMargin.toPx()
            val y = size.height - inset.getBottom(this) - NavLift.toPx() - high + away * high
            val nav = Rect(left, y, size.width - left, y + high)
            val shown = 1f - segment(away, 0f, 0.4f)
            navGlass.draw(this, nav, high / 2, GlassInk, shown)
            // DJ çalarken renkler onun köşesinden doğar, sağa doğru eriyip cama döner.
            if (djLight > 0f && shown > 0f) djLiquid.draw(this, nav, high / 2, colors, clock.value, beat, alpha = 0.95f * djLight * shown, melts = true)
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        mini(Modifier.onGloballyPositioned { miniHeight = it.size.height.toFloat() })
        NavigationPill(
            tab, accent, onDj, djHere,
            Modifier.padding(top = 8.dp).navigationBarsPadding().padding(MiniMargin, 0.dp, MiniMargin, NavLift).graphicsLayer {
                translationY = sheet.progress * size.height
                alpha = 1f - segment(sheet.progress, 0f, 0.4f)
            }.snowy(11, NavHeight / 2),
            { snow?.shake(11); onTab(it) },
        )
    }
}

/** Beş eş hücre: DJ, üç sekme, artı. Seçili sekmenin arkasındaki hap kayar ve çalan şarkının rengini alır. */
@Composable
private fun NavigationPill(selected: Tab, accent: () -> Color, onDj: (() -> Unit)?, djHere: Boolean, modifier: Modifier, onSelect: (Tab) -> Unit) {
    val place by animateFloatAsState(Tab.shown.indexOf(selected).coerceAtLeast(0).toFloat(), Motion.defaultSpatial(), label = "seçili sekme")
    val haptics = rememberHaptics()
    Row(
        modifier.fillMaxWidth().height(NavHeight).padding(horizontal = NavEdge).drawBehind {
            val cell = size.width / NavCells
            // Çubuğun yuvarlağıyla eş merkezli: her yandan aynı boşluk.
            val pill = Size(cell, size.height - 2 * NavEdge.toPx())
            val at = Offset(cell * (1 + place), NavEdge.toPx())
            val round = CornerRadius(pill.height / 2)
            drawRoundRect(accent(), at, pill, round)
            drawRoundRect(Color.White.copy(alpha = 0.10f), at, pill, round)
        }.selectableGroup(),
    ) {
        val dj = stringResource(R.string.dj)
        val source = remember { MutableInteractionSource() }
        Box(
            Modifier.weight(1f).fillMaxHeight().pressScale(source, 0.92f).clickable(source, null, onDj != null, role = Role.Button) { haptics.click(); onDj?.invoke() }.semantics { contentDescription = dj },
            Alignment.Center,
        ) { Text(dj, Modifier.clearAndSetSemantics { }, Color.White.copy(alpha = if (onDj != null || djHere) 1f else 0.35f), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp)) }
        Tab.shown.forEach { tab ->
            val on = tab == selected
            val tint by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.78f), Motion.defaultEffects(), label = "sekme rengi")
            val scale by animateFloatAsState(if (on) 1.06f else 1f, Motion.fastSpatial(), label = "sekme boyu")
            val name = stringResource(tab.label)
            Box(Modifier.weight(1f).fillMaxHeight().selectable(on, null, null, role = Role.Tab) { onSelect(tab) }.semantics { contentDescription = name }, Alignment.Center) {
                Icon(painterResource(tab.icon), null, Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, tint = tint)
            }
        }
        // Yalnız görüntüsü; dokunuşu üstündeki hızlı düğmede.
        Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(28.dp), tint = Color.White.copy(alpha = 0.78f)) }
    }
}

internal val NavEdge = 6.dp
internal const val NavCells = 5
internal val NavHeight = 58.dp

/** Gezinmenin ekranın altındaki çizgiden yüksekliği. */
internal val NavLift = 8.dp
