package com.eren.muzik.ui.onboarding

import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import com.eren.muzik.ui.tablet.looks.rememberLookInk
import com.eren.muzik.ui.tablet.looks.lookClock
import com.eren.muzik.ui.tablet.looks.LookPicture
import com.eren.muzik.ui.tablet.LargeLook
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.toSize
import com.eren.muzik.ui.gesture.rememberHaptics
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.translate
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
import com.eren.muzik.ui.player.PhoneLook
import com.eren.muzik.ui.tablet.looks.PhonePicture
import com.eren.muzik.ui.tablet.looks.PHONE_WIDE
import com.eren.muzik.ui.tablet.looks.PHONE_HIGH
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
import kotlinx.coroutines.delay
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

/** Duvar kâğıdı birkaç saniyede bir başka görünüme ve başka şarkının renklerine geçer: telefonda ekranın kendisi, genişte küçük bir telefonda. */
@Composable
internal fun WallShow(big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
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
    val style = WallStyle.entries[step % WallStyle.entries.size]
    if (big) {
        Canvas(Modifier.fillMaxSize()) {
            frame
            drawIntoCanvas { painter.draw(it.nativeCanvas, size.width.toInt(), size.height.toInt(), scene, WallTuning(style, shade = 0), null) }
        }
        AnimatedContent(style, Modifier.padding(top = maxHeight * 0.125f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "görünüm") { now ->
            Text(
                stringResource(now.label), Modifier.background(Color.Black.copy(alpha = 0.28f), CircleShape).padding(20.dp, 9.dp), Color.White, style = MaterialTheme.typography.titleMedium,
            )
        }
        return@BoxWithConstraints
    }
    val tall = maxHeight * 0.44f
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

/** Sesli deneme: ezgi çalarken plan da aynı yeri ve aynı konumu gösterir. */
internal object RoomPlay {
    val places = listOf(RoomPlace.SUBWAY, RoomPlace.POOL, RoomPlace.STUDIO, RoomPlace.CINEMA, RoomPlace.GYM, RoomPlace.THEATRE)
    var on by mutableStateOf(false)
    var index by mutableIntStateOf(0)
    var me by mutableStateOf(Offset(0.5f, 0.5f))

    /** Parmakla tutuldu: artık kendiliğinden gezmez, yer de kendiliğinden değişmez. */
    var held by mutableStateOf(false)
    val place get() = places[index % places.size]
}

/** Oda oda gezen dinleyici. Ezgi çalarken parmakla gezdirilir. */
@Composable
internal fun RoomShow(big: Boolean) {
    val time = clock(15)
    val haptics = rememberHaptics()
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val touch = if (!RoomPlay.on) Modifier else Modifier.pointerInput(RoomPlay.index) {
            val room = roomArea(RoomPlay.place, size.toSize(), 4.dp.toPx())
            fun put(at: Offset) {
                RoomPlay.held = true
                RoomPlay.me = Offset(((at.x - room.left) / room.width).coerceIn(0f, 1f), ((at.y - room.top) / room.height - 0.16f).div(0.84f).coerceIn(0f, 1f))
            }
            detectDragGestures(onDragStart = { haptics.tick(); put(it) }) { one, _ -> one.consume(); put(one.position) }
        }
        Canvas(Modifier.padding(top = maxHeight * 0.125f).size(maxWidth, maxHeight * (if (big) 0.545f else 0.32f)).then(touch)) {
            val each = 15f / RoomPlay.places.size
            val on = RoomPlay.on
            val at = (time.value / each).toInt().coerceIn(0, RoomPlay.places.lastIndex)
            val part = if (on) 0.5f else time.value / each - at
            val place = if (on) RoomPlay.place else RoomPlay.places[at]
            val shown = if (!on && Motion.enabled) minOf(ease(part / 0.12f), 1f - ease((part - 0.9f) / 0.1f)) else 1f
            val full = roomArea(place, size, 4.dp.toPx())
            val small = 0.92f + 0.08f * shown
            val room = Rect(full.center - Offset(full.width, full.height) * (0.5f * small), Size(full.width, full.height) * small)
            // Genişte sahne ekranın yarısıdır: ışık kenarında kesilmesin.
            val glow = size.width * (if (big) 0.9f else 0.48f)
            drawCircle(Brush.radialGradient(listOf(place.look.ground.copy(alpha = 0.55f * shown), Color.Transparent), room.center, glow), glow, room.center)
            if (shown < 0.02f) return@Canvas
            val me = if (on) RoomPlay.me else Offset(0.5f + 0.30f * sin(time.value * 2 * PI.toFloat() / 5f), 0.42f + 0.24f * cos(time.value * 2 * PI.toFloat() / 7.5f))
            drawContext.canvas.saveLayer(Rect(Offset.Zero, size).inflate(size.width), Paint().apply { alpha = shown })
            roomPlan(place, room)
            roomSound(room, me, time.value / 1.5f % 1f, RoomTuning(place, me.x, me.y))
            drawContext.canvas.restore()
        }
    }
}

/** "Sesli dinle": kısa bir ezgi seçilen yerde döner. Çalan müzik durur; sayfadan çıkınca ses de biter. */
@Composable
internal fun RoomListen() {
    val container = (LocalContext.current.applicationContext as MuzikApp).container
    val owner = LocalLifecycleOwner.current
    val haptics = rememberHaptics()
    DisposableEffect(Unit) { onDispose { RoomPlay.on = false } }
    LaunchedEffect(RoomPlay.on) {
        if (!RoomPlay.on) return@LaunchedEffect
        if (container.playing.value) container.playerConnection.togglePlay()
        RoomPlay.held = false
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val demo = RoomDemo()
            try {
                if (!demo.start()) {
                    RoomPlay.on = false
                    return@repeatOnLifecycle
                }
                val start = System.nanoTime()
                var turn = 0L
                while (true) {
                    val t = (System.nanoTime() - start) / 1e9f
                    if (!RoomPlay.held) {
                        // Dokunulmazsa kendi gezer, iki turda bir başka yere geçer.
                        RoomPlay.me = Offset(0.5f + 0.42f * sin(t * 1.0f), 0.45f + 0.40f * sin(t * 0.63f))
                        if ((t / 6f).toLong() != turn) {
                            turn = (t / 6f).toLong()
                            RoomPlay.index++
                        }
                    }
                    demo.tuning = RoomTuning(RoomPlay.place, RoomPlay.me.x, RoomPlay.me.y, 100)
                    delay(30)
                }
            } finally {
                demo.release()
            }
        }
    }
    val colors = ButtonDefaults.buttonColors(Color(News.ROOM.color).copy(alpha = 0.24f), Color.White)
    Button({ haptics.click(); RoomPlay.on = !RoomPlay.on }, Modifier.heightIn(min = 50.dp), shape = CircleShape, colors = colors) {
        Icon(painterResource(if (RoomPlay.on) R.drawable.ic_pause else R.drawable.ic_play), stringResource(R.string.news_room_stop).takeIf { RoomPlay.on }, Modifier.size(20.dp))
        if (!RoomPlay.on) Text(stringResource(R.string.news_room_listen), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleSmall)
    }
    if (RoomPlay.on) Button({ haptics.click(); RoomPlay.held = true; RoomPlay.index++ }, Modifier.padding(start = 0.dp).heightIn(min = 50.dp), shape = CircleShape, colors = colors) {
        Text(stringResource(RoomPlay.place.look.name), style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(R.drawable.ic_forward), stringResource(R.string.news_room_next), Modifier.padding(start = 8.dp).size(18.dp))
    }
}

