package com.eren.muzik.ui.onboarding

import androidx.compose.runtime.SideEffect
import com.eren.muzik.ui.components.FireworksLayer
import com.eren.muzik.ui.components.Fireworks
import com.eren.muzik.ui.components.ChristmasTree
import com.eren.muzik.ui.components.Snowfall
import com.eren.muzik.ui.components.rememberSnow
import com.eren.muzik.ui.components.LiveCover
import com.eren.muzik.ui.components.CoverStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.runtime.key
import com.eren.muzik.ui.share.meetingAura
import com.eren.muzik.ui.share.MeetingDiscs
import com.eren.muzik.ui.share.DiscLook
import com.eren.muzik.radio.GenreColors
import androidx.compose.foundation.layout.width
import androidx.compose.ui.zIndex
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.wrapContentWidth
import com.eren.muzik.ui.player.MixingLine
import com.eren.muzik.ui.player.MixingLook
import com.eren.muzik.ui.radio.GenreMix
import com.eren.muzik.ui.components.rememberBackdrop
import com.eren.muzik.ui.components.feeds
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.LyricWord
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.SongLyrics
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.glass
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.dj.SpokenLine
import com.eren.muzik.ui.dj.stageStyle
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.LiveLyric
import com.eren.muzik.ui.player.LyricsView
import com.eren.muzik.ui.player.TranslationView
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/** Güncellemeyle gelen özellik. [since] geldiği sürüm kodu; o sürümden önce son kez bakan görür. */
enum class News(val since: Int, @param:StringRes val title: Int, @param:StringRes val text: Int) {
    WINTER(47, R.string.news_winter, R.string.news_winter_text),
    FOR_YOU(46, R.string.news_for_you, R.string.news_for_you_text),
    PC(44, R.string.news_pc, R.string.news_pc_text),
    TOUCH(42, R.string.news_touch, R.string.news_touch_text),
    CAR(42, R.string.news_car, R.string.news_car_text),
    RADIO(40, R.string.news_radio, R.string.news_radio_text),
    MIXING(40, R.string.news_mixing, R.string.news_mixing_text),
    GLASS(38, R.string.news_glass, R.string.news_glass_text),
    DJ(37, R.string.news_dj, R.string.news_dj_text),
    MIX(37, R.string.news_mix, R.string.news_mix_text),
    LYRIC(37, R.string.news_lyric, R.string.news_lyric_text);

    companion object {
        val latest = entries.maxOf { it.since }

        /** [seen] son gösterilen sürüm; hiç gösterilmediyse 0. Yeniler önce. */
        fun after(seen: Int): List<News> = entries.filter { it.since > seen }.sortedByDescending { it.since }
    }
}

