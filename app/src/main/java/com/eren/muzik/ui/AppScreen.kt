package com.eren.muzik.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.ProblemKind
import com.eren.muzik.ui.downloads.DownloadsScreen
import com.eren.muzik.ui.home.HomeScreen
import com.eren.muzik.ui.library.LibraryScreen
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.player.FullPlayer
import com.eren.muzik.ui.player.MiniPlayer
import com.eren.muzik.ui.player.PlayerActions
import com.eren.muzik.ui.player.PlayerViewModel
import com.eren.muzik.ui.player.QueueSheet
import com.eren.muzik.ui.player.dragsPlayer
import com.eren.muzik.ui.player.rememberPlayerSheetState
import com.eren.muzik.ui.search.SearchScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME(R.string.tab_home, R.drawable.ic_home),
    SEARCH(R.string.tab_search, R.drawable.ic_search),
    LIBRARY(R.string.tab_library, R.drawable.ic_library),
    DOWNLOADS(R.string.tab_downloads, R.drawable.ic_download),
}

/** Listelerin yapabildikleri; ekranlar oynatıcıyı tanımaz. */
class SongActions(
    val currentId: Long?,
    val play: (List<SongListItem>, SongListItem, PlayContext) -> Unit,
    val shuffle: (List<SongListItem>, PlayContext) -> Unit,
    val addToQueue: (SongListItem) -> Unit,
)

@Composable
fun AppScreen(onOpenEngineTest: () -> Unit) {
    val player: PlayerViewModel = viewModel()
    val library: LibraryViewModel = viewModel()
    val connection = player.connection
    val now by player.now.collectAsStateWithLifecycle()
    val contextType by player.contextType.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.LIBRARY) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(connection.positionMs) }
    val sheet = rememberPlayerSheetState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Konum yalnız ekran görünürken sorulur.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(now.song?.id, now.isPlaying) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                position = connection.positionMs
                delay(if (now.isPlaying) 250 else 1_000)
            } while (true)
        }
    }
    UndoMessage(player, snackbar)
    ProblemMessage(player, snackbar)
    PredictiveBackHandler(sheet.expanded) { events ->
        try {
            events.collect { sheet.followBack(it.progress) }
            sheet.collapse()
        } catch (e: CancellationException) {
            sheet.expand()
            throw e
        }
    }

    val added = stringResource(R.string.added_to_queue)
    val songs = SongActions(
        currentId = now.song?.id,
        play = { list, song, from -> connection.play(list.map { it.id }, song.id, from) },
        shuffle = { list, from -> connection.shuffleAll(list.map { it.id }, from) },
        addToQueue = { song ->
            connection.addToQueue(song.id)
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(added)
            }
        },
    )
    val listName = stringResource(contextName(contextType))

    Surface(Modifier.fillMaxSize().onSizeChanged { sheet.heightPx.floatValue = it.height.toFloat().coerceAtLeast(1f) }) {
        Box {
            Column {
                // Ana ekranın renkli zemini durum çubuğunun altına da uzanır; ötekiler altından başlar.
                val top = if (tab == Tab.HOME) Modifier else Modifier.statusBarsPadding()
                Box(Modifier.weight(1f).fillMaxWidth().then(top)) {
                    when (tab) {
                        Tab.HOME -> HomeScreen(now, { position }, songs, onOpen = sheet::expand, onToggle = connection::togglePlay)
                        Tab.SEARCH -> SearchScreen(library, songs)
                        Tab.LIBRARY -> LibraryScreen(library, songs)
                        Tab.DOWNLOADS -> DownloadsScreen(library, onOpenEngineTest)
                    }
                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) { data ->
                        Snackbar(data, actionColor = MaterialTheme.colorScheme.inversePrimary)
                    }
                }
                now.song?.let { song ->
                    MiniPlayer(
                        song, now, { position }, sheet::expand, connection::togglePlay, connection::next,
                        Modifier.dragsPlayer(sheet),
                    )
                }
                NavigationRow(tab) { tab = it }
            }
            val song = now.song
            // Kapalıyken çizilmez; parmak kaldırmaya başlayınca alttan gelir.
            if (song != null && (sheet.progress > 0f || sheet.expanded)) {
                FullPlayer(
                    song, now, listName, position,
                    PlayerActions(
                        toggle = connection::togglePlay,
                        next = connection::next,
                        previous = connection::previous,
                        seek = { position = it; connection.seekTo(it) },
                        like = player::toggleLiked,
                        shuffle = connection::toggleShuffle,
                        repeat = connection::cycleRepeat,
                        openQueue = { queueOpen = true },
                        collapse = sheet::collapse,
                    ),
                    Modifier.graphicsLayer { translationY = (1f - sheet.progress) * size.height },
                    dragHandle = Modifier.dragsPlayer(sheet),
                )
            }
        }
    }
    if (queueOpen) {
        val queue by player.queue.collectAsStateWithLifecycle()
        QueueSheet(
            queue.current, queue.upcoming, listName, connection::jumpTo, connection::removeFromQueue,
            onDismiss = { queueOpen = false },
        )
    }
}

/** Başka listeye geçince 5 saniye "Geri al" [Q35]. */
@Composable
private fun UndoMessage(player: PlayerViewModel, snackbar: SnackbarHostState) {
    val undo by player.connection.undo.collectAsStateWithLifecycle()
    val message = stringResource(R.string.queue_replaced)
    val action = stringResource(R.string.undo)
    LaunchedEffect(undo) {
        if (undo == null) return@LaunchedEffect
        launch {
            delay(5_000)
            player.connection.dismissUndo()
        }
        val result = snackbar.showSnackbar(message, action, duration = SnackbarDuration.Indefinite)
        if (result == SnackbarResult.ActionPerformed) player.connection.undoListChange()
    }
}

/** Çalınamayan şarkı sessizce atlanmaz, nedeni söylenir. */
@Composable
private fun ProblemMessage(player: PlayerViewModel, snackbar: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(Unit) {
        player.connection.problems.collectLatest { problem ->
            val text = when (problem.kind) {
                ProblemKind.MISSING -> R.string.problem_missing
                ProblemKind.UNSUPPORTED -> R.string.problem_unsupported
                ProblemKind.BROKEN -> R.string.problem_broken
            }
            snackbar.showSnackbar(resources.getString(text, problem.title), duration = SnackbarDuration.Long)
        }
    }
}

@Composable
private fun NavigationRow(selected: Tab, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.background(colors.background).navigationBarsPadding()) {
        Tab.entries.forEach { tab ->
            Box(
                Modifier
                    .weight(1f)
                    .selectable(tab == selected, role = Role.Tab) { onSelect(tab) }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(tab.icon),
                    stringResource(tab.label),
                    tint = if (tab == selected) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@StringRes
private fun contextName(type: String?): Int = when (type) {
    "search" -> R.string.context_search
    "recent" -> R.string.context_recent
    "played" -> R.string.context_played
    "forgotten" -> R.string.context_forgotten
    else -> R.string.context_all
}
