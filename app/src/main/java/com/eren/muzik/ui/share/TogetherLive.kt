package com.eren.muzik.ui.share

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.share.NextSong
import com.eren.muzik.share.TogetherKey
import com.eren.muzik.together.Reaction
import com.eren.muzik.together.Sync
import com.eren.muzik.together.TogetherState
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.components.MeshColors
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.friends.Avatar
import com.eren.muzik.ui.friends.FriendsViewModel
import com.eren.muzik.ui.friends.MyAvatar
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.theme.Brand
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Bir kişinin rengi; adı ve resmi yoksa da ayırt edilsin. */
@Composable
private fun myColor(friends: FriendsViewModel): Color {
    val profile by friends.book.profile.collectAsStateWithLifecycle()
    return discColors(profile?.color, Brand)[0]
}

private fun theirColor(now: TogetherState): Color = discColors(now.friend?.color ?: now.peer.color, Color(0xFFB9B2A6))[0]

@Composable
internal fun PeerAvatar(now: TogetherState, friends: FriendsViewModel, size: Dp, modifier: Modifier = Modifier) {
    now.friend?.let { Avatar(it, friends, size, modifier) } ?: Avatar(now.peer.name, now.peer.color ?: Color(0xFFB9B2A6).toArgb(), null, 0, size, modifier)
}

/** Kapağın dört köşesinin rengi; konukta kapak karşıdan gelen bayttır, dosyası yoktur. */
@Composable
private fun guestMesh(cover: ByteArray?, plain: Color): List<State<Color>> {
    val colors by produceState<List<Int>?>(null, cover) {
        value = cover?.let { bytes ->
            withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 8 })?.let { image ->
                    if (image.width < 2 || image.height < 2) null
                    else MeshColors.of(IntArray(image.width * image.height).also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }, image.width, image.height)
                }
            }
        }
    }
    return List(4) { animateColorAsState(colors?.get(it)?.let(::Color) ?: lerp(plain, Color.Black, 0.25f + it * 0.1f), tween(900), label = "ağ rengi $it") }
}

@Composable
private fun picture(bytes: ByteArray?): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, bytes) {
        value = bytes?.let { withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    }
    return image
}

/**
 * Birlikte dinlerken: kapağın renkleri bütün sayfaya yayılır, duraklayınca kapak küçülür (Apple); altında ortak sıra ve
 * şarkıyı kimin eklediği (Spotify). İki kişinin sesi tek ilerleme çizgisidir: eşlenirken iki dalga, eşlenince bir.
 */
