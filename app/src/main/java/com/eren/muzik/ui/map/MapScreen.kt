package com.eren.muzik.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.map.MapRoute
import com.eren.muzik.map.ReadyRoute
import com.eren.muzik.map.Spot
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.collection.NameDialog
import com.eren.muzik.ui.collection.durationText
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Haritanın yolu; "Şimdi çalıyor"un altında adı yazar. */
val MAP = PlayContext("map")

/** Ekranın ortasındaki dünya noktası ve bir birimin kaç piksel olduğu. */
private class Camera {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(0f)
    var size by mutableStateOf(Size.Zero)

    /** Üstte başlık, altta panel ve oynatıcı var; haritanın ortası boşta kalan yerin ortasıdır. */
    var low by mutableFloatStateOf(0f)
    var top by mutableFloatStateOf(0f)
    val middle: Offset get() = Offset(size.width / 2, top + free / 2)

    /** Başlıkla panelin arası. */
    val free: Float get() = (size.height - low - top).coerceAtLeast(1f)

    fun toScreen(sx: Float, sy: Float) = Offset(middle.x + (sx - x) * scale, middle.y - (sy - y) * scale)
    fun toWorld(at: Offset) = Spot(x + (at.x - middle.x) / scale, y - (at.y - middle.y) / scale)

    fun zoom(by: Float, around: Offset, range: ClosedFloatingPointRange<Float>) {
        val before = toWorld(around)
        scale = (scale * by).coerceIn(range)
        val after = toWorld(around)
        x += before.x - after.x
        y += before.y - after.y
    }
}

