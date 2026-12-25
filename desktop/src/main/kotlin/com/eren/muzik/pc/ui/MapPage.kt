package com.eren.muzik.pc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.theme.ReadableColor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Haritadaki yer; bir karenin eni 1'dir. */
class Spot(val song: SongListItem, val x: Float, val y: Float)

object SongMap {
    /**
     * Sakin şarkılar solda, hareketliler sağda ([tempo], dakikadaki vuruş); çok dinlenenler yukarıda, hiç çalınmayanlar
     * aşağıda. Temposu ölçülmemiş olan ortadadır. Aynı sanatçının şarkıları birbirine çekilir. Kimse üst üste binmez:
     * dolu yere düşen, en yakın boş kareye yerleşir. Aynı kitaplık hep aynı haritayı verir.
     */
    fun of(songs: List<SongListItem>, tempo: Map<Long, Int>): List<Spot> {
        if (songs.isEmpty()) return emptyList()
        val side = kotlin.math.ceil(kotlin.math.sqrt(songs.size * 1.7)).toInt().coerceAtLeast(4)
        val most = ln(1.0 + songs.maxOf { it.playCount })
        val ranked = songs.mapNotNull { tempo[it.id] }.sorted()
        fun wish(song: SongListItem): Pair<Double, Double> {
            // Tempo sırasına göre: birkaç uç değer herkesi ortaya sıkıştırmasın.
            val x = tempo[song.id]?.let { ranked.binarySearch(it).let { at -> if (at < 0) -at - 1 else at }.toDouble() / ranked.size.coerceAtLeast(1) } ?: 0.5
            val heard = if (most == 0.0) 0.5 else ln(1.0 + song.playCount) / most
            return x to 1 - heard
        }
        val wishes = songs.associate { it.id to wish(it) }
        val homes = songs.filter { it.artist != null }.groupBy { it.artist }.mapValues { (_, own) -> own.map { wishes.getValue(it.id) }.let { list -> list.sumOf { it.first } / list.size to list.sumOf { it.second } / list.size } }
        val taken = HashSet<Long>()
        fun code(x: Int, y: Int) = (x.toLong() shl 32) xor (y.toLong() and 0xFFFFFFFFL)
        return songs.sortedByDescending { it.playCount }.map { song ->
            val (wx, wy) = wishes.getValue(song.id)
            val home = homes[song.artist] ?: (wx to wy)
            // Aynı istekte olanlar aynı sütuna dizilmesin diye kimlikten gelen küçük sapma.
            val shake = ((song.id * 2_654_435_761L) ushr 7 and 0xFFFF) / 65_535.0 - 0.5
            val shook = ((song.id * 40_503L) ushr 3 and 0xFFFF) / 65_535.0 - 0.5
            val px = (wx * 0.55 + home.first * 0.45 + shake * 0.14) * side
            val py = (wy * 0.55 + home.second * 0.45 + shook * 0.14) * side * 0.62
            val cx = px.roundToInt()
            val cy = py.roundToInt()
            var best: Pair<Int, Int>? = null
            var near = Double.MAX_VALUE
            var ring = 0
            while (best == null || ring <= near + 1) {
                for (dx in -ring..ring) for (dy in -ring..ring) {
                    if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != ring || code(cx + dx, cy + dy) in taken) continue
                    val away = hypot(cx + dx - px, cy + dy - py)
                    if (away < near) {
                        near = away
                        best = cx + dx to cy + dy
                    }
                }
                ring++
            }
            taken += code(best.first, best.second)
            Spot(song, best.first.toFloat(), best.second.toFloat())
        }
    }
}

