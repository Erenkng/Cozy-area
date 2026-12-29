package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import com.eren.muzik.ui.player.PhoneLook
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.tablet.LargeLook
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.theme.ReadableColor

/** Beş düzen, çalan şarkının kapağıyla; her resim telefonun açılmasını ve oynatıcının açılmasını durmadan gösterir. */
@Composable
internal fun LooksScreen(chosen: LargeLook, song: PlayableSong?, onChoose: (LargeLook) -> Unit, onBack: () -> Unit) = PageColumn(stringResource(R.string.look_title), onBack) {
    Text(stringResource(R.string.look_about), Modifier.padding(horizontal = 18.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    LookGrid(chosen, song, Modifier.padding(16.dp), onChoose)
}

/** Güncellemeden sonra büyük ekranda ilk açılışta sorulur. */
@Composable
internal fun LookQuestion(song: PlayableSong?, onChoose: (LargeLook) -> Unit) = Surface(
    // Altındaki sayfaya dokunulmasın.
    Modifier.fillMaxSize().pointerInput(Unit) {}, color = MaterialTheme.colorScheme.background,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(24.dp, 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Text(stringResource(R.string.look_question), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(stringResource(R.string.look_question_about), Modifier.padding(bottom = 14.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        LookGrid(null, song, Modifier.widthIn(max = 1_200.dp), onChoose)
    }
}

/** Kartların hepsi aynı boydadır; son sıra eksikse ortalanır. */
@Composable
private fun LookGrid(chosen: LargeLook?, song: PlayableSong?, modifier: Modifier, onChoose: (LargeLook) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val time = lookClock()
    val ink = rememberLookInk(song?.coverKey, song?.coverColor)
    val haptics = rememberHaptics()
    val count = if (maxWidth >= 1_000.dp) 5 else if (maxWidth >= 560.dp) 3 else 2
    val wide = (maxWidth - 12.dp * (count - 1)) / count
    Column(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        LargeLook.entries.chunked(count).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                row.forEach { look ->
                    val on = look == chosen
                    val shape = RoundedCornerShape(28.dp)
                    Column(
                        Modifier.width(wide).fillMaxHeight().clip(shape).background(Ink.copy(alpha = if (on) 0.16f else 0.07f)).then(if (on) Modifier.border(2.dp, Ink, shape) else Modifier)
                            .selectable(on, role = Role.RadioButton) { haptics.confirm(); onChoose(look) }.padding(14.dp),
                        Arrangement.spacedBy(6.dp),
                    ) {
                        LookPicture(look, ink, time, look.ordinal * 0.12f, Modifier.fillMaxWidth())
                        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Text(stringResource(look.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.background(Solid, CircleShape).padding(3.dp).size(14.dp), BrandInk)
                        }
                        Text(stringResource(look.note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Telefonun oynatıcısı: altı tasarım, çalan şarkının kapağıyla; her resim sözleri de açıp kapatır. */
@Composable
internal fun PhoneLooksScreen(chosen: PhoneLook, song: PlayableSong?, onChoose: (PhoneLook) -> Unit, onBack: () -> Unit) = PageColumn(stringResource(R.string.phone_look_title), onBack) {
    val time = lookClock()
    val ink = rememberLookInk(song?.coverKey, song?.coverColor)
    val haptics = rememberHaptics()
    Text(stringResource(R.string.phone_look_about), Modifier.padding(horizontal = 18.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    Column(Modifier.fillMaxWidth().padding(16.dp).selectableGroup(), Arrangement.spacedBy(12.dp)) {
        PhoneLook.entries.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                row.forEach { look ->
                    val on = look == chosen
                    val shape = RoundedCornerShape(28.dp)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(shape).background(Ink.copy(alpha = if (on) 0.16f else 0.07f)).then(if (on) Modifier.border(2.dp, Ink, shape) else Modifier)
                            .selectable(on, role = Role.RadioButton) { haptics.confirm(); onChoose(look) }.padding(14.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        PhonePicture(look, ink, time, look.ordinal * 0.14f, Modifier.fillMaxWidth(0.82f))
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Text(stringResource(look.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.background(Solid, CircleShape).padding(3.dp).size(14.dp), BrandInk)
                        }
                        Text(stringResource(look.note), Modifier.fillMaxWidth(), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Telefon oynatıcısının resmi: durur, sözler açılır, kapanır. */
@Composable
internal fun PhonePicture(look: PhoneLook, ink: LookInk, time: State<Float>, late: Float, modifier: Modifier) = Canvas(modifier.aspectRatio(PHONE_WIDE / PHONE_HIGH)) {
    val t = (time.value - late + LOOP) % LOOP
    fun go(from: Float) = EASE.transform(((t - from) / 0.7f).coerceIn(0f, 1f))
    drawPhoneLook(look, ink, (go(3.4f) - go(6.4f)).coerceIn(0f, 1f), t)
}

/** Kapalı durur, açılır, oynatıcı açılır, geri kapanır. [late] ötekilerden ne kadar sonra başladığı, saniye. */
@Composable
internal fun LookPicture(look: LargeLook, ink: LookInk, time: State<Float>, late: Float, modifier: Modifier) = Canvas(modifier.aspectRatio(LOOK_WIDE / LOOK_HIGH)) {
    val t = (time.value - late + LOOP) % LOOP
    fun go(from: Float, long: Float) = EASE.transform(((t - from) / long).coerceIn(0f, 1f))
    val p = go(0.9f, 0.9f) - go(6.6f, 0.8f)
    val open = go(3.2f, 0.6f) - go(5.6f, 0.6f)
    drawLook(look, ink, p.coerceIn(0f, 1f), open.coerceIn(0f, 1f))
}

/** Resimlerin ortak saati, saniye. Animasyonlar kapalıysa açık halde durur. */
@Composable
internal fun lookClock(): State<Float> =
    if (Motion.enabled) rememberInfiniteTransition("düzenler").animateFloat(0f, LOOP, infiniteRepeatable(tween((LOOP * 1_000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "saat") else remember { mutableFloatStateOf(2.6f) }

@Composable
internal fun rememberLookInk(key: String?, own: Int?): LookInk {
    val color = own ?: 0xFFE08A2B.toInt()
    val cover = key?.let { rememberAsyncImagePainter(LocalCovers.current.small(it)) }
    return remember(color, cover) {
        val tone = ReadableColor.ambient(color)
        LookInk(Color(tone), Color(ReadableColor.accent(color, tone)), cover, TILES)
    }
}

private const val LOOP = 8f
private val EASE = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Kapakların yerini tutan sönük renkler; çalan kapak öne çıksın. */
private val TILES = listOf(0xFF3A4668, 0xFF4B7A74, 0xFF7A3E55, 0xFF8A6A4A, 0xFF5A4B7C, 0xFF6A7A48).map { Color(it) }
