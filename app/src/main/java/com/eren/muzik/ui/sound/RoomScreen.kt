package com.eren.muzik.ui.sound

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateOffsetAsState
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
import androidx.compose.runtime.State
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
import androidx.compose.ui.graphics.drawscope.clipRect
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
import kotlin.math.abs

/** Oda taklidi: yer seçilir, içinde gezilir; ses olduğun yere göre değişir. */
@Composable
fun RoomScreen(onBack: () -> Unit, viewModel: SoundViewModel = viewModel()) = PageColumn(stringResource(R.string.room_title), onBack) {
    val tuning = viewModel.room.collectAsStateWithLifecycle().value ?: return@PageColumn
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val shelf by viewModel.shelf.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
        RoomStage(tuning, playing, viewModel::setRoom, viewModel::togglePlay)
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
                    Choice(stringResource(name), abs(tuning.y - y) < 0.12f, Modifier.weight(1f)) { haptics.click(); viewModel.setRoom(tuning.copy(y = y)) }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                listOf(R.string.room_left to 0.08f, R.string.room_center to 0.5f, R.string.room_right to 0.92f).forEach { (name, x) ->
                    Choice(stringResource(name), abs(tuning.x - x) < 0.12f, Modifier.weight(1f)) { haptics.click(); viewModel.setRoom(tuning.copy(x = x)) }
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

/** Odanın kuşbakışı planı: üstte iki hoparlör, içinde sen. Halkalar hoparlörden yayılır, çizgiler duvardan dönüp sana gelir. */
@Composable
private fun RoomStage(tuning: RoomTuning, playing: Boolean, onChange: (RoomTuning) -> Unit, onPlay: () -> Unit) {
    val look = tuning.place.look
    val latest by rememberUpdatedState(tuning)
    val change by rememberUpdatedState(onChange)
    val haptics = rememberHaptics()
    val label = stringResource(R.string.room_stage)
    var held by remember { mutableStateOf<Offset?>(null) }
    val spot = animateOffsetAsState(held ?: Offset(tuning.x, tuning.y), if (held != null) Motion.fastSpatial() else Motion.defaultSpatial(), label = "yerin")
    val wave = if (playing && tuning.on) rememberWave() else remember { mutableFloatStateOf(0.35f) }
    Box(
        Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(32.dp))
            .background(Brush.verticalGradient(listOf(look.deep, Color(0xFF0D0D10)))),
    ) {
       
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = label }
                .pointerInput(tuning.place) {
                    if (tuning.place == RoomPlace.OFF) return@pointerInput
                    val room = roomArea(tuning.place, size.toSize(), 14.dp.toPx())
                    fun place(at: Offset) = Offset(((at.x - room.left) / room.width).coerceIn(0f, 1f), ((at.y - room.top) / room.height - FRONT).div(1 - FRONT).coerceIn(0f, 1f))
                    detectDragGestures(
                        onDragStart = { held = place(it); haptics.tick() },
                        onDragEnd = { held = null; haptics.click() }, onDragCancel = { held = null },
                    ) { one, _ ->
                        one.consume()
                        val now = place(one.position)
                        held = now
                        change(latest.copy(x = now.x, y = now.y))
                    }
                }
                .pointerInput(tuning.place) {
                    if (tuning.place == RoomPlace.OFF) return@pointerInput
                    val room = roomArea(tuning.place, size.toSize(), 14.dp.toPx())
                    detectTapGestures {
                        haptics.click()
                        change(latest.copy(x = ((it.x - room.left) / room.width).coerceIn(0f, 1f), y = ((it.y - room.top) / room.height - FRONT).div(1 - FRONT).coerceIn(0f, 1f)))
                    }
                },
        ) {
            val room = roomArea(tuning.place, size, 14.dp.toPx())
            roomPlan(tuning.place, room)
            roomSound(room, spot.value, wave.value, tuning)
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

internal fun DrawScope.roomSound(room: Rect, me: Offset, wave: Float, tuning: RoomTuning) {
    if (tuning.place == RoomPlace.OFF) return
    val ear = Offset(room.left + room.width * (0.05f + 0.9f * me.x), room.top + room.height * (FRONT + (0.96f - FRONT) * me.y))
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
            drawLine(Color.White.copy(alpha = 0.75f), box, ear, 2.dp.toPx())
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
    // Sen: kulaklıklı bir baş, hoparlöre dönük.
    val r = 15.dp.toPx()
    drawCircle(Color.White, r * 1.75f, ear, alpha = 0.22f)
    drawCircle(Color.White, r, ear)
    val ink = Color(0xFF17171B)
    drawArc(ink, 180f, 180f, false, ear - Offset(r * 0.62f, r * 0.62f), Size(r * 1.24f, r * 1.24f), style = Stroke(r * 0.2f))
    for (one in listOf(-1, 1)) drawRoundRect(ink, ear + Offset(one * r * 0.62f - r * 0.17f, -r * 0.08f), Size(r * 0.34f, r * 0.62f), CornerRadius(r * 0.17f))
}
