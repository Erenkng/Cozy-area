package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import com.eren.muzik.R
import com.eren.muzik.ui.theme.ReadableColor

/**
 * Albüm sayfasının başı: kapak kenardan kenara, durum çubuğunun altına kadar; alt yarısı kapağın kendi renklerinden
 * geçişe erir, ad ve düğmeler o geçişin üstündedir. Kaydırınca kapak yavaş kayar. Geniş ekranda kapak kesilmez, uzamaz:
 * ortadan bir bölümü görünür.
 */
@Composable
fun CoverHero(
    title: String,
    line: String,
    detail: String?,
    cover: Any?,
    colors: ListColors,
    enabled: Boolean,
    scrolled: () -> Float,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    extra: @Composable () -> Unit,
    menu: @Composable () -> Unit,
    /** Sayfa aşağı çekilince tepede açılan yer, piksel; kapak o kadar büyür. */
    above: () -> Float = { 0f },
    /** Geri ve menü düğmelerini sayfa kendisi çiziyorsa false. */
    bar: Boolean = true,
) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val side = maxWidth.coerceAtMost(500.dp)
    // Zemin kapağın altından başlar; ikisi aynı renklerden olduğu için sınır seçilmez.
    Box(Modifier.matchParentSize().listMesh(colors))
    if (cover != null) {
        AsyncImage(
            cover, null,
            Modifier.fillMaxWidth().layout { inside, room ->
                val high = side.roundToPx() + above().roundToInt()
                inside.measure(room.copy(minHeight = high, maxHeight = high)).run { layout(width, height) { place(0, 0) } }
            }
                .graphicsLayer {
                    translationY = scrolled() * 0.35f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // Üstte saat ve düğmeler okunsun.
                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.32f), 0.22f to Color.Transparent))
                    drawRect(fadeEdges(top = 0f, bottom = 0.46f, strength = 1f), blendMode = BlendMode.DstIn)
                },
            contentScale = ContentScale.Crop,
        )
    }
    Column(Modifier.fillMaxWidth().lowered(above), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(side - 74.dp))
        Text(
            title, Modifier.padding(horizontal = 24.dp), color = Ink, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        )
        Text(line, Modifier.padding(24.dp, 8.dp, 24.dp, 0.dp), color = Ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (!detail.isNullOrEmpty()) {
            Text(detail, Modifier.padding(24.dp, 3.dp), color = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        HeroButtons(colors, enabled, onPlay, onShuffle, extra = extra)
    }
    if (bar) HeroBar(onBack, Modifier.statusBarsPadding(), menu)
}
