package com.eren.muzik.pc.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.DJ
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.dj.SpokenLine
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.FlowingLyrics
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.MixingLine
import com.eren.muzik.ui.player.livingCover
import com.eren.muzik.ui.player.rememberLife
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.theme.LyricStyle

/** Şarkının bütün pencereyi kapladığı hali: kapağın renkleri akar, solda kapak, sağda sözler. */
@Composable
internal fun Stage(song: PlayableSong, clock: State<Float>, beat: BeatFlow, words: Lyrics) {
    val shell = LocalShell.current
    val app = shell.app
    val state by app.player.state.collectAsState()
    val on by app.player.playing.collectAsState()
    val talking by app.dj.talking.collectAsState()
    val dj by app.dj.state.collectAsState()
    val word by app.speaker.word.collectAsState()
    val colors = rememberMeshColors(song.coverKey, song.coverColor, exact = true)
    val living by app.settings.livingCover.collectAsState(true)
    LaunchedEffect(Unit) { words.watch() }
    val speaking = animateFloatAsState(if (talking) 1f else 0f, Motion.colorFlow(), label = "dj")
    val mixing = LocalMixing.current
    val mixed = animateFloatAsState(if (mixing.on) 1f else 0f, Motion.colorFlow(), label = "karışım")
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(null, null) {}) {
        LiquidGround(colors, clock, beat) { 1f - speaking.value }
        if (speaking.value > 0f) DjHorizon(song.coverKey, song.coverColor, on, talking, false, word, dj.line, beat, Modifier.matchParentSize().graphicsLayer { alpha = speaking.value })
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = 56.dp, end = 24.dp, top = 56.dp, bottom = BarHeight + 30.dp)) {
            val side = minOf(maxWidth * 0.36f, maxHeight - 130.dp, 560.dp)
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(56.dp), Alignment.CenterVertically) {
                Column(Modifier.width(side), Arrangement.spacedBy(20.dp)) {
                    Crossfade(song, animationSpec = Motion.songIn(), label = "kapak") { shown ->
                        Box(Modifier.size(side).shadow(40.dp, RoundedCornerShape(34.dp), ambientColor = Color.Black, spotColor = Color.Black).clip(RoundedCornerShape(34.dp))) {
                            Cover(shown.coverKey, shown.coverColor, Modifier.fillMaxSize().livingCover(clock, rememberLife(living && on)), large = true, shape = RoundedCornerShape(34.dp), crop = true)
                        }
                    }
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
                        Text(song.title, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(song.artist, song.album).joinToString(" · "), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - maxOf(speaking.value, mixed.value) }) { Words(song, words, on) }
                    if (mixed.value > 0f) MixingLine(mixing, 58.sp, Modifier.align(Alignment.CenterStart).graphicsLayer { alpha = mixed.value })
                    if (speaking.value > 0f && state.context == DJ) dj.line?.let {
                        SpokenLine(it, word, talking, LyricStyle.copy(fontSize = 46.sp, lineHeight = 56.sp), Modifier.align(Alignment.CenterStart).padding(end = 40.dp).graphicsLayer { alpha = speaking.value })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconAction(R.drawable.ic_collapse, stringResource(R.string.pc_stage_close), { shell.stage = false }, size = 44.dp, iconSize = 24.dp)
            Row { WordTools(words) }
        }
    }
}

@Composable
private fun WordTools(words: Lyrics) {
    val shell = LocalShell.current
    val saved by words.saved.collectAsState(null)
    if (saved?.lyrics == null) return
    val on by shell.app.settings.translateLyrics.collectAsState(false)
    val working by words.translating.collectAsState()
    Box(contentAlignment = Alignment.Center) {
        IconAction(
            R.drawable.ic_translate, stringResource(if (on) R.string.translate_off else R.string.translate_on),
            { words.translate({ shell.tell(shell.text(R.string.pc_translation_note), shell.text(R.string.settings)) { shell.open(Place.Settings) } }) { shell.tell(shell.text(R.string.deepl_offline)) } },
            tint = Color.White.copy(alpha = if (on && saved?.translation != null) 1f else 0.7f),
        )
        if (working) com.eren.muzik.ui.components.WaitingRing(Modifier.size(36.dp), Color.White, 2.dp)
    }
    WithMenu({
        listOf(
            Choice(R.drawable.ic_back, shell.text(R.string.lyrics_later) + " (0,5 sn)") { words.shift(-500) },
            Choice(R.drawable.ic_forward, shell.text(R.string.lyrics_earlier) + " (0,5 sn)") { words.shift(500) },
            Choice(R.drawable.ic_refresh, shell.text(R.string.lyrics_other)) { words.other { shell.tell(shell.text(R.string.lyrics_no_other)) } },
            Choice(R.drawable.ic_close, shell.text(R.string.lyrics_wrong)) { words.hide() },
        )
    }) { open -> IconAction(R.drawable.ic_settings, stringResource(R.string.lyrics_options), open) }
}

@Composable
private fun Words(song: PlayableSong, words: Lyrics, on: Boolean) {
    val shell = LocalShell.current
    val saved by words.saved.collectAsState(null)
    val wait by words.wait.collectAsState()
    val translated by shell.app.settings.translateLyrics.collectAsState(false)
    val first by shell.app.settings.translationFirst.collectAsState(false)
    val lyrics = saved?.lyrics
    val turkish = saved?.translation?.takeIf { translated }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight.toFloat()
        when {
            lyrics != null && lyrics.timed -> FlowingLyrics(lyrics, turkish, first, saved!!.offsetMs, song.id, { shell.app.player.positionMs }, on, maxHeight * 0.34f, { height }, shell.app.player::seekTo) {}
            lyrics != null -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 40.dp), Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.lyrics_untimed), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                lyrics.plain.orEmpty().split('\n').forEachIndexed { i, line ->
                    Text(line, style = LyricStyle.copy(fontSize = 25.sp, lineHeight = 32.sp))
                    turkish?.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.titleMedium) }
                }
            }
            else -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text(
                    stringResource(
                        when {
                            wait == LyricsWait.SEARCHING -> R.string.lyrics_searching
                            saved?.state == LyricsState.INSTRUMENTAL -> R.string.lyrics_instrumental
                            saved == null && wait == LyricsWait.OFFLINE -> R.string.lyrics_offline
                            else -> R.string.lyrics_none
                        },
                    ),
                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                )
                if (wait != LyricsWait.SEARCHING) SideButton(stringResource(R.string.lyrics_search), R.drawable.ic_search, onClick = words::search)
            }
        }
    }
}