/** Baş, sırayla iki kulağa gelen dalgalar ve altta çizilen eğri. */
@Composable
internal fun HearingShow(big: Boolean) {
    val time = clock(8)
    Canvas(Modifier.fillMaxSize()) {
        val inks = listOf(Color(0xFF5AB2FF), Color(0xFFFF7A8A))
        val middle = Offset(size.width / 2, size.height * (if (big) 0.29f else 0.225f))
        val head = (if (big) 58 else 40).dp.toPx()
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
        val box = Rect(28.dp.toPx(), size.height * (if (big) 0.47f else 0.335f), size.width - 28.dp.toPx(), size.height * (if (big) 0.61f else 0.435f))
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
internal fun CoversShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(7)
    val tile = minOf(maxWidth * (if (big) 0.44f else 0.36f), maxHeight * (if (big) 0.26f else 0.20f))
    val left = (maxWidth - tile) / 2
    val top = maxHeight * (if (big) 0.26f else 0.19f)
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
internal fun JamShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val inks = listOf(Color(0xFF6FD6FF), Color(0xFFC9A0FF))
    val row = minOf(maxHeight * (if (big) 0.105f else 0.088f), 76.dp)
    val wide = minOf(maxWidth - 56.dp, 380.dp)
    Column(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * (if (big) 0.17f else 0.13f)).width(wide), Arrangement.spacedBy(12.dp)) {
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
                translationY = maxHeight.toPx() * ((if (big) 0.70f else 0.54f) - 0.52f * x)
                alpha = if (part <= 0f || part >= 1f) 0f else sin(x * PI.toFloat())
                scaleX = 0.8f + 0.5f * x
                scaleY = scaleX
            },
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

/** Aygıtlar sırayla öne gelir; her birinde ekolayzır eğrisi kendi biçimine akar. */
@Composable
internal fun DeviceShow(big: Boolean) {
    val time = clock(9)
    val icons = listOf(R.drawable.ic_headphones, R.drawable.ic_speaker, R.drawable.ic_volume).map { painterResource(it) }
    Canvas(Modifier.fillMaxSize()) {
        val inks = listOf(Color(0xFF8BE8C4), Color(0xFFFFC36B), Color(0xFF9FB8FF))
        val curves = listOf(listOf(0.72f, 0.60f, 0.34f, 0.26f, 0.40f, 0.62f, 0.78f, 0.66f), listOf(0.30f, 0.42f, 0.62f, 0.70f, 0.60f, 0.44f, 0.34f, 0.28f), listOf(0.52f, 0.76f, 0.82f, 0.56f, 0.36f, 0.30f, 0.44f, 0.50f))
        val each = 3f
        val now = (time.value / each).toInt().coerceIn(0, 2)
        val next = (now + 1) % 3
        val go = if (Motion.enabled) ease(segment(time.value - now * each, 2.3f, 3f)) else 0f
        val turn = now + go
        val middle = Offset(size.width / 2, size.height * (if (big) 0.29f else 0.22f))
        val ink = lerp(inks[now], inks[next], go)
        val disc = (if (big) 62 else 44).dp.toPx()
        drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = 0.40f), Color.Transparent), middle, disc * 3.6f), disc * 3.6f, middle)
        // Üç aygıt bir çember üstünde döner; öndeki büyüktür.
        (0..2).map { i -> i to (i - turn) * 2 * PI.toFloat() / 3 }.sortedBy { cos(it.second) }.forEach { (i, angle) ->
            val near = 0.5f + 0.5f * cos(angle)
            val at = middle + Offset(sin(angle) * disc * 2.2f, -disc * 0.35f * (1 - near))
            val r = disc * (0.56f + 0.44f * near)
            drawCircle(lerp(Color(0xFF26262C), Color.White, near * near), r, at)
            translate(at.x - r * 0.5f, at.y - r * 0.5f) { with(icons[i]) { draw(Size(r, r), colorFilter = ColorFilter.tint(lerp(Color.White.copy(alpha = 0.7f), BrandInk, near * near))) } }
        }
        val box = Rect(30.dp.toPx(), size.height * (if (big) 0.45f else 0.33f), size.width - 30.dp.toPx(), size.height * (if (big) 0.60f else 0.43f))
        fun at(i: Int) = Offset(box.left + box.width * i / 7f, box.bottom - box.height * com.eren.muzik.ui.motion.lerp(curves[now][i], curves[next][i], go))
        val path = Path().apply {
            moveTo(at(0).x, at(0).y)
            for (i in 1..7) ((at(i - 1).x + at(i).x) / 2).let { cubicTo(it, at(i - 1).y, it, at(i).y, at(i).x, at(i).y) }
        }
        val fill = Path().apply { addPath(path); lineTo(box.right, box.bottom); lineTo(box.left, box.bottom); close() }
        drawPath(fill, Brush.verticalGradient(listOf(ink.copy(alpha = 0.34f), Color.Transparent), box.top, box.bottom))
        drawPath(path, ink, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in 0..7) drawCircle(Color.White, 5.5.dp.toPx(), at(i))
    }
}

