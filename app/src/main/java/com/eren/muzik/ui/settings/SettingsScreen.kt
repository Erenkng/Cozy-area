package com.eren.muzik.ui.settings

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.settings.BatterySaver
import com.eren.muzik.net.DataSaver
import com.eren.muzik.ui.friends.ProfileCard
import com.eren.muzik.quick.askForTile
import com.eren.muzik.quick.TogetherTile
import com.eren.muzik.quick.DjTile
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.eren.muzik.ui.tablet.LocalTabletShape
import com.eren.muzik.settings.SEEK_STEPS
import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.settings.EffectsMode
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.components.rememberSnowStop
import com.eren.muzik.ui.components.snowyCard
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import com.eren.muzik.ui.components.SnowMode
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import com.eren.muzik.ui.care.BackupSection
import com.eren.muzik.ui.care.CareViewModel
import com.eren.muzik.ui.update.UpdateSection
import com.eren.muzik.ui.tablet.rememberTabletShape
import com.eren.muzik.ui.player.title
import com.eren.muzik.ui.player.note
import com.eren.muzik.translate.TranslationModel
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.components.SongSheet
import androidx.compose.ui.platform.LocalLocale
import com.eren.muzik.ui.library.LANGUAGE_MEGABYTES
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.pc.PcPart
import com.eren.muzik.ui.tablet.LargeLook
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.youtube.text
import com.eren.muzik.youtube.YouTubeProblem
import kotlinx.coroutines.launch

/** Ayarların bölümleri; her biri kendi sayfasında. */
enum class SettingsPart(val title: Int, val detail: Int, val icon: Int) {
    LOOK(R.string.settings_look, R.string.part_look, R.drawable.ic_grid),
    WINTER(R.string.settings_winter, R.string.part_winter, R.drawable.ic_snow),
    PERFORMANCE(R.string.settings_performance, R.string.part_performance, R.drawable.ic_battery),
    PLAYER(R.string.settings_player, R.string.part_player, R.drawable.ic_play),
    LYRICS(R.string.settings_lyrics, R.string.part_lyrics, R.drawable.ic_lyrics),
    ONLINE(R.string.part_online_title, R.string.part_online, R.drawable.ic_download),
    LIBRARY(R.string.part_library_title, R.string.part_library, R.drawable.ic_library),
    SHARE(R.string.share_title, R.string.part_share, R.drawable.ic_share_near),
    PC(R.string.pc_title, R.string.part_pc, R.drawable.ic_computer),
    UPDATE(R.string.settings_update, R.string.part_update, R.drawable.ic_refresh),
    OTHER(R.string.settings_other, R.string.part_other, R.drawable.ic_settings),
}

