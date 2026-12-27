package com.eren.muzik.ui.radio

import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.ui.components.LocalSnow
import com.eren.muzik.ui.components.snowyCard
import kotlinx.coroutines.flow.map
import com.eren.muzik.radio.GenreTaste
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOf
import com.eren.muzik.core.TextKey
import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.MixCard
import com.eren.muzik.radio.PastMix
import com.eren.muzik.radio.GenreColors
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

    /** Sana göre sıralanmış türler; ilk hesap bir anda biter, o zamana dek raf çizilmez ki yer değiştirmesin. */
    val taste: StateFlow<GenreTaste?> = container.genres
    init { viewModelScope.launch { container.weighGenres() } }

    fun start(seed: RadioSeed) = container.radio.start(seed)
    fun forgetProblem() = container.radio.forgetProblem()
    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)
    val past: StateFlow<List<PastMix>> = container.settings.pastMixes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun song(id: Long) = container.libraryRepo.song(id)
    fun faceOf(artist: String) = container.libraryRepo.songs(artist).map { songs -> songs.firstOrNull { it.artist == artist && it.coverKey != null } }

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
    val taste by viewModel.taste.collectAsStateWithLifecycle()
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
            item("past") { PastMixes({ Heading(it) }, viewModel) }
            item("genres") { Heading(R.string.radio_genres_title) }
            items(taste?.order.orEmpty().chunked(2), key = { it.first() }) { row ->
                Row(Modifier.padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) {
                    row.forEach { i -> GenreMix(names[i], i, state.working == names[i], Modifier.weight(1f).height(128.dp)) { start(RadioSeed.Text(names[i], searches[i])) } }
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

/** Türün mix kapağı. */
@Composable
internal fun GenreMix(name: String, index: Int, working: Boolean, modifier: Modifier, onClick: () -> Unit) = MixCard(name, null, index, modifier, working, onClick = onClick)

private val CardSize = Modifier.size(158.dp, 184.dp)

/** Son yapılan mixler; şarkıdan yapılanın plağında o şarkının kapağı. Hiç yoksa yer kaplamaz. */
@Composable
fun PastMixes(heading: @Composable (Int) -> Unit, viewModel: RadioViewModel = viewModel()) {
    val past by viewModel.past.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (past.isEmpty()) return
    Column {
        heading(R.string.mix_past)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(past, key = { "${it.songId}${it.name}" }) { mix -> PastCard(mix, state.working == mix.name, viewModel) } }
    }
}

@Composable
private fun PastCard(mix: PastMix, working: Boolean, viewModel: RadioViewModel) {
    val song by remember(mix.songId) { mix.songId?.let(viewModel::song) ?: flowOf(null) }.collectAsStateWithLifecycle(null)
    MixCard(mix.name, song?.artist, mixIndex(mix.name), CardSize, working, song?.let { found -> { place -> Cover(found.coverKey, found.coverColor, place, shape = CircleShape, crop = true) } }) {
        viewModel.start(if (mix.songId != null && song == null) RadioSeed.Text(mix.name) else mix.seed)
    }
}

/** Arama kutusu boşken: türlerin mixleri yan yana. */
@Composable
fun GenreMixes(viewModel: RadioViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val taste by viewModel.taste.collectAsStateWithLifecycle()
    val names = stringArrayResource(R.array.radio_genres)
    val searches = stringArrayResource(R.array.radio_genre_searches)
    Column {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(taste?.order.orEmpty(), key = { it }) { i -> GenreMix(names[i], i, state.working == names[i], CardSize) { viewModel.start(RadioSeed.Text(names[i], searches[i])) } }
        }
        RadioProgress(state)
    }
}