/** Gösterilen düzen; elle seçilmezse sırayla değişir. */
private class Turning {
    var index by mutableIntStateOf(0)
    var held by mutableStateOf(false)
}

private val LookPlay = Turning()

/** Yeni tasarımlardan başlar; ilki zaten bilinen oynatıcı. */
private val PlayerPlay = Turning().apply { index = 1 }

/** Telefonun oynatıcısı altı tasarımla, sırayla. */
@Composable
internal fun PlayersShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val time = lookClock()
    val song = covers.firstOrNull { it.coverKey != null }
    val ink = rememberLookInk(song?.coverKey, song?.coverColor)
    LaunchedEffect(PlayerPlay.held) {
        while (!PlayerPlay.held) {
            delay(8_000)
            PlayerPlay.index = (PlayerPlay.index + 1) % PhoneLook.entries.size
        }
    }
    val wide = minOf(maxWidth * 0.5f, maxHeight * 0.42f * (PHONE_WIDE / PHONE_HIGH))
    AnimatedContent(PhoneLook.entries[PlayerPlay.index], Modifier.padding(top = maxHeight * 0.075f), transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(200)) }, label = "oynatıcı") { look ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(look.label), color = Color.White, style = MaterialTheme.typography.titleMedium)
            PhonePicture(look, ink, time, 0f, Modifier.width(wide))
        }
    }
}

