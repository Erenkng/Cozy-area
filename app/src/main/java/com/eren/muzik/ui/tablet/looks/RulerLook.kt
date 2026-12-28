package com.eren.muzik.ui.tablet.looks

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.player.songLine
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.tablet.topInset
import com.eren.muzik.ui.theme.ReadableColor
import kotlin.math.abs

private val DeskHigh = 220.dp
private val DeskGround = Color(0xFF1A1A1D)
private val KeyGround = Color(0xFF2A2A2E)

/**
 * Cetvel: şarkı ekranın bütün eninde uzanır. Alttaki masa her görünümde aynıdır: ad ve süre, cetvel, tuşlar. Üstünde solda
 * kapak, sağda sayfa, sözler ya da sıra. Geniş tablette sayfa ile sözler yan yana durur.
 */
@Composable
internal fun RulerLook(parts: LookParts) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val low = bottomInset()
    val window = maxWidth
    val high = maxHeight - low
    val half = window / 2
    val song = parts.song
    val actions = parts.actions
    val wide = window >= 1_200.dp
    val opening = parts.opening
    val p = opening.amount
    val fromMini = opening.moves && !opening.full
    val fromFull = opening.moves && opening.full
    if (song == null || actions == null) {
        Box(Modifier.fillMaxSize()) { parts.page() }
        TabsRow(parts, Modifier.align(Alignment.BottomCenter).padding(bottom = low + 12.dp).size(338.dp, 64.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp), back = false)
        return@BoxWithConstraints
    }
    val desk = high - DeskHigh
    val split = if (wide) window * 0.36f else half
    val tone = parts.tone
    val ground = MaterialTheme.colorScheme.background
    val shown = parts.view
    // Telefonda oynatıcının zemini kapağın tonuydu; açılırken oradan gelinir.
    if (fromFull && opening.running) Box(Modifier.fillMaxSize().shown { 1f - segment(p(), 0.1f, 0.6f) }.background(tone))
    // Sol ışık: kapağın tonu aşağı doğru koyulaşır; sözler açılınca bütün ene yayılır.
    val glow by animateFloatAsState(if (shown != null && !wide) window.value else split.value, glide(), label = "ışık")
    Box(Modifier.fillMaxWidth().height(desk).drawBehind { drawRect(Brush.verticalGradient(listOf(ground, tone.copy(alpha = 0.9f))), size = Size(glow.dp.toPx(), size.height), alpha = if (fromMini) segment(p(), 0.4f, 0.9f) else if (fromFull) segment(p(), 0.1f, 0.6f) else 1f) })
    // Sayfa telefonda da sağdaydı: açılırken hiç kıpırdamaz.
    val pane = if (wide && shown != null) (window - split) / 2 else window - split
    val pageSeen by animateFloatAsState(if (shown != null && !wide) 0f else 1f, glide(), label = "sayfa")
    Box(Modifier.at(split, 0.dp, pane, desk).clipToBounds().graphicsLayer { alpha = segment(pageSeen, 0.45f, 0.85f) * if (fromFull) segment(p(), 0.6f, 0.9f) else 1f; if (alpha == 0f) translationX = size.width * 4 }.background(ground)) { parts.page() }
    Crossfade(shown, Modifier.at(if (wide) split + (window - split) / 2 else split, 0.dp, if (wide) (window - split) / 2 else window - split, desk), if (Motion.enabled) tween(300) else snap(), label = "cetvel paneli") { view ->
        val place = Modifier.fillMaxSize().padding(16.dp, topInset() + 8.dp, 16.dp, 12.dp)
        when (view) {
            StageView.QUEUE -> QueueStage(parts, place)
            StageView.LYRICS -> LyricsStage(parts, place, bar = 60.dp)
            else -> Unit
        }
    }
    val side = minOf(split - 56.dp, desk - if (wide) 128.dp else 112.dp)
    val coverTop = maxOf(topInset(), (desk - side - 92.dp) / 2)
    val coverLeft = if (wide) (split - side) / 2 else 28.dp
    if (shown == null || shown == StageView.QUEUE) Spoken(parts, Modifier.at(coverLeft, coverTop + side + 16.dp, side + 4.dp, 68.dp).shown { if (opening.moves) segment(p(), 0.7f, 1f) else 1f })
    // Masa: mini oynatıcı sağ kenarından sabit, sola ve aşağı uzayıp masa olur.
    val pill = with(LocalDensity.current) { { Rect((half + 12.dp).toPx(), (high - 154.dp - desk).toPx(), (half + 350.dp).toPx(), (high - 98.dp - desk).toPx()) } }
    Box(
        Modifier.offset(y = desk).fillMaxWidth().height(DeskHigh + low)
            .then(if (fromMini) Modifier.grows(DeskGround, pill, 28.dp) { segment(p(), 0f, 0.5f) } else if (fromFull) Modifier.comes(0.dp, DeskHigh) { segment(p(), 0f, 0.35f) }.background(DeskGround) else Modifier.background(DeskGround))
            .drawBehind { drawRect(Color(0xFF33333A), size = Size(size.width, 1.dp.toPx()), alpha = if (opening.moves) segment(p(), 0.6f, 0.9f) else 1f) },
    )
    val cover = rememberLookCover(parts)
    Box(
        Modifier.at(coverLeft, coverTop, side, side).then(
            if (fromMini) Modifier.swells(half + 18.dp - coverLeft, high - 148.dp - coverTop, 44.dp, side) { segment(p(), 0.04f, 0.7f) }
            else if (fromFull) Modifier.swells(half - coverLeft, 48.dp - coverTop, half, side) { segment(p(), 0f, 0.6f) } else Modifier,
        ).clip(RoundedCornerShape(16.dp)),
    ) { LookCover(parts, cover, side) }
    var extra by rememberSaveable { mutableStateOf(false) }
    val late = { if (opening.moves) segment(p(), 0.6f, 0.92f) else 1f }
    val quiet = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA)
    var fine by remember { mutableFloatStateOf(1f) }
    var seeking by remember { mutableStateOf<Long?>(null) }
    Row(Modifier.at(28.dp, desk + 8.dp, half - 52.dp, 40.dp).shown(late), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(song.title, Modifier.weight(1f, fill = false), Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(songLine(parts.now, song), Modifier.weight(0.6f, fill = false), quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(Modifier.at(half + 12.dp, desk + 4.dp, half - 24.dp, 48.dp).shown(late), verticalAlignment = Alignment.CenterVertically) {
        val digits = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
        if (extra) {
            for ((label, by) in listOf(R.string.ruler_back to -10_000L, R.string.ruler_on to 10_000L)) Text(
                stringResource(label),
                Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = parts.click { actions.seek((parts.liveMs() + by).coerceIn(0, song.durationMs)) }).padding(12.dp, 12.dp), Color.White, style = MaterialTheme.typography.labelLarge,
            )
        } else {
            Text(formatTime(seeking ?: parts.positionMs()), Modifier.padding(start = 12.dp), Color.White, style = digits)
            Text(if (seeking != null && fine < 1f) stringResource(if (fine < 0.2f) R.string.ruler_finest else R.string.ruler_fine) else " / " + formatTime(song.durationMs), color = quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        Box(Modifier.weight(1f))
        ViewKey(parts, StageView.LYRICS, 44.dp, 22.dp)
        ViewKey(parts, StageView.QUEUE, 44.dp, 22.dp)
        LikeKey(parts, 44.dp)
        MoreKey(parts, 44.dp, 22.dp)
    }
    Ruler(
        parts, Modifier.at(28.dp, desk + 58.dp, window - 56.dp, 70.dp).graphicsLayer {
            if (opening.moves) {
                // Telefondaki çizginin yerinden bütün ene uzar.
                val t = segment(p(), 0.25f, 0.85f)
                transformOrigin = TransformOrigin(1f, 0.5f)
                scaleX = lerp(0.46f, 1f, t)
                if (fromFull) translationY = -116.dp.toPx() * (1f - segment(p(), 0f, 0.85f))
                alpha = if (fromFull) 1f else segment(p(), 0.25f, 0.45f)
            }
        }, words = { if (opening.moves) segment(p(), 0.8f, 1f) else 1f }, onSeeking = { at, speed -> seeking = at; fine = speed },
    )
    val keys = if (wide) 400.dp else half - 52.dp
    Crossfade(extra, Modifier.at(20.dp, desk + 136.dp, minOf(half - 36.dp, 400.dp), 60.dp).then(if (fromMini) Modifier.comes(half - 8.dp, (-2).dp) { segment(p(), 0f, 0.5f) } else if (fromFull) Modifier.shown(late) else Modifier), Motion.fade(), label = "tuşlar") { more ->
        if (more) Row(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            for (key in listOf<@Composable () -> Unit>({ ShuffleKey(parts) }, { RepeatKey(parts) }, { OutputKey(parts) }, { SleepKey(parts) }, { IconAction(R.drawable.ic_close, stringResource(R.string.close), parts.click { extra = false }, tint = Color.White) })) {
                Box(Modifier.size(minOf(56.dp, (half - 68.dp) / 5), 56.dp).background(KeyGround, RoundedCornerShape(16.dp)), Alignment.Center) { key() }
            }
        } else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            TabsRow(parts, Modifier.weight(1f).fillMaxHeight(), back = false)
            IconAction(R.drawable.ic_more, stringResource(R.string.ruler_more), parts.click { extra = true }, size = 44.dp, iconSize = 22.dp, tint = Color.White.copy(alpha = 0.72f))
        }
    }
    RulerKeys(
        parts, Modifier.at(window - 28.dp - keys, desk + 136.dp, keys, 60.dp).graphicsLayer {
            if (fromMini) { translationX = (half + 322.dp - (window - 28.dp - keys / 2)).toPx() * (1f - segment(p(), 0f, 0.6f)); translationY = -72.dp.toPx() * (1f - segment(p(), 0f, 0.6f)) }
            if (fromFull) translationY = -118.dp.toPx() * (1f - p())
        }, ground = { if (opening.moves) segment(p(), 0.2f, 0.6f) else 1f }, beside = { if (fromMini) segment(p(), 0.6f, 0.9f) else 1f }, grow = { if (fromMini) segment(p(), 0.2f, 0.7f) else 1f },
    )
}

/** Önceki, çal, sonraki: düz tuşlar, beyaz olan yalnız çal. */
@Composable
internal fun RulerKeys(parts: LookParts, modifier: Modifier, ground: () -> Float = { 1f }, beside: () -> Float = { 1f }, /** Çal tuşunun beyazı mini oynatıcının düğmesinden büyür. */ grow: () -> Float = { 1f }) = Row(modifier, Arrangement.spacedBy(8.dp)) {
    val actions = parts.actions ?: return@Row
    val shape = RoundedCornerShape(16.dp)
    @Composable
    fun flat(weight: Float, icon: Int, label: Int, onClick: () -> Unit) = Box(
        Modifier.weight(weight).fillMaxHeight().shown(beside).clip(shape).drawBehind { drawRect(KeyGround, alpha = ground()) }.clickable(onClickLabel = stringResource(label), onClick = onClick), Alignment.Center,
    ) { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), stringResource(label), Modifier.size(30.dp), Color.White) }
    flat(1f, R.drawable.ic_previous, R.string.previous, parts.click(actions.previous))
    val label = stringResource(if (parts.now.isPlaying) R.string.pause else R.string.play)
    Box(Modifier.weight(2f).fillMaxHeight().clip(shape).drawBehind {
            val t = grow()
            val wide = lerp(44.dp.toPx(), size.width, t)
            val tall = lerp(44.dp.toPx(), size.height, t)
            drawRoundRect(Color.White, Offset((size.width - wide) / 2, (size.height - tall) / 2), Size(wide, tall), CornerRadius(lerp(22.dp.toPx(), 16.dp.toPx(), t)))
        }.clickable(onClickLabel = label, onClick = parts.click(actions.toggle)), Alignment.Center) {
        PlayButton(parts.now.isPlaying, Color.White, Color.Black, 44.dp, parts.click(actions.toggle), connecting = parts.now.connecting)
    }
    flat(1f, R.drawable.ic_next, R.string.next, parts.click(actions.next))
}

