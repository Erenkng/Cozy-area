package com.eren.muzik.ui.onboarding

import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import com.eren.muzik.ui.components.paint
import com.eren.muzik.ui.components.drawReady
import com.eren.muzik.ui.components.CoverRecipe
import com.eren.muzik.ui.components.CoverStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.eren.muzik.ui.cover.drawLayer
import com.eren.muzik.ui.cover.Sticker
import com.eren.muzik.ui.cover.LayerKind
import com.eren.muzik.ui.cover.Layer
import com.eren.muzik.ui.cover.LabelStyle
import com.eren.muzik.ui.cover.Face
import com.eren.muzik.ui.cover.CoverPattern
import com.eren.muzik.ui.cover.ArtKit
import com.eren.muzik.ui.sound.label
import com.eren.muzik.ui.sound.SceneArt
import com.eren.muzik.player.SoundScene
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eren.muzik.R
import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.LyricWord
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.SongLyrics
import com.eren.muzik.dj.DjMood
import com.eren.muzik.radio.GenreColors
import com.eren.muzik.ui.components.ChristmasTree
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.Fireworks
import com.eren.muzik.ui.components.FireworksLayer
import com.eren.muzik.ui.components.LiveCover
import com.eren.muzik.ui.components.Snowfall
import com.eren.muzik.ui.components.feeds
import com.eren.muzik.ui.components.glass
import com.eren.muzik.ui.components.rememberBackdrop
import com.eren.muzik.ui.components.rememberSnow
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.dj.SpokenLine
import com.eren.muzik.ui.dj.stageStyle
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.LiveLyric
import com.eren.muzik.ui.player.LyricsView
import com.eren.muzik.ui.player.MixingLook
import com.eren.muzik.ui.player.MixingPill
import com.eren.muzik.ui.player.TranslationView
import com.eren.muzik.ui.radio.GenreMix
import com.eren.muzik.ui.share.DiscLook
import com.eren.muzik.ui.share.MeetingDiscs
import com.eren.muzik.ui.share.meetingAura
import com.eren.muzik.ui.theme.BrandInk
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Saniye; sistem animasyonları kapalıysa durur. */
@Composable
internal fun clock(period: Int): State<Float> =
    if (Motion.enabled) rememberInfiniteTransition("saat").animateFloat(0f, period.toFloat(), infiniteRepeatable(tween(period * 1_000, easing = LinearEasing), RepeatMode.Restart), label = "saat")
    else remember { mutableFloatStateOf(period * 0.35f) }

private val COLORS = listOf(0xFFFF8A1F, 0xFF1F7FB5, 0xFFD6246E, 0xFF2F9E7A, 0xFF7A5BD0, 0xFFE0B021).map { it.toInt() }

@Composable
internal fun Art(covers: List<SongListItem>, index: Int, modifier: Modifier, corner: Int = 24) {
    val song = covers.getOrNull(index)
    Cover(song?.coverKey, song?.coverColor ?: COLORS[index % COLORS.size], modifier, large = true, shape = RoundedCornerShape(corner.dp))
}

/** Yeniliğin canlı örneği. */
@Composable
internal fun NewsShow(item: News, covers: List<SongListItem>, /** Telefonda: sahne bütün ekrana yayılır. */ big: Boolean = false) = when (item) {
    News.RULES -> RulesShow(big)
    News.FIND -> FindShow(covers, big)
    News.PAST -> PastShow(covers, big)
    News.DECKS -> DecksShow(covers, big)
    News.THEME -> ThemeShow(covers, big)
    News.HOOK -> HookShow(covers, big)
    News.SET -> SetShow(covers, big)
    News.BRAIN -> BrainShow(covers, big)
    News.PLAYERS -> PlayersShow(covers, big)
    News.SEEK -> SeekShow(covers, big)
    News.FREE -> FreeShow(covers, big)
    News.PC -> PcShow(covers, big)
    News.LOOKS -> LooksShow(covers, big)
    News.DEVICE -> DeviceShow(big)
    News.WALL -> WallShow(big)
    News.ROOM -> RoomShow(big)
    News.HEARING -> HearingShow(big)
    News.COVERS -> CoversShow(covers, big)
    News.JAM -> JamShow(covers, big)
    News.SPOTIFY -> ListsShow()
    News.TOUCHES -> BatteryShow()
    News.LIST_MIX -> ListMixShow()
    News.BASS -> BassShow()
    News.MAP -> MapShow()
    News.READY -> ReadyShow()
    News.COVER -> CoverShow()
    News.TOGETHER -> TogetherShow(covers)
    News.SCENE -> SceneShow()
    News.MIXER -> MixerShow(covers)
    News.MOOD -> MoodShow()
    News.SEARCH -> SearchShow(covers)
    News.LIBRARY -> LibraryShow(covers)
    News.SMOOTH -> SmoothShow()
    News.SMALL -> SmallShow()
    News.WINTER -> WinterShow()
    News.FOR_YOU -> ForYouShow()
    News.TOUCH -> TouchShow(covers)
    News.CAR -> CarShow(covers)
    News.RADIO -> RadioShow()
    News.GLASS -> GlassShow(covers)
    News.DJ -> DjShow()
    News.LYRIC -> LyricShow(covers)
}

