package com.eren.muzik.pc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayingBars
import kotlin.math.roundToInt

/** Sağdaki sıra: tutup sürükleyince yeri değişir, çarpı çıkarır, tıklayınca oradan çalar. */
@Composable
fun QueuePanel(modifier: Modifier = Modifier) {
    val shell = LocalShell.current
    val player = shell.app.player
    val state by player.state.collectAsState()
    val songs by produceState(emptyMap<Long, PlayableSong>(), state.items.map { it.songId }.toSet()) { value = shell.app.library.playable(state.items.map { it.songId }.distinct()).associateBy { it.id } }
    val list = rememberLazyListState((state.currentIndex - 1).coerceAtLeast(0))
    LaunchedEffect(state.current?.id) { if (state.currentIndex >= 0) list.animateScrollToItem((state.currentIndex - 1).coerceAtLeast(0)) }
    var held by remember { mutableStateOf<Long?>(null) }
    var moved by remember { mutableFloatStateOf(0f) }
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(20.dp, 14.dp, 10.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.queue), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconAction(R.drawable.ic_close, stringResource(R.string.dismiss), { shell.queueOpen = false }, size = 34.dp, iconSize = 17.dp)
        }
        if (state.items.isEmpty()) Text(stringResource(R.string.queue_end), Modifier.padding(20.dp), Quiet, style = MaterialTheme.typography.bodyMedium)
        LazyColumn(Modifier.weight(1f), list, PaddingValues(8.dp, 0.dp, 8.dp, 12.dp)) {
            itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
                val song = songs[item.songId]
                QueueLine(
                    item, song, index == state.currentIndex, index < state.currentIndex,
                    Modifier.then(if (held == item.id) Modifier.zIndex(1f).graphicsLayer { translationY = moved } else Modifier.animateItem()),
                    onHold = { held = item.id; moved = 0f },
                    onMove = { moved += it },
                    onDrop = { height ->
                        val to = (index + (moved / height).roundToInt()).coerceIn(0, state.items.lastIndex)
                        held = null
                        if (to != index) player.moveInQueue(index, to)
                    },
                )
            }
        }
    }
}

@Composable
private fun QueueLine(item: QueueItem, song: PlayableSong?, current: Boolean, past: Boolean, modifier: Modifier, onHold: () -> Unit, onMove: (Float) -> Unit, onDrop: (Float) -> Unit) {
    val shell = LocalShell.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val hold by rememberUpdatedState(onHold)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (current) Color.White.copy(alpha = 0.10f) else if (hovered) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .hoverable(source).clickable(role = Role.Button) { shell.app.player.jumpTo(item.id) }.height(54.dp).padding(start = 8.dp).graphicsLayer { alpha = if (past) 0.5f else 1f },
        Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
    ) {
        Cover(song?.coverKey, song?.coverColor, Modifier.size(38.dp))
        Column(Modifier.weight(1f)) {
            Text(song?.title.orEmpty(), color = if (current) MaterialTheme.colorScheme.primary else Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song?.artist.orEmpty(), color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (current) PlayingBars(LocalPlaying.current.on, MaterialTheme.colorScheme.primary, Modifier.padding(end = 12.dp).size(16.dp), androidx.compose.ui.graphics.Color.Transparent)
        else if (hovered) {
            IconAction(R.drawable.ic_close, stringResource(R.string.remove_from_queue, song?.title.orEmpty()), { shell.app.player.removeFromQueue(item.id) }, size = 32.dp, iconSize = 15.dp)
        }
        if (hovered || current) Icon(
            painterResource(R.drawable.ic_drag), null,
            Modifier.padding(end = 10.dp).size(18.dp).pointerInput(item.id) { detectDragGestures({ hold() }, { drop(54.dp.toPx()) }, { drop(54.dp.toPx()) }) { change, by -> change.consume(); move(by.y) } }, Quiet,
        )
    }
}
