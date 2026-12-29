package com.eren.muzik.ui.tablet.looks

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as mix
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.PairEase
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.tablet.topInset

/** Şeridin ölçüleri; sayfa kodu da iki sayfayı bununla dizer. */
internal class PageStrip(window: Dp, playing: Boolean) {
    val rail: Dp = if (window >= 1_200.dp) 56.dp else 42.dp
    private val edge: Dp = if (playing) Edge else 0.dp

    /** Yan yana görünen sayfa. */
    val count: Int = if (playing) ((window - rail - edge) / 320.dp).toInt().coerceIn(2, 3) else 2
    val page: Dp = (window - rail - edge) / count
}

internal val Edge = 42.dp
private val RailColor = Color(0xFF0C0C0E)

/**
 * Yan yana sayfalar: uygulama soldan sağa dizilmiş bir şerittir; geldiğin sayfa, açtığın sayfa, oynatıcı, sözler, sıra.
 * Pencere hep tam sayfa kayar. Sıradaki sayfa sağ kenarda ilk 42 dp'siyle bekler, solda sekmeler durur.
 */
@Composable
internal fun PagesLook(parts: LookParts) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val window = maxWidth
    val high = maxHeight
    val song = parts.song
    val strip = PageStrip(window, song != null)
    val wide = strip.count == 3
    val first = when {
        song == null -> 0
        parts.view != null -> if (wide) 1 else 2
        parts.listening && !wide -> 1
        else -> 0
    }
    val slide = animateFloatAsState(first.toFloat(), if (Motion.enabled) tween(360, easing = PairEase) else snap(), label = "şerit")
    val opening = parts.opening
    val p = opening.amount
    val fromMini = opening.moves && !opening.full
    val fromFull = opening.moves && opening.full
    // Şeritteki [index]. sayfanın sol kenarı; çizerken okunur.
    fun Modifier.sheet(index: Int) = graphicsLayer { translationX = (strip.rail + strip.page * (index - slide.value)).toPx() }
    Box(
        Modifier.width(strip.page * 2).fillMaxHeight().sheet(0).pointerInput(strip.page) {
            awaitEachGesture { parts.touchedBehind(awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position.x < strip.page.toPx()) }
        },
    ) { parts.page() }
    if (song != null) {
        val low = bottomInset()
        val edge = { 1f - segment(slide.value, 0.45f, 0.70f) }
        Box(Modifier.width(strip.page).fillMaxHeight().sheet(2)) {
            // Kenarın zemini baştan bütün boydadır; oynatıcı siyah şeride değil ona oturur.
            if (fromMini && opening.running) Box(Modifier.fillMaxSize().shown { segment(p(), 0f, 0.3f) }.background(parts.tone))
            PlayerSheet(parts, strip.page, high, fromFull, words = { if (wide) 1f else segment(slide.value, 0.15f, 0.40f) }, morph = if (fromMini) p else null, left = strip.rail + strip.page * 2, half = window / 2)
            if (!wide && slide.value < 0.7f) EdgeKeys(parts, high - low, edge, if (fromMini) p else null)
        }
        // Sözler ve sıra: biri açık sayfa, öteki kenarda.
        var last by remember { mutableStateOf(StageView.LYRICS) }
        parts.view?.takeIf { it != StageView.COVER }?.let { last = it }
        val hasLyrics = parts.lyrics.saved?.lyrics != null
        val shown = if (last == StageView.LYRICS && !hasLyrics && parts.view == null) StageView.QUEUE else last
        val other = if (shown == StageView.LYRICS) StageView.QUEUE else StageView.LYRICS
        val ground = parts.tone.copy(alpha = 0.6f).compositeOver(MaterialTheme.colorScheme.background)
        val before = if (wide) 0f else 1f
        for (index in 3..4) {
            val view = if (index == 3) shown else other
            // Yalnız görünen kadarı kurulur.
            if (!wide && index == 3 && first < 1 && slide.value < 0.02f || index == 4 && parts.view == null && slide.value <= before + 0.02f) continue
            Box(Modifier.width(strip.page).fillMaxHeight().sheet(index).edgeShadow().background(ground)) {
                val open = { if (index == 3) segment(slide.value, before + 0.10f, before + 0.45f) else 0f }
                if (index == 3) Box(Modifier.fillMaxSize().shown(open)) {
                    if (parts.view != null || slide.value > before) Crossfade(view, Modifier.fillMaxSize(), Motion.fade(), label = "panel") { now ->
                        val place = Modifier.fillMaxSize().padding(16.dp, topInset() + 8.dp, 16.dp, low + 8.dp)
                        if (now == StageView.QUEUE) QueueStage(parts, place) else LyricsStage(parts, place, bar = 64.dp)
                    }
                }
                EdgeLabel(parts, view, Modifier.align(Alignment.BottomStart).padding(bottom = low + 28.dp).graphicsLayer { alpha = (1f - open()) * if (fromFull) segment(p(), 0.45f, 0.85f) else 1f }, enabled = parts.view != view)
            }
        }
    }
    if (fromMini && opening.running && song != null) PhoneBars(parts, p, window / 2, high)
    // Çekilen örtü: açılırken sol yarıyı kaplar, altından sayfa çıkar; yerine varınca sekmelerin şerididir.
    val start = if (opening.full) parts.tone else MaterialTheme.colorScheme.background
    val half = window / 2
    Box(
        Modifier.fillMaxHeight().width(strip.rail).drawBehind {
            val t = p()
            val right = lerp(half.toPx(), size.width, t)
            drawRect(mix(start, RailColor, t), Offset.Zero, Size(right, size.height))
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent), right, right + 24.dp.toPx()), Offset(right, 0f), Size(24.dp.toPx(), size.height), alpha = if (opening.moves) t else 1f)
            drawRect(Color.White.copy(alpha = 0.08f * t), Offset(right - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
        },
    ) { Rail(parts, Modifier.fillMaxSize().shown { if (opening.moves) segment(p(), 0.45f, 0.85f) else 1f }) }
}

