package com.eren.muzik.ui.sound

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.player.RoomPlace
import com.eren.muzik.player.RoomShelf
import com.eren.muzik.player.RoomTuning
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.settings.PageColumn
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs

/** Oda taklidi: yer seçilir, içinde gezilir; ses olduğun yere göre değişir. */
@Composable
fun RoomScreen(onBack: () -> Unit, viewModel: SoundViewModel = viewModel()) = PageColumn(stringResource(R.string.room_title), onBack) {
    val tuning = viewModel.room.collectAsStateWithLifecycle().value ?: return@PageColumn
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val shelf by viewModel.shelf.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val walk = remember { RoomWalk(Offset(tuning.x, tuning.y)) }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
        RoomStage(tuning, walk, playing, viewModel::setRoom, viewModel::togglePlay)
        Column(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(tuning.place.look.name), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(tuning.place.look.note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        if (tuning.place != RoomPlace.OFF) ShelfButton(shelf, tuning) { haptics.click(); viewModel.toggleShelf(tuning) }
    }
    val pages = rememberScrollState()
    Row(Modifier.fillMaxWidth().horizontalScroll(pages).padding(16.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
        RoomPlace.entries.filter { it != RoomPlace.OFF }.forEach { place ->
            RoomCard(place, place == tuning.place, Modifier.width(98.dp)) {
                haptics.click()
                viewModel.setRoom(if (place == tuning.place) tuning.copy(place = RoomPlace.OFF) else tuning.copy(place = place))
            }
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
        if (tuning.place != RoomPlace.OFF) {
            // Sürüklemenin düğme karşılığı.
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                listOf(R.string.room_front to 0.1f, R.string.room_middle to 0.45f, R.string.room_back to 0.95f).forEach { (name, y) ->
                    Choice(stringResource(name), abs(tuning.y - y) < 0.12f, Modifier.weight(1f)) { haptics.click(); walk.go(Offset(walk.goal.x, y)) }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                listOf(R.string.room_left to 0.08f, R.string.room_center to 0.5f, R.string.room_right to 0.92f).forEach { (name, x) ->
                    Choice(stringResource(name), abs(tuning.x - x) < 0.12f, Modifier.weight(1f)) { haptics.click(); walk.go(Offset(x, walk.goal.y)) }
                }
            }
            PercentSlider(stringResource(R.string.room_amount), tuning.amount, { viewModel.setRoom(tuning.copy(amount = it)) }, Modifier.padding(horizontal = 6.dp))
        }
        Text(stringResource(R.string.room_about), Modifier.padding(6.dp, 0.dp, 6.dp, 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/** Yeri ses efektlerinin yanına koyar ya da oradan çıkarır. */
@Composable
private fun ShelfButton(shelf: RoomShelf, room: RoomTuning, onClick: () -> Unit) {
    val on = shelf.has(room.place)
    val first = shelf.rooms.firstOrNull()?.takeIf { !on && shelf.rooms.size >= RoomShelf.MOST }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.09f)).toggleable(on, role = Role.Switch) { onClick() }.padding(18.dp, 12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.room_shelf), style = MaterialTheme.typography.titleSmall)
            Text(
                first?.let { stringResource(R.string.room_shelf_full, stringResource(it.place.look.name)) } ?: stringResource(if (on) R.string.room_shelf_on else R.string.room_shelf_off),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(on, null)
    }
}

@Composable
private fun RoomCard(place: RoomPlace, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = if (on) 0.22f else 0.08f))
        .then(if (on) Modifier.border(2.dp, Color.White, RoundedCornerShape(22.dp)) else Modifier).toggleable(on, role = Role.Checkbox) { onClick() }.padding(8.dp, 10.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    Canvas(Modifier.fillMaxWidth().height(82.dp)) { roomPlan(place, roomArea(place, size, 2.dp.toPx())) }
    Text(stringResource(place.look.name), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * Odanın kuşbakışı planı: hoparlörler ve içinde sen. Halkalar hoparlörden yayılır, çizgiler duvardan dönüp sana gelir.
 * Dokununca oraya yürürsün; ses de yol boyunca seninle değişir.
 */
@Composable
private fun RoomStage(tuning: RoomTuning, walk: RoomWalk, playing: Boolean, onChange: (RoomTuning) -> Unit, onPlay: () -> Unit) {
    val look = tuning.place.look
    val latest by rememberUpdatedState(tuning)
    val change by rememberUpdatedState(onChange)
    val haptics = rememberHaptics()
    val label = stringResource(R.string.room_stage)
    // Yer değişince eski plan öne doğru erir, yenisi arkadan gelir.
    val swap = remember { Animatable(1f) }
    var before by remember { mutableStateOf(tuning.place) }
    var shown by remember { mutableStateOf(tuning.place) }
    LaunchedEffect(tuning.place) {
        if (tuning.place == shown) return@LaunchedEffect
        before = shown
        shown = tuning.place
        swap.snapTo(0f)
        swap.animateTo(1f, tween(if (Motion.enabled) 520 else 150, easing = FastOutSlowInEasing))
    }
    val top by animateColorAsState(look.deep, tween(520), label = "zemin")
    // Raftan ya da başka yerden değişen yer.
    LaunchedEffect(tuning.x, tuning.y) { if (!walk.busy && (Offset(tuning.x, tuning.y) - walk.goal).getDistance() > 0.02f) walk.go(Offset(tuning.x, tuning.y)) }
    LaunchedEffect(Unit) {
        var last = 0L
        var told = 0L
        while (true) {
            if (!walk.busy) {
                last = 0L
                while (!walk.busy) delay(24)
            }
            withFrameNanos { now ->
                if (Motion.enabled) walk.step(if (last == 0L) 0.016f else (now - last) / 1e9f, 1.35f) else walk.jump(walk.goal)
                last = now
                // Ses saniyede on altı kez yeni yerden hesaplanır; varınca son yer kesin yazılır.
                val far = (Offset(latest.x, latest.y) - walk.at).getDistance()
                if (latest.place != RoomPlace.OFF && (far > 0.004f && now - told > 60_000_000 || walk.at == walk.goal && far > 0)) {
                    told = now
                    change(latest.copy(x = walk.at.x, y = walk.at.y))
                }
            }
        }
    }
    val wave = if (playing && tuning.on) rememberWave() else remember { mutableFloatStateOf(0.35f) }
    Box(
        Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(32.dp))
            .background(Brush.verticalGradient(listOf(top, Color(0xFF0D0D10)))),
    ) {
       
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = label }
                .pointerInput(tuning.place) {
                    if (tuning.place == RoomPlace.OFF) return@pointerInput
                    val room = roomArea(tuning.place, size.toSize(), 14.dp.toPx())
                    fun place(at: Offset) = Offset(((at.x - room.left) / room.width).coerceIn(0f, 1f), ((at.y - room.top) / room.height - FRONT).div(1 - FRONT).coerceIn(0f, 1f))
                    detectDragGestures(
                        onDragStart = { walk.hold(place(it)); haptics.tick() },
                        onDragEnd = { walk.release(); haptics.click() }, onDragCancel = { walk.release() },
                    ) { one, _ ->
                        one.consume()
                        walk.hold(place(one.position))
                    }
                }
                .pointerInput(tuning.place) {
                    if (tuning.place == RoomPlace.OFF) return@pointerInput
                    val room = roomArea(tuning.place, size.toSize(), 14.dp.toPx())
                    detectTapGestures {
                        haptics.click()
                        walk.go(Offset(((it.x - room.left) / room.width).coerceIn(0f, 1f), ((it.y - room.top) / room.height - FRONT).div(1 - FRONT).coerceIn(0f, 1f)))
                    }
                },
        ) {
            val part = swap.value
            fun stage(place: RoomPlace, grown: Float, clear: Float, draw: DrawScope.(Rect) -> Unit) {
                if (clear <= 0.01f) return
                val room = roomArea(place, size, 14.dp.toPx())
                if (clear >= 0.999f) return draw(room)
                drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = clear })
                scale(grown, room.center) { draw(room) }
                drawContext.canvas.restore()
            }
            if (part < 1) stage(before, 1 + 0.14f * part, 1 - part * 1.6f) { roomPlan(before, it) }
            stage(shown, 0.86f + 0.14f * part, (part * 1.5f - 0.2f).coerceIn(0f, 1f)) {
                roomPlan(shown, it)
                roomSound(it, walk.at, wave.value, tuning.copy(place = shown), walk)
            }
            // Oda değişirken dinleyen kaybolmaz, yeni plandaki yerine kayar.
            if (shown != RoomPlace.OFF) {
                val to = roomSpot(roomArea(shown, size, 14.dp.toPx()), walk.at)
                val from = if (before == RoomPlace.OFF) to else roomSpot(roomArea(before, size, 14.dp.toPx()), walk.at)
                roomListener(from + (to - from) * part, walk)
            }
        }
        if (tuning.place == RoomPlace.OFF) Text(
            stringResource(R.string.room_pick), Modifier.align(Alignment.Center).padding(40.dp), Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        ) else {
            IconAction(R.drawable.ic_close, stringResource(R.string.room_close), { haptics.click(); onChange(tuning.copy(place = RoomPlace.OFF)) }, Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.32f), CircleShape), tint = Color.White)
        }
        IconAction(
            if (playing) R.drawable.ic_pause else R.drawable.ic_play, stringResource(if (playing) R.string.pause else R.string.play), { haptics.click(); onPlay() },
            Modifier.align(Alignment.BottomEnd).padding(12.dp).background(Color.White, CircleShape), tint = Color.Black,
        )
    }
}

