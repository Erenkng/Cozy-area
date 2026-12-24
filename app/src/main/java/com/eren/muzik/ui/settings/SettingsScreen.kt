package com.eren.muzik.ui.settings

import androidx.compose.ui.platform.LocalLocale
import com.eren.muzik.ui.library.LANGUAGE_MEGABYTES
import com.eren.muzik.data.NavLabels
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
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.youtube.text
import com.eren.muzik.youtube.YouTubeProblem
import kotlinx.coroutines.launch
import java.util.Locale

/** Yalnız gerçekten var olan davranışların ayarları. */
@Composable
fun SettingsScreen(
    library: LibraryViewModel,
    youTube: YouTubeViewModel,
    onKey: () -> Unit,
    onEngineTest: () -> Unit,
    onWelcome: () -> Unit,
    onBack: () -> Unit,
) = PageColumn(stringResource(R.string.settings), onBack) {
    val hasKey by youTube.hasKey.collectAsStateWithLifecycle()
    val benchmark by library.benchmark.collectAsStateWithLifecycle()
    Group(stringResource(R.string.settings_youtube))
    Item(stringResource(R.string.key_title), stringResource(if (hasKey == true) R.string.key_set else R.string.key_unset), onKey)
    Group(stringResource(R.string.settings_look))
    val navLabels by library.navLabels.collectAsStateWithLifecycle()
    ChoiceItem(stringResource(R.string.nav_labels), NavLabels.entries, navLabels, { it.label }, { it.detail }, library::setNavLabels)
    val swipe by library.swipeRows.collectAsStateWithLifecycle()
    SwitchItem(stringResource(R.string.swipe_rows), stringResource(R.string.swipe_rows_note), swipe, library::setSwipeRows)
    Group(stringResource(R.string.settings_player))
    val living by library.livingCover.collectAsStateWithLifecycle()
    SwitchItem(stringResource(R.string.living_cover), stringResource(R.string.living_cover_note), living, library::setLivingCover)
    Group(stringResource(R.string.settings_tags))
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
    Group(stringResource(R.string.settings_quality))
    val wifi by library.wifiQuality.collectAsStateWithLifecycle()
    val mobile by library.mobileQuality.collectAsStateWithLifecycle()
    ChoiceItem(stringResource(R.string.quality_wifi), OnlineQuality.entries, wifi, { it.label }, { it.detail }, library::setWifiQuality)
    ChoiceItem(stringResource(R.string.quality_mobile), OnlineQuality.entries, mobile, { it.label }, { it.detail }, library::setMobileQuality)
    Text(
        stringResource(R.string.quality_note), Modifier.padding(16.dp, 4.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Group(stringResource(R.string.settings_lyrics))
    val findLyrics by library.findLyrics.collectAsStateWithLifecycle()
    SwitchItem(stringResource(R.string.find_lyrics), stringResource(R.string.find_lyrics_note), findLyrics, library::setFindLyrics)
    val languages by library.languages.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { library.loadLanguages() }
    var deleting by remember { mutableStateOf(false) }
    val turkish = Locale.forLanguageTag("tr")
    Item(
        stringResource(R.string.languages_installed),
        languages.joinToString { Locale.forLanguageTag(it).getDisplayLanguage(turkish) }.ifEmpty { stringResource(R.string.languages_empty) },
    ) { if (languages.isNotEmpty()) deleting = true }
    val bulk by library.allLanguages.collectAsStateWithLifecycle()
    var askingAll by remember { mutableStateOf(false) }
    val missing = remember(languages) { library.missingLanguages().size }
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
    Group(stringResource(R.string.settings_download))
    val downloadQuality by library.downloadQuality.collectAsStateWithLifecycle()
    ChoiceItem(
        stringResource(R.string.download_quality), DownloadQuality.entries, downloadQuality,
        { if (it == DownloadQuality.HIGH) R.string.download_high else R.string.download_compatible },
        { if (it == DownloadQuality.HIGH) R.string.download_high_detail else R.string.download_compatible_detail },
        library::setDownloadQuality,
    )
    val wifiOnly by library.downloadWifiOnly.collectAsStateWithLifecycle()
    SwitchItem(stringResource(R.string.download_wifi), stringResource(R.string.download_wifi_detail), wifiOnly, library::setDownloadWifiOnly)
    Group(stringResource(R.string.settings_other))
    Item(stringResource(R.string.show_welcome), null, onWelcome)
    val result = benchmark.result
    Item(
        stringResource(if (benchmark.running) R.string.benchmark_running else R.string.benchmark_run),
        result?.let { stringResource(R.string.benchmark_result, it.medianMs, it.slowestMs) },
        library::runBenchmark,
    )
    Item(stringResource(R.string.engine_test_title), stringResource(R.string.engine_test_about), onEngineTest)
}

private val NavLabels.label
    get() = when (this) {
        NavLabels.ALWAYS -> R.string.nav_always
        NavLabels.SELECTED -> R.string.nav_selected
        NavLabels.NEVER -> R.string.nav_never
    }

private val NavLabels.detail
    get() = when (this) {
        NavLabels.ALWAYS -> R.string.nav_always_detail
        NavLabels.SELECTED -> R.string.nav_selected_detail
        NavLabels.NEVER -> R.string.nav_never_detail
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
private fun SwitchItem(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(16.dp, 10.dp),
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
private fun <T> ChoiceItem(title: String, options: List<T>, chosen: T, label: (T) -> Int, detail: (T) -> Int, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Item(title, stringResource(label(chosen))) { open = true }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton({ open = false }) { Text(stringResource(R.string.close)) } },
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(option == chosen, role = Role.RadioButton) { onChoose(option); open = false }.padding(vertical = 10.dp),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        RadioButton(option == chosen, null)
                        Column {
                            Text(stringResource(label(option)), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text(stringResource(detail(option)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
    )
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
private fun PageColumn(title: String, onBack: () -> Unit, content: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 28.dp + LocalBottomSpace.current)) {
        Box(Modifier.padding(6.dp, 4.dp)) { IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack) }
        Text(title, Modifier.padding(16.dp, 4.dp, 16.dp, 14.dp), style = MaterialTheme.typography.headlineLarge)
        content()
    }

@Composable
private fun Group(title: String) =
    Text(title, Modifier.padding(16.dp, 18.dp, 16.dp, 6.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)

@Composable
private fun Item(title: String, detail: String?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
