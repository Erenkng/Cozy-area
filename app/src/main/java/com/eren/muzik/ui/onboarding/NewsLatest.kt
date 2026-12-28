package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.RoomDemo
import com.eren.muzik.player.RoomPlace
import com.eren.muzik.player.RoomTuning
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.sound.look
import com.eren.muzik.ui.sound.roomArea
import com.eren.muzik.ui.sound.roomPlan
import com.eren.muzik.ui.sound.roomSound
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.wallpaper.WallPainter
import com.eren.muzik.ui.wallpaper.WallScene
import com.eren.muzik.ui.wallpaper.WallStyle
import com.eren.muzik.ui.wallpaper.WallTuning
import com.eren.muzik.ui.wallpaper.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private val SONGS = listOf(
    listOf(0xFF2A1130, 0xFF8C1C4B, 0xFFE0236F, 0xFFFFD84A), listOf(0xFF3A1D6E, 0xFFB23A7A, 0xFFE8794A, 0xFFF3C98B), listOf(0xFF0D2B45, 0xFF1F6F78, 0xFF45B39D, 0xFFD6F5C4),
    listOf(0xFF14213D, 0xFF2F5DA8, 0xFF7C5CD6, 0xFFF4A6C8), listOf(0xFF3A0A12, 0xFFB3222E, 0xFFF0663F, 0xFFFFD9A0),
).map { colors -> colors.map { it.toInt() } }