/** Soldaki sekmeler; adları ekran okuyucu için. */
@Composable
private fun Rail(parts: LookParts, modifier: Modifier) = Column(modifier.padding(top = topInset() + 12.dp, bottom = bottomInset() + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val all = parts.tabs(settings = true)
    @Composable
    fun key(one: LookTab) {
        val name = stringResource(one.label)
        Box(
            Modifier.fillMaxWidth().height(56.dp).selectable(one.on, role = Role.Tab, onClick = one.onClick).semantics { contentDescription = name }.drawBehind {
                if (one.on) drawRoundRect(Color.White, Offset(0f, center.y - 18.dp.toPx()), Size(3.dp.toPx(), 36.dp.toPx()), CornerRadius(2.dp.toPx()))
            },
            Alignment.Center,
        ) { Icon(painterResource(one.icon), null, Modifier.size(22.dp), Color.White.copy(alpha = if (one.on) 1f else 0.62f)) }
    }
    key(all.last())
    Box(Modifier.weight(1f))
    all.dropLast(1).forEach { key(it) }
}

/** Oynatıcı sayfası: telefondaki oynatıcının aynısı. [morph] mini oynatıcıdan büyürken açılışın payı; [left] sayfanın ekrandaki yeri. */
@Composable
private fun PlayerSheet(parts: LookParts, wide: Dp, high: Dp, fromFull: Boolean, words: () -> Float, morph: (() -> Float)?, left: Dp, half: Dp) {
    val song = parts.song ?: return
    val actions = parts.actions ?: return
    val cover = rememberLookCover(parts)
    val tone = parts.tone
    val low = bottomInset()
    val p = parts.opening.amount
    // Uzun pencerede artan yer kapağın üstüne ve altına dağılır.
    val spare = (high - 804.dp).coerceAtLeast(0.dp)
    val side = minOf(wide, high - 48.dp - 340.dp)
    val bottom = low + spare * 0.55f
    // Telefonda oynatıcı 42 dp daha genişti; öğeler oradan gelir.
    val back = { if (fromFull) 1f - p() else 0f }
    fun Modifier.from(x: Dp) = graphicsLayer { translationX = x.toPx() * back() }
    val path = remember { Path() }
    Box(
        Modifier.fillMaxSize().edgeShadow { morph?.let { segment(it(), 0.9f, 1f) } ?: 1f }.drawWithContent {
            val t = morph?.invoke() ?: 1f
            if (t >= 1f) {
                drawRect(tone)
                return@drawWithContent drawContent()
            }
            val x = lerp((half + 12.dp - left).toPx(), 0f, segment(t, 0f, 0.5f))
            val y = lerp(size.height - 154.dp.toPx(), 0f, segment(t, 0.4f, 1f))
            val w = lerp(338.dp.toPx(), size.width, segment(t, 0f, 0.5f))
            val h = lerp(56.dp.toPx(), size.height, segment(t, 0.4f, 1f))
            path.rewind()
            path.addRoundRect(RoundRect(Rect(Offset(x, y), Size(w, h)), CornerRadius(lerp(28.dp.toPx(), 0f, segment(t, 0.3f, 0.9f)))))
            clipPath(path) { drawRect(tone, Offset(x, y), Size(w, h)); this@drawWithContent.drawContent() }
        },
    ) {
        Box(
            Modifier.offset((wide - side) / 2, 48.dp).size(side).graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                val t = morph?.invoke()
                if (t != null && t < 1f) {
                    val small = lerp(44.dp.toPx() / size.width, 1f, segment(t, 0.4f, 1f))
                    scaleX = small
                    scaleY = small
                    translationX = lerp((half + 18.dp - left).toPx(), 0f, segment(t, 0f, 0.5f))
                    translationY = lerp(high.toPx() - 148.dp.toPx() - 48.dp.toPx(), 0f, segment(t, 0.4f, 1f))
                } else lerp(1f, (wide + 42.dp) / wide, back()).let { scaleX = it; scaleY = it }
            },
        ) { LookCover(parts, cover, side, melts = true) }
        Box(Modifier.fillMaxSize().shown(words)) {
            Row(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 8.dp, bottom = 284.dp - 24.dp + bottom).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Names(parts, lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f).from(4.dp))
                Box(Modifier.from(33.dp)) { LikeKey(parts) }
            }
            ProgressLine(parts.positionMs, song.durationMs, Color.White, actions.seek, Modifier.align(Alignment.BottomCenter).padding(bottom = 206.dp - 12.dp + bottom).fillMaxWidth().padding(horizontal = 20.dp).from(4.dp))
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 134.dp - 18.dp + bottom).fillMaxWidth().padding(horizontal = 6.dp).from(21.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                ShuffleKey(parts)
                Transport(parts, 76.dp, 56.dp, 4.dp)
                RepeatKey(parts)
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp - 12.dp + bottom).fillMaxWidth().padding(horizontal = 6.dp).from(20.dp), Arrangement.SpaceBetween) {
                OutputKey(parts)
                SleepKey(parts)
                ViewKey(parts, StageView.LYRICS)
                ViewKey(parts, StageView.QUEUE)
                MoreKey(parts)
            }
            if (parts.view != null) IconAction(
                R.drawable.ic_back, stringResource(R.string.back), parts.click { parts.show(null) }, Modifier.padding(12.dp, topInset() + 4.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape), size = 44.dp, tint = Color.White,
            )
        }
    }
}

