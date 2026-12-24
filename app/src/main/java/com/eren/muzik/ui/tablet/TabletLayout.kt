package com.eren.muzik.ui.tablet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalContentColor
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.Tab
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.MenuSheet
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.drawRecord
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.LanguageBloom
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.LyricsMenu
import com.eren.muzik.ui.player.LyricsPanel
import com.eren.muzik.ui.player.LyricsView
import com.eren.muzik.ui.player.PlayerActions
import com.eren.muzik.ui.player.TranslateButton
import com.eren.muzik.ui.player.TranslationView
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.player.rememberBeatFlow
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.theme.ReadableColor
import com.eren.muzik.player.BeatMeter

/** Tablet düzeni; telefonda null. */
internal enum class TabletShape { LANDSCAPE, PORTRAIT }

/** Kısa kenarı 600 dp ve üstü: tablet ya da açılmış katlanabilir. */
@Composable
internal fun rememberTabletShape(): TabletShape? {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) {
        when {
            minOf(size.width, size.height).toDp() < 600.dp -> null
            size.width >= size.height * 1.15f -> TabletShape.LANDSCAPE
            else -> TabletShape.PORTRAIT
        }
    }
}

/**
 * Tableti iki elle, alt köşelerinden tutarken dokunulan her şey başparmakların altında: bir köşede sekmeler ve geri,
 * ötekinde kadran. Yukarısı yalnız bakılacak şeyler içindir. Yatayda oynatıcı yanda baştan aşağı, dikte altta bant.
 * [left] solak: iki köşe yer değiştirir.
 */
@Composable
internal fun TabletFrame(shape: TabletShape, left: Boolean, tabs: @Composable () -> Unit, player: @Composable (Modifier) -> Unit, content: @Composable () -> Unit) {
    if (shape == TabletShape.LANDSCAPE) BoxWithConstraints {
        // Açık katlanabilirde sayfaya da yer kalsın.
        val pane = (maxWidth * 0.31f).coerceIn(316.dp, 420.dp)
        Row(Modifier.fillMaxSize()) {
            val side = @Composable { Box(Modifier.width(TabsWidth).fillMaxHeight(), Alignment.BottomCenter) { tabs() } }
            val now = @Composable { player(Modifier.padding(Gap).width(pane).fillMaxHeight()) }
            if (left) now() else side()
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            if (left) side() else now()
        }
    } else Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        Row(Modifier.fillMaxWidth().height(DialSize + Gap * 2 + bottomInset()), verticalAlignment = Alignment.Bottom) {
            if (!left) Box(Modifier.width(TabsWidth)) { tabs() }
            player(Modifier.weight(1f).padding(Gap).fillMaxHeight())
            if (left) Box(Modifier.width(TabsWidth)) { tabs() }
        }
    }
}

