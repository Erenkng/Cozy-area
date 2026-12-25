package com.eren.muzik.pc.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.DJ
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.dj.SpokenLine
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.FlowingLyrics
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.MixingLine
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.theme.LyricStyle
import kotlinx.coroutines.delay

/**
 * Söz duvarı: bütün pencere kapağın renklerinde akar, sözler dev boyda. Fare durunca düğmeler çekilir, yalnız söz
 * kalır; kıpırdayınca gelirler.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Stage(song: PlayableSong, clock: State<Float>, beat: BeatFlow, words: Lyrics) {
    val shell = LocalShell.current
    val app = shell.app
    val state by app.player.state.collectAsState()
    val on by app.player.playing.collectAsState()
    val talking by app.dj.talking.collectAsState()
    val dj by app.dj.state.collectAsState()
    val word by app.speaker.word.collectAsState()
    val colors = rememberMeshColors(song.coverKey, song.coverColor, exact = true, atOnce = true)
    LaunchedEffect(Unit) { words.watch() }
    val speaking = animateFloatAsState(if (talking && state.context == DJ) 1f else 0f, Motion.colorFlow(), label = "dj")
    val mixing = LocalMixing.current
    val mixed = animateFloatAsState(if (mixing.on) 1f else 0f, Motion.colorFlow(), label = "karışım")
    var moved by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(moved, on) {
        idle = false
        delay(3_200)
        idle = on
    }
    val shown = animateFloatAsState(if (idle) 0f else 1f, tween(if (idle) 700 else 220), label = "düğmeler")
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(null, null) {}.onPointerEvent(PointerEventType.Move) { moved++ }) {
        LiquidGround(colors, clock, beat) { 1f - speaking.value }
        if (speaking.value > 0f) DjHorizon(song.coverKey, song.coverColor, on, talking, false, word, dj.line, beat, Modifier.matchParentSize().graphicsLayer { alpha = speaking.value })
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = 60.dp, end = 60.dp, top = 40.dp)) {
            // Yazı pencereyle büyür: 1280 dp'de telefondakinin iki katı.
            val grow = (maxWidth / 640.dp).coerceIn(1.15f, 3f)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - maxOf(speaking.value, mixed.value) }) { Words(song, words, on, grow) }
            if (mixed.value > 0f) MixingLine(mixing, (38 * grow).sp, Modifier.align(Alignment.CenterStart).graphicsLayer { alpha = mixed.value })
            if (speaking.value > 0f) dj.line?.let {
                SpokenLine(it, word, talking, LyricStyle.copy(fontSize = (30 * grow).sp, lineHeight = (37 * grow).sp), Modifier.align(Alignment.CenterStart).graphicsLayer { alpha = speaking.value })
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp).graphicsLayer { alpha = shown.value }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconAction(R.drawable.ic_collapse, stringResource(R.string.pc_stage_close), { shell.stage = false }, size = 44.dp, iconSize = 24.dp)
            Row { WordTools(words) }
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(60.dp, 0.dp, 60.dp, 34.dp).graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 30.dp.toPx() },
            Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
        ) {
            Cover(song.coverKey, song.coverColor, Modifier.size(64.dp), shape = RoundedCornerShape(16.dp))
            Column(Modifier.width(230.dp)) {
                Text(song.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist ?: stringResource(R.string.unknown_artist), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SeekLine(song, Modifier.weight(1f))
            Controls(true, 54.dp)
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
        if (working) WaitingRing(Modifier.size(36.dp), Color.White, 2.dp)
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

/** Sözler; [grow] telefondaki boyun kaç katı. Bütün ölçüler birlikte büyüsün diye yoğunluk büyütülür. */
@Composable
internal fun Words(song: PlayableSong, words: Lyrics, on: Boolean, grow: Float) {
    val shell = LocalShell.current
    val saved by words.saved.collectAsState(null)
    val wait by words.wait.collectAsState()
    val translated by shell.app.settings.translateLyrics.collectAsState(false)
    val first by shell.app.settings.translationFirst.collectAsState(false)
    val lyrics = saved?.lyrics
    val turkish = saved?.translation?.takeIf { translated }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight.toFloat()
        val above = maxHeight * 0.3f
        val picture = minOf(maxHeight * 0.45f, maxWidth * 0.6f)
        when {
            lyrics != null && lyrics.timed -> CompositionLocalProvider(LocalDensity provides Density(density.density * grow, density.fontScale)) {
                FlowingLyrics(lyrics, turkish, first, saved!!.offsetMs, song.id, { shell.app.player.positionMs }, on, above / grow, { height }, shell.app.player::seekTo) {}
            }
            lyrics != null -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 40.dp, 24.dp, 160.dp), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.lyrics_untimed), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                lyrics.plain.orEmpty().split('\n').forEachIndexed { i, line ->
                    Text(line, style = LyricStyle.copy(fontSize = (20 * grow).sp, lineHeight = (26 * grow).sp))
                    turkish?.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.titleMedium) }
                }
            }
            else -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Cover(song.coverKey, song.coverColor, Modifier.size(picture).clip(RoundedCornerShape(30.dp)), large = true, shape = RoundedCornerShape(30.dp), crop = true)
                Text(
                    stringResource(
                        when {
                            wait == LyricsWait.SEARCHING -> R.string.lyrics_searching
                            saved?.state == LyricsState.INSTRUMENTAL -> R.string.lyrics_instrumental
                            saved == null && wait == LyricsWait.OFFLINE -> R.string.lyrics_offline
                            else -> R.string.lyrics_none
                        },
                    ),
                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                if (wait != LyricsWait.SEARCHING) SideButton(stringResource(R.string.lyrics_search), R.drawable.ic_search, onClick = words::search)
            }
        }
    }
}
