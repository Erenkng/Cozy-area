package com.eren.muzik.ui.sound

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.player.RoomPlace
import com.eren.muzik.player.RoomShelf
import com.eren.muzik.player.RoomTuning
import com.eren.muzik.player.SceneTuning
import com.eren.muzik.player.SoundScene
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.settings.Item
import com.eren.muzik.ui.motion.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val SoundScene.label
    get() = when (this) {
        SoundScene.OFF -> R.string.scene_off
        SoundScene.POCKET -> R.string.scene_pocket
        SoundScene.VINYL -> R.string.scene_vinyl
        SoundScene.TAPE -> R.string.scene_tape
        SoundScene.RADIO -> R.string.scene_radio
        SoundScene.STAGE -> R.string.scene_stage
        SoundScene.FAR -> R.string.scene_far
        SoundScene.WATER -> R.string.scene_water
        SoundScene.ORBIT -> R.string.scene_orbit
    }

private val SoundScene.note
    get() = when (this) {
        SoundScene.OFF -> R.string.scene_off_note
        SoundScene.POCKET -> R.string.scene_pocket_note
        SoundScene.VINYL -> R.string.scene_vinyl_note
        SoundScene.TAPE -> R.string.scene_tape_note
        SoundScene.RADIO -> R.string.scene_radio_note
        SoundScene.STAGE -> R.string.scene_stage_note
        SoundScene.FAR -> R.string.scene_far_note
        SoundScene.WATER -> R.string.scene_water_note
        SoundScene.ORBIT -> R.string.scene_orbit_note
    }

/** Ses efektleri: dokunulan hemen duyulur, panel açık kalır ki denenebilsin. */
@Composable
internal fun SceneSheet(
    tuning: SceneTuning, onChange: (SceneTuning) -> Unit, room: RoomTuning, shelf: RoomShelf, onChangeRoom: (RoomTuning) -> Unit, onRoom: () -> Unit, onDismiss: () -> Unit,
) = SongSheet(onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 16.dp), Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.scene_title), Modifier.padding(6.dp, 0.dp), style = MaterialTheme.typography.titleMedium)
        SceneChoice(tuning, onChange, room, shelf, onChangeRoom, onRoom)
        Column(Modifier.clip(RoundedCornerShape(24.dp))) {
            Item(stringResource(R.string.room_title), if (room.place == RoomPlace.OFF) stringResource(R.string.room_item) else stringResource(R.string.room_now, stringResource(room.place.look.name)), onRoom)
        }
    }
}

