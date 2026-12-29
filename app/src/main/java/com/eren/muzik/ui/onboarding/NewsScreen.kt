package com.eren.muzik.ui.onboarding

import com.eren.muzik.ui.tablet.rememberTabletShape
import com.eren.muzik.ui.tablet.TabletShape
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.BrandInk
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Yenilikler: önce hepsinin listesi, sonra her biri bütün ekranı kaplayan kendi sahnesiyle. Saat ve gezinme çubukları
 * gizlenir, arkada yeniliğin rengi akar; maddeler "Ayrıntılar"ın içindedir. Kaydırınca ya da düğmeyle ilerler.
 * İlk kurulumda karşılamanın arkasından, güncellemeden sonra açılışta gelir.
 */
@Composable
fun NewsScreen(news: List<News>, covers: List<SongListItem>, onDone: () -> Unit) {
    // Tek yenilik için liste sayfası açılmaz.
    val first = if (news.size > 1) 1 else 0
    val pager = rememberPagerState { news.size + first }
    val scope = rememberCoroutineScope()
    fun go(page: Int) { scope.launch { if (Motion.enabled) pager.animateScrollToPage(page, animationSpec = Motion.defaultSpatial()) else pager.scrollToPage(page) } }
    val layout = rememberNewsLayout()
    val step = pager.targetPage
    val last = step >= pager.pageCount - 1
    BackHandler(step > 0) { go(step - 1) }
    HidesBars()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NewsGround(news, first, pager, MaterialTheme.colorScheme.background)
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
            fun away() = pager.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
            if (page < first) Contents(news, covers, layout) { go(it + first) } else Story(news[page - first], page - first, news.size, covers, layout, ::away)
        }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().barTop().padding(24.dp, 6.dp, 12.dp, 0.dp).heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clearAndSetSemantics { }, Arrangement.spacedBy(4.dp)) {
                repeat(pager.pageCount) { i ->
                    Box(Modifier.weight(1f).height(3.dp).drawBehind {
                        val full = (pager.currentPage + pager.currentPageOffsetFraction - i + 1f).coerceIn(0f, 1f)
                        drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = CornerRadius(size.height))
                        drawRoundRect(Color.White, size = Size(size.width * full, size.height), cornerRadius = CornerRadius(size.height))
                    })
                }
            }
            if (last) Spacer(Modifier.width(12.dp)) else TextButton(onDone, Modifier.padding(vertical = 4.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))) { Text(stringResource(R.string.news_skip), color = Color.White) }
        }
        // Düğmeler yazıların olduğu yarıda durur; kıvrımın üstüne hiçbir şey gelmez.
        val corner = when (layout) { NewsLayout.TALL -> Alignment.BottomCenter; NewsLayout.SIDES -> Alignment.BottomEnd; NewsLayout.HALVES -> Alignment.BottomStart }
        val share = if (layout == NewsLayout.TALL) 1f else 0.5f
        Box(Modifier.align(corner).fillMaxWidth(share).height(if (layout == NewsLayout.HALVES) 110.dp else if (layout == NewsLayout.TALL) 112.dp else 150.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to MaterialTheme.colorScheme.background)))
        Row(Modifier.align(corner).barBottom().widthIn(max = 620.dp).fillMaxWidth(share).padding(24.dp, 0.dp, 24.dp, 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            AnimatedVisibility(step > 0) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), { go(step - 1) }, Modifier.background(Color.White.copy(alpha = 0.14f), CircleShape), tint = Color.White, size = 58.dp)
            }
            Button({ if (last) onDone() else go(step + 1) }, Modifier.weight(1f).heightIn(min = 58.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) {
                Text(stringResource(if (last) R.string.welcome_finish else if (step < first) R.string.news_look else R.string.welcome_next), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Kapak sayfası: üstte süzülen kapaklar, altında bütün yenilikler. Dokunulan açılır. */
@Composable
private fun Contents(news: List<News>, covers: List<SongListItem>, layout: NewsLayout, onOpen: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val ground = MaterialTheme.colorScheme.background
    val time = clock(40)
    // Kapaklar yakından açılıp yerine çekilir.
    val open = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(1_500, easing = FastOutSlowInEasing)) }
    val tile = maxWidth.coerceAtMost(560.dp) * 0.3f
    val wide = constraints.maxWidth
    Column(
        Modifier.fillMaxWidth(if (layout == NewsLayout.SIDES) 0.5f else 1f).height(when (layout) { NewsLayout.TALL -> maxHeight * 0.58f; NewsLayout.SIDES -> maxHeight; NewsLayout.HALVES -> maxHeight / 2 }).clipToBounds().clearAndSetSemantics { }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                // Kapaklar üstte ve altta akan zemine erir; kenar çizgisi kalmaz.
                drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.3f to Color.Black, 0.55f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            }
            .wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer { val near = 1f - open.value; rotationZ = -9f - 7f * near; translationX = -tile.toPx(); translationY = -tile.toPx() * 0.25f; scaleX = 1f + 0.55f * near; scaleY = scaleX; alpha = (open.value * 2f).coerceAtMost(1f) },
        Arrangement.spacedBy(12.dp),
    ) {
        val turns = with(LocalDensity.current) { (wide / ((tile + 12.dp) * 6).toPx()).toInt() + 2 }
        repeat(if (layout == NewsLayout.SIDES) 9 else 5) { row ->
            // Altı kapak bir tur; başa dönüş görünmez.
            Row(Modifier.graphicsLayer { val way = time.value / 40f; translationX = -(if (row % 2 == 0) way else 1f - way) * 6 * (tile + 12.dp).toPx() }, Arrangement.spacedBy(12.dp)) {
                repeat(6 * turns) { i -> Art(covers, (i + row * 2) % 6, Modifier.size(tile), 24) }
            }
        }
    }
    val place = when (layout) {
        NewsLayout.TALL -> Modifier.align(Alignment.TopCenter).widthIn(max = 620.dp).fillMaxSize()
        NewsLayout.SIDES -> Modifier.align(Alignment.TopEnd).fillMaxWidth(0.5f).fillMaxHeight()
        NewsLayout.HALVES -> Modifier.align(Alignment.BottomStart).fillMaxWidth().height(maxHeight / 2)
    }
    val top = when (layout) { NewsLayout.TALL -> maxHeight * 0.29f; NewsLayout.SIDES -> 96.dp; NewsLayout.HALVES -> 14.dp }
    Column(place.verticalScroll(rememberScrollState()).barBottom().padding(24.dp, top, 24.dp, 96.dp)) {
        Text(stringResource(R.string.news_all), Modifier.semantics { heading() }, Color.White, style = (if (layout == NewsLayout.HALVES) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineLarge.copy(fontSize = 50.sp, lineHeight = 54.sp)).copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp))
        Text(pluralStringResource(R.plurals.news_all_text, news.size, news.size), Modifier.padding(top = 6.dp, bottom = 18.dp), Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyLarge)
        news.forEachIndexed { i, item ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { onOpen(i) }.heightIn(min = 64.dp).padding(6.dp, 7.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Badge(item.icon, item.color, 50)
                Text(stringResource(item.title), Modifier.weight(1f), Color.White, style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(20.dp), Color.White.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun Badge(icon: Int, color: Long, side: Int) = Box(Modifier.size(side.dp).background(Color(color).copy(alpha = 0.2f), RoundedCornerShape((side * 0.36f).dp)), Alignment.Center) {
    Icon(painterResource(icon), null, Modifier.size((side * 0.48f).dp), Color(color))
}

/** Yazılarla örneğin nasıl yan yana geldiği. */
private enum class NewsLayout {
    /** Telefon ve dik tablet: örnek üstte, yazı altta. */
    TALL,

    /** Yatay tablet ve açık katlanabilir: örnek solda, yazı ve düğmeler sağda. */
    SIDES,

    /** Masada yarı açık: örnek üst yarıda, yazı altta iki sütun. */
    HALVES,
}

@Composable
private fun rememberNewsLayout(): NewsLayout {
    val size = LocalWindowInfo.current.containerSize
    return when (rememberTabletShape()) {
        TabletShape.TABLETOP -> NewsLayout.HALVES
        TabletShape.BOOK -> NewsLayout.SIDES
        TabletShape.WIDE -> if (size.width > size.height) NewsLayout.SIDES else NewsLayout.TALL
        else -> NewsLayout.TALL
    }
}

/** Bir yenilik: canlı örneği, ne olduğu ve üç ayrıntısı. */
@Composable
private fun Story(item: News, index: Int, count: Int, covers: List<SongListItem>, layout: NewsLayout, away: () -> Float) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val ground = MaterialTheme.colorScheme.background
    // Örnek sayfadan yavaş kayar, derinlik verir.
    val drift = Modifier.graphicsLayer { translationX = away() * size.width * 0.35f; alpha = 1f - 0.6f * abs(away()) }.clearAndSetSemantics { }
    val high = maxHeight
    when (layout) {
        NewsLayout.TALL -> {
            var details by rememberSaveable { mutableStateOf(false) }
            val lift by animateFloatAsState(if (details) 1f else 0f, Motion.defaultSpatial(), label = "ayrıntı")
            val bleeds = item == News.WALL
            // Örnekler telefon eninde tasarlandı; geniş ekranda büyüyüp dağılmasınlar. Duvar kâğıdı bütün ekranı kaplar.
            Box(
                Modifier.align(Alignment.TopCenter).then(if (bleeds) Modifier.fillMaxSize() else Modifier.widthIn(max = 520.dp).fillMaxWidth().fillMaxHeight(0.86f).padding(top = if (maxWidth > 600.dp) high * 0.09f else 0.dp))
                    .then(drift).graphicsLayer {
                        // Ayrıntılar açılınca sahne yukarı çekilir; kapalıyken ekranın ortasına iner.
                        if (!bleeds) translationY = size.height * (if (item.big) 0f else 0.075f) * (1 - lift) - size.height * 0.05f * lift
                        val small = if (bleeds) 1f else 1f - 0.12f * lift
                        scaleX = small
                        scaleY = small
                    },
            ) { NewsShow(item, covers, big = true) }
            // Gölge kaydırılan alanın dışında çizilir ki üstü kesilmesin.
            val dark = ground.copy(alpha = if (item.big) 0.88f else 0.30f + 0.5f * lift)
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = high).drawBehind { drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to dark, endY = 190.dp.toPx())) }
                    .wrapContentWidth().widthIn(max = 620.dp).fillMaxWidth().barTop().padding(top = 60.dp).verticalScroll(rememberScrollState()),
                Arrangement.Bottom,
            ) {
                Column(
                    Modifier.fillMaxWidth().barBottom().padding(24.dp, 8.dp, 24.dp, 112.dp),
                    Arrangement.spacedBy(10.dp),
                ) {
                    Heading(item, index, count, away)
                    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        if (item == News.ROOM) RoomListen() else if (item == News.LOOKS) LookChoice() else if (item == News.PLAYERS) PlayerChoice()
                        val turn by animateFloatAsState(if (details) 180f else 0f, Motion.defaultEffects(), label = "ok")
                        if (item != News.ROOM || !RoomPlay.on) TextButton(
                            { details = !details }, Modifier.heightIn(min = 50.dp), shape = CircleShape, colors = ButtonDefaults.textButtonColors(Color.White.copy(alpha = 0.14f), Color.White),
                        ) {
                            Text(stringResource(if (details) R.string.news_less else R.string.news_more), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleSmall)
                            Icon(painterResource(R.drawable.ic_collapse), null, Modifier.padding(start = 6.dp).size(18.dp).graphicsLayer { rotationZ = 180f + turn })
                        }
                    }
                    AnimatedVisibility(details, enter = fadeIn() + expandVertically(expandFrom = Alignment.Top), exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)) { Points(item, Modifier.padding(top = 8.dp)) }
                }
            }
        }
        NewsLayout.SIDES -> Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds(), Alignment.Center) {
                // Örnek kendi alanının üst yarısını kullanır; ortalansın diye biraz aşağıdan başlar.
                Box(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(top = high * 0.12f).then(drift)) { NewsShow(item, covers) }
            }
            Column(Modifier.weight(1f).fillMaxHeight().barTop().padding(top = 56.dp).verticalScroll(rememberScrollState()).barBottom().padding(28.dp, 0.dp, 28.dp, 100.dp).heightIn(min = high - 200.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Heading(item, index, count, away)
                if (item == News.ROOM) RoomListen() else if (item == News.LOOKS) LookChoice() else if (item == News.PLAYERS) PlayerChoice()
                Points(item, Modifier.padding(top = 10.dp))
            }
        }
        NewsLayout.HALVES -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(high / 2).clipToBounds(), Alignment.TopCenter) {
                Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).widthIn(max = 480.dp).fillMaxWidth().height(high * 0.82f).then(drift)) { NewsShow(item, covers) }
            }
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(24.dp, 14.dp, 24.dp, 96.dp), Arrangement.spacedBy(8.dp)) { Heading(item, index, count, away); if (item == News.ROOM) RoomListen() else if (item == News.LOOKS) LookChoice() else if (item == News.PLAYERS) PlayerChoice() }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).barBottom().padding(24.dp, 20.dp)) { Points(item, Modifier) }
            }
        }
    }
}

