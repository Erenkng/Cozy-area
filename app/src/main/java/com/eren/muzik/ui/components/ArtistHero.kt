package com.eren.muzik.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.motion.Motion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.em
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import java.util.Locale

private val PhotoHeight = 540.dp

/** Türkçe harfi olan ad Türkçe büyütülür (i → İ), ötekiler İngilizce: "Troye Sivan" "TROYE SIVAN" olur. */
internal fun shout(name: String): String = name.uppercase(if (name.any { it in "ğĞşŞıİçÇöÖüÜ" }) Locale.forLanguageTag("tr") else Locale.ROOT)

/**
 * Sanatçı sayfasının başı: ekranı enine kaplayan uzun fotoğraf zemine erir, üstünde geniş aralıklı büyük ad, altında
 * ortada fotoğrafın en canlı renginde çal düğmesi. Kaydırınca fotoğraf yavaş kayar. [photo] yoksa renk ağı görünür.
 */
@Composable
fun ArtistHero(
    name: String,
    facts: String,
    photo: Any?,
    colors: ListColors,
    enabled: Boolean,
    scrolled: () -> Float,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    following: Boolean,
    onFollow: () -> Unit,
    /** Son düğme: hepsini sıraya ekler. */
    onQueue: (() -> Unit)? = null,
    /** [onQueue] yoksa son yerde duran, indirme gibi kendi hali olan düğme. */
    extra: @Composable () -> Unit = {},
) = Box(Modifier.fillMaxWidth(), Alignment.BottomCenter) {
    if (photo != null) {
        AsyncImage(
            photo, null,
            Modifier
                .align(Alignment.TopCenter).fillMaxWidth().height(PhotoHeight)
                .graphicsLayer {
                    translationY = scrolled() * 0.4f
                    alpha = (1f - scrolled() / size.height).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // Üstte durum çubuğu okunsun, altta zemine karışsın.
                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.2f to Color.Transparent))
                    drawRect(fadeEdges(top = 0f, bottom = 0.5f, strength = 1f), blendMode = BlendMode.DstIn)
                },
            // Yüzler genelde üst yarıdadır.
            alignment = BiasAlignment(0f, -0.4f),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(Modifier.matchParentSize().listMesh(colors))
    }
    Column(Modifier.fillMaxWidth().padding(top = 392.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val text = remember(name) { shout(name) }
        BasicText(
            text,
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(if (text.length > 16) 104.dp else 62.dp),
            style = MaterialTheme.typography.headlineLarge.copy(
                color = colors.accent, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.5.sp, textAlign = TextAlign.Center, lineHeight = 1.05.em,
            ),
            maxLines = if (text.length > 16) 2 else 1,
            autoSize = TextAutoSize.StepBased(22.sp, 52.sp, 1.sp),
        )
        if (facts.isNotEmpty()) Text(facts, Modifier.padding(24.dp, 2.dp), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        // Dört düğme tek parça gibi durur; basılan genişler, ötekiler yer açar.
        Row(Modifier.fillMaxWidth().padding(16.dp, 18.dp, 16.dp, 22.dp).height(66.dp), Arrangement.spacedBy(4.dp)) {
            Joined(R.drawable.ic_play, stringResource(R.string.play), 1.7f, enabled, 33.dp, 14.dp, colors.accent, colors.ground, onPlay, showText = true)
            Joined(R.drawable.ic_shuffle, stringResource(R.string.shuffle_play), 1f, enabled, 14.dp, 14.dp, null, Color.White, onShuffle)
            Joined(if (following) R.drawable.ic_check else R.drawable.ic_add, stringResource(if (following) R.string.following else R.string.follow), 1f, true, 14.dp, 14.dp, if (following) Color.White else null, if (following) BrandInk else Color.White, onFollow)
            if (onQueue != null) Joined(R.drawable.ic_queue_add, stringResource(R.string.queue_all), 1f, enabled, 14.dp, 33.dp, null, Color.White, onQueue)
            else Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp, 33.dp, 33.dp, 14.dp)).glass(0.dp, Color.White.copy(alpha = 0.15f)), Alignment.Center) { extra() }
        }
    }
}

/** Bitişik düğme: [ground] yoksa cam. */
@Composable
private fun RowScope.Joined(icon: Int, label: String, share: Float, enabled: Boolean, start: Dp, end: Dp, ground: Color?, ink: Color, onClick: () -> Unit, showText: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val weight by animateFloatAsState(if (pressed) share + 0.45f else share, Motion.fastSpatial(), label = "genişlik")
    val shape = RoundedCornerShape(start, end, end, start)
    Row(
        Modifier.weight(weight.coerceAtLeast(0.2f)).fillMaxHeight().graphicsLayer { alpha = if (enabled) 1f else 0.45f }.clip(shape).then(if (ground != null) Modifier.background(ground) else Modifier.glass(0.dp, Color.White.copy(alpha = 0.15f)))
            .clickable(source, LocalIndication.current, enabled, role = Role.Button) { onClick() }.semantics { contentDescription = label },
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = ink)
        if (showText) Text(label, Modifier.clearAndSetSemantics { }, ink, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}
