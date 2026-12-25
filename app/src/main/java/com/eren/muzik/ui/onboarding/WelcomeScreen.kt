package com.eren.muzik.ui.onboarding

import android.graphics.BitmapFactory
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.eren.muzik.ui.components.LocalCovers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.eren.muzik.ui.gesture.rememberHaptics
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch
import kotlin.math.PI
import com.eren.muzik.ui.theme.ReadableColor
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.transfer.TransferScreen
import com.eren.muzik.ui.settings.DeepLScreen
import com.eren.muzik.ui.settings.ApiKeyScreen
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.widthIn
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.library.ScanProgress
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.SwipeRow
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.library.ScanState
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.delay

private const val STEPS = 6

/** Yörüngedeki kapak sayısı ve sondaki çekimin süresi. */
private const val ORBIT = 6
private const val LEAVE_MS = 1_150L
private const val MUSIC = 1
private const val SWIPE = 2
private const val LISTS = 3
private const val KEYS = 4

/**
 * İlk açılış: selam, müziğini bul, çekme jestini dene, listelerini getir, istersen anahtarlar, çevrimiçi arama. Bütün adımlar tek çekimdir:
 * aynı plağın çevresinde dolaşan kamera ([WelcomeShow]). İzin verilince tarama hemen başlar, bulunan gerçek kapaklar plağın çevresinde döner.
 * İzin atlanabilir, sonradan da verilir.
 */
@Composable
fun WelcomeScreen(onDone: () -> Unit, library: LibraryViewModel = viewModel(), youTube: YouTubeViewModel = viewModel()) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    // Karşılamadan çıkmadan açılan sayfa: liste aktarma ya da anahtar.
    var extra by rememberSaveable { mutableStateOf<Extra?>(null) }
    var listsBrought by rememberSaveable { mutableIntStateOf(0) }
    val hasDeepL by library.hasDeepL.collectAsStateWithLifecycle()
    val hasKey by youTube.hasKey.collectAsStateWithLifecycle()
    val scan by library.scan.collectAsStateWithLifecycle()
    val sorted by library.songs.collectAsStateWithLifecycle()
    val songs = sorted?.songs.orEmpty()
    val covers = remember(songs) { songs.filter { it.coverKey != null }.distinctBy { it.coverKey }.take(ORBIT) }
    WelcomeContent(step, { step = it }, scan, songs.size, covers, library::startScan, onDone, { extra = it }, listsBrought, hasDeepL == true, hasKey == true)
    AnimatedVisibility(extra != null, enter = fadeIn(Motion.fade()) + slideInVertically(Motion.defaultSpatial()) { it / 8 }, exit = fadeOut(Motion.fade()) + slideOutVertically(Motion.defaultSpatial()) { it / 8 }) {
        // Kapanırken de içeriği dursun.
        val shown = remember { extra } ?: return@AnimatedVisibility
        BackHandler { extra = null }
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                when (shown) {
                    Extra.LISTS -> TransferScreen("", { extra = null }, onYouTube = null, onDone = { listsBrought++; extra = null })
                    Extra.DEEPL -> DeepLScreen(library) { extra = null }
                    Extra.YOUTUBE -> ApiKeyScreen(youTube) { extra = null }
                }
            }
        }
    }
}

internal enum class Extra { LISTS, DEEPL, YOUTUBE }

