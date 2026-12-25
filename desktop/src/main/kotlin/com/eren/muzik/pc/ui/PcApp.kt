package com.eren.muzik.pc.ui

import com.eren.muzik.ui.dj.djTurn
import com.eren.muzik.ui.components.snowy
import com.eren.muzik.ui.components.rememberSnow
import com.eren.muzik.ui.components.Snowfall
import com.eren.muzik.ui.components.SnowMode
import com.eren.muzik.ui.components.LocalSnow
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.eren.muzik.ui.components.bottomHaze
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.library.ScanProgress
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.CoverFiles
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.coverGlow
import com.eren.muzik.ui.components.rememberCoverShade
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.Liquid
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.livingCover
import com.eren.muzik.ui.player.rememberBeatFlow
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.rememberLife
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.player.rememberMixingLook
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.theme.MuzikTheme
import com.eren.muzik.ui.theme.SongAccent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Pencerenin içi: solda ince ray, ortada sayfa, istenirse sağda şarkı sütunu, altta akan oynatıcı. */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun PcApp(shell: Shell) {
    val app = shell.app
    val state by app.player.state.collectAsState()
    val on by app.player.playing.collectAsState()
    val song by remember { app.player.state.map { it.current?.songId }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(null) else app.library.song(id) } }.collectAsState(null)
    val living by app.settings.livingCover.collectAsState(true)
    val clock = rememberCoverClock(living && on)
    val beat = rememberBeatFlow(app.meter, 45, on && living)
    val mixing by app.player.engine.mixing.collectAsState()
    val look = rememberMixingLook(mixing, state.current?.id, on, { id -> state.items.find { it.id == id }?.let { app.library.song(it.songId) } }) { app.player.positionMs }
    val words = remember { Lyrics(app) }
    val snowMode by app.settings.snow.collectAsState(SnowMode.NEVER)
    val snow = rememberSnow(snowMode.falls(java.time.LocalDate.now().month))
    val talking by app.dj.talking.collectAsState()
    val djState by app.dj.state.collectAsState()
    LaunchedEffect(Unit) { app.player.problems.collect(shell::explain) }
    val undo by app.player.undo.collectAsState()
    LaunchedEffect(undo) { if (undo != null) shell.tell(shell.text(R.string.queue_replaced), shell.text(R.string.undo)) { app.player.undoListChange() } }
    MuzikTheme {
        SongAccent(song?.coverColor) {
            CompositionLocalProvider(
                LocalShell provides shell, LocalSnow provides snow, LocalContentColor provides Color.White, LocalMixing provides look,
                LocalCovers provides remember { CoverFiles(app.coverStore::small, app.coverStore::large) },
                LocalPlaying provides Playing(song?.id, on, song?.let { OnlineUri.key(it.mediaUri) }),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).djTurn(djState.working, talking, shown = shell.stage || shell.place == Place.Dj, Color(song?.coverColor ?: 0xFFF6F1E7.toInt()), center = 0.45f)) {
                    if (maxWidth < 560.dp) Mini(song, clock, beat, words) else Large(song, clock, beat, words, maxWidth >= 1500.dp)
                    Snowfall(snow, Modifier.fillMaxSize()) { if (shell.stage) 0f else 1f }
                    Notices(Modifier.align(Alignment.BottomCenter).padding(bottom = if (maxWidth < 560.dp) 20.dp else HazeHeight + 6.dp))
                }
                if (shell.finding) FindBox()
                shell.adding?.let { ChooseList(it) { shell.adding = null } }
            }
        }
    }
}

@Composable
private fun Large(song: PlayableSong?, clock: State<Float>, beat: BeatFlow, words: Lyrics, wide: Boolean) {
    val shell = LocalShell.current
    val glow = rememberCoverShade(song?.coverKey, song?.coverColor)
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().coverGlow(glow, MaterialTheme.colorScheme.background)) {
            Rail()
            // Kapaklar canlanınca büyür; raya taşmasın.
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                val night = MaterialTheme.colorScheme.background
                Crossfade(shell.place, Modifier.fadesUnderBar(night), Motion.fade(), label = "sayfa") { place ->
                    Box(Modifier.fillMaxSize()) {
                        when (place) {
                            Place.Columns -> ColumnsPage()
                            Place.Home -> HomePage()
                            Place.Flow -> FlowPage()
                            Place.Map -> MapPage()
                            Place.Search -> SearchPage()
                            Place.Radio -> RadioPage()
                            Place.Dj -> DeskPage()
                            Place.Downloads -> DownloadsPage()
                            Place.Phone -> PhonePage()
                            Place.Settings -> SettingsPage()
                            is Place.Collection -> CollectionPage(place.type, place.id)
                            is Place.Chart -> OnlineListPage(place.id)
                            is Place.YouTubeList -> OnlineListPage(place.id, place.title)
                            is Place.Mix -> MixPage(place.id)
                        }
                        if (shell.canBack && place !in ROOTS) IconAction(R.drawable.ic_back, stringResource(R.string.back), shell::back, Modifier.padding(18.dp, 14.dp).background(Color.Black.copy(alpha = 0.42f), CircleShape), size = 42.dp)
                    }
                }
                PlayerBar(song, clock, beat, Modifier.align(Alignment.BottomCenter).padding(14.dp).snowy(12, 26.dp))
            }
            AnimatedVisibility(shell.queueOpen, enter = expandHorizontally(Motion.defaultSpatial()) + fadeIn(), exit = shrinkHorizontally(Motion.defaultSpatial()) + fadeOut()) {
                SongColumn(song, clock, beat, Modifier.width(if (wide) 380.dp else 330.dp).padding(end = 14.dp, top = 14.dp, bottom = 14.dp))
            }
        }
        AnimatedVisibility(shell.stage && song != null, enter = slideInVertically(Motion.slowSpatial()) { it } + fadeIn(), exit = slideOutVertically(Motion.defaultSpatial()) { it } + fadeOut()) {
            song?.let { Stage(it, clock, beat, words) }
        }
    }
}