/** Yenilikler: her biri kendi canlı örneğiyle, karşılama ekranının düzeninde. İlk kurulumda karşılamanın arkasından gelir. */
@Composable
fun NewsScreen(news: List<News>, covers: List<SongListItem>, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    val last = step >= news.lastIndex
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(
            step.coerceIn(news.indices), Modifier.fillMaxSize(), label = "yenilik",
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally(Motion.defaultSpatial()) { side * it / 5 } + fadeIn(Motion.defaultEffects())) togetherWith (slideOutHorizontally(Motion.defaultSpatial()) { -side * it / 5 } + fadeOut(Motion.fade()))
            },
        ) { shown ->
            val item = news[shown]
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                    when (item) {
                        News.WINTER -> WinterShow()
                        News.FOR_YOU -> ForYouShow()
                        News.PC -> PcShow(covers)
                        News.TOUCH -> TouchShow(covers)
                        News.CAR -> CarShow(covers)
                        News.RADIO -> RadioShow()
                        News.MIXING -> MixingShow(covers)
                        News.DJ -> DjShow()
                        News.GLASS -> GlassShow(covers)
                        News.MIX -> MixShow(covers)
                        News.LYRIC -> LyricShow(covers)
                    }
                }
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp, 0.dp, 28.dp, 150.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp, Alignment.Bottom)) {
                    Text(stringResource(R.string.news_new, shown + 1, news.size), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(item.title), Modifier.semantics { heading() }, Color.White, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 43.sp, letterSpacing = (-1).sp))
                    Text(stringResource(item.text), color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp), minLines = 3)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 28.dp)) {
            Button({ if (last) onDone() else step++ }, Modifier.fillMaxWidth().heightIn(min = 58.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) {
                Text(stringResource(if (last) R.string.welcome_finish else R.string.welcome_next), style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth().height(64.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Dots(step, news.size)
                if (!last) TextButton(onDone) { Text(stringResource(R.string.news_skip), color = Color.White) }
            }
        }
    }
}

/** Saniye; sistem animasyonları kapalıysa durur. */
@Composable
private fun clock(period: Int): State<Float> =
    if (Motion.enabled) rememberInfiniteTransition("saat").animateFloat(0f, period.toFloat(), infiniteRepeatable(tween(period * 1_000, easing = LinearEasing), RepeatMode.Restart), label = "saat")
    else remember { mutableFloatStateOf(period * 0.35f) }

private val COLORS = listOf(0xFFFF8A1F, 0xFF1F7FB5, 0xFFD6246E, 0xFF2F9E7A, 0xFF7A5BD0, 0xFFE0B021).map { it.toInt() }

@Composable
private fun Art(covers: List<SongListItem>, index: Int, modifier: Modifier, corner: Int = 24) {
    val song = covers.getOrNull(index)
    Cover(song?.coverKey, song?.coverColor ?: COLORS[index % COLORS.size], modifier, large = true, shape = RoundedCornerShape(corner.dp))
}

/** Hareketli kapaklar üç sütunda, ters yönlere süzülür. */
/** Karın altında ağaç, arkasında havai fişekler. */
@Composable
private fun WinterShow() = BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xFF3A1030), 0.6f to MaterialTheme.colorScheme.background))) {
    val snow = rememberSnow(true)
    val sky = remember { Fireworks() }
    SideEffect { snow.festive = true }
    LaunchedEffect(Unit) { while (Motion.enabled) { delay(1_300); sky.launch(1) } }
    FireworksLayer(sky, Modifier.fillMaxSize())
    ChristmasTree(snow, Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.08f).size(maxHeight * 0.40f, maxHeight * 0.5f))
    Snowfall(snow, Modifier.fillMaxSize())
}

@Composable
private fun ForYouShow() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val names = listOf(
        R.string.mix_daily to CoverStyle.SUNRISE, R.string.mix_energy to CoverStyle.RAYS, R.string.discovery to CoverStyle.CONTOUR, R.string.mix_repeat to CoverStyle.RINGS, R.string.mix_chill to CoverStyle.SILK, R.string.mix_long to CoverStyle.ROAD,
    )
    val time = clock(36)
    val tile = maxWidth * 0.46f
    val ground = MaterialTheme.colorScheme.background
    Row(
        Modifier.fillMaxWidth().height(maxHeight * 0.6f).clipToBounds().drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to ground)) }.padding(horizontal = maxWidth * 0.025f),
        Arrangement.spacedBy(maxWidth * 0.03f),
    ) {
        repeat(2) { column ->
            // Üç kapak bir tur; ikinci üç birincinin aynısıdır, başa dönüş görünmez.
            Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer { val way = time.value / 36f; translationY = -(if (column == 0) way else 1f - way) * 3 * (tile + 12.dp).toPx() }, Arrangement.spacedBy(12.dp)) {
                repeat(6) { i -> names[(i % 3) * 2 + column].let { (name, style) -> LiveCover(stringResource(name), style, Modifier.size(tile)) } }
            }
        }
    }
}

