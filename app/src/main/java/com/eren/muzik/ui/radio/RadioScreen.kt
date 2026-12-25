package com.eren.muzik.ui.radio

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.radio.RadioProblem
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.radio.RadioState
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.toVideo
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.chart.RemoteImage
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

data class RadioFound(val query: String = "", val songs: List<YouTubeVideo> = emptyList(), val lists: List<CatalogList> = emptyList(), val searching: Boolean = false)

class RadioViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val state: StateFlow<RadioState> = container.radio.state
    private val _found = MutableStateFlow(RadioFound())
    val found: StateFlow<RadioFound> = _found
    private var job: Job? = null

    fun start(seed: RadioSeed) = container.radio.start(seed)
    fun forgetProblem() = container.radio.forgetProblem()
    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    /** Yazdıkça: önce şarkılar, yazı durunca YouTube listeleri. */
    fun type(query: String) {
        val text = query.trim()
        if (text == _found.value.query) return
        job?.cancel()
        if (text.length < 2) {
            _found.value = RadioFound()
            return
        }
        _found.update { it.copy(query = text, searching = true) }
        job = viewModelScope.launch {
            delay(300)
            val songs = try {
                container.catalogRepo.search(text).tracks.take(6).map { it.toVideo() }
            } catch (_: IOException) {
                emptyList()
            }
            _found.update { it.copy(songs = songs) }
            delay(600)
            val lists = try {
                container.youTubeSearch.lists(text)
            } catch (_: SearchException) {
                emptyList()
            }
            _found.update { it.copy(lists = lists, searching = false) }
        }
    }
}