/** [onExtra] DJ'in ya da sesin sayfasını açar: o ayarlar orada durur. */
@Composable
fun SettingsScreen(library: LibraryViewModel, onProfile: () -> Unit, onPart: (SettingsPart) -> Unit, onDj: () -> Unit, onSound: () -> Unit, onBack: () -> Unit) = PageColumn(stringResource(R.string.settings), onBack) {
    var query by rememberSaveable { mutableStateOf("") }
    TextField(
        query, { query = it.take(60) }, Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 6.dp).snowyCard("ayar ara", 28.dp, 8.dp), placeholder = { Text(stringResource(R.string.settings_search)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 6.dp)) },
        trailingIcon = { if (query.isNotEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { query = "" }) },
        singleLine = true, shape = CircleShape, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = Ink.copy(alpha = 0.12f), unfocusedContainerColor = Ink.copy(alpha = 0.08f)),
    )
    if (query.isNotBlank()) {
        val texts = SettingsFind.all.map { one -> SettingText(one, stringResource(one.title), stringResource(one.note), stringResource(one.part?.title ?: when (one.page) { SettingEntry.Extra.DJ -> R.string.dj; SettingEntry.Extra.PROFILE -> R.string.profile_title; else -> R.string.sound_title })) }
        val found = remember(query, texts) { SettingsFind.search(query, texts) }
        if (found.isEmpty()) Text(stringResource(R.string.settings_nothing, query.trim()), Modifier.padding(22.dp, 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Section(null) {
            found.forEach { hit ->
                Item(hit.title, hit.place) {
                    SettingsFind.wanted = hit.title
                    if (hit.entry.page == SettingEntry.Extra.PROFILE) return@Item onProfile()
                    hit.entry.part?.let(onPart) ?: if (hit.entry.page == SettingEntry.Extra.DJ) onDj() else onSound()
                }
            }
        }
        return@PageColumn
    }
    ProfileCard(onProfile)
    LibraryCard(library)
    Section(null) {
        SettingsPart.entries.forEach { part ->
            Row(
                Modifier.fillMaxWidth().background(Tile).clickable(role = Role.Button) { onPart(part) }.padding(14.dp, 12.dp, 18.dp, 12.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(42.dp).background(Ink.copy(alpha = 0.10f), CircleShape), Alignment.Center) { Icon(painterResource(part.icon), null, Modifier.size(21.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(part.title), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(part.detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Yalnız gerçekten var olan davranışların ayarları. */
@Composable
fun SettingsPartScreen(
    part: SettingsPart,
    library: LibraryViewModel,
    youTube: YouTubeViewModel,
    onKey: () -> Unit,
    onDeepL: () -> Unit,
    onEngineTest: () -> Unit,
    onWelcome: () -> Unit,
    onNews: () -> Unit,
    /** Yılbaşı zamanı değilse null. */
    onNewYear: (() -> Unit)? = null,
    onShare: () -> Unit,
    onSound: () -> Unit,
    onTwins: () -> Unit,
    onAlbums: () -> Unit,
    onSources: () -> Unit,
    onWall: () -> Unit,
    onLook: () -> Unit,
    onPhoneLook: () -> Unit,
    care: CareViewModel,
    onBack: () -> Unit,
) = PageColumn(stringResource(part.title), onBack) {
    when (part) {
        SettingsPart.LOOK -> {
            ThemeCards(library::setTheme)
            Section(null) {
                val coverTint by library.coverTint.collectAsStateWithLifecycle()
                if (Skin.flat) SwitchItem(stringResource(R.string.cover_tint), stringResource(R.string.cover_tint_note), coverTint, library::setCoverTint)
                Item(stringResource(R.string.wall_title), stringResource(R.string.wall_about), onWall)
                val swipe by library.swipeRows.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.swipe_rows), stringResource(R.string.swipe_rows_note), swipe, library::setSwipeRows)
                val mapTouch by library.mapTouch.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.map_touch), stringResource(R.string.map_touch_note), mapTouch, library::setMapTouch)
                val deckTouch by library.deckTouch.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.deck_touch), stringResource(R.string.deck_touch_note), deckTouch, library::setDeckTouch)
                val coverTouch by library.coverTouch.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.cover_touch), stringResource(R.string.cover_touch_note), coverTouch, library::setCoverTouch)
                val pullSearch by library.pullSearch.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.pull_search), stringResource(R.string.pull_search_note), pullSearch, library::setPullSearch)
                val swipeMini by library.swipeMini.collectAsStateWithLifecycle()
                // Mini oynatıcı yalnız telefonda var.
                if (LocalTabletShape.current == null) SwitchItem(stringResource(R.string.swipe_mini), stringResource(R.string.swipe_mini_note), swipeMini, library::setSwipeMini)
                val pull by library.pullPlayer.collectAsStateWithLifecycle()
                if (LocalTabletShape.current == null) SwitchItem(stringResource(R.string.pull_player), stringResource(R.string.pull_player_note), pull, library::setPullPlayer)
                val look by library.largeLook.collectAsStateWithLifecycle()
                val phoneLook by library.phoneLook.collectAsStateWithLifecycle()
                if (LocalTabletShape.current == null) Item(stringResource(R.string.phone_look_title), stringResource(phoneLook.label), onPhoneLook)
                Item(stringResource(R.string.look_title), stringResource((look ?: LargeLook.USUAL).label), onLook)
                Item(stringResource(R.string.show_news), null, onNews)
                Item(stringResource(R.string.show_welcome), null, onWelcome)
            }
        }
        SettingsPart.WINTER -> {
            val look by library.winter.collectAsStateWithLifecycle()
            @Composable
            fun Switches(festive: Boolean) = WinterItem.entries.filter { it.festive == festive }.forEach { item ->
                SwitchItem(stringResource(item.label), stringResource(item.note), look.has(item)) { library.setWinter(look.with(item, it)) }
            }
            Section(null) {
                val snow by library.snow.collectAsStateWithLifecycle()
                val stop by rememberSnowStop()
                val month = remember { java.time.LocalDate.now().month }
                ChoiceItem(stringResource(R.string.snow), SnowMode.entries, snow, { when (it) { SnowMode.WINTER -> R.string.snow_winter; SnowMode.ALWAYS -> R.string.snow_always; SnowMode.NEVER -> R.string.snow_never } }, { R.string.snow_note }, stop?.takeIf { snow.falls(month) }?.let { stringResource(it.text) } ?: if (snow == SnowMode.WINTER && !snow.falls(month)) stringResource(R.string.snow_season) else null, library::setSnow)
                Switches(festive = false)
                // Yağan kar ayarın üstünde de görünür; değişiklik hemen izlenir.
                if (look.has(WinterItem.SNOW)) Column(Modifier.fillMaxWidth().background(Tile).padding(18.dp, 12.dp), Arrangement.spacedBy(12.dp)) {
                    PercentSlider(stringResource(R.string.winter_amount), look.amount, { library.setWinter(look.copy(amount = it)) })
                    PercentSlider(stringResource(R.string.winter_speed), look.speed, { library.setWinter(look.copy(speed = it)) })
                }
            }
            Section(stringResource(R.string.winter_festive), R.drawable.ic_smart) {
                Switches(festive = true)
                if (onNewYear != null) Item(stringResource(R.string.show_new_year), stringResource(R.string.show_new_year_note), onNewYear)
            }
        }
        SettingsPart.PERFORMANCE -> {
            Section(stringResource(R.string.battery_title), R.drawable.ic_battery) {
                val level by library.batterySaver.collectAsStateWithLifecycle()
                val now by library.power.collectAsStateWithLifecycle()
                val charging by library.batterySaverCharging.collectAsStateWithLifecycle()
                BatteryPicker(level, now, library::setBatterySaver)
                if (level != BatterySaver.OFF) SwitchItem(stringResource(R.string.battery_always), stringResource(R.string.battery_always_note), charging, library::setBatterySaverCharging)
            }
            Section(stringResource(R.string.effects), R.drawable.ic_quality) {
                val mode by library.effects.collectAsStateWithLifecycle()
                val frames by library.frames.collectAsStateWithLifecycle()
                ChoiceItem(
                    stringResource(R.string.effects), EffectsMode.entries, mode, { it.label }, { it.detail },
                    if (mode == EffectsMode.AUTO) stringResource(R.string.effects_now, stringResource(EffectsMode.entries[Effects.level.ordinal + 1].label).lowercase(LocalLocale.current.platformLocale)) else null, library::setEffects,
                )
                Note(stringResource(R.string.effects_note))
                if (frames.frames > 0) Note(stringResource(R.string.effects_frames, frames.onTime))
            }
        }
        SettingsPart.PLAYER -> {
            Section(null) {
                val step by library.seekStep.collectAsStateWithLifecycle()
                ChoiceItem(stringResource(R.string.seek_step), SEEK_STEPS, step, { SEEK_LABELS.getValue(it) }, { R.string.seek_step_note }, onChoose = library::setSeekStep)
                BeatItem(library)
                val plug by library.plugResumes.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.plug_resumes), stringResource(R.string.plug_resumes_note), plug, library::setPlugResumes)
                Item(stringResource(R.string.sound_title), stringResource(R.string.sound_note), onSound)
            }
        }
        SettingsPart.LYRICS -> {
            Section(null) {
                val lyricLine by library.lyricLine.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.lyric_line), stringResource(R.string.lyric_line_note), lyricLine, library::setLyricLine)
                val findLyrics by library.findLyrics.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.find_lyrics), stringResource(R.string.find_lyrics_note), findLyrics, library::setFindLyrics)
                val lyricsFiles by library.lyricsFiles.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.lyrics_files), stringResource(R.string.lyrics_files_note), lyricsFiles, library::setLyricsFiles)
                val hasDeepL by library.hasDeepL.collectAsStateWithLifecycle()
                val model by library.translationModel.collectAsStateWithLifecycle()
                // Anahtar yokken DeepL seçilse de telefonda çevrilir; ekranda olan yazsın.
                ChoiceItem(
                    stringResource(R.string.main_translator), TranslationModel.entries, if (hasDeepL == true) model else TranslationModel.PHONE,
                    { it.title }, { if (it != TranslationModel.PHONE && hasDeepL != true) R.string.model_locked else it.note },
                ) { if (it != TranslationModel.PHONE && hasDeepL != true) onDeepL() else library.setTranslationModel(it) }
                Item(stringResource(R.string.deepl_title), stringResource(if (hasDeepL == true) R.string.deepl_on else R.string.deepl_off), onDeepL)
                val languages by library.languages.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { library.loadLanguages() }
                var deleting by remember { mutableStateOf(false) }
                val info by library.languageInfo.collectAsStateWithLifecycle()
                Item(
                    stringResource(R.string.languages_installed),
                    info.names.ifEmpty { stringResource(R.string.languages_empty) },
                ) { if (languages.isNotEmpty()) deleting = true }
                val bulk by library.allLanguages.collectAsStateWithLifecycle()
                var askingAll by remember { mutableStateOf(false) }
                val missing = info.missing
                val size = String.format(LocalLocale.current.platformLocale, "%.1f", missing * LANGUAGE_MEGABYTES / 1000f)
                if (missing > 0 || bulk.running) {
                    Item(
                        stringResource(if (bulk.running) R.string.languages_all_running else R.string.languages_all),
                        when {
                            bulk.running -> stringResource(R.string.languages_all_progress, bulk.done, bulk.total)
                            bulk.noSpace -> stringResource(R.string.languages_all_space, size)
                            bulk.failed -> stringResource(R.string.languages_all_failed)
                            else -> stringResource(R.string.languages_all_note, missing, size)
                        },
                    ) { if (bulk.running) library.stopLanguages() else askingAll = true }
                }
                if (askingAll) {
                    AlertDialog(
                        onDismissRequest = { askingAll = false },
                        title = { Text(stringResource(R.string.languages_all)) },
                        text = { Text(stringResource(R.string.languages_all_text, missing, size)) },
                        confirmButton = { TextButton({ library.downloadAllLanguages(); askingAll = false }) { Text(stringResource(R.string.download)) } },
                        dismissButton = { TextButton({ askingAll = false }) { Text(stringResource(R.string.dismiss)) } },
                    )
                }
                if (deleting) {
                    AlertDialog(
                        onDismissRequest = { deleting = false },
                        title = { Text(stringResource(R.string.languages_delete)) },
                        text = { Text(stringResource(R.string.languages_delete_text)) },
                        confirmButton = { TextButton({ library.deleteLanguages(); deleting = false }) { Text(stringResource(R.string.delete)) } },
                        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.dismiss)) } },
                    )
                }
            }
        }
        SettingsPart.ONLINE -> {
            Section(stringResource(R.string.saver_title), R.drawable.ic_cloud) {
                val level by library.dataSaver.collectAsStateWithLifecycle()
                val everywhere by library.dataSaverEverywhere.collectAsStateWithLifecycle()
                val mobile by library.mobileQuality.collectAsStateWithLifecycle()
                SaverPicker(level, mobile, library::setDataSaver)
                if (level != DataSaver.OFF) SwitchItem(stringResource(R.string.saver_wifi), stringResource(R.string.saver_wifi_note), everywhere, library::setDataSaverEverywhere)
            }
            Section(stringResource(R.string.settings_quality), R.drawable.ic_quality) {
                val wifi by library.wifiQuality.collectAsStateWithLifecycle()
                val mobile by library.mobileQuality.collectAsStateWithLifecycle()
                ChoiceItem(stringResource(R.string.quality_wifi), OnlineQuality.entries, wifi, { it.label }, { it.detail }, onChoose = library::setWifiQuality)
                ChoiceItem(stringResource(R.string.quality_mobile), OnlineQuality.entries, mobile, { it.label }, { it.detail }, onChoose = library::setMobileQuality)
                Note(stringResource(R.string.quality_note))
            }
            Section(stringResource(R.string.settings_download), R.drawable.ic_download) {
                val downloadQuality by library.downloadQuality.collectAsStateWithLifecycle()
                ChoiceItem(
                    stringResource(R.string.download_quality), DownloadQuality.entries.asReversed(), downloadQuality,
                    { it.label },
                    { it.detail },
                    onChoose = library::setDownloadQuality,
                )
                val wifiOnly by library.downloadWifiOnly.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.download_wifi), stringResource(R.string.download_wifi_detail), wifiOnly, library::setDownloadWifiOnly)
                Item(stringResource(R.string.sources_title), stringResource(R.string.sources_note), onSources)
            }
        }
        SettingsPart.LIBRARY -> {
            BackupSection(care, onTwins, onAlbums)
            Section(stringResource(R.string.settings_tags), R.drawable.ic_note) {
                val completeTags by library.completeTags.collectAsStateWithLifecycle()
                val untagged by library.untagged.collectAsStateWithLifecycle()
                val tagging by library.tagging.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.complete_tags), stringResource(R.string.complete_tags_note), completeTags, library::setCompleteTags)
                if (completeTags && (untagged > 0 || tagging)) {
                    Item(stringResource(if (tagging) R.string.tagging else R.string.tag_now), pluralStringResource(R.plurals.untagged, untagged, untagged), library::tagAll)
                }
                val covers by library.covers.collectAsStateWithLifecycle()
                Item(
                    stringResource(if (covers.running) R.string.covers_running else R.string.covers_refresh),
                    when {
                        covers.running -> stringResource(R.string.covers_looked, covers.looked)
                        covers.changed != null -> stringResource(R.string.covers_changed, covers.changed ?: 0)
                        else -> stringResource(R.string.covers_note)
                    },
                    library::refreshCovers,
                )
            }
        }
        SettingsPart.PC -> PcPart()
        SettingsPart.SHARE -> {
            Section(null) {
                val near by library.nearShare.collectAsStateWithLifecycle()
                SwitchItem(stringResource(R.string.share_setting), stringResource(R.string.share_setting_note), near, library::setNearShare)
                Item(stringResource(R.string.share_title), stringResource(R.string.share_lead), onShare)
            }
        }
        // Kendi sayfası var; AppScreen doğrudan onu açar.
        SettingsPart.UPDATE -> {
            UpdateSection()
        }
        SettingsPart.OTHER -> {
            val hasKey by youTube.hasKey.collectAsStateWithLifecycle()
            val benchmark by library.benchmark.collectAsStateWithLifecycle()
            var car by remember { mutableStateOf(false) }
            if (car) CarDialog { car = false }
            val context = LocalContext.current
            Section(stringResource(R.string.tiles_title)) {
                val tiles = listOf(Triple(DjTile::class.java, R.string.tile_dj, R.drawable.ic_headphones), Triple(TogetherTile::class.java, R.string.together_title, R.drawable.ic_together))
                tiles.forEach { (tile, label, icon) ->
                    var added by remember { mutableStateOf(false) }
                    Item(stringResource(label), stringResource(if (added) R.string.tile_added else R.string.tile_add)) { askForTile(context, tile, label, icon) { added = it } }
                }
                Note(stringResource(R.string.tiles_note))
            }
            Section(null) {
                Item(stringResource(R.string.car_title), stringResource(R.string.car_note)) { car = true }
                val result = benchmark.result
                Item(
                    stringResource(if (benchmark.running) R.string.benchmark_running else R.string.benchmark_run),
                    result?.let { stringResource(R.string.benchmark_result, it.medianMs, it.slowestMs) },
                    library::runBenchmark,
                )
                Item(stringResource(R.string.engine_test_title), stringResource(R.string.engine_test_about), onEngineTest)
                Item(stringResource(R.string.key_title), stringResource(if (hasKey == true) R.string.key_set else R.string.key_unset), onKey)
            }
        }
    }
}

