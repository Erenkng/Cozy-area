package com.eren.muzik.ui

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.EnterTransition
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.player.PlayerConnection
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.ui.player.QueueBody
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.LargeLook
import com.eren.muzik.ui.tablet.rememberOpening
import com.eren.muzik.ui.tablet.looks.LargeScreen
import com.eren.muzik.ui.tablet.looks.LookQuestion
import com.eren.muzik.ui.tablet.looks.LooksScreen
import com.eren.muzik.ui.tablet.looks.LookParts
import com.eren.muzik.ui.tablet.looks.PageStrip
import com.eren.muzik.ui.tablet.looks.bottomSpace
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableStateMapOf
import com.eren.muzik.ui.care.AlbumTidyScreen
import com.eren.muzik.ui.transfer.SpotifyScreen
import com.eren.muzik.core.songAsText
import android.content.ClipboardManager
import android.content.ClipData
import com.eren.muzik.ui.mix.MixEditScreen
import com.eren.muzik.ui.deck.DeckScreen
import com.eren.muzik.ui.sound.BassScreen
import com.eren.muzik.ui.map.MapScreen
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import com.eren.muzik.ui.dj.DjSheet
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import com.eren.muzik.share.WifiDirectLink
import com.eren.muzik.share.ShareProblem
import com.eren.muzik.ui.friends.rememberFriendLight
import com.eren.muzik.ui.friends.ProfileScreen
import com.eren.muzik.ui.friends.FriendsViewModel
import com.eren.muzik.ui.friends.CameraLight
import com.eren.muzik.ui.chart.CoversScreen
import com.eren.muzik.ui.sound.HearingScreen
import com.eren.muzik.ui.sound.RoomScreen
import com.eren.muzik.ui.sound.SceneSheet
import com.eren.muzik.ui.wallpaper.WallScreen
import androidx.compose.animation.scaleIn
import com.eren.muzik.ui.share.TogetherScreen
import com.eren.muzik.ui.share.TogetherPill
import com.eren.muzik.share.ShareStep
import com.eren.muzik.quick.QuickAsk
import com.eren.muzik.ui.dj.DjDeck
import com.eren.muzik.ui.tablet.LocalTabletShape
import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.catalog.Places
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.produceState
import com.eren.muzik.data.NewYear
import com.eren.muzik.ui.home.NewYearShow
import com.eren.muzik.ui.components.rememberSnowStop
import com.eren.muzik.ui.components.LocalFireworks
import com.eren.muzik.ui.components.FireworksLayer
import com.eren.muzik.ui.components.Fireworks
import com.eren.muzik.ui.components.stirs
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.snapshotFlow
import com.eren.muzik.ui.components.FairyLights
import com.eren.muzik.ui.player.MiniMargin
import com.eren.muzik.ui.dj.djGlow
import com.eren.muzik.ui.components.snowy
import com.eren.muzik.ui.components.rememberSnow
import com.eren.muzik.ui.components.Snowfall
import com.eren.muzik.ui.components.LocalSnow
import com.eren.muzik.ui.components.LocalMaking
import com.eren.muzik.ui.settings.SettingsPart
import com.eren.muzik.ui.radio.RadioScreen
import com.eren.muzik.radio.RadioProblem
import com.eren.muzik.radio.Radio
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.rememberMixingLook
import com.eren.muzik.ui.player.rememberBeatFlow
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.components.rememberBackdrop
import com.eren.muzik.ui.components.feeds
import com.eren.muzik.ui.components.Backdrop
import com.eren.muzik.ui.song.HeldSong
import com.eren.muzik.ui.song.Held
import com.eren.muzik.ui.home.QuickActions
import com.eren.muzik.ui.components.sinks
import com.eren.muzik.ui.components.glass
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.LocalDepth
import com.eren.muzik.ui.components.Depth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Rect
import androidx.compose.material3.SnackbarData
import com.eren.muzik.ui.components.MeltTop
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.movableContentOf
import com.eren.muzik.player.SleepPlan
import androidx.compose.foundation.layout.height
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.components.LocalFold
import com.eren.muzik.ui.components.Fold
import com.eren.muzik.ui.dj.DjScreen
import com.eren.muzik.player.DJ
import com.eren.muzik.ui.sources.SourcesScreen
import com.eren.muzik.ui.settings.SettingsPartScreen
import com.eren.muzik.ui.sound.SoundScreen
import com.eren.muzik.ui.care.TwinsScreen
import com.eren.muzik.ui.care.EditSongSheet
import com.eren.muzik.ui.care.CareViewModel
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.IntentSenderRequest
import android.app.Activity
import androidx.compose.animation.core.tween
import com.eren.muzik.ui.theme.Brand
import com.eren.muzik.ui.share.discColors
import com.eren.muzik.ui.share.meetingWave
import com.eren.muzik.ui.share.MeetingScreen
import com.eren.muzik.ui.share.ShareScreen
import com.eren.muzik.ui.share.ShareViewModel
import com.eren.muzik.ui.cover.CoverStudio
import com.eren.muzik.ui.components.rememberCoverShade
import com.eren.muzik.ui.tablet.rememberTabletShape
import com.eren.muzik.ui.tablet.TabletShape
import com.eren.muzik.data.PlayableSong
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.fadeOut
import com.eren.muzik.ui.transfer.TransferScreen
import com.eren.muzik.transfer.TransferLink
import com.eren.muzik.translate.DeepLProblem
import com.eren.muzik.ui.settings.DeepLScreen
import com.eren.muzik.ui.theme.SongAccent
import com.eren.muzik.ui.home.HomeViewModel
import com.eren.muzik.ui.home.MixScreen
import com.eren.muzik.ui.home.SummaryScreen
import com.eren.muzik.ui.song.SongMenu
import com.eren.muzik.ui.song.SongMenuActions
import com.eren.muzik.ui.song.SongMenuTarget
import com.eren.muzik.ui.youtube.VideoSwipe
import com.eren.muzik.ui.components.LocalSongColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.player.MiniCoverSize
import com.eren.muzik.ui.player.MiniHeight
import com.eren.muzik.ui.player.rememberMeshColors
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.ui.player.PhoneLook
import com.eren.muzik.ui.tablet.looks.PhonePlayer
import com.eren.muzik.ui.tablet.looks.PhoneLooksScreen
import com.eren.muzik.ui.tablet.Opening
import com.eren.muzik.R
import com.eren.muzik.dj.DjSignal
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.EnqueueResult
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.ProblemKind
import com.eren.muzik.ui.collection.AddToPlaylistSheet
import com.eren.muzik.ui.collection.ArtistScreen
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionScreen
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.chart.ChartScreen
import com.eren.muzik.ui.components.Flight
import com.eren.muzik.ui.components.FlyingCover
import com.eren.muzik.ui.components.Selection
import com.eren.muzik.ui.components.SelectionBar
import com.eren.muzik.ui.enginetest.EngineTestScreen
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.home.HomeScreen
import com.eren.muzik.ui.library.LibraryScreen
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.FullPlayer
import com.eren.muzik.ui.player.LyricsActions
import com.eren.muzik.ui.player.MiniCoverLeft
import com.eren.muzik.ui.player.MiniPlayer
import com.eren.muzik.ui.player.PlayerActions
import com.eren.muzik.ui.player.PlayerViewModel
import com.eren.muzik.ui.player.PastList
import com.eren.muzik.ui.player.QueueSheet
import com.eren.muzik.ui.player.SleepSheet
import com.eren.muzik.ui.player.dragsPlayer
import com.eren.muzik.ui.player.rememberPlayerSheetState
import com.eren.muzik.ui.player.rememberSleepMinutes
import com.eren.muzik.ui.search.SearchScreen
import com.eren.muzik.ui.settings.ApiKeyScreen
import com.eren.muzik.ui.settings.SettingsScreen
import com.eren.muzik.ui.youtube.PlaylistImportScreen
import com.eren.muzik.ui.youtube.VideoSheet
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.youtube.LinkParser
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Alt sayfada açık video; [video] yoksa ayrıntısı getirilir. */
private class OpenVideo(val id: String, val video: YouTubeVideo?, val playlistId: String?)

