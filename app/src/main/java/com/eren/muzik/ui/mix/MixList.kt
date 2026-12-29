package com.eren.muzik.ui.mix

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.mix.MixStage
import com.eren.muzik.mix.MixStatus
import com.eren.muzik.mix.MixChoice
import com.eren.muzik.mix.MixHand
import com.eren.muzik.mix.MixMatch
import com.eren.muzik.mix.MixSong
import com.eren.muzik.mix.keyName
import kotlin.math.roundToInt

/** Çalma listesinin mix'i: aç kapa; açıkken uyumlu sıraya dizme ve plak. [waiting] daha ölçülmemiş şarkı sayısı, [status] bu liste çalıyorsa sıradaki geçişin hali. */
@Composable
fun MixBar(on: Boolean, waiting: Int, status: MixStatus?, onToggle: () -> Unit, onSort: () -> Unit, onDeck: () -> Unit) =
    Column(Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.08f)).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { onToggle() }.heightIn(min = 60.dp).padding(18.dp, 8.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_effect), null, Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.list_mix), style = MaterialTheme.typography.titleMedium)
                Text(
                    status?.takeIf { on }?.let { mixSaid(it) } ?: if (on && waiting > 0) pluralStringResource(R.plurals.list_mix_waiting, waiting, waiting) else stringResource(if (on) R.string.list_mix_on else R.string.list_mix_off),
                    color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(on, null)
        }
        if (on) Row(Modifier.fillMaxWidth().padding(12.dp, 0.dp, 12.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
            Act(R.drawable.ic_sort, stringResource(R.string.mix_sort), onSort)
            Act(R.drawable.ic_target, stringResource(R.string.deck_title), onDeck)
        }
    }

@Composable
private fun RowScope.Act(icon: Int, text: String, onClick: () -> Unit) = Row(
    Modifier.weight(1f).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    Icon(painterResource(icon), null, Modifier.size(18.dp))
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
}

/** İki şarkının arasındaki bağ. Rengi ne kadar kolay karışacaklarını söyler; dokununca geçiş açılır. */
@Composable
fun MixLink(choice: MixChoice?, chosen: Boolean, match: MixMatch, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.mix_edit), onClick = onClick).height(48.dp).padding(end = 16.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val color = match.color
    Canvas(Modifier.padding(start = 16.dp).size(50.dp, 48.dp)) {
        drawLine(color, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx(), alpha = 0.55f)
        drawCircle(color, 5.dp.toPx())
    }
    Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (chosen) 0.95f else 0.12f)).padding(12.dp, 6.dp)) {
        val style = choice?.style
        Text(
            stringResource(if (!chosen) R.string.mix_auto else style?.label ?: R.string.mix_none),
            color = if (chosen) com.eren.muzik.ui.theme.BrandInk else Color.White, style = MaterialTheme.typography.labelMedium,
        )
    }
    Text(stringResource(match.label), Modifier.weight(1f), color = Color.White.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(16.dp), tint = Color.White.copy(alpha = 0.6f))
}

/** Şarkının satırında: "124 · Am". */
fun mixFacts(song: MixSong): String? = listOfNotNull(song.bpm?.roundToInt()?.toString(), song.key?.let(::keyName)).takeIf { it.isNotEmpty() }?.joinToString(" · ")

fun match(a: MixSong?, b: MixSong?): MixMatch = if (a == null || b == null) MixMatch.UNKNOWN else MixHand.match(a, b)

private val MixMatch.color: Color
    get() = when (this) {
        MixMatch.GOOD -> Color(0xFF7BE495)
        MixMatch.TEMPO -> Color(0xFFFFE27A)
        MixMatch.FAR -> Color(0xFFFF9F6B)
        MixMatch.UNKNOWN -> Color.White.copy(alpha = 0.5f)
    }

private val MixMatch.label: Int
    get() = when (this) {
        MixMatch.GOOD -> R.string.match_good
        MixMatch.TEMPO -> R.string.match_tempo
        MixMatch.FAR -> R.string.match_far
        MixMatch.UNKNOWN -> R.string.match_unknown
    }

/** Sıradaki geçişin hali, bir satırda; söylenecek bir şey yoksa null. */
@Composable
private fun mixSaid(status: MixStatus): String? = when (status.stage) {
    MixStage.OFF -> null
    MixStage.READY -> stringResource(R.string.mix_ready, formatTime(status.atMs))
    MixStage.ROOM -> stringResource(R.string.mix_blocked_room)
    MixStage.BATTERY -> stringResource(R.string.mix_blocked_battery)
    MixStage.DATA -> stringResource(R.string.mix_blocked_data)
    MixStage.FETCHING -> stringResource(R.string.mix_fetching)
    MixStage.PREPARING -> stringResource(R.string.mix_preparing)
    MixStage.NONE -> stringResource(R.string.mix_next_none)
}