@Composable
private fun bottomInset(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Alt köşede alt alta sekmeler; açık sayfa varsa üstlerinde geri. Düğmeler 76 x 68. */
@Composable
internal fun ThumbTabs(selected: Tab, accent: Color, onBack: (() -> Unit)?, onSelect: (Tab) -> Unit) = Column(
    Modifier.padding(bottom = Gap + bottomInset()).clip(RoundedCornerShape(PanelCorner)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    AnimatedVisibility(onBack != null, enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkVertically(Motion.defaultSpatial()) + fadeOut(Motion.fade())) {
        IconAction(R.drawable.ic_back, stringResource(R.string.back), { onBack?.invoke() }, size = 68.dp, iconSize = 28.dp)
    }
    Tab.shown.forEach { tab ->
        val isOn = tab == selected
        val ground by animateColorAsState(if (isOn) accent else Color.Transparent, Motion.defaultEffects(), label = "sekme zemini")
        val tint = if (isOn) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        Column(
            // Panelin köşesi 36 - boşluk 6.
            Modifier.size(76.dp, 68.dp).clip(RoundedCornerShape(PanelCorner - 6.dp)).background(ground).selectable(isOn, role = Role.Tab) { onSelect(tab) },
            Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(tab.icon), null, Modifier.size(26.dp), tint = tint)
            Text(stringResource(tab.label), style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
        }
    }
}

/** Oynatıcı: üstte kapak ve ad, alt köşede [ThumbDial]. Yer dikse kapak kadranın yanına geçer. */
@Composable
internal fun TabletPlayer(
    song: PlayableSong?,
    now: NowPlaying,
    positionMs: () -> Long,
    left: Boolean,
    lyricsOpen: Boolean,
    sleepOn: Boolean,
    haptics: Haptics,
    /** Şarkı yoksa null. */
    actions: PlayerActions?,
    modifier: Modifier,
) {
    val plain = MaterialTheme.colorScheme.surfaceContainerLow
    val color by animateColorAsState(song?.coverColor?.let { Color(ReadableColor.background(it)) } ?: plain, Motion.colorFlow(), label = "oynatıcı zemini")
    BoxWithConstraints(modifier.clip(RoundedCornerShape(PanelCorner)).background(color)) {
        if (song == null || actions == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Canvas(Modifier.size(140.dp)) { drawRecord(center, size.minDimension / 2, plain) }
                Text(stringResource(R.string.nothing_playing), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            return@BoxWithConstraints
        }
        var menu by remember { mutableStateOf(false) }
        val tall = maxHeight > maxWidth
        val panel = maxWidth
        val lift = if (tall) bottomInset() else 0.dp
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val room = if (tall) maxHeight - DialSize - lift - 118.dp else maxHeight - 96.dp
            val words = @Composable { wide: Modifier ->
                Row(wide, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp, lineHeight = 25.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist.orEmpty(), color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconAction(R.drawable.ic_more, stringResource(R.string.more), { menu = true }, size = 56.dp)
                }
            }
            if (tall) {
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(PanelPad), horizontalAlignment = Alignment.CenterHorizontally) {
                    TabletCover(song, room.coerceAtMost(panel - PanelPad * 2))
                    words(Modifier.fillMaxWidth().padding(start = 6.dp, top = 12.dp))
                }
                Clock(positionMs, song.durationMs, Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).padding(20.dp, 0.dp, 20.dp, 20.dp + lift))
            } else {
                Column(
                    Modifier.align(if (left) Alignment.CenterEnd else Alignment.CenterStart).width(panel - DialSize).padding(PanelPad),
                    Arrangement.spacedBy(10.dp),
                ) {
                    TabletCover(song, room.coerceAtMost(panel - DialSize - PanelPad * 2))
                    words(Modifier.fillMaxWidth())
                }
            }
            val click = { action: () -> Unit -> { haptics.click(); action() } }
            Box(Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd).padding(bottom = lift)) {
                ThumbDial(
                    positionMs, song.durationMs, left, actions.seek,
                    play = { PlayButton(now.isPlaying, Color.White, color, 100.dp, click(actions.toggle), connecting = now.connecting) },
                    around = listOf(
                        { IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, size = DialButton) },
                        { IconAction(R.drawable.ic_previous, stringResource(R.string.previous), click(actions.previous), size = DialButton, iconSize = 36.dp) },
                        { LikeButton(song.id, song.liked, Color.White, onClick = { haptics.confirm(); actions.like() }, modifier = Modifier.size(DialButton)) },
                        { IconAction(R.drawable.ic_next, stringResource(R.string.next), click(actions.next), size = DialButton, iconSize = 36.dp) },
                        {
                            IconAction(
                                R.drawable.ic_lyrics, stringResource(if (lyricsOpen) R.string.lyrics_close else R.string.lyrics_open), actions.toggleLyrics,
                                if (lyricsOpen) Modifier.background(Color.White, CircleShape) else Modifier, size = DialButton, tint = if (lyricsOpen) Color.Black else Color.White,
                            )
                        },
                    ),
                )
            }
        }
        if (menu) {
            fun line(icon: Int, text: String, action: () -> Unit) = SheetLine(icon, text, onClick = action)
            MenuSheet(
                song.title,
                listOfNotNull(
                    line(R.drawable.ic_shuffle, stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off), actions.shuffle),
                    line(
                        if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                        stringResource(
                            when (now.repeat) {
                                RepeatMode.OFF -> R.string.repeat_off
                                RepeatMode.ALL -> R.string.repeat_all
                                RepeatMode.ONE -> R.string.repeat_one
                            },
                        ),
                        actions.repeat,
                    ),
                    line(if (sleepOn) R.drawable.ic_moon_filled else R.drawable.ic_moon, stringResource(R.string.sleep_timer), actions.openSleep),
                    line(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist), actions.addToPlaylist),
                    line(R.drawable.ic_note, stringResource(R.string.open_artist), actions.openArtist),
                    line(R.drawable.ic_download, stringResource(R.string.download), actions.download).takeIf { song.online },
                    line(R.drawable.ic_remove, stringResource(if (song.neverPlay) R.string.allow_play else R.string.never_play), actions.neverPlay),
                ),
                onDismiss = { menu = false },
            )
        }
    }
}

