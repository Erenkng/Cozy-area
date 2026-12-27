package com.eren.muzik.ui.player

import com.eren.muzik.ui.motion.Power
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.translate.TranslationModel
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.eren.muzik.ui.components.PercentSlider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import com.eren.muzik.ui.components.SheetRow
import com.eren.muzik.ui.components.SongSheet
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import com.eren.muzik.ui.theme.LyricStyle
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.SongLyrics
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion

/** Sözün ekrandaki hali. */
data class LyricsView(val songId: Long? = null, val saved: SongLyrics? = null, val searching: Boolean = false, val offline: Boolean = false)

data class LyricsActions(
    val search: () -> Unit,
    val nextVersion: () -> Unit,
    val shift: (deltaMs: Long) -> Unit,
    val hide: () -> Unit,
    /** Bilgisayardaki ya da telefondaki .lrc dosyasından. */
    val load: () -> Unit,
    val save: () -> Unit,
    val translate: () -> Unit,
    val downloadLanguages: () -> Unit,
    val dismissLanguages: () -> Unit,
    val translationFirst: (Boolean) -> Unit,
    val beat: (Int) -> Unit,
    /** Satırın yeri ve yeni çevirisi. */
    val editLine: (Int, String) -> Unit,
    val redo: (TranslationModel) -> Unit,
    /** DeepL anahtarının girildiği sayfa. */
    val deepL: () -> Unit,
)

/**
 * Kapağın yerini alan sözler. [liveMs] her karede sorulan gerçek konum. Panel hep en uzun haliyle ölçülür; ne kadarının
 * göründüğünü [bottomPx] söyler, böylece denetimler gizlenirken liste yeniden yerleşmez. [above] söylenen satırın yeri.
 */
@Composable
fun LyricsPanel(view: LyricsView, translation: TranslationView, liveMs: () -> Long, isPlaying: Boolean, onSeek: (Long) -> Unit, actions: LyricsActions, above: Dp, bottomPx: () -> Float, modifier: Modifier = Modifier) {
    val saved = view.saved
    val lyrics = saved?.lyrics
    val turkish = saved?.translation?.takeIf { translation.on }
    val screen = LocalView.current
    val hold = isPlaying && lyrics != null && Power.saver.holdsScreen
    DisposableEffect(hold) {
        screen.keepScreenOn = hold
        onDispose { screen.keepScreenOn = false }
    }
    var editing by remember(view.songId) { mutableIntStateOf(-1) }
    if (lyrics != null && editing >= 0) {
        val original = lyrics.lines.getOrNull(editing)?.text.orEmpty()
        EditTranslation(original, saved.translation?.getOrNull(editing).orEmpty(), { editing = -1 }) {
            actions.editLine(editing, it)
            editing = -1
        }
    }
    Box(modifier) {
        when {
            lyrics != null && lyrics.timed -> FlowingLyrics(lyrics, turkish, translation.first, saved.offsetMs, view.songId, liveMs, isPlaying, above, bottomPx, onSeek) { index -> editing = index }
            lyrics != null -> Column(Modifier.fillMaxSize().softEdges(bottomPx).verticalScroll(rememberScrollState()).padding(24.dp, 40.dp, 24.dp, 300.dp), Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.lyrics_untimed), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                lyrics.plain.orEmpty().split('\n').forEachIndexed { i, line ->
                    val other = turkish?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line }
                    Column(Modifier.animateContentSize(Motion.defaultSpatial())) {
                        Text(if (translation.first && other != null) other else line, style = LyricStyle.copy(fontSize = 25.sp, lineHeight = 32.sp))
                        other?.let { Text(if (translation.first) line else it, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f)) }
                    }
                }
            }
            else -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                val text = when {
                    view.searching -> R.string.lyrics_searching
                    saved?.state == LyricsState.INSTRUMENTAL -> R.string.lyrics_instrumental
                    saved == null && view.offline -> R.string.lyrics_offline
                    else -> R.string.lyrics_none
                }
                Text(stringResource(text), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (!view.searching) {
                    TextButton(actions.search) { Text(stringResource(R.string.lyrics_search), color = Color.White) }
                    TextButton(actions.load) { Text(stringResource(R.string.lyrics_load), color = Color.White) }
                }
            }
        }
    }
}