@Composable
internal fun TogetherLive(now: TogetherState, playing: PlayableSong?, viewModel: ShareViewModel, friends: FriendsViewModel, onBack: () -> Unit) {
    val haptics = rememberHaptics()
    var adding by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val mine = myColor(friends)
    val theirs = theirColor(now)
    val name = now.friend?.name ?: now.peer.name
    val title = if (now.leads) playing?.title else now.song?.title
    val artist = if (now.leads) playing?.artist else now.song?.artist
    LaunchedEffect(now.sync) { if (now.sync == Sync.TOGETHER) haptics.confirm() }
    val added = stringResource(if (now.leads) R.string.together_guest_added else R.string.together_added)
    val lost = stringResource(if (now.leads) R.string.together_guest_not_found else R.string.together_not_found)
    LaunchedEffect(Unit) {
        viewModel.together.added.collect { answer ->
            note = (if (answer.found) added else lost).format(answer.title, name)
            haptics.tick()
        }
    }
    LaunchedEffect(note) { if (note != null) { delay(3_200); note = null } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val mesh = if (now.leads) rememberMeshColors(playing?.coverKey, playing?.coverColor, exact = true) else guestMesh(now.cover, theirs)
        LiquidGround(mesh, title, rememberCoverClock(now.playing && !now.held), remember { BeatFlow() }) { 1f }
        // Yazılar her kapakta okunsun.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.22f), 0.5f to Color.Black.copy(alpha = 0.16f), 1f to Color.Black.copy(alpha = 0.5f))))
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current), horizontalAlignment = Alignment.CenterHorizontally) {
                item("top") { Top(now, name, friends, mine, theirs, onBack) { settings = true } }
                item("cover") {
                    Column(Modifier.widthIn(max = 460.dp).padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Art(now, playing)
                        Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                            Text(
                                title ?: stringResource(R.string.together_nothing), Modifier.basicMarquee(iterations = 3, initialDelayMillis = 2_500, velocity = 34.dp), maxLines = 1,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(artist.orEmpty(), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Voices(now, viewModel, (if (now.leads) playing?.durationMs else now.song?.durationMs) ?: 0, mine, theirs)
                        Keys(now, name) { haptics.click(); viewModel.together.press(it) }
                        if (now.rich) Cheers { haptics.click(); viewModel.together.react(it) }
                    }
                }
                item("queue") { Shared(now, name, friends) { adding = true } }
                item("end") {
                    Text(
                        stringResource(R.string.together_finish), Modifier.padding(top = 18.dp).clip(CircleShape).clickable(role = Role.Button) { haptics.click(); viewModel.meeting.end() }.heightIn(min = 48.dp).padding(24.dp, 13.dp),
                        color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            CheerRain(viewModel.together.reactions, mine, theirs, Modifier.fillMaxSize())
            AnimatedVisibility(note != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 76.dp), enter = slideInVertically(Motion.defaultSpatial()) { -it } + fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                val last = remember { arrayOf("") }
                note?.let { last[0] = it }
                Text(
                    last[0], Modifier.padding(horizontal = 24.dp).clip(CircleShape).background(Color.White).padding(18.dp, 11.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = BrandInk, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    if (adding) TogetherAdd(viewModel, now.leads) { adding = false }
    if (settings) Settings(now, name, viewModel) { settings = false }
}

/** Kim kiminle dinliyor: iki resim üst üste, çevrelerindeki halka eşlenince tamamlanır. */
@Composable
private fun Top(now: TogetherState, name: String, friends: FriendsViewModel, mine: Color, theirs: Color, onBack: () -> Unit, onSettings: () -> Unit) = Box(Modifier.fillMaxWidth().padding(12.dp, 6.dp, 12.dp, 14.dp)) {
    Round(R.drawable.ic_back, stringResource(R.string.back), Modifier.align(Alignment.TopStart), onBack)
    Round(R.drawable.ic_settings, stringResource(R.string.together_settings), Modifier.align(Alignment.TopEnd), onSettings)
    Column(Modifier.align(Alignment.TopCenter).padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val same by animateFloatAsState(if (now.sync == Sync.TOGETHER) 1f else 0f, Motion.slowSpatial(), label = "halka")
        val turn = rememberCoverClock(now.sync != Sync.TOGETHER && now.playing)
        Row(Modifier.clearAndSetSemantics { }) {
            @Composable
            fun Ringed(color: Color, start: Float, modifier: Modifier, picture: @Composable () -> Unit) = Box(
                modifier.size(58.dp).drawBehind {
                    val line = 3.dp.toPx()
                    drawCircle(BrandInk, size.minDimension / 2)
                    rotate(start + turn.value * 200f) {
                        drawArc(color, 0f, 110f + 250f * same.coerceIn(0f, 1f), false, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line), style = Stroke(line, cap = StrokeCap.Round))
                    }
                },
                Alignment.Center,
            ) { picture() }
            Ringed(lerp(mine, Color.White, 0.35f), 0f, Modifier) { MyAvatar(friends, 47.dp) }
            Ringed(lerp(theirs, Color.White, 0.35f), 180f, Modifier.offset(x = (-14).dp)) { PeerAvatar(now, friends, 47.dp) }
        }
        Text(stringResource(R.string.together_with, name), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AnimatedContent(said(now), transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, contentKey = { it.filterNot(Char::isDigit) }, label = "durum") {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color.White.copy(alpha = 0.74f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Round(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) = IconAction(icon, label, onClick, modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), size = 48.dp)

@Composable
private fun Art(now: TogetherState, playing: PlayableSong?) {
    val big by animateFloatAsState(if (now.playing && !now.held) 1f else 0.84f, if (Motion.enabled) spring(dampingRatio = 0.62f, stiffness = 260f) else tween(0), label = "kapak")
    val shape = RoundedCornerShape(26.dp)
    // Alçak ekranda kapak küçülür ki düğmeler ilk bakışta görünsün.
    val most = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.39f
    Box(Modifier.widthIn(max = most).fillMaxWidth().aspectRatio(1f).graphicsLayer { scaleX = big; scaleY = big }.shadow(30.dp, shape).clip(shape)) {
        if (now.leads) Cover(playing?.coverKey, playing?.coverColor, Modifier.fillMaxSize(), large = true, shape = shape)
        else {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.10f)), Alignment.Center) { Icon(painterResource(R.drawable.ic_note), null, Modifier.size(72.dp), Color.White.copy(alpha = 0.6f)) }
            picture(now.cover)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        // Gelen şarkı kapağın altından dolar.
        val arriving = now.arriving
        if (arriving != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(Color.Black.copy(alpha = 0.4f))) { Box(Modifier.fillMaxWidth(arriving).height(6.dp).background(Color.White)) }
    }
}

/** İlerleme çizgisinin çalınan kısmı iki kişinin dalgası: eşlenirken ayrı akar, eşlenince üst üste biner. */
@Composable
private fun Voices(now: TogetherState, viewModel: ShareViewModel, duration: Long, mine: Color, theirs: Color) {
    val same by animateFloatAsState(if (now.sync == Sync.TOGETHER) 1f else 0f, Motion.slowSpatial(), label = "eş")
    val loud by animateFloatAsState(if (now.playing && !now.held) 1f else 0f, Motion.slowSpatial(), label = "ses")
    var at by remember { mutableLongStateOf(0L) }
    LaunchedEffect(duration, now.playing) {
        while (true) {
            at = viewModel.together.positionMs.coerceIn(0, duration.coerceAtLeast(0))
            delay(250)
        }
    }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(now.playing) {
        var last = 0L
        while (now.playing && Motion.enabled) flowFrame { frame ->
            if (last != 0L) time += (frame - last).coerceIn(0, 50) / 1_000f
            last = frame
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics { }) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val x = if (duration > 0) size.width * at / duration else 0f
            val line = 3.5.dp.toPx()
            if (x < size.width) drawLine(Color.White.copy(alpha = 0.26f), Offset(x + 10.dp.toPx(), center.y), Offset(size.width, center.y), line, StrokeCap.Round)
            fun wave(shift: Float, ink: Color) = drawPath(
                Path().apply {
                    val steps = (x / 3.dp.toPx()).toInt().coerceIn(1, 220)
                    for (i in 0..steps) {
                        val here = x * i / steps
                        // İki uçta söner; tutamağa düz varır.
                        val edge = minOf(here, x - here, 26.dp.toPx()) / 26.dp.toPx()
                        val y = center.y + 6.5.dp.toPx() * loud * edge * sin(here / 15.dp.toPx() * PI.toFloat() - time * 5f + shift)
                        if (i == 0) moveTo(here, y) else lineTo(here, y)
                    }
                },
                ink, style = Stroke(line, cap = StrokeCap.Round),
            )
            if (x > 1f) {
                wave((1f - same) * 2.6f, lerp(lerp(theirs, Color.White, 0.3f), Color.White, same))
                wave(0f, lerp(lerp(mine, Color.White, 0.3f), Color.White, same))
            }
            drawCircle(Color.White, 6.5.dp.toPx(), Offset(x, center.y))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
            Text(formatTime(at), color = Color.White.copy(alpha = 0.72f), style = digits)
            Text(formatTime(duration), color = Color.White.copy(alpha = 0.72f), style = digits)
        }
    }
}

@Composable
private fun Keys(now: TogetherState, name: String, onKey: (TogetherKey) -> Unit) {
    // Ses bu telefonda durduysa çal düğmesi izinsiz de geri katar.
    val free = now.mayPress || now.held
    Row(Modifier.fillMaxWidth().graphicsLayer { alpha = if (free) 1f else 0.38f }.padding(vertical = 4.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconAction(R.drawable.ic_previous, stringResource(R.string.previous), { if (now.mayPress) onKey(TogetherKey.PREVIOUS) }, size = 68.dp, iconSize = 44.dp)
        PlayButton(now.playing && !now.held, Color.Transparent, Color.White, 84.dp, { if (free) onKey(TogetherKey.TOGGLE) })
        IconAction(R.drawable.ic_next, stringResource(R.string.next), { if (now.mayPress) onKey(TogetherKey.NEXT) }, size = 68.dp, iconSize = 44.dp)
    }
    if (!now.mayPress) Text(stringResource(R.string.together_keys_theirs, name), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
}

private val CHEERS = listOf("❤️", "🔥", "😂", "🎉", "👏", "😍")

/** Dokununca iki telefonda da uçuşur. */
@Composable
private fun Cheers(onCheer: (Int) -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
    val names = stringArrayResource(R.array.together_cheers)
    CHEERS.forEachIndexed { i, face ->
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(role = Role.Button) { onCheer(i) }.semantics { contentDescription = names[i] }, Alignment.Center) {
            Text(face, Modifier.clearAndSetSemantics { }, fontSize = 22.sp)
        }
    }
}

private class Flying(val id: Int, val reaction: Reaction, val sway: Float)

/** Tepkiler basanın tarafından yükselir: seninki sağdan, arkadaşınınki soldan; arkasında onun rengi. */
@Composable
private fun CheerRain(reactions: SharedFlow<Reaction>, mine: Color, theirs: Color, modifier: Modifier) {
    val flying = remember { mutableStateListOf<Flying>() }
    val haptics = rememberHaptics()
    LaunchedEffect(reactions) {
        var count = 0
        reactions.collect {
            if (flying.size >= 14) flying.removeAt(0)
            flying += Flying(count, it, (count * 37 % 100) / 100f)
            count++
            if (!it.mine) haptics.tick()
        }
    }
    Box(modifier) {
        flying.forEach { one ->
            key(one.id) {
                val t = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    t.animateTo(1f, tween(if (Motion.enabled) 2_600 else 900, easing = LinearEasing))
                    flying.remove(one)
                }
                val glow = if (one.reaction.mine) mine else theirs
                Box(
                    Modifier.align(if (one.reaction.mine) Alignment.BottomEnd else Alignment.BottomStart).size(92.dp).graphicsLayer {
                        val p = t.value
                        val side = if (one.reaction.mine) -1 else 1
                        val rise = if (Motion.enabled) 1 - (1 - p) * (1 - p) else 0.3f
                        translationY = -(130.dp.toPx() + rise * 470.dp.toPx())
                        translationX = side * (18.dp.toPx() + one.sway * 80.dp.toPx()) + sin(p * 9f + one.sway * 6f) * 16.dp.toPx() * p
                        val pop = if (p < 0.12f) p / 0.12f * 1.25f else 1.25f - 0.25f * ((p - 0.12f) / 0.1f).coerceAtMost(1f)
                        scaleX = pop
                        scaleY = pop
                        rotationZ = sin(p * 7f + one.sway * 4f) * 12f
                        alpha = (1f - (p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    }.background(Brush.radialGradient(listOf(glow.copy(alpha = 0.75f), Color.Transparent)), CircleShape),
                    Alignment.Center,
                ) { Text(CHEERS[one.reaction.kind], fontSize = 44.sp) }
            }
        }
    }
}

/** Ortak sıra: sıradakiler ve konuğun ekledikleri. */
@Composable
private fun Shared(now: TogetherState, name: String, friends: FriendsViewModel, onAdd: () -> Unit) = Column(
    Modifier.padding(16.dp, 22.dp, 16.dp, 0.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color.Black.copy(alpha = 0.26f)).padding(vertical = 14.dp),
) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.together_queue), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        if (now.leads || now.rich) Row(
            Modifier.clip(CircleShape).background(Color.White).clickable(role = Role.Button, onClick = onAdd).heightIn(min = 44.dp).padding(start = 12.dp, end = 18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp), BrandInk)
            Text(stringResource(R.string.together_add), color = BrandInk, style = MaterialTheme.typography.labelLarge)
        }
    }
    val quiet = when {
        !now.rich && !now.leads -> stringResource(R.string.together_old_queue, name)
        now.next.isEmpty() -> stringResource(R.string.together_queue_empty)
        else -> null
    }
    if (quiet != null) Text(quiet, Modifier.padding(20.dp, 10.dp, 20.dp, 6.dp), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
    now.next.forEach { song -> NextLine(song, now, name, friends) }
}

@Composable
private fun NextLine(song: NextSong, now: TogetherState, name: String, friends: FriendsViewModel) = Row(
    Modifier.fillMaxWidth().padding(20.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.12f)), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_note), null, Modifier.size(20.dp), Color.White.copy(alpha = 0.6f))
        picture(song.art)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
    Column(Modifier.weight(1f)) {
        Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val by = if (!song.guest) null else if (now.leads) stringResource(R.string.together_by, name) else stringResource(R.string.together_by_me)
        Text(listOfNotNull(song.artist, by).joinToString(" · "), color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (song.guest) if (now.leads) PeerAvatar(now, friends, 28.dp, Modifier.clearAndSetSemantics { }) else MyAvatar(friends, 28.dp, Modifier.clearAndSetSemantics { })
}

/** Ev sahibinde konuğun izni, konukta kulaklık kayması; ikisinde de bitirme. */
@Composable
private fun Settings(now: TogetherState, name: String, viewModel: ShareViewModel, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    val haptics = rememberHaptics()
    Column(Modifier.navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 18.dp), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(if (now.leads) R.string.together_you_lead else R.string.together_they_lead, name), style = MaterialTheme.typography.bodyLarge)
        if (now.leads && now.rich) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.09f)).toggleable(now.guestKeys, role = Role.Switch) { haptics.click(); viewModel.together.allowKeys(it) }.padding(18.dp, 14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.together_allow, name), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.together_allow_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Switch(now.guestKeys, null)
        }
        if (!now.leads && now.blends) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.09f)).toggleable(now.tasted, role = Role.Switch) { haptics.click(); viewModel.together.shareTaste(it) }.padding(18.dp, 14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.together_dj), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.together_dj_note, name), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Switch(now.tasted, null)
        }
        if (now.leads && now.tasted) Text(stringResource(R.string.together_dj_on, name), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (!now.leads) Delay(now.delayMs, viewModel.together::setDelay)
        Box(
            Modifier.fillMaxWidth().clip(CircleShape).background(Color.White).clickable(role = Role.Button) { haptics.click(); onDismiss(); viewModel.meeting.end() }.heightIn(min = 54.dp), Alignment.Center,
        ) { Text(stringResource(R.string.together_finish), color = BrandInk, style = MaterialTheme.typography.titleMedium) }
    }
}