/** Arama sonuçlarında: bulunan şarkıdan, bulunan sanatçılardan ve yazılan sözün kendisinden mix. */
@Composable
fun FoundMixes(query: String, best: YouTubeVideo?, artists: List<CatalogList>, onStart: () -> Unit, viewModel: RadioViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    fun start(seed: RadioSeed) {
        onStart()
        viewModel.start(seed)
    }
    Column {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (best != null) item("best") {
                MixCard(best.title, stringResource(R.string.mix_like), mixIndex(best.title), CardSize, state.working == best.title, { place -> RemoteImage(best.thumbnail, viewModel::thumbnail, place) }) { start(RadioSeed.Video(best)) }
            }
            items(artists.take(3), key = { "a${it.id}" }) { artist ->
                MixCard(stringResource(R.string.mix_for, artist.title), stringResource(R.string.mix_endless), mixIndex(artist.title), CardSize, state.working == artist.title, { place -> RemoteImage(artist.coverUrl, viewModel::thumbnail, place) }) { start(RadioSeed.Text(artist.title)) }
            }
            if (artists.none { TextKey.norm(it.title) == TextKey.norm(query) }) item("text") {
                MixCard(query, stringResource(R.string.mix_endless), mixIndex(query), CardSize, state.working == query) { start(RadioSeed.Text(query)) }
            }
        }
        RadioProgress(state)
    }
}

/** Sanatçı sayfasında, boydan boya. */
@Composable
fun ArtistMix(name: String, picture: (@Composable (Modifier) -> Unit)?, viewModel: RadioViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        MixCard(stringResource(R.string.mix_for, name), stringResource(R.string.mix_endless), mixIndex(name), Modifier.padding(16.dp, 18.dp, 16.dp, 0.dp).fillMaxWidth().height(116.dp), state.working == name, picture) { viewModel.start(RadioSeed.Text(name)) }
        RadioProgress(state)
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
/** Sevdiğin sanatçının mix'i; içinde kendi kapağı. */
@Composable
private fun ArtistMixCard(name: String, working: Boolean, viewModel: RadioViewModel, onClick: () -> Unit) {
    val face by remember(name) { viewModel.faceOf(name) }.collectAsStateWithLifecycle(null)
    MixCard(name, null, mixIndex(name), CardSize, working, face?.let { song -> { place -> Cover(song.coverKey, song.coverColor, place, shape = CircleShape, crop = true) } }, onClick)
}

@Composable
fun RadioShelf(onAll: () -> Unit, viewModel: RadioViewModel = viewModel()) {
    val snow = LocalSnow.current
    val winter = stringArrayResource(R.array.radio_winter)
    val winterSearches = stringArrayResource(R.array.radio_winter_searches)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val taste by viewModel.taste.collectAsStateWithLifecycle()
    val names = stringArrayResource(R.array.radio_genres)
    val searches = stringArrayResource(R.array.radio_genre_searches)
    Column {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item("all") {
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier.size(124.dp, 184.dp).pressScale(source, 0.96f).snowyCard("şarkı seç", 26.dp, 9.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).clickable(source, null, role = Role.Button, onClick = onAll).padding(16.dp, 14.dp),
                    Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.radio_any), style = MaterialTheme.typography.titleMedium, color = BrandInk)
                    Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), tint = BrandInk)
                }
            }
            // Yılbaşında kırmızı ve yeşil iki kart önde.
            if (snow?.shows(WinterItem.MIXES) == true) itemsIndexed(winter, key = { i, _ -> "yılbaşı$i" }) { i, name -> MixCard(name, null, 9 + i, CardSize, state.working == name) { viewModel.start(RadioSeed.Text(name, winterSearches[i])) } }
            // Önce sevdiğin sanatçılar, arada sana en yakın türler.
            val cards = taste?.let { own -> own.order.take(9).flatMapIndexed { i, genre -> listOfNotNull(own.artists.getOrNull(i)?.takeIf { i < 4 }, genre) } }.orEmpty()
            items(cards, key = { it }) { card ->
                if (card is String) ArtistMixCard(card, state.working == card, viewModel) { viewModel.start(RadioSeed.Text(card)) }
                else (card as Int).let { i -> GenreMix(names[i], i, state.working == names[i], CardSize) { viewModel.start(RadioSeed.Text(names[i], searches[i])) } }
            }
        }
        RadioProgress(state)
    }
}
