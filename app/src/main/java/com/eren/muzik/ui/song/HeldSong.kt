package com.eren.muzik.ui.song

import com.eren.muzik.ui.theme.Ink
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.SinkBehind
import com.eren.muzik.ui.components.glass
import com.eren.muzik.ui.components.groupShape
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Basılı tutulan şarkı ve satırının ekrandaki yeri. */
data class Held(val target: SongMenuTarget, val row: Rect)

/**
 * Şarkıya basılı tutunca: ekranın gerisi bulanıklaşır, tutulan satır net kalıp öne çıkar, sık kullanılanlar altında
 * açılır. Satır ekranın altındaysa menü sığsın diye ikisi birlikte yukarı kayar. Bütün seçenekler [onAll] ile.
 */
@Composable
fun HeldSong(held: Held, lines: List<SheetLine>, onAll: () -> Unit, onDismiss: () -> Unit) {
    SinkBehind()
    val rise = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Kapanırken gelen ikinci dokunuş seçileni iptal etmesin, bir işi iki kez de yapmasın.
    var closing by remember { mutableStateOf(false) }
    fun close(then: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            rise.animateTo(0f, Motion.defaultEffects())
            onDismiss()
            then()
        }
    }
    LaunchedEffect(Unit) { rise.animateTo(1f, Motion.defaultSpatial()) }
    BackHandler { close() }
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    val song: SongListItem = held.target.song
    val all = lines + SheetLine(R.drawable.ic_more, stringResource(R.string.all_options)) { onAll() }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = (rise.value * 3f).coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.28f)).pointerInput(Unit) { detectTapGestures { close() } }) {
        val menu = with(density) { (all.size * 54 + 28).dp.toPx() }
        val screen = constraints.maxHeight.toFloat()
        val top = held.row.top.coerceIn(bars.getTop(density) + 8f, (screen - bars.getBottom(density) - menu - held.row.height - with(density) { 24.dp.toPx() }).coerceAtLeast(bars.getTop(density) + 8f))
        val width = with(density) { held.row.width.toDp() }
        Column(
            Modifier.offset { IntOffset(held.row.left.roundToInt(), lerp(held.row.top, top, rise.value).roundToInt()) }.width(width).padding(horizontal = 8.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().graphicsLayer { lerp(0.97f, 1f, rise.value).let { scaleX = it; scaleY = it } }.clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).heightIn(min = 68.dp).padding(9.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Cover(song.coverKey, song.coverColor, Modifier.size(50.dp), shape = RoundedCornerShape(17.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, color = Ink, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist ?: stringResource(R.string.unknown_artist), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(
                Modifier.width(264.dp).graphicsLayer {
                    transformOrigin = TransformOrigin(0.1f, 0f)
                    lerp(0.4f, 1f, rise.value).let { scaleX = it; scaleY = it }
                }.glass(30.dp).padding(8.dp),
                Arrangement.spacedBy(2.dp),
            ) {
                all.forEachIndexed { i, line ->
                    Row(
                        Modifier.fillMaxWidth().clip(groupShape(i, all.size)).background(Ink.copy(alpha = 0.10f)).clickable(line.enabled, role = Role.Button) { close(line.onClick) }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                    ) {
                        val ink = Ink.copy(alpha = if (line.enabled) 1f else 0.5f)
                        Icon(painterResource(line.icon), null, Modifier.size(22.dp), tint = ink)
                        Text(line.text, color = ink, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}