/** Bilgisayar penceresi ve önünde kumanda olan telefon; şarkı ikisinde birlikte değişir. */
@Composable
private fun PcShow(covers: List<SongListItem>) {
    var now by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (Motion.enabled) {
            delay(2_600)
            now = (now + 1) % 4
        }
    }
    val ground = Color(0xFF1C1C20)
    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(0.52f).statusBarsPadding().padding(24.dp, 12.dp), Alignment.Center) {
        // Tablette de telefondaki boyunda: enine yayılırsa yazının üstüne iner.
        Box(Modifier.width(minOf(maxWidth, maxHeight * 1.2f, 460.dp)), Alignment.Center) {
        Row(Modifier.padding(bottom = 44.dp).fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(22.dp)).background(ground).border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            Column(Modifier.width(26.dp).fillMaxHeight(), Arrangement.spacedBy(9.dp), Alignment.CenterHorizontally) { repeat(5) { Box(Modifier.size(if (it == 1) 24.dp else 14.dp).background(Color.White.copy(alpha = if (it == 1) 1f else 0.28f), RoundedCornerShape(7.dp))) } }
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(9.dp)) {
                repeat(4) { i ->
                    val on by animateFloatAsState(if (i == now) 1f else 0f, Motion.defaultEffects(), label = "satır")
                    Row(Modifier.fillMaxWidth().weight(1f).background(Color.White.copy(alpha = 0.12f * on), RoundedCornerShape(12.dp)).padding(5.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                        Art(covers, i, Modifier.fillMaxHeight().aspectRatio(1f), 8)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size((54 + i * 13 % 34).dp, 7.dp).background(Color.White.copy(alpha = 0.45f + 0.55f * on), CircleShape))
                            Box(Modifier.size(38.dp, 5.dp).background(Color.White.copy(alpha = 0.25f), CircleShape))
                        }
                    }
                }
            }
            AnimatedContent(now, Modifier.fillMaxHeight(0.62f).aspectRatio(1f), transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "kapak") { Art(covers, it, Modifier.fillMaxSize(), 14) }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).size(104.dp, 196.dp).clip(RoundedCornerShape(22.dp)).background(BrandInk).border(1.5.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(22.dp)).padding(11.dp),
            Arrangement.spacedBy(11.dp), Alignment.CenterHorizontally,
        ) {
            AnimatedContent(now, Modifier.fillMaxWidth().aspectRatio(1f), transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "kapak") { Art(covers, it, Modifier.fillMaxSize(), 13) }
            Box(Modifier.fillMaxWidth().height(5.dp).background(Color.White.copy(alpha = 0.25f), CircleShape)) { Box(Modifier.fillMaxWidth(0.4f).fillMaxHeight().background(Color.White, CircleShape)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_previous), null, Modifier.size(20.dp), Color.White)
                Box(Modifier.size(30.dp).background(Color.White, CircleShape), Alignment.Center) { Icon(painterResource(R.drawable.ic_pause), null, Modifier.size(16.dp), BrandInk) }
                Icon(painterResource(R.drawable.ic_next), null, Modifier.size(20.dp), Color.White)
            }
        }
        }
    }
}

@Composable
private fun DjShow() {
    val lines = stringArrayResource(R.array.news_dj_lines)
    var line by remember { mutableIntStateOf(0) }
    var word by remember { mutableIntStateOf(0) }
    var talking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            word = 0
            delay(700)
            talking = true
            lines[line].split(' ').forEach { part ->
                word++
                delay(130L + part.length * 45)
            }
            delay(500)
            talking = false
            delay(1_900)
            line = (line + 1) % lines.size
        }
    }
    DjHorizon(null, COLORS[line * 2 % COLORS.size], playing = true, talking, working = false, word, lines[line], remember { BeatFlow() }, Modifier.fillMaxSize(), edge = 0.56f)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        SpokenLine(lines[line], word, talking, stageStyle(lines[line]), Modifier.padding(28.dp, maxHeight * 0.15f, 28.dp, 0.dp))
    }
}

/** Buluşma ekranının kendisi, baştan sona döner. */
@Composable
private fun TouchShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    var turn by remember { mutableIntStateOf(0) }
    var linked by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4_600)
            linked = true
            delay(5_200)
            leaving = true
            delay(1_700)
            linked = false
            leaving = false
            turn++
        }
    }
    val mine = Color(covers.getOrNull(0)?.coverColor ?: COLORS[0])
    val theirs = Color(covers.getOrNull(1)?.coverColor ?: COLORS[3])
    val ground = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().meetingAura(mine, theirs, ground, cheer = turn.takeIf { linked }) { 1f })
    key(turn) { MeetingDiscs(DiscLook(mine, theirs, ground, linked, flow = 0, progress = 0f, cheer = null, leaving), Modifier.fillMaxWidth().height(maxHeight * 0.58f)) }
}

