package com.eren.muzik.ui.song

import com.eren.muzik.ui.theme.Ink
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.QualityLabel
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.LocalSongColor
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.components.SongSheetBody
import com.eren.muzik.ui.player.formatTime

/** Hangi şarkının paneli açık. [playlist] verilirse oradan çıkarılabilir. */
data class SongMenuTarget(val song: SongListItem, val playlist: Long? = null)

class SongMenuActions(
    val queue: () -> Unit,
    val mix: () -> Unit,
    val like: () -> Unit,
    val addToPlaylist: () -> Unit,
    /** Başka sanatçılardaki yorumları. */
    val covers: () -> Unit,
    val remove: () -> Unit,
    val download: () -> Unit,
    val openArtist: () -> Unit,
    val openAlbum: () -> Unit,
    val select: () -> Unit,
    val neverPlay: () -> Unit,
    val edit: () -> Unit,
    /** "Şarkı – Sanatçı" panoya. */
    val copyName: () -> Unit,
    /** Kapağı yoksa null. */
    val keepCover: (() -> Unit)?,
    val delete: () -> Unit,
)

/** Üç noktayla ya da basılı tutunca alttan çıkan şarkı paneli; o şarkının kapağının renginde. */
@Composable
fun SongMenu(target: SongMenuTarget, details: PlayableSong?, downloading: Boolean, actions: SongMenuActions, onDismiss: () -> Unit) {
    val song = target.song
    var facts by remember { mutableStateOf(false) }
    fun closing(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    val online = details?.online ?: song.online
    CompositionLocalProvider(LocalSongColor provides song.coverColor) {
        SongSheet(onDismiss) {
            val label = details?.let { QualityLabel.of(it.codec, it.bitrate, null) }
            SongSheetBody(
                title = song.title,
                subtitle = song.artist ?: stringResource(R.string.unknown_artist),
                note = listOfNotNull(if (online) stringResource(R.string.online) else label?.format, formatTime(song.durationMs)).joinToString(" · "),
                lines = listOfNotNull(
                    SheetLine(R.drawable.ic_queue_add, stringResource(R.string.swipe_queue), onClick = closing(actions.queue)),
                    SheetLine(R.drawable.ic_smart, stringResource(R.string.radio_from_song), onClick = closing(actions.mix)),
                    SheetLine(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist), onClick = closing(actions.addToPlaylist)),
                    SheetLine(R.drawable.ic_search, stringResource(R.string.covers_find), onClick = closing(actions.covers)),
                    if (!online) null
                    else SheetLine(R.drawable.ic_download, stringResource(if (downloading) R.string.song_downloading else R.string.download), !downloading, closing(actions.download)),
                    if (target.playlist == null) null else SheetLine(R.drawable.ic_remove, stringResource(R.string.remove_from_playlist), onClick = closing(actions.remove)),
                    if (if (online) details?.artist == null else details?.artistId == null) null else SheetLine(R.drawable.ic_headphones, stringResource(R.string.open_artist), onClick = closing(actions.openArtist)),
                    if (if (online) details?.artist == null else details?.albumId == null) null else SheetLine(R.drawable.ic_library, stringResource(R.string.open_album), onClick = closing(actions.openAlbum)),
                    SheetLine(R.drawable.ic_check, stringResource(R.string.select_many), onClick = closing(actions.select)),
                    if (details == null) null
                    else SheetLine(R.drawable.ic_close, stringResource(if (details.neverPlay) R.string.allow_play else R.string.never_play), onClick = closing(actions.neverPlay)),
                    if (details == null) null else SheetLine(R.drawable.ic_note, stringResource(R.string.edit_song), onClick = closing(actions.edit)),
                    if (online || details == null || details.missing) null else SheetLine(R.drawable.ic_remove, stringResource(R.string.delete_song), onClick = closing(actions.delete)),
                    SheetLine(R.drawable.ic_copy, stringResource(R.string.copy_name), onClick = closing(actions.copyName)),
                    actions.keepCover?.let { SheetLine(R.drawable.ic_image, stringResource(R.string.keep_cover), onClick = closing(it)) },
                    SheetLine(R.drawable.ic_quality, stringResource(R.string.song_facts)) { facts = !facts },
                ),
                facts = details?.let { factsOf(it, label?.format) }.orEmpty(),
                factsOpen = facts,
                // Panelin köşesi 32, çevresindeki boşluk 20: iç köşe 12.
                cover = { Cover(song.coverKey, song.coverColor, it, large = true, shape = RoundedCornerShape(12.dp)) },
                action = { LikeButton(song.id, details?.liked ?: song.liked, Ink, actions.like) },
            )
        }
    }
}

@Composable
private fun factsOf(song: PlayableSong, format: String?): List<Pair<String, String>> {
    val locale = LocalLocale.current.platformLocale
    val days = DateTimeFormatter.ofPattern("d MMMM yyyy", locale)
    fun day(at: Long) = days.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
    return listOfNotNull(
        song.album?.let { stringResource(R.string.quality_album) to it },
        format?.let { stringResource(R.string.fact_format) to it },
        song.bitrate?.takeIf { it > 0 }?.let { stringResource(R.string.quality_bitrate) to stringResource(R.string.kbps, (it + 500) / 1000) },
        song.sizeBytes.takeIf { it > 0 }?.let { stringResource(R.string.quality_size) to stringResource(R.string.megabytes, String.format(locale, "%.1f", it / 1_000_000.0)) },
        song.folder.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.quality_folder) to it },
        stringResource(R.string.fact_played) to stringResource(R.string.fact_times, song.playCount),
        song.lastPlayedAt?.let { stringResource(R.string.fact_last) to day(it) },
        song.addedAt.takeIf { it > 0 }?.let { stringResource(R.string.fact_added) to day(it) },
    )
}
