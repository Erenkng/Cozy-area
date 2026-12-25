package com.eren.muzik.pc.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayingBars
import com.eren.muzik.ui.components.raised
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.youtube.YouTubeVideo
import java.io.File
import kotlinx.coroutines.launch

val LocalShell = staticCompositionLocalOf<Shell> { error("Kabuk yok") }

/** Çalan şarkı ve çalıyor mu; satırlar kendini bununla belirtir. */
data class Playing(val songId: Long? = null, val on: Boolean = false, val key: String? = null)

val LocalPlaying = staticCompositionLocalOf { Playing() }

val Quiet = Color.White.copy(alpha = 0.66f)
val Faint = Color.White.copy(alpha = 0.07f)

fun time(ms: Long): String = (ms.coerceAtLeast(0) / 1_000).let { if (it >= 3_600) "%d:%02d:%02d".format(it / 3_600, it / 60 % 60, it % 60) else "%d:%02d".format(it / 60, it % 60) }

/** Sayfanın büyük başlığı. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, tools: @Composable RowScope.() -> Unit = {}) = Row(modifier.fillMaxWidth().padding(28.dp, 6.dp, 28.dp, 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
    tools()
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, tools: @Composable RowScope.() -> Unit = {}) = Row(modifier.fillMaxWidth().padding(28.dp, 26.dp, 20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
    tools()
}

/** Beyaz hap: sayfanın asıl işi. */
@Composable
fun MainButton(text: String, icon: Int? = null, enabled: Boolean = true, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (enabled) 1f else 0.4f)).clickable(enabled, role = Role.Button, onClick = onClick).height(44.dp).padding(horizontal = 22.dp),
    Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(18.dp), BrandInk)
    Text(text, color = BrandInk, style = MaterialTheme.typography.labelLarge)
}

/** Işığı üstten alan yan düğme. */
@Composable
fun SideButton(text: String, icon: Int? = null, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).then(if (on) Modifier.background(Color.White) else Modifier.raised()).clickable(enabled, role = Role.Button, onClick = onClick).height(38.dp).padding(horizontal = 17.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val ink = if (on) BrandInk else Color.White.copy(alpha = if (enabled) 1f else 0.4f)
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(17.dp), ink)
    Text(text, color = ink, style = MaterialTheme.typography.labelLarge)
}

/** Menüdeki satır; [act] null ise ayraçtır. */
class Choice(val icon: Int, val text: String, val act: () -> Unit)

