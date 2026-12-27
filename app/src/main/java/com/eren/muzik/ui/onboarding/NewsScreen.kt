package com.eren.muzik.ui.onboarding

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.graphics.Brush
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
 * Yenilikler: önce hepsinin listesi, sonra her biri kendi canlı örneği ve ayrıntılarıyla. Kaydırınca ya da düğmeyle ilerler.
 * İlk kurulumda karşılamanın arkasından, güncellemeden sonra açılışta gelir.
 */
@Composable
fun NewsScreen(news: List<News>, covers: List<SongListItem>, onDone: () -> Unit) {
    // Tek yenilik için liste sayfası açılmaz.
    val first = if (news.size > 1) 1 else 0
    val pager = rememberPagerState { news.size + first }
    val scope = rememberCoroutineScope()
    fun go(page: Int) { scope.launch { if (Motion.enabled) pager.animateScrollToPage(page, animationSpec = Motion.defaultSpatial()) else pager.scrollToPage(page) } }
    val step = pager.targetPage
    val last = step >= pager.pageCount - 1
    BackHandler(step > 0) { go(step - 1) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
            fun away() = pager.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
            if (page < first) Contents(news, covers) { go(it + first) } else Story(news[page - first], page - first, news.size, covers, ::away)
        }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(24.dp, 6.dp, 12.dp, 0.dp).heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clearAndSetSemantics { }, Arrangement.spacedBy(4.dp)) {
                repeat(pager.pageCount) { i ->
                    Box(Modifier.weight(1f).height(3.dp).drawBehind {
                        val full = (pager.currentPage + pager.currentPageOffsetFraction - i + 1f).coerceIn(0f, 1f)
                        drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = CornerRadius(size.height))
                        drawRoundRect(Color.White, size = Size(size.width * full, size.height), cornerRadius = CornerRadius(size.height))
                    })
                }
            }
            if (last) Spacer(Modifier.width(12.dp)) else TextButton(onDone) { Text(stringResource(R.string.news_skip), color = Color.White) }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to MaterialTheme.colorScheme.background)))
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().widthIn(max = 620.dp).fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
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
private fun Contents(news: List<News>, covers: List<SongListItem>, onOpen: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val ground = MaterialTheme.colorScheme.background
    val time = clock(40)
    val tile = maxWidth.coerceAtMost(560.dp) * 0.3f
    val wide = constraints.maxWidth
    Column(
        Modifier.fillMaxWidth().height(maxHeight * 0.42f).clipToBounds().clearAndSetSemantics { }.drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0.55f), 0.35f to Color.Transparent, 1f to ground)) }
            .wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer { rotationZ = -9f; translationX = -tile.toPx(); translationY = -tile.toPx() * 0.25f },
        Arrangement.spacedBy(12.dp),
    ) {
        val turns = with(LocalDensity.current) { (wide / ((tile + 12.dp) * 6).toPx()).toInt() + 2 }
        repeat(4) { row ->
            // Altı kapak bir tur; başa dönüş görünmez.
            Row(Modifier.graphicsLayer { val way = time.value / 40f; translationX = -(if (row % 2 == 0) way else 1f - way) * 6 * (tile + 12.dp).toPx() }, Arrangement.spacedBy(12.dp)) {
                repeat(6 * turns) { i -> Art(covers, (i + row * 2) % 6, Modifier.size(tile), 24) }
            }
        }
    }
    Column(Modifier.align(Alignment.TopCenter).widthIn(max = 620.dp).fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp, maxHeight * 0.30f, 24.dp, 96.dp)) {
        Text(stringResource(R.string.news_all), Modifier.semantics { heading() }, Color.White, style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp))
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

/** Bir yenilik: üstte canlı örneği, altında ne olduğu ve üç ayrıntısı. */
@Composable
private fun Story(item: News, index: Int, count: Int, covers: List<SongListItem>, away: () -> Float) = Box(Modifier.fillMaxSize()) {
    val ground = MaterialTheme.colorScheme.background
    // Örnek sayfadan yavaş kayar, derinlik verir.
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.86f).graphicsLayer { translationX = away() * size.width * 0.35f; alpha = 1f - 0.6f * abs(away()) }.clearAndSetSemantics { }) { NewsShow(item, covers) }
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp).fillMaxSize().statusBarsPadding().padding(top = 48.dp).verticalScroll(rememberScrollState()), Arrangement.Bottom) {
        Column(
            Modifier.fillMaxWidth().drawBehind {
                val soft = 56.dp.toPx()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to ground, startY = -soft, endY = soft), Offset(0f, -soft), Size(size.width, size.height + soft))
            }.navigationBarsPadding().padding(24.dp, 8.dp, 24.dp, 94.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.news_new, index + 1, count), color = Color(item.color), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(item.title), Modifier.semantics { heading() }, Color.White, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.8).sp))
            Text(stringResource(item.text), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
            Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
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
        }
    }
}