/** Kitaplığın gökyüzü: her şarkı bir yıldız. Dokununca çalar, çizilen yol çalma listesi olur. */
@Composable
fun MapScreen(songs: SongActions, onBack: () -> Unit, onKept: (name: String, id: Long) -> Unit, viewModel: MapViewModel = viewModel()) {
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val touch by viewModel.touch.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(NIGHT)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val now = scene
            when {
                now == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), Color.White.copy(alpha = 0.8f))
                now.songs.isEmpty() -> Box(Modifier.align(Alignment.Center)) { EmptyState(R.drawable.ic_map, stringResource(R.string.map_empty)) }
                else -> Sky(now, touch, songs, onKept, viewModel)
            }
            Row(Modifier.statusBarsPadding().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                Text(stringResource(R.string.map_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun Sky(scene: MapScene, touch: Boolean, songs: SongActions, onKept: (String, Long) -> Unit, viewModel: MapViewModel) {
    val map = scene.map
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val camera = remember { Camera() }
    val range = with(density) { (if (camera.size == Size.Zero) 1f else fit(camera, map.radius) * 0.8f)..96.dp.toPx() }
    var drawing by remember { mutableStateOf(false) }
    val path = remember { mutableStateListOf<Spot>() }
    var width by remember { mutableFloatStateOf(1.2f) }
    var route by remember(map) { mutableStateOf<List<Int>>(emptyList()) }
    /** Yol nereden geldi: çizilmediyse genişliği yoktur. */
    var drawn by remember(map) { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val glide = remember { mutableStateOf<Job?>(null) }
    val current = scene.songs.indexOfFirst { it.id == songs.currentId }
    val birth = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    val shown = remember { Animatable(1f) }
    LaunchedEffect(Unit) { birth.animateTo(1f, tween(1_500, easing = FastOutSlowInEasing)) }

    fun fly(x: Float, y: Float, scale: Float) {
        glide.value?.cancel()
        glide.value = scope.launch {
            val fromX = camera.x
            val fromY = camera.y
            val from = camera.scale
            fun go(t: Float) {
                camera.x = fromX + (x - fromX) * t
                camera.y = fromY + (y - fromY) * t
                camera.scale = from * Math.pow((scale / from).toDouble(), t.toDouble()).toFloat()
            }
            if (Motion.enabled) Animatable(0f).animateTo(1f, tween(620, easing = FastOutSlowInEasing)) { go(value) } else go(1f)
        }
    }

    fun show(found: List<Int>, byHand: Boolean) {
        route = found
        drawn = byHand
        drawing = false
        if (found.isEmpty()) return
        scope.launch { shown.snapTo(0f); shown.animateTo(1f, tween(if (Motion.enabled) 900 else 0)) }
        if (!byHand) {
            val stars = found.map { map.stars[it] }
            val wide = max(stars.maxOf { it.x } - stars.minOf { it.x }, 4f)
            val high = max(stars.maxOf { it.y } - stars.minOf { it.y }, 4f)
            // Sonuç paneli altta yer kaplar; yol onun üstünde kalan yere sığar.
            val panel = with(density) { 150.dp.toPx() }
            val scale = min(camera.size.width / (wide + 5), (camera.free - panel).coerceAtLeast(camera.free * 0.4f) / (high + 6)).coerceIn(range)
            fly((stars.maxOf { it.x } + stars.minOf { it.x }) / 2, (stars.maxOf { it.y } + stars.minOf { it.y }) / 2 - panel / 2 / scale, scale)
        }
    }

    fun clear() {
        route = emptyList()
        path.clear()
    }

    fun play(star: Int) {
        haptics.click()
        val next = MapRoute.from(map, star, 40)
        songs.play(next.map { scene.songs[it] }, scene.songs[star], MAP)
    }

    val bottom = LocalBottomSpace.current
    val name = stringResource(R.string.map_about, scene.songs.size)
    val measurer = rememberTextMeasurer(256)
    val latest by rememberUpdatedState(scene)
    val now by rememberUpdatedState(songs)
    Box(
        Modifier.fillMaxSize().onSizeChanged {
            val first = camera.size == Size.Zero
            camera.size = Size(it.width.toFloat(), it.height.toFloat())
            camera.low = with(density) { (bottom + 60.dp).toPx() }
            camera.top = with(density) { 76.dp.toPx() }
            if (first) camera.scale = fit(camera, map.radius)
        }.semantics { contentDescription = name }.pointerInput(touch, drawing, map) {
            var tappedAt = 0L
            var tapped = Offset.Zero
            awaitEachGesture {
                val down = awaitFirstDown()
                glide.value?.cancel()
                val speed = VelocityTracker()
                var moved = false
                var fingers = 1
                var gone = Offset.Zero
                if (drawing) path.clear()
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.all { it.changedToUpIgnoreConsumed() || !it.pressed }) break
                    if (!touch) continue
                    val many = event.changes.count { it.pressed }
                    if (many > fingers) {
                        fingers = many
                        // İkinci parmak gelince çizim değil, harita oynar.
                        if (drawing) path.clear()
                        moved = true
                    }
                    val pan = event.calculatePan()
                    gone += pan
                    if (!moved && gone.getDistance() < viewConfiguration.touchSlop) continue
                    moved = true
                    if (drawing && fingers == 1) {
                        val at = camera.toWorld(event.changes.first().position)
                        val last = path.lastOrNull() ?: camera.toWorld(down.position).also(path::add)
                        if (hypot(at.x - last.x, at.y - last.y) * camera.scale > 6.dp.toPx() && path.size < 1_500) path += at
                    } else if (many == fingers || many == 1) {
                        camera.x -= pan.x / camera.scale
                        camera.y += pan.y / camera.scale
                        if (many > 1) camera.zoom(event.calculateZoom(), event.calculateCentroid(), range)
                        event.changes.firstOrNull()?.let { speed.addPosition(it.uptimeMillis, it.position) }
                    }
                    event.changes.forEach { it.consume() }
                }
                camera.x = camera.x.coerceIn(-map.radius, map.radius)
                camera.y = camera.y.coerceIn(-map.radius, map.radius)
                if (!moved) {
                    val reach = 26.dp.toPx()
                    val star = map.stars.indices.minByOrNull { (camera.toScreen(map.stars[it].x, map.stars[it].y) - down.position).getDistance() }
                    val hit = star != null && (camera.toScreen(map.stars[star].x, map.stars[star].y) - down.position).getDistance() < reach
                    val twice = down.uptimeMillis - tappedAt < 300 && (down.position - tapped).getDistance() < 40.dp.toPx()
                    tappedAt = down.uptimeMillis
                    tapped = down.position
                    if (drawing) Unit
                    else if (hit) { if (!twice) latest.songs.getOrNull(star!!)?.let { play(star) } }
                    // Boşluğa dokunmak oraya götürür; iki kez dokunmak yaklaştırır. Sürüklemenin düğmesiz karşılığıdır.
                    else camera.toWorld(down.position).let { fly(it.x, it.y, if (twice) (camera.scale * 2.2f).coerceIn(range) else camera.scale) }
                } else if (drawing && fingers == 1) {
                    val found = MapRoute.along(map, path, width)
                    if (found.isEmpty()) path.clear() else { haptics.confirm(); show(found, true) }
                } else if (fingers == 1) {
                    val fling = speed.calculateVelocity()
                    glide.value = scope.launch {
                        var last = Offset.Zero
                        val along = Offset(fling.x, fling.y)
                        AnimationState(0f, along.getDistance()).animateDecay(exponentialDecay(1.6f)) {
                            val here = if (along.getDistance() < 1f) Offset.Zero else along * (value / along.getDistance())
                            camera.x = (camera.x - (here.x - last.x) / camera.scale).coerceIn(-map.radius, map.radius)
                            camera.y = (camera.y + (here.y - last.y) / camera.scale).coerceIn(-map.radius, map.radius)
                            last = here
                        }
                    }
                }
            }
        },
    ) {
        Stars(scene, camera, route, if (drawing || drawn) path else emptyList(), width, current, now.isPlaying, { birth.value }, { shown.value }, measurer)
        Faces(scene, camera, route)
    }
    Column(Modifier.fillMaxSize().padding(bottom = bottom + 10.dp), Arrangement.Bottom, Alignment.End) {
        Column(Modifier.padding(end = 14.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            if (current >= 0) Round(R.drawable.ic_target, R.string.map_now) { map.stars[current].let { fly(it.x, it.y, max(camera.scale, with(density) { 46.dp.toPx() }).coerceIn(range)) } }
            Round(R.drawable.ic_add, R.string.map_closer) { fly(camera.x, camera.y, (camera.scale * 1.8f).coerceIn(range)) }
            Round(R.drawable.ic_remove, R.string.map_farther) { fly(camera.x, camera.y, (camera.scale / 1.8f).coerceIn(range)) }
            Round(R.drawable.ic_fit, R.string.map_all) { fly(0f, 0f, fit(camera, map.radius)) }
        }
        AnimatedVisibility(route.isNotEmpty(), enter = slideInVertically(Motion.defaultSpatial()) { it / 2 } + fadeIn(Motion.fade()), exit = slideOutVertically(Motion.defaultSpatial()) { it / 2 } + fadeOut(Motion.fade())) {
            var kept by remember { mutableStateOf(route) }
            if (route.isNotEmpty()) kept = route
            Found(
                kept.map { scene.songs[it] }, drawn, width,
                onWidth = { width = it; route = MapRoute.along(map, path, it).ifEmpty { route } },
                onPlay = { haptics.click(); kept.map { scene.songs[it] }.let { songs.play(it, it.first(), MAP) } }, onKeep = { naming = true }, onClose = ::clear,
            )
        }
        if (route.isEmpty()) {
            if (drawing) Text(stringResource(if (touch) R.string.map_draw_how else R.string.map_draw_off), Modifier.fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 10.dp), style = MaterialTheme.typography.bodyMedium)
            else if (scene.unmeasured > scene.songs.size / 5) Text(stringResource(R.string.map_unmeasured, scene.unmeasured), Modifier.fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 10.dp), Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item("draw") { Pill(stringResource(if (drawing) R.string.map_draw_stop else R.string.map_draw), R.drawable.ic_pen, drawing || !touch) { haptics.click(); path.clear(); drawing = !drawing } }
                if (current >= 0) item("here") { Pill(stringResource(R.string.map_from_here), R.drawable.ic_target, false) { haptics.click(); show(MapRoute.from(map, current), false) } }
                items(ReadyRoute.entries.filter { MapRoute.ready(map, it).size >= 3 }, key = { it.name }) { one ->
                    Pill(stringResource(one.label), one.icon, false) { haptics.click(); show(MapRoute.ready(map, one), false) }
                }
            }
        }
    }
    if (naming) NameDialog(
        stringResource(R.string.map_keep), stringResource(R.string.map_keep_name),
        onDone = { title ->
            naming = false
            viewModel.keep(title, route.map { scene.songs[it].id }) { onKept(title, it) }
            clear()
        },
        onDismiss = { naming = false },
    )
}

private val ReadyRoute.label
    get() = when (this) {
        ReadyRoute.RISE -> R.string.map_rise
        ReadyRoute.SLEEP -> R.string.map_sleep
        ReadyRoute.YEARS -> R.string.map_years
        ReadyRoute.LOVED -> R.string.map_loved
    }

private val ReadyRoute.icon
    get() = when (this) {
        ReadyRoute.RISE -> R.drawable.ic_quality
        ReadyRoute.SLEEP -> R.drawable.ic_moon
        ReadyRoute.YEARS -> R.drawable.ic_sort
        ReadyRoute.LOVED -> R.drawable.ic_heart
    }

private fun fit(camera: Camera, radius: Float) = min(camera.size.width, camera.free) / (2 * radius + 2)

/** Çizilen ve seçilen yolun sonucu. */
@Composable
private fun Found(songs: List<com.eren.muzik.data.SongListItem>, drawn: Boolean, width: Float, onWidth: (Float) -> Unit, onPlay: () -> Unit, onKeep: () -> Unit, onClose: () -> Unit) = Column(
    Modifier.padding(horizontal = 12.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(PANEL).padding(18.dp, 12.dp, 10.dp, 16.dp), Arrangement.spacedBy(8.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(pluralStringResource(R.plurals.song_count, songs.size, songs.size) + " · " + durationText(songs.sumOf { it.durationMs }), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.map_ends, songs.first().title, songs.last().title), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconAction(R.drawable.ic_close, stringResource(R.string.map_clear), onClose)
    }
    if (drawn) Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(stringResource(R.string.map_width), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        listOf(0.6f to R.string.map_thin, 1.2f to R.string.map_usual, 2.4f to R.string.map_wide).forEach { (value, label) -> Pill(stringResource(label), null, width == value, ground = INNER) { onWidth(value) } }
    }
    Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.play), R.drawable.ic_play, true, Modifier.weight(1f), onClick = onPlay)
        Pill(stringResource(R.string.map_keep), R.drawable.ic_playlist_add, false, Modifier.weight(1.5f), INNER, onKeep)
    }
}

