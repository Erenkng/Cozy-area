package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.theme.ReadableColor
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.CoverPagerState
import com.eren.muzik.ui.components.MeltHeight
import com.eren.muzik.ui.components.MeltTop
import com.eren.muzik.ui.player.CoverWindow
import com.eren.muzik.ui.player.MiniCoverCorner
import com.eren.muzik.ui.player.MiniCoverLeft
import com.eren.muzik.ui.player.MiniCoverSize
import com.eren.muzik.ui.player.PhoneLook
import com.eren.muzik.ui.player.PlayerSheetState
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.player.growsFromMini
import com.eren.muzik.ui.player.playerGestures
import com.eren.muzik.ui.player.songLine
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.tablet.topInset

/** Telefonda bir tasarımın ölçüleri. [high] sistem çubuğu [low] sayılmadan; [top] saatin altı. */
@Stable
private class Phone(val wide: Dp, val high: Dp, val low: Dp, val top: Dp, val sheet: PlayerSheetState, val cover: CoverPagerState, val song: PlayableSong)

/** Kapağın durduğu yer; yana kaydırınca şarkı yalnız burada değişir. */
private class Reach(val from: Dp, val to: Dp)

/**
 * Telefonun tam ekran oynatıcısı, seçilen tasarımla. İlk tasarımdaki gibi mini oynatıcıdan büyür, aşağı çekince iner, kapağı
 * yana kaydırınca şarkı değişir; düğmeleri büyük ekrandakilerin aynısıdır.
 */
@Composable
internal fun PhonePlayer(look: PhoneLook, parts: LookParts, sheet: PlayerSheetState, swipe: Boolean, pull: Boolean) {
    val song = parts.song ?: return
    val actions = parts.actions ?: return
    val cover = rememberLookCover(parts)
    CompositionLocalProvider(LocalContentColor provides Ink) {
        BoxWithConstraints(Modifier.fillMaxSize().layout { inside, room -> inside.measure(room).run { layout(width, height) { if (sheet.visible) place(0, 0) } } }) {
            val low = bottomInset()
            val phone = Phone(maxWidth, maxHeight - low, low, topInset(), sheet, cover, song)
            val reach = when (look) {
                PhoneLook.EVENING -> Reach(phone.eveningTop(parts.view), maxHeight)
                PhoneLook.ROW -> phone.rowPlace(parts.view != null).let { Reach(it.first, it.second) }
                PhoneLook.SLEEVE -> Reach(0.dp, phone.high - 340.dp)
                else -> Reach(0.dp, phone.high - 340.dp)
            }
            val density = LocalDensity.current
            Box(
                Modifier.fillMaxSize().playerGestures(
                    sheet, cover, if (parts.view != null && look != PhoneLook.EVENING || !swipe) 0f else with(density) { reach.to.toPx() }, pull, with(density) { reach.from.toPx() },
                ) { page -> parts.queue.items.getOrNull(page)?.let { actions.showItem(it.id) } },
            ) {
                val ground = if (look == PhoneLook.PAGES || look == PhoneLook.SLEEVE) parts.tone else MaterialTheme.colorScheme.background
                Box(Modifier.fillMaxSize().growsFromMini(sheet).drawBehind { drawRect(ground) })
                when (look) {
                    PhoneLook.PAGES -> PhonePages(parts, phone)
                    PhoneLook.SLEEVE -> PhoneSleeve(parts, phone)
                    PhoneLook.ROW -> PhoneRow(parts, phone)
                    PhoneLook.EVENING -> PhoneEvening(parts, phone)
                    PhoneLook.RULER -> PhoneRuler(parts, phone)
                    PhoneLook.USUAL -> Unit
                }
            }
        }
    }
}

/**
 * Kapaktan sonra belirenler. [ride] 1 ise sayfayla birlikte yükselir; alttaki düğmeler daha azını gider ki gelirken ekranın
 * dışında kalmasınlar. Tepedekiler hep 1: yoksa sayfanın üst kenarından taşarlar.
 */