/**
 * Şarkının kendisi: dalgası, 30 saniyede bir çentik ve süre. Dokununca oraya gider, sürükleyince sarar; parmak yukarı
 * çıktıkça hassaslaşır. Dalga daha hesaplanmadıysa uydurulmaz, düz çentik çizilir. Söz satırları üstünde birer işarettir.
 */
@Composable
internal fun Ruler(parts: LookParts, modifier: Modifier, /** Süre yazıları; çizgi uzarken ezilmesin diye en son belirir. */ words: () -> Float = { 1f }, onSeeking: (Long?, Float) -> Unit = { _, _ -> }) {
    val song = parts.song ?: return
    val length = song.durationMs.coerceAtLeast(1)
    val peaks = parts.peaks
    val accent = parts.accent
    var held by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(parts.actions?.seek)
    val report by rememberUpdatedState(onSeeking)
    val whole by rememberUpdatedState(length)
    val live by rememberUpdatedState(parts.positionMs)
    val rise by animateFloatAsState(if (peaks != null) 1f else 0f, if (Motion.enabled) tween(500) else snap(), label = "dalga")
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.6f), fontFeatureSettings = "tnum")
    val name = stringResource(R.string.ruler)
    val lines = parts.lyrics.saved?.lyrics?.takeIf { it.timed && parts.view == StageView.LYRICS }
    Canvas(
        modifier.semantics {
            contentDescription = name
            progressBarRangeInfo = ProgressBarRangeInfo((live().toFloat() / whole).coerceIn(0f, 1f), 0f..1f)
            setProgress { seek?.invoke((it * whole).toLong()); true }
        }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var at = (down.position.x / size.width).coerceIn(0f, 1f)
                held = at
                report((at * whole).toLong(), 1f)
                var last = down.position.x
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val up = -change.position.y / density
                    val speed = if (up > 120) 0.1f else if (up > 48) 0.25f else 1f
                    // Yakında parmağın altındaki yer, uzakta parmağın hareketinin azı.
                    at = if (speed == 1f && abs(change.position.x / size.width - at) < 0.02f) (change.position.x / size.width).coerceIn(0f, 1f) else (at + (change.position.x - last) / size.width * speed).coerceIn(0f, 1f)
                    last = change.position.x
                    held = at
                    report((at * whole).toLong(), speed)
                    change.consume()
                }
                seek?.invoke((at * whole).toLong())
                held = null
                report(null, 1f)
            }
        },
    ) {
        val high = 38.dp.toPx()
        val base = 10.dp.toPx() + high
        val step = 4.dp.toPx()
        val bar = 2.dp.toPx()
        val now = held ?: (live().toFloat() / whole).coerceIn(0f, 1f)
        val count = (size.width / step).toInt()
        for (i in 0 until count) {
            val part = (i + 0.5f) / count
            val plain = if (i % 5 == 0) 0.6f else 0.3f
            val tall = lerp(plain, peaks?.let { it[(part * it.size).toInt().coerceIn(0, it.size - 1)].coerceAtLeast(0.06f) } ?: plain, rise) * high
            drawRoundRect(if (part <= now) accent else Color.White.copy(alpha = 0.26f), Offset(i * step, base - tall), Size(bar, tall), CornerRadius(bar / 2))
        }
        lines?.lines?.forEach { line -> line.startMs?.let { ms -> drawRect(Color.White.copy(alpha = if (ms <= live()) 0.9f else 0.4f), Offset(size.width * ms / whole, 0f), Size(bar, 5.dp.toPx())) } }
        // Çentikler; uzun şarkıda seyrekleşir ki yazılar üst üste binmesin.
        val every = listOf(30, 60, 120, 300, 600).first { size.width * it * 1_000 / whole > 56.dp.toPx() || it == 600 }
        val end = measurer.measure(formatTime(whole), style)
        var second = 0
        while (second * 1_000L < whole) {
            val x = size.width * second * 1_000 / whole
            val text = measurer.measure(formatTime(second * 1_000L), style)
            if (x + text.size.width < size.width - end.size.width - 12.dp.toPx()) {
                drawRect(Color.White.copy(alpha = 0.4f), Offset(x, base + 3.dp.toPx()), Size(1.dp.toPx(), 5.dp.toPx()))
                drawText(text, alpha = words(), topLeft = Offset(if (second == 0) 0f else x - text.size.width / 2, base + 8.dp.toPx()))
            }
            second += every
        }
        drawText(end, alpha = words(), topLeft = Offset(size.width - end.size.width, base + 8.dp.toPx()))
        drawRoundRect(Color.White, Offset(size.width * now - bar / 2, base - high - 4.dp.toPx()), Size(bar, high + 8.dp.toPx()), CornerRadius(bar / 2))
    }
}