private val EffectsMode.label
    get() = when (this) {
        EffectsMode.AUTO -> R.string.effects_auto
        EffectsMode.FULL -> R.string.effects_full
        EffectsMode.BALANCED -> R.string.effects_balanced
        EffectsMode.LIGHT -> R.string.effects_light
    }

private val EffectsMode.detail
    get() = when (this) {
        EffectsMode.AUTO -> R.string.effects_auto_detail
        EffectsMode.FULL -> R.string.effects_full_detail
        EffectsMode.BALANCED -> R.string.effects_balanced_detail
        EffectsMode.LIGHT -> R.string.effects_light_detail
    }

private val DownloadQuality.label
    get() = when (this) {
        DownloadQuality.LOSSLESS -> R.string.download_lossless
        DownloadQuality.HIGH -> R.string.download_high
        DownloadQuality.COMPATIBLE -> R.string.download_compatible
    }

private val DownloadQuality.detail
    get() = when (this) {
        DownloadQuality.LOSSLESS -> R.string.download_lossless_detail
        DownloadQuality.HIGH -> R.string.download_high_detail
        DownloadQuality.COMPATIBLE -> R.string.download_compatible_detail
    }

private val OnlineQuality.label
    get() = when (this) {
        OnlineQuality.HIGH -> R.string.quality_high
        OnlineQuality.NORMAL -> R.string.quality_normal
        OnlineQuality.LOW -> R.string.quality_low
    }