/** Kapalıyken boş, açıkken dolu; dil eksikse köşesinde nokta. Söz zaten Türkçeyse soluk. */
@Composable
internal fun TranslateButton(view: TranslationView, onClick: () -> Unit) = Box(contentAlignment = Alignment.Center) {
    val filled = view.on && view.missing.isEmpty() && view.needed
    IconAction(
        R.drawable.ic_translate,
        stringResource(if (view.on) R.string.translate_off else R.string.translate_on),
        onClick,
        if (filled) Modifier.background(Color.White, CircleShape) else Modifier,
        tint = if (filled) Color.Black else Color.White.copy(alpha = if (view.on && !view.needed) 0.4f else 1f),
    )
    if (view.working) WaitingRing(Modifier.size(44.dp), if (filled) Color.Black else Color.White, 2.dp)
    if (view.on && view.missing.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).background(Color.White, CircleShape))
}

/** Söz ayarları: şarkı panelleri gibi alttan, şarkının renginde çıkar. */
@Composable
internal fun LyricsMenu(saved: SongLyrics, translation: TranslationView, beatPercent: Int, liveMs: () -> Long, actions: LyricsActions) {
    var open by remember { mutableStateOf(false) }
    var redo by remember { mutableStateOf(false) }
    IconAction(R.drawable.ic_settings, stringResource(R.string.lyrics_options), { open = true })
    // Satıra basılı tutmanın düğme karşılığı: o an söylenen satır.
    var editing by remember { mutableIntStateOf(-1) }
    saved.lyrics?.lines?.getOrNull(editing)?.let { line ->
        EditTranslation(line.text, saved.translation?.getOrNull(editing).orEmpty(), { editing = -1 }) { actions.editLine(editing, it); editing = -1 }
    }
    if (redo) RedoSheet(saved, translation.cloud, { redo = false }, actions)
    if (!open) return
    SongSheet({ open = false }) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.lyrics_options), Modifier.padding(22.dp, 0.dp, 22.dp, 10.dp), style = MaterialTheme.typography.titleMedium)
            if (saved.lyrics?.timed == true) {
                // Art arda basılabilsin diye panel kapanmaz. Kart köşesi 28 = düğme 20 + boşluk 8.
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.10f)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shift = String.format(LocalLocale.current.platformLocale, "%+.1f", saved.offsetMs / 1000f)
                    ShiftButton(R.string.lyrics_later) { actions.shift(-500) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.seconds, shift), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                        Text(stringResource(R.string.lyrics_timing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ShiftButton(R.string.lyrics_earlier) { actions.shift(500) }
                }
            }
            if (translation.on && translation.needed) MainLyricChoice(translation.first, actions.translationFirst)
            SheetRow(R.drawable.ic_translate, stringResource(if (translation.on) R.string.translate_off else R.string.translate_on)) { open = false; actions.translate() }
            if (translation.on && saved.translation != null) SheetRow(R.drawable.ic_refresh, stringResource(R.string.redo_translation)) { open = false; redo = true }
            val timed = saved.lyrics?.lines.orEmpty()
            if (translation.on && saved.translation != null && timed.isNotEmpty()) SheetRow(R.drawable.ic_lyrics, stringResource(R.string.edit_this_line)) {
                open = false
                editing = timed.indexOfLast { it.startMs <= liveMs() + saved.offsetMs }.coerceAtLeast(0)
            }
            PercentSlider(stringResource(R.string.beat_title), beatPercent, actions.beat, Modifier.padding(22.dp, 8.dp))
            SheetRow(R.drawable.ic_refresh, stringResource(R.string.lyrics_other)) { open = false; actions.nextVersion() }
            SheetRow(R.drawable.ic_folder, stringResource(R.string.lyrics_load)) { open = false; actions.load() }
            if (saved.lyrics != null) SheetRow(R.drawable.ic_download, stringResource(R.string.lyrics_save)) { open = false; actions.save() }
            SheetRow(R.drawable.ic_close, stringResource(R.string.lyrics_wrong)) { open = false; actions.hide() }
        }
    }
}

