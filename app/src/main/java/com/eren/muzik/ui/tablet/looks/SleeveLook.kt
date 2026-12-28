package com.eren.muzik.ui.tablet.looks

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.PairEase
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.LiveLyric
import com.eren.muzik.ui.player.LyricBleed
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.tablet.topInset

/** Gezinirken kapağın alttan görünen kısmı. */
internal val SleeveBar = 200.dp

/**
 * Tam kapak: ekran neredeyse kare, kapak da. Çalan şarkının kapağı ekranın tamamıdır; gezinirken aşağı iner, alttan
 * [SleeveBar] kadarı görünür. Tek resim, tek dikey hareket. Geniş tablette kapak sağda hep açıktır.
 */
@Composable
internal fun SleeveLook(parts: LookParts) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val low = bottomInset()
    val window = maxWidth
    val high = maxHeight - low
    if (parts.song == null) {
        Box(Modifier.fillMaxSize()) { parts.page() }
        TabsRow(parts, Modifier.align(Alignment.BottomCenter).padding(bottom = low + 12.dp).size(338.dp, 64.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp), back = false)
        return@BoxWithConstraints
    }
    if (window >= 1_100.dp) WideSleeve(parts, window, maxHeight, low) else FoldSleeve(parts, window, high, low)
}

@Composable
private fun FoldSleeve(parts: LookParts, window: Dp, high: Dp, low: Dp) {
    val song = parts.song ?: return
    val actions = parts.actions ?: return
    val opening = parts.opening
    val p = opening.amount
    val fromMini = opening.moves && !opening.full
    val fromFull = opening.moves && opening.full
    val half = window / 2
    // Telefondan tam oynatıcıyla gelindiyse kapak zaten yukarıdadır.
    val up = rememberSleeve(parts.listening || parts.view != null || fromFull && opening.running)
    val tone = parts.tone
    val cover = rememberLookCover(parts)
    val near = { segment(p(), 0f, 0.6f) }
    val browses by remember { derivedStateOf { up.value < 0.5f } }
    val listens by remember { derivedStateOf { up.value > 0.5f } }
    Box(Modifier.fillMaxWidth().height(high + low - SleeveBar).clipToBounds().pageGlides(parts, half)) { parts.page() }
    // Yazıların okunduğu perde, açık olanın boyuna göre yükselir.
    val rise by animateFloatAsState(when (parts.view) { StageView.LYRICS -> 444f; StageView.QUEUE -> 556f; else -> 270f }, glide(), label = "perde")
    val lift = high - SleeveBar
    val pill = with(LocalDensity.current) { { Rect((half + 12.dp).toPx(), (high - 154.dp - lift).toPx(), (half + 350.dp).toPx(), (high - 98.dp - lift).toPx()) } }
    Box(
        Modifier.fillMaxWidth().height(high + low).graphicsLayer { translationY = lift.toPx() * (1f - up.value) }.drawBehind {
            // Şeridin üst kenarı sayfadan ayrılır.
            val dark = (1f - up.value) * if (fromMini) segment(p(), 0.6f, 1f) else 1f
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f * dark)), -28.dp.toPx(), 0f), Offset(0f, -28.dp.toPx()), Size(size.width, 28.dp.toPx()))
        }.then(if (fromMini) Modifier.grows(tone, pill, 28.dp, near) else Modifier.background(tone)),
    ) {
        val side = minOf(window, coverLimit(song.coverKey), high)
        val small = side < window - 1.dp
        Box(
            Modifier.align(Alignment.TopEnd).size(side).graphicsLayer {
                if (fromFull) {
                    // Aynı resim, sağ üst köşesinden iki katına büyür.
                    transformOrigin = TransformOrigin(1f, 0f)
                    lerp(half / side, 1f, p()).let { scaleX = it; scaleY = it }
                    translationY = 48.dp.toPx() * (1f - p())
                } else if (fromMini) {
                    val t = segment(p(), 0.08f, 0.6f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    lerp(44.dp / side, 1f, t).let { scaleX = it; scaleY = it }
                    translationX = (half + 18.dp - (window - side)).toPx() * (1f - near())
                    translationY = (high - 148.dp - lift).toPx() * (1f - near())
                }
            }.fadesSide(left = { if (small) 96.dp / side else if (fromFull) 48.dp / side * segment(p(), 0f, 0.1f) * (1f - segment(p(), 0.9f, 1f)) else 0f }, bottom = { if (small) 0.38f else 0f }),
        ) { LookCover(parts, cover, side) }
        val veil = { if (fromFull) segment(p(), 0f, 0.45f) else 1f }
        val top = { lerp(-90f, high.value - rise - 140f, up.value) }
        Box(Modifier.fillMaxSize().shown(veil).veil(tone, top) { lerp(152f, high.value - rise + 130f, up.value) })
        if (browses) Box(Modifier.fillMaxWidth().height(SleeveBar).shown { 1f - segment(up.value, 0f, 0.3f) }.clickable(remember { MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.now_playing), onClick = parts.click { parts.listen(true) })) {
            Names(parts, lookName(), MaterialTheme.typography.bodySmall, Modifier.at(28.dp, 20.dp, half - 52.dp, 48.dp).shown { if (fromMini) segment(p(), 0.4f, 0.75f) else 1f }, lines = 1)
            Row(Modifier.align(Alignment.TopEnd).padding(16.dp, 16.dp).shown { if (fromMini) segment(p(), 0.6f, 0.9f) else 1f }) {
                LikeKey(parts)
                ViewKey(parts, StageView.LYRICS)
                ViewKey(parts, StageView.QUEUE)
                IconAction(R.drawable.ic_collapse, stringResource(R.string.now_playing), parts.click { parts.listen(true) }, Modifier.graphicsLayer { rotationZ = 180f }, tint = Color.White)
            }
        }
    }
    // Denetimler kapakla kalkmaz: aynı başparmağın altında kalırlar.
    val bar = { if (fromMini) segment(p(), 0.65f, 0.95f) else 1f }
    ProgressLine(
        parts.positionMs, song.durationMs, Color.White, actions.seek,
        Modifier.at(28.dp, high - 142.dp, window - 56.dp, 60.dp).shown(bar).graphicsLayer {
            translationY = if (fromFull) -133.dp.toPx() * (1f - p()) else 0f
            // Telefonda çizgi yalnız sağ yarıdaydı.
            if (fromFull) { transformOrigin = TransformOrigin(1f, 0.5f); scaleX = lerp(314.dp / (window - 56.dp), 1f, p()) }
        }.drawWithContent {
            // Gezinirken süre yazmaz: altında sekmeler var.
            clipRect(top = -size.height, bottom = lerp(34.dp.toPx(), size.height, segment(up.value, 0.5f, 1f))) { this@drawWithContent.drawContent() }
        },
    )
    if (browses) ComingTabs(
        parts, Modifier.at(20.dp, high - 88.dp, 326.dp, 64.dp).shown { 1f - segment(up.value, 0f, 0.3f) }.then(if (fromMini) Modifier.comes(half - 8.dp, 2.dp, near) else Modifier), { segment(p(), 0.1f, 0.6f) },
    )
    Transport(
        parts, 76.dp, 56.dp, 6.dp,
        Modifier.at(window - 183.dp - 100.dp, high - 94.dp, 200.dp, 76.dp).graphicsLayer {
            // Gezinirken biraz küçük ve kenara yakın.
            val t = up.value
            lerp(0.86f, 1f, t).let { scaleX = it; scaleY = it }
            translationX = 43.dp.toPx() * (1f - t)
            if (fromMini) { translationX += (half + 322.dp - (window - 140.dp)).toPx() * (1f - near()); translationY = -70.dp.toPx() * (1f - near()) }
            if (fromFull) translationY = -116.dp.toPx() * (1f - p())
        },
    )
    if (!listens) return
    val text = { segment(up.value, 0.7f, 1f) }
    val late = { text() * if (fromFull) segment(p(), 0.5f, 0.85f) else 1f }
    // Sıra sağ yarıyı alınca ad sola geçer.
    val aside = parts.view == StageView.QUEUE
    Crossfade(aside, Modifier.fillMaxSize().shown(text), if (Motion.enabled) tween(300) else snap(), label = "ad") { left ->
        Box(Modifier.fillMaxSize()) {
            val x = if (left) 28.dp else half + 24.dp
            Box(Modifier.at(x, high - 256.dp, half - 48.dp, 112.dp).then(if (fromFull) Modifier.comes(0.dp, (-140).dp, p) else Modifier), Alignment.BottomStart) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Names(parts, lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                    LikeKey(parts)
                }
            }
        }
    }
    Row(Modifier.at(15.dp, high - 80.dp, half - 20.dp, 48.dp).shown(late), Arrangement.SpaceBetween) {
        IconAction(R.drawable.ic_collapse, stringResource(R.string.collapse_player), parts.click { parts.show(null).takeIf { parts.view != null }; parts.listen(false) }, tint = Color.White)
        ViewKey(parts, StageView.LYRICS)
        ViewKey(parts, StageView.QUEUE)
        OutputKey(parts)
        SleepKey(parts)
        MoreKey(parts)
    }
    if (window >= 700.dp) {
        // Karıştır ve tekrar çalma düğmelerinin iki ucunda.
        Box(Modifier.at(window - 183.dp - 155.dp, high - 80.dp, 48.dp, 48.dp).shown(text)) { ShuffleKey(parts) }
        Box(Modifier.at(window - 183.dp + 107.dp, high - 80.dp, 48.dp, 48.dp).shown(text)) { RepeatKey(parts) }
    }
    Crossfade(parts.view, Modifier.fillMaxSize().shown(late), Motion.fade(), label = "tam kapak") { view ->
        Box(Modifier.fillMaxSize()) {
            when (view) {
                StageView.LYRICS -> LyricsStage(parts, Modifier.at(20.dp, high - 470.dp, half - 32.dp, 326.dp), bar = 0.dp, tools = false).also { LyricTools(parts, Modifier.at(28.dp, topInset() + 8.dp, 100.dp, 48.dp)) }
                StageView.QUEUE -> QueueStage(parts, Modifier.at(half + 16.dp, high - 556.dp, half - 36.dp, 412.dp))
                else -> if (parts.view == null) Spoken(parts, Modifier.at(28.dp, high - 212.dp, half - 52.dp, 68.dp))
            }
        }
    }
}