/** Oynatıcının kenarı: açmadan çalmak, geçmek, beğenmek. Boş yerine dokununca oynatıcı açılır. */
@Composable
internal fun EdgeKeys(parts: LookParts, high: Dp, alpha: () -> Float, morph: (() -> Float)?) = Box(
    Modifier.width(Edge).fillMaxHeight().shown(alpha).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.now_playing)) { parts.haptics.click(); parts.listen(true) }
        .drawBehind {
            // Şarkının neresinde olduğu, kenar boyunca yukarıdan aşağı.
            val seen = morph?.let { segment(it(), 0.9f, 1f) } ?: 1f
            val done = (parts.positionMs().toFloat() / (parts.song?.durationMs ?: 1).coerceAtLeast(1)).coerceIn(0f, 1f)
            drawRect(Color.White.copy(alpha = 0.22f * seen), size = Size(3.dp.toPx(), size.height))
            drawRect(Color.White.copy(alpha = seen), size = Size(3.dp.toPx(), size.height * done))
        },
) {
    val actions = parts.actions ?: return@Box
    @Composable
    fun key(up: Dp, always: Boolean, content: @Composable () -> Unit) = Box(
        Modifier.offset((-3).dp, high - up - 24.dp).size(48.dp).graphicsLayer {
            val t = morph?.invoke() ?: 1f
            if (always) {
                // Mini oynatıcının düğmesi kenardaki yerine kayar.
                translationX = lerp((-19).dp.toPx(), 0f, segment(t, 0f, 0.5f))
                // Mini oynatıcıda yan yanaydılar; üst üste ancak kenara varınca dururlar.
                if (up > 108.dp) this.alpha = segment(t, 0.35f, 0.65f)
                translationY = lerp((up - 108.dp).toPx() * (16f / 56f) - 18.dp.toPx(), 0f, t)
            } else this.alpha = segment(t, 0.45f, 0.85f)
        },
        Alignment.Center,
    ) { content() }
    key(276.dp, false) { LikeKey(parts) }
    key(220.dp, false) { IconAction(R.drawable.ic_previous, stringResource(R.string.previous), parts.click(actions.previous), tint = Color.White) }
    key(164.dp, true) { IconAction(R.drawable.ic_next, stringResource(R.string.next), parts.click(actions.next), tint = Color.White) }
    key(108.dp, true) { PlayButton(parts.now.isPlaying, Color.White, Color.Black, 38.dp, parts.click(actions.toggle), connecting = parts.now.connecting) }
    key(52.dp, false) { IconAction(R.drawable.ic_back, stringResource(R.string.now_playing), parts.click { parts.listen(true) }, tint = Color.White) }
}

