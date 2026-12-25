package com.eren.muzik.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import java.util.Locale

/**
 * "Bu dil insin mi?" sorusu. Yerden küçük bir tümsek gibi kabarır, yayılıp yükselir, sonunda yerden kopup karta
 * dönüşür; kapanırken aynı yoldan toprağa çekilir. Hepsi tek değerden çizilir, içerik yeniden ölçülmez.
 */
@Composable
fun LanguageBloom(view: TranslationView, color: Color, onDownload: () -> Unit, onDismiss: () -> Unit) {
    val grow = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(view) }
    if (view.asking) shown = view
    LaunchedEffect(view.asking) {
        if (view.asking) {
            grow.animateTo(1f, if (Motion.enabled) spring(dampingRatio = 0.62f, stiffness = 170f) else tween(150))
        } else {
            grow.animateTo(0f, tween(if (Motion.enabled) 340 else 150))
        }
    }
    BackHandler(view.asking, onDismiss)
    if (!view.asking && grow.value <= 0.001f) return

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.5f * grow.value.coerceIn(0f, 1f)) }
            .clickable(null, null, enabled = view.asking, onClick = onDismiss),
        Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { drawPath(mound(grow.value), color) }
                // Karta dokunmak kapatmasın.
                .clickable(null, null) {}
                .graphicsLayer {
                    alpha = segment(grow.value, 0.5f, 0.92f)
                    translationY = (1f - grow.value) * 70.dp.toPx()
                }
                .navigationBarsPadding()
                .padding(32.dp, 28.dp, 32.dp, 30.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Icon(painterResource(R.drawable.ic_translate), null, Modifier.size(30.dp), tint = Color.White)
            val turkish = Locale.forLanguageTag("tr")
            val names = shown.missing.map { Locale.forLanguageTag(it).getDisplayLanguage(turkish).replaceFirstChar { c -> c.titlecase(turkish) } }
            Text(stringResource(R.string.languages_title), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                stringResource(R.string.languages_text, names.joinToString(stringResource(R.string.and)), names.size * MEGABYTES),
                style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f),
            )
            AnimatedContent(shown.downloading, label = "iniyor") { downloading ->
                if (downloading) {
                    Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.White, trackColor = Color.White.copy(alpha = 0.25f))
                        Text(stringResource(R.string.languages_downloading), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Column {
                        if (shown.failed) Text(stringResource(R.string.languages_failed), color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Button(onDownload, Modifier.weight(1f).heightIn(min = 52.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, Color.Black)) {
                                Text(stringResource(if (shown.failed) R.string.retry else R.string.download))
                            }
                            TextButton(onDismiss, Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.not_now), color = Color.White) }
                        }
                    }
                }
            }
        }
    }
}

// Kartın köşesi 44 = düğmenin yarıçapı 26 + boşluk 18.
/** Dil paketi başına yaklaşık boyut. */
private const val MEGABYTES = 30

/** [amount] 0 iken düz zemin, ortada eteği yere yayılan tümsek, 1'de zeminden kopmuş yuvarlak köşeli kart. */
private fun DrawScope.mound(amount: Float): Path {
    val t = amount.coerceAtLeast(0f)
    val side = 14.dp.toPx()
    val lift = 12.dp.toPx() * segment(t, 0.72f, 1f)
    // Önce yanlara, sonra yukarı: hamur gibi.
    val width = lerp(size.width * 0.16f, size.width - side * 2, segment(t, 0f, 0.85f).let { it * (2 - it) })
    val height = (size.height - 8.dp.toPx()) * t
    val left = (size.width - width) / 2
    val right = left + width
    val bottom = size.height - lift
    val top = bottom - height
    val round = minOf(44.dp.toPx(), width / 2, height / 2)
    // Etek: yere dokunduğu sürece dışa doğru yumuşakça yayılır.
    val skirt = minOf(46.dp.toPx() * (1f - segment(t, 0.45f, 0.8f)), height / 2)
    return Path().apply {
        moveTo(left - skirt, bottom)
        if (skirt > 0.5f) cubicTo(left - skirt * 0.3f, bottom, left, bottom - skirt * 0.3f, left, bottom - skirt) else lineTo(left, bottom - round)
        lineTo(left, top + round)
        cubicTo(left, top + round * 0.35f, left + round * 0.35f, top, left + round, top)
        lineTo(right - round, top)
        cubicTo(right - round * 0.35f, top, right, top + round * 0.35f, right, top + round)
        if (skirt > 0.5f) {
            lineTo(right, bottom - skirt)
            cubicTo(right, bottom - skirt * 0.3f, right + skirt * 0.3f, bottom, right + skirt, bottom)
            close()
        } else {
            lineTo(right, bottom - round)
            cubicTo(right, bottom - round * 0.35f, right - round * 0.35f, bottom, right - round, bottom)
            lineTo(left + round, bottom)
            cubicTo(left + round * 0.35f, bottom, left, bottom - round * 0.35f, left, bottom - round)
        }
    }
}