/** Listelerin yapabildikleri; ekranlar oynatıcıyı tanımaz. */
class SongActions(
    val currentId: Long?,
    val isPlaying: Boolean,
    val selection: Selection,
    val play: (List<SongListItem>, SongListItem, PlayContext) -> Unit,
    val playInOrder: (List<SongListItem>, PlayContext) -> Unit,
    val shuffle: (List<SongListItem>, PlayContext) -> Unit,
    val queueAll: (List<SongListItem>) -> Unit,
    /** Şarkı paneli; ikinci değer şarkının açıldığı çalma listesi. */
    val openMenu: (SongListItem, Long?) -> Unit,
    /** Basılı tutunca; son değer satırın ekrandaki yeri. Bilinmiyorsa panel açılır. */
    val hold: (SongListItem, Long?, Rect?) -> Unit,
    val like: (SongListItem) -> Unit,
    /** Çevrimiçi olanları indirir. */
    val download: (List<SongListItem>) -> Unit,
    /** İnmekte olanların çevrimiçi anahtarları. */
    val pending: Set<String>,
    /** Satırlar sağa sola çekilebilir mi? */
    val swipe: Boolean,
    /** İkinci değer kapağın ekrandaki yeri; oradan mini oynatıcıya uçar. */
    val addToQueue: (SongListItem, Offset?) -> Unit,
)

/** Uygulama bu çalışmasında ekranı en az bir kez açtı mı? */
private var opened = false