/** Araç ekranı: sekmeler ve altında kayan kartlar. */
@Composable
private fun CarShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val names = stringArrayResource(R.array.radio_genres)
    val time = clock(30)
    val frame = RoundedCornerShape(30.dp)
    Column(
        Modifier.padding(20.dp, maxHeight * 0.13f, 20.dp, 0.dp).fillMaxWidth().aspectRatio(1.42f).clip(frame).background(Color.Black).border(6.dp, Color(0xFF2A2A2F), frame).padding(20.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(R.string.tab_home, R.string.radio_name, R.string.section_playlists, R.string.tab_library).forEachIndexed { i, name ->
                Text(stringResource(name), color = Color.White.copy(alpha = if (i == 0) 1f else 0.5f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        listOf(0, 1).forEach { row ->
            Row(
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { translationX = -(if (row == 0) time.value / 30f else 1f - time.value / 30f) * 6 * 88.dp.toPx() }, Arrangement.spacedBy(12.dp),
            ) {
                // Altı kart bir tur; ikinci altı birincinin aynısıdır.
                repeat(12) { i -> if (row == 0) Art(covers, i % 6, Modifier.size(76.dp), 18) else CarTile(names[i % 6], i % 6) }
            }
        }
    }
}

@Composable
private fun CarTile(name: String, index: Int) = Column(Modifier.width(76.dp), Arrangement.spacedBy(5.dp)) {
    val (ground, one, two) = GenreColors.of(index)
    Canvas(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(ground))) {
        drawCircle(Color(one), size.width * 0.29f, Offset(size.width * 0.38f, size.height * 0.56f), blendMode = BlendMode.Screen)
        drawCircle(Color(two), size.width * 0.29f, Offset(size.width * 0.64f, size.height * 0.44f), blendMode = BlendMode.Screen)
    }
    Text(name, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Türlerin kartları iki sıra halinde ters yönlere kayar. */
@Composable
private fun RadioShow() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val names = stringArrayResource(R.array.radio_genres)
    val time = clock(40)
    val step = 160.dp
    val ground = MaterialTheme.colorScheme.background
    Column(
        Modifier.fillMaxWidth().padding(top = maxHeight * 0.13f).drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.62f to Color.Transparent, 1f to ground.copy(alpha = 0.7f)))
        }.wrapContentWidth(Alignment.Start, unbounded = true),
        Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) { row ->
            val way = if (row % 2 == 0) time.value / 40f else 1f - time.value / 40f
            // Altı kart bir tur; ikinci altı birincinin aynısıdır, başa dönüş görünmez.
            Row(Modifier.graphicsLayer { translationX = -way * 6 * step.toPx() }, Arrangement.spacedBy(12.dp)) {
                repeat(12) { i -> ((row * 4 + i % 6) % names.size).let { at -> GenreMix(names[at], at, working = false, Modifier.width(148.dp)) {} } }
            }
        }
    }
}

/** İki kapak yan yana, yazı birinin renginden ötekine akar. */
@Composable
private fun MixingShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(9)
    val from = Color(covers.getOrNull(0)?.coverColor ?: COLORS[0])
    val to = Color(covers.getOrNull(1)?.coverColor ?: COLORS[1])
    val look = remember(from, to) { MixingLook().apply { on = true; colors(from, to) } }
    LaunchedEffect(time) { snapshotFlow { time.value }.collect { look.part = (it / 8f).coerceAtMost(1f) } }
    val side = maxWidth * 0.52f
    Box(Modifier.fillMaxWidth().padding(top = maxHeight * 0.12f)) {
        listOf(0, 1).forEach { i ->
            Art(covers, i, Modifier.align(Alignment.TopCenter).size(side).graphicsLayer {
                // Gelen büyüyüp öne geçer, giden küçülür.
                val near = if (i == 0) 1f - look.part else look.part
                translationX = (if (i == 0) -1 else 1) * size.width * 0.34f
                scaleX = 0.72f + 0.34f * near
                scaleY = scaleX
                alpha = 0.45f + 0.55f * near
                rotationZ = (if (i == 0) -1 else 1) * 5f * (1f - near)
            }.zIndex(if (i == 0) 0.5f else time.value / 9f), 34)
        }
        MixingLine(look, 42.sp, Modifier.align(Alignment.TopCenter).padding(top = side + 44.dp), detail = false)
    }
}

