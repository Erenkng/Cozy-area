package com.eren.muzik.ui

import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.Liquid
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import com.eren.muzik.ui.components.rememberHaze
import com.eren.muzik.ui.components.Backdrop
import com.eren.muzik.ui.player.MiniMargin
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.GlassInk
import com.eren.muzik.ui.components.rememberGlass
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.MiniCoverLeft
import com.eren.muzik.ui.player.PlayerSheetState

/** Sayfa aşağı kaydırılınca alt çubuk küçülür, yukarı kaydırılınca geri gelir. */
@Stable
internal class BarScroll(private val shrinkPx: Float) : NestedScrollConnection {
    var compact by mutableStateOf(false)
    private var sum = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val moved = consumed.y
        if (moved == 0f) return Offset.Zero
        // Yön değişince sayaç baştan başlar; parmağın titremesi çubuğu oynatmasın.
        if (moved * sum < 0) sum = 0f
        sum += moved
        if (sum < -shrinkPx) compact = true else if (sum > shrinkPx * 0.5f) compact = false
        return Offset.Zero
    }
}

/**
 * Alttaki mini oynatıcı ve gezinme. Kaydırınca ikisi de küçülür: gezinme solda yüzen cam bir hapa, mini oynatıcı sağda
 * yalnız kapağını gösteren bir düğmeye iner. Kapladıkları yer değişmez, liste zıplamaz.
 */
@Composable
internal fun FloatingBars(
    compact: Boolean,
    song: PlayableSong?,
    tab: Tab,
    accent: Color,
    /** Mini oynatıcının içinde akan, sözlerin zeminindeki sıvı: kapağın renkleri, saati ve vuruşu. */
    colors: List<State<Color>>,
    clock: State<Float>,
    beat: BeatFlow,
    sheet: PlayerSheetState,
    /** Çubukların altından geçen sayfa. */
    backdrop: Backdrop?,
    onTab: (Tab) -> Unit,
    onOpen: () -> Unit,
    mini: @Composable (Modifier) -> Unit,
    navigation: @Composable () -> Unit,
) {
    val amount = animateFloatAsState(if (compact) 1f else 0f, Motion.defaultSpatial(), label = "alt çubuk")
    val whole by remember { derivedStateOf { amount.value < 0.98f } }
    val small by remember { derivedStateOf { amount.value > 0.02f } }
    var miniHeight by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val miniGlass = rememberGlass(backdrop = backdrop)
    val navGlass = rememberGlass(backdrop = backdrop)
    val liquid = remember { Liquid() }
    val haze = rememberHaze(20.dp, toBottom = true, backdrop)
    val night = MaterialTheme.colorScheme.background
    val inset = WindowInsets.navigationBars
    Box(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = height).onGloballyPositioned {
            val at = it.positionInRoot()
            miniGlass.root = at
            navGlass.root = at
            haze.root = at
        }.drawBehind {
            val t = amount.value.coerceIn(0f, 1f)
            val rest = 1f - sheet.progress
            // Gezinmenin arkası aşağı doğru aşama aşama erir; küçülünce geriye yalnız ince bir gölge kalır.
            val top = -44.dp.toPx()
            haze.draw(this, Rect(0f, top, size.width, size.height), 1f - t)
            val dark = 0.88f - 0.50f * t
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to night.copy(alpha = 0.38f * dark), 1f to night.copy(alpha = dark), startY = top, endY = size.height), Offset(0f, top), Size(size.width, size.height - top))
            val side = SMALL.toPx()
            val y = size.height - inset.getBottom(this) - LIFT.toPx() - side
            if (song != null && !sheet.visible && miniHeight > 0f) {
                val from = Rect(MiniMargin.toPx(), 0f, size.width - MiniMargin.toPx(), miniHeight)
                val to = Rect(size.width - EDGE.toPx() - side, y, size.width - EDGE.toPx(), y + side)
                fun mix(a: Float, b: Float) = a + (b - a) * amount.value
                val at = Rect(mix(from.left, to.left), mix(from.top, to.top), mix(from.right, to.right), mix(from.bottom, to.bottom))
                val corner = mix(from.height / 2, 22.dp.toPx())
                miniGlass.draw(this, at, corner, GlassInk.copy(alpha = 0.34f))
                // Sıvı camın içindedir: altından geçen kapaklar hafifçe sezilir.
                liquid.draw(this, at, corner, colors, clock.value, beat, alpha = 0.86f)
            }
            val wide = side * Tab.shown.size + 8.dp.toPx()
            // Hap sol alttan, gezinmenin yerinden açılır.
            navGlass.draw(this, Rect(EDGE.toPx(), y, EDGE.toPx() + wide * (0.7f + 0.3f * t), y + side), side / 2, GlassInk, segment(t, 0.25f, 0.9f) * rest)
        },
    ) {
        if (whole) Column(Modifier.fillMaxWidth().onGloballyPositioned { height = with(density) { it.size.height.toDp() } }.graphicsLayer { alpha = 1f - segment(amount.value, 0f, 0.45f) }) {
            mini(Modifier.onGloballyPositioned { miniHeight = it.size.height.toFloat() })
            navigation()
        }
        if (small) {
            Row(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = EDGE, bottom = LIFT).graphicsLayer { alpha = segment(amount.value, 0.45f, 1f) * (1f - sheet.progress) }.padding(horizontal = 4.dp)) {
                Tab.shown.forEach { item ->
                    val on = item == tab
                    val ground by animateColorAsState(if (on) accent else Color.Transparent, Motion.defaultEffects(), label = "sekme zemini")
                    val name = stringResource(item.label)
                    Box(Modifier.size(SMALL).selectable(on, null, null, role = Role.Tab) { onTab(item) }.semantics { contentDescription = name }, Alignment.Center) {
                        Box(Modifier.size(54.dp, 46.dp).clip(RoundedCornerShape(23.dp)).drawBehind { drawRect(ground) }, Alignment.Center) {
                            Icon(painterResource(item.icon), null, tint = if (on) Color.White else Color.White.copy(alpha = 0.8f))
                        }
                    }
                }
            }
            if (song != null) {
                val label = stringResource(R.string.open_player)
                Box(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = EDGE, bottom = LIFT).size(SMALL).clip(RoundedCornerShape(22.dp))
                        .onGloballyPositioned { sheet.smallCover = it.positionInRoot() + with(density) { Offset(8.dp.toPx(), 8.dp.toPx()) } }
                        .graphicsLayer { alpha = if (sheet.visible) 0f else segment(amount.value, 0.45f, 1f) }
                        .clickable(onClickLabel = label, role = Role.Button) {
                            sheet.leaveFromSmall(with(density) { MiniCoverLeft.toPx() })
                            onOpen()
                        }.semantics { contentDescription = "${song.title}, ${song.artist.orEmpty()}" },
                    Alignment.Center,
                ) { Cover(song.coverKey, song.coverColor, Modifier.size(46.dp), shape = RoundedCornerShape(15.dp)) }
            }
        }
    }
}

private val SMALL = 62.dp
private val EDGE = 18.dp
private val LIFT = 12.dp