/** Bulanıklığın başladığı yer; sayfaların kendi düğmeleri bunun üstünde biter. */
internal val HazeHeight = BarHeight + 46.dp

/** Sayfa oynatıcının altına doğru aşama aşama bulanıklaşır ve koyulaşır; oynatıcı üstünde yüzer. */
private fun Modifier.fadesUnderBar(night: Color): Modifier = graphicsLayer {
    val tall = HazeHeight.toPx()
    renderEffect = if (size.height > tall * 2) bottomHaze(22.dp.toPx(), size.height - tall, size.height).asComposeRenderEffect() else null
}.drawWithContent {
    drawContent()
    val top = size.height - HazeHeight.toPx()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.5f to night.copy(alpha = 0.32f), 1f to night.copy(alpha = 0.78f), startY = top, endY = size.height), Offset(0f, top))
}

private val ROOTS = setOf(Place.Columns, Place.Home, Place.Flow, Place.Map, Place.Dj, Place.Radio, Place.Downloads, Place.Phone, Place.Settings)

/** Soldaki ince ray: yalnız simge, üstüne gelince adı. */
@Composable
private fun Rail() {
    val shell = LocalShell.current
    val scan by shell.app.scan.collectAsState()
    val downloading by shell.app.downloader.active.collectAsState()
    val phone by shell.app.phone.view.collectAsState()
    Column(Modifier.width(76.dp).fillMaxHeight().padding(vertical = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        RailButton(R.drawable.ic_search, stringResource(R.string.pc_search), shell.finding || shell.place == Place.Search) { shell.find() }
        RailButton(R.drawable.ic_library, stringResource(R.string.pc_library), shell.place == Place.Columns || shell.place is Place.Collection) { shell.open(Place.Columns) }
        RailButton(R.drawable.ic_home, stringResource(R.string.pc_home), shell.place == Place.Home || shell.place is Place.Mix || shell.place is Place.Chart) { shell.open(Place.Home) }
        RailButton(R.drawable.ic_note, stringResource(R.string.pc_albums), shell.place == Place.Flow) { shell.open(Place.Flow) }
        RailButton(R.drawable.ic_quality, stringResource(R.string.pc_desk), shell.place == Place.Dj) { shell.open(Place.Dj) }
        RailButton(R.drawable.ic_smart, stringResource(R.string.radio_title), shell.place == Place.Radio) { shell.open(Place.Radio) }
        RailButton(R.drawable.ic_grid, stringResource(R.string.pc_map), shell.place == Place.Map) { shell.open(Place.Map) }
        Spacer(Modifier.weight(1f))
        val progress = scan
        if (progress != null) com.eren.muzik.ui.components.WaitingRing(
            Modifier.size(26.dp).named(
                when (progress) {
                    is ScanProgress.Songs -> stringResource(R.string.pc_scan_songs, progress.done, progress.total)
                    is ScanProgress.Covers -> stringResource(R.string.pc_scan_covers, progress.done, progress.total)
                    else -> stringResource(R.string.pc_scanning)
                },
            ),
            Color.White, 2.5.dp,
        )
        RailButton(R.drawable.ic_download, stringResource(R.string.context_downloads), shell.place == Place.Downloads, dot = downloading.isNotEmpty()) { shell.open(Place.Downloads) }
        RailButton(R.drawable.ic_share_near, stringResource(R.string.pc_phone), shell.place == Place.Phone, dot = phone.connected) { shell.open(Place.Phone) }
        RailButton(R.drawable.ic_settings, stringResource(R.string.settings), shell.place == Place.Settings) { shell.open(Place.Settings) }
    }
}

@Composable
private fun RailButton(icon: Int, name: String, on: Boolean, dot: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val size by animateDpAsState(if (hovered) 50.dp else 46.dp, Motion.fastSpatial(), label = "ray")
    Box(Modifier.size(50.dp), Alignment.Center) {
        Box(Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(if (on) Color.White else Color.White.copy(alpha = if (hovered) 0.12f else 0f)).hoverable(source).clickable(role = Role.Tab, onClick = onClick).named(name), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), if (on) BrandInk else Color.White.copy(alpha = if (hovered) 1f else 0.72f))
            if (dot) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).background(Color(0xFF6BE08A), CircleShape))
        }
        if (hovered) androidx.compose.ui.window.Popup(Alignment.CenterStart, androidx.compose.ui.unit.IntOffset(with(androidx.compose.ui.platform.LocalDensity.current) { 58.dp.roundToPx() }, 0)) {
            Text(name, Modifier.shadow(10.dp, RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)).padding(12.dp, 7.dp), Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Sağdaki şarkı sütunu: canlı kapak ve altında sıra. */
@Composable
private fun SongColumn(song: PlayableSong?, clock: State<Float>, beat: BeatFlow, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    if (song != null) {
        val shell = LocalShell.current
        val colors = rememberMeshColors(song.coverKey, song.coverColor, exact = true)
        val liquid = remember { Liquid() }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).drawBehind { liquid.draw(this, Rect(0f, 0f, size.width, size.height), 26.dp.toPx(), colors, clock.value, beat) }.padding(14.dp), Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { shell.stage = true }) {
                Crossfade(song.coverKey to song.coverColor, animationSpec = Motion.songIn(), label = "kapak") { (key, color) -> Cover(key, color, Modifier.fillMaxSize().livingCover(clock, rememberLife(LocalPlaying.current.on)), large = true, shape = RoundedCornerShape(16.dp), crop = true) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(song.artist, song.album).joinToString(" · "), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LikeButton(song.id, song.liked, Color.White, { shell.like(song.id) }, Modifier.size(40.dp))
            }
        }
    }
    QueuePanel(Modifier.weight(1f).fillMaxWidth())
}

