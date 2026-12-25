package com.eren.muzik.pc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.listMesh
import com.eren.muzik.ui.components.rememberListColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Albümler perspektifle sıralı; ortadaki tam karşıda, altında şarkıları. Oklar, tekerlek ve sürükleme kaydırır. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FlowPage() {
    val shell = LocalShell.current
    val app = shell.app
    val albums by app.collections.albums.collectAsState(emptyList())
    if (albums.isEmpty()) return Blank(stringResource(R.string.pc_empty_title), stringResource(R.string.pc_empty_text)) { ChooseFolder() }
    val fresh = remember { shell.flowAt < 0 }
    val place = remember { Animatable((if (fresh) albums.size / 2 else shell.flowAt).coerceIn(0, albums.lastIndex).toFloat()) }
    // İlk açılışta çalan albüm öne gelir.
    LaunchedEffect(Unit) {
        val now = app.player.state.value.current?.takeIf { fresh } ?: return@LaunchedEffect
        val at = app.library.song(now.songId).first()?.albumId?.toString().let { id -> albums.indexOfFirst { it.id == id } }
        if (at >= 0) place.snapTo(at.toFloat())
    }
    val scope = rememberCoroutineScope()
    val center by remember(albums) { derivedStateOf { place.value.roundToInt().coerceIn(0, albums.lastIndex) } }
    val album = albums[center]
    LaunchedEffect(center) { shell.flowAt = center }
    fun go(to: Int) = scope.launch { place.animateTo(to.coerceIn(0, albums.lastIndex).toFloat(), spring(0.86f, 220f)) }
    val songs by remember(album.id) { app.collections.songs(CollectionType.ALBUM, album.id) }.collectAsState(emptyList())
    val covers = LocalCovers.current
    val colors = rememberListColors(remember(album.coverKey) { listOfNotNull(album.coverKey?.let(covers.small)) })
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val from = PlayContext("album", album.id)
    Column(
        Modifier.fillMaxSize().listMesh(colors).focusRequester(focus).onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || event.isCtrlPressed) return@onKeyEvent false
            when (event.key) {
                Key.DirectionRight -> go(place.targetValue.roundToInt() + 1)
                Key.DirectionLeft -> go(place.targetValue.roundToInt() - 1)
                Key.Enter -> shell.playAll(CollectionType.ALBUM, album.id)
                else -> return@onKeyEvent false
            }
            true
        }.focusable(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1.15f).onPointerEvent(PointerEventType.Scroll) { event ->
                val by = event.changes.first().scrollDelta.let { if (abs(it.x) > abs(it.y)) it.x else it.y }
                if (abs(by) > 0.1f) go(place.targetValue.roundToInt() + by.sign.toInt())
            }.pointerInput(albums) {
                detectHorizontalDragGestures(onDragEnd = { go(place.value.roundToInt()) }, onDragCancel = { go(place.value.roundToInt()) }) { change, by ->
                    change.consume()
                    scope.launch { place.snapTo((place.value - by / (size.height * 0.42f)).coerceIn(-0.4f, albums.lastIndex + 0.4f)) }
                }
            },
            Alignment.Center,
        ) {
            val side = minOf(maxHeight * 0.74f, 380.dp)
            val gap = side * 0.46f
            for (i in (center - 6).coerceAtLeast(0)..(center + 6).coerceAtMost(albums.lastIndex)) key(albums[i].id) {
                val row = albums[i]
                Box(
                    Modifier.zIndex(-abs(i - place.value)).graphicsLayer {
                        val away = i - place.value
                        val turn = away.coerceIn(-1f, 1f)
                        translationX = (away * gap.toPx() + turn * side.toPx() * 0.36f)
                        rotationY = -turn * 52f
                        cameraDistance = 14f * density
                        val size = 1f - 0.2f * abs(turn)
                        scaleX = size
                        scaleY = size
                    }.size(side).clip(RoundedCornerShape(22.dp)).drawWithContent {
                        drawContent()
                        drawRect(Color.Black, alpha = (abs(i - place.value) * 0.16f).coerceIn(0f, 0.7f))
                    }.clickable(null, null, role = Role.Button) { if (i == center) shell.playAll(CollectionType.ALBUM, row.id) else go(i) },
                ) { Cover(row.coverKey, row.coverColor, Modifier.fillMaxSize(), large = i == center, shape = RoundedCornerShape(22.dp), crop = true) }
            }
        }
        Text(album.title, Modifier.padding(horizontal = 40.dp), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(album.subtitle, pluralStringResource(R.plurals.song_count, album.count, album.count)).joinToString(" · "), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            MainButton(stringResource(R.string.play), R.drawable.ic_play, songs.isNotEmpty()) { app.player.playInOrder(songs.map { it.id }, from) }
            SideButton(stringResource(R.string.play_shuffled), R.drawable.ic_shuffle) { app.player.shuffleAll(songs.map { it.id }, from) }
            IconAction(R.drawable.ic_queue_add, stringResource(R.string.queue_all), { shell.queue(songs.map { it.id }) })
        }
        LazyColumn(Modifier.widthIn(max = 860.dp).fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = HazeHeight + 6.dp)) {
            itemsIndexed(songs, key = { _, song -> song.id }) { i, song -> SongLine(song, i + 1, compact = true) { shell.play(songs, song, from) } }
        }
    }
}
