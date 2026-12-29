package com.eren.muzik.ui.settings

import com.eren.muzik.ui.theme.coverScheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.components.LocalSongColor
import com.eren.muzik.ui.theme.AppTheme
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.ReadableColor
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Solid

/** İki görünüş yan yana, küçük birer ekran resmiyle; dokunulan hemen giyilir. */
@Composable
internal fun ThemeCards(onChoose: (AppTheme) -> Unit) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val playing = LocalSongColor.current
    val material = remember(context, playing) { playing?.let(::coverScheme) ?: dynamicDarkColorScheme(context) }
    val song = playing ?: 0xFFB4532A.toInt()
    Text(stringResource(R.string.theme_title), Modifier.padding(18.dp, 8.dp, 18.dp, 10.dp), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(16.dp, 0.dp, 16.dp, 16.dp).selectableGroup(), Arrangement.spacedBy(12.dp)) {
        AppTheme.entries.forEach { theme ->
            val on = theme == Skin.theme
            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(shape).background(Ink.copy(alpha = if (on) 0.16f else 0.07f)).then(if (on) Modifier.border(2.dp, Solid, shape) else Modifier)
                    .selectable(on, role = Role.RadioButton) { haptics.confirm(); onChoose(theme) }.padding(14.dp),
                Arrangement.spacedBy(6.dp),
            ) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(0.82f).clip(RoundedCornerShape(18.dp))) { if (theme == AppTheme.MATERIAL) drawFlat(material) else drawCover(song) }
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(stringResource(theme.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.background(Solid, CircleShape).padding(3.dp).size(14.dp), OnSolid)
                }
                Text(stringResource(theme.note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Kapak, ad, çizgi ve düğmeler; iki resimde de aynı yerde. */
private fun DrawScope.sketch(ground: Color, cover: Color, ink: Color, quiet: Color, play: Color, side: Color, corner: Float) {
    val w = size.width
    // Kapak iki görünüşte de boydan boya; alt kenarı zemine karışır.
    drawRect(cover, Offset.Zero, Size(w, w * 0.64f))
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, ground), w * 0.46f, w * 0.64f), Offset(0f, w * 0.46f), Size(w, w * 0.19f))
    drawRoundRect(ink, Offset(w * 0.14f, w * 0.71f), Size(w * 0.42f, w * 0.05f), CornerRadius(w))
    drawRoundRect(quiet, Offset(w * 0.14f, w * 0.79f), Size(w * 0.28f, w * 0.035f), CornerRadius(w))
    val y = w * 0.92f
    val high = w * 0.20f
    drawRoundRect(side, Offset(w * 0.14f, y), Size(w * 0.20f, high), CornerRadius(w * (if (corner > 0.08f) 0.06f else 0.10f)))
    drawRoundRect(play, Offset(w * 0.37f, y), Size(w * 0.26f, high), CornerRadius(w * (if (corner > 0.08f) 0.07f else 0.10f)))
    drawRoundRect(side, Offset(w * 0.66f, y), Size(w * 0.20f, high), CornerRadius(w * (if (corner > 0.08f) 0.06f else 0.10f)))
}

private fun DrawScope.drawFlat(colors: ColorScheme) {
    drawRect(colors.surface)
    sketch(colors.surface, colors.tertiaryContainer, colors.onSurface, colors.onSurfaceVariant, colors.primary, colors.secondaryContainer, 0.10f)
}

private fun DrawScope.drawCover(song: Int) {
    val light = Color(ReadableColor.vivid(song))
    val ground = Color(ReadableColor.background(song))
    drawRect(ground)
    sketch(ground, light, Color.White, Color.White.copy(alpha = 0.6f), Color.White, Color.White.copy(alpha = 0.18f), 0.06f)
}
