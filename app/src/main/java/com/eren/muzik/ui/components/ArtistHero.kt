package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.motion.Motion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
    extra: @Composable () -> Unit,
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
        // Takipteyken dolu; dokununca bırakılır.
        val fill by animateFloatAsState(if (following) 1f else 0f, Motion.defaultEffects(), label = "takip")
        Row(
            Modifier.padding(top = 12.dp).height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = fill)).border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                .toggleable(following, role = Role.Switch) { onFollow() }.padding(horizontal = 18.dp).animateContentSize(Motion.defaultSpatial()),
            Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
        ) {
            val ink = lerp(Color.White, BrandInk, fill)
            if (following) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(17.dp), tint = ink)
            Text(stringResource(if (following) R.string.following else R.string.follow), style = MaterialTheme.typography.labelLarge, color = ink)
        }
        Row(Modifier.padding(top = 16.dp, bottom = 22.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
            RoundAction(R.drawable.ic_shuffle, stringResource(R.string.shuffle_play), enabled, onShuffle)
            val source = remember { MutableInteractionSource() }
            IconButton(onPlay, Modifier.size(80.dp).pressScale(source, 0.9f).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.background(colors.accent, CircleShape), enabled, interactionSource = source) {
                Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(34.dp), tint = colors.ground)
            }
            extra()
        }
    }
}