@Composable
private fun Round(icon: Int, label: Int, onClick: () -> Unit) = IconAction(icon, stringResource(label), onClick, Modifier.background(PANEL, CircleShape))

@Composable
private fun Pill(text: String, icon: Int?, on: Boolean, modifier: Modifier = Modifier, ground: Color = PANEL, onClick: () -> Unit) {
    val ink = if (on) BrandInk else Color.White
    Row(
        modifier.clip(CircleShape).background(if (on) Color.White else ground).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), ink)
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Yıldızın boyu ve rengi; aynı renktekiler tek çağrıda çizilir ki binlercesi de akıcı kalsın. */
private class Glow(val color: Color, val size: Float, val stars: IntArray)

private fun glows(scene: MapScene): List<Glow> {
    val most = scene.songs.maxOf { it.playCount }.coerceAtLeast(1)
    return scene.songs.indices.groupBy { i ->
        val song = scene.songs[i]
        val color = Color(song.coverColor ?: 0xFFB9C4E8.toInt())
        val high = max(color.red, max(color.green, color.blue)).coerceAtLeast(0.05f)
        val gray = high - min(color.red, min(color.green, color.blue)) < 0.12f
        val hue = if (gray) -1 else (hue(color) / 30).toInt()
        hue to if (song.liked || song.playCount > most * 0.5f) 2 else if (song.playCount > most * 0.12f) 1 else 0
    }.map { (kind, own) ->
        val (hue, size) = kind
        val color = if (hue < 0) Color(0xFFE6EAFF) else lerp(Color.hsv(hue * 30f + 15f, 0.62f, 1f), Color.White, 0.22f)
        Glow(color, 0.8f + 0.5f * size, own.toIntArray())
    }
}