private fun Modifier.arrives(sheet: PlayerSheetState, from: Float = 0.45f, ride: Float = 1f): Modifier = graphicsLayer {
    val p = sheet.progress
    alpha = segment(p, from, 0.95f)
    translationY = (1 - p) * sheet.miniTopPx.floatValue * ride
}

/** Üst kenarı [y]'de duran blok, kapağıyla birlikte mini oynatıcının yerinden yükselir. */
private fun Modifier.risesFrom(sheet: PlayerSheetState, y: Dp, from: Float): Modifier = graphicsLayer {
    val p = sheet.progress
    alpha = segment(p, from, from + 0.4f)
    translationY = (sheet.miniTopPx.floatValue - y.toPx()) * (1 - p)
}

/** Mini oynatıcının kapağından kendi yerine büyüyen kapak. [x], [y] sol üst köşesinin ekrandaki yeri. */
@Composable
private fun RisingCover(parts: LookParts, phone: Phone, x: Dp, y: Dp, side: Dp, corner: Dp, modifier: Modifier = Modifier, melts: Boolean = false) = Box(
    // Ekrandan geniş kapak da kendi boyunda durur, taşan yanı görünmez.
    modifier.offset(x, y).wrapContentSize(Alignment.TopStart, unbounded = true).size(side).graphicsLayer {
        val p = phone.sheet.progress
        val small = lerp(MiniCoverSize / side, 1f, p)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = small
        scaleY = small
        val miniTop = phone.sheet.miniTopPx.floatValue + (phone.sheet.miniHeightPx.floatValue - MiniCoverSize.toPx()) / 2
        translationX = (MiniCoverLeft - x).toPx() * (1 - p)
        translationY = (miniTop - y.toPx()) * (1 - p)
        val round = lerp(MiniCoverCorner.toPx() / small, corner.toPx(), p)
        // Eriyen kapağın üstteki ve alttaki payı ancak yerine otururken açılır.
        val melt = if (melts) segment(p, 0.72f, 1f) else 0f
        shape = CoverWindow(0f, -MeltTop.toPx() * melt, size.height + MeltHeight.toPx() * melt, round)
        clip = true
    },
) { LookCover(parts, phone.cover, side, melts = melts) }

@Composable
private fun CollapseKey(parts: LookParts, modifier: Modifier = Modifier, dark: Boolean = false) =
    IconAction(R.drawable.ic_collapse, stringResource(R.string.collapse_player), parts.click { parts.listen(false) }, if (dark) modifier.background(Color.Black.copy(alpha = 0.32f), CircleShape) else modifier, size = 46.dp, tint = Ink)

/** Sözler, sıra, çıkış, uyku, üç nokta. */
@Composable
private fun PhoneKeys(parts: LookParts, modifier: Modifier, views: Boolean = true) = Row(modifier, Arrangement.SpaceBetween, Alignment.CenterVertically) {
    if (views) {
        ViewKey(parts, StageView.LYRICS)
        ViewKey(parts, StageView.QUEUE)
    }
    OutputKey(parts)
    SleepKey(parts)
    MoreKey(parts)
}

@Composable
private fun PhoneTransport(parts: LookParts, modifier: Modifier) = Row(modifier, Arrangement.SpaceBetween, Alignment.CenterVertically) {
    ShuffleKey(parts)
    Transport(parts, 76.dp, 56.dp, 8.dp)
    RepeatKey(parts)
}

/** Sözler ya da sıra; hangisi açıksa. */
@Composable
private fun PhoneView(parts: LookParts, modifier: Modifier, bar: Dp = 58.dp) = Crossfade(parts.view, modifier, glide(), label = "telefon paneli") { view ->
    when (view) {
        StageView.QUEUE -> QueueStage(parts, Modifier.fillMaxSize())
        StageView.LYRICS -> LyricsStage(parts, Modifier.fillMaxSize(), bar = bar)
        else -> Unit
    }
}