/** Mix sayfası: çalan şarkıdan, bir türden ya da yazılan her şeyden. Yazınca YouTube'un hazır listeleri de gelir. */
@Composable
fun RadioScreen(playing: PlayableSong?, onBack: () -> Unit, onList: (String) -> Unit, viewModel: RadioViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val found by viewModel.found.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    LaunchedEffect(text) { viewModel.type(text) }
    LaunchedEffect(Unit) { viewModel.forgetProblem() }
    fun start(seed: RadioSeed) {
        focus.clearFocus()
        viewModel.start(seed)
    }
    val names = stringArrayResource(R.array.radio_genres)
    val searches = stringArrayResource(R.array.radio_genre_searches)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
        item("top") {
            Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack) }
            Text(stringResource(R.string.radio_title), Modifier.padding(16.dp, 0.dp, 16.dp, 4.dp), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.radio_about), Modifier.padding(16.dp, 0.dp, 16.dp, 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                text, { text = it.take(80) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text(stringResource(R.string.radio_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = CircleShape,
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 6.dp)) },
                trailingIcon = if (text.isEmpty()) null else ({ IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { text = "" }) }),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { if (text.isNotBlank()) start(RadioSeed.Text(text.trim())) },
            )
            RadioProgress(state)
        }
        if (text.isBlank()) {
            if (playing != null) item("now") { FromSong(playing, state.working == null) { start(RadioSeed.Song(playing.id, playing.title)) } }
            item("genres") { Heading(R.string.radio_genres_title) }
            items(names.indices.chunked(2), key = { it.first() }) { row ->
                Row(Modifier.padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) {
                    row.forEach { i -> GenreMix(names[i], i, state.working == names[i], Modifier.weight(1f)) { start(RadioSeed.Text(names[i], searches[i])) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            return@LazyColumn
        }
        item("any") {
            Button(
                { start(RadioSeed.Text(text.trim())) }, Modifier.padding(16.dp, 14.dp, 16.dp, 0.dp).fillMaxWidth().heightIn(min = 60.dp), state.working == null, CircleShape,
                ButtonDefaults.buttonColors(Color.White, BrandInk, Color.White.copy(alpha = 0.5f), BrandInk),
            ) { Text(stringResource(R.string.radio_of, text.trim()), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (found.songs.isNotEmpty()) {
            item("songs") { Heading(R.string.radio_songs) }
            items(found.songs, key = { "s${it.id}" }) { song ->
                VideoRow(song, viewModel::thumbnail, { start(RadioSeed.Video(song)) }) { Icon(painterResource(R.drawable.ic_smart), null, Modifier.padding(12.dp).size(22.dp), tint = MaterialTheme.colorScheme.primary) }
            }
        }
        if (found.lists.isNotEmpty()) {
            item("lists") { Heading(R.string.youtube_lists) }
            items(found.lists, key = { it.id }) { list -> ListRow(list, viewModel::thumbnail) { focus.clearFocus(); onList(list.id) } }
        }
        if (found.searching) item("searching") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp, 18.dp)) }
    }
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), Modifier.padding(16.dp, 24.dp, 16.dp, 8.dp), style = MaterialTheme.typography.titleMedium)

/** Hazırlanıyor ya da neden olmadı. */
@Composable
private fun RadioProgress(state: RadioState) = Column {
    AnimatedVisibility(state.working != null) {
        var last by remember { mutableStateOf("") }
        state.working?.let { last = it }
        Column(Modifier.padding(16.dp, 14.dp, 16.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.radio_working, last), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    state.problem?.let { problem ->
        Text(
            stringResource(if (problem == RadioProblem.OFFLINE) R.string.radio_offline else R.string.radio_not_found),
            Modifier.padding(16.dp, 14.dp, 16.dp, 0.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun FromSong(song: PlayableSong, enabled: Boolean, onStart: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    // Kartın köşesi 28, boşluk 12: kapağın köşesi 16.
    Row(
        Modifier.padding(16.dp, 18.dp, 16.dp, 0.dp).fillMaxWidth().pressScale(source, 0.98f).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(source, null, enabled, role = Role.Button, onClick = onStart).padding(12.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Cover(song.coverKey, song.coverColor, Modifier.size(72.dp), shape = RoundedCornerShape(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.radio_from_playing), style = MaterialTheme.typography.titleMedium)
            Text(song.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(end = 6.dp).size(48.dp).background(Color.White, CircleShape), Alignment.Center) { Icon(painterResource(R.drawable.ic_smart), null, Modifier.size(24.dp), tint = BrandInk) }
    }
}

/** Zemin ve üst üste binen iki plağın renkleri. */
private val PAIRS = listOf(
    Triple(0xFF7A1F3D, 0xFFFF4D6D, 0xFFFFB04D), Triple(0xFF1E3A5F, 0xFF3FA7FF, 0xFF7DF0C8), Triple(0xFF5A2A12, 0xFFFF7A2F, 0xFFFFD25E), Triple(0xFF23403A, 0xFF35C29A, 0xFFF2E06B),
    Triple(0xFF3C2466, 0xFF8E6BFF, 0xFFFF7DC8), Triple(0xFF4A2C0D, 0xFFE0A126, 0xFFFF6A4D), Triple(0xFF123F4A, 0xFF22B8CF, 0xFFB6F05E), Triple(0xFF571A4B, 0xFFE64DC1, 0xFF7AA8FF),
)

/** Türün düz renkli kartı; köşede iki plak birbirine karışır. */
@Composable
internal fun GenreMix(name: String, index: Int, working: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val (ground, one, two) = PAIRS[index % PAIRS.size]
    Box(
        modifier.height(92.dp).pressScale(source, 0.96f).clip(RoundedCornerShape(26.dp)).drawBehind {
            drawRect(Color(ground))
            // Yazının altına girmesin diye alt köşede.
            val radius = size.height * 0.31f
            val center = Offset(size.width - radius * 1.55f, size.height - radius * 0.62f)
            listOf(one to Offset(-radius * 0.42f, 0f), two to Offset(radius * 0.62f, -radius * 0.22f)).forEach { (color, shift) -> drawCircle(Color(color), radius, center + shift, alpha = 0.85f, blendMode = BlendMode.Screen) }
        }.clickable(source, null, role = Role.Button, onClick = onClick).padding(16.dp, 14.dp),
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium, color = Color.White)
        if (working) LinearProgressIndicator(Modifier.align(Alignment.BottomStart).width(56.dp), Color.White, Color.White.copy(alpha = 0.3f))
    }
}

/** YouTube listesi satırı: resmi video gibi geniştir. */
@Composable
internal fun ListRow(list: CatalogList, load: suspend (String) -> File?, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(16.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    RemoteImage(list.coverUrl, load, Modifier.size(96.dp, 54.dp).clip(RoundedCornerShape(12.dp)))
    Column(Modifier.weight(1f)) {
        Text(list.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(stringResource(R.string.youtube_list), list.subtitle).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Ana ekranda: türler yan yana, sonda hepsi. */
@Composable
fun RadioShelf(onAll: () -> Unit, viewModel: RadioViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val names = stringArrayResource(R.array.radio_genres)
    val searches = stringArrayResource(R.array.radio_genre_searches)
    Column {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item("all") {
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier.size(132.dp, 92.dp).pressScale(source, 0.96f).clip(RoundedCornerShape(26.dp)).background(Color.White).clickable(source, null, role = Role.Button, onClick = onAll).padding(16.dp, 14.dp),
                    Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.radio_any), style = MaterialTheme.typography.titleMedium, color = BrandInk)
                    Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), tint = BrandInk)
                }
            }
            itemsIndexed(names.take(10), key = { i, _ -> i }) { i, name -> GenreMix(name, i, state.working == names[i], Modifier.width(148.dp)) { viewModel.start(RadioSeed.Text(names[i], searches[i])) } }
        }
        RadioProgress(state)
    }
}