private fun hue(color: Color): Float {
    val high = max(color.red, max(color.green, color.blue))
    val range = high - min(color.red, min(color.green, color.blue))
    val h = when (high) {
        color.red -> (color.green - color.blue) / range
        color.green -> 2 + (color.blue - color.red) / range
        else -> 4 + (color.red - color.green) / range
    } * 60
    return (h + 360) % 360
}

@Composable
private fun Stars(
    scene: MapScene, camera: Camera, route: List<Int>, path: List<Spot>, width: Float, current: Int, playing: Boolean, birth: () -> Float, shown: () -> Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val map = scene.map
    val glows = remember(scene) { glows(scene) }
    val inRoute = remember(route) { route.toHashSet() }
    val label = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val names = remember(scene, label) { map.clusters.sortedByDescending { it.stars.size }.take(80).map { it to measurer.measure(it.name, label, TextOverflow.Ellipsis, maxLines = 1) } }
    val edge = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp)
    val sides = listOf(R.string.map_calm to Offset(-1f, 0f), R.string.map_wild to Offset(1f, 0f), R.string.map_bright to Offset(0f, 1f), R.string.map_dark to Offset(0f, -1f)).map { (text, at) -> stringResource(text).let { word -> remember(word, edge) { measurer.measure(word, edge) } } to at }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (Motion.enabled) flowFrame(50) { time = it % 60_000 / 1_000f } }
    Canvas(Modifier.fillMaxSize()) {
        if (camera.scale <= 0f) return@Canvas
        nebula(camera, map.radius)
        val born = birth()
        fun at(i: Int) = map.stars[i].let { camera.toScreen(it.x * (0.12f + 0.88f * born), it.y * (0.12f + 0.88f * born)) }
        val screen = Rect(-20f, -20f, size.width + 20f, size.height + 20f)
        val dim = if (route.isEmpty()) 1f else 0.32f
        // Yön adları yalnız haritanın bütünü görünürken.
        val wideView = (2.2f - camera.scale / fit(camera, map.radius)).coerceIn(0f, 1f)
        if (wideView > 0f) sides.forEach { (word, side) ->
            val spot = camera.toScreen(side.x * (map.radius + 1.5f), side.y * (map.radius + 1.5f))
            // Uçtaki yön adları ekranın kenarında bekler, dışarı kaçmaz.
            val x = (spot.x - word.size.width / 2).coerceIn(14.dp.toPx(), size.width - word.size.width - 14.dp.toPx())
            val y = (spot.y - word.size.height / 2).coerceIn(92.dp.toPx(), size.height - camera.low - 74.dp.toPx())
            drawText(word, Color.White, Offset(x, y), alpha = 0.40f * born * wideView)
        }
        // Takımyıldızların çizgileri.
        val thread = (camera.scale / 30.dp.toPx()).coerceIn(0.35f, 1f)
        map.clusters.forEach { cluster ->
            cluster.lines.forEach { (a, b) ->
                val p = at(a)
                val q = at(b)
                if (screen.contains(p) || screen.contains(q)) drawLine(Color.White, p, q, 1.dp.toPx(), alpha = 0.20f * thread * dim * born)
            }
        }
        val base = (camera.scale * 0.13f).coerceIn(1.1.dp.toPx(), 3.6.dp.toPx())
        glows.forEachIndexed { g, glow ->
            val points = ArrayList<Offset>(glow.stars.size)
            glow.stars.forEach { i -> at(i).let { if (screen.contains(it)) points += it } }
            if (points.isEmpty()) return@forEachIndexed
            val blink = 0.86f + 0.14f * sin(time * 2 * PI.toFloat() / 6f + g * 1.7f)
            // Işık merkezden dışa üç katta söner; ortası beyaza yakın.
            HALO.forEach { (wide, strong) -> drawPoints(points, PointMode.Points, glow.color, base * glow.size * wide, StrokeCap.Round, alpha = strong * dim * blink * born) }
            drawPoints(points, PointMode.Points, lerp(glow.color, Color.White, 0.55f), base * glow.size * 1.5f, StrokeCap.Round, alpha = dim * blink * born)
        }
        drawPath(path, camera, width)
        drawRoute(route, ::at, shown(), base)
        if (current >= 0) at(current).let { spot ->
            val wave = if (playing) time * 0.6f % 1f else 0.25f
            drawCircle(Color.White, base * 2.2f + 16.dp.toPx() * wave, spot, alpha = 0.7f * (1f - wave), style = Stroke(1.8.dp.toPx()))
            drawCircle(Color.White, base * 1.5f, spot)
        }
        drawNames(names, camera, dim * born)
        // Başlığın arkası koyulur ki yıldızların üstünde okunsun.
        drawRect(Brush.verticalGradient(0f to NIGHT.copy(alpha = 0.85f), 1f to Color.Transparent, endY = 120.dp.toPx()), size = Size(size.width, 120.dp.toPx()))
    }
}