/** Oynatıcı bir sayfa, yanında sözler ve sıra. Açılınca oynatıcı sola kayar; kenarında çalma düğmeleri kalır. */
@Composable
private fun PhonePages(parts: LookParts, phone: Phone) {
    val page = phone.wide - Edge
    val far = page - Edge
    val slide = animateFloatAsState(if (parts.view != null) 1f else 0f, glide(), label = "sayfa")
    // Kapanırken içindeki, sayfa yerine varana dek durur.
    var last by remember { mutableStateOf(parts.view) }
    LaunchedEffect(parts.view) { if (parts.view != null) last = parts.view }
    val side = min(page, phone.high - 48.dp - 352.dp)
    val spare = (phone.high - side - 48.dp - 352.dp).coerceAtLeast(0.dp)
    val bottom = spare * 0.55f
    Box(Modifier.fillMaxSize().clipToBounds()) {
        Box(Modifier.at(0.dp, 0.dp, page, phone.high + phone.low).graphicsLayer { translationX = -far.toPx() * slide.value }) {
            Box(Modifier.fillMaxSize().shown { 1f - segment(slide.value, 0.2f, 0.7f) }) {
                RisingCover(parts, phone, (page - side) / 2, MeltTop, side, 0.dp, melts = true)
                if (slide.value < 0.98f) CollapseKey(parts, Modifier.offset(10.dp, phone.top + 2.dp).arrives(phone.sheet, 0.6f), dark = true)
                if (slide.value < 0.98f) Box(Modifier.fillMaxSize().arrives(phone.sheet, ride = 0.4f)) {
                    val end = phone.high - bottom
                    Row(Modifier.at(20.dp, end - 348.dp, page - 28.dp, 96.dp), verticalAlignment = Alignment.Bottom) {
                        Names(parts, lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                        LikeKey(parts)
                    }
                    ProgressLine(parts.positionMs, phone.song.durationMs, Ink, parts.actions!!.seek, Modifier.at(20.dp, end - 244.dp, page - 40.dp, 74.dp), waves = parts.now.isPlaying)
                    PhoneTransport(parts, Modifier.at(10.dp, end - 160.dp, page - 20.dp, 76.dp))
                    PhoneKeys(parts, Modifier.at(28.dp, end - 66.dp, page - 56.dp, 48.dp), views = false)
                }
            }
            if (slide.value > 0.02f) Box(Modifier.offset(x = far)) { EdgeKeys(parts, phone.high, { segment(slide.value, 0.5f, 1f) }, null) }
        }
        val ground = lerp(parts.tone, MaterialTheme.colorScheme.background, 0.55f)
        Box(Modifier.at(page, 0.dp, page, phone.high + phone.low).graphicsLayer { translationX = -far.toPx() * slide.value; translationY = (1 - phone.sheet.progress) * phone.sheet.miniTopPx.floatValue; alpha = segment(phone.sheet.progress, 0.6f, 1f) }.edgeShadow().background(ground)) {
            if (slide.value > 0.02f) Box(Modifier.fillMaxSize().padding(16.dp, phone.top + 6.dp, 14.dp, phone.low + 12.dp).shown { segment(slide.value, 0.35f, 0.9f) }) {
                Crossfade(last, Modifier.fillMaxSize(), glide(), label = "yan sayfa") { view -> if (view == StageView.QUEUE) QueueStage(parts, Modifier.fillMaxSize()) else LyricsStage(parts, Modifier.fillMaxSize(), bar = 58.dp) }
            }
            if (slide.value < 0.98f) Column(Modifier.width(Edge).padding(top = phone.high * 0.30f).shown { 1f - segment(slide.value, 0f, 0.4f) }, Arrangement.spacedBy(26.dp)) {
                EdgeLabel(parts, StageView.LYRICS, Modifier, parts.view == null)
                EdgeLabel(parts, StageView.QUEUE, Modifier, parts.view == null)
            }
        }
        // Sayfa açıkken ötekine geçmek ve kapatmak.
        if (slide.value > 0.02f) Row(Modifier.align(Alignment.BottomStart).padding(start = Edge + 14.dp, bottom = phone.low + 14.dp).shown { segment(slide.value, 0.5f, 1f) }.background(Color.Black.copy(alpha = 0.34f), CircleShape).padding(4.dp), Arrangement.spacedBy(2.dp)) {
            ViewKey(parts, StageView.QUEUE, 44.dp, 22.dp)
            ViewKey(parts, StageView.LYRICS, 44.dp, 22.dp)
        }
    }
}

/** Kapak bütün ekran; yazılar ve düğmeler altta, kapağın kendi renginde eriyen perdenin üstünde. */
@Composable
private fun PhoneSleeve(parts: LookParts, phone: Phone) {
    val whole = phone.high + phone.low
    val side = min(whole, coverLimit(phone.song.coverKey).coerceAtLeast(phone.wide))
    val small = side < whole - 1.dp
    val open = parts.view != null
    val rise by animateFloatAsState(if (open) whole.value + 200f else 420f, glide(), label = "perde")
    Box(Modifier.fillMaxSize().clipToBounds()) {
        RisingCover(parts, phone, (phone.wide - side) / 2, 0.dp, side, 0.dp, if (small) Modifier.fadesSide(bottom = { 0.4f }) else Modifier)
        Box(Modifier.fillMaxSize().shown { segment(phone.sheet.progress, 0.35f, 0.9f) }.veil(parts.tone, { phone.high.value - rise - 60f }) { phone.high.value - rise + 250f })
        // Saat ve üstteki düğmeler açık kapakta da okunur.
        Box(Modifier.fillMaxWidth().height(110.dp).arrives(phone.sheet, 0.6f).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent))))
        Box(Modifier.fillMaxSize().arrives(phone.sheet, 0.6f)) {
            CollapseKey(parts, Modifier.offset(12.dp, phone.top + 2.dp), dark = true)
            Text(parts.listName, Modifier.at(70.dp, phone.top + 14.dp, phone.wide - 140.dp, 24.dp), Ink.copy(alpha = 0.85f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (open) PhoneView(parts, Modifier.at(18.dp, phone.top + 56.dp, phone.wide - 36.dp, phone.high - 316.dp - phone.top - 56.dp))
        }
        Box(Modifier.fillMaxSize().arrives(phone.sheet, ride = 0.4f)) {
            if (!open) Spoken(parts, Modifier.at(24.dp, phone.high - 414.dp, phone.wide - 48.dp, 68.dp))
            Row(Modifier.at(24.dp, phone.high - 336.dp, phone.wide - 36.dp, 92.dp), verticalAlignment = Alignment.CenterVertically) {
                Names(parts, if (open) lookName() else lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f), lines = if (open) 1 else 2)
                LikeKey(parts)
            }
            ProgressLine(parts.positionMs, phone.song.durationMs, Ink, parts.actions!!.seek, Modifier.at(24.dp, phone.high - 240.dp, phone.wide - 48.dp, 74.dp), waves = parts.now.isPlaying)
            PhoneTransport(parts, Modifier.at(18.dp, phone.high - 156.dp, phone.wide - 36.dp, 76.dp))
            PhoneKeys(parts, Modifier.at(18.dp, phone.high - 64.dp, phone.wide - 36.dp, 48.dp))
        }
    }
}