/** Kenarda bekleyen sayfanın adı, aşağıdan yukarı okunur. */
@Composable
internal fun EdgeLabel(parts: LookParts, view: StageView, modifier: Modifier, enabled: Boolean) = Column(
    modifier.width(Edge).clip(RoundedCornerShape(12.dp)).clickable(enabled, role = Role.Button) { parts.haptics.click(); parts.show(view) }.padding(vertical = 12.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
) {
    Text(stringResource(view.label), Modifier.upright(), Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    Icon(painterResource(if (view == StageView.LYRICS) R.drawable.ic_lyrics else R.drawable.ic_queue), null, Modifier.size(22.dp), Color.White)
}

/** Telefonun çubukları açılırken aşağı çekilir, mini oynatıcının yazısı söner. */
@Composable
private fun PhoneBars(parts: LookParts, p: () -> Float, left: Dp, high: Dp) {
    val low = bottomInset()
    Row(
        Modifier.at(left + 12.dp, high - 86.dp - low, 338.dp, 64.dp).graphicsLayer {
            translationY = 102.dp.toPx() * segment(p(), 0f, 0.35f)
            alpha = if (p() < 0.36f) 1f else 0f
        }.clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
    ) { TabsRow(parts, Modifier.fillMaxSize(), back = false) }
    val song = parts.song ?: return
    Column(Modifier.at(left + 74.dp, high - 145.dp - low, 200.dp, 40.dp).graphicsLayer {
        alpha = 1f - segment(p(), 0f, 0.12f)
        translationX = 308.dp.toPx() * p()
    }) {
        Text(song.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(song.artist.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

/** Yazıyı 90 derece döndürür ve yerini de döndürülmüş haliyle ölçer. */
internal fun Modifier.upright(): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(placed.height, placed.width) {
        placed.placeWithLayer((placed.height - placed.width) / 2, (placed.width - placed.height) / 2) { rotationZ = 90f }
    }
}

/** Sayfanın solundaki gölge: üst üste değil yan yana, ama ayrı sayfalar. */
internal fun Modifier.edgeShadow(amount: () -> Float = { 1f }): Modifier = drawBehind {
    val wide = 16.dp.toPx()
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.4f * amount())), -wide, 0f), Offset(-wide, 0f), Size(wide, size.height))
}
