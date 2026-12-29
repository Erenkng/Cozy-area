package com.eren.muzik.ui.search

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.RecentFind
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.chart.RemoteImage
import com.eren.muzik.ui.collection.Collage
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.CoverShape
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Solid
import java.io.File

/** Sonuçları daraltan haplar. Seçilen, satırda görünür yere kayar. */
@Composable
internal fun PartChips(selected: SearchPart, onSelect: (SearchPart) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val row = rememberLazyListState()
    LaunchedEffect(selected) { row.animateScrollToItem((selected.ordinal - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth(), row, PaddingValues(16.dp, 4.dp, 16.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SearchPart.entries, key = { it.name }) { part ->
            val on = part == selected
            val back by animateColorAsState(if (on) (if (Skin.flat) colors.primary else colors.onSurface) else colors.surfaceContainerHighest, Motion.defaultEffects(), label = "süzgeç")
            val front by animateColorAsState(if (on) (if (Skin.flat) colors.onPrimary else colors.surface) else colors.onSurface, Motion.defaultEffects(), label = "süzgeç yazısı")
            Text(
                stringResource(part.label), Modifier.clip(CircleShape).background(back).selectable(on, role = Role.Tab) { onSelect(part) }.padding(16.dp, 11.dp),
                color = front, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Bölüm adı; [onAll] verilirse sağında hepsini gösteren düğme. */
@Composable
internal fun PartHeading(@StringRes text: Int, count: Int? = null, onAll: (() -> Unit)? = null) = Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(text), Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
    if (onAll != null) TextButton(onAll) { Text(if (count == null) stringResource(R.string.find_all) else stringResource(R.string.show_all, count)) }
}

/** En iyi sonuç: kendi kapağının bulanık ışığında büyük kart. [round] sanatçıda. [line] doluysa sözünden bulunmuştur. */
@Composable
internal fun BestCard(
    label: String, title: String, note: String?, line: String?, query: String, round: Boolean, modifier: Modifier, picture: @Composable (Modifier) -> Unit, ground: @Composable (Modifier) -> Unit,
    onOpen: () -> Unit, onPlay: () -> Unit, onMore: (() -> Unit)?,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.padding(16.dp, 8.dp, 16.dp, 4.dp).fillMaxWidth().pressScale(source, 0.98f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(source, null, role = Role.Button, onClick = onOpen),
    ) {
        ground(Modifier.matchParentSize().blur(48.dp, BlurredEdgeTreatment.Rectangle))
        // Kapak ne renk olursa olsun açık yazı okunsun.
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.58f)))
        Row(Modifier.padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            // Boşluk = dış köşe (20) - kapağın köşesi (10): iki kenar eş merkezli.
            picture(Modifier.size(112.dp).clip(if (round) CircleShape else CoverShape))
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != null) Text(marked(query, line), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Solid).clickable(role = Role.Button, onClickLabel = stringResource(R.string.play), onClick = onPlay), Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(24.dp), tint = OnSolid)
                }
                if (onMore != null) IconAction(R.drawable.ic_more, stringResource(R.string.video_more, title), onMore, tint = Color.White)
            }
        }
    }
}

/** Tırnak içinde söz; aranan sözcükler koyu. */
private fun marked(query: String, line: String) = buildAnnotatedString {
    append("“")
    append(line)
    append("”")
    for (range in SearchPlan.marks(query, line)) addStyle(SpanStyle(fontWeight = FontWeight.Bold), range.first + 1, range.last + 2)
}