/** Bluetooth kulaklık sesi geç verir; telefon bunu her zaman bilmez. */
@Composable
private fun Delay(ms: Int, onChange: (Int) -> Unit) = Column(Modifier.fillMaxWidth()) {
    val label = stringResource(R.string.together_delay)
    val value = stringResource(R.string.together_delay_ms, ms)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
    }
    Slider(
        ms.toFloat(), { onChange((it / 10).roundToInt() * 10) }, Modifier.semantics { contentDescription = label; stateDescription = value }, valueRange = -500f..500f, steps = 99,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.2f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
    Text(stringResource(R.string.together_delay_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun said(now: TogetherState): String = when {
    now.held -> stringResource(R.string.together_held)
    now.missing -> stringResource(R.string.together_missing)
    now.arriving != null -> stringResource(R.string.together_arriving, (now.arriving * 100).roundToInt())
    !now.playing -> stringResource(R.string.together_paused)
    now.sync == Sync.TOGETHER -> stringResource(R.string.together_on)
    now.sync == Sync.TUNING -> stringResource(R.string.together_tuning)
    else -> stringResource(R.string.together_waiting)
}

/** Birlikte dinlerken başka sayfada da görünen küçük hap; dokununca sayfasına döner. */
@Composable
internal fun TogetherPill(now: TogetherState, friends: FriendsViewModel, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.shadow(14.dp, CircleShape).clip(CircleShape).background(Color(0xFF17171A)).clickable(onClickLabel = stringResource(R.string.together_title), role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(start = 9.dp, end = 18.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Row(Modifier.clearAndSetSemantics { }) {
        MyAvatar(friends, 34.dp)
        PeerAvatar(now, friends, 34.dp, Modifier.offset(x = (-9).dp))
    }
    val name = now.friend?.name ?: now.peer.name
    Text(stringResource(R.string.together_with, name), Modifier.weight(1f, fill = false), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    // İki kişinin renginde çubuklar; eşlenince aynı anda oynar.
    val clock = rememberCoverClock(now.playing && !now.held, restMs = 40)
    val same by animateFloatAsState(if (now.sync == Sync.TOGETHER) 1f else 0f, Motion.slowSpatial(), label = "hap")
    val mine = myColor(friends)
    val theirs = theirColor(now)
    Canvas(Modifier.size(22.dp, 20.dp)) {
        repeat(4) { i ->
            val shift = if (i % 2 == 0) 0f else (1f - same) * 2.4f
            val high = if (now.playing && !now.held) 0.35f + 0.6f * kotlin.math.abs(sin(clock.value * 4.2f + (i / 2) * 0.9f + shift)) else 0.25f
            val x = size.width * (i + 0.5f) / 4
            drawLine(lerp(if (i % 2 == 0) mine else theirs, Color.White, 0.3f), Offset(x, center.y - size.height * high / 2), Offset(x, center.y + size.height * high / 2), 3.dp.toPx(), StrokeCap.Round)
        }
    }
    Spacer(Modifier)
}