/** Yan pencere: telefon boyunda, ekranın kenarında durur. */
@Composable
private fun Mini(song: PlayableSong?, clock: State<Float>, beat: BeatFlow, words: Lyrics) {
    val shell = LocalShell.current
    val colors = rememberMeshColors(song?.coverKey, song?.coverColor, exact = true)
    val liquid = remember { Liquid() }
    val on = LocalPlaying.current.on
    LaunchedEffect(Unit) { words.watch() }
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { liquid.draw(this, Rect(0f, 0f, size.width, size.height), 0f, colors, clock.value, beat) }) {
        val tall = maxHeight > 620.dp
        Column(Modifier.fillMaxSize().padding(18.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                IconAction(R.drawable.ic_computer, stringResource(R.string.pc_mini_back), { shell.mini = false }, size = 36.dp, iconSize = 18.dp)
                IconAction(R.drawable.ic_pin, stringResource(R.string.pc_on_top), { shell.onTop = !shell.onTop }, Modifier.background(Color.White.copy(alpha = if (shell.onTop) 0.22f else 0f), CircleShape), size = 36.dp, iconSize = 18.dp)
            }
            if (song == null) return@Column Blank(stringResource(R.string.queue_end)) { MainButton(stringResource(R.string.pc_mini_back)) { shell.mini = false } }
            Box(Modifier.fillMaxWidth().then(if (tall) Modifier.aspectRatio(1f) else Modifier.weight(1f)).clip(RoundedCornerShape(26.dp))) {
                Cover(song.coverKey, song.coverColor, Modifier.fillMaxSize().livingCover(clock, rememberLife(on)), large = true, shape = RoundedCornerShape(26.dp), crop = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist ?: stringResource(R.string.unknown_artist), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LikeButton(song.id, song.liked, Color.White, { shell.like(song.id) }, Modifier.size(40.dp))
            }
            if (tall) Box(Modifier.weight(1f).fillMaxWidth().offset(x = (-14).dp)) { Words(song, words, on, 0.72f) }
            SeekLine(song)
            Box(Modifier.fillMaxWidth(), Alignment.Center) { Controls(true, 56.dp, 8.dp) }
        }
    }
}

/** Kısa bildirim; eylemi beyaz düğme. */
@Composable
private fun Notices(modifier: Modifier) {
    val shell = LocalShell.current
    AnimatedVisibility(shell.notice != null, modifier, enter = slideInVertically(Motion.defaultSpatial()) { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        val notice = remember { arrayOfNulls<Notice>(1) }.also { if (shell.notice != null) it[0] = shell.notice }[0] ?: return@AnimatedVisibility
        Row(
            Modifier.shadow(24.dp, CircleShape).clip(CircleShape).background(Color(0xF02A2A2F)).height(50.dp).padding(start = 22.dp, end = if (notice.action == null) 22.dp else 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Text(notice.text, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            notice.action?.let { action -> Box(Modifier.clip(CircleShape).background(Color.White).clickable(role = Role.Button) { shell.dismiss(); action() }.height(38.dp).padding(horizontal = 18.dp), Alignment.Center) { Text(notice.label.orEmpty(), color = BrandInk, style = MaterialTheme.typography.labelLarge) } }
        }
    }
}
