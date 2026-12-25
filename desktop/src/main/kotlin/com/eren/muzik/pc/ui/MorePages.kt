package com.eren.muzik.pc.ui

import com.eren.muzik.radio.GenreTaste
import com.eren.muzik.ui.components.SnowMode
import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.MixCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.DownloadState
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.dj.DjTaste
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.DownloadStep
import com.eren.muzik.mix.MixMode
import com.eren.muzik.player.Equalizer
import com.eren.muzik.player.LevelTarget
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.SoundPreset
import com.eren.muzik.player.SoundTuning
import com.eren.muzik.radio.RadioProblem
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.youtube.ApiKeyStore
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Bottom = HazeHeight + 6.dp

/** Mix yap: bir türden, yazılandan ya da kitaplıktaki bir şarkıdan bitmeyen liste. */
@Composable
fun RadioPage() {
    val shell = LocalShell.current
    val app = shell.app
    val state by app.radio.state.collectAsState()
    var text by remember { mutableStateOf("") }
    val genres = remember { app.resources.getStringArray(R.array.radio_genres) }
    val searches = remember { app.resources.getStringArray(R.array.radio_genre_searches) }
    val past by app.settings.pastMixes.collectAsState(emptyList())
    val taste by produceState<GenreTaste?>(null) { value = app.weighGenres() }
    val songs by remember(text) { app.library.songs(text) }.collectAsState(emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 14.dp, bottom = Bottom)) {
        item("title") { PageTitle(stringResource(R.string.radio_title)) { Field(text, { text = it }, stringResource(R.string.radio_hint), Modifier.width(340.dp)) { if (text.isNotBlank()) app.radio.start(RadioSeed.Text(text.trim())) } } }
        item("about") { Text(stringResource(R.string.radio_about), Modifier.padding(horizontal = 28.dp).widthIn(max = 640.dp), Quiet, style = MaterialTheme.typography.bodyLarge) }
        if (state.working != null) item("working") { Row(Modifier.padding(28.dp, 18.dp, 28.dp, 0.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { WaitingRing(Modifier.size(22.dp), Color.White, 2.5.dp); Text(stringResource(R.string.radio_working, state.working!!)) } }
        state.problem?.let { item("problem") { Text(stringResource(if (it == RadioProblem.OFFLINE) R.string.radio_offline else R.string.radio_not_found), Modifier.padding(28.dp, 18.dp, 28.dp, 0.dp), MaterialTheme.colorScheme.error) } }
        if (text.isNotBlank()) item("text") { Box(Modifier.padding(28.dp, 18.dp, 28.dp, 0.dp)) { MainButton(stringResource(R.string.radio_of, text.trim()), R.drawable.ic_smart) { app.radio.start(RadioSeed.Text(text.trim())) } } }
        item("past") {
            Shelf(stringResource(R.string.mix_past), past, { "${it.songId}${it.name}" }) { mix ->
                val song by remember(mix.songId) { mix.songId?.let(app.library::song) ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(null)
                MixCard(mix.name, song?.artist, mixIndex(mix.name), Modifier.size(186.dp, 200.dp), state.working == mix.name, song?.let { found -> { place -> Cover(found.coverKey, found.coverColor, place, shape = CircleShape, crop = true) } }) { app.radio.start(mix.seed) }
            }
        }
        item("genres") {
            Heading(stringResource(R.string.radio_genres_title))
            FlowRow(Modifier.padding(horizontal = 28.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(14.dp)) {
                (taste?.order ?: genres.indices.toList()).forEach { i ->
                    val name = genres[i]
                    MixCard(name, null, i, Modifier.size(186.dp, 200.dp), state.working == name) { app.radio.start(RadioSeed.Text(name, searches[i])) }
                }
            }
        }
        item("songs") { if (songs.isNotEmpty()) Heading(stringResource(R.string.radio_songs)) }
        itemsIndexed(songs.take(60), key = { _, song -> song.id }) { i, song -> SongLine(song, i + 1) { shell.mixFrom(song.id, song.title) } }
    }
}

private fun DownloadStep?.text(): Int = when (this) {
    null, DownloadStep.RESOLVING -> R.string.step_resolving
    DownloadStep.DOWNLOADING -> R.string.step_downloading
    DownloadStep.PROCESSING -> R.string.step_processing
    DownloadStep.IMPORTING -> R.string.step_importing
}

@Composable
fun DownloadsPage() {
    val shell = LocalShell.current
    val app = shell.app
    val items by app.downloads.items.collectAsState(emptyList())
    val active by app.downloader.active.collectAsState()
    val paused by app.settings.downloadsPaused.collectAsState(false)
    val online by app.online.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 14.dp, bottom = Bottom)) {
        item("title") {
            PageTitle(stringResource(R.string.context_downloads)) {
                if (items.any { it.state == DownloadState.DONE }) SideButton(stringResource(R.string.downloads_clear), R.drawable.ic_close) { app.scope.launch { app.downloads.clearFinished() } }
                SideButton(stringResource(if (paused) R.string.downloads_resume else R.string.downloads_pause), if (paused) R.drawable.ic_play else R.drawable.ic_pause) { app.scope.launch { app.settings.setDownloadsPaused(!paused) } }
            }
        }
        if (!online && items.any { it.state != DownloadState.DONE }) item("offline") { Text(stringResource(R.string.downloads_offline), Modifier.padding(28.dp, 0.dp, 28.dp, 12.dp), Quiet) }
        if (items.isEmpty()) item("empty") { Blank(stringResource(R.string.pc_downloads_empty), stringResource(R.string.pc_download_place)) }
        items(items, key = { it.id }) { item ->
            val now = active.find { it.id == item.id }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).drawBehind { now?.progress?.let { drawRect(Color.White.copy(alpha = 0.09f), size = size.copy(width = size.width * it)) } }.padding(12.dp, 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).let { place -> item.coverKey?.let { Cover(it, item.coverColor, place) } ?: Remote(item.thumbnail, place) }
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            now != null -> now.progress?.let { stringResource(R.string.step_percent, stringResource(now.step.text()), (it * 100).roundToInt()) } ?: stringResource(now.step.text())
                            item.state == DownloadState.FAILED -> stringResource((DownloadError.entries.find { it.name == item.error } ?: DownloadError.BILINMEYEN).message)
                            item.state == DownloadState.DONE -> stringResource(R.string.pc_downloaded)
                            else -> stringResource(R.string.downloads_queue)
                        },
                        color = if (item.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                    )
                }
                when (item.state) {
                    DownloadState.DONE -> IconAction(R.drawable.ic_play, stringResource(R.string.play), { app.scope.launch { app.downloads.songOf(item.videoId)?.let { app.player.play(listOf(it), it, PlayContext("downloads")) } } })
                    DownloadState.FAILED -> IconAction(R.drawable.ic_refresh, stringResource(R.string.retry), { app.scope.launch { app.downloads.retry(item.id); app.startDownloads() } })
                    else -> Unit
                }
                if (item.state != DownloadState.DONE) IconAction(R.drawable.ic_close, stringResource(R.string.remove), { app.scope.launch { app.downloader.cancel(item.id) } })
            }
        }
    }
}