/** Altından kapaklar geçerken iki cam parça: mini oynatıcı ve küçülmüş gezinme. */
@Composable
private fun GlassShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(26)
    val tile = (maxWidth - 48.dp) / 2
    val under = rememberBackdrop()
    val ground = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth().height(maxHeight * 0.56f).clipToBounds()) {
        Box(Modifier.fillMaxSize().feeds(under).drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0.62f to Color.Transparent, 1f to ground))
        }) { Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(horizontal = 16.dp).graphicsLayer { translationY = -(tile + 16.dp).toPx() * 3 * time.value / 26f }, Arrangement.spacedBy(16.dp)) {
            // Dördüncü satır birincinin aynısıdır; başa dönüş görünmez.
            repeat(8) { row -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(2) { Art(covers, (row * 2 + it) % 6, Modifier.size(tile), 28) } } }
        } }
        Row(Modifier.align(Alignment.Center).padding(horizontal = 20.dp).fillMaxWidth().glass(33.dp, backdrop = under).padding(9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Art(covers, 0, Modifier.size(48.dp), 24)
            Column(Modifier.weight(1f)) {
                Text(covers.firstOrNull()?.title ?: stringResource(R.string.welcome_swipe_song), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(covers.firstOrNull()?.artist ?: stringResource(R.string.app_name), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Icon(painterResource(R.drawable.ic_play), null, Modifier.size(28.dp), tint = Color.White)
            Icon(painterResource(R.drawable.ic_next), null, Modifier.padding(end = 10.dp).size(26.dp), tint = Color.White)
        }
    }
}

/** İki şarkının dalgası üst üste biner: biri incelirken öteki yükselir, kapak da onunla değişir. */
@Composable
private fun MixShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val side = minOf(maxWidth * 0.52f, maxHeight * 0.26f)
    val first = Color(covers.getOrNull(0)?.coverColor ?: COLORS[0])
    val second = Color(covers.getOrNull(1)?.coverColor ?: COLORS[1])

    /** Karışımın neresindeyiz: 0 yalnız giden, 1 yalnız gelen. */
    fun mix() = segment(time.value, 2f, 5.6f).let { it * it * (3 - 2 * it) }
    Box(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * 0.10f).size(side * 1.7f, side), Alignment.Center) {
        Art(covers, 0, Modifier.size(side).graphicsLayer { translationX = -side.toPx() * lerp(0f, 0.55f, mix()); scaleX = lerp(1f, 0.72f, mix()); scaleY = scaleX; alpha = 1f - 0.75f * mix() }.shadow(20.dp, RoundedCornerShape(28.dp)), 28)
        Art(covers, 1, Modifier.size(side).graphicsLayer { translationX = side.toPx() * lerp(0.62f, 0f, mix()); scaleX = lerp(0.6f, 1f, mix()); scaleY = scaleX; alpha = segment(mix(), 0.05f, 0.6f) }.shadow(20.dp, RoundedCornerShape(28.dp)), 28)
    }
    Canvas(Modifier.fillMaxWidth().padding(top = maxHeight * 0.40f, start = 24.dp, end = 24.dp).height(maxHeight * 0.13f)) {
        val bars = 46
        val step = size.width / bars
        for (i in 0 until bars) {
            val x = i / (bars - 1f)
            val beat = 0.35f + 0.65f * abs(sin(i * 0.9f + time.value * 6.28f * 0.5f)) * (0.6f + 0.4f * sin(i * 2.3f))
            fun bar(level: Float, color: Color) {
                val tall = (size.height * beat * level).coerceAtLeast(3.dp.toPx())
                drawRoundRect(color, Offset(i * step + step * 0.2f, (size.height - tall) / 2), Size(step * 0.6f, tall), CornerRadius(step))
            }
            // Dalga soldan sağa el değiştirir.
            val turn = segment(mix() * 1.6f - x * 0.6f, 0f, 1f)
            bar(1f - turn * 0.92f, first.copy(alpha = 1f - 0.7f * turn))
            bar(turn, second.copy(alpha = 0.9f * turn))
        }
    }
}

/** Oynatıcıdaki gerçek söz satırı, uydurma bir sözle. */
@Composable
private fun LyricShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val text = stringArrayResource(R.array.news_lyric_lines)
    val loop = text.size * LINE_MS
    val view = remember(text.toList()) {
        val lines = text.mapIndexed { i, line ->
            val start = i * LINE_MS
            var at = start + 250
            LyricLine(start, line, line.split(' ').let { words -> words.mapIndexed { k, word -> LyricWord(at, if (k == words.lastIndex) word else "$word ").also { at += 190L + word.length * 45 } } })
        }
        LyricsView(1, SongLyrics(LyricsState.FOUND, Lyrics(lines, null), 0, false))
    }
    val time = clock((loop / 1_000).toInt())
    val side = minOf(maxWidth, maxHeight * 0.44f)
    val ground = MaterialTheme.colorScheme.background
    Art(covers, 0, Modifier.align(Alignment.TopCenter).size(side).drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0.45f to Color.Transparent, 1f to ground)) }, 0)
    LiveLyric(view, TranslationView(), { (time.value * 1_000).toLong() }, isPlaying = true, onOpen = {}, Modifier.padding(start = 8.dp, top = side - 40.dp).height(96.dp))
}

private const val LINE_MS = 3_000L