/** Aranan sözün geçtiği şarkı; altında o satır. */
@Composable
internal fun WordRow(title: String, artist: String?, line: String, query: String, modifier: Modifier, picture: @Composable (Modifier) -> Unit, onMore: () -> Unit, onPlay: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPlay).padding(16.dp, 7.dp, 4.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    picture(Modifier.size(52.dp))
    Column(Modifier.weight(1f)) {
        Text(listOfNotNull(title, artist).joinToString(" · "), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(marked(query, line), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    IconAction(R.drawable.ic_more, stringResource(R.string.video_more, title), onMore)
}

/** Katalogdaki sanatçı ya da albüm, satır halinde. */
@Composable
internal fun CatalogRow(one: CatalogList, round: Boolean, load: suspend (String) -> File?, modifier: Modifier, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(16.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    RemoteImage(one.coverUrl, load, Modifier.size(56.dp).clip(if (round) CircleShape else CoverShape))
    Column(Modifier.weight(1f)) {
        Text(one.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(stringResource(if (round) R.string.find_artist else R.string.find_album), one.subtitle?.takeIf { !round && it.isNotBlank() }).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Sonuç gelene dek satırların gölgesi: sayfa boş durmaz, gelince de yerinden oynamaz. */
@Composable
internal fun GhostRows(count: Int) {
    val beat = if (Motion.enabled) rememberInfiniteTransition("bekleyen satır").animateFloat(0.45f, 1f, infiniteRepeatable(tween(760, easing = LinearEasing), RepeatMode.Reverse), "nefes") else remember { mutableFloatStateOf(0.8f) }
    val body = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    Column(Modifier.graphicsLayer { alpha = beat.value }) {
        repeat(count) { i ->
            Row(Modifier.fillMaxWidth().padding(16.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(50.dp).background(body, CoverShape))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(LONG[i % LONG.size].dp, 13.dp).background(body, CircleShape))
                    Box(Modifier.size(SHORT[i % SHORT.size].dp, 10.dp).background(body, CircleShape))
                }
            }
        }
    }
}

private val LONG = listOf(178, 132, 204, 156)
private val SHORT = listOf(96, 118, 82)

/** Son açılanlar, kapaklarıyla. Telefondan silinmiş olan görünmez. */
@Composable
internal fun RecentFinds(finds: List<RecentFind>, songs: Map<Long, SongListItem>, shelf: Map<String, ShelfEntry>, load: suspend (String) -> File?, onForget: () -> Unit, onOpen: (RecentFind) -> Unit) = Column {
    val shown = remember(finds, songs, shelf) { finds.filter { one -> when (one.kind) { RecentFind.Kind.SONG -> one.id.toLongOrNull() in songs; RecentFind.Kind.SHELF -> one.id in shelf; else -> true } } }
    if (shown.isEmpty()) return@Column
    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.recent_searches), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
        TextButton(onForget) { Text(stringResource(R.string.forget_searches)) }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(shown, key = { "${it.kind}${it.id}" }) { one ->
            val source = remember { MutableInteractionSource() }
            val round = one.kind == RecentFind.Kind.ARTIST || one.kind == RecentFind.Kind.SHELF && shelf[one.id]?.type == CollectionType.ARTIST
            Column(Modifier.animateItem().width(104.dp).pressScale(source, 0.95f).clickable(source, null, role = Role.Button) { onOpen(one) }, Arrangement.spacedBy(2.dp), if (round) Alignment.CenterHorizontally else Alignment.Start) {
                val place = Modifier.fillMaxWidth().aspectRatio(1f).clip(if (round) CircleShape else RoundedCornerShape(16.dp))
                when (one.kind) {
                    RecentFind.Kind.SONG -> songs[one.id.toLongOrNull()].let { Cover(it?.coverKey, it?.coverColor, place, shape = RoundedCornerShape(16.dp)) }
                    RecentFind.Kind.SHELF -> shelf[one.id].let { if (it?.type == CollectionType.PLAYLIST) Collage(it.covers, place, false, RoundedCornerShape(16.dp)) else Cover(it?.covers?.firstOrNull()?.first, it?.covers?.firstOrNull()?.second, place, false, if (round) CircleShape else RoundedCornerShape(16.dp), crop = round) }
                    RecentFind.Kind.WORD -> Box(place.background(MaterialTheme.colorScheme.surfaceContainerHighest), Alignment.Center) { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(30.dp), Ink.copy(alpha = 0.7f)) }
                    else -> RemoteImage(one.cover, load, place)
                }
                Text(one.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = if (round) TextAlign.Center else null)
                val note = when (one.kind) {
                    RecentFind.Kind.SONG, RecentFind.Kind.ONLINE -> one.note
                    RecentFind.Kind.WORD -> stringResource(R.string.find_word)
                    RecentFind.Kind.ARTIST -> stringResource(R.string.find_artist)
                    RecentFind.Kind.ALBUM -> stringResource(R.string.find_album)
                    RecentFind.Kind.LIST -> stringResource(R.string.youtube_list)
                    RecentFind.Kind.SHELF -> stringResource(if (round) R.string.find_artist else if (shelf[one.id]?.type == CollectionType.ALBUM) R.string.find_album else R.string.find_list)
                }
                if (!note.isNullOrBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
