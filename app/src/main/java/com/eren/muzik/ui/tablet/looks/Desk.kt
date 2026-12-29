package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.LyricsPanel
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.player.songLine
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.tablet.topInset
import com.eren.muzik.ui.theme.ReadableColor

/**
 * Masada yarı açık duran telefon: üst yarı bakmak, alt yarı bakmadan basmak için. Bütün düzenlerde aynı yerde durur.
 * [line] ilerlemenin yerine konan başka çizgi.
 */
@Composable
internal fun Desk(parts: LookParts, /** DJ sayfası açıkken alt yarıdaki denetimleri. */ dj: (@Composable (Modifier) -> Unit)? = null, line: (@Composable (Modifier) -> Unit)? = null) = Column(Modifier.fillMaxSize()) {
    val song = parts.song
    val ground = MaterialTheme.colorScheme.background
    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
        if (song == null || parts.view == null) parts.page()
        else Row(Modifier.fillMaxSize().background(parts.tone)) {
            BoxWithConstraints(Modifier.fillMaxHeight()) { LookCover(parts, rememberLookCover(parts), minOf(maxHeight, maxWidth * 0.5f)) }
            Crossfade(parts.view, Modifier.weight(1f).fillMaxHeight(), Motion.fade(), label = "masa") { view ->
                val place = Modifier.fillMaxSize().padding(24.dp, topInset(), 24.dp, 16.dp)
                if (view == StageView.QUEUE) QueueStage(parts, place) else DeskLyrics(parts, place)
            }
        }
    }
    if (dj != null && parts.view == null) return@Column dj(Modifier.weight(1f).fillMaxWidth().padding(20.dp, 16.dp, 20.dp, 12.dp + bottomInset()))
    Column(
        Modifier.weight(1f).fillMaxWidth().background(parts.tone.copy(alpha = 0.7f).compositeOver(ground)).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 12.dp + bottomInset()),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        if (song == null) {
            TabsRow(parts, Modifier.fillMaxWidth().height(64.dp), settings = true)
            Box(Modifier.weight(1f).fillMaxWidth()) { Quiet() }
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(song.title, Modifier.weight(1f, fill = false), Ink, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(songLine(parts.now, song), color = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val wide = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        if (line != null) line(wide) else parts.actions?.let { ProgressLine(parts.positionMs, song.durationMs, Ink, it.seek, wide, waves = parts.now.isPlaying) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            ShuffleKey(parts, 72.dp, 28.dp)
            Transport(parts, 104.dp, 88.dp, 24.dp, sideIcon = 52.dp)
            RepeatKey(parts, 72.dp, 28.dp)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            // Kapak ile sayfa arasında geçiş; sekmeler sayfa görünürken buradadır.
            if (parts.view == null) TabsRow(parts, Modifier.weight(1f).height(64.dp), settings = true, names = false)
            else IconAction(R.drawable.ic_back, stringResource(R.string.back), parts.click { parts.show(null) }, size = 64.dp, iconSize = 26.dp, tint = Ink)
            if (parts.view != null) LikeKey(parts, 64.dp) else Spacer(Modifier.width(8.dp))
            ViewKey(parts, StageView.LYRICS, 64.dp, 26.dp)
            ViewKey(parts, StageView.QUEUE, 64.dp, 26.dp)
            if (parts.view != null) {
                OutputKey(parts, 64.dp, 26.dp)
                SleepKey(parts, 64.dp, 26.dp)
            }
            MoreKey(parts, 64.dp, 26.dp)
        }
    }
}

/** Uzaktan okunan sözler; söz yoksa kapağın yanında ad durur. */
@Composable
private fun DeskLyrics(parts: LookParts, modifier: Modifier) {
    val actions = parts.actions ?: return
    if (parts.lyrics.saved?.lyrics == null) Box(modifier, Alignment.CenterStart) { Names(parts, MaterialTheme.typography.headlineLarge, MaterialTheme.typography.titleMedium, lines = 3) }
    else BoxWithConstraints(modifier) {
        val end = with(androidx.compose.ui.platform.LocalDensity.current) { maxHeight.toPx() }
        LyricsPanel(parts.lyrics, parts.translation, parts.liveMs, parts.now.isPlaying, actions.seek, actions.lyrics, above = maxHeight * 0.3f, bottomPx = { end }, Modifier.fillMaxSize())
    }
}