private val LineHigh = 62.dp
private val OpenHigh = 366.dp

/** Açık satırın üstü ve altı. Sözler açılınca büyür, yalnız iki komşu satır görünür. */
private fun Phone.rowPlace(open: Boolean): Pair<Dp, Dp> {
    val head = top + 52.dp
    if (open) return head + LineHigh to high - LineHigh
    val from = head + ((high - head - OpenHigh).coerceAtLeast(0.dp)) * 0.42f
    return from to from + OpenHigh
}

/** Çalan liste; çalan şarkının satırı olduğu yerde açılır, öncesi üstünde, sonrası altında durur. */
@Composable
private fun PhoneRow(parts: LookParts, phone: Phone) {
    val open = parts.view != null
    val (from, to) = phone.rowPlace(open)
    val upper by animateFloatAsState(from.value, glide(), label = "satırın üstü")
    val lower by animateFloatAsState(to.value, glide(), label = "satırın altı")
    val small by animateFloatAsState(if (open) 1f else 0f, glide(), label = "satır kapağı")
    val head = phone.top + 52.dp
    val now = parts.queue.currentIndex.coerceAtLeast(0)
    val before = remember(parts.queue.items, now) { parts.queue.items.take(now).asReversed() }
    val after = remember(parts.queue.items, now) { parts.queue.items.drop(now + 1) }
    Box(Modifier.fillMaxSize().arrives(phone.sheet)) {
        val past = rememberLazyListState()
        val next = rememberLazyListState()
        LaunchedEffect(now) { past.scrollToItem(0); next.scrollToItem(0) }
        LazyColumn(Modifier.at(0.dp, head, phone.wide, (upper.dp - head).coerceAtLeast(0.dp)).clipToBounds(), past, reverseLayout = true) { items(before, key = { it.id }) { PhoneLine(parts, it) } }
        LazyColumn(Modifier.at(0.dp, lower.dp, phone.wide, (phone.high + phone.low - lower.dp).coerceAtLeast(0.dp)).clipToBounds(), next) { items(after, key = { it.id }) { PhoneLine(parts, it) } }
        Row(Modifier.fillMaxWidth().height(head).background(MaterialTheme.colorScheme.background).padding(start = 8.dp, top = phone.top, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CollapseKey(parts)
            Text(parts.listName, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MoreKey(parts)
        }
    }
    Box(Modifier.offset { IntOffset(0, upper.dp.roundToPx()) }.fillMaxWidth().height((lower - upper).dp).risesFrom(phone.sheet, upper.dp, 0.3f).background(parts.tone))
    // Kapak açılınca küçülüp köşeye çekilir.
    val side = 132.dp
    Box(Modifier.fillMaxSize().graphicsLayer {
        transformOrigin = TransformOrigin(18.dp.toPx() / size.width, (upper.dp + 18.dp).toPx() / size.height)
        lerp(1f, 52.dp / side, small).let { scaleX = it; scaleY = it }
        translationY = -8.dp.toPx() * small
    }) { RisingCover(parts, phone, 18.dp, upper.dp + 18.dp, side, 14.dp) }
    Box(Modifier.fillMaxSize().risesFrom(phone.sheet, upper.dp, 0.55f)) {
        Crossfade(open, Modifier.at(0.dp, upper.dp, phone.wide, (lower - upper).dp).clipToBounds(), glide(), label = "satır") { big ->
            Box(Modifier.fillMaxSize()) {
                if (big) {
                    Row(Modifier.at(84.dp, 8.dp, phone.wide - 92.dp, 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Names(parts, lookName(), MaterialTheme.typography.bodySmall, Modifier.weight(1f), lines = 1)
                        ViewKey(parts, StageView.LYRICS, 44.dp, 22.dp)
                        ViewKey(parts, StageView.QUEUE, 44.dp, 22.dp)
                    }
                    PhoneView(parts, Modifier.fillMaxSize().padding(16.dp, 76.dp, 16.dp, 170.dp))
                } else {
                    Box(Modifier.at(166.dp, 18.dp, phone.wide - 178.dp, 100.dp), Alignment.CenterStart) { Names(parts, MaterialTheme.typography.headlineSmall, MaterialTheme.typography.bodyMedium, Modifier.fillMaxWidth()) }
                    Row(Modifier.at(154.dp, 110.dp, phone.wide - 166.dp, 48.dp)) {
                        LikeKey(parts)
                        ViewKey(parts, StageView.LYRICS)
                        ViewKey(parts, StageView.QUEUE)
                    }
                    Row(Modifier.at(18.dp, 306.dp, phone.wide - 36.dp, 48.dp), Arrangement.SpaceBetween) {
                        ShuffleKey(parts)
                        RepeatKey(parts)
                        OutputKey(parts)
                        SleepKey(parts)
                    }
                }
                ProgressLine(parts.positionMs, phone.song.durationMs, Ink, parts.actions!!.seek, if (big) Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp).fillMaxWidth().padding(horizontal = 20.dp).height(74.dp) else Modifier.at(20.dp, 162.dp, phone.wide - 40.dp, 74.dp), waves = parts.now.isPlaying)
                Box(if (big) Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).fillMaxWidth() else Modifier.at(0.dp, 228.dp, phone.wide, 76.dp), Alignment.Center) { Transport(parts, 72.dp, 56.dp, 10.dp) }
            }
        }
    }
}

@Composable
private fun PhoneLine(parts: LookParts, item: QueueItem) {
    val song by remember(item.songId) { parts.songOf(item.songId) }.collectAsStateWithLifecycle(null)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().height(LineHigh).clickable(role = Role.Button) { parts.jump(item.id) }.padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SmallCover(song?.coverKey, song?.coverColor, Modifier.size(44.dp), RoundedCornerShape(9.dp))
        Column(Modifier.weight(1f)) {
            Text(song?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song?.artist.orEmpty(), color = quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        song?.let { Text(formatTime(it.durationMs), color = quiet, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")) }
    }
}

/** Çalan bloğun üst kenarı. */
private fun Phone.eveningTop(view: StageView?): Dp = high - if (view != null) 226.dp else min(high * 0.52f, wide + 24.dp)

/** Akşam planı: altta çalan, üstünde yukarı doğru sıradakiler, her biri çalacağı saatle; tepede müziğin kaçta biteceği. */
@Composable
private fun PhoneEvening(parts: LookParts, phone: Phone) {
    val open = parts.view != null
    val edge by animateFloatAsState(phone.eveningTop(parts.view).value, glide(), label = "blok")
    val block = phone.high - edge.dp
    Box(Modifier.fillMaxSize().arrives(phone.sheet)) {
        Crossfade(parts.view, Modifier.fillMaxWidth().height(edge.dp).clipToBounds(), glide(), label = "akşam") { view ->
            when (view) {
                // Başlığın altından başlar; onun yüksekliği en az 92 birimdir.
                StageView.QUEUE -> QueueStage(parts, Modifier.fillMaxSize().padding(12.dp, maxOf(phone.top, 36.dp) + 60.dp, 12.dp, 0.dp))
                StageView.LYRICS -> Box(Modifier.fillMaxSize().background(lerp(parts.tone, MaterialTheme.colorScheme.background, 0.4f))) { LyricsStage(parts, Modifier.fillMaxSize().padding(18.dp, phone.top + 58.dp, 18.dp, 8.dp), bar = 56.dp) }
                else -> Times(parts, phone.wide, phone.eveningTop(null), Modifier)
            }
        }
        if (parts.view != StageView.LYRICS) EveningHeader(parts, parts.view == StageView.QUEUE, Modifier.fillMaxWidth(), { 1f }) { CollapseKey(parts) }
        else Row(Modifier.fillMaxWidth().padding(8.dp, phone.top + 2.dp), Arrangement.SpaceBetween) { CollapseKey(parts); MoreKey(parts) }
    }
    Box(Modifier.offset { IntOffset(0, edge.dp.roundToPx()) }.fillMaxWidth().height(block + phone.low).clipToBoundsWhen { phone.sheet.progress > 0.98f }) {
        Box(Modifier.fillMaxSize().risesFrom(phone.sheet, edge.dp, 0.3f).background(parts.tone))
        // Kapağın yeri bloğun içinde; büyürken ekrandaki yerinden hesaplanır.
        Box(Modifier.offset { IntOffset(0, -edge.dp.roundToPx()) }.size(phone.wide, phone.high)) { RisingCover(parts, phone, 0.dp, edge.dp, phone.wide, 0.dp) }
        Box(Modifier.fillMaxSize().risesFrom(phone.sheet, edge.dp, 0.4f).veil(parts.tone, { block.value - 325f }) { block.value - 120f })
        Box(Modifier.fillMaxWidth().height(block).arrives(phone.sheet, ride = 0.4f)) {
            Row(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 10.dp, bottom = 158.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Names(parts, if (open) lookName() else lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f), lines = if (open) 1 else 2)
                ViewKey(parts, StageView.LYRICS)
                LikeKey(parts)
            }
            ProgressLine(parts.positionMs, phone.song.durationMs, Ink, parts.actions!!.seek, Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp).fillMaxWidth().padding(horizontal = 22.dp), waves = parts.now.isPlaying)
            PhoneTransport(parts, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).fillMaxWidth().padding(horizontal = 16.dp))
        }
    }
}

/** Yalnız yerine oturunca kırpılır: büyürken kapak mini oynatıcının yerinden gelir. */
private fun Modifier.clipToBoundsWhen(on: () -> Boolean): Modifier = graphicsLayer { clip = on() }

private val PhoneDesk = 276.dp

/** Cetvel: altta şarkının dalgası bütün ende, üstünde kapak ya da sözler. */
@Composable
private fun PhoneRuler(parts: LookParts, phone: Phone) {
    val desk = phone.high - PhoneDesk
    val open = parts.view != null
    val aside = animateFloatAsState(if (open) 1f else 0f, glide(), label = "kapak çekilir")
    val ground = MaterialTheme.colorScheme.background
    val tone = parts.tone
    Box(Modifier.fillMaxWidth().height(desk).arrives(phone.sheet, 0.4f).drawBehind { drawRect(Brush.verticalGradient(listOf(ground, tone.copy(alpha = 0.95f)))) })
    val room = desk - phone.top - 56.dp
    val side = min(phone.wide - 64.dp, room - 92.dp)
    val y = phone.top + 52.dp + (room - side - 84.dp).coerceAtLeast(0.dp) / 2
    if (aside.value < 0.98f) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - segment(aside.value, 0f, 0.7f); lerp(1f, 0.92f, aside.value).let { scaleX = it; scaleY = it } }) { RisingCover(parts, phone, (phone.wide - side) / 2, y, side, 18.dp) }
        Spoken(parts, Modifier.at((phone.wide - side) / 2, y + side + 12.dp, side, 68.dp).arrives(phone.sheet, 0.6f).shown { 1f - segment(aside.value, 0f, 0.5f) })
    }
    Box(Modifier.fillMaxSize().arrives(phone.sheet, 0.6f)) {
        Row(Modifier.fillMaxWidth().padding(10.dp, phone.top + 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            CollapseKey(parts)
            Text(parts.listName, Modifier.weight(1f), Ink.copy(alpha = 0.8f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MoreKey(parts, 46.dp)
        }
        PhoneView(parts, Modifier.at(16.dp, phone.top + 54.dp, phone.wide - 32.dp, desk - phone.top - 62.dp))
    }
    Box(Modifier.fillMaxSize().arrives(phone.sheet, 0.3f, ride = 0.4f)) {
        Box(Modifier.offset(y = desk).fillMaxWidth().height(PhoneDesk + phone.low).background(Color(0xFF1A1A1D)).drawBehind { drawRect(Color(0xFF33333A), Offset.Zero, Size(size.width, 1.dp.toPx())) }) {
            var seeking by remember { mutableStateOf<Long?>(null) }
            var fine by remember { mutableFloatStateOf(1f) }
            val quiet = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA)
            Row(Modifier.at(20.dp, 12.dp, phone.wide - 40.dp, 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(phone.song.title, color = Ink, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(songLine(parts.now, phone.song), color = quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatTime(seeking ?: parts.positionMs()), color = Ink, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
                    if (seeking != null && fine < 1f) Text(stringResource(if (fine < 0.2f) R.string.ruler_finest else R.string.ruler_fine), color = quiet, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            Ruler(parts, Modifier.at(20.dp, 70.dp, phone.wide - 40.dp, 70.dp)) { at, speed -> seeking = at; fine = speed }
            RulerKeys(parts, Modifier.at(20.dp, 150.dp, phone.wide - 40.dp, 60.dp))
            Row(Modifier.at(14.dp, 218.dp, phone.wide - 28.dp, 48.dp), Arrangement.SpaceBetween) {
                ViewKey(parts, StageView.LYRICS)
                ViewKey(parts, StageView.QUEUE)
                LikeKey(parts)
                ShuffleKey(parts)
                RepeatKey(parts)
                SleepKey(parts)
            }
        }
    }
}
