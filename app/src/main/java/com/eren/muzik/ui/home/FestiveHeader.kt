package com.eren.muzik.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.Gift
import com.eren.muzik.data.NewYear
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.FireworksLayer
import com.eren.muzik.ui.components.Fireworks
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalFireworks
import com.eren.muzik.ui.components.rememberSnowStop
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.BrandInk
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Saniyede bir yenilenen saat. */
@Composable
private fun rememberSeconds(): State<ZonedDateTime> = produceState(ZonedDateTime.now()) {
    while (true) { delay(1_000 - System.currentTimeMillis() % 1_000); value = ZonedDateTime.now() }
}

/** Selamın altında, ağacın solunda: yeni yıla kalan süre ve ağacın dibinde günün hediyesi. */
@Composable
internal fun FestiveHeader(gift: Gift?, countdown: Boolean, onOpenGift: (Gift) -> Unit) = Box(Modifier.fillMaxWidth().height(128.dp)) {
    if (countdown) Countdown(Modifier.align(Alignment.TopStart))
    if (gift != null) GiftBox(gift, Modifier.align(Alignment.BottomStart).padding(start = if (countdown) 134.dp else 16.dp)) { onOpenGift(gift) }
}

/** Dokununca birkaç havai fişek kalkar. */
@Composable
private fun Countdown(modifier: Modifier) {
    val now by rememberSeconds()
    val sky = LocalFireworks.current
    val stop by rememberSnowStop()
    val left = NewYear.left(now)
    val days = left.toDays().toInt()
    val clock = "%02d:%02d:%02d".format(left.toHoursPart(), left.toMinutesPart(), left.toSecondsPart())
    val label = stringResource(R.string.fireworks)
    Column(modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, role = Role.Button) { sky?.launch(3) }.padding(start = 16.dp).widthIn(max = 118.dp)) {
        val digits = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 35.sp, fontFeatureSettings = "tnum")
        if (NewYear.fresh(now)) {
            Text("${now.year}", color = Color.White, style = digits.copy(fontSize = 44.sp, lineHeight = 46.sp))
            Text(stringResource(R.string.year_day, now.dayOfYear), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(stringResource(R.string.to_new_year), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
            // Son gün: yalnız saat, iri.
            if (days > 0) Text(pluralStringResource(R.plurals.days_left, days, days), color = Color.White, style = digits)
            Text(clock, color = Color.White.copy(alpha = if (days > 0) 0.8f else 1f), style = if (days > 0) MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum") else digits)
        }
        stop?.let { Text(stringResource(it.text), Modifier.padding(top = 3.dp), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall, maxLines = 2) }
    }
}

/** Kurdeleli kutu. Açılmamışsa arada bir kıpırdar; dokununca kapağı fırlar, içinden altın tozu saçılır. */
@Composable
private fun GiftBox(gift: Gift, modifier: Modifier, onOpen: () -> Unit) {
    val lid = remember(gift.opened) { Animatable(if (gift.opened) 1f else 0f) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val sky = LocalFireworks.current
    var place by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(gift.opened) {
        while (!gift.opened && Motion.enabled) {
            delay(4_200)
            if (lid.value == 0f) { shake.animateTo(0f, spring(0.16f, 420f), initialVelocity = 130f) }
        }
    }
    val name = stringResource(if (gift.opened) R.string.gift_again else R.string.gift_open)
    Canvas(
        modifier.size(58.dp).onGloballyPositioned { place = it.positionInRoot() + Offset(it.size.width * 0.5f, it.size.height * 0.45f) }
            .semantics { contentDescription = name }
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) {
                scope.launch {
                    if (lid.value < 1f && Motion.enabled) {
                        launch { delay(90); sky?.fountain(place) }
                        launch { lid.animateTo(1f, spring(0.42f, Spring.StiffnessLow)) }
                        delay(620)
                    }
                    onOpen()
                }
            },
    ) { gift(lid.value, shake.value) }
}

private fun DrawScope.gift(open: Float, shake: Float) {
    val w = size.width
    val left = w * 0.14f
    val right = w * 0.86f
    val split = w * 0.62f
    val top = w * 0.46f
    val floor = w * 0.98f
    val rise = w * 0.075f
    val gold = Color(0xFFFFD27A)
    fun face(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
    withTransform({ rotate(shake, Offset(w / 2, floor)) }) {
        // Zeminde yumuşak gölge.
        drawOval(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.45f), 1f to Color.Transparent, center = Offset(w / 2, floor), radius = w * 0.5f), Offset(0f, floor - w * 0.08f), Size(w, w * 0.16f))
        if (open > 0f) drawCircle(Brush.radialGradient(0f to Color(0xFFFFE7A8).copy(alpha = 0.75f * open.coerceAtMost(1f)), 1f to Color.Transparent, center = Offset(w * 0.5f, top), radius = w * 0.55f), w * 0.55f, Offset(w * 0.5f, top))
        // Ön yüz ve gölgede kalan yan yüz.
        drawPath(face(Offset(left, top), Offset(split, top + rise), Offset(split, floor), Offset(left, floor - rise)), Brush.linearGradient(listOf(Color(0xFFF0425C), Color(0xFFB81F3D)), Offset(left, top), Offset(split, floor)))
        drawPath(face(Offset(split, top + rise), Offset(right, top), Offset(right, floor - rise), Offset(split, floor)), Color(0xFF8A142E))
        val a = left + (split - left) * 0.40f
        val b = left + (split - left) * 0.62f
        fun low(x: Float) = top + rise * (x - left) / (split - left)
        fun deep(x: Float) = floor - rise + rise * (x - left) / (split - left)
        drawPath(face(Offset(a, low(a)), Offset(b, low(b)), Offset(b, deep(b)), Offset(a, deep(a))), gold)
        val c = split + (right - split) * 0.38f
        val d = split + (right - split) * 0.66f
        fun side(x: Float) = rise * (1 - (x - split) / (right - split))
        drawPath(face(Offset(c, top + side(c)), Offset(d, top + side(d)), Offset(d, floor - rise + side(d)), Offset(c, floor - rise + side(c))), Color(0xFFC08F3C))
        // Kapak: fırlayıp yana yaslanır.
        val lean = open.coerceIn(0f, 1.25f)
        withTransform({
            translate(w * 0.20f * lean, -w * 0.26f * lean)
            rotate(34f * lean, Offset(right, top))
        }) {
            val high = w * 0.13f
            val out = w * 0.035f
            val up = top - high
            drawPath(face(Offset(left - out, up), Offset(w * 0.40f, up - rise), Offset(right + out, up), Offset(split, up + rise)), Color(0xFFFF6B80))
            drawPath(face(Offset(left - out, up), Offset(split, up + rise), Offset(split, up + rise + high), Offset(left - out, up + high)), Color(0xFFE03650))
            drawPath(face(Offset(split, up + rise), Offset(right + out, up), Offset(right + out, up + high), Offset(split, up + rise + high)), Color(0xFF9E1A36))
            val m = left + (split - left) * 0.40f
            val n = left + (split - left) * 0.62f
            drawPath(face(Offset(m, up + rise * 0.42f), Offset(n, up + rise * 0.64f), Offset(n, up + rise * 0.64f + high), Offset(m, up + rise * 0.42f + high)), gold)
            // Fiyonk.
            val knot = Offset(w * 0.49f, up - rise * 0.1f)
            for (way in intArrayOf(-1, 1)) {
                val loop = Path().apply {
                    moveTo(knot.x, knot.y)
                    cubicTo(knot.x + way * w * 0.08f, knot.y - w * 0.24f, knot.x + way * w * 0.31f, knot.y - w * 0.20f, knot.x + way * w * 0.25f, knot.y - w * 0.05f)
                    cubicTo(knot.x + way * w * 0.20f, knot.y + w * 0.03f, knot.x + way * w * 0.08f, knot.y + w * 0.02f, knot.x, knot.y)
                }
                drawPath(loop, if (way < 0) gold else Color(0xFFE5AE4F))
                drawPath(loop, Color(0xFFFFEBC0).copy(alpha = 0.7f), style = Stroke(w * 0.012f))
            }
            drawCircle(Color(0xFFFFE3A3), w * 0.045f, knot)
        }
    }
}