/** [sharedText] başka uygulamanın paylaştığı metin. */
@Composable
fun AppScreen(
    sharedText: String?,
    onSharedTextRead: () -> Unit,
    onWelcome: () -> Unit,
    onNews: () -> Unit,
) {
    val player: PlayerViewModel = viewModel()
    val library: LibraryViewModel = viewModel()
    val collections: CollectionViewModel = viewModel()
    val youTube: YouTubeViewModel = viewModel()
    val home: HomeViewModel = viewModel()
    val share: ShareViewModel = viewModel()
    val care: CareViewModel = viewModel()
    val allMeeting by share.meeting.state.collectAsStateWithLifecycle()
    // Birlikte dinlemenin kendi sayfası var; buluşma ekranı çekilir.
    val listening = allMeeting?.step is ShareStep.Listening
    // Arkadaşla buluşurken ekran kapanmaz; kameranın ışığı yeter. Olmazsa nedeni yine o ekranda yazar.
    val quiet = allMeeting?.quiet == true && allMeeting?.step !is ShareStep.Failed
    val meeting = allMeeting.takeIf { !listening && !quiet }
    val together by share.together.state.collectAsStateWithLifecycle()
    val quickAsk by share.quickAsk.collectAsStateWithLifecycle()
    val connection = player.connection
    val now by player.now.collectAsStateWithLifecycle()
    val playContext by player.playContext.collectAsStateWithLifecycle()
    val contextTitle by player.contextTitle.collectAsStateWithLifecycle()
    val sleepPlan by player.sleepTimer.plan.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    if (tab !in Tab.shown) tab = Tab.HOME
    val lyrics by player.lyrics.collectAsStateWithLifecycle()
    val translation by player.translation.collectAsStateWithLifecycle()
    val beatPercent by player.beatPercent.collectAsStateWithLifecycle()
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    /** Büyük ekranda yayılan oynatıcının ([lyricsOpen]) öteki yarısında duran. */
    var stageView by rememberSaveable { mutableStateOf(StageView.LYRICS) }
    var sleepOpen by rememberSaveable { mutableStateOf(false) }
    var sceneOpen by rememberSaveable { mutableStateOf(false) }
    /** Kapağı düzenlenen çalma listesi. */
    var studio by rememberSaveable { mutableStateOf<Long?>(null) }
    var djOpen by rememberSaveable { mutableStateOf(false) }
    // Sekmenin üstüne açılan sayfalar, en üstteki sonda; metin olarak ki ekran yeniden kurulunca kaybolmasın.
    // Her sekme kendi sayfalarını tutar: başka sekmeye gidip dönünce açık sayfa yerindedir.
    val stacks = rememberSaveable(saver = PageStacks.Saver) { PageStacks() }
    // Uygulama hep Ana'da açılır; Android arkada kapatıp eski yerini geri verse de. Ekran dönünce yer değişmez.
    if (!opened) {
        opened = true
        tab = Tab.HOME
        stacks[Tab.HOME] = emptyList()
    }
    val pages = stacks[tab]
    val tablet = rememberTabletShape()
    /** Sağdaki sayfa, soldaki kökün içinden açıldı. */
    val keptSide = remember { mutableStateMapOf<Tab, Boolean>() }
    var behindTouched by remember { mutableStateOf(false) }
    var pairs by remember { mutableStateOf(false) }
    var showsPages by remember { mutableStateOf({}) }
    fun open(page: Page) {
        // Büyük ekranda sözler sayfanın üstündedir; açılan sayfa arkasında kalmasın.
        if (tablet != null) lyricsOpen = false
        showsPages()
        // Zaten açıksa ona dönülür; aynı sayfa iki kez yığılmaz.
        val name = page.save()
        var before = stacks[tab]
        // Yan yana sayfalarda soldakine dokunulduysa sağdaki onun yerine gelenle değişir.
        if (behindTouched && pairs) {
            if (before.isEmpty()) keptSide[tab] = true
            else before = before.dropLast(1)
        } else if (before.isEmpty()) keptSide.remove(tab)
        stacks[tab] = if (name in before) before.take(before.indexOf(name) + 1) else before + name
    }
    fun goBack() {
        stacks[tab] = stacks[tab].dropLast(1)
    }
    var openVideo by remember { mutableStateOf<OpenVideo?>(null) }
    val selection = remember { Selection() }
    var addingToPlaylist by remember { mutableStateOf<List<Long>?>(null) }
    var position by remember { mutableLongStateOf(connection.positionMs) }
    val sheet = rememberPlayerSheetState()
    val haptics = rememberHaptics()
    val chosenLook by library.largeLook.collectAsStateWithLifecycle()
    val fromCover by library.coverTint.collectAsStateWithLifecycle()
    val tint = now.song?.coverColor.takeIf { fromCover }
    LaunchedEffect(tint, Skin.theme, Skin.wall) { Skin.tint(tint, if (Motion.enabled) 7 else 1) }
    val look = chosenLook ?: LargeLook.USUAL
    // Çok basık ekranda (yan çevrilmiş ya da bölünmüş) yalnız ilk tasarım sığar.
    val roomy = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= 600.dp
    val phoneLook = library.phoneLook.collectAsStateWithLifecycle().value.takeIf { roomy && tablet == null } ?: PhoneLook.USUAL
    val showLyricLine by library.lyricLine.collectAsStateWithLifecycle()
    val fold = remember { Fold() }
    val density = LocalDensity.current
    val screen = with(density) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    /** Büyük ekranda oynatıcı açık. */
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val opening = rememberOpening(tablet) { sheet.progress > 0.5f }
    // Yan yana sayfalar: iki sayfa bir arada durur; masada tek.
    val strip = if (tablet != null && tablet != TabletShape.TABLETOP && look == LargeLook.PAGES) PageStrip(screen.width, now.song != null) else null
    var wasTablet by remember { mutableStateOf(tablet != null) }
    LaunchedEffect(tablet) {
        val halves = tablet == TabletShape.BOOK || tablet == TabletShape.WIDE && screen.width >= 1000.dp
        if (!halves) fold.side = null else if (fold.side == null) fold.side = Fold.Side.LEFT
        fold.tabletop = tablet == TabletShape.TABLETOP
        if (tablet != null) {
            // Telefonda açık olan oynatıcı burada da açık gelir; sözleri de.
            if (!wasTablet && opening.full && now.song != null) playerOpen = true
            sheet.collapse()
        }
        // Sözlere bakarken kapatılan katlanabilirde oynatıcı dış ekranda sürer.
        else if (wasTablet && (lyricsOpen || playerOpen) && now.song != null) {
            sheet.expand()
            // Sıraya ya da kapağa bakılıyorduysa dış ekranda kapak görünür.
            lyricsOpen = lyricsOpen && stageView == StageView.LYRICS
        }
        if (tablet == null) playerOpen = false
        wasTablet = tablet != null
    }
    // Masaya konunca oynatıcı kıvrımdan ikiye katlanır: üstte kapak, altta iri düğmeler. Kaldırınca kaldığı yere dönülür.
    var deskOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tablet) {
        if (tablet == TabletShape.TABLETOP && now.song != null && now.isPlaying && !lyricsOpen && pages.lastOrNull() != Page.Dj.save()) {
            stageView = StageView.COVER
            lyricsOpen = true
            deskOpened = true
        } else if (tablet != TabletShape.TABLETOP) {
            if (deskOpened && stageView == StageView.COVER) lyricsOpen = false
            deskOpened = false
            stageView = StageView.shown(stageView, tablet)
        }
    }
    // Sözleri beş saniye açık tutan okuyordur; DJ bunu sevdiğinin işareti sayar.
    val reads = lyricsOpen && (sheet.expanded || tablet != null) && StageView.shown(stageView, tablet) == StageView.LYRICS
    LaunchedEffect(reads, now.song?.id) {
        if (!reads) return@LaunchedEffect
        delay(5_000)
        player.signal(DjSignal.LYRICS)
    }
    fun showStage(view: StageView?) {
        haptics.click()
        if (view == null || lyricsOpen && stageView == view) lyricsOpen = false else { stageView = view; lyricsOpen = true }
    }
    SideEffect { pairs = strip != null; showsPages = { playerOpen = false } }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val queueState by player.queueState.collectAsStateWithLifecycle()
    var flight by remember { mutableStateOf<Flight?>(null) }
    var arrivals by remember { mutableIntStateOf(0) }
    val tabs = rememberSaveableStateHolder()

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
    LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { player.prepareLyrics() } }
    LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { player.keepTranslated() } }
    val resources = LocalResources.current
    UndoMessage(player, snackbar)
    ProblemMessage(player, snackbar)
    // Menüden başlayan mix hazırlanırken ve olmayınca söylenir; kendi sayfasında zaten görünür.
    val mixState by youTube.mixState.collectAsStateWithLifecycle()
    LaunchedEffect(mixState) {
        if (pages.lastOrNull() == Page.Radio.save() || tab == Tab.HOME && pages.isEmpty() && !sheet.expanded) return@LaunchedEffect
        val text = when {
            mixState.working != null -> resources.getString(R.string.radio_working, mixState.working)
            mixState.problem == RadioProblem.OFFLINE -> resources.getString(R.string.radio_offline)
            mixState.problem != null -> resources.getString(R.string.radio_not_found)
            else -> return@LaunchedEffect snackbar.currentSnackbarData?.dismiss() ?: Unit
        }
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(text, duration = if (mixState.working != null) SnackbarDuration.Indefinite else SnackbarDuration.Short)
    }
    BackHandler(selection.active && !sheet.expanded) { selection.clear() }
    BackHandler(tablet != null && playerOpen && !lyricsOpen) { playerOpen = false }
    BackHandler(tablet != null && lyricsOpen) { lyricsOpen = false }
    PredictiveBackHandler(sheet.expanded) { events ->
        try {
            events.collect { sheet.followBack(it.progress) }
            sheet.collapse()
        } catch (e: CancellationException) {
            sheet.expand()
            throw e
        }
    }
    // Sözler ya da sıra açıksa geri önce onu kapatır.
    BackHandler(phoneLook != PhoneLook.USUAL && sheet.expanded && lyricsOpen) { lyricsOpen = false }

    val context = LocalContext.current
    val added = stringResource(R.string.added_to_queue)
    fun tell(text: String, label: Int = R.string.undo, action: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val button = if (action == null) null else resources.getString(label)
            if (snackbar.showSnackbar(text, button, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) action?.invoke()
        }
    }
    val friends: FriendsViewModel = viewModel()
    val connectNow = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        if (answers.values.all { it }) share.meeting.connect() else share.meeting.fail(ShareProblem.PERMISSION)
    }
    LaunchedEffect(allMeeting?.invite, quiet) {
        if (!quiet || allMeeting?.linked == true) return@LaunchedEffect
        val missing = WifiDirectLink.PERMISSIONS.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) share.meeting.connect() else connectNow.launch(missing.toTypedArray())
    }
    fun openLink(text: String) {
        val video = LinkParser.videoId(text)
        val list = LinkParser.playlistId(text)
        when {
            video != null -> openVideo = OpenVideo(video, null, list)
            list != null -> open(Page.YouTubeList(list))
            TransferLink.find(text) != null -> open(Page.Transfer(text))
            else -> tell(resources.getString(R.string.not_youtube_link))
        }
    }
    val noticeSeen by youTube.noticeSeen.collectAsStateWithLifecycle()
    var awaitingNotice by remember { mutableStateOf<List<YouTubeVideo>?>(null) }
    // Verilmezse indirme yine çalışır, yalnız bildirimi görünmez.
    val askNotifications = rememberLauncherForActivityResult(RequestPermission()) {}
    fun enqueue(videos: List<YouTubeVideo>) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) askNotifications.launch(permission)
        youTube.enqueue(videos) { count, last ->
            when {
                videos.size > 1 -> tell(resources.getString(R.string.queued_count, count))
                last == EnqueueResult.ALREADY_OWNED ->
                    tell(resources.getString(R.string.already_owned), R.string.play) { youTube.playOwned(videos.single().id) }
                last == EnqueueResult.ALREADY_QUEUED -> tell(resources.getString(R.string.already_in_queue))
                else -> tell(resources.getString(R.string.added_to_downloads))
            }
        }
    }
    fun download(videos: List<YouTubeVideo>) {
        if (noticeSeen == true) enqueue(videos) else awaitingNotice = videos
    }
    val pending by youTube.pending.collectAsStateWithLifecycle()
    val swipeMini by library.swipeMini.collectAsStateWithLifecycle()
    val scene by library.scene.collectAsStateWithLifecycle()
    val pullPlayer by library.pullPlayer.collectAsStateWithLifecycle()
    val swipeRows by library.swipeRows.collectAsStateWithLifecycle()
    val sleepMelts by library.sleepMelts.collectAsStateWithLifecycle()
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    var barHeight by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf<Held?>(null) }
    val depth = remember { Depth() }
    val backdrop = rememberBackdrop()
    var menu by remember { mutableStateOf<SongMenuTarget?>(null) }
    // Yalnız çalan şarkı değişince yenilenir; yoksa her durum değişiminde bütün satırlar yeniden kurulur.
    val songs = remember(now.song?.id, now.isPlaying, added, pending, swipeRows, tablet) {
        SongActions(
            currentId = now.song?.id,
            isPlaying = now.isPlaying,
            selection = selection,
            play = { list, song, from -> connection.play(list.map { it.id }, song.id, from) },
            playInOrder = { list, from -> connection.playInOrder(list.map { it.id }, from) },
            shuffle = { list, from -> connection.shuffleAll(list.map { it.id }, from) },
            openMenu = { song, playlist -> menu = SongMenuTarget(song, playlist) },
            hold = { song, playlist, row -> if (row == null) menu = SongMenuTarget(song, playlist) else held = Held(SongMenuTarget(song, playlist), row) },
            like = { song ->
                library.toggleLiked(song.id)
                tell(resources.getString(if (song.liked) R.string.unliked_done else R.string.liked_done))
            },
            download = { list -> if (list.isEmpty()) tell(resources.getString(R.string.list_downloaded)) else download(list.mapNotNull { it.toVideo() }) },
            pending = pending,
            swipe = swipeRows,
            queueAll = { list ->
                haptics.click()
                connection.addAllToQueue(list.map { it.id })
                tell(resources.getString(R.string.added_count_to_queue, list.size))
            },
            addToQueue = { song, from ->
                haptics.click()
                if (from != null && now.song != null && Motion.enabled && tablet == null) flight = Flight((flight?.id ?: 0) + 1, song, from)
                connection.addToQueue(song.id)
                tell(added)
            },
        )
    }
    val videoSwipe = remember(swipeRows, added) {
        VideoSwipe(
            swipeRows,
            onQueue = { youTube.addToQueue(it); tell(added) },
            onLike = { youTube.like(it); tell(resources.getString(R.string.liked_done)) },
            onMenu = { openVideo = OpenVideo(it.id, it, null) },
        )
    }
    LaunchedEffect(listening) {
        if (!listening) return@LaunchedEffect
        sheet.collapse()
        open(Page.Together)
    }
    LaunchedEffect(Unit) { share.meeting.left.collect { tell(resources.getString(R.string.together_left, it.name)) } }
    LaunchedEffect(quickAsk) {
        val ask = quickAsk ?: return@LaunchedEffect
        share.quickAsk.value = null
        sheet.collapse()
        lyricsOpen = false
        when (ask) {
            QuickAsk.DJ -> {
                if (playContext == DJ && now.song != null) { if (!now.isPlaying) connection.togglePlay() } else home.startDj()
                open(Page.Dj)
            }
            QuickAsk.SHUFFLE -> home.shuffleAll()
            QuickAsk.SEARCH -> { stacks[Tab.SEARCH] = emptyList(); tab = Tab.SEARCH }
            QuickAsk.TOGETHER -> open(Page.Together)
            QuickAsk.WALL -> open(Page.Wall)
        }
    }
    LaunchedEffect(sharedText) {
        if (sharedText == null) return@LaunchedEffect
        if (sheet.expanded) sheet.collapse()
        openLink(sharedText)
        onSharedTextRead()
    }
    // Oynatıcı açıkken sıra hazır tutulur; düğmesine basınca liste sonradan dolmaz.
    LaunchedEffect(sheet.expanded || tablet != null) { if (sheet.expanded || tablet != null) player.queue.collect {} }
    val saying by player.djSaying.collectAsStateWithLifecycle()
    val listName = contextTitle ?: stringResource(contextName(playContext?.type))

    val loadLyrics = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        uri?.let { player.loadLyrics(it) { ok -> tell(resources.getString(if (ok) R.string.lyrics_loaded else R.string.lyrics_load_failed)) } }
    }
    val saveLyrics = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
        uri?.let { player.saveLyrics(it) { ok -> tell(resources.getString(if (ok) R.string.lyrics_saved else R.string.backup_failed)) } }
    }
    var editing by remember { mutableStateOf<PlayableSong?>(null) }
    val confirmDelete = rememberLauncherForActivityResult(StartIntentSenderForResult()) { answer ->
        if (answer.resultCode == Activity.RESULT_OK) {
            care.songDeleted()
            tell(resources.getString(R.string.song_deleted))
        }
    }

    val seekStep by library.seekStep.collectAsStateWithLifecycle()
    // Çevrimiçi şarkının sayfası katalogdadır; hangisi olduğu dokununca sorulur.
    fun openOnline(song: PlayableSong, pick: (Places) -> String?) = player.places(song) { places ->
        val page = places?.let(pick)
        if (page == null) tell(resources.getString(R.string.page_not_found, song.title)) else { open(Page.Chart(page)); sheet.collapse() }
    }
    fun openArtist(song: PlayableSong) {
        if (song.online) return openOnline(song) { it.artist }
        song.artistId?.let { open(Page.Collection(CollectionRef(CollectionType.ARTIST, it.toString()))); sheet.collapse() }
    }
    fun openAlbum(song: PlayableSong) {
        if (song.online) return openOnline(song) { it.album }
        val album = song.albumId ?: return tell(resources.getString(R.string.page_not_found, song.title))
        open(Page.Collection(CollectionRef(CollectionType.ALBUM, album.toString()))); sheet.collapse()
    }

    /** Bütün sırayı yeni çalma listesi yapar. */
    fun saveQueue(topic: String?) {
        val ids = queueState.items.map { it.songId }.distinct()
        val name = listOfNotNull(topic ?: listName, java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.getDefault()))).joinToString(" · ")
        haptics.confirm()
        collections.create(name, ids) { id -> tell(resources.getString(R.string.queue_saved, name), R.string.queue_open) { open(Page.Collection(CollectionRef(CollectionType.PLAYLIST, id.toString()))) } }
    }
    fun playerActions(song: PlayableSong) = PlayerActions(
        toggle = connection::togglePlay,
        next = connection::next,
        previous = connection::previous,
        seek = { position = it; connection.seekTo(it) },
        like = player::toggleLiked,
        shuffle = connection::toggleShuffle,
        repeat = connection::cycleRepeat,
        openQueue = { if (tablet == null && phoneLook == PhoneLook.USUAL) queueOpen = true else showStage(StageView.QUEUE) },
        openSleep = { sleepOpen = true },
        dj = if (playContext == DJ) player::changeDj else null,
        openSound = { open(Page.Sound); sheet.collapse() },
        openScene = { sceneOpen = true },
        openDj = { djOpen = true },
        addToPlaylist = { addingToPlaylist = listOf(song.id) },
        mix = { haptics.click(); youTube.mix(song.id, song.title) },
        seekStep = seekStep,
        openArtist = { openArtist(song) },
        openAlbum = { openAlbum(song) },
        covers = { open(Page.Covers(song.title, song.artist)); sheet.collapse() },
        neverPlay = player::toggleNeverPlay,
        download = {
            OnlineUri.key(song.mediaUri)?.let { key ->
                val image = if (OnlineUri.isCatalog(key)) null else "https://i.ytimg.com/vi/$key/mqdefault.jpg"
                download(listOf(YouTubeVideo(key, song.title, song.artist, image, song.durationMs, album = song.album)))
            }
        },
        collapse = sheet::collapse,
        showItem = { connection.jumpTo(it, play = false) },
        toggleLyrics = { if (tablet == null && phoneLook == PhoneLook.USUAL) { haptics.click(); lyricsOpen = !lyricsOpen } else showStage(StageView.LYRICS) },
        lyrics = LyricsActions(
            search = player::searchLyrics,
            nextVersion = { player.nextLyrics { tell(resources.getString(R.string.lyrics_no_other)) } },
            shift = player::shiftLyrics,
            hide = player::hideLyrics,
            load = { loadLyrics.launch(arrayOf("*/*")) },
            save = { saveLyrics.launch(listOfNotNull(song.artist, song.title).joinToString(" - ").replace(Regex("[\\\\/:*?\"<>|]"), " ") + ".lrc") },
            translate = { haptics.click(); player.tapTranslate() },
            downloadLanguages = player::downloadLanguages,
            dismissLanguages = player::dismissLanguages,
            translationFirst = player::setTranslationFirst,
            beat = player::setBeatPercent,
            editLine = player::editTranslation,
            redo = { model ->
                player.redoTranslation(model) { problem ->
                    tell(
                        resources.getString(
                            when (problem) {
                                null -> R.string.redo_done
                                DeepLProblem.QUOTA -> R.string.redo_quota
                                DeepLProblem.BAD_KEY, DeepLProblem.NO_KEY -> R.string.deepl_bad
                                DeepLProblem.OFFLINE -> R.string.deepl_offline
                            },
                        ),
                    )
                }
            },
            deepL = { open(Page.DeepL); sheet.collapse() },
        ),
    )

    val mixing by player.mixing.collectAsStateWithLifecycle()
    val mixingLook = rememberMixingLook(mixing, queueState.current?.id, now.isPlaying, { id -> queueState.items.find { it.id == id }?.let { player.song(it.songId) } }) { connection.positionMs }
    val making by player.making.collectAsStateWithLifecycle()
    val snowMode by library.snow.collectAsStateWithLifecycle()
    val today by produceState(java.time.LocalDate.now()) { while (true) { delay(20_000); value = java.time.LocalDate.now() } }
    val stopped by rememberSnowStop()
    val snow = rememberSnow(snowMode.falls(today.month) && stopped == null && !Skin.flat)
    val festive = snowMode.festive(today) && !Skin.flat
    val winter by library.winter.collectAsStateWithLifecycle()
    val homeOnly = tab == Tab.HOME && pages.isEmpty() && !sheet.visible
    SideEffect { snow.festive = festive; snow.look = winter; snow.home = homeOnly }
    val sky = remember { Fireworks() }
    // Gece yarısı gösterisi: uygulama açıksa tam vaktinde, değilse yılın ilk günlerindeki ilk açılışta.
    var party by remember { mutableStateOf<Int?>(null) }
    val seenYear by library.newYearSeen.collectAsStateWithLifecycle()
    val showOn = festive && winter.has(WinterItem.SHOW)
    LaunchedEffect(showOn, seenYear) {
        val seen = seenYear ?: return@LaunchedEffect
        if (!showOn) return@LaunchedEffect
        while (true) {
            val now = java.time.ZonedDateTime.now()
            NewYear.due(now, seen)?.let { party = it; library.setNewYearSeen(it); return@LaunchedEffect }
            delay(NewYear.left(now).toMillis().coerceIn(200, 20_000))
        }
    }
    val djState by player.dj.collectAsStateWithLifecycle()
    // DJ her sayfada bir dokunuş uzakta; ayarlarda ve kendi sayfasında düğmesi durmaz.
    val inSettings = Page.Settings.save() in pages || pages.lastOrNull()?.startsWith("s:") == true
    val onDj: (() -> Unit)? = if (inSettings || pages.lastOrNull() == Page.Dj.save()) null else ({ djOpen = true })
    val djOn = playContext == DJ && now.isPlaying
    val djTalks by player.djTalking.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalSnow provides snow, LocalFireworks provides sky, LocalMaking provides making, LocalSongColor provides now.song?.coverColor, LocalFold provides fold, LocalDepth provides depth, LocalMixing provides mixingLook, LocalTabletShape provides tablet) { SongAccent(now.song?.coverColor) {
        // Telefonlar değince açık paneller kapanır; dalga onların altında kalmasın.
        LaunchedEffect(meeting?.invite) {
            if (meeting == null) return@LaunchedEffect
            openVideo = null
            menu = null
            addingToPlaylist = null
            sleepOpen = false
            sceneOpen = false
            djOpen = false
            queueOpen = false
        }
        val mesh = rememberMeshColors(now.song?.coverKey, now.song?.coverColor)
        val idle = MaterialTheme.colorScheme.surfaceContainerHighest
        // Renk çizerken okunur; şarkı değişince renkler akarken bütün ekran yeniden kurulmaz.
        val accent = { if (now.song == null) idle else mesh[1].value }
        Surface(Modifier.fillMaxSize().stirs(snow).sinks(depth).meetingWave(meeting?.invite, discColors(now.song?.coverColor, Brand)[0], discColors(meeting?.peer?.color, Brand)[0]).djGlow(djState.working, djTalks, shown = sheet.expanded || stacks[tab].lastOrNull() == Page.Dj.save(), discColors(now.song?.coverColor, Brand)[0], discColors(now.song?.coverColor, Brand)[1]) { if (it) haptics.confirm() else haptics.click() }) {
            val glow = rememberCoverShade(now.song?.coverKey, now.song?.coverColor)
            fun select(next: Tab) {
                // Açık olan sekmeye yeniden basmak onun başına döndürür.
                if (next == tab) stacks[tab] = listOf()
                tab = next
                selection.clear()
                if (tablet != null) { lyricsOpen = false; playerOpen = false }
            }
            fun settings() {
                selection.clear()
                // Açıkken yeniden basmak, sekmelerdeki gibi, geri götürür.
                if (!lyricsOpen && stacks[tab].lastOrNull() == Page.Settings.save()) goBack() else open(Page.Settings)
                lyricsOpen = false
            }
            val root = @Composable { shown: Tab ->
                Box(if (shown == Tab.HOME || shown == Tab.LIBRARY) Modifier.fillMaxSize() else Modifier.fillMaxSize().statusBarsPadding()) {
                    when (shown) {
                        Tab.HOME -> HomeScreen(glow, songs, onSettings = { open(Page.Settings) }, onChart = { open(Page.Chart(it)) }, onMix = { open(Page.Mix(it)) }, onSummary = { open(Page.Summary) }, onDj = { open(Page.Dj) }, onMap = { open(Page.Map) }, onRadio = { open(Page.Radio) }, onAlbum = { open(Page.Collection(CollectionRef(CollectionType.ALBUM, it.toString()))) }, onOnline = { list, video -> youTube.play(list, video, null) }, onOnlineMore = { openVideo = OpenVideo(it.id, it, null) }, home, festive = tablet == null && festive)
                        Tab.SEARCH -> SearchScreen(
                            library, collections, youTube, songs,
                            onLink = ::openLink,
                            onPlay = { list, video -> youTube.play(list, video, youTube.results.value.query) },
                            onMore = { openVideo = OpenVideo(it.id, it, null) },
                            onDownload = { download(listOf(it)) },
                            onList = { open(Page.Chart(it)) },
                            onYouTubeList = { open(Page.YouTubeList(it)) },
                            onCollection = { open(Page.Collection(it)) },
                            swipe = videoSwipe,
                        )
                        Tab.LIBRARY -> LibraryScreen(
                            library, collections, songs, glow,
                            onOpen = { open(Page.Collection(it)) },
                            onMessage = { tell(it) },
                            onSettings = { open(Page.Settings) },
                            onTransfer = { open(Page.Transfer("")) },
                            onShare = { open(Page.Share) },
                            onTidy = { open(Page.Albums) },
                            downloads = youTube,
                        )
                        Tab.DOWNLOADS -> Unit
                    }
                }
            }
            val main = @Composable { Box(Modifier.fillMaxSize()) {
                // Mini oynatıcı ve gezinme içeriğin üstünde yüzer; listeler sonlarında bu kadar boşluk bırakır.
                val bottomSpace = with(LocalDensity.current) { barHeight.toDp() }
                CompositionLocalProvider(LocalBottomSpace provides bottomSpace) {
                    // Ana ve Kütüphane'nin renkli zemini durum çubuğunun altına da uzanır; ötekiler altından başlar.
                    // Oynatıcı her yeri kaplayınca altındaki çizilmez.
                    Box(Modifier.fillMaxSize().feeds(backdrop).drawWithContent { if (sheet.progress < 1f || tablet != null) drawContent() }) {
                        Crossfade(tab, animationSpec = Motion.fade(), label = "sekme") { shown ->
                            // Sekmeye dönünce açık sayfası da listesi de kaldığı yerde.
                            tabs.SaveableStateProvider(shown) {
                                PageStack(
                                    stacks[shown],
                                    backEnabled = shown == tab && stacks[shown].isNotEmpty() && !sheet.expanded && !selection.active,
                                    onBack = ::goBack,
                                    pair = strip?.let { two ->
                                        // Açık sayfa yokken solda Kitaplık durur, Kitaplık'tayken Ana.
                                        val aside = if (shown == Tab.LIBRARY) Tab.HOME else Tab.LIBRARY
                                        PagePair(two.page, keptSide[shown] == true) { tabs.SaveableStateProvider("yan ${shown.name}") { root(aside) } }
                                    },
                                    under = { root(shown) },
                                    page = { name ->
                                        when (val page = Page.restore(name)) {
                                            is Page.Collection -> if (page.ref.type == CollectionType.ARTIST) {
                                                ArtistScreen(
                                                    page.ref.id.toLong(), collections, songs, onOpen = { open(Page.Collection(it)) }, onBack = ::goBack, youTube,
                                                    onCatalog = { open(Page.Chart(it)) }, onPlayOnline = { list, video -> youTube.play(list, video, null) }, videoSwipe,
                                                )
                                            } else {
                                                CollectionScreen(
                                                    page.ref, collections, songs,
                                                    onBack = ::goBack,
                                                    onRemoved = { id, before, title ->
                                                        tell(resources.getString(R.string.removed_from_playlist, title)) { collections.restore(id, before) }
                                                    },
                                                    onDesign = { studio = page.ref.id.toLong() },
                                                    onMixEdit = { from, to -> open(Page.MixEdit(page.ref.id.toLong(), from, to)) },
                                                    onDeck = { open(Page.Deck) },
                                                    onCopied = { id, title -> tell(resources.getString(R.string.list_copied, title), R.string.open) { open(Page.Collection(CollectionRef(CollectionType.PLAYLIST, id.toString()))) } },
                                                    onSorted = { id, before -> tell(resources.getString(R.string.mix_sorted), R.string.undo) { collections.setMixOrder(id, before) } },
                                                )
                                            }
                                            is Page.YouTubeList -> PlaylistImportScreen(
                                                page.id, youTube, ::goBack,
                                                onPlay = { list, video -> youTube.play(list, video, page.id) },
                                                onShuffle = { youTube.shuffle(it, page.id) },
                                                onMore = { openVideo = OpenVideo(it.id, it, null) },
                                                onDownload = ::download,
                                                swipe = videoSwipe,
                                            )
                                            Page.Sources -> SourcesScreen(::goBack)
                                            Page.Sound -> SoundScreen(::goBack, onBass = { open(Page.Bass) }, onRoom = { open(Page.Room) }, onHearing = { open(Page.Hearing) })
                                            Page.Room -> RoomScreen(::goBack)
                                            Page.Hearing -> HearingScreen(::goBack)
                                            Page.Wall -> WallScreen(::goBack)
                                            Page.Looks -> LooksScreen(look, now.song, library::setLargeLook, ::goBack)
                                            Page.PhoneLooks -> PhoneLooksScreen(phoneLook, now.song, library::setPhoneLook, ::goBack)
                                            is Page.Covers -> CoversScreen(
                                                page.title, page.artist, youTube, ::goBack,
                                                onPlay = { list, video -> youTube.play(list, video, null) }, onShuffle = { list -> youTube.shuffle(list, null) },
                                                onMore = { openVideo = OpenVideo(it.id, it, null) }, onDownload = ::download, swipe = videoSwipe,
                                            )
                                            Page.Bass -> BassScreen(::goBack)
                                            Page.Deck -> DeckScreen(::goBack)
                                            is Page.MixEdit -> MixEditScreen(page.list, page.from, page.to, ::goBack)
                                            Page.Radio -> RadioScreen(now.song, ::goBack, onList = { open(Page.YouTubeList(it)) })
                                            Page.Dj -> DjScreen(::goBack)
                                            Page.Map -> MapScreen(songs, ::goBack, onKept = { title, id -> tell(resources.getString(R.string.map_kept, title), R.string.open) { open(Page.Collection(CollectionRef(CollectionType.PLAYLIST, id.toString()))) } })
                                            Page.Twins -> TwinsScreen(care, ::goBack)
                                            Page.Albums -> AlbumTidyScreen(care, ::goBack)
                                            Page.Share -> ShareScreen(share, ::goBack)
                                            Page.Together -> TogetherScreen(share, friends, now.song, ::goBack) { open(Page.Profile) }
                                            Page.Profile -> ProfileScreen(::goBack, onTogether = { open(Page.Together) })
                                            Page.Spotify -> SpotifyScreen(::goBack)
                                            is Page.Transfer -> TransferScreen(
                                                page.text, ::goBack,
                                                onYouTube = { goBack(); openLink(it) },
                                                onSpotify = { open(Page.Spotify) },
                                                onDone = { id -> goBack(); open(Page.Collection(CollectionRef(CollectionType.PLAYLIST, id.toString()))) },
                                            )
                                            is Page.Chart -> ChartScreen(
                                                page.id, youTube, ::goBack,
                                                onPlay = { list, video -> youTube.play(list, video, page.id) },
                                                onShuffle = { list -> youTube.shuffle(list, page.id) },
                                                onMore = { openVideo = OpenVideo(it.id, it, null) },
                                                onDownload = ::download,
                                                swipe = videoSwipe,
                                                onOpen = { open(Page.Chart(it)) },
                                            )
                                            is Page.Mix -> MixScreen(page.id, home, songs, ::goBack) { title, ids ->
                                                haptics.confirm()
                                                collections.create(title, ids) { tell(resources.getString(R.string.added_to_playlist, title)) }
                                            }
                                            Page.Summary -> SummaryScreen(home, ::goBack)
                                            Page.Settings -> SettingsScreen(library, { open(Page.Profile) }, onPart = { open(Page.Setting(it)) }, onDj = { open(Page.Dj) }, onSound = { open(Page.Sound) }, ::goBack)
                                            is Page.Setting -> SettingsPartScreen(
                                                page.part, library, youTube,
                                                onKey = { open(Page.ApiKey) },
                                                onDeepL = { open(Page.DeepL) },
                                                onEngineTest = { open(Page.EngineTest) },
                                                onWelcome = onWelcome,
                                                onNews = onNews,
                                                onNewYear = if (festive) ({ party = java.time.LocalDate.now().let { if (it.dayOfYear <= 7) it.year else it.year + 1 } }) else null,
                                                onShare = { open(Page.Share) },
                                                onSound = { open(Page.Sound) },
                                                onTwins = { open(Page.Twins) },
                                                onAlbums = { open(Page.Albums) },
                                                onSources = { open(Page.Sources) },
                                                onWall = { open(Page.Wall) },
                                                onLook = { open(Page.Looks) }, onPhoneLook = { open(Page.PhoneLooks) },
                                                care = care,
                                                onBack = ::goBack,
                                            )
                                            Page.ApiKey -> ApiKeyScreen(youTube, ::goBack)
                                            Page.DeepL -> DeepLScreen(library, ::goBack)
                                            Page.EngineTest -> EngineTestScreen()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barHeight = it.height }) {
                    AnimatedVisibility(selection.active) {
                        val playlist = (pages.lastOrNull()?.let(Page::restore) as? Page.Collection)?.ref?.takeIf { it.type == CollectionType.PLAYLIST }?.id?.toLong()
                        SelectionBar(
                            selection,
                            onQueue = {
                                connection.addAllToQueue(selection.ids)
                                tell(resources.getString(R.string.added_count_to_queue, selection.ids.size))
                                selection.clear()
                            },
                            onPlaylist = { addingToPlaylist = selection.ids },
                            onRemove = playlist?.let { id -> { collections.remove(id, selection.ids); selection.clear() } },
                        )
                    }
                    if (tablet == null) {
                        // Mini oynatıcıda sözlerin zemini akar; büyük oynatıcı açıkken durur.
                        val flows = now.isPlaying && !sheet.expanded
                        val liquid = rememberMeshColors(now.song?.coverKey, now.song?.coverColor, exact = true)
                        val liquidClock = rememberCoverClock(flows, restMs = 24)
                        val liquidBeat = rememberBeatFlow(player.beatMeter, beatPercent, flows || festive && now.isPlaying, restMs = 24)
                        SideEffect { snow.pulse = { liquidBeat.pulse.floatValue } }
                        // Birlikte dinlemenin ve kulak testinin kendi çalma düğmeleri var; mini oynatıcıda aynıları iki kez durmasın.
                        val hidesMini = together != null && pages.lastOrNull() == Page.Together.save() || pages.lastOrNull() == Page.Hearing.save()
                        FloatingBars(
                            now.song.takeIf { !hidesMini }, tab, accent, liquid, liquidClock, liquidBeat, sheet, backdrop, ::select, onDj, djOn, pages.lastOrNull() == Page.Dj.save(),
                            mini = { place ->
                                AnimatedVisibility(now.song != null && !hidesMini, enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.fade())) {
                                    val song = now.song ?: return@AnimatedVisibility
                                    MiniPlayer(
                                        song, now, { position },
                                        coverHidden = { sheet.visible },
                                        arrivals = arrivals,
                                        onOpen = { snow.shake(12); sheet.expand() },
                                        onToggle = { haptics.click(); connection.togglePlay() },
                                        onNext = { haptics.click(); connection.next() },
                                        scene = scene, onScene = { haptics.click(); sceneOpen = true },
                                        before = if (swipeMini) queueState.items.getOrNull(queueState.currentIndex - 1) else null,
                                        after = if (swipeMini) queueState.items.getOrNull(queueState.currentIndex + 1) else null,
                                        songOf = player::song,
                                        onSwipe = { connection.jumpTo(it, play = false) },
                                        haptics = haptics,
                                        modifier = place.onGloballyPositioned {
                                            sheet.miniTopPx.floatValue = it.positionInRoot().y.coerceAtLeast(1f)
                                            sheet.miniHeightPx.floatValue = it.size.height.toFloat()
                                        }.snowy(12, MiniHeight / 2, 8.dp, aside = MiniMargin).dragsPlayer(sheet, pullPlayer),
                                    )
                                }
                            },
                        )
                    } else if (tablet == TabletShape.TABLETOP) {
                        // Son satır kıvrıma dayanmasın.
                        Spacer(Modifier.height(24.dp))
                    } else Spacer(Modifier.height(look.bottomSpace + bottomInset()))
                }
                // Çubukların önünde: arkalarındaki bulanıklık yukarı taşar, altta kalan bildirimin yarısını örtüyordu.
                // Yan yana sayfalarda bildirim kıvrımın üstüne gelmez, açık sayfada durur.
                Box(Modifier.fillMaxSize().padding(start = strip?.page ?: 0.dp, bottom = bottomSpace)) {
                    Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedVisibility(
                            together != null && pages.lastOrNull() != Page.Together.save(), Modifier.padding(bottom = 8.dp),
                            enter = fadeIn(Motion.defaultEffects()) + scaleIn(Motion.defaultSpatial(), 0.8f), exit = fadeOut(Motion.fade()),
                        ) { together?.let { TogetherPill(it, friends, Modifier) { open(Page.Together) } } }
                        SnackbarHost(snackbar) { data ->
                            GlassNotice(data, backdrop)
                        }
                    }
                }
                val song = now.song
                // Kapalıyken çizilmez; parmak kaldırmaya başlayınca mini oynatıcıdan büyür. Uygulama açılıp durulunca önden
                // kurulur, yoksa ilk açılışın ilk karesi bütün oynatıcıyı kurmayı bekler.
                var built by remember { mutableStateOf(false) }
                LaunchedEffect(song != null) {
                    if (song == null) return@LaunchedEffect
                    delay(1_200)
                    built = true
                }
                if (song != null && (sheet.visible || built) && tablet == null && phoneLook != PhoneLook.USUAL) {
                    // Kapalıyken uyur: çalmıyor sayılır, hiçbir saat işlemez.
                    val parts = LookParts(
                        TabletShape.PORTRAIT, if (sheet.visible) now else now.copy(isPlaying = false), queueState, player::song, { position }, { connection.positionMs }, playerActions(song), lyrics, translation, player.beatMeter, beatPercent, saying, showLyricLine,
                        sleepPlan != null, rememberSleepMinutes(player.sleepTimer, sleepPlan), sleepPlan == SleepPlan.EndOfSong, haptics, tab, inSettings = false, djOn,
                        listening = true, listen = { if (it) showStage(null) else sheet.collapse() },
                        view = StageView.shown(stageView, null).takeIf { lyricsOpen }, show = { view -> showStage(view) },
                        onTab = {}, onDj = null, onSettings = {}, onBack = null, opening = remember { Opening(moves = false, full = false) }, page = {}, touchedBehind = {}, upcoming = player.queue.collectAsStateWithLifecycle().value.upcoming,
                        peaks = player.peaks(song.takeIf { phoneLook == PhoneLook.RULER }), listName = listName, jump = { haptics.click(); connection.jumpTo(it) },
                    ) { place -> AppQueue(player, connection, now, listName, playContext == DJ, haptics, ::saveQueue, place, onDismiss = null) }
                    PhonePlayer(phoneLook, parts, sheet, swipeMini, pullPlayer)
                } else if (song != null && (sheet.visible || built) && tablet == null) {
                    FullPlayer(
                        song, now, queueState, player::song, listName, { position }, sheet, haptics,
                        rememberSleepMinutes(player.sleepTimer, sleepPlan), sleepPlan != null,
                        lyrics, translation, lyricsOpen, { connection.positionMs }, player.beatMeter, beatPercent, swipeMini, pullPlayer, saying, showLyricLine,
                        playerActions(song),
                    )
                }
                // Kar en üstte: mini oynatıcı çekilince üstündeki kar onun hızıyla savrulur, oynatıcının içine yağar.
                LaunchedEffect(snow, sheet) {
                    var last = 0f
                    var at = System.nanoTime()
                    snapshotFlow { sheet.progress }.collect { now ->
                        snow.covered = now > 0.5f
                        val passed = ((System.nanoTime() - at) / 1e9f).coerceIn(0.004f, 0.1f)
                        at = System.nanoTime()
                        if (now > 0f && last == 0f) { snow.lift(12); snow.hide(12, true); snow.hide(14, false) }
                        if (now == 0f) { snow.hide(12, false); snow.hide(14, true) }
                        if (now > last) snow.carry(sheet.miniTopPx.floatValue * (1 - now), (now - last) * sheet.miniTopPx.floatValue / passed, passed)
                        last = now
                    }
                }
                val gap = with(LocalDensity.current) { MiniCoverLeft.toPx() }
                val above = with(LocalDensity.current) { ((MiniHeight - MiniCoverSize) / 2).toPx() }
                flight?.let { current ->
                    FlyingCover(
                        current,
                        to = { Offset(gap, sheet.miniTopPx.floatValue + above) },
                        onLanded = { arrivals++; if (flight == current) flight = null },
                    )
                }
                if (festive && winter.has(WinterItem.LIGHTS)) {
                    val top = pages.lastOrNull()
                    val under = if (top == null) tab != Tab.HOME else top == Page.Settings.save() || top == Page.Dj.save()
                    val words by animateFloatAsState(if (lyricsOpen) 0f else 1f, Motion.defaultEffects(), label = "ışıklar")
                    if (under || sheet.visible) FairyLights(snow, Modifier.fillMaxWidth().statusBarsPadding().offset(y = (-12).dp).height(26.dp).graphicsLayer { alpha = (if (under) 1f - sheet.progress else 0f) + sheet.progress * words })
                }
                // Sözler okunurken yağış durur.
                Snowfall(snow, Modifier.fillMaxSize()) { if (lyricsOpen) 1f - sheet.progress else 1f - 0.45f * sheet.progress }
                FireworksLayer(sky, Modifier.fillMaxSize())
            } }
            // Katlanabilir açılıp kapanınca sayfa yeni yerine taşınır, baştan kurulmaz: liste kaldığı yerde kalır.
            val mainNow by rememberUpdatedState(main)
            val page = remember { movableContentOf { mainNow() } }
            if (tablet == null) page() else {
                val parts = LookParts(
                    tablet, now, queueState, player::song, { position }, { connection.positionMs }, now.song?.let(::playerActions), lyrics, translation, player.beatMeter, beatPercent, saying, showLyricLine,
                    sleepPlan != null, rememberSleepMinutes(player.sleepTimer, sleepPlan), sleepPlan == SleepPlan.EndOfSong, haptics, tab, Page.Settings.save() in stacks[tab], djOn,
                    listening = (playerOpen || opening.moves && opening.full && opening.running) && now.song != null, listen = { playerOpen = it; if (!it) lyricsOpen = false },
                    view = StageView.shown(stageView, tablet).takeIf { lyricsOpen && now.song != null }, show = { view -> showStage(view) },
                    onTab = ::select, onDj, onSettings = ::settings, onBack = if (pages.isNotEmpty()) ::goBack else null, opening, page, touchedBehind = { behindTouched = it }, upcoming = player.queue.collectAsStateWithLifecycle().value.upcoming, peaks = player.peaks(now.song.takeIf { look == LargeLook.RULER }), listName = listName, jump = { haptics.click(); connection.jumpTo(it) },
                ) { place -> AppQueue(player, connection, now, listName, playContext == DJ, haptics, ::saveQueue, place, onDismiss = null) }
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        // Alttan açılan panel parmağın olduğu yanda açılsın.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            behindTouched = false
                            if (fold.side != null) fold.side = if (down.position.x < size.width / 2) Fold.Side.LEFT else Fold.Side.RIGHT
                        }
                    },
                ) { LargeScreen(look, parts, dj = if (pages.lastOrNull() == Page.Dj.save()) ({ DjDeck(it) }) else null) }
            }
        }
        val spotifyAnswer by library.spotifyAnswer.collectAsStateWithLifecycle()
        LaunchedEffect(spotifyAnswer) { if (spotifyAnswer != null && pages.lastOrNull() != Page.Spotify.save()) open(Page.Spotify) }
        val shareText = stringResource(R.string.share_title)
        val mapText = stringResource(R.string.map_title)
        val transferText = stringResource(R.string.transfer_title)
        val togetherText = stringResource(R.string.together_title)
        QuickActions(
            tablet == null && !selection.active && !sheet.visible,
            listOf(
                SheetLine(R.drawable.ic_shuffle, stringResource(R.string.shuffle_everything), onClick = home::shuffleAll),
                SheetLine(R.drawable.ic_smart, stringResource(R.string.radio_title)) { open(Page.Radio) },
                SheetLine(R.drawable.ic_map, mapText) { open(Page.Map) },
                SheetLine(R.drawable.ic_playlist_add, transferText) { open(Page.Transfer("")) },
                SheetLine(R.drawable.ic_together, togetherText) { open(Page.Together) },
                SheetLine(R.drawable.ic_share_near, shareText) { open(Page.Share) },
            ),
        )
        held?.let { shown ->
            val song = shown.target.song
            val details by remember(song.id) { player.song(song.id) }.collectAsStateWithLifecycle(null)
            val liked = details?.liked ?: song.liked
            HeldSong(
                shown,
                listOfNotNull(
                    SheetLine(R.drawable.ic_queue_add, stringResource(R.string.swipe_queue)) { songs.addToQueue(song, null) },
                    SheetLine(R.drawable.ic_smart, stringResource(R.string.radio_from_song)) { youTube.mix(song.id, song.title) },
                    SheetLine(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, stringResource(if (liked) R.string.unlike else R.string.like)) { haptics.confirm(); library.toggleLiked(song.id) },
                    SheetLine(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist)) { addingToPlaylist = listOf(song.id) },
                    SheetLine(R.drawable.ic_download, stringResource(R.string.download), song.onlineKey !in pending) { songs.download(listOf(song)) }.takeIf { song.online },
                ),
                onAll = { menu = shown.target }, onDismiss = { held = null },
            )
        }
        party?.let { NewYearShow(it) { party = null } }
        CameraLight(rememberFriendLight(friends, allMeeting, quiet || listening, together) { open(Page.Together) })
    } }
    // Güncellemeden sonra büyük ekranda ilk açılış: beş düzenden biri seçilir.
    if (tablet != null && tablet != TabletShape.TABLETOP && chosenLook == null) {
        BackHandler { library.setLargeLook(LargeLook.USUAL) }
        LookQuestion(now.song, library::setLargeLook)
    }
    // Kapak düzenleyici her şeyin üstünde, bütün ekranda.
    val coverTouch by library.coverTouch.collectAsStateWithLifecycle()
    var lastStudio by remember { mutableStateOf(studio) }
    LaunchedEffect(studio) { if (studio != null) lastStudio = studio }
    AnimatedVisibility(studio != null, enter = slideInVertically(Motion.defaultSpatial()) { it / 6 } + fadeIn(Motion.fade()), exit = slideOutVertically(Motion.defaultSpatial()) { it / 6 } + fadeOut(Motion.fade())) {
        (studio ?: lastStudio)?.let { CoverStudio(it, collections, coverTouch) { studio = null } }
    }
    // Bitince son hali solarak kaybolur.
    var lastMeeting by remember { mutableStateOf(meeting) }
    LaunchedEffect(meeting) { if (meeting != null) lastMeeting = meeting }
    AnimatedVisibility(meeting != null, enter = fadeIn(tween(0)), exit = if (Motion.enabled) fadeOut(tween(300, delayMillis = 1_500)) else fadeOut(tween(120))) { (meeting ?: lastMeeting)?.let { MeetingScreen(it, leaving = meeting == null, now.song, share) } }
    CompositionLocalProvider(LocalSongColor provides now.song?.coverColor, LocalFold provides fold, LocalDepth provides depth) {
        addingToPlaylist?.let { ids ->
            val playlists by collections.playlists.collectAsStateWithLifecycle()
            fun finish() {
                addingToPlaylist = null
                selection.clear()
            }
            AddToPlaylistSheet(
                playlists.orEmpty(),
                onPick = { playlist ->
                    finish()
                    collections.add(playlist.id, ids) { count ->
                        tell(resources.getString(if (count == 0) R.string.already_in_playlist else R.string.added_to_playlist, playlist.name))
                    }
                },
                onCreate = { name ->
                    finish()
                    collections.create(name, ids) { tell(resources.getString(R.string.added_to_playlist, name)) }
                },
                onDismiss = { addingToPlaylist = null },
            )
        }
        awaitingNotice?.let { videos ->
            AlertDialog(
                onDismissRequest = { awaitingNotice = null },
                title = { Text(stringResource(R.string.notice_title)) },
                text = { Text(stringResource(R.string.notice_text)) },
                confirmButton = {
                    TextButton({
                        youTube.markNoticeSeen()
                        awaitingNotice = null
                        enqueue(videos)
                    }) { Text(stringResource(R.string.notice_ok)) }
                },
                dismissButton = { TextButton({ awaitingNotice = null }) { Text(stringResource(R.string.dismiss)) } },
            )
        }
        openVideo?.let { shown ->
            VideoSheet(
                shown.id, shown.video, shown.playlistId, youTube,
                onPlay = { youTube.play(listOf(it), it, null); openVideo = null },
                onQueue = { youTube.addToQueue(it); tell(added); openVideo = null },
                onMix = { youTube.mix(it); openVideo = null },
                onDownload = { download(listOf(it)); openVideo = null },
                onLike = { youTube.like(it); tell(resources.getString(R.string.liked_done)); openVideo = null },
                onPlaylist = { open(Page.YouTubeList(it)); openVideo = null },
                onCovers = { open(Page.Covers(it.title, it.channel)); openVideo = null },
                onDismiss = { openVideo = null },
            )
        }
        menu?.let { target ->
            val details by remember(target.song.id) { player.song(target.song.id) }.collectAsStateWithLifecycle(null)
            val song = target.song
            SongMenu(
                target, details, song.onlineKey in pending,
                SongMenuActions(
                    queue = { songs.addToQueue(song, null) },
                    mix = { youTube.mix(song.id, song.title) },
                    like = { haptics.confirm(); library.toggleLiked(song.id) },
                    addToPlaylist = { addingToPlaylist = listOf(song.id) },
                    covers = { open(Page.Covers(song.title, song.artist)) },
                    remove = {
                        target.playlist?.let { id ->
                            collections.removeWithUndo(id, song.id) { before ->
                                tell(resources.getString(R.string.removed_from_playlist, song.title)) { collections.restore(id, before) }
                            }
                        }
                    },
                    download = { songs.download(listOf(song)) },
                    openArtist = { details?.let(::openArtist) },
                    openAlbum = { details?.let(::openAlbum) },
                    select = { selection.toggle(song.id) },
                    neverPlay = { library.toggleNeverPlay(song.id) },
                    edit = { editing = details },
                    copyName = {
                        clipboard.setPrimaryClip(ClipData.newPlainText(null, songAsText(song.title, song.artist)))
                        haptics.confirm()
                    },
                    keepCover = song.coverKey?.takeIf { it.isNotEmpty() }?.let { key -> { library.keepCover(key, song.title) { done -> tell(resources.getString(if (done) R.string.cover_kept else R.string.cover_not_kept)) } } },
                    delete = { details?.let { confirmDelete.launch(IntentSenderRequest.Builder(care.askSong(it.id, it.mediaUri)).build()) } },
                ),
                onDismiss = { menu = null },
            )
        }
        editing?.let { song -> EditSongSheet(song, onSave = { title, artist, album -> care.edit(song.id, title, artist, album) }, onDismiss = { editing = null }) }
        if (djOpen) DjSheet(onStage = { djOpen = false; sheet.collapse(); open(Page.Dj) }, onDismiss = { djOpen = false })
        if (sceneOpen) SceneSheet(scene, library::setScene, library.room.collectAsStateWithLifecycle().value, library.roomShelf.collectAsStateWithLifecycle().value, library::setRoom, onRoom = { sceneOpen = false; open(Page.Room); sheet.collapse() }) { sceneOpen = false }
        if (sleepOpen) SleepSheet(player.sleepTimer, sleepPlan, sleepMelts, library::setSleepMelts, now.isPlaying, onDismiss = { sleepOpen = false })
        if (queueOpen) AppQueue(player, connection, now, listName, playContext == DJ, haptics, { queueOpen = false; saveQueue(it) }, Modifier) { queueOpen = false }
    }
}