/** Gösterilen oynatıcıyı burada seçme ve ötekine geçme. */
@Composable
internal fun PlayerChoice() {
    val settings = (LocalContext.current.applicationContext as MuzikApp).container.settings
    val chosen by settings.phoneLook.collectAsStateWithLifecycle(null)
    Choice(News.PLAYERS, PlayerPlay, PhoneLook.entries.size, chosen == PhoneLook.entries[PlayerPlay.index]) { settings.setPhoneLook(PhoneLook.entries[PlayerPlay.index]) }
}

/** Beş düzen sırayla: telefon açılır, oynatıcı açılır, kapanır. */
@Composable
internal fun LooksShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val time = lookClock()
    val song = covers.firstOrNull { it.coverKey != null }
    val ink = rememberLookInk(song?.coverKey, song?.coverColor)
    LaunchedEffect(LookPlay.held) {
        if (LookPlay.held) return@LaunchedEffect
        while (true) {
            delay(8_000)
            LookPlay.index = (LookPlay.index + 1) % LargeLook.entries.size
        }
    }
    val wide = minOf(maxWidth - 44.dp, maxHeight * (if (big) 0.36f else 0.27f))
    AnimatedContent(LargeLook.entries[LookPlay.index], Modifier.padding(top = maxHeight * 0.09f), transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(200)) }, label = "düzen") { look ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(look.label), color = Color.White, style = MaterialTheme.typography.titleMedium)
            LookPicture(look, ink, time, 0f, Modifier.width(wide))
        }
    }
}

/** Gösterilen düzeni burada seçme ve ötekine geçme. */
@Composable
internal fun LookChoice() {
    val settings = (LocalContext.current.applicationContext as MuzikApp).container.settings
    val chosen by settings.largeLook.collectAsStateWithLifecycle(null)
    Choice(News.LOOKS, LookPlay, LargeLook.entries.size, chosen == LargeLook.entries[LookPlay.index]) { settings.setLargeLook(LargeLook.entries[LookPlay.index]) }
}

@Composable
private fun Choice(item: News, play: Turning, count: Int, on: Boolean, onPick: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val colors = ButtonDefaults.buttonColors(Color(item.color).copy(alpha = 0.24f), Color.White)
    Button({ haptics.confirm(); play.held = true; scope.launch { onPick() } }, Modifier.heightIn(min = 50.dp), shape = CircleShape, colors = colors) {
        if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.padding(end = 8.dp).size(18.dp))
        Text(stringResource(if (on) R.string.look_picked else R.string.look_pick), style = MaterialTheme.typography.titleSmall)
    }
    Button({ haptics.click(); play.held = true; play.index = (play.index + 1) % count }, Modifier.heightIn(min = 50.dp), shape = CircleShape, colors = colors) {
        Icon(painterResource(R.drawable.ic_forward), stringResource(R.string.look_next), Modifier.size(18.dp))
    }
}
