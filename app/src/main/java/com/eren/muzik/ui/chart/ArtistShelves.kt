package com.eren.muzik.ui.chart

import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogRelease
import com.eren.muzik.data.ReleaseKind
import com.eren.muzik.ui.components.pressScale
import java.io.File

/**
 * Sanatçının katalogdaki rafları, sırayla: albümler, tekli ve EP'ler, derleme ve canlılar, benzer
 * sanatçılar. [owned] telefondaki albümlerin adları; kapaklarının köşesine tik konur.
 */
/** Düğmelerin hemen altındaki kart. */
fun LazyListScope.latestRelease(shelf: ArtistShelf?, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    shelf?.releases?.firstOrNull()?.let { latest -> item("latest") { Latest(latest, load, onOpen) } }
}

fun LazyListScope.artistShelves(shelf: ArtistShelf, owned: Set<String>, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    listOf(
        ReleaseKind.ALBUM to R.string.artist_releases, ReleaseKind.SINGLE to R.string.artist_singles, ReleaseKind.COLLECTION to R.string.artist_collections,
    ).forEach { (kind, title) ->
        val releases = shelf.releases.filter { it.kind == kind }
        if (releases.isNotEmpty()) item("raf$kind") { Releases(title, releases, owned, load, onOpen) }
    }
    if (shelf.related.isNotEmpty()) item("related") { Related(shelf.related, load, onOpen) }
}

@Composable
fun ShelfHeading(text: Int) =
    Text(stringResource(text), Modifier.padding(16.dp, 26.dp, 16.dp, 10.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp))

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))

private fun dayText(date: String): String? = try {
    LocalDate.parse(date).format(DAY)
} catch (_: DateTimeParseException) {
    null
}

/** Kart 28, boşluk 12, kapağın köşesi 16. */
@Composable
private fun Latest(release: CatalogRelease, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val card = RoundedCornerShape(28.dp)
    Row(
        Modifier.padding(16.dp, 4.dp, 16.dp, 6.dp).fillMaxWidth().pressScale(source, 0.98f).clip(card).background(Ink.copy(alpha = 0.07f))
            .border(1.dp, Ink.copy(alpha = 0.12f), card).clickable(source, null, role = Role.Button) { onOpen(release.id) }.padding(12.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        RemoteImage(release.coverUrl, load, Modifier.size(100.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(release.date?.let(::dayText) ?: stringResource(R.string.artist_latest), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(release.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.artist_latest), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.padding(end = 6.dp).size(40.dp).background(Ink.copy(alpha = 0.12f), CircleShape), Alignment.Center) {
            Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Releases(title: Int, releases: List<CatalogRelease>, owned: Set<String>, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    ShelfHeading(title)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(releases, key = { it.id }) { release ->
            val source = remember { MutableInteractionSource() }
            Column(Modifier.width(148.dp).pressScale(source).clickable(source, null, role = Role.Button) { onOpen(release.id) }) {
                Box {
                    RemoteImage(release.coverUrl, load, Modifier.size(148.dp).clip(MaterialTheme.shapes.medium))
                    if (TextKey.norm(release.title) in owned) {
                        // Kapağın köşesi 14, tik dairesinin yarıçapı 12: boşluk 7.
                        Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(24.dp).background(Solid, CircleShape), Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_check), stringResource(R.string.in_library), Modifier.size(15.dp), tint = Color.Black)
                        }
                    }
                }
                Text(release.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(release.line(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CatalogRelease.line(): String = listOfNotNull(
    year?.toString(),
    stringResource(
        when (kind) {
            ReleaseKind.ALBUM -> R.string.kind_album
            ReleaseKind.SINGLE -> if (ep) R.string.kind_ep else R.string.kind_single
            ReleaseKind.COLLECTION -> R.string.kind_collection
        },
    ),
).joinToString(" · ")

@Composable
private fun Related(artists: List<CatalogList>, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    ShelfHeading(R.string.artist_related)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(artists, key = { it.id }) { artist ->
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.width(104.dp).pressScale(source, 0.94f).clickable(source, null, role = Role.Button) { onOpen(artist.id) },
                Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
            ) {
                RemoteImage(artist.coverUrl, load, Modifier.size(104.dp).clip(CircleShape))
                Text(artist.title, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Adresteki resim; gelene dek düz zemin. */
@Composable
fun RemoteImage(url: String?, load: suspend (String) -> File?, modifier: Modifier) {
    val file by produceState<File?>(null, url) { value = url?.let { load(it) } }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        file?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