private fun ease(x: Float) = x * x * (3 - 2 * x)

/** İki telefon, aynı kapak. Aralarındaki iki dalga önce ayrı akar, sonra üst üste biner ve orada kalır. */
@Composable
private fun TogetherShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val inks = listOf(Color(0xFF6FD6FF), Color(0xFFFF9AC4))
    val wide = minOf(maxWidth * 0.30f, maxHeight * 0.17f)
    val top = maxHeight * 0.15f
    fun same() = ease(segment(time.value, 1.2f, 3.2f)) * (1f - ease(segment(time.value, 7.3f, 8f)))
    Row(Modifier.fillMaxWidth().padding(top = top), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        repeat(2) { side ->
            Box(
                Modifier.size(wide, wide * 1.9f).graphicsLayer {
                    // Eşlenince birbirlerine doğru eğilirler.
                    rotationZ = (if (side == 0) 1 else -1) * (8f * same() - 4f)
                    translationX = (if (side == 0) 1 else -1) * 14.dp.toPx() * same()
                }.background(BrandInk, RoundedCornerShape(26.dp)).border(1.5.dp, lerp(inks[side], Color.White, 0.3f).copy(alpha = 0.7f), RoundedCornerShape(26.dp)).padding(10.dp),
                Alignment.TopCenter,
            ) {
                Art(covers, 0, Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer {
                    // Kapaklar vuruşla atar; önce ayrı zamanlarda, sonra birlikte.
                    val beat = sin(time.value * 7.5f + (if (side == 0) 0f else (1f - same()) * 2.2f)).coerceAtLeast(0f)
                    scaleX = 0.94f + 0.06f * beat
                    scaleY = scaleX
                }, 18)
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().padding(24.dp, top + wide * 1.9f + 26.dp, 24.dp, 0.dp).height(maxHeight * 0.11f)) {
        val same = same()
        repeat(2) { side ->
            val path = Path()
            for (i in 0..90) {
                val t = i / 90f
                val high = sin(t * PI.toFloat()) * size.height * 0.42f
                val y = center.y + high * sin(t * 15f - time.value * 5f + side * (1f - same) * 2.4f)
                if (i == 0) path.moveTo(0f, y) else path.lineTo(t * size.width, y)
            }
            drawPath(path, lerp(inks[side], Color.White, same), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** Efektlerin resimleri; sırayla yanar, yananın adı altında yazar ve dalgası onun gibi olur. */
@Composable
private fun SceneShow() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val scenes = SoundScene.entries.drop(1)
    val time = clock(scenes.size * 2)
    val on by remember { derivedStateOf { (time.value / 2f).toInt().coerceIn(0, scenes.lastIndex) } }
    val side = minOf(maxWidth * 0.17f, maxHeight * 0.095f)
    Column(Modifier.fillMaxWidth().padding(top = maxHeight * 0.15f), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        scenes.chunked(4).forEachIndexed { row, part ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                part.forEachIndexed { i, scene ->
                    val lit by animateFloatAsState(if (row * 4 + i == on) 1f else 0f, Motion.defaultSpatial(), label = "efekt")
                    Box(
                        Modifier.size(side).graphicsLayer { scaleX = 1f + 0.12f * lit; scaleY = scaleX }.drawBehind { drawRoundRect(lerp(Color.White.copy(alpha = 0.10f), Color(0xFFFFC36B), lit.coerceIn(0f, 1f)), cornerRadius = CornerRadius(22.dp.toPx())) },
                        Alignment.Center,
                    ) { SceneArt(scene, lerp(Color.White, BrandInk, lit.coerceIn(0f, 1f)), Modifier.size(side * 0.52f)) }
                }
            }
        }
        Text(stringResource(scenes[on].label), Modifier.padding(top = 10.dp), Color.White, style = MaterialTheme.typography.titleLarge)
    }
}

/** Listeler sağdan birer birer gelir, yerine oturunca onaylanır. */
@Composable
private fun ListsShow() {
    val time = clock(8)
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value % 8f
        val high = 58.dp.toPx()
        val gap = 12.dp.toPx()
        val wide = minOf(size.width - 72.dp.toPx(), 320.dp.toPx())
        val left = (size.width - wide) / 2
        val top = size.height * 0.29f - (3 * high + 2 * gap) / 2
        val out = ((t - 7.2f) / 0.8f).coerceIn(0f, 1f)
        repeat(3) { i ->
            val come = ((t - 0.25f - i * 0.55f) / 0.75f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
            if (come == 0f) return@repeat
            val x = left + (1 - come) * size.width * 0.9f - out * out * size.width
            val y = top + i * (high + gap)
            val color = Color(COLORS[(i * 2 + 1) % COLORS.size])
            drawRoundRect(Color.White, Offset(x, y), Size(wide, high), CornerRadius(18.dp.toPx()), alpha = 0.09f)
            val cover = high - 16.dp.toPx()
            drawRoundRect(Brush.linearGradient(listOf(color, color.copy(alpha = 0.45f)), Offset(x, y), Offset(x + high, y + high)), Offset(x + 8.dp.toPx(), y + 8.dp.toPx()), Size(cover, cover), CornerRadius(11.dp.toPx()))
            drawRoundRect(Color.White, Offset(x + high + 6.dp.toPx(), y + high * 0.30f), Size(wide * (0.34f + 0.08f * (i % 3)), 9.dp.toPx()), CornerRadius(5.dp.toPx()), alpha = 0.85f)
            drawRoundRect(Color.White, Offset(x + high + 6.dp.toPx(), y + high * 0.58f), Size(wide * (0.22f + 0.05f * ((i + 1) % 3)), 7.dp.toPx()), CornerRadius(4.dp.toPx()), alpha = 0.32f)
            val done = ((t - 1.3f - i * 0.55f) / 0.4f).coerceIn(0f, 1f)
            val at = Offset(x + wide - 28.dp.toPx(), y + high / 2)
            drawCircle(Color(0xFF7BE0A4), 13.dp.toPx() * done, at, alpha = done)
            if (done > 0.4f) drawPath(
                Path().apply { moveTo(at.x - 5.5.dp.toPx(), at.y + 0.3.dp.toPx()); lineTo(at.x - 1.5.dp.toPx(), at.y + 4.2.dp.toPx()); lineTo(at.x + 6.dp.toPx(), at.y - 4.2.dp.toPx()) },
                Color(0xFF0E2418), style = Stroke(2.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** Yan yatmış pil: içi canlı yeşille dolar, yüzeyi dalgalanır, kabarcıklar yükselir; ortasında şimşek. */
@Composable
private fun BatteryShow() {
    val time = clock(8)
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value % 8f
        val fill = (t / 2.4f).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
        val line = 5.dp.toPx()
        val gap = 7.dp.toPx()
        val tip = 12.dp.toPx()
        val body = Size(minOf(size.width - 96.dp.toPx(), 256.dp.toPx()), 136.dp.toPx())
        val at = Offset((size.width - body.width - tip) / 2, size.height * 0.30f - body.height / 2)
        val round = 38.dp.toPx()
        val green = Color(0xFF63E08A)
        val mint = Color(0xFFB9FFCB)
        drawCircle(Brush.radialGradient(listOf(green.copy(alpha = 0.34f * fill), Color.Transparent), at + Offset(body.width / 2, body.height / 2), body.width * 0.78f), body.width * 0.78f, at + Offset(body.width / 2, body.height / 2))
        // Çerçeve ve ucu: aynı kalınlık, aynı renk, birbirine değmeden.
        val shell = Color.White.copy(alpha = 0.92f)
        drawRoundRect(shell, at + Offset(line / 2, line / 2), Size(body.width - line, body.height - line), CornerRadius(round - line / 2), style = Stroke(line))
        drawArc(shell, -90f, 180f, true, Offset(at.x + body.width + 5.dp.toPx() - tip, at.y + body.height / 2 - 21.dp.toPx()), Size(tip * 2, 42.dp.toPx()))
        val inside = line + gap
        val left = at.x + inside
        val top = at.y + inside
        val room = Size(body.width - 2 * inside, body.height - 2 * inside)
        val hole = Path().apply { addRoundRect(RoundRect(left, top, left + room.width, top + room.height, CornerRadius(round - inside))) }
        clipPath(hole) {
            drawRect(Color.White.copy(alpha = 0.07f), Offset(left, top), room)
            for (layer in 0..1) {
                val edge = left + room.width * (0.06f + 0.86f * fill) - layer * 9.dp.toPx()
                val wave = Path().apply {
                    moveTo(left, top)
                    var y = 0f
                    while (y <= room.height) {
                        lineTo(edge + 8.dp.toPx() * sin(y / room.height * 6.2832f + t * 6.2832f / 8f * (if (layer == 0) 4 else -5) + layer * 1.4f), top + y)
                        y += 3f
                    }
                    lineTo(left, top + room.height)
                    close()
                }
                if (layer == 0) drawPath(wave, green, alpha = 0.45f) else drawPath(wave, Brush.verticalGradient(listOf(mint, green, Color(0xFF2FB56A)), top, top + room.height))
            }
            for (i in 0..8) {
                val rise = (t / 8f * (2 + i % 3) + i * 0.37f) % 1f
                val x = left + room.width * (0.10f + 0.78f * ((i * 0.618f) % 1f)) * fill
                drawCircle(Color.White, (2.2f + i % 3).dp.toPx(), Offset(x + 4.dp.toPx() * sin(rise * 9f + i), top + room.height * (1.05f - 1.1f * rise)), alpha = 0.5f * sin(rise * 3.1416f) * fill)
            }
        }
        // Şimşek dolunca yerine oturur.
        val pop = ((t - 1.7f) / 0.5f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) }
        if (pop > 0f) scale(0.6f + 0.4f * pop, at + Offset(body.width / 2, body.height / 2)) {
            val u = 30.dp.toPx()
            val c = at + Offset(body.width / 2, body.height / 2)
            val bolt = Path().apply {
                moveTo(c.x + 0.22f * u, c.y - 1.15f * u)
                lineTo(c.x - 0.72f * u, c.y + 0.16f * u)
                lineTo(c.x - 0.06f * u, c.y + 0.16f * u)
                lineTo(c.x - 0.22f * u, c.y + 1.15f * u)
                lineTo(c.x + 0.72f * u, c.y - 0.16f * u)
                lineTo(c.x + 0.06f * u, c.y - 0.16f * u)
                close()
            }
            drawPath(bolt, Color.White, alpha = pop, style = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
            drawPath(bolt, Color.White, alpha = pop)
        }
    }
}

/** İki dalga ortada buluşur; aralarından çizgi geçer. */
@Composable
private fun ListMixShow() {
    val time = clock(6)
    Canvas(Modifier.fillMaxSize()) {
        val slide = (time.value % 6f / 1.6f).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) }
        val top = size.height * 0.20f
        val tall = 88.dp.toPx()
        val gap = 6.dp.toPx()
        val middle = size.width / 2
        for ((row, color) in listOf(Color(0xFFFF9F6B), Color(0xFF7FD6FF)).withIndex()) {
            val y = top + row * (tall + 14.dp.toPx())
            val shift = (1 - slide) * (if (row == 0) -90 else 90).dp.toPx()
            drawRoundRect(Color.White, Offset(20.dp.toPx(), y - tall / 2), Size(size.width - 40.dp.toPx(), tall), CornerRadius(18.dp.toPx()), alpha = 0.07f)
            var i = -60
            while (i < 60) {
                val x = middle + i * gap + shift
                val beat = kotlin.math.exp(-(i.mod(8)) * 0.42f)
                val high = tall * 0.8f * (0.22f + 0.6f * beat + 0.16f * sin(i * 1.7f))
                val on = if (row == 0) i <= 8 else i >= -8
                if (x > 26.dp.toPx() && x < size.width - 26.dp.toPx()) drawRoundRect(color, Offset(x, y - high / 2), Size(gap * 0.6f, high), CornerRadius(gap), alpha = if (on) 1f else 0.18f)
                i++
            }
        }
        val run = ((time.value % 6f - 2f) / 3.6f).coerceIn(0f, 1f)
        drawLine(Color.White, Offset(middle, top - tall * 0.62f), Offset(middle, top + tall * 1.8f), 2.dp.toPx(), alpha = 0.9f)
        if (run > 0) (26.dp.toPx() + (size.width - 52.dp.toPx()) * run).let { drawLine(Color(0xFFFFE27A), Offset(it, top - tall / 2), Offset(it, top + tall * 1.66f), 2.dp.toPx()) }
    }
}

/** Telefon her bas vuruşta titrer, çevresine halkalar yayılır. */
@Composable
private fun BassShow() {
    val time = clock(4)
    Canvas(Modifier.fillMaxSize()) {
        val beat = time.value % 0.8f / 0.8f
        val hit = kotlin.math.exp(-beat * 6f)
        val middle = Offset(size.width / 2 + sin(beat * 90f) * 5.dp.toPx() * hit, size.height * 0.29f)
        repeat(3) { i ->
            val part = (beat + i) / 3f
            drawCircle(Color(0xFFFF9F6B), 70.dp.toPx() + 130.dp.toPx() * part, middle, alpha = 0.5f * (1 - part), style = androidx.compose.ui.graphics.drawscope.Stroke((5f * (1 - part) + 1f).dp.toPx()))
        }
        val body = Size(86.dp.toPx(), 172.dp.toPx())
        drawRoundRect(Color(0xFF2A2A30), Offset(middle.x - body.width / 2, middle.y - body.height / 2), body, CornerRadius(20.dp.toPx()))
        repeat(5) { i ->
            val high = (16 + 44 * hit * (1f - 0.22f * kotlin.math.abs(i - 2))).dp.toPx()
            drawRoundRect(Color(0xFFFF9F6B), Offset(middle.x + (i - 2) * 13.dp.toPx() - 3.5.dp.toPx(), middle.y - high / 2), Size(7.dp.toPx(), high), CornerRadius(4.dp.toPx()))
        }
    }
}

/** Yıldızların arasından geçen yol çizilir, geçtiği yıldızlar yanar. */
@Composable
private fun MapShow() {
    val time = clock(6)
    val stars = remember { kotlin.random.Random(23).let { dice -> List(90) { Triple(dice.nextFloat(), dice.nextFloat(), dice.nextInt(COLORS.size)) } } }
    fun road(t: Float) = Offset(0.10f + 0.80f * t, 0.30f + 0.13f * sin(t * 6.2f))
    val near = remember { stars.map { (x, y, _) -> (0..60).minBy { k -> road(k / 60f).let { (it.x - x) * (it.x - x) + (it.y * 1f - y * 0.62f) * (it.y - y * 0.62f) } }.let { k -> road(k / 60f).let { p -> if (kotlin.math.hypot(p.x - x, p.y - y * 0.62f) < 0.055f) k / 60f else -1f } } } }
    Canvas(Modifier.fillMaxSize()) {
        val drawn = ease(segment(time.value, 0.6f, 3.6f))
        val fade = 1f - segment(time.value, 5.4f, 6f)
        val line = androidx.compose.ui.graphics.Path()
        val steps = (drawn * 60).toInt()
        for (k in 0..steps) road(k / 60f).let { if (k == 0) line.moveTo(it.x * size.width, it.y * size.height) else line.lineTo(it.x * size.width, it.y * size.height) }
        drawPath(line, Color.White, 0.13f * fade, androidx.compose.ui.graphics.drawscope.Stroke(34.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        stars.forEachIndexed { i, (x, y, c) ->
            val at = Offset(x * size.width, y * 0.62f * size.height)
            val lit = if (near[i] in 0f..drawn) fade else 0f
            val color = lerp(lerp(Color(COLORS[c]), Color.White, 0.35f), Color(0xFFFFD58A), lit)
            drawCircle(color, (9 + 7 * lit).dp.toPx(), at, alpha = 0.10f + 0.16f * lit)
            drawCircle(color, (2.4f + 2.2f * lit).dp.toPx(), at, alpha = 0.65f + 0.35f * lit)
        }
    }
}

/** Kapak katman katman kurulur: zemin, yazı, çıkartmalar, etiket. */
@Composable
private fun CoverShow() = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val time = clock(8)
    val name = stringResource(R.string.news_cover_name)
    val label = stringResource(R.string.news_cover_label)
    val layers = remember(name, label) {
        listOf(
            Layer(0, LayerKind.GROUND, CoverPattern.GLOW.name, color = 0xFF16275C.toInt(), second = 0xFFFF6F91.toInt()),
            Layer(1, LayerKind.STICKER, Sticker.MOON.name, color = 0xFFFFE066.toInt(), x = 0.76f, y = 0.24f, size = 0.34f, turn = -12f),
            Layer(2, LayerKind.TEXT, Face.BOLD.name, name, x = 0.4f, y = 0.56f, size = 0.44f),
            Layer(3, LayerKind.STICKER, Sticker.HEADPHONES.name, x = 0.22f, y = 0.19f, size = 0.17f, turn = -10f),
            Layer(4, LayerKind.LABEL, LabelStyle.FILLED.name, label, 0xFFFF6F91.toInt(), x = 0.33f, y = 0.82f, size = 0.24f),
        )
    }
    val kit = ArtKit(emptyMap(), emptyList(), rememberTextMeasurer(), MaterialTheme.typography.headlineLarge.fontFamily)
    val side = minOf(maxWidth * 0.62f, maxHeight * 0.34f)
    Canvas(Modifier.padding(top = maxHeight * 0.12f).size(side).clip(RoundedCornerShape(28.dp))) {
        layers.forEachIndexed { i, layer ->
            val come = ease(segment(time.value, i * 0.8f, i * 0.8f + 0.7f)) * (1f - ease(segment(time.value, 7.3f, 7.9f)))
            if (i == 0) drawLayer(layer, kit) else if (come > 0f) drawLayer(layer.copy(y = layer.y + 0.22f * (1f - come), turn = layer.turn + 24f * (1f - come), alpha = come), kit)
        }
    }
}

/** Karışımın çizelgesi: dört katın her birinde giden yukarı, gelen aşağı. Çizgi ilerledikçe kapaklar el değiştirir. */
@Composable
private fun MixerShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(9)
    val from = Color(covers.getOrNull(0)?.coverColor ?: COLORS[0])
    val to = Color(covers.getOrNull(1)?.coverColor ?: COLORS[1])
    val look = remember(from, to) { MixingLook().apply { on = true; colors(from, to) } }
    LaunchedEffect(time) { snapshotFlow { time.value }.collect { look.part = segment(it, 0.8f, 7.8f) } }
    val side = minOf(maxWidth * 0.32f, maxHeight * 0.145f)
    val tall = maxHeight
    Column(Modifier.fillMaxWidth().padding(24.dp, tall * 0.13f, 24.dp, 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(side * 2.1f, side), Alignment.Center) {
            listOf(0, 1).forEach { i ->
                Art(covers, i, Modifier.size(side).zIndex(if (i == 0) 0.5f else time.value / 9f).graphicsLayer {
                    val near = ease(if (i == 0) 1f - look.part else look.part)
                    translationX = (if (i == 0) -1 else 1) * size.width * 0.5f
                    scaleX = 0.72f + 0.28f * near
                    scaleY = scaleX
                    alpha = 0.4f + 0.6f * near
                    rotationZ = (if (i == 0) -1 else 1) * 6f * (1f - near)
                }.shadow(18.dp, RoundedCornerShape(26.dp)), 26)
            }
        }
        MixingPill(look, Modifier.padding(top = 14.dp, bottom = 12.dp))
        val names = stringArrayResource(R.array.news_lanes)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEachIndexed { lane, name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.width(56.dp), Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    Canvas(Modifier.weight(1f).height(tall * 0.036f)) { lane(lane, look) }
                }
            }
        }
    }
}

/** Motorun sırası: önce davul, ortada bas bir anda, sonra ezgi; iki ses hiç buluşmaz. */
private fun DrawScope.lane(lane: Int, look: MixingLook) {
    val (out, into) = when (lane) {
        0 -> (0.34f to 0.52f) to (0.12f to 0.32f)
        1 -> (0.49f to 0.51f) to (0.49f to 0.51f)
        2 -> (0.42f to 0.66f) to (0.46f to 0.72f)
        else -> (0.30f to 0.36f) to (0.74f to 0.80f)
    }
    val bars = 40
    val step = size.width / bars
    val middle = size.height / 2
    for (i in 0 until bars) {
        val x = (i + 0.5f) / bars
        val shape = 0.35f + 0.65f * when (lane) {
            0 -> if (i % 4 == 0) 1f else 0.25f + 0.2f * (i % 2)
            1 -> 0.7f + 0.3f * sin(i * 0.8f)
            2 -> abs(sin(i * 0.55f)) * 0.7f + 0.2f
            else -> abs(sin(i * 0.9f) * sin(i * 0.31f + 1f))
        }
        val lit = if (x <= look.part) 1f else 0.34f
        fun bar(level: Float, color: Color, up: Boolean) {
            if (level <= 0.02f) return
            val high = (middle - 1.dp.toPx()) * shape * level
            drawRoundRect(color, Offset(i * step + step * 0.2f, if (up) middle - high - 0.5.dp.toPx() else middle + 0.5.dp.toPx()), Size(step * 0.6f, high), CornerRadius(step * 0.3f), alpha = lit)
        }
        bar(1f - segment(x, out.first, out.second), look.from, true)
        bar(segment(x, into.first, into.second), look.to, false)
    }
    drawLine(Color.White, Offset(size.width * look.part, -2.dp.toPx()), Offset(size.width * look.part, size.height + 2.dp.toPx()), 1.6.dp.toPx())
}

/** Üç duygunun rengi birbirine karışır; altında adları sırayla yanar. */
@Composable
private fun MoodShow() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(12)
    val moods = listOf(DjMood.MELANCHOLIC, DjMood.NIGHT, DjMood.ENERGETIC, DjMood.CALM, DjMood.HAPPY, DjMood.ROMANTIC)
    val on by remember { derivedStateOf { (time.value / 2f).toInt().coerceIn(0, 5) } }
    val tall = maxHeight
    Column(Modifier.fillMaxWidth().padding(24.dp, tall * 0.13f, 24.dp, 0.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Canvas(Modifier.size(tall * 0.25f)) {
            val turn = time.value / 12f * 2 * PI.toFloat()
            repeat(3) { i ->
                // Üç ışık ortada buluşur; o an seçilen duygular renklerini verir.
                val from = Color(moods[(on + i) % 6].color)
                val to = Color(moods[(on + i + 1) % 6].color)
                val color = androidx.compose.ui.graphics.lerp(from, to, ease(segment(time.value % 2f, 1.2f, 2f)))
                val angle = turn * 2 + i * 2.0944f
                val at = Offset(center.x + cos(angle) * size.width * 0.17f, center.y + sin(angle) * size.width * 0.17f)
                val reach = size.width * 0.38f
                drawCircle(Brush.radialGradient(0f to color, 0.7f to color.copy(alpha = 0.75f), 1f to Color.Transparent, center = at, radius = reach), reach, at, blendMode = BlendMode.Screen)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            moods.chunked(3).forEachIndexed { row, part ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    part.forEachIndexed { i, mood ->
                        val lit by animateFloatAsState(if ((row * 3 + i - on + 6) % 6 < 3) 1f else 0f, Motion.defaultEffects(), label = "duygu")
                        Text(
                            stringResource(mood.label),
                            Modifier.drawBehind { drawRoundRect(Color.White.copy(alpha = 0.12f), cornerRadius = CornerRadius(size.height)); drawRoundRect(Color(mood.color), cornerRadius = CornerRadius(size.height), alpha = lit) }.padding(16.dp, 9.dp),
                            androidx.compose.ui.graphics.lerp(Color.White, BrandInk, lit), style = MaterialTheme.typography.labelLarge, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Kitaplıktaki bir şarkı eksik harfle yazılır; aslı alt sıradan en başa çıkar. */
@Composable
private fun SearchShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val song = covers.firstOrNull()
    val title = song?.title ?: stringResource(R.string.news_search_song)
    val artist = song?.artist ?: stringResource(R.string.news_search_artist)
    val typed = remember(title, artist) {
        val name = title.substringBefore('(').substringBefore(" - ").trim()
        // Ortadan bir harf düşer: arama yine bulur.
        val slip = if (name.length > 5) name.removeRange(name.length / 2, name.length / 2 + 1) else name
        "${artist.substringBefore(' ').substringBefore(',')} $slip".lowercase(Locale.getDefault()).take(26)
    }
    val row = 72.dp
    Column(Modifier.fillMaxWidth().padding(24.dp, maxHeight * 0.14f, 24.dp, 0.dp), Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.13f), CircleShape).padding(18.dp, 15.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), Color.White)
            val shown by remember(typed) { derivedStateOf { (segment(time.value, 0.4f, 2.4f) * typed.length).toInt() } }
            Text(typed.take(shown), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Box(Modifier.size(2.dp, 20.dp).graphicsLayer { alpha = if (time.value % 1f < 0.55f) 1f else 0f }.background(Color.White))
        }
        Box(Modifier.fillMaxWidth()) {
            // Sıra: aslı (0) üçüncüden birinciye çıkar, ötekiler bir iner.
            listOf(1, 2, 0).forEachIndexed { place, i ->
                Row(
                    Modifier.fillMaxWidth().height(row).zIndex(if (i == 0) 1f else 0f).graphicsLayer {
                        val climb = ease(segment(time.value, 3.1f, 3.9f))
                        translationY = (if (i == 0) 2f * (1f - climb) else place + climb) * (row + 8.dp).toPx()
                        val come = segment(time.value, 2.4f + place * 0.12f, 2.9f + place * 0.12f)
                        alpha = come * (if (i == 0) 1f else 1f - 0.45f * climb) * (1f - segment(time.value, 7.6f, 8f))
                        scaleX = if (i == 0) 1f + 0.03f * climb else 1f
                        scaleY = scaleX
                    }.background(if (i == 0) Color(0xFF3B3B44) else Color(0xFF232329), RoundedCornerShape(22.dp)).padding(10.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Art(covers, i, Modifier.size(52.dp), 14)
                    if (i == 0) Column(Modifier.weight(1f)) {
                        Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else Column(Modifier.weight(1f), Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size((150 - i * 26).dp, 9.dp).background(Color.White.copy(alpha = 0.32f), CircleShape))
                        Box(Modifier.size(74.dp, 7.dp).background(Color.White.copy(alpha = 0.18f), CircleShape))
                    }
                    if (i == 0) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp).graphicsLayer { alpha = segment(time.value, 3.8f, 4.2f); scaleX = 0.5f + 0.5f * alpha; scaleY = scaleX }, Color(0xFF7BE0A4))
                }
            }
        }
    }
}

/** Dört kutu; inen kapaklar birer birer İndirilenler'e düşer. */
@Composable
private fun LibraryShow(covers: List<SongListItem>) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val top = maxHeight * 0.14f
    val gap = 12.dp
    val wide = (maxWidth - 48.dp - gap) / 2
    val high = minOf(maxHeight * 0.145f, 112.dp)
    val fallen by remember { derivedStateOf { ((time.value + 0.5f) / 2f).toInt().coerceIn(0, 4) } }
    Column(Modifier.padding(24.dp, top, 24.dp, 0.dp), Arrangement.spacedBy(gap)) {
        Row(Modifier.fillMaxWidth().height(52.dp).background(Color.White.copy(alpha = 0.13f), CircleShape).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Color.White)
            Text(stringResource(R.string.library_find), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyLarge)
        }
        BOXES.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                pair.forEach { (icon, name, color) ->
                    val saved = icon == R.drawable.ic_download
                    Column(
                        Modifier.size(wide, high).graphicsLayer {
                            // Kapak düşünce kutu hafifçe zıplar.
                            val since = (time.value + 0.5f) % 2f
                            val hop = if (saved && fallen > 0 && since < 0.5f) sin(since * 2 * PI.toFloat()) * 0.045f else 0f
                            scaleX = 1f + hop
                            scaleY = 1f + hop
                        }.background(Color(color), RoundedCornerShape(26.dp)).padding(14.dp),
                        Arrangement.SpaceBetween,
                    ) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Icon(painterResource(icon), null, Modifier.size(24.dp), Color.White)
                            if (saved) Text("${12 + fallen}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(stringResource(name), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    val side = 92.dp
    repeat(4) { i ->
        Art(covers, i, Modifier.size(side).graphicsLayer {
            val way = segment(time.value, i * 2f + 0.4f, i * 2f + 1.5f).let { it * it }
            val x = (24.dp + wide + gap + wide / 2 - side / 2).toPx()
            translationX = x - (1f - way) * 70.dp.toPx() * (if (i % 2 == 0) 1 else -1)
            translationY = lerp(-side.toPx(), (top + 52.dp + gap + high / 2 - side / 2).toPx(), way)
            rotationZ = (1f - way) * (if (i % 2 == 0) -24f else 24f)
            scaleX = 1f - 0.72f * segment(way, 0.55f, 1f)
            scaleY = scaleX
            alpha = if (way <= 0f) 0f else 1f - segment(way, 0.9f, 1f)
        }, 22)
    }
}

private val BOXES = listOf(
    Triple(R.drawable.ic_heart_filled, R.string.liked_songs, 0xFFB03A5B), Triple(R.drawable.ic_download, R.string.tab_downloads, 0xFF2E7D5B),
    Triple(R.drawable.ic_note, R.string.library_all, 0xFF3E5BB5), Triple(R.drawable.ic_add, R.string.smart_month_short, 0xFFB5593E),
)

/** Akan zemin ve altında karelerin süresi: dalgalı çubuklar hizaya girer. */
@Composable
private fun SmoothShow() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(12)
    val names = listOf(R.string.effects_full, R.string.effects_balanced, R.string.effects_light)
    val on by remember { derivedStateOf { (time.value / 4f).toInt().coerceIn(0, 2) } }
    val tall = maxHeight
    Column(Modifier.fillMaxWidth().padding(24.dp, tall * 0.13f, 24.dp, 0.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(tall * 0.17f).clip(RoundedCornerShape(34.dp))) {
            drawRect(Color(0xFF15233F))
            val turn = time.value / 12f * 2 * PI.toFloat()
            listOf(0xFF2FC4B2, 0xFF6A5BFF, 0xFFFF7A9A, 0xFFFFC36B).forEachIndexed { i, color ->
                val at = Offset(size.width * (0.5f + 0.38f * cos(turn * (1 + i % 2) + i * 1.7f)), size.height * (0.5f + 0.42f * sin(turn * (1 + (i + 1) % 2) + i * 2.3f)))
                val reach = size.width * 0.46f
                drawCircle(Brush.radialGradient(listOf(Color(color).copy(alpha = 0.85f), Color.Transparent), at, reach), reach, at)
            }
        }
        Row(Modifier.background(Color.White.copy(alpha = 0.1f), CircleShape).padding(5.dp)) {
            names.forEachIndexed { i, name ->
                val lit by animateFloatAsState(if (i == on) 1f else 0f, Motion.defaultEffects(), label = "seçim")
                Text(
                    stringResource(name), Modifier.drawBehind { drawRoundRect(Color.White, cornerRadius = CornerRadius(size.height / 2), alpha = lit) }.padding(18.dp, 9.dp),
                    androidx.compose.ui.graphics.lerp(Color.White, BrandInk, lit), style = MaterialTheme.typography.labelLarge, maxLines = 1,
                )
            }
        }
        Canvas(Modifier.fillMaxWidth().height(tall * 0.055f)) {
            val bars = 44
            val step = size.width / bars
            val calm = ease(segment(time.value % 4f, 0.5f, 2.2f))
            for (i in 0 until bars) {
                val rough = abs(sin(i * 12.9898f + on * 7f) * 43.7f % 1f)
                val high = size.height * lerp(0.35f + 0.65f * rough, 0.42f, calm)
                val late = rough > 0.6f
                drawRoundRect(androidx.compose.ui.graphics.lerp(if (late) Color(0xFFFF8A7A) else Color(0xFF8BE8C4), Color(0xFF8BE8C4), calm), Offset(i * step + step * 0.2f, size.height - high), Size(step * 0.6f, high), CornerRadius(step * 0.3f))
            }
        }
    }
}

/** Üç küçük kart: kulaklığın adı, karışım hapı, inip kurulan sürüm. */
@Composable
private fun SmallShow() = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(8)
    val look = remember { MixingLook().apply { on = true; colors(Color(COLORS[2]), Color(COLORS[1])) } }
    LaunchedEffect(time) { snapshotFlow { time.value }.collect { look.part = segment(it, 0.5f, 7.5f) } }
    val plugged by remember { derivedStateOf { time.value in 1.6f..7.4f } }
    val installs by remember { derivedStateOf { time.value > 5f } }
    val card = Modifier.fillMaxWidth().height(minOf(maxHeight * 0.115f, 92.dp)).background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(28.dp)).padding(horizontal = 20.dp)
    Column(Modifier.padding(24.dp, maxHeight * 0.15f, 24.dp, 0.dp), Arrangement.spacedBy(14.dp)) {
        AnimatedContent(plugged, card, transitionSpec = { (slideInVertically(Motion.defaultSpatial()) { it / 2 } + fadeIn(Motion.defaultEffects())) togetherWith (slideOutVertically(Motion.defaultSpatial()) { -it / 2 } + fadeOut(Motion.fade())) }, contentAlignment = Alignment.CenterStart, label = "çıkış") { on ->
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Icon(painterResource(if (on) R.drawable.ic_headphones else R.drawable.ic_speaker), null, Modifier.size(28.dp), if (on) Color(0xFF8BE8C4) else Color.White)
                Text(stringResource(if (on) R.string.news_small_headphones else R.string.news_small_speaker), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
        Box(card, Alignment.Center) { MixingPill(look) }
        Row(card, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(painterResource(if (installs) R.drawable.ic_check else R.drawable.ic_download), null, Modifier.size(28.dp), if (installs) Color(0xFF8BE8C4) else Color.White)
            Column(Modifier.weight(1f), Arrangement.spacedBy(9.dp)) {
                Text(stringResource(if (installs) R.string.update_installing else R.string.update_get), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                    drawRoundRect(Color.White.copy(alpha = 0.2f), cornerRadius = CornerRadius(size.height))
                    drawRoundRect(Color(0xFF8BE8C4), size = Size(size.width * segment(time.value, 1f, 5f), size.height), cornerRadius = CornerRadius(size.height))
                }
            }
        }
    }
}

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

/** Kapak düzenleyicisinin hazır desenleri. */
@Composable
private fun ReadyShow() {
    val time = clock(48)
    val covers = remember { List(6) { CoverRecipe.of("hazır $it").let { one -> one to one.paint() } } }
    Canvas(Modifier.fillMaxSize()) {
        val gap = 14.dp.toPx()
        val tile = (size.width - gap * 4) / 3
        covers.forEachIndexed { i, (recipe, paint) ->
            translate(gap + i % 3 * (tile + gap), size.height * 0.08f + i / 3 * (tile + gap)) {
                clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, tile, tile, CornerRadius(18.dp.toPx()))) }) {
                    val old = drawContext.size
                    drawContext.size = Size(tile, tile)
                    drawReady(recipe, paint, time.value)
                    drawContext.size = old
                }
            }
        }
    }
}

/** Hareketli kapaklar iki sütunda, ters yönlere süzülür. */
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