private val OnlineQuality.detail
    get() = when (this) {
        OnlineQuality.HIGH -> R.string.quality_high_detail
        OnlineQuality.NORMAL -> R.string.quality_normal_detail
        OnlineQuality.LOW -> R.string.quality_low_detail
    }

@Composable
internal fun SwitchItem(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().shownWhenFound(title).background(Tile).toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(18.dp, 10.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked, null)
}

@Composable
private fun <T> ChoiceItem(title: String, options: List<T>, chosen: T, label: (T) -> Int, detail: (T) -> Int, /** Seçimin neden işlemediği. */ snag: String? = null, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Item(title, listOfNotNull(stringResource(label(chosen)), snag).joinToString(" · ")) { open = true }
    if (!open) return
    SongSheet({ open = false }) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp).selectableGroup()) {
            Text(title, Modifier.padding(22.dp, 0.dp, 22.dp, 8.dp), style = MaterialTheme.typography.titleMedium)
            options.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().selectable(option == chosen, role = Role.RadioButton) { onChoose(option); open = false }.padding(22.dp, 11.dp),
                    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(label(option)), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(detail(option)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (option == chosen) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(24.dp))
                }
            }
        }
    }
}

/** Dört adımlı anlatım, yapıştır, dene ve kaydet, sil. Anahtar ekranda hiç açık yazılmaz. */
@Composable
fun ApiKeyScreen(viewModel: YouTubeViewModel, onBack: () -> Unit) = PageColumn(stringResource(R.string.key_title), onBack) {
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    val masked by produceState<String?>(null, hasKey) { value = if (hasKey == true) viewModel.maskedKey() else null }
    val left by remember(hasKey) { viewModel.searchesLeft() }.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    var text by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<YouTubeProblem?>(null) }
    var saved by remember { mutableStateOf(false) }
    fun save() {
        if (testing) return
        testing = true
        problem = null
        scope.launch {
            problem = viewModel.saveKey(text)
            saved = problem == null
            if (saved) text = ""
            testing = false
        }
    }

    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.key_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (hasKey == true) {
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (saved) R.string.key_works else R.string.key_saved), style = MaterialTheme.typography.labelLarge)
                        Text(masked.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        left?.let { Text(stringResource(R.string.searches_left, it), style = MaterialTheme.typography.bodySmall) }
                    }
                    TextButton({ saved = false; viewModel.deleteKey() }) { Text(stringResource(R.string.delete)) }
                }
            }
        }
        listOf(
            R.string.key_step_1 to "https://console.cloud.google.com/projectcreate",
            R.string.key_step_2 to "https://console.cloud.google.com/apis/library/youtube.googleapis.com",
            R.string.key_step_3 to "https://console.cloud.google.com/apis/credentials",
            R.string.key_step_4 to null,
        ).forEachIndexed { index, (step, link) ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), CircleShape), Alignment.Center) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(step))
                    if (link != null) TextButton({ browser.openUri(link) }) { Text(stringResource(R.string.open_page)) }
                }
            }
        }
        OutlinedTextField(
            text,
            { text = it; problem = null; saved = false },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.key_field)) },
            singleLine = true,
            isError = problem != null,
            visualTransformation = PasswordVisualTransformation(),
            // Parola alanı: klavye öneri olarak saklamaz.
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { save() },
            shape = MaterialTheme.shapes.medium,
        )
        problem?.let { Text(it.text(viewModel.resetTime()), color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(::save, enabled = !testing && text.isNotBlank()) { Text(stringResource(if (testing) R.string.key_testing else R.string.key_test)) }
            if (hasKey != true) OutlinedButton(onBack) { Text(stringResource(R.string.skip)) }
        }
        Text(stringResource(R.string.key_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PageColumn(title: String, onBack: () -> Unit, content: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 28.dp + LocalBottomSpace.current)) {
        Box(Modifier.padding(6.dp, 4.dp)) { IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack) }
        Text(title, Modifier.padding(16.dp, 4.dp, 16.dp, 14.dp), style = MaterialTheme.typography.headlineLarge)
        content()
    }

/** Simgeli başlık ve altında tek kart; satırların arasında ince boşluk kalır. Sayfada tek bölüm varsa başlıksız. */
@Composable
internal fun Section(title: String?, icon: Int = 0, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(16.dp, 10.dp)) {
    if (title != null) Row(Modifier.padding(4.dp, 8.dp, 4.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (icon != 0) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
    Column(Modifier.snowyCard(title ?: "bölüm", 24.dp, 9.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp), content = content)
}

private val Tile get() = Skin.paint?.surfaceContainerHigh ?: Ink.copy(alpha = 0.06f)

/** Aramadan gelinen ayar görünür yere kayar ve iki kez parlar. */
@Composable
internal fun Modifier.shownWhenFound(title: String): Modifier {
    val place = remember { BringIntoViewRequester() }
    val light = remember { Animatable(0f) }
    LaunchedEffect(title) {
        if (SettingsFind.wanted != title) return@LaunchedEffect
        SettingsFind.wanted = null
        delay(320)
        place.bringIntoView()
        repeat(2) { light.animateTo(1f, tween(260)); light.animateTo(0f, tween(620)) }
    }
    return bringIntoViewRequester(place).drawBehind { if (light.value > 0f) drawRect(Ink.copy(alpha = 0.22f * light.value)) }
}

@Composable
private fun Note(text: String) =
    Text(text, Modifier.fillMaxWidth().background(Tile).padding(18.dp, 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Vuruş hassasiyeti; söz ekranındaki panelde de var. */
@Composable
private fun BeatItem(library: LibraryViewModel) {
    val percent by library.beatPercent.collectAsStateWithLifecycle()
    val shown = percent ?: return
    PercentSlider(stringResource(R.string.beat_title), shown, library::setBeatPercent, Modifier.fillMaxWidth().background(Tile).padding(18.dp, 12.dp, 18.dp, 4.dp))
}

/** En üstte kitaplığın ne kadar olduğu. */
@Composable
private fun LibraryCard(library: LibraryViewModel) {
    val songs by library.songs.collectAsStateWithLifecycle()
    val list = songs?.songs.orEmpty()
    Row(
        Modifier.padding(20.dp, 4.dp, 20.dp, 14.dp).fillMaxWidth(),
        Arrangement.SpaceBetween,
    ) {
        listOf(
            list.size.toString() to R.string.fact_songs, (list.sumOf { it.durationMs } / 3_600_000).toString() to R.string.fact_hours,
            list.mapNotNull { it.artist }.distinct().size.toString() to R.string.fact_artists,
        ).forEach { (value, label) ->
            Column(Modifier.weight(1f)) {
                Text(value, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 42.sp, fontFeatureSettings = "tnum"))
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun Item(title: String, detail: String?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().shownWhenFound(title).background(Tile).clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Android Auto, mağazadan gelmeyen uygulamayı ancak kendi gizli ayarı açılınca gösterir; adımları burada. */
@Composable
private fun CarDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.car_title)) },
        text = { Text(stringResource(R.string.car_steps), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton({
                onDismiss()
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", "com.google.android.projection.gearhead", null)))
            }) { Text(stringResource(R.string.car_open)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

private val SEEK_LABELS = mapOf(0 to R.string.level_off, 5 to R.string.seek_5, 10 to R.string.seek_10, 15 to R.string.seek_15, 30 to R.string.seek_30)