/** Geniş tablet: kapak sağda hep açık, solda sayfa ya da sözler. */
@Composable
private fun WideSleeve(parts: LookParts, window: Dp, high: Dp, low: Dp) {
    val song = parts.song ?: return
    val actions = parts.actions ?: return
    val side = high
    val column = window - side
    val tone = parts.tone
    Box(Modifier.width(column).fillMaxHeight().clipToBounds()) {
        parts.page()
        Crossfade(parts.view, Modifier.fillMaxSize(), if (Motion.enabled) tween(300) else snap(), label = "sol sütun") { view ->
            if (view != null) Box(Modifier.fillMaxSize().background(tone)) {
                val place = Modifier.fillMaxSize().padding(20.dp, topInset() + 8.dp, 20.dp, low + 12.dp)
                if (view == StageView.QUEUE) QueueStage(parts, place) else LyricsStage(parts, place, bar = 64.dp)
            }
        }
        if (parts.view == null) TabsRow(
            parts, Modifier.align(Alignment.BottomCenter).padding(bottom = low + 12.dp).size(minOf(338.dp, column - 24.dp), 64.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp), back = false,
        )
    }
    Box(Modifier.at(column, 0.dp, side, high).background(tone)) {
        val real = minOf(side, coverLimit(song.coverKey))
        val small = real < side - 1.dp
        Box(Modifier.align(if (small) Alignment.TopCenter else Alignment.TopEnd).size(real).fadesSide(left = { if (small) 0.2f else 0f }, right = { if (small) 0.2f else 0f }, bottom = { if (small) 0.38f else 0f })) { LookCover(parts, rememberLookCover(parts), real) }
        Box(Modifier.fillMaxSize().veil(tone, { (high - low).value - 410f }) { (high - low).value - 140f })
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(28.dp, 0.dp, 28.dp, low + 18.dp), Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Names(parts, lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                LikeKey(parts)
            }
            ProgressLine(parts.positionMs, song.durationMs, Color.White, actions.seek, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Row(Modifier.width(280.dp), Arrangement.SpaceBetween) {
                    ViewKey(parts, StageView.LYRICS)
                    ViewKey(parts, StageView.QUEUE)
                    OutputKey(parts)
                    SleepKey(parts)
                    MoreKey(parts)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShuffleKey(parts)
                    Transport(parts, 76.dp, 56.dp, 8.dp)
                    RepeatKey(parts)
                }
            }
        }
    }
}