/** Sıra: telefonda alttan açılan panel, büyük ekranda oynatıcının öteki yarısı ([onDismiss] null). */
@Composable
private fun AppQueue(
    player: PlayerViewModel, connection: PlayerConnection, now: NowPlaying, listName: String, isDj: Boolean, haptics: Haptics, onSave: (topic: String?) -> Unit, modifier: Modifier, onDismiss: (() -> Unit)?,
) {
    val queue by player.queue.collectAsStateWithLifecycle()
    val shuffleMode by player.shuffle.collectAsStateWithLifecycle()
    val dj by player.dj.collectAsStateWithLifecycle()
    val topic = dj.title.takeIf { isDj }
    val left = ((now.song?.durationMs ?: 0) - connection.positionMs).coerceAtLeast(0)
    val shuffle = { mode: ShuffleMode? -> haptics.click(); connection.shuffleAs(mode) }
    val jump = { id: Long -> connection.jumpTo(id) }
    val past = @Composable { place: Modifier ->
        val days by player.past.collectAsStateWithLifecycle()
        PastList(days, now.song?.id, now.isPlaying, { haptics.click(); connection.playAgain(it) }, { haptics.confirm(); connection.addToQueue(it) }, place)
    }
    if (onDismiss != null) QueueSheet(queue, now.isPlaying, listName, topic, shuffleMode, shuffle, jump, connection::removeFromQueue, player::moveUpcoming, { onSave(topic) }, onDismiss, past, left)
    else Column(modifier) { QueueBody(queue, now.isPlaying, listName, topic, shuffleMode, shuffle, jump, connection::removeFromQueue, player::moveUpcoming, { onSave(topic) }, past, left, Modifier.weight(1f), compact = true) {} }
}