@Composable
internal fun WelcomeContent(step: Int, onStep: (Int) -> Unit, scan: ScanState, found: Int, covers: List<SongListItem>, onScan: () -> Unit, onDone: () -> Unit, onExtra: (Extra) -> Unit, listsBrought: Int, hasDeepL: Boolean, hasKey: Boolean) {
    val context = LocalContext.current
    val permission = Manifest.permission.READ_MEDIA_AUDIO
    var allowed by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { given ->
        allowed = given
        refused = !given
        if (given) onScan()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val level = when (val progress = scan.progress) {
            null -> if (found > 0 && allowed) 1f else 0f
            ScanProgress.Listing -> 0.06f
            is ScanProgress.Songs -> 0.08f + 0.5f * progress.done / progress.total.coerceAtLeast(1)
            is ScanProgress.Covers -> 0.58f + 0.42f * progress.done / progress.total.coerceAtLeast(1)
            is ScanProgress.Done -> if (found > 0) 1f else 0f
        }
        val show = remember { ShowState() }
        val haptics = rememberHaptics()
        val scope = rememberCoroutineScope()
        var leaving by remember { mutableStateOf(false) }
        SideEffect { show.onHit = { strong -> if (strong) haptics.edge() else haptics.tick() } }
        val filled by animateFloatAsState(if (step == MUSIC) level else 0f, if (Motion.enabled) spring(dampingRatio = 1f, stiffness = 22f) else tween(0), label = "dolma")
        val pairs = stringArrayResource(R.array.welcome_words).toList()
        val searches = stringArrayResource(R.array.welcome_searches).toList()
        // Listelerin ve aramanın içinden de kendi kapakların geçer.
        val files = LocalCovers.current
        val pictures by produceState(emptyList<ImageBitmap>(), covers) {
            value = withContext(Dispatchers.IO) { covers.mapNotNull { song -> song.coverKey?.let { BitmapFactory.decodeFile(files.small(it).path)?.asImageBitmap() } } }
        }
        val shades = remember(covers) { covers.mapNotNull { it.coverColor }.map { ReadableColor.vivid(it) } }
        val wide = maxWidth
        val tall = maxHeight
        WelcomeShow(show, step, { filled }, shades, pictures, remember(pairs) { pairs.map { it.substringBefore('|') to it.substringAfter('|') } }, searches, Modifier.clearAndSetSemantics { }) { if (step == MUSIC) Orbit(covers, show, wide, tall, behind = true) }
        if (step == MUSIC) Orbit(covers, show, wide, tall)
        // Açılışta önce yalnız plak; geri dönünce ya da ekran yeniden kurulunca beklenmez.
        var opened by rememberSaveable { mutableStateOf(!Motion.enabled) }
        LaunchedEffect(Unit) { if (!opened) { delay((OPENING * 1_000).toLong()); opened = true } }
        val calm by animateFloatAsState(if (leaving || !opened) 0f else 1f, tween(if (leaving) 260 else 900), label = "çekilme")
        var tried by remember { mutableStateOf<Int?>(null) }
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = calm }.statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp)) {
            AnimatedContent(
                step,
                Modifier.weight(1f),
                transitionSpec = {
                    val side = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(Motion.defaultSpatial()) { side * it / 5 } + fadeIn(Motion.fade())) togetherWith
                        (slideOutHorizontally(Motion.defaultSpatial()) { -side * it / 5 } + fadeOut(Motion.fade()))
                },
                label = "karşılama",
            ) { shown ->
                when (shown) {
                    0 -> if (opened) Words(stringResource(R.string.welcome_title), stringResource(R.string.welcome_text)) else Box(Modifier.fillMaxSize())
                    MUSIC -> MusicWords(allowed, refused, scan, found)
                    SWIPE -> Words(stringResource(R.string.welcome_swipe_title), stringResource(tried ?: R.string.welcome_swipe_text))
                    LISTS -> Words(stringResource(R.string.welcome_lists_title), if (listsBrought == 0) stringResource(R.string.welcome_lists_text) else pluralStringResource(R.plurals.welcome_lists_done, listsBrought, listsBrought))
                    KEYS -> Words(stringResource(R.string.welcome_keys_title), stringResource(R.string.welcome_keys_text))
                    else -> Words(stringResource(R.string.welcome_online_title), stringResource(R.string.welcome_online_text))
                }
            }
            val asking = step == MUSIC && !allowed
            Button(
                {
                    when {
                        // Görünmeyen düğmeye basılınca açılış kısa kesilir.
                        !opened -> opened = true
                        leaving -> Unit
                        asking && context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED -> { allowed = true; onScan() }
                        asking -> request.launch(permission)
                        // Kamera plağın deliğinden içeri girer.
                        step == STEPS - 1 -> if (!Motion.enabled) onDone() else {
                            leaving = true
                            show.leave()
                            scope.launch { delay(LEAVE_MS); onDone() }
                        }
                        else -> onStep(step + 1)
                    }
                },
                Modifier.fillMaxWidth().padding(top = 28.dp).heightIn(min = 58.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(Color.White, BrandInk),
            ) {
                val label = when {
                    asking -> R.string.permission_grant
                    step == 0 -> R.string.welcome_start
                    else -> R.string.welcome_next
                }
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            }
            // Yer hep ayrılır ki adım değişince ana düğme oynamasın.
            Row(Modifier.fillMaxWidth().height(64.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Dots(step)
                if (asking) {
                    Row {
                        // İki kez reddedilince Android pencereyi bir daha göstermez; tek yol ayarlar.
                        if (refused) {
                            TextButton({ context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }) {
                                Text(stringResource(R.string.open_settings), color = Color.White)
                            }
                        }
                        TextButton({ onStep(SWIPE) }) { Text(stringResource(R.string.not_now), color = Color.White) }
                    }
                }
            }
        }
        ShowTouch(show, 0.5f)
        // En üstte: yazının kaydırma alanı dokunuşu almasın.
        AnimatedVisibility(step == SWIPE, enter = fadeIn(tween(260, 160)), exit = fadeOut(Motion.fade())) {
            Box(Modifier.offset(y = maxHeight * 0.36f)) { TryRow(covers.firstOrNull()) { tried = it; show.pulse() } }
        }
        AnimatedVisibility(step == LISTS, enter = fadeIn(tween(260, 160)), exit = fadeOut(Motion.fade())) {
            Column(Modifier.offset(y = maxHeight * 0.36f).padding(horizontal = 20.dp).widthIn(max = 560.dp)) {
                ExtraCard(R.drawable.ic_playlist_add, stringResource(R.string.transfer_title), stringResource(R.string.welcome_lists_from), listsBrought > 0) { onExtra(Extra.LISTS) }
            }
        }
        AnimatedVisibility(step == KEYS, enter = fadeIn(tween(260, 160)), exit = fadeOut(Motion.fade())) {
            Column(Modifier.offset(y = maxHeight * 0.29f).padding(horizontal = 20.dp).widthIn(max = 560.dp), Arrangement.spacedBy(10.dp)) {
                ExtraCard(R.drawable.ic_translate, stringResource(R.string.deepl_title), stringResource(R.string.welcome_deepl), hasDeepL) { onExtra(Extra.DEEPL) }
                ExtraCard(R.drawable.ic_search, stringResource(R.string.key_title), stringResource(R.string.welcome_youtube), hasKey) { onExtra(Extra.YOUTUBE) }
            }
        }
    }
}