@Composable
private fun TabletCover(song: PlayableSong, side: Dp) = AnimatedContent(
    song, Modifier.size(side.coerceAtLeast(72.dp)), transitionSpec = { fadeIn(Motion.colorFlow()) togetherWith fadeOut(Motion.colorFlow()) }, contentKey = { it.id }, label = "kapak",
) { shown ->
    // Panelin köşesi 36 - boşluk 14.
    Cover(shown.coverKey, shown.coverColor, Modifier.fillMaxWidth().aspectRatio(1f), large = true, shape = RoundedCornerShape(PanelCorner - PanelPad))
}

/** Kadranın boş bıraktığı köşede süre; eş genişlikte rakam. */
@Composable
private fun Clock(positionMs: () -> Long, durationMs: Long, modifier: Modifier) = Column(modifier) {
    val digits = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
    Text(formatTime(positionMs()), style = digits)
    Text(formatTime(durationMs), style = digits, color = Color.White.copy(alpha = 0.6f))
}

/** Sözler sayfanın yerinde, geniş; kadran ve sekmeler yerinde kalır. Söz düğmeleri kadranın yanındaki alt köşede. */
@Composable
internal fun LyricsStage(
    song: PlayableSong,
    isPlaying: Boolean,
    living: Boolean,
    lyrics: LyricsView,
    translation: TranslationView,
    liveMs: () -> Long,
    beat: BeatMeter,
    beatPercent: Int,
    left: Boolean,
    actions: PlayerActions,
) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(vertical = Gap).clip(RoundedCornerShape(PanelCorner)).background(Color(ReadableColor.ambient(song.coverColor ?: MaterialTheme.colorScheme.surfaceVariant.toArgb())))) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        LiquidGround(rememberMeshColors(song.coverKey, song.coverColor, exact = true), rememberCoverClock(living && isPlaying), rememberBeatFlow(beat, beatPercent, isPlaying)) { 1f }
        LyricsPanel(
            lyrics, translation, liveMs, isPlaying, actions.seek, actions.lyrics, above = maxHeight * 0.3f, bottomPx = { constraints.maxHeight.toFloat() },
            Modifier.fillMaxSize().padding(horizontal = ((maxWidth - 720.dp) / 2).coerceAtLeast(12.dp)),
        )
        val saved = lyrics.saved
        if (saved?.lyrics != null) {
            Row(
                Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd).padding(14.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).padding(6.dp),
                Arrangement.spacedBy(4.dp),
            ) {
                TranslateButton(translation, actions.lyrics.translate)
                LyricsMenu(saved, translation, beatPercent, actions.lyrics)
            }
        }
        LanguageBloom(translation, MaterialTheme.colorScheme.surfaceContainerHighest, actions.lyrics.downloadLanguages, actions.lyrics.dismissLanguages)
        Spacer(Modifier)
    }
}

private val Gap = 12.dp
private val TabsWidth = 112.dp
private val PanelCorner = 36.dp
private val PanelPad = 14.dp
private val DialButton = 58.dp
