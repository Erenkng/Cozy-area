package com.eren.muzik.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.theme.ReadableColor

class SheetLine(@param:DrawableRes val icon: Int, val text: String, val enabled: Boolean = true, val onClick: () -> Unit)

/**
 * Şarkı panelinin içi: kapak, ad, sağda [action]; altında satırlar. Panel açılırken satırlar sırayla, aşağıdan
 * hafifçe geçip geri oturarak gelir. [facts] açıkken satırların altında bilgiler büyür.
 */
@Composable
fun SongSheetBody(
    title: String,
    subtitle: String,
    note: String?,
    lines: List<SheetLine>,
    facts: List<Pair<String, String>>,
    factsOpen: Boolean,
    cover: @Composable (Modifier) -> Unit,
    action: @Composable () -> Unit = {},
) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(if (Motion.enabled) 620 else 1, easing = LinearEasing)) }
    fun Modifier.rises(order: Int) = graphicsLayer {
        val t = segment(time.value, 0.05f * order, 0.05f * order + 0.5f)
        // Hedefi biraz geçip oturan eğri.
        val back = t - 1f
        val eased = 1f + 2.2f * back * back * back + 1.2f * back * back
        translationY = (1f - eased) * 46.dp.toPx()
        alpha = (t * 1.8f).coerceAtMost(1f)
    }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 10.dp)) {
        Row(Modifier.rises(0).fillMaxWidth().padding(20.dp, 0.dp, 12.dp, 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            cover(Modifier.size(76.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            action()
        }
        Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(2.dp)) {
            lines.forEachIndexed { i, line -> SheetRow(line.icon, line.text, Modifier.rises(i + 1).grouped(i, lines.size), line.enabled, line.onClick) }
        }
        AnimatedVisibility(factsOpen) {
            Column(Modifier.padding(22.dp, 4.dp, 22.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
                facts.forEach { (name, value) ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                        Text(name, Modifier.width(120.dp), color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA), style = MaterialTheme.typography.bodyMedium)
                        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun SheetRow(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 22.dp),
    Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
) {
    val tint = Color.White.copy(alpha = if (enabled) 1f else 0.5f)
    Icon(painterResource(icon), null, Modifier.size(23.dp), tint = tint)
    Text(text, style = MaterialTheme.typography.bodyLarge, color = tint)
}

/** Bitişik kartların köşesi: ilkinin üstü ve sonuncunun altı yuvarlak, aralar küçük. Panelin köşesi 32 - boşluk 10. */
fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 22.dp else 6.dp
    val bottom = if (index == count - 1) 22.dp else 6.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

private fun Modifier.grouped(index: Int, count: Int) = clip(groupShape(index, count)).background(Color.White.copy(alpha = 0.09f))

/** Üç nokta menüsü: adı ve satırları olan küçük panel. */
@Composable
fun MenuSheet(title: String, lines: List<SheetLine>, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
        Text(title, Modifier.padding(22.dp, 0.dp, 22.dp, 8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(2.dp)) {
            lines.forEachIndexed { i, line -> SheetRow(line.icon, line.text, Modifier.grouped(i, lines.size), line.enabled) { onDismiss(); line.onClick() } }
        }
    }
}