@Composable
private fun MusicWords(allowed: Boolean, refused: Boolean, scan: ScanState, found: Int) = when {
    !allowed -> Words(stringResource(R.string.welcome_music_title), stringResource(if (refused) R.string.permission_refused else R.string.permission_why))
    found > 0 -> {
        val shown by animateFloatAsState(found.toFloat(), tween(if (Motion.enabled) 900 else 0), label = "sayı")
        Words(pluralStringResource(R.plurals.welcome_found, shown.toInt(), shown.toInt()), stringResource(R.string.welcome_found_text), counting = true)
    }
    scan.progress is ScanProgress.Done || scan.failed -> Words(stringResource(R.string.welcome_none), stringResource(R.string.welcome_none_text))
    else -> Words(stringResource(R.string.welcome_looking), stringResource(R.string.welcome_found_text))
}

/** Sola yaslı iri başlık, altta. Küçük ekranda ya da büyük yazıda kaydırılır. */
@Composable
private fun Words(title: String, text: String, counting: Boolean = false) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    Arrangement.spacedBy(14.dp, Alignment.Bottom),
) {
    val style = MaterialTheme.typography.headlineLarge.copy(fontSize = 46.sp, lineHeight = 48.sp, letterSpacing = (-1).sp, fontFeatureSettings = "tnum")
    // Sayan başlık her karede değişir; o yerinde durur.
    if (counting) Text(title, Modifier.semantics { heading() }, color = Color.White, style = style) else key(title) { RisingWords(title, style) }
    // Üç satırlık yer hep ayrılır; başlık adımdan adıma oynamaz.
    Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 3)
}