private fun SongListItem.toVideo(): YouTubeVideo? = onlineKey?.let { key ->
    YouTubeVideo(key, title, artist, if (OnlineUri.isCatalog(key)) null else "https://i.ytimg.com/vi/$key/mqdefault.jpg", durationMs, album = album)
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
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) {
        player.connection.problems.collectLatest { problem ->
            val text = when (problem.kind) {
                ProblemKind.MISSING -> R.string.problem_missing
                ProblemKind.UNSUPPORTED -> R.string.problem_unsupported
                ProblemKind.BROKEN -> R.string.problem_broken
                ProblemKind.OFFLINE -> R.string.problem_offline
                ProblemKind.ONLINE_BUSY -> R.string.problem_online_busy
                ProblemKind.ONLINE_GONE -> R.string.problem_online_gone
                ProblemKind.ONLINE_NO_MATCH -> R.string.problem_online_no_match
                ProblemKind.ONLINE_ENGINE -> R.string.problem_online_engine
                ProblemKind.ONLINE_FAILED -> R.string.problem_online_failed
            }
            haptics.reject()
            val said = problem.minutes?.let { resources.getQuantityString(R.plurals.problem_online_rest, it, problem.title, it) } ?: resources.getString(text, problem.title)
            snackbar.showSnackbar(said, duration = SnackbarDuration.Long)
        }
    }
}

