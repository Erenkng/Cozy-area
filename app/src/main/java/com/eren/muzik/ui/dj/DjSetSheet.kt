package com.eren.muzik.ui.dj

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.dj.DjSet
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import kotlin.math.roundToInt

/** Hazır gidişler; hepsi parmakla değiştirilebilir. */
private enum class Shape(val label: Int, val points: List<Float>) {
    PARTY(R.string.set_shape_party, listOf(0.35f, 0.45f, 0.58f, 0.7f, 0.85f, 0.95f, 0.9f, 0.7f, 0.45f)),
    RISE(R.string.set_shape_rise, listOf(0.2f, 0.28f, 0.37f, 0.46f, 0.56f, 0.66f, 0.77f, 0.88f, 0.97f)),
    FALL(R.string.set_shape_fall, listOf(0.85f, 0.8f, 0.72f, 0.62f, 0.5f, 0.38f, 0.27f, 0.17f, 0.1f)),
    WAVE(R.string.set_shape_wave, listOf(0.35f, 0.65f, 0.85f, 0.6f, 0.35f, 0.6f, 0.88f, 0.65f, 0.35f)),
}

private val DjSet.Kind.label: Int
    get() = when (this) {
        DjSet.Kind.CURVE -> R.string.set_curve
        DjSet.Kind.TIMED -> R.string.set_timed
        DjSet.Kind.JOURNEY -> R.string.set_journey
        DjSet.Kind.SLEEP -> R.string.set_sleep
        DjSet.Kind.RUN -> R.string.set_run
        DjSet.Kind.HOOKS -> R.string.set_hooks
    }

private val DjSet.Kind.note: Int
    get() = when (this) {
        DjSet.Kind.CURVE -> R.string.set_curve_note
        DjSet.Kind.TIMED -> R.string.set_timed_note
        DjSet.Kind.JOURNEY -> R.string.set_journey_note
        DjSet.Kind.SLEEP -> R.string.set_sleep_note
        DjSet.Kind.RUN -> R.string.set_run_note
        DjSet.Kind.HOOKS -> R.string.set_hooks_note
    }