/** Söylenen satır; söz yoksa sıradaki şarkı. */
@Composable
internal fun Spoken(parts: LookParts, modifier: Modifier) = Box(modifier, Alignment.BottomStart) {
    val actions = parts.actions ?: return@Box
    if (parts.lyricLine && parts.lyrics.saved?.lyrics?.timed == true) LiveLyric(parts.lyrics, parts.translation, parts.liveMs, parts.now.isPlaying, actions.toggleLyrics, Modifier.fillMaxWidth().height(68.dp + LyricBleed * 2), place = Alignment.BottomStart)
    else parts.queue.items.getOrNull(parts.queue.currentIndex + 1)?.let { item ->
        val next by remember(item.songId) { parts.songOf(item.songId) }.collectAsStateWithLifecycle(null)
        Column(Modifier.clickable(onClickLabel = stringResource(R.string.queue), onClick = parts.click { parts.show(StageView.QUEUE) }), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.up_next), color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelLarge)
            Text(next?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Kapağın inip kalkması. */
@Composable
private fun rememberSleeve(up: Boolean) = animateFloatAsState(if (up) 1f else 0f, glide(), label = "kapak")

/** Görünüm değişimi: 360 ms, hedefi geçmez. */
internal fun <T> glide(): androidx.compose.animation.core.FiniteAnimationSpec<T> = if (Motion.enabled) tween(360, easing = PairEase) else snap()