/** Sağ tıklayınca ve üç noktaya basınca aynı menü açılır. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WithMenu(choices: () -> List<Choice>, modifier: Modifier = Modifier, content: @Composable (open: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { open = true }) {
        content { open = true }
        Box(Modifier.align(Alignment.CenterEnd).offset(x = (-40).dp)) {
            DropdownMenu(open, { open = false }, shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                if (open) choices().forEach { choice ->
                    DropdownMenuItem({ Text(choice.text, style = MaterialTheme.typography.bodyMedium) }, { open = false; choice.act() }, leadingIcon = { Icon(painterResource(choice.icon), null, Modifier.size(19.dp)) })
                }
            }
        }
    }
}

fun Shell.choices(song: SongListItem, extra: List<Choice> = emptyList()): List<Choice> = listOfNotNull(
    Choice(R.drawable.ic_queue_add, text(R.string.queue_video)) { queue(listOf(song.id)) },
    Choice(R.drawable.ic_playlist_add, text(R.string.add_to_playlist)) { adding = listOf(song.id) },
    Choice(if (song.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, text(if (song.liked) R.string.unlike else R.string.like)) { like(song.id) },
    Choice(R.drawable.ic_smart, text(R.string.radio_from_song)) { mixFrom(song.id, song.title) },
    Choice(R.drawable.ic_library, text(R.string.pc_go_artist)) { openArtistOf(song.id) },
    Choice(R.drawable.ic_note, text(R.string.pc_go_album)) { openAlbumOf(song.id) }.takeIf { song.album != null },
    Choice(R.drawable.ic_download, text(R.string.download)) { downloadSongs(listOf(song)) }.takeIf { song.online },
    Choice(R.drawable.ic_folder, text(R.string.pc_show_file)) { showFile(song.id) }.takeIf { !song.online },
) + extra

fun Shell.choices(video: YouTubeVideo): List<Choice> = listOf(
    Choice(R.drawable.ic_queue_add, text(R.string.queue_video)) { queueOnline(listOf(video)) },
    Choice(R.drawable.ic_playlist_add, text(R.string.add_to_playlist)) { listOnline(video) },
    Choice(R.drawable.ic_heart, text(R.string.like)) { likeOnline(video) },
    Choice(R.drawable.ic_smart, text(R.string.radio_from_song)) { mixOnline(video) },
    Choice(R.drawable.ic_download, text(R.string.download)) { download(listOf(video)) },
)

/** Tablonun ortak satırı: sıra ya da çal, kapak, ad ve sanatçı, albüm, düğmeler, süre. Tek tıkla çalar. */
@Composable
private fun Line(
    number: Int?, title: String, artist: String, album: String?, durationMs: Long?, current: Boolean, playing: Boolean, dim: Boolean,
    cover: @Composable (Modifier) -> Unit, badge: @Composable () -> Unit, tools: @Composable RowScope.(hovered: Boolean) -> Unit, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val ground by animateColorAsState(if (hovered) Color.White.copy(alpha = 0.08f) else Color.Transparent, Motion.defaultEffects(), label = "satır")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(ground).hoverable(source).clickable(source, null, role = Role.Button, onClick = onClick).height(58.dp).padding(horizontal = 12.dp)
            .graphicsLayer { alpha = if (dim) 0.45f else 1f },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (number != null) Box(Modifier.width(26.dp), Alignment.Center) {
            when {
                current && !hovered -> PlayingBars(playing, MaterialTheme.colorScheme.primary, Modifier.size(18.dp), Color.Transparent)
                hovered -> Icon(painterResource(R.drawable.ic_play), null, Modifier.size(17.dp))
                else -> Text("$number", color = Quiet, style = MaterialTheme.typography.labelMedium)
            }
        }
        cover(Modifier.size(42.dp))
        Column(Modifier.weight(1.25f), Arrangement.spacedBy(1.dp)) {
            Text(title, color = if (current) MaterialTheme.colorScheme.primary else Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                badge()
                Text(artist, color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (album != null) Text(album, Modifier.weight(0.75f), color = Quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.widthIn(min = 40.dp), Arrangement.End, Alignment.CenterVertically) { tools(hovered) }
        Text(durationMs?.takeIf { it > 0 }?.let(::time).orEmpty(), Modifier.width(50.dp), color = Quiet, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
fun SongLine(song: SongListItem, number: Int, extra: List<Choice> = emptyList(), /** Dar yerde albüm yazılmaz. */ compact: Boolean = false, onPlay: () -> Unit) {
    val shell = LocalShell.current
    val now = LocalPlaying.current
    WithMenu({ shell.choices(song, extra) }) { menu ->
        Line(
            number, song.title, song.artist ?: stringResource(R.string.unknown_artist), if (compact) null else song.album.orEmpty(), song.durationMs, song.id == now.songId, now.on, song.missing,
            { Cover(song.coverKey, song.coverColor, it) }, { if (song.online) CloudMark() },
            { hovered ->
                if (hovered || song.liked) IconAction(if (song.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, stringResource(if (song.liked) R.string.unlike else R.string.like), { shell.like(song.id) }, size = 36.dp, iconSize = 18.dp)
                if (hovered) IconAction(R.drawable.ic_queue_add, stringResource(R.string.queue_video), { shell.queue(listOf(song.id)) }, size = 36.dp, iconSize = 18.dp)
                if (hovered) IconAction(R.drawable.ic_more, stringResource(R.string.song_menu), menu, size = 36.dp, iconSize = 18.dp)
            },
            onPlay,
        )
    }
}

@Composable
fun VideoLine(video: YouTubeVideo, number: Int, onPlay: () -> Unit) {
    val shell = LocalShell.current
    val now = LocalPlaying.current
    WithMenu({ shell.choices(video) }) { menu ->
        Line(
            number, video.title, video.channel.orEmpty(), video.album.orEmpty(), video.durationMs, video.id == now.key, now.on, !video.available,
            { Remote(video.thumbnail, it.clip(RoundedCornerShape(10.dp))) }, {},
            { hovered ->
                if (hovered) {
                    IconAction(R.drawable.ic_download, stringResource(R.string.download), { shell.download(listOf(video)) }, size = 36.dp, iconSize = 18.dp)
                    IconAction(R.drawable.ic_queue_add, stringResource(R.string.queue_video), { shell.queueOnline(listOf(video)) }, size = 36.dp, iconSize = 18.dp)
                    IconAction(R.drawable.ic_more, stringResource(R.string.song_menu), menu, size = 36.dp, iconSize = 18.dp)
                }
            },
            onPlay,
        )
    }
}

@Composable
fun CloudMark() = Icon(painterResource(R.drawable.ic_cloud), stringResource(R.string.online), Modifier.size(13.dp), Quiet)

/** Katalogdaki resim; önce diske iner, bir daha istenmez. */
@Composable
fun Remote(url: String?, modifier: Modifier = Modifier) {
    val shell = LocalShell.current
    val file by produceState<File?>(null, url) { value = url?.let { shell.app.thumbnails.file(it) } }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (file != null) AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Raftaki kart: üstüne gelince büyür ve çal düğmesi belirir. */
@Composable
fun Card(title: String, subtitle: String?, width: Dp = 164.dp, round: Boolean = false, onPlay: (() -> Unit)? = null, onOpen: () -> Unit, onHover: () -> Unit = {}, picture: @Composable (Modifier) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val lift by animateFloatAsState(if (hovered) 1f else 0f, Motion.defaultSpatial(), label = "kart")
    LaunchedEffect(hovered) { if (hovered) onHover() }
    val shape: Shape = if (round) CircleShape else RoundedCornerShape(18.dp)
    Column(Modifier.width(width).hoverable(source).clickable(source, null, role = Role.Button, onClick = onOpen), Arrangement.spacedBy(9.dp), if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Box(Modifier.aspectRatio(1f).graphicsLayer { scaleX = 1f + 0.03f * lift; scaleY = scaleX }) {
            picture(Modifier.fillMaxSize().clip(shape))
            if (onPlay != null) Box(
                Modifier.align(Alignment.BottomEnd).padding(10.dp).graphicsLayer { alpha = lift.coerceIn(0f, 1f); translationY = (1f - lift) * 14.dp.toPx() }.size(44.dp).clip(CircleShape).background(Color.White).clickable(enabled = hovered, role = Role.Button, onClick = onPlay),
                Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.size(20.dp), BrandInk) }
        }
        Column(horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Yana kayan raf; başlığındaki oklarla ya da tekerlekle gezilir. */
@Composable
fun <T> Shelf(title: String, items: List<T>, key: (T) -> Any, card: @Composable (T) -> Unit) {
    if (items.isEmpty()) return
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column {
        Heading(title) {
            if (state.canScrollBackward || state.canScrollForward) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), { scope.launch { state.animateScrollToItem((state.firstVisibleItemIndex - 4).coerceAtLeast(0)) } }, size = 34.dp, iconSize = 17.dp, tint = Color.White.copy(alpha = if (state.canScrollBackward) 1f else 0.3f))
                IconAction(R.drawable.ic_forward, stringResource(R.string.pc_forward), { scope.launch { state.animateScrollToItem(state.firstVisibleItemIndex + 4) } }, size = 34.dp, iconSize = 17.dp, tint = Color.White.copy(alpha = if (state.canScrollForward) 1f else 0.3f))
            }
        }
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) { items(items, key) { card(it) } }
    }
}

/** Boş ya da beklenen yer. */
@Composable
fun Blank(title: String, text: String? = null, action: (@Composable () -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(40.dp, 90.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    if (text != null) Text(text, Modifier.width(440.dp), Quiet, style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    if (action != null) {
        Spacer(Modifier.height(4.dp))
        action()
    }
}

/** Birkaç kapaktan tek resim. */
@Composable
fun Collage(covers: List<Pair<String, Int?>>, modifier: Modifier = Modifier) {
    if (covers.size < 4) return covers.firstOrNull().let { Cover(it?.first, it?.second, modifier, large = true, shape = RoundedCornerShape(18.dp), crop = true) }
    Column(modifier.clip(RoundedCornerShape(18.dp))) {
        covers.take(4).chunked(2).forEach { pair -> Row(Modifier.weight(1f)) { pair.forEach { Cover(it.first, it.second, Modifier.weight(1f).fillMaxSize(), shape = androidx.compose.ui.graphics.RectangleShape) } } }
    }
}

@Composable
fun Modifier.named(text: String): Modifier = semantics { contentDescription = text }