@Composable
private fun rememberWave(): State<Float> = rememberInfiniteTransition(label = "ses").animateFloat(0f, 1f, infiniteRepeatable(tween(1_600, easing = LinearEasing), RepeatMode.Restart), label = "halka")

/** Hoparlörlerin durduğu şerit; buraya girilmez. */
private const val FRONT = 0.16f

/** Odadaki yerin plandaki karşılığı. */
private fun roomSpot(room: Rect, at: Offset) = Offset(room.left + room.width * (0.05f + 0.9f * at.x), room.top + room.height * (FRONT + (0.96f - FRONT) * at.y))

/** [walk] verilirse yalnız ses ve ayak izleri çizilir; dinleyen [roomListener] ile en üste. */
internal fun DrawScope.roomSound(room: Rect, me: Offset, wave: Float, tuning: RoomTuning, walk: RoomWalk? = null) {
    if (tuning.place == RoomPlace.OFF) return
    val ear = roomSpot(room, me)
    val strength = tuning.amount / 100f
    clipRect(room.left, room.top, room.right, room.bottom) {
        // Sahnedeki çalgılar küçük çizilir, yan yana sığsınlar.
        val big = if (tuning.place.spec.speakers.size > 4) 0.45f else 1f
        for (speaker in tuning.place.spec.speakers) {
            val x = speaker.x.toFloat()
            val y = speaker.y.toFloat()
            // Planın ön şeridi olduğundan geniştir; hoparlörler dinleyenle aynı ölçüde yerleşir.
            val box = Offset(room.left + room.width * x, room.top + room.height * if (y <= 0.1f) 0.07f else (FRONT + (0.96f - FRONT) * (y - 0.2f) / 0.74f).coerceIn(0.07f, 0.95f))
            repeat(3) { i ->
                val part = (wave + i / 3f) % 1f
                drawCircle(Color.White, part * room.width * 0.75f, box, alpha = (1 - part) * 0.34f, style = Stroke(2.dp.toPx()))
            }
            // Yakındaki hoparlörün çizgisi kalın ve parlak: en çok onu duyarsın.
            val near = (1 - (ear - box).getDistance() / (room.height * 0.9f)).coerceIn(0f, 1f)
            drawLine(Color.White.copy(alpha = 0.4f + 0.55f * near), box, ear, (1.2f + 2.6f * near).dp.toPx(), StrokeCap.Round)
            // Sahne kalabalıksa yalnız uçtakilerin yansıması çizilir, plan çizgiye boğulmasın.
            if (big < 1 && x in 0.3f..0.7f) { drawRoundRect(Color(0xFF141418), box - Offset(15.dp.toPx(), 10.dp.toPx()) * big, Size(30.dp.toPx(), 20.dp.toPx()) * big, CornerRadius(6.dp.toPx() * big)); drawCircle(Color.White, 5.5.dp.toPx() * big, box, style = Stroke(2.dp.toPx() * big)); continue }
            // Duvardan dönen yollar: hoparlörün aynadaki eşinden çekilen çizginin duvara değdiği yer.
            val side = if (x < 0.5f) room.left else room.right
            val mirror = Offset(2 * side - box.x, box.y)
            val hit = Offset(side, mirror.y + (ear.y - mirror.y) * ((side - mirror.x) / (ear.x - mirror.x)))
            val floor = Offset(box.x, 2 * room.bottom - box.y)
            val low = Offset(floor.x + (ear.x - floor.x) * ((room.bottom - floor.y) / (ear.y - floor.y)), room.bottom)
            for (turn in listOf(hit, low)) {
                val color = Color.White.copy(alpha = 0.12f + 0.3f * strength * tuning.place.bounce.toFloat())
                drawLine(color, box, turn, 1.4.dp.toPx())
                drawLine(color, turn, ear, 1.4.dp.toPx())
                // Yolda ilerleyen ses.
                val first = (turn - box).getDistance()
                val way = wave * (first + (ear - turn).getDistance())
                val dot = if (way < first) box + (turn - box) * (way / first.coerceAtLeast(1f)) else turn + (ear - turn) * ((way - first) / (ear - turn).getDistance().coerceAtLeast(1f))
                drawCircle(Color.White, 2.6.dp.toPx(), dot, alpha = 0.8f)
            }
            drawRoundRect(Color(0xFF141418), box - Offset(15.dp.toPx(), 10.dp.toPx()) * big, Size(30.dp.toPx(), 20.dp.toPx()) * big, CornerRadius(6.dp.toPx() * big))
            drawCircle(Color.White, 5.5.dp.toPx() * big * (1 + 0.12f * (1 - wave)), box, style = Stroke(2.dp.toPx() * big))
        }
    }
    // Ayak izleri, arkada kalanlar silinerek.
    walk?.prints?.forEach { print ->
        val clear = (1 - print.age / RoomWalk.LASTS).coerceIn(0f, 1f)
        val foot = roomSpot(room, print.at)
        rotate(print.turn * 180 / PI.toFloat(), foot) {
            val aside = (if (print.left) -4.2f else 4.2f).dp.toPx()
            drawOval(Color.White, foot + Offset(aside - 2.1.dp.toPx(), -4.6.dp.toPx()), Size(4.2.dp.toPx(), 6.6.dp.toPx()), alpha = clear * 0.8f)
            drawOval(Color.White, foot + Offset(aside - 1.6.dp.toPx(), 2.8.dp.toPx()), Size(3.2.dp.toPx(), 3.2.dp.toPx()), alpha = clear * 0.8f)
        }
    }
    if (walk == null) roomListener(ear, null)
}