/** Telefonun duvar kâğıdı birkaç saniyede bir başka görünüme ve başka şarkının renklerine geçer. */
@Composable
internal fun WallShow() = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val painter = remember { WallPainter() }
    val scene = remember { WallScene(SONGS[0]) }
    var frame by remember { mutableFloatStateOf(0f) }
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        // Durgun halinde de dolu görünsün.
        repeat(40) { scene.step(0.05f, 1f, 0f) }
        if (!Motion.enabled) return@LaunchedEffect
        val start = withFrameMillis { it }
        var last = start
        while (true) withFrameMillis { now ->
            val at = ((now - start) / STYLE_MS).toInt()
            if (at != step) {
                step = at
                scene.recolor(SONGS[at % SONGS.size], soft = true)
            }
            // Dakikada 100 vuruşluk bir şarkı gibi.
            val beat = exp(-((now - start) % 600) / 170f)
            scene.step((now - last) / 1_000f, 1f, beat * 0.8f)
            last = now
            frame = now.toFloat()
        }
    }
    val tall = maxHeight * 0.44f
    val style = WallStyle.entries[step % WallStyle.entries.size]
    Column(Modifier.padding(top = maxHeight * 0.125f), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(tall * 0.47f, tall).border(3.dp, Color(0xFF45454D), RoundedCornerShape(36.dp)).padding(3.dp).clip(RoundedCornerShape(33.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                frame
                drawIntoCanvas { painter.draw(it.nativeCanvas, size.width.toInt(), size.height.toInt(), scene, WallTuning(style, shade = 0), null) }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { repeat(4) { Box(Modifier.size(tall * 0.066f).background(Color.White.copy(alpha = 0.32f), RoundedCornerShape(9.dp))) } }
            }
            Text(stringResource(style.label), Modifier.align(Alignment.TopCenter).padding(top = 26.dp), Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private const val STYLE_MS = 2_600L

/** Sesli denemede çalan yer; sayfadaki plan da onu gösterir. Çalmıyorsa null. */
private var heardPlace by mutableStateOf<RoomPlace?>(null)

/** Oda oda gezen dinleyici. */
@Composable
internal fun RoomShow() {
    val places = remember { listOf(RoomPlace.BATHROOM, RoomPlace.CLUB, RoomPlace.DOME, RoomPlace.STADIUM, RoomPlace.LIVING, RoomPlace.HALL) }
    val time = clock(15)
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Canvas(Modifier.padding(top = maxHeight * 0.125f).fillMaxWidth().size(maxWidth, maxHeight * 0.32f)) {
            val each = 15f / places.size
            val heard = heardPlace
            val at = (time.value / each).toInt().coerceIn(0, places.lastIndex)
            val part = if (heard == null) time.value / each - at else 0.5f
            val place = heard ?: places[at]
            val shown = if (heard == null && Motion.enabled) minOf(ease(part / 0.12f), 1f - ease((part - 0.9f) / 0.1f)) else 1f
            val full = roomArea(place, size, 4.dp.toPx())
            val room = Rect(full.center - Offset(full.width, full.height) * (0.5f * (0.92f + 0.08f * shown)), Size(full.width, full.height) * (0.92f + 0.08f * shown))
            drawCircle(Brush.radialGradient(listOf(place.look.ground.copy(alpha = 0.45f * shown), Color.Transparent), room.center, size.width * 0.62f), size.width * 0.62f, room.center)
            if (shown < 0.02f) return@Canvas
            roomPlan(place, room)
            val me = Offset(0.5f + 0.30f * sin(time.value * 2 * PI.toFloat() / 5f), 0.5f + 0.24f * cos(time.value * 2 * PI.toFloat() / 7.5f))
            if (place != RoomPlace.OFF) roomSound(room, me, time.value / 1.5f % 1f, RoomTuning(place, me.x, me.y))
            if (shown < 1f) drawRect(BrandInk, Offset.Zero, size, alpha = 1f - shown)
        }
    }
}

/** "Sesli dinle": kısa bir ezgi sırayla başka yerlerde çalar. Çalan müzik durur; sayfadan çıkınca ses de biter. */
@Composable
internal fun RoomListen() {
    var on by remember { mutableStateOf(false) }
    val container = (LocalContext.current.applicationContext as MuzikApp).container
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        if (container.playing.value) container.playerConnection.togglePlay()
        val demo = RoomDemo()
        try {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    for (place in RoomDemo.PLACES) {
                        val sound = withContext(Dispatchers.Default) { RoomDemo.render(place) }
                        heardPlace = place
                        if (!demo.play(sound)) break
                        delay(RoomDemo.LENGTH_MS)
                    }
                } finally {
                    heardPlace = null
                }
                on = false
            }
        } finally {
            demo.release()
        }
    }
    val place = heardPlace
    Button(
        { on = !on }, Modifier.padding(top = 4.dp).heightIn(min = 50.dp), shape = CircleShape,
        colors = ButtonDefaults.buttonColors(Color(News.ROOM.color).copy(alpha = 0.22f), Color.White),
    ) {
        Icon(painterResource(if (on) R.drawable.ic_close else R.drawable.ic_play), null, Modifier.size(20.dp))
        Text(
            if (!on) stringResource(R.string.news_room_listen) else if (place == null || place == RoomPlace.OFF) stringResource(R.string.news_room_plain) else stringResource(place.look.name),
            Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** Baş, sırayla iki kulağa gelen dalgalar ve altta çizilen eğri. */
@Composable
internal fun HearingShow() {
    val time = clock(8)
    Canvas(Modifier.fillMaxSize()) {
        val inks = listOf(Color(0xFF5AB2FF), Color(0xFFFF7A8A))
        val middle = Offset(size.width / 2, size.height * 0.225f)
        val head = 40.dp.toPx()
        val t = time.value
        val right = t % 4f >= 2f
        val fade = ease((t % 2f) / 0.25f) * (1 - ease((t % 2f - 1.7f) / 0.3f))
        val side = if (right) 1 else -1
        drawCircle(Brush.radialGradient(listOf(inks[if (right) 1 else 0].copy(alpha = 0.42f * fade), Color.Transparent), middle + Offset(side * head * 1.4f, 0f), head * 4f), head * 4f, middle + Offset(side * head * 1.4f, 0f))
        repeat(4) { i ->
            // Dalgalar dışarıdan kulağa gelir.
            val part = (t * 0.9f + i / 4f) % 1f
            val r = head * (0.55f + 2.1f * (1 - part))
            val at = middle + Offset(side * head * 1.15f, 0f)
            drawArc(Color.White, if (right) -46f else 134f, 92f, false, at - Offset(r, r), Size(2 * r, 2 * r), fade * sin(part * PI.toFloat()) * 0.9f, Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        }
        drawCircle(Color.White, head, middle)
        for (one in listOf(-1, 1)) drawCircle(Color.White, head * 0.3f, middle + Offset(one * head * 1.02f, 0f))
        drawArc(BrandInk, 25f, 130f, false, middle - Offset(head * 0.45f, head * 0.45f), Size(head * 0.9f, head * 0.9f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        for (one in listOf(-1, 1)) drawCircle(BrandInk, head * 0.085f, middle + Offset(one * head * 0.34f, -head * 0.18f))
        // Ölçülen eğriler yavaşça çizilir.
        val box = Rect(28.dp.toPx(), size.height * 0.335f, size.width - 28.dp.toPx(), size.height * 0.435f)
        drawLine(Color.White.copy(alpha = 0.4f), Offset(box.left, box.top + box.height * 0.2f), Offset(box.right, box.top + box.height * 0.2f), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
        val drawn = if (Motion.enabled) ease(segment(t, 0.3f, 5.6f)) else 1f
        val gone = 1 - segment(t, 7.4f, 8f)
        val curves = listOf(listOf(0.18f, 0.2f, 0.18f, 0.24f, 0.4f, 0.5f), listOf(0.2f, 0.18f, 0.24f, 0.46f, 0.74f, 0.92f))
        curves.forEachIndexed { k, levels ->
            fun at(i: Int) = Offset(box.left + box.width * i / (levels.size - 1), box.top + box.height * levels[i])
            val path = Path().apply {
                moveTo(at(0).x, at(0).y)
                for (i in 1 until levels.size) ((at(i - 1).x + at(i).x) / 2).let { cubicTo(it, at(i - 1).y, it, at(i).y, at(i).x, at(i).y) }
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val part = Path().also { measure.getSegment(0f, measure.length * drawn, it, true) }
            drawPath(part, inks[k], gone, Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (drawn > 0f) drawCircle(Color.White, 5.dp.toPx(), measure.getPosition(measure.length * drawn), gone)
        }
    }
}

/** Ortadaki şarkıdan öteki yorumlar açılır; içlerinden aynı adlı başka şarkı soluklaşıp düşer. */
@Composable
internal fun CoversShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(7)
    val tile = minOf(maxWidth * 0.36f, maxHeight * 0.20f)
    val left = (maxWidth - tile) / 2
    val top = maxHeight * 0.19f
    fun open() = if (!Motion.enabled) 1f else ease(segment(time.value, 0.4f, 1.6f)) * (1 - ease(segment(time.value, 6.3f, 7f)))
    fun wrong() = if (!Motion.enabled) 1f else ease(segment(time.value, 2.8f, 3.6f)) * (1 - ease(segment(time.value, 6.3f, 7f)))
    // Yanlış olan en sağdaki.
    val spots = listOf(-1.02f to 0.10f, -0.56f to -0.13f, 0.56f to -0.13f, 1.02f to 0.10f)
    spots.forEachIndexed { i, (x, y) ->
        Box(
            Modifier.padding(start = left, top = top).size(tile).zIndex(if (abs(x) < 1) 1f else 0f).graphicsLayer {
                val go = open()
                val off = if (i == 3) wrong() else 0f
                translationX = x * size.width * 0.92f * go
                translationY = y * size.height * go + off * size.height * 0.75f
                rotationZ = x * 11f * go + off * 16f
                scaleX = 0.78f
                scaleY = 0.78f
                alpha = (go * 1.6f).coerceAtMost(1f) * (1 - 0.82f * off)
            },
        ) {
            Art(covers, i + 1, Modifier.fillMaxSize(), 22)
            if (i == 3) Box(
                Modifier.align(Alignment.Center).graphicsLayer { alpha = segment(time.value, 2.2f, 2.7f) }.size(46.dp).background(Color(0xFFE5484D), CircleShape), Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_close), null, Modifier.size(24.dp), Color.White) }
            else Box(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).graphicsLayer { val pop = if (Motion.enabled) ease(segment(time.value, 2.0f + i * 0.25f, 2.4f + i * 0.25f)) else 1f; scaleX = pop; scaleY = pop }
                    .size(30.dp).background(Color(0xFF3FBF7F), CircleShape), Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), Color.White) }
        }
    }
    Box(Modifier.padding(start = left, top = top).size(tile).zIndex(2f).graphicsLayer { val lift = 1f + 0.06f * open(); scaleX = lift; scaleY = lift; shadowElevation = 18.dp.toPx(); shape = RoundedCornerShape(24.dp); clip = true }) {
        Art(covers, 0, Modifier.fillMaxSize(), 24)
    }
}

/** İki kişi sırayla şarkı ekler; tepkiler yükselir. */
@Composable
internal fun JamShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val inks = listOf(Color(0xFF6FD6FF), Color(0xFFC9A0FF))
    val row = minOf(maxHeight * 0.088f, 66.dp)
    val wide = minOf(maxWidth - 56.dp, 380.dp)
    Column(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.13f).width(wide), Arrangement.spacedBy(10.dp)) {
        repeat(4) { i ->
            val side = i % 2
            Row(
                Modifier.fillMaxWidth().graphicsLayer {
                    val go = if (!Motion.enabled) 1f else ease(segment(time.value, 0.4f + i * 1.1f, 1.1f + i * 1.1f)) * (1 - segment(time.value, 7.4f, 8f))
                    translationX = (if (side == 0) -1 else 1) * (1 - go) * size.width * 0.7f
                    alpha = go
                }.background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp)).padding(9.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Art(covers, i, Modifier.size(row - 18.dp), 13)
                Column(Modifier.weight(1f), Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.width(wide * (0.42f - 0.05f * i)).size(wide * (0.42f - 0.05f * i), 9.dp).background(Color.White.copy(alpha = 0.85f), CircleShape))
                    Box(Modifier.size(wide * 0.22f, 7.dp).background(Color.White.copy(alpha = 0.35f), CircleShape))
                }
                Box(Modifier.size(30.dp).background(inks[side], CircleShape), Alignment.Center) { Text(if (side == 0) "D" else "Z", color = BrandInk, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
    if (Motion.enabled) listOf("❤️", "🔥", "👏", "😍", "🎉", "❤️").forEachIndexed { i, sign ->
        Text(
            sign, Modifier.align(Alignment.TopCenter).graphicsLayer {
                val part = ((time.value - 3f - i * 0.42f) / 2.6f)
                val x = part.coerceIn(0f, 1f)
                translationX = ((i - 2.5f) * 46 + 14 * sin(x * 7f + i)).dp.toPx()
                translationY = maxHeight.toPx() * (0.54f - 0.44f * x)
                alpha = if (part <= 0f || part >= 1f) 0f else sin(x * PI.toFloat())
                scaleX = 0.8f + 0.5f * x
                scaleY = scaleX
            },
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}