/** Telefonla eşleşme: önce kod, sonra durum. */
@Composable
fun PhonePage() {
    val shell = LocalShell.current
    val door = shell.app.phone
    val view by door.view.collectAsState()
    val online by shell.app.online.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(view.code) { while (view.code != null) { now = System.currentTimeMillis(); delay(5_000) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = Bottom)) {
        PageTitle(stringResource(R.string.pc_phone_title))
        Column(Modifier.padding(horizontal = 28.dp).widthIn(max = 680.dp), Arrangement.spacedBy(20.dp)) {
            val code = view.code
            if (view.name == null || code != null) {
                Text(stringResource(R.string.pc_phone_intro), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge)
                if (code == null) MainButton(stringResource(R.string.pc_phone_pair), R.drawable.ic_computer, online, door::showCode)
                else {
                    listOf(R.string.pc_phone_step_1, R.string.pc_phone_step_2, R.string.pc_phone_step_3).forEachIndexed { i, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(32.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge) }
                            Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    SelectionContainer { Text(code.chunked(4).joinToString("  "), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 66.sp, lineHeight = 74.sp, letterSpacing = 6.sp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        WaitingRing(Modifier.size(22.dp), Color.White, 2.5.dp)
                        Text(stringResource(R.string.pc_phone_code_left, ((view.codeUntil - now) / 60_000 + 1).coerceIn(1, 10)), color = Quiet)
                        SideButton(stringResource(R.string.dismiss), onClick = door::hideCode)
                    }
                    Text(stringResource(R.string.pc_phone_firewall), color = Quiet, style = MaterialTheme.typography.bodyMedium)
                }
                if (!online) Text(stringResource(R.string.pc_phone_no_network), color = MaterialTheme.colorScheme.error)
            } else {
                Row(Modifier.clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.07f)).fillMaxWidth().padding(24.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).background(if (view.connected) Color.White else Color.White.copy(alpha = 0.12f), CircleShape), Alignment.Center) { Icon(painterResource(R.drawable.ic_share_near), null, Modifier.size(26.dp), if (view.connected) BrandInk else Color.White) }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(if (view.connected) R.string.pc_phone_connected else R.string.pc_phone_away, view.name!!), style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                view.syncing -> stringResource(R.string.pc_phone_syncing)
                                view.syncedAt != null -> stringResource(R.string.pc_phone_result, view.songs, view.lists) + " · " + stringResource(R.string.pc_phone_synced, DateFormat.getTimeInstance(DateFormat.SHORT, Locale.forLanguageTag("tr")).format(Date(view.syncedAt!!)))
                                else -> stringResource(R.string.pc_phone_away_note)
                            },
                            color = Quiet, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MainButton(stringResource(R.string.pc_phone_sync), R.drawable.ic_refresh, view.connected && !view.syncing, door::askSync)
                    SideButton(stringResource(R.string.pc_phone_forget), onClick = door::forget)
                }
                Text(stringResource(R.string.pc_missing_songs), color = Quiet, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.widthIn(max = 760.dp).padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.06f)).padding(20.dp, 14.dp), Arrangement.spacedBy(16.dp), content = content)
}