/** Set kurma: gidiş, süre, varılacak şarkı, uyku ya da koşu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DjSetSheet(viewModel: DjViewModel, onBuild: (DjSet) -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 20.dp), Arrangement.spacedBy(16.dp),
) {
    var kind by rememberSaveable { mutableStateOf(DjSet.Kind.CURVE) }
    var points by remember { mutableStateOf(Shape.PARTY.points) }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    var short by rememberSaveable { mutableIntStateOf(20) }
    var sleep by rememberSaveable { mutableIntStateOf(40) }
    var pace by rememberSaveable { mutableIntStateOf(160) }
    var goal by remember { mutableStateOf<SongListItem?>(null) }
    Text(stringResource(R.string.set_title), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.titleLarge)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        DjSet.Kind.entries.forEach { one -> Chip(stringResource(one.label), one == kind) { kind = one } }
    }
    Text(stringResource(kind.note), Modifier.padding(horizontal = 6.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    Crossfade(kind, label = "set") { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (shown) {
                DjSet.Kind.CURVE -> {
                    CurveEditor(points) { points = it }
                    FlowRow(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Shape.entries.forEach { shape -> Chip(stringResource(shape.label), shape.points == points) { points = shape.points } } }
                    Amount(stringResource(R.string.set_minutes, minutes), minutes, 20..180, 10) { minutes = it }
                }
                DjSet.Kind.TIMED -> Amount(stringResource(R.string.set_minutes, minutes), minutes, 15..180, 5) { minutes = it }
                DjSet.Kind.HOOKS -> Amount(stringResource(R.string.set_minutes_songs, short, (short * 60_000L / DjSet.HOOK_MS).toInt()), short, 5..60, 5) { short = it }
                DjSet.Kind.JOURNEY -> GoalPicker(viewModel, goal) { goal = it }
                DjSet.Kind.SLEEP -> Amount(stringResource(R.string.set_minutes, sleep), sleep, 15..90, 5) { sleep = it }
                DjSet.Kind.RUN -> {
                    Amount(stringResource(R.string.set_pace, pace), pace, 130..190, 5) { pace = it }
                    var allowed by remember { mutableStateOf(viewModel.stepsAllowed) }
                    val ask = rememberLauncherForActivityResult(RequestPermission()) { allowed = it }
                    if (viewModel.stepsWork) Column(Modifier.clip(RoundedCornerShape(24.dp))) {
                        SwitchItem(stringResource(R.string.set_steps), stringResource(R.string.set_steps_note), allowed) { if (it) ask.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
                    }
                }
            }
        }
    }
    val ready = kind != DjSet.Kind.JOURNEY || goal != null
    Button(
        {
            onBuild(
                when (kind) {
                    DjSet.Kind.CURVE -> DjSet(kind, minutes, points)
                    DjSet.Kind.TIMED -> DjSet(kind, minutes)
                    DjSet.Kind.HOOKS -> DjSet(kind, short)
                    DjSet.Kind.JOURNEY -> DjSet(kind, goal = goal?.id)
                    DjSet.Kind.SLEEP -> DjSet.sleep(sleep)
                    DjSet.Kind.RUN -> DjSet(kind, pace = pace)
                },
            )
        },
        Modifier.fillMaxWidth().heightIn(min = 58.dp), ready, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk),
    ) { Text(stringResource(R.string.set_start), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.10f)).selectable(on, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center,
) { Text(text, color = if (on) BrandInk else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1) }

@Composable
private fun Amount(title: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) = Column(Modifier.padding(horizontal = 6.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Slider(
        value.toFloat(), { onChange((it / step).roundToInt() * step) }, Modifier.semantics { contentDescription = title }, valueRange = range.first.toFloat()..range.last.toFloat(),
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.18f)),
    )
}

private val Calm = Color(0xFF7FB6FF)
private val Wild = Color(0xFFFF8A5C)

/** Setin gidişi: yukarısı hareketli, aşağısı sakin. [done] ne kadarı çalındı, 0-1; verilmezse hepsi parlak. */
internal fun DrawScope.drawCurve(points: List<Float>, done: Float? = null) {
    if (points.size < 2) return
    fun at(i: Int) = Offset(size.width * i / (points.size - 1), size.height * (0.92f - 0.84f * points[i]))
    val line = Path().apply {
        moveTo(at(0).x, at(0).y)
        for (i in 1 until points.size) ((at(i - 1).x + at(i).x) / 2).let { cubicTo(it, at(i - 1).y, it, at(i).y, at(i).x, at(i).y) }
    }
    val fill = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
    val colors = Brush.verticalGradient(listOf(Wild, Calm))
    fun draw(alpha: Float) {
        drawPath(fill, colors, alpha = 0.22f * alpha)
        drawPath(line, colors, alpha, Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (done == null) return draw(1f)
    draw(0.35f)
    val x = size.width * done.coerceIn(0f, 1f)
    clipRect(right = x) { draw(1f) }
    val place = done.coerceIn(0f, 1f) * (points.size - 1)
    val i = place.toInt().coerceAtMost(points.size - 2)
    // Eğriyle aynı yumuşak geçiş, nokta çizginin üstünde dursun.
    val part = (place - i).let { t -> 3 * t * t - 2 * t * t * t }
    drawCircle(Color.White, 6.dp.toPx(), Offset(x, at(i).y + (at(i + 1).y - at(i).y) * part))
}

/** Parmağın geçtiği yer çizginin yeni yeridir. */
@Composable
private fun CurveEditor(points: List<Float>, onChange: (List<Float>) -> Unit) {
    val name = stringResource(R.string.set_curve_name)
    var now by remember(points) { mutableStateOf(points) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.set_wild), Modifier.padding(horizontal = 6.dp), Wild, style = MaterialTheme.typography.labelMedium)
        Canvas(
            Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.06f)).semantics { contentDescription = name }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last = down.position
                    fun put(to: Offset) {
                        val row = now.toMutableList()
                        val count = row.size - 1
                        // Hızlı çekişte arada kalan noktalar da çizgiye uyar.
                        val a = last.x / size.width * count
                        val b = to.x / size.width * count
                        for (i in row.indices) if (i >= minOf(a, b) - 0.5f && i <= maxOf(a, b) + 0.5f) {
                            val t = if (b == a) 1f else ((i - a) / (b - a)).coerceIn(0f, 1f)
                            row[i] = (0.92f - (last.y + (to.y - last.y) * t) / size.height).div(0.84f).coerceIn(0f, 1f)
                        }
                        now = row
                        last = to
                    }
                    put(down.position)
                    down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        put(change.position)
                        change.consume()
                    }
                    onChange(now)
                }
            },
        ) {
            for (i in 1..3) drawRoundRect(Color.White.copy(alpha = 0.06f), Offset(0f, size.height * i / 4), Size(size.width, 1.dp.toPx()), CornerRadius.Zero)
            drawCurve(now)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), Arrangement.SpaceBetween) {
            Text(stringResource(R.string.set_calm), color = Calm, style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.set_curve_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Varılacak şarkı: yaz, seç. */
@Composable
private fun GoalPicker(viewModel: DjViewModel, chosen: SongListItem?, onChoose: (SongListItem?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (chosen != null) {
        SongChoice(chosen, on = true) { onChoose(null) }
        return@Column
    }
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(text, { text = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.set_goal)) }, singleLine = true, shape = RoundedCornerShape(24.dp))
    val found by viewModel.find(text).collectAsFound()
    found.forEach { song -> SongChoice(song, on = false) { onChoose(song) } }
}

@Composable
private fun SongChoice(song: SongListItem, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = if (on) 0.16f else 0.06f)).clickable(role = Role.Button, onClick = onClick).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Cover(song.coverKey, song.coverColor, Modifier.size(46.dp), shape = RoundedCornerShape(10.dp))
    Column(Modifier.weight(1f)) {
        Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (on) Icon(painterResource(R.drawable.ic_close), stringResource(R.string.set_goal_change), Modifier.size(20.dp), Color.White)
}