@StringRes
private fun contextName(type: String?): Int = when (type) {
    "search" -> R.string.context_search
    "recent" -> R.string.context_recent
    "played" -> R.string.context_played
    "mix" -> R.string.for_you
    "forgotten" -> R.string.context_forgotten
    "liked" -> R.string.liked_songs
    "youtube" -> R.string.youtube
    "downloads" -> R.string.context_downloads
    "smart" -> R.string.kind_smart
    "dj" -> R.string.dj
    "map" -> R.string.map_title
    Radio.TYPE -> R.string.radio_name
    else -> R.string.context_all
}

/** Kısa bildirim: cam hap, eylemi beyaz düğme. */
@Composable
private fun GlassNotice(data: SnackbarData, backdrop: Backdrop?) = Row(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().glass(30.dp, backdrop = backdrop).heightIn(min = 58.dp).padding(22.dp, 7.dp, 8.dp, 7.dp).semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(data.visuals.message, Modifier.weight(1f), Ink, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
    data.visuals.actionLabel?.let { label ->
        Box(Modifier.clip(CircleShape).background(Solid).clickable(role = Role.Button) { data.performAction() }.heightIn(min = 44.dp).padding(horizontal = 18.dp), Alignment.Center) {
            Text(label, color = OnSolid, style = MaterialTheme.typography.labelLarge)
        }
    }
}