@Composable
private fun Toggle(title: String, note: String?, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!on) }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (note != null) Text(note, color = Quiet, style = MaterialTheme.typography.bodySmall)
    }
    Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = BrandInk, uncheckedTrackColor = Color.White.copy(alpha = 0.12f), uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White))
}

@Composable
private fun <T> Pills(title: String, options: List<T>, chosen: T, name: @Composable (T) -> String, onChoose: (T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { option -> SideButton(name(option), on = option == chosen) { onChoose(option) } } }
}

@Composable
fun SettingsPage() {
    BoxWithConstraints {
        val wide = maxWidth > 1080.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = Bottom)) {
            PageTitle(stringResource(R.string.settings))
            if (wide) Row(Modifier.padding(horizontal = 28.dp), Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) { Folders(); Sound(); WindowGroup() }
                Column(Modifier.weight(1f)) { DjGroup(); Online(); LyricsGroup() }
            } else Column(Modifier.padding(horizontal = 28.dp)) { Folders(); Sound(); DjGroup(); Online(); LyricsGroup(); WindowGroup() }
            Text(stringResource(R.string.pc_about, VERSION), Modifier.padding(28.dp, 14.dp), Quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun saver(): (suspend () -> Unit) -> Unit {
    val scope = LocalShell.current.app.scope
    return { action -> scope.launch { action() } }
}

@Composable
private fun Folders() {
    val shell = LocalShell.current
    val app = shell.app
    val save = saver()
    Group(stringResource(R.string.pc_folders)) {
        val folders by app.pc.folders.collectAsState(emptyList())
        Text(stringResource(R.string.pc_folders_note), color = Quiet, style = MaterialTheme.typography.bodySmall)
        folders.forEach { folder ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(20.dp))
                Text(folder.path, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (folders.size > 1) IconAction(R.drawable.ic_close, stringResource(R.string.remove), { save { app.pc.setFolders(folders - folder); app.rescan() } }, size = 34.dp, iconSize = 16.dp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = stringResource(R.string.pc_add_folder)
            SideButton(title, R.drawable.ic_add) { pickFolder(title)?.let(shell::addFolder) }
            SideButton(stringResource(R.string.rescan), R.drawable.ic_refresh) { app.rescan() }
        }
    }
}

@Composable
private fun Sound() {
    val app = LocalShell.current.app
    val settings = app.settings
    val save = saver()
    Group(stringResource(R.string.pc_sound)) {
        val mix by settings.mixMode.collectAsState(MixMode.ALWAYS)
        Pills(stringResource(R.string.mix_title), MixMode.entries, mix, { stringResource(when (it) { MixMode.OFF -> R.string.level_off; MixMode.DJ -> R.string.mix_dj; MixMode.ALWAYS -> R.string.mix_always }) }) { save { settings.setMixMode(it) } }
        val level by settings.levelTarget.collectAsState(LevelTarget.NORMAL)
        Pills(stringResource(R.string.level_title), LevelTarget.entries, level, { stringResource(when (it) { LevelTarget.OFF -> R.string.level_off; LevelTarget.QUIET -> R.string.level_quiet; LevelTarget.NORMAL -> R.string.level_normal; LevelTarget.LOUD -> R.string.level_loud }) }) { save { settings.setLevelTarget(it) } }
        val tuning by settings.sound.collectAsState(SoundTuning())
        Bands(tuning) { save { settings.setSound(it) } }
    }
}

@Composable
private fun DjGroup() {
    val app = LocalShell.current.app
    val settings = app.settings
    val save = saver()
    Group(stringResource(R.string.dj)) {
        val taste by settings.djTaste.collectAsState(DjTaste.BALANCED)
        Pills(stringResource(R.string.dj_taste), DjTaste.entries, taste, { stringResource(when (it) { DjTaste.FAMILIAR -> R.string.dj_taste_familiar; DjTaste.BALANCED -> R.string.dj_taste_balanced; DjTaste.NEW -> R.string.dj_taste_new }) }) { save { settings.setDjTaste(it) } }
        val voice by settings.djVoice.collectAsState(true)
        Toggle(stringResource(R.string.dj_voice), stringResource(R.string.pc_dj_voice_note), voice) { save { settings.setDjVoice(it) } }
        val ready by produceState(true) { value = app.speaker.ready() }
        if (voice && !ready) Text(stringResource(R.string.pc_dj_voice_missing), color = Quiet, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Online() {
    val app = LocalShell.current.app
    val settings = app.settings
    val save = saver()
    Group(stringResource(R.string.part_online_title)) {
        val quality by settings.wifiQuality.collectAsState(OnlineQuality.HIGH)
        Pills(stringResource(R.string.settings_quality), OnlineQuality.entries, quality, { stringResource(when (it) { OnlineQuality.HIGH -> R.string.quality_high; OnlineQuality.NORMAL -> R.string.quality_normal; OnlineQuality.LOW -> R.string.quality_low }) }) { save { settings.setWifiQuality(it) } }
        val download by settings.downloadQuality.collectAsState(DownloadQuality.COMPATIBLE)
        Pills(stringResource(R.string.download_quality), DownloadQuality.entries, download, { stringResource(when (it) { DownloadQuality.COMPATIBLE -> R.string.download_compatible; DownloadQuality.HIGH -> R.string.download_high; DownloadQuality.LOSSLESS -> R.string.download_lossless }) }) { save { settings.setDownloadQuality(it) } }
        Text(stringResource(R.string.pc_download_place), color = Quiet, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LyricsGroup() {
    val app = LocalShell.current.app
    val settings = app.settings
    val save = saver()
    Group(stringResource(R.string.settings_lyrics)) {
        val find by settings.findLyrics.collectAsState(true)
        Toggle(stringResource(R.string.find_lyrics), stringResource(R.string.pc_find_lyrics_note), find) { save { settings.setFindLyrics(it) } }
        DeepLKey()
    }
}

@Composable
private fun WindowGroup() {
    val app = LocalShell.current.app
    val settings = app.settings
    val save = saver()
    Group(stringResource(R.string.pc_window)) {
        val tray by app.pc.closeToTray.collectAsState(false)
        Toggle(stringResource(R.string.pc_tray), stringResource(R.string.pc_tray_note), tray) { save { app.pc.setCloseToTray(it) } }
        val living by settings.livingCover.collectAsState(true)
        Toggle(stringResource(R.string.living_cover), null, living) { save { settings.setLivingCover(it) } }
        val snow by settings.snow.collectAsState(SnowMode.WINTER)
        Toggle(stringResource(R.string.snow), stringResource(R.string.pc_snow_note), snow != SnowMode.NEVER) { save { settings.setSnow(if (it) SnowMode.WINTER else SnowMode.NEVER) } }
        Text(stringResource(R.string.pc_keys), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.pc_keys_text), color = Quiet, style = MaterialTheme.typography.bodyMedium)
    }
}

val VERSION: String = System.getProperty("muzik.version") ?: "deneme"

/** Sekiz bantlı eşitleyici ve hazır ayarları. */
@Composable
private fun Bands(tuning: SoundTuning, onChange: (SoundTuning) -> Unit) {
    Toggle(stringResource(R.string.eq_on), null, tuning.on) { onChange(tuning.copy(on = it)) }
    if (!tuning.on) return
    val names = listOf(R.string.eq_flat, R.string.eq_bass, R.string.eq_vocal, R.string.eq_bright, R.string.eq_rock, R.string.eq_electronic, R.string.eq_acoustic, R.string.eq_small)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SoundPreset.entries.forEachIndexed { i, preset -> SideButton(stringResource(names[i]), on = preset.gains == tuning.gains) { onChange(SoundTuning(true, preset.gains)) } }
    }
    Equalizer.BANDS.forEachIndexed { i, hz ->
        var held by remember(tuning.gains[i]) { mutableStateOf(tuning.gains[i]) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(if (hz >= 1_000) "${(hz / 1_000).let { if (it % 1 == 0f) it.toInt().toString() else it.toString() }} kHz" else "${hz.toInt()} Hz", Modifier.width(66.dp), Quiet, style = MaterialTheme.typography.labelMedium)
            Track((held + Equalizer.MOST_DB) / (2 * Equalizer.MOST_DB), true, "${hz.toInt()} Hz", Modifier.weight(1f), onAim = { held = it * 2 * Equalizer.MOST_DB - Equalizer.MOST_DB }) {
                onChange(SoundTuning(true, tuning.gains.toMutableList().apply { set(i, (it * 2 * Equalizer.MOST_DB - Equalizer.MOST_DB).let { db -> if (kotlin.math.abs(db) < 0.7f) 0f else db }) }))
            }
            Text("%+.0f dB".format(held), Modifier.width(52.dp), Quiet, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Söz çevirisi için kullanıcının kendi DeepL anahtarı. */
@Composable
private fun DeepLKey() {
    val app = LocalShell.current.app
    val has by app.deepLKeys.hasKey.collectAsState(false)
    val mask by produceState<String?>(null, has) { value = app.deepLKeys.get()?.let(ApiKeyStore::mask) }
    var typed by remember { mutableStateOf("") }
    Text(stringResource(R.string.pc_translation), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.pc_translation_note), color = Quiet, style = MaterialTheme.typography.bodySmall)
    if (has) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pc_deepl_saved, mask.orEmpty()), style = MaterialTheme.typography.bodyMedium)
            SideButton(stringResource(R.string.delete)) { app.scope.launch { app.deepLKeys.delete() } }
        }
        val first by app.settings.translationFirst.collectAsState(false)
        Toggle(stringResource(R.string.main_lyric), stringResource(if (first) R.string.main_lyric_translation else R.string.main_lyric_original), first) { app.scope.launch { app.settings.setTranslationFirst(it) } }
    } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        fun keep() {
            val key = ApiKeyStore.clean(typed).ifEmpty { return }
            typed = ""
            app.scope.launch { app.deepLKeys.save(key) }
        }
        Field(typed, { typed = it }, stringResource(R.string.pc_deepl_key), Modifier.width(360.dp), null, onDone = ::keep)
        MainButton(stringResource(R.string.pc_save), enabled = typed.isNotBlank(), onClick = ::keep)
    }
    Text(stringResource(R.string.pc_deepl_privacy), color = Quiet, style = MaterialTheme.typography.bodySmall)
}