/**
 * Telefondan gelen gerçek kapaklar, yatık plağın çevresinde dik durup ağır ağır döner. İki kez çizilir: [behind] plağın
 * arkasındaki yarı, öteki önündeki. Hangi yarıda olduğu yalnız çizimde okunur.
 */
@Composable
private fun Orbit(covers: List<SongListItem>, show: ShowState, width: Dp, height: Dp, behind: Boolean = false) = covers.forEachIndexed { index, song ->
    val out = remember(index) { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(index) {
        delay(120L + index * 130L)
        out.animateTo(1f, spring(dampingRatio = 1f, stiffness = 26f))
    }
    val side = minOf(width, height * 0.62f) * 0.25f
    Cover(
        song.coverKey, song.coverColor,
        Modifier
            .offset(width / 2 - side / 2, height * 0.335f - side / 2)
            .graphicsLayer {
                val angle = index * 2 * PI.toFloat() / covers.size + show.local * 0.32f
                val near = sin(angle)
                val unit = minOf(width, height * 0.62f).toPx()
                translationX = cos(angle) * unit * 0.39f
                translationY = (near * 0.12f - 0.15f + 0.16f * (1 - out.value)) * unit
                rotationY = -cos(angle) * 38f
                cameraDistance = 9f
                scaleX = 0.84f + 0.20f * near
                scaleY = scaleX
                alpha = if (near < 0 == behind) out.value.coerceIn(0f, 1f) * (0.82f + 0.18f * near) else 0f
                shadowElevation = 18.dp.toPx() * out.value
                shape = RoundedCornerShape(14.dp)
            }
            .size(side),
        shape = RoundedCornerShape(14.dp),
    )
}

/** Gerçek jest, gerçek satır; yalnız sıraya ve beğenilere bir şey yazmaz. */
@Composable
private fun TryRow(song: SongListItem?, onTried: (Int) -> Unit) {
    var liked by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    SwipeRow(
        enabled = true, liked = liked,
        onQueue = { onTried(R.string.welcome_swipe_queued) },
        onLike = { liked = !liked; if (liked) onTried(R.string.welcome_swipe_liked) },
        modifier = Modifier.padding(horizontal = 20.dp).widthIn(max = 560.dp).shadow(24.dp, shape).clip(shape),
        peek = true,
    ) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            // Kartın köşesi 24, boşluk 12.
            Cover(song?.coverKey, song?.coverColor, Modifier.size(56.dp), shape = RoundedCornerShape(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song?.title ?: stringResource(R.string.welcome_swipe_song), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.welcome_swipe_artist), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Dokununca sayfasını açan kart; bittiyse tikli. */
@Composable
private fun ExtraCard(icon: Int, title: String, text: String, done: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().shadow(20.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .clickable(role = Role.Button, onClick = onClick).padding(18.dp, 16.dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Icon(painterResource(if (done) R.drawable.ic_check else icon), null, Modifier.size(26.dp), tint = Color.White)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Dots(step: Int, count: Int = STEPS) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    repeat(count) { i ->
        val width by animateDpAsState(if (i == step) 24.dp else 8.dp, Motion.fastSpatial(), label = "nokta")
        val color by animateColorAsState(Color.White.copy(alpha = if (i == step) 1f else 0.35f), Motion.defaultEffects(), label = "nokta rengi")
        Box(Modifier.width(width.coerceAtLeast(0.dp)).height(8.dp).background(color, CircleShape))
    }
}