/** Dokuz efekt ve seçilen üç oda. En çok iki efekt birleşir, oda da üstüne eklenir. Altında her birinin ne kadar duyulacağı. */
@Composable
internal fun SceneChoice(
    tuning: SceneTuning, onChange: (SceneTuning) -> Unit, room: RoomTuning, shelf: RoomShelf, onChangeRoom: (RoomTuning) -> Unit, /** Oda taklidi sayfası. */ onRooms: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val haptics = rememberHaptics()
    SoundScene.entries.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { scene ->
                val on = if (scene == SoundScene.OFF) tuning.scene == SoundScene.OFF && room.place == RoomPlace.OFF else tuning.has(scene)
                Tile(stringResource(scene.label), on, Modifier.weight(1f), {
                    haptics.click()
                    onChange(tuning.tap(scene))
                    // Kapalı, sesin hiç değişmemesi demektir.
                    if (scene == SoundScene.OFF && room.place != RoomPlace.OFF) onChangeRoom(room.copy(place = RoomPlace.OFF))
                }) { ink -> SceneArt(scene, ink, Modifier.size(38.dp)) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        shelf.rooms.forEach { one ->
            key(one.place) {
                val on = room.place == one.place
                Tile(stringResource(one.place.look.name), on, Modifier.weight(1f), { haptics.click(); onChangeRoom(if (on) room.copy(place = RoomPlace.OFF) else one) }) {
                    Canvas(Modifier.size(38.dp, 42.dp)) { roomPlan(one.place, roomArea(one.place, size, 0f)) }
                }
            }
        }
        if (shelf.rooms.size < RoomShelf.MOST) {
            Tile(stringResource(R.string.room_shelf_new), null, Modifier.weight(1f), { haptics.click(); onRooms() }) { ink -> Icon(painterResource(R.drawable.ic_add), null, Modifier.size(28.dp), ink) }
            repeat(RoomShelf.MOST - 1 - shelf.rooms.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text(
        when {
            tuning.scene == SoundScene.OFF && room.place != RoomPlace.OFF -> stringResource(room.place.look.note)
            tuning.scene == SoundScene.OFF -> stringResource(R.string.scene_off_note)
            tuning.second == SoundScene.OFF -> stringResource(tuning.scene.note) + "\n" + stringResource(R.string.scene_add)
            else -> stringResource(R.string.scene_both, stringResource(tuning.scene.label), stringResource(tuning.second.label))
        },
        Modifier.padding(6.dp, 2.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
    listOf(tuning.scene to tuning.amount, tuning.second to tuning.secondAmount).forEach { (scene, amount) ->
        // Kaydırıcı efektiyle birlikte yer değiştirir.
        if (scene != SoundScene.OFF) key(scene) {
            PercentSlider(stringResource(scene.label), amount, { onChange(tuning.with(scene, it)) }, Modifier.padding(horizontal = 6.dp))
        }
    }
    if (room.place != RoomPlace.OFF) key(room.place) {
        PercentSlider(stringResource(room.place.look.name), room.amount, { onChangeRoom(room.copy(amount = it)) }, Modifier.padding(horizontal = 6.dp))
    }
}

/** Seçilince beyaza dönen kare. [on] null ise seçilmez, yalnız dokunulur. */
@Composable
private fun Tile(name: String, on: Boolean?, modifier: Modifier, onClick: () -> Unit, art: @Composable (Color) -> Unit) {
    val lit by animateFloatAsState(if (on == true) 1f else 0f, Motion.defaultEffects(), label = "efekt")
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).drawBehind { drawRect(lerp(Ink.copy(alpha = 0.10f), Ink, lit)) }
            .then(if (on == null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.toggleable(on, role = Role.Checkbox) { onClick() }).height(108.dp).padding(6.dp, 10.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        val ink = lerp(Ink, OnSolid, lit)
        art(ink)
        Text(name, color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Efektin küçük resmi; mini oynatıcının düğmesi de budur. */
@Composable
internal fun SceneArt(scene: SoundScene, ink: Color, modifier: Modifier) = Box(modifier) { Canvas(Modifier.matchParentSize()) { art(scene, ink) } }

/** 24'lük karede çizilir. */
private fun DrawScope.art(scene: SoundScene, ink: Color) {
    val u = size.minDimension / 24f
    val line = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun at(x: Float, y: Float) = Offset(x * u, y * u)
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(ink, at(x, y), Size(w * u, h * u), CornerRadius(r * u), line)
    fun ring(x: Float, y: Float, r: Float) = drawCircle(ink, r * u, at(x, y), style = line)
    fun dot(x: Float, y: Float, r: Float) = drawCircle(ink, r * u, at(x, y))
    fun stroke(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(ink, at(x0, y0), at(x1, y1), line.width, StrokeCap.Round)
    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float) = drawArc(ink, from, sweep, false, at(x - r, y - r), Size(2 * r * u, 2 * r * u), style = line)
    when (scene) {
        SoundScene.OFF -> { ring(12f, 12f, 8.5f); stroke(6.2f, 6.2f, 17.8f, 17.8f) }
        SoundScene.POCKET -> { box(5.5f, 2.5f, 13f, 19f, 3f); box(8.5f, 5.3f, 7f, 4.2f, 0.8f); ring(12f, 15.4f, 3.1f) }
        SoundScene.VINYL -> { ring(12f, 12f, 9f); arc(12f, 12f, 5.8f, 200f, 70f); arc(12f, 12f, 5.8f, 20f, 70f); dot(12f, 12f, 2.2f) }
        SoundScene.TAPE -> { box(2.5f, 5f, 19f, 14f, 2.5f); ring(8f, 11.5f, 1.9f); ring(16f, 11.5f, 1.9f); stroke(8.5f, 18.6f, 9.6f, 16f); stroke(9.6f, 16f, 14.4f, 16f); stroke(14.4f, 16f, 15.5f, 18.6f) }
        SoundScene.RADIO -> { box(2.5f, 8.5f, 19f, 12f, 2.5f); stroke(6f, 8.2f, 16.5f, 3f); ring(8f, 14.5f, 2.6f); stroke(14f, 12.6f, 18f, 12.6f); stroke(14f, 16.4f, 18f, 16.4f) }
        SoundScene.STAGE -> {
            stroke(2.8f, 20.5f, 21.2f, 20.5f)
            stroke(5f, 3.2f, 3.8f, 16.5f); stroke(5f, 3.2f, 11f, 16.5f)
            stroke(19f, 3.2f, 13f, 16.5f); stroke(19f, 3.2f, 20.2f, 16.5f)
        }
        SoundScene.FAR -> { dot(4.8f, 12f, 2f); arc(4.8f, 12f, 6f, -42f, 84f); arc(4.8f, 12f, 10.6f, -38f, 76f); arc(4.8f, 12f, 15.4f, -34f, 68f) }
        SoundScene.WATER -> repeat(3) { row ->
            val path = Path()
            for (i in 0..24) {
                val x = 2.5f + 19f * i / 24
                val y = 6.5f + row * 5.5f + 1.5f * sin(i / 24f * 4 * PI.toFloat())
                if (i == 0) path.moveTo(x * u, y * u) else path.lineTo(x * u, y * u)
            }
            drawPath(path, ink, style = line)
        }
        SoundScene.ORBIT -> {
            ring(12f, 12f, 3.4f)
            arc(12f, 12f, 9f, -20f, 285f)
            val end = -32f * PI.toFloat() / 180
            dot(12f + 9f * cos(end), 12f + 9f * sin(end), 2f)
        }
    }
}