/** Sakin yan mavi yeşil, hareketli yan turuncu pembe, üst altın, alt mor. Yıldızlardan yavaş kayar: uzakta durur. */
private fun DrawScope.nebula(camera: Camera, radius: Float) {
    val reach = max(size.width, size.height)
    val far = camera.scale * 0.35f + reach / (radius * 4.4f)
    fun cloud(color: Color, x: Float, y: Float, wide: Float) {
        val at = Offset(camera.middle.x + (x * radius - camera.x) * far, camera.middle.y - (y * radius - camera.y) * far)
        drawRect(Brush.radialGradient(0f to color.copy(alpha = 0.34f), 0.5f to color.copy(alpha = 0.12f), 1f to Color.Transparent, center = at, radius = reach * wide))
    }
    cloud(Color(0xFF1C7F9E), -0.8f, 0.05f, 0.62f)
    cloud(Color(0xFFD1476B), 0.8f, -0.05f, 0.62f)
    cloud(Color(0xFFC98A3A), 0.15f, 0.8f, 0.50f)
    cloud(Color(0xFF5A3BC0), -0.1f, -0.8f, 0.60f)
}

private fun DrawScope.drawPath(path: List<Spot>, camera: Camera, width: Float) {
    if (path.size < 2) return
    val line = Path()
    path.forEachIndexed { i, spot -> camera.toScreen(spot.x, spot.y).let { if (i == 0) line.moveTo(it.x, it.y) else line.lineTo(it.x, it.y) } }
    drawPath(line, Color.White, 0.13f, Stroke(2 * width * camera.scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(line, Color.White, 0.55f, Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Seçilen yol: yıldızdan yıldıza sırayla uzayan ışıklı çizgi. */
private fun DrawScope.drawRoute(route: List<Int>, at: (Int) -> Offset, shown: Float, base: Float) {
    if (route.isEmpty()) return
    val reach = shown * route.size
    route.zipWithNext().forEachIndexed { i, (a, b) ->
        val part = (reach - i).coerceIn(0f, 1f)
        if (part <= 0f) return@forEachIndexed
        val p = at(a)
        val q = at(b)
        val end = p + (q - p) * part
        drawLine(GOLD, p, end, 7.dp.toPx(), StrokeCap.Round, alpha = 0.18f)
        drawLine(GOLD, p, end, 2.dp.toPx(), StrokeCap.Round, alpha = 0.9f)
    }
    route.forEachIndexed { i, star ->
        val lit = (reach - i).coerceIn(0f, 1f)
        if (lit <= 0f) return@forEachIndexed
        drawCircle(GOLD, base * 3.2f * lit, at(star), alpha = 0.25f)
        drawCircle(Color.White, base * (if (i == 0) 1.9f else 1.4f) * lit, at(star))
    }
}

/** Sanatçı adları: büyük takımyıldız önce, üst üste binen yazılmaz. */
private fun DrawScope.drawNames(names: List<Pair<com.eren.muzik.map.Cluster, TextLayoutResult>>, camera: Camera, alpha: Float) {
    val taken = ArrayList<Rect>()
    val room = 8.dp.toPx()
    for ((cluster, text) in names) {
        val spot = camera.toScreen(cluster.x, cluster.y)
        val away = (0.62f * kotlin.math.sqrt(cluster.stars.size.toFloat()) + 0.7f) * camera.scale
        val box = Rect(Offset(spot.x - text.size.width / 2, spot.y + away), Size(text.size.width.toFloat(), text.size.height.toFloat()))
        if (box.right < 0 || box.left > size.width || box.bottom < 0 || box.top > size.height || taken.any { it.overlaps(box.inflate(room)) }) continue
        taken += box
        drawText(text, Color.White, box.topLeft, alpha = 0.82f * alpha)
        if (taken.size >= 14) return
    }
}

/** Yaklaşınca yıldızlar kapaklara döner; ekranın ortasına en yakın otuzu. */
@Composable
private fun Faces(scene: MapScene, camera: Camera, route: List<Int>) {
    val density = LocalDensity.current
    val near = with(density) { 34.dp.toPx() }
    val shown by remember(scene) {
        derivedStateOf {
            if (camera.scale < near) emptyList()
            else scene.map.stars.indices.map { it to (camera.toScreen(scene.map.stars[it].x, scene.map.stars[it].y) - camera.middle).getDistance() }
                .filter { it.second < max(camera.size.width, camera.size.height) * 0.62f }.sortedBy { it.second }.take(30).map { it.first }.sorted()
        }
    }
    shown.forEach { i ->
        key(scene.songs[i].id) {
            val song = scene.songs[i]
            val star = scene.map.stars[i]
            Column(
                Modifier.size(88.dp, 76.dp).offset { camera.toScreen(star.x, star.y).let { IntOffset(it.x.toInt() - 44.dp.roundToPx(), it.y.toInt() - 21.dp.roundToPx()) } }.graphicsLayer {
                    alpha = ((camera.scale - near) / (near * 0.35f)).coerceIn(0f, 1f) * if (route.isEmpty() || i in route) 1f else 0.35f
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Cover(song.coverKey, song.coverColor, Modifier.size(42.dp), shape = CircleShape, crop = true, name = song.title)
                Text(song.title, Modifier.padding(top = 2.dp), Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Işığın katları: yıldızın boyunun kaç katı ve ne kadar görünür. */
private val HALO = listOf(8.5f to 0.05f, 5.6f to 0.09f, 3.4f to 0.20f, 2.2f to 0.55f)
private val NIGHT = Color(0xFF07080F)
private val PANEL = Color(0xE6222330)
/** Panelin içindeki düğmeler panelden ayrılır. */
private val INNER = Color(0xFF3A3B4B)
private val GOLD = Color(0xFFFFD58A)