/** Kitaplığın haritası: sürüklenir, yakınlaşır; tıklanan yerden başlayıp yakındakilerle sürer. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MapPage() {
    val shell = LocalShell.current
    val app = shell.app
    val songs by remember { app.library.songs("") }.collectAsState(emptyList())
    val tempo by remember(songs.size) { app.songDao.shapes(songs.map { it.id }.take(20_000)).map { rows -> rows.mapNotNull { row -> row.shape()?.bpm?.let { row.songId to it } }.toMap() } }.collectAsState(emptyMap())
    val spots by produceState(emptyList<Spot>(), songs, tempo) { value = withContext(Dispatchers.Default) { SongMap.of(songs.filter { !it.missing }, tempo) } }
    val counts by app.soundScan.counts.collectAsState(null)
    val measuring by app.soundScan.running.collectAsState()
    if (songs.isEmpty()) return Blank(stringResource(R.string.pc_empty_title), stringResource(R.string.pc_empty_text)) { ChooseFolder() }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val left = spots.minOfOrNull { it.x } ?: 0f
        val right = (spots.maxOfOrNull { it.x } ?: 0f) + 1
        val top = spots.minOfOrNull { it.y } ?: 0f
        val bottom = (spots.maxOfOrNull { it.y } ?: 0f) + 1
        val margin = 120f
        val fit = minOf((width - margin * 2) / (right - left), (height - margin * 2 - 60) / (bottom - top)).coerceIn(4f, 220f)
        // Bir karenin boyu ve haritanın kayması.
        var cell by remember(spots.isEmpty()) { mutableFloatStateOf(fit) }
        var pan by remember(spots.isEmpty()) { mutableStateOf(Offset((width - (right + left) * fit) / 2, (height - 60 - (bottom + top) * fit) / 2)) }
        val latest by rememberUpdatedState(spots)
        val appear = remember(spots.isEmpty()) { Animatable(0f) }
        androidx.compose.runtime.LaunchedEffect(spots.isEmpty()) { if (spots.isNotEmpty()) appear.animateTo(1f, tween(900)) }
        fun zoom(at: Offset, by: Float) {
            val next = (cell * by).coerceIn(minOf(fit * 0.7f, 26f), 260f)
            pan = at - (at - pan) * (next / cell)
            cell = next
        }
        val seen by remember { derivedStateOf {
            latest.filter { spot -> val x = pan.x + spot.x * cell; val y = pan.y + spot.y * cell; x > -cell && y > -cell && x < width && y < height }
        } }
        Box(
            Modifier.fillMaxSize().drawBehind {
                // Bölgelerin ışığı, içindeki kapakların renginden.
                latest.groupBy { ((it.x - left) / (right - left) * 4).toInt() to ((it.y - top) / (bottom - top) * 3).toInt() }.forEach { (_, group) ->
                    val color = group.mapNotNull { it.song.coverColor }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return@forEach
                    val center = Offset(pan.x + (group.map { it.x }.average().toFloat() + 0.5f) * cell, pan.y + (group.map { it.y }.average().toFloat() + 0.5f) * cell)
                    val reach = (right - left) * cell * 0.3f
                    drawRect(Brush.radialGradient(0f to Color(ReadableColor.background(color)).copy(alpha = 0.55f), 1f to Color.Transparent, center = center, radius = reach.coerceAtLeast(1f)), center - Offset(reach, reach), Size(reach * 2, reach * 2))
                }
            }.onPointerEvent(PointerEventType.Scroll) { event -> event.changes.first().let { zoom(it.position, 1.16f.pow(-it.scrollDelta.y)) } }
                .pointerInput(Unit) { detectDragGestures { change, by -> change.consume(); pan += by } }
                .pointerInput(Unit) {
                    detectTapGestures { at ->
                        val x = (at.x - pan.x) / cell
                        val y = (at.y - pan.y) / cell
                        // Dokunulan kapak, sonra ona en yakın olanlar.
                        val near = latest.sortedBy { hypot(it.x + 0.5f - x, it.y + 0.5f - y) }.take(60).map { it.song }
                        near.firstOrNull()?.let { shell.play(near, it, PlayContext("map")) }
                    }
                },
        ) {
            val now = LocalPlaying.current.songId
            val size = cell
            seen.take(900).forEach { spot ->
                key(spot.song.id) {
                    val on = spot.song.id == now
                    val lift = if (on) 1.28f else 1f
                    Box(
                        Modifier.offset { IntOffset((pan.x + spot.x * cell).roundToInt(), (pan.y + spot.y * cell).roundToInt()) }.size((size / androidx.compose.ui.platform.LocalDensity.current.density).dp).graphicsLayer {
                            val part = appear.value
                            scaleX = lift * (0.86f - 0.3f * (1 - part))
                            scaleY = scaleX
                            alpha = part
                        }.then(if (on) Modifier.background(Color.White, RoundedCornerShape(26)).padding((size * 0.05f / androidx.compose.ui.platform.LocalDensity.current.density).dp) else Modifier),
                    ) {
                        // Uzaktan resim yerine renk yeter; yüzlerce kapak birden okunmaz.
                        if (size < 22f) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(26)).background(Color(spot.song.coverColor ?: 0xFF3A3A40.toInt())))
                        else Cover(spot.song.coverKey, spot.song.coverColor, Modifier.fillMaxSize(), shape = RoundedCornerShape(26))
                    }
                }
            }
            if (cell > 110f) seen.take(80).forEach { spot ->
                Text(
                    spot.song.title, Modifier.offset { IntOffset((pan.x + spot.x * cell + cell * 0.08f).roundToInt(), (pan.y + (spot.y + 0.76f) * cell).roundToInt()) }.size((cell * 0.84f / androidx.compose.ui.platform.LocalDensity.current.density).dp, 22.dp),
                    style = MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 10f)), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val edge = MaterialTheme.typography.headlineSmall
        Text(stringResource(R.string.pc_map_calm), Modifier.align(Alignment.CenterStart).padding(22.dp), Color.White.copy(alpha = 0.8f), style = edge)
        Text(stringResource(R.string.pc_map_lively), Modifier.align(Alignment.CenterEnd).padding(22.dp), Color.White.copy(alpha = 0.8f), style = edge)
        Text(stringResource(R.string.pc_map_loved), Modifier.align(Alignment.TopCenter).padding(18.dp), Color.White.copy(alpha = 0.8f), style = edge)
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = BarHeight + 26.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Text(stringResource(R.string.pc_map_unheard), color = Color.White.copy(alpha = 0.8f), style = edge)
            Row(Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF1C1C1F).copy(alpha = 0.92f)).padding(18.dp, 6.dp, 8.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val count = counts
                val left2 = count != null && count.done < count.total
                Text(if (measuring && count != null) stringResource(R.string.pc_map_measuring, count.done, count.total) else stringResource(R.string.pc_map_note), color = Quiet, style = MaterialTheme.typography.bodySmall)
                if (left2) SideButton(stringResource(if (measuring) R.string.level_stop else R.string.pc_map_measure)) { app.soundScan.toggle() }
                IconAction(R.drawable.ic_remove, stringResource(R.string.pc_zoom_out), { zoom(Offset(width / 2, height / 2), 0.75f) }, size = 34.dp, iconSize = 17.dp)
                IconAction(R.drawable.ic_add, stringResource(R.string.pc_zoom_in), { zoom(Offset(width / 2, height / 2), 1.33f) }, size = 34.dp, iconSize = 17.dp)
                IconAction(R.drawable.ic_grid, stringResource(R.string.pc_map_reset), { scope.launch { cell = fit; pan = Offset((width - (right + left) * fit) / 2, (height - 60 - (bottom + top) * fit) / 2) } }, size = 34.dp, iconSize = 17.dp)
            }
        }
    }
}
