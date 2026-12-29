package com.eren.muzik.ui.search

import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.radio.PastMixes
import com.eren.muzik.ui.radio.GenreMixes
import com.eren.muzik.ui.components.MeshColors
import com.eren.muzik.ui.theme.Harmony
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.CatalogList
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.theme.LyricStyle
import com.eren.muzik.ui.youtube.Thumbnail
import com.eren.muzik.youtube.YouTubeVideo
import java.io.File

/** Kutu boşken: son aramalar, herkesin dinledikleri ve renkli türler. */
internal fun LazyListScope.discoverPage(
    discover: Discover,
    recent: List<String>,
    load: suspend (String) -> File?,
    onSearch: (String) -> Unit,
    onForget: () -> Unit,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onList: (String) -> Unit,
) {
    if (recent.isNotEmpty()) {
        item("recent") {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.recent_searches), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
                TextButton(onForget) { Text(stringResource(R.string.forget_searches)) }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(recent, key = { it }) { text ->
                    Text(
                        text,
                        Modifier.animateItem().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(role = Role.Button) { onSearch(text) }.padding(16.dp, 11.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
    if (discover.trending.isNotEmpty()) {
        item("trending") {
            SearchHeading(R.string.trending)
            LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(discover.trending, key = { _, song -> song.id }) { i, song ->
                    TrendingTile(i + 1, song, load) { onPlay(discover.trending, song) }
                }
            }
        }
    }
    item("mixes") {
        PastMixes({ SearchHeading(it) })
        SearchHeading(R.string.mix_shelf)
        GenreMixes()
    }
    if (discover.genres.isNotEmpty()) {
        item("genres") { SearchHeading(R.string.browse) }
        items(discover.genres.chunked(2), key = { row -> row.first().id }) { row ->
            Row(Modifier.padding(16.dp, 6.dp), Arrangement.spacedBy(12.dp)) {
                row.forEach { genre -> GenreTile(genre, load, Modifier.weight(1f)) { onList(genre.id) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    item("hint") {
        Text(
            stringResource(R.string.search_online_hint), Modifier.padding(16.dp, 18.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SearchHeading(@StringRes text: Int) =
    Text(stringResource(text), Modifier.padding(16.dp, 22.dp, 16.dp, 10.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))

/** Kapağın köşesinden taşan iri sıra numarası. */
@Composable
private fun TrendingTile(rank: Int, song: YouTubeVideo, load: suspend (String) -> File?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.width(136.dp).pressScale(source, 0.96f).clickable(source, null, role = Role.Button, onClick = onClick)) {
        Box(Modifier.padding(bottom = 10.dp)) {
            Thumbnail(song, load, Modifier.fillMaxWidth().snowyCard(song.title, 10.dp, 6.dp))
            Text(
                "$rank",
                Modifier.align(Alignment.BottomStart).offset(x = 6.dp, y = 14.dp),
                style = LyricStyle.copy(fontSize = 52.sp, lineHeight = 52.sp, shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 18f)),
                color = Ink,
            )
        }
        Text(song.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            song.channel.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Zemini kendi resminin renginde, düz; köşeden eğik resim çıkar. */
@Composable
private fun GenreTile(genre: CatalogList, load: suspend (String) -> File?, modifier: Modifier, onClick: () -> Unit) {
    val title = GENRES[genre.id.substringAfterLast('-')] ?: return
    val source = remember { MutableInteractionSource() }
    val file by produceState<File?>(null, genre.coverUrl) { value = genre.coverUrl?.let { load(it) } }
    val plain = MaterialTheme.colorScheme.surfaceContainerHighest
    val color by produceState(plain, file) { value = file?.let { picture -> withContext(Dispatchers.IO) { flatColor(picture) } }?.let(::Color) ?: plain }
    Box(
        modifier
            .height(104.dp)
            .snowyCard(title, 20.dp, 7.dp)
            .pressScale(source, 0.96f)
            .clip(MaterialTheme.shapes.large)
            .background(color)
            .clickable(source, null, role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.align(Alignment.BottomEnd).offset(18.dp, 14.dp).rotate(18f).shadow(10.dp, MaterialTheme.shapes.small).clip(MaterialTheme.shapes.small).size(74.dp).background(Color.Black.copy(alpha = 0.18f))) {
            file?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Text(
            stringResource(title), Modifier.padding(14.dp),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp), color = Ink,
        )
    }
}

/** Resmin canlı rengi, beyaz yazı okunacak koyulukta. */
private fun flatColor(file: File): Int? = MeshColors.read(file, 4)?.maxBy { Harmony.split(it)[1] }?.let(ReadableColor::background)

private val GENRES = mapOf(
    "132" to R.string.genre_pop,
    "116" to R.string.genre_rap,
    "152" to R.string.genre_rock,
    "106" to R.string.genre_electro,
    "165" to R.string.genre_rnb,
    "85" to R.string.genre_alternative,
    "113" to R.string.genre_dance,
    "129" to R.string.genre_jazz,
    "98" to R.string.genre_classical,
    "464" to R.string.genre_metal,
    "169" to R.string.genre_soul,
    "173" to R.string.genre_film,
)

/** Listenin adı bizde Türkçe karşılığı olan bir türse o. */
@StringRes
internal fun genreTitle(listId: String): Int? = if ("chart-" in listId) GENRES[listId.substringAfterLast('-')] else null