/** Kutudan çıkan şarkı. */
@Composable
internal fun ColumnScope.GiftCard(gift: Gift, onPlay: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(26.dp, 0.dp, 26.dp, 18.dp).navigationBarsPadding(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
) {
    val grow = remember { Animatable(0.72f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.defaultSpatial()) }
    Text(stringResource(R.string.gift_title), color = Color(0xFFFFD27A), style = MaterialTheme.typography.titleMedium)
    Cover(gift.song.coverKey, gift.song.coverColor, Modifier.padding(top = 10.dp, bottom = 12.dp).size(196.dp).graphicsLayer { scaleX = grow.value; scaleY = grow.value; rotationZ = (1 - grow.value) * -18f }, large = true, shape = RoundedCornerShape(24.dp))
    Text(gift.song.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    gift.song.artist?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    Text(
        when (gift.reason) {
            Gift.Reason.NEVER -> stringResource(R.string.gift_never)
            Gift.Reason.LONG -> pluralStringResource(R.plurals.gift_long, gift.plays.coerceAtLeast(1), gift.plays.coerceAtLeast(1))
            Gift.Reason.PICKED -> stringResource(R.string.gift_picked)
        },
        Modifier.padding(top = 4.dp, bottom = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
    )
    Button(onPlay, Modifier.fillMaxWidth().heightIn(min = 58.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) {
        Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
        Text(stringResource(R.string.play), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
    }
    Text(stringResource(R.string.gift_tomorrow), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
}

/** Yılbaşı gecesi: ekran kararır, yıl büyür, havai fişekler patlar. Dokunulan yerde bir tane daha patlar; kendiliğinden de kapanır. */
@Composable
internal fun NewYearShow(year: Int, onDone: () -> Unit) {
    val sky = remember { Fireworks() }
    val shown = remember { Animatable(0f) }
    val number = remember { Animatable(0f) }
    val words = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun close() { scope.launch { shown.animateTo(0f, tween(420)); onDone() } }
    BackHandler { close() }
    LaunchedEffect(Unit) {
        launch { shown.animateTo(1f, tween(700)) }
        launch { delay(900); number.animateTo(1f, spring(0.55f, 90f)) }
        launch { delay(1_700); words.animateTo(1f, tween(900)) }
        delay(450)
        sky.launch(2)
        repeat(9) { i -> delay(if (i == 6) 700 else 1_250); sky.launch(if (i >= 6) 5 else 2 + i % 2) }
        delay(3_600)
        close()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Brush.verticalGradient(listOf(Color(0xFF05060F), Color(0xFF0D0A1E), Color(0xFF1D0B1C))))
            .pointerInput(Unit) { detectTapGestures { sky.launch(1, it) } },
    ) {
        FireworksLayer(sky, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.Center).padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$year", Modifier.graphicsLayer { val k = number.value; alpha = k.coerceIn(0f, 1f); scaleX = 0.4f + 0.6f * k; scaleY = scaleX },
                style = MaterialTheme.typography.headlineLarge.copy(brush = Brush.verticalGradient(listOf(Color(0xFFFFF3D0), Color(0xFFFFC65C), Color(0xFFE08A3C))), fontSize = 118.sp, lineHeight = 122.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-4).sp),
            )
            Text(stringResource(R.string.happy_new_year), Modifier.graphicsLayer { alpha = words.value; translationY = (1 - words.value) * 24.dp.toPx() }, Color.White, style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.new_year_wish), Modifier.padding(top = 6.dp).graphicsLayer { alpha = words.value }, Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        IconAction(R.drawable.ic_close, stringResource(R.string.close), ::close, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp), tint = Color.White)
    }
}