/** Yazı sahneden hızlı kayar: her satırı bir öncekinden biraz sonra yerine oturur. */
@Composable
private fun Heading(item: News, index: Int, count: Int, away: () -> Float) {
    fun drift(share: Float) = Modifier.graphicsLayer { translationX = -away() * size.width * share; alpha = (1f - 1.5f * abs(away())).coerceAtLeast(0f) }
    Text(stringResource(R.string.news_new, index + 1, count), drift(0.10f), Color(item.color), style = MaterialTheme.typography.labelLarge)
    Text(
        stringResource(item.title), drift(0.24f).semantics { heading() }, Color.White,
        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 43.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.2).sp),
    )
    Text(stringResource(item.text), drift(0.40f), Color.White.copy(alpha = 0.84f), style = MaterialTheme.typography.bodyLarge)
}

/** Çubuklar gizliyken de yerleri korunur; gizlenirken hiçbir şey sıçramaz. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Modifier.barTop() = windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Modifier.barBottom() = windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)

@Composable
private fun Points(item: News, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    stringArrayResource(item.points).forEachIndexed { i, point ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(item.icons[i], item.color, 38)
            Column(Modifier.weight(1f)) {
                Text(point.substringBefore('|'), color = Color.White, style = MaterialTheme.typography.titleSmall)
                Text(point.substringAfter('|'), color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