/** Çeviri beğenilmediyse: neyle yenilensin? Şimdiki işaretlidir. */
@Composable
private fun RedoSheet(saved: SongLyrics, cloud: Boolean, onDismiss: () -> Unit, actions: LyricsActions) = SongSheet(onDismiss) {
    val now = TranslationModel.entries.find { it.source == saved.translatedBy } ?: TranslationModel.PHONE
    Column(Modifier.navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.redo_translation), Modifier.padding(6.dp, 0.dp), style = MaterialTheme.typography.titleMedium)
        // Kartın köşesi 28, satırlar arası 2.
        Column(Modifier.clip(RoundedCornerShape(28.dp)), Arrangement.spacedBy(2.dp)) {
            TranslationModel.entries.forEach { model ->
                val locked = model != TranslationModel.PHONE && !cloud
                Row(
                    Modifier.fillMaxWidth().background(Color.White.copy(alpha = if (model == now) 0.18f else 0.10f))
                        .clickable(role = Role.Button) { onDismiss(); if (locked) actions.deepL() else actions.redo(model) }.padding(18.dp, 13.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(model.title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (locked) R.string.model_locked else model.note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (model == now) Text(stringResource(R.string.model_now), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Text(
            stringResource(if (saved.translationEdited) R.string.redo_note_edited else R.string.redo_note), Modifier.padding(6.dp, 0.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Büyük yazılan hangisi: iki yarımlı hap, seçilenin altındaki beyaz parça kayar. Hap 48, parça 40, boşluk 4. */
@Composable
private fun MainLyricChoice(translationFirst: Boolean, onChoose: (Boolean) -> Unit) = Column(Modifier.padding(16.dp, 14.dp, 16.dp, 6.dp), Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.main_lyric), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val place by animateFloatAsState(if (translationFirst) 1f else 0f, Motion.defaultSpatial(), label = "büyük yazılan")
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(4.dp).drawBehind {
            val half = size.width / 2
            drawRoundRect(Color.White, Offset(half * place, 0f), Size(half, size.height), CornerRadius(size.height / 2))
        }.selectableGroup(),
    ) {
        listOf(false to R.string.main_lyric_original, true to R.string.main_lyric_translation).forEach { (value, label) ->
            Box(Modifier.weight(1f).fillMaxHeight().selectable(translationFirst == value, null, null, role = Role.RadioButton) { onChoose(value) }, Alignment.Center) {
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (translationFirst == value) Color.Black else Color.White)
            }
        }
    }
}

@Composable
private fun ShiftButton(text: Int, onClick: () -> Unit) = Box(
    Modifier.height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
    Alignment.Center,
) { Text(stringResource(text), style = MaterialTheme.typography.labelLarge) }

/** Satıra basılı tutunca: özgün söz üstte, çevirisi yazılabilir kutuda. */
@Composable
private fun EditTranslation(original: String, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) = SongSheet(onDismiss) {
    var text by remember { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
    Column(Modifier.imePadding().navigationBarsPadding().padding(22.dp, 0.dp, 22.dp, 16.dp), Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.edit_translation), style = MaterialTheme.typography.titleMedium)
        Text(original, style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 32.sp))
        // Kutunun köşesi 20; altındaki düğme tam yuvarlak.
        TextField(
            text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.edit_translation_hint)) }, shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { onSave(text.text) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.12f), unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Color.White,
            ),
        )
        Text(stringResource(R.string.edit_translation_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ onSave(text.text) }, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, Color.Black)) { Text(stringResource(R.string.save)) }
    }
}