/** Dinleyen, [ear] noktasında. */
private fun DrawScope.roomListener(ear: Offset, walk: RoomWalk?) {
    val lift = walk?.lift ?: 0f
    walk?.landing?.let { if (it < 1f) drawCircle(Color.White, (16 + 34 * it).dp.toPx(), ear, alpha = (1 - it) * (1 - it) * 0.7f, style = Stroke((3 - 2 * it).dp.toPx())) }
    // Sen: kulaklıklı bir baş, hoparlöre dönük. Tutulunca yerden kalkar, gölgesi altında kalır; yürürken gidişe eğilir.
    val r = 15.dp.toPx() * (1 + 0.24f * lift)
    val head = ear - Offset(0f, 9.dp.toPx() * lift)
    if (lift > 0.01f) drawOval(Color.Black, ear + Offset(-r * 0.9f, r * 0.45f), Size(r * 1.8f, r * 0.8f), alpha = 0.34f * lift.coerceAtMost(1f))
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.34f + 0.2f * lift), Color.Transparent), head, r * (2.1f + 0.5f * lift)), r * (2.1f + 0.5f * lift), head)
    rotate(walk?.lean ?: 0f, head + Offset(0f, r)) {
        drawCircle(Color.White, r, head)
        val ink = Color(0xFF17171B)
        drawArc(ink, 180f, 180f, false, head - Offset(r * 0.62f, r * 0.62f), Size(r * 1.24f, r * 1.24f), style = Stroke(r * 0.2f))
        for (one in listOf(-1, 1)) drawRoundRect(ink, head + Offset(one * r * 0.62f - r * 0.17f, -r * 0.08f), Size(r * 0.34f, r * 0.62f), CornerRadius(r * 0.17f))
    }
}
