package com.eren.muzik.ui.cover

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import kotlin.random.Random
import com.eren.muzik.ui.components.CoverRecipe
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.components.CoverPalette
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.gesture.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** Alttaki panelde açık olan: bir katmanın ayarları ya da yeni katman seçimi. */
private sealed interface Drawer {
    data object None : Drawer
    data object Labels : Drawer
    data object Images : Drawer
    data object Stickers : Drawer
    data class Settings(val id: Int) : Drawer
}

/**
 * Çalma listesinin kapağını katman katman kurma; bütün ekranı kaplar. [touch] kapalıysa katman parmakla taşınmaz,
 * kaydırıcılarla taşınır.
 */
@Composable
fun CoverStudio(playlistId: Long, viewModel: CollectionViewModel, touch: Boolean, onClose: () -> Unit) {
    val files = LocalCovers.current
    var kept by rememberSaveable(playlistId) { mutableStateOf<String?>(null) }
    var first by rememberSaveable(playlistId) { mutableStateOf<String?>(null) }
    var ready by remember(playlistId) { mutableStateOf<Studio?>(null) }
    LaunchedEffect(playlistId) {
        val ref = CollectionRef(CollectionType.PLAYLIST, playlistId.toString())
        val name = viewModel.name(ref).first().orEmpty()
        val keys = viewModel.songs(ref).first().mapNotNull { it.coverKey?.takeIf(String::isNotEmpty) }.distinct().take(12)
        val own = withContext(Dispatchers.IO) { keys.take(4).flatMap { CoverPalette.read(files.small(it)).orEmpty() } }
        // Birbirine çok benzeyenler bir kez.
        val colors = (own + PALETTE).fold(emptyList<Int>()) { list, color -> if (list.any { near(it, color) }) list else list + color }
        val covers = keys.take(4).mapNotNull { read(files.large(it)) }
        val art = Artwork.restore(kept, name) ?: Artwork.restore(viewModel.design(playlistId), name) ?: Artwork.plain(colors.first(), name, colors.first { !near(it, colors.first()) })
        if (first == null) first = art.save()
        ready = Studio(art, name, colors, keys, covers)
    }
    Box(Modifier.fillMaxSize().background(NIGHT).pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val studio = ready
            BackHandler(studio == null, onClose)
            if (studio != null) Workshop(studio, playlistId, viewModel, touch, { studio.art.save() != first }, { kept = it }, onClose)
        }
    }
}

/** Düzenleyicinin durumu. [covers] listedeki şarkıların kapakları; yan yana dizilen dördü önceden okunur. */
private class Studio(start: Artwork, val name: String, val colors: List<Int>, val keys: List<String>, val covers: List<ImageBitmap>) {
    private val history = ArtHistory(start)
    private var tick by mutableIntStateOf(0)
    val images = mutableStateMapOf<String, ImageBitmap>()
    var drawer by mutableStateOf<Drawer>(Drawer.None)

    val art: Artwork get() = tick.let { history.now }
    val canUndo: Boolean get() = tick.let { history.canUndo }
    val canRedo: Boolean get() = tick.let { history.canRedo }
    val chosen: Layer? get() = (drawer as? Drawer.Settings)?.let { art.find(it.id) }

    fun change(next: Artwork, step: String? = null) {
        history.change(next, step)
        tick++
    }

    fun settle() = history.settle()

    fun add(layer: Layer) {
        val id = art.nextId
        change(art.add(layer))
        if (art.find(id) != null) drawer = Drawer.Settings(id)
    }

    fun undo() = step { history.undo() }
    fun redo() = step { history.redo() }

    private fun step(move: () -> Unit) {
        move()
        tick++
        if (drawer is Drawer.Settings && chosen == null) drawer = Drawer.None
    }
}

@Composable
private fun Workshop(studio: Studio, playlistId: Long, viewModel: CollectionViewModel, touch: Boolean, changed: () -> Boolean, onKeep: (String) -> Unit, onClose: () -> Unit) {
    val files = LocalCovers.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val measurer = rememberTextMeasurer(48)
    val family = MaterialTheme.typography.headlineLarge.fontFamily
    val art = studio.art
    val graphics = rememberGraphicsLayer()
    val kit = ArtKit(studio.images, studio.covers, measurer, family)
    var leaving by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // Ekran dönerse kaldığı yerden sürer.
    LaunchedEffect(art) { onKeep(art.save()) }
    LaunchedEffect(art) { art.layers.filter { it.kind == LayerKind.IMAGE && it.text !in studio.images }.map { it.text }.distinct().forEach { key -> read(files.large(key))?.let { studio.images[key] = it } } }

    fun leave() {
        if (studio.drawer != Drawer.None) studio.drawer = Drawer.None else if (changed()) leaving = true else onClose()
    }
    BackHandler(onBack = ::leave)
    val target = remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val key = viewModel.keepPhoto(uri)
            failed = key == null
            if (key != null) studio.place(key, target.value)
        }
    }
    fun gallery(replace: Int?) {
        target.value = replace
        pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    }

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding()) {
        val wide = maxWidth > maxHeight
        val side = if (wide) minOf(maxHeight - 216.dp - WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), maxWidth * 0.46f) else minOf(maxWidth - 32.dp, maxHeight * 0.44f)
        val bar = @Composable {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ if (changed()) leaving = true else onClose() }) { Text(stringResource(R.string.cancel), color = Color.White, style = MaterialTheme.typography.titleSmall) }
                Text(stringResource(R.string.studio_title), Modifier.weight(1f).semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(
                    {
                        haptics.confirm()
                        saving = true
                        scope.launch {
                            val image = render(graphics, art, kit)
                            val png = withContext(Dispatchers.Default) { ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }
                            viewModel.saveCover(playlistId, png, art.save(), onClose)
                        }
                    },
                    enabled = !saving,
                ) { Text(stringResource(R.string.studio_save), color = SAVE.copy(alpha = if (saving) 0.4f else 1f), style = MaterialTheme.typography.titleMedium) }
            }
        }
        val board = @Composable {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Board(studio, kit, touch, Modifier.size(side))
                Row(Modifier.then(if (wide) Modifier.size(side, 64.dp) else Modifier.fillMaxWidth()).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(R.drawable.ic_undo, stringResource(R.string.studio_undo), { if (studio.canUndo) { haptics.click(); studio.undo() } }, tint = Color.White.copy(alpha = if (studio.canUndo) 1f else 0.35f))
                    IconAction(R.drawable.ic_redo, stringResource(R.string.studio_redo), { if (studio.canRedo) { haptics.click(); studio.redo() } }, tint = Color.White.copy(alpha = if (studio.canRedo) 1f else 0.35f))
                    Strip(studio, kit, Modifier.weight(1f))
                }
            }
        }
        val panel = @Composable { modifier: Modifier ->
            Column(modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
                when (val open = studio.drawer) {
                    Drawer.None -> {
                        Hint(stringResource(R.string.studio_start))
                        if (touch) Hint(stringResource(R.string.studio_drag))
                    }
                    Drawer.Labels -> Labels(studio)
                    Drawer.Images -> Images(studio, kit, failed) { gallery(null) }
                    Drawer.Stickers -> Stickers(studio)
                    is Drawer.Settings -> art.find(open.id)?.let { layer -> key(layer.id) { LayerSettings(studio, layer, kit, { gallery(layer.id) }) } }
                }
                if (art.layers.size >= Artwork.MOST) Hint(stringResource(R.string.studio_full, Artwork.MOST))
            }
        }
        val tools = @Composable {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(PANEL).navigationBarsPadding().padding(3.dp, 8.dp)) {
                val open = studio.drawer
                val kind = studio.chosen?.kind
                Tool(R.drawable.ic_label, R.string.studio_label, open == Drawer.Labels || kind == LayerKind.LABEL, Modifier.weight(1.06f)) { studio.drawer = Drawer.Labels }
                Tool(R.drawable.ic_letter, R.string.studio_text, kind == LayerKind.TEXT, Modifier.weight(0.9f)) { studio.add(Artwork.words(studio.name.ifBlank { "Aa" }, inkOn(art.ground.color))) }
                Tool(R.drawable.ic_image, R.string.studio_image, open == Drawer.Images || kind == LayerKind.IMAGE, Modifier.weight(1f)) { studio.drawer = Drawer.Images }
                Tool(R.drawable.ic_stripes, R.string.studio_ground, kind == LayerKind.GROUND, Modifier.weight(1f)) { studio.drawer = Drawer.Settings(art.ground.id) }
                Tool(R.drawable.ic_sticker, R.string.studio_sticker, open == Drawer.Stickers || kind == LayerKind.STICKER, Modifier.weight(1.2f)) { studio.drawer = Drawer.Stickers }
            }
        }
        Column(Modifier.fillMaxSize()) {
            bar()
            if (wide) Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(20.dp)) {
                board()
                panel(Modifier.weight(1f).fillMaxHeight())
            } else {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { board() }
                panel(Modifier.weight(1f).fillMaxWidth())
            }
            tools()
        }
    }
    if (leaving) AlertDialog(
        { leaving = false },
        { TextButton(onClose) { Text(stringResource(R.string.studio_leave)) } },
        dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.studio_stay)) } },
        title = { Text(stringResource(R.string.studio_leave_title)) }, text = { Text(stringResource(R.string.studio_leave_text)) },
    )
}

/** Resmi yeni katman yapar ya da [replace] katmanının resmini değiştirir. */
private fun Studio.place(key: String, replace: Int?) {
    val old = art.find(replace)
    if (old != null) change(art.change(old.copy(text = key))) else add(Layer(0, LayerKind.IMAGE, ImageShape.PLAIN.name, key, size = FULL))
}

@Composable
private fun Hint(text: String) = Text(text, Modifier.fillMaxWidth().padding(horizontal = 24.dp), Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Tool(icon: Int, label: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val tint = if (on) Color.White else Color.White.copy(alpha = 0.72f)
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Color.White.copy(alpha = 0.12f) else Color.Transparent).clickable(role = Role.Button) { haptics.click(); onClick() }.heightIn(min = 60.dp).padding(1.dp, 8.dp),
        Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint)
        Text(stringResource(label), color = tint, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Kapağın kendisi. Dokunulan katman seçilir, sürüklenir; iki parmakla büyür ve döner. Ortaya yaklaşınca oraya oturur. */
@Composable
private fun Board(studio: Studio, kit: ArtKit, touch: Boolean, modifier: Modifier) {
    val haptics = rememberHaptics()
    val latest by rememberUpdatedState(kit)
    var middleX by remember { mutableStateOf(false) }
    var middleY by remember { mutableStateOf(false) }
    val name = stringResource(R.string.studio_canvas)
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).semantics { contentDescription = name }.pointerInput(touch) {
            val side = size.width.toFloat()
            awaitEachGesture {
                val down = awaitFirstDown()
                val slack = 10.dp.toPx()
                fun under(at: Offset) = studio.art.layers.lastOrNull { it.kind != LayerKind.GROUND && !it.hidden && latest.hit(it, at, side, slack) }
                // Seçili katman öncelikli: üstünde başkası dursa da onu taşırsın.
                val before = studio.chosen?.takeIf { it.kind != LayerKind.GROUND }
                val held = before?.takeIf { latest.hit(it, down.position, side, slack * 2) } ?: under(down.position)
                var moved = false
                var gone = Offset.Zero
                var free = held ?: before
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.all { it.changedToUpIgnoreConsumed() || !it.pressed }) break
                    if (!touch) continue
                    val fingers = event.changes.count { it.pressed }
                    val layer = free ?: continue
                    // Boşluğa tek parmak hiçbir şeyi taşımaz; iki parmak seçili olanı büyütür.
                    if (held == null && fingers < 2) continue
                    val pan = event.calculatePan()
                    gone += pan
                    if (!moved) {
                        if (gone.getDistance() < viewConfiguration.touchSlop && fingers < 2) continue
                        moved = true
                        studio.drawer = Drawer.Settings(layer.id)
                    }
                    val zoom = if (fingers > 1 && event.calculateCentroid() != Offset.Unspecified) event.calculateZoom() else 1f
                    val next = layer.copy(
                        x = (layer.x + pan.x / side).coerceIn(0f, 1f), y = (layer.y + pan.y / side).coerceIn(0f, 1f),
                        size = grown(layer, zoom), turn = turned(layer.turn + if (fingers > 1) event.calculateRotation() else 0f),
                    )
                    free = next
                    val onX = abs(next.x - 0.5f) < SNAP
                    val onY = abs(next.y - 0.5f) < SNAP
                    if (onX && !middleX || onY && !middleY) haptics.tick()
                    middleX = onX
                    middleY = onY
                    studio.change(studio.art.change(next.copy(x = if (onX) 0.5f else next.x, y = if (onY) 0.5f else next.y, turn = straight(next.turn))), "parmak ${next.id}")
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
                middleX = false
                middleY = false
                studio.settle()
                if (!moved) {
                    // Aynı yere yeniden dokunmak alttakini seçer.
                    val all = studio.art.layers.filter { it.kind != LayerKind.GROUND && !it.hidden && latest.hit(it, down.position, side, slack) }.reversed()
                    val at = all.indexOfFirst { it.id == before?.id }
                    val found = if (all.isEmpty()) null else all[(at + 1) % all.size]
                    studio.drawer = found?.let { Drawer.Settings(it.id) } ?: Drawer.None
                    haptics.click()
                }
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawArtwork(studio.art, kit)
            studio.chosen?.takeIf { it.kind != LayerKind.GROUND }?.let { drawFrame(it, kit) }
            val line = 1.5.dp.toPx()
            if (middleX) drawLine(Color.White, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), line)
            if (middleY) drawLine(Color.White, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), line)
        }
    }
}

/** Seçili katmanın çerçevesi: açık ve koyu zeminde görünsün diye iki renkli. */
private fun DrawScope.drawFrame(layer: Layer, kit: ArtKit) {
    val own = kit.sizeOf(layer, size.width / DESIGN_SIDE)
    val room = 6.dp.toPx()
    withTransform({
        translate(layer.x * size.width - own.width / 2, layer.y * size.height - own.height / 2)
        rotate(layer.turn, Offset(own.width / 2, own.height / 2))
    }) {
        val frame = Size(own.width + 2 * room, own.height + 2 * room)
        drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(-room, -room), frame, CornerRadius(room), Stroke(4.dp.toPx()))
        drawRoundRect(Color.White, Offset(-room, -room), frame, CornerRadius(room), Stroke(1.8.dp.toPx()))
    }
}

/** Bütün katmanlar, en üstteki solda. */
@Composable
private fun Strip(studio: Studio, kit: ArtKit, modifier: Modifier) {
    val list = stringResource(R.string.studio_layers)
    LazyRow(modifier.semantics { contentDescription = list }, contentPadding = PaddingValues(8.dp, 0.dp, 12.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(studio.art.layers.reversed(), key = { it.id }) { layer ->
            val on = studio.chosen?.id == layer.id
            val name = title(layer)
            Box(Modifier.animateItem().size(48.dp).selectable(on, role = Role.Tab) { studio.drawer = if (on) Drawer.None else Drawer.Settings(layer.id) }.semantics { contentDescription = name }, Alignment.Center) {
                Canvas(Modifier.size(44.dp).then(if (on) Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier).padding(4.dp).clip(RoundedCornerShape(9.dp)).background(PANEL)) {
                    // Küçük karede katman ortada ve büyük durur.
                    val shown = if (layer.kind == LayerKind.GROUND) layer else layer.copy(
                        x = 0.5f, y = 0.5f, turn = 0f, alpha = 1f, extra = false, size = when (layer.kind) { LayerKind.STICKER -> 0.75f; LayerKind.IMAGE -> 0.55f; LayerKind.LABEL -> 1f; else -> 0.9f },
                        text = if (layer.kind == LayerKind.TEXT) layer.text.trim().take(2) else if (layer.kind == LayerKind.LABEL) layer.text.take(4) else layer.text, color = if (layer.kind != LayerKind.IMAGE && layer.color == DARK_INK) WHITE_INK else layer.color,
                    )
                    drawLayer(shown, kit)
                    if (layer.hidden) drawRect(PANEL.copy(alpha = 0.78f))
                }
                if (layer.hidden) Icon(painterResource(R.drawable.ic_eye_off), null, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun title(layer: Layer): String = when (layer.kind) {
    LayerKind.TEXT, LayerKind.LABEL -> layer.text.trim().replace('\n', ' ').ifEmpty { stringResource(layer.kind.label) }
    LayerKind.STICKER -> stringResource((Sticker.entries.find { it.name == layer.style } ?: Sticker.HEART).label)
    else -> stringResource(layer.kind.label)
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), Modifier.padding(horizontal = 20.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Labels(studio: Studio) {
    Heading(R.string.studio_label)
    val own = stringResource(R.string.studio_own_label)
    FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        (stringArrayResource(R.array.studio_labels).toList() + own).forEach { text ->
            Pill(text, false) { studio.add(Layer(0, LayerKind.LABEL, LabelStyle.FILLED.name, if (text == own) "" else text, inkOn(studio.art.ground.color), x = 0.5f, y = 0.86f, size = 0.25f)) }
        }
    }
}

@Composable
private fun Images(studio: Studio, kit: ArtKit, failed: Boolean, onGallery: () -> Unit) {
    val files = LocalCovers.current
    Heading(R.string.studio_image)
    Row(Modifier.padding(horizontal = 16.dp)) { Pill(stringResource(R.string.cover_gallery), true, onGallery) }
    if (failed) Hint(stringResource(R.string.studio_photo_failed))
    if (studio.keys.isEmpty()) return
    LaunchedEffect(Unit) { studio.keys.filter { it !in studio.images }.forEach { key -> read(files.large(key))?.let { studio.images[key] = it } } }
    Heading(R.string.cover_from_song)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(studio.keys, key = { it }) { key ->
            val name = stringResource(R.string.studio_color_at, stringResource(R.string.studio_image), studio.keys.indexOf(key) + 1)
            Canvas(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { studio.place(key, null) }.semantics { contentDescription = name }) {
                drawLayer(Layer(0, LayerKind.IMAGE, ImageShape.PLAIN.name, key, size = FULL), kit)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Stickers(studio: Studio) {
    Heading(R.string.studio_sticker)
    val color = if (inkOn(studio.art.ground.color) == WHITE_INK) WHITE_INK else DARK_INK
    StickerGrid(null) { studio.add(Layer(0, LayerKind.STICKER, it.name, color = color, y = 0.3f, size = 0.3f)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StickerGrid(chosen: String?, onPick: (Sticker) -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
    Sticker.entries.forEach { sticker ->
        val on = sticker.name == chosen
        val name = stringResource(sticker.label)
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Color.White else PANEL).selectable(on, role = Role.RadioButton) { onPick(sticker) }.semantics { contentDescription = name }.padding(13.dp).drawBehind {
                drawSticker(sticker, size.width, if (on) Color(DARK_INK) else Color.White, false)
            },
        )
    }
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.clip(CircleShape).background(if (on) Color.White else PANEL).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center,
) { Text(text, color = if (on) Color(DARK_INK) else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1) }

/** Seçili katmanın ayarları. */
@Composable
private fun LayerSettings(studio: Studio, layer: Layer, kit: ArtKit, onPhoto: () -> Unit) {
    val haptics = rememberHaptics()
    fun change(next: Layer, step: String? = null) = studio.change(studio.art.change(next), step?.let { "$it ${layer.id}" })
    val ground = layer.kind == LayerKind.GROUND
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title(layer), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconAction(if (layer.hidden) R.drawable.ic_eye_off else R.drawable.ic_eye, stringResource(if (layer.hidden) R.string.studio_show else R.string.studio_hide), { haptics.click(); change(layer.copy(hidden = !layer.hidden)) })
        if (!ground) {
            listOf(true to R.drawable.ic_layer_up, false to R.drawable.ic_layer_down).forEach { (up, icon) ->
                val can = studio.art.canMove(layer.id, up)
                IconAction(icon, stringResource(if (up) R.string.studio_up else R.string.studio_down), { if (can) { haptics.click(); studio.change(studio.art.move(layer.id, up)) } }, tint = Color.White.copy(alpha = if (can) 1f else 0.35f))
            }
            IconAction(R.drawable.ic_copy, stringResource(R.string.studio_copy), {
                haptics.click()
                val id = studio.art.nextId
                studio.change(studio.art.copy(layer.id))
                if (studio.art.find(id) != null) studio.drawer = Drawer.Settings(id)
            })
            IconAction(R.drawable.ic_trash, stringResource(R.string.studio_delete), { haptics.click(); studio.change(studio.art.remove(layer.id)); studio.drawer = Drawer.None })
        }
    }
    when (layer.kind) {
        LayerKind.GROUND -> {
            Heading(R.string.studio_pattern)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CoverPattern.entries.filter { it != CoverPattern.COVERS || kit.covers.isNotEmpty() }, key = { it.name }) { pattern ->
                    val on = pattern.name == layer.style
                    // Hazır zemin ilk seçildiğinde listenin adından çıkan kapaktır.
                    val next = layer.copy(style = pattern.name, second = distinct(layer, studio.colors), text = if (pattern == CoverPattern.READY) layer.text.ifEmpty { CoverRecipe.of(studio.name).save() } else layer.text)
                    Column(Modifier.selectable(on, role = Role.RadioButton) { haptics.click(); change(next) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(66.dp).then(if (on) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(19.dp)) else Modifier).padding(5.dp).clip(RoundedCornerShape(14.dp))) {
                            drawLayer(next.copy(hidden = false), kit)
                        }
                        Text(stringResource(pattern.label), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (layer.style == CoverPattern.READY.name) {
                val recipe = remember(layer.text) { CoverRecipe.restore(layer.text) ?: CoverRecipe.of(layer.text) }
                ReadySettings(recipe, studio) { next, step -> change(layer.copy(text = next.save()), step) }
                return
            }
            if (layer.style != CoverPattern.COVERS.name || layer.alpha < 1f) Swatches(studio.colors, layer.color, R.string.studio_color) { change(layer.copy(color = it)) }
            if (layer.style != CoverPattern.PLAIN.name) {
                if (layer.style != CoverPattern.COVERS.name) Swatches(studio.colors, layer.second, R.string.studio_pattern_color) { change(layer.copy(second = it)) }
                Percent(R.string.studio_strength, layer.alpha, studio) { change(layer.copy(alpha = it), "güç") }
            }
            if (layer.style == CoverPattern.BLEND.name || layer.style == CoverPattern.GLOW.name) Degrees(R.string.studio_angle, layer.turn, studio) { change(layer.copy(turn = it), "yön") }
            return
        }
        LayerKind.TEXT, LayerKind.LABEL -> {
            val label = layer.kind == LayerKind.LABEL
            TextField(
                layer.text, { change(layer.copy(text = it.take(if (label) 24 else 120)), "yazı") }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text(stringResource(R.string.studio_words)) },
                singleLine = label, maxLines = 4, shape = RoundedCornerShape(22.dp),
                colors = TextFieldDefaults.colors(focusedContainerColor = PANEL, unfocusedContainerColor = PANEL, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
            )
            if (label) Choices(LabelStyle.entries.map { it.name to it.label }, layer.style) { change(layer.copy(style = it)) }
            else Choices(Face.entries.map { it.name to it.label }, layer.style) { change(layer.copy(style = it)) }
            Swatches(studio.colors, layer.color, R.string.studio_color) { change(layer.copy(color = it)) }
        }
        LayerKind.IMAGE -> {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(R.string.studio_change_photo), false, onPhoto)
                Pill(stringResource(R.string.studio_fill), false) {
                    // Kısa kenar kapağın kenarına yetene dek büyür.
                    val image = kit.images[layer.text]
                    val long = if (image == null) 1f else maxOf(image.width, image.height).toFloat() / minOf(image.width, image.height)
                    change(layer.copy(style = ImageShape.PLAIN.name, x = 0.5f, y = 0.5f, turn = 0f, size = ((DESIGN_SIDE * long + 1f - 30f) / 528f).coerceIn(FULL, 1f)))
                }
            }
            Choices(ImageShape.entries.map { it.name to it.label }, layer.style) { change(layer.copy(style = it)) }
        }
        LayerKind.STICKER -> Swatches(studio.colors, layer.color, R.string.studio_color) { change(layer.copy(color = it)) }
    }
    Percent(R.string.studio_size, layer.size, studio) { change(layer.copy(size = it), "boy") }
    Degrees(R.string.studio_turn, layer.turn, studio) { change(layer.copy(turn = it), "dönüş") }
    Percent(R.string.studio_alpha, layer.alpha, studio) { change(layer.copy(alpha = it), "görünürlük") }
    Percent(R.string.studio_x, layer.x, studio) { change(layer.copy(x = it), "x") }
    Percent(R.string.studio_y, layer.y, studio) { change(layer.copy(y = it), "y") }
    Row(Modifier.padding(horizontal = 16.dp)) { Pill(stringResource(R.string.studio_center), false) { haptics.click(); change(layer.copy(x = 0.5f, y = 0.5f)) } }
    if (layer.kind != LayerKind.LABEL) Row(
        Modifier.fillMaxWidth().toggleable(layer.extra, role = Role.Switch) { haptics.click(); change(layer.copy(extra = it)) }.heightIn(min = 52.dp).padding(horizontal = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text(stringResource(if (layer.kind == LayerKind.STICKER) R.string.studio_rim else R.string.studio_shadow), style = MaterialTheme.typography.bodyLarge)
        Switch(layer.extra, null)
    }
    if (layer.kind == LayerKind.STICKER) {
        Heading(R.string.studio_look)
        StickerGrid(layer.style) { change(layer.copy(style = it.name)) }
    }
}

/** Hazır kapağın dört katmanı: her biri kapanır, değiştirilir; hepsi birden ya da yalnız renkler karıştırılır. */
@Composable
private fun ReadySettings(recipe: CoverRecipe, studio: Studio, onChange: (CoverRecipe, String?) -> Unit) {
    val haptics = rememberHaptics()
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        // Öğe kapalıysa karıştırınca da kapalı kalır.
        fun fresh() = CoverRecipe.of(Random.nextLong().toString()).let { if (recipe.element == CoverRecipe.OFF) it else it.copy(element = Random.nextInt(CoverRecipe.MANY)) }
        Pill(stringResource(R.string.ready_shuffle), true) { haptics.click(); onChange(fresh(), null) }
        Pill(stringResource(R.string.ready_colors), false) { haptics.click(); fresh().let { onChange(recipe.copy(hue = it.hue, scheme = it.scheme, light = it.light), null) } }
    }
    val parts = listOf(
        Triple(R.string.ready_ground, recipe.ground) { at: Int -> recipe.copy(ground = at) }, Triple(R.string.ready_line, recipe.line) { at: Int -> recipe.copy(line = at) },
        Triple(R.string.ready_element, recipe.element) { at: Int -> recipe.copy(element = at) }, Triple(R.string.ready_speck, recipe.speck) { at: Int -> recipe.copy(speck = at) },
    )
    parts.forEach { (label, at, with) ->
        val name = stringResource(label)
        val off = at == CoverRecipe.OFF
        fun step(by: Int) = onChange(with(((if (off) 0 else at) + by).mod(CoverRecipe.MANY)), null)
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge)
                Text(if (off) stringResource(R.string.ready_off) else stringResource(R.string.ready_at, at + 1, CoverRecipe.MANY), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
            }
            IconAction(if (off) R.drawable.ic_eye_off else R.drawable.ic_eye, stringResource(if (off) R.string.ready_show else R.string.ready_hide, name), { haptics.click(); onChange(with(if (off) Random.nextInt(CoverRecipe.MANY) else CoverRecipe.OFF), null) })
            IconAction(R.drawable.ic_back, stringResource(R.string.ready_before, name), { haptics.click(); step(-1) })
            IconAction(R.drawable.ic_forward, stringResource(R.string.ready_next, name), { haptics.click(); step(1) })
            IconAction(R.drawable.ic_shuffle, stringResource(R.string.ready_random, name), { haptics.click(); onChange(with(Random.nextInt(CoverRecipe.MANY)), null) })
        }
    }
    Percent(R.string.ready_hue, recipe.hue, studio) { onChange(recipe.copy(hue = it), "ton") }
    if (recipe.element != CoverRecipe.OFF) Percent(R.string.ready_element_size, recipe.elementSize, studio) { onChange(recipe.copy(elementSize = it), "öğe boyu") }
    if (recipe.line != CoverRecipe.OFF) Percent(R.string.ready_line_force, recipe.lineForce, studio) { onChange(recipe.copy(lineForce = it), "çizgi gücü") }
    if (recipe.speck != CoverRecipe.OFF) Percent(R.string.ready_speck_force, recipe.speckForce, studio) { onChange(recipe.copy(speckForce = it), "parçacık gücü") }
}

/** Desen zeminle aynı renkse görünmez; o zaman ilk farklı renk. */
private fun distinct(layer: Layer, colors: List<Int>): Int = if (near(layer.color, layer.second)) colors.first { !near(it, layer.color) } else layer.second

@Composable
private fun Choices(all: List<Pair<String, Int>>, chosen: String, onPick: (String) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
    val haptics = rememberHaptics()
    all.forEach { (name, label) -> Pill(stringResource(label), name == chosen) { haptics.click(); onPick(name) } }
}

@Composable
private fun Swatches(colors: List<Int>, chosen: Int, label: Int, onPick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Heading(label)
    val name = stringResource(label)
    val haptics = rememberHaptics()
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp)) {
        // Seçili renk listede yoksa başta durur.
        val all = if (chosen in colors) colors else listOf(chosen) + colors
        items(all.size) { i ->
            val on = all[i] == chosen
            val spoken = stringResource(R.string.studio_color_at, name, i + 1)
            Box(Modifier.size(48.dp).selectable(on, role = Role.RadioButton) { haptics.click(); onPick(all[i]) }.semantics { contentDescription = spoken }, Alignment.Center) {
                Box(Modifier.size(42.dp).then(if (on) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier).padding(5.dp).background(Color(all[i]), CircleShape).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape))
            }
        }
    }
}

@Composable
private fun Percent(title: Int, value: Float, studio: Studio, onChange: (Float) -> Unit) = Dial(title, value, 0f..1f, stringResource(R.string.percent, (value * 100).roundToInt()), studio) { onChange((it * 100).roundToInt() / 100f) }

@Composable
private fun Degrees(title: Int, value: Float, studio: Studio, onChange: (Float) -> Unit) = Dial(title, value, -180f..180f, stringResource(R.string.studio_degrees, value.roundToInt()), studio) { onChange(straight(it.roundToInt().toFloat())) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dial(title: Int, value: Float, range: ClosedFloatingPointRange<Float>, text: String, studio: Studio, onChange: (Float) -> Unit) = Column(Modifier.padding(horizontal = 20.dp)) {
    val name = stringResource(title)
    val state = remember { SliderState(value, 0, range) }
    // Parmakla taşınınca ya da geri alınınca kaydırıcı da yerine gider; kendi yuvarlaması onu geri çekmez.
    SideEffect { if (abs(state.value - value) > (range.endInclusive - range.start) * 0.0078f) state.value = value }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
    }
    Slider(
        state, { state.value = it; onChange(it) }, Modifier.semantics { contentDescription = name }, onValueChangeFinished = studio::settle,
        thumb = { Box(Modifier.size(20.dp).background(Color.White, CircleShape)) },
        track = {
            SliderDefaults.Track(
                it, Modifier.heightIn(max = 8.dp), colors = SliderDefaults.colors(activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.2f)), drawStopIndicator = {}, thumbTrackGapSize = 0.dp,
            )
        },
    )
}

/** [zoom] katmanın ekrandaki boyunu büyütür; [Layer.size] doğrusal ama sıfırdan başlamaz. */
internal fun grown(layer: Layer, zoom: Float): Float {
    val (least, span) = when (layer.kind) { LayerKind.TEXT -> 14f to 130f; LayerKind.LABEL -> 11f to 44f; LayerKind.STICKER -> 26f to 270f; else -> 30f to 528f }
    return (((least + span * layer.size) * zoom - least) / span).coerceIn(0f, 1f)
}

internal fun turned(angle: Float): Float = ((angle + 180f) % 360f + 360f) % 360f - 180f

/** Düze yakınsa düz durur. */
internal fun straight(angle: Float): Float = listOf(-180f, -90f, 0f, 90f, 180f).find { abs(angle - it) < 2.5f } ?: angle

/** Hazır zemin yalnız ekran kartında çizilebildiği için resim de orada çizilip geri okunur. */
private suspend fun render(layer: GraphicsLayer, art: Artwork, kit: ArtKit): Bitmap {
    layer.record(Density(1f), LayoutDirection.Ltr, IntSize(OUTPUT, OUTPUT)) { drawArtwork(art, kit) }
    return layer.toImageBitmap().asAndroidBitmap()
}

private suspend fun read(file: File): ImageBitmap? = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }

private fun near(a: Int, b: Int): Boolean = listOf(16, 8, 0).sumOf { shift -> ((a shr shift and 0xFF) - (b shr shift and 0xFF)).let { it * it } } < 30 * 30

private const val OUTPUT = 1080
private const val SNAP = 0.018f
private val NIGHT = Color(0xFF131316)
private val PANEL = Color(0xFF242428)

/** Kaydet yazısı; koyu zeminde okunur. */
private val SAVE = Color(0xFFFF8FA6)

/** Listenin kapaklarından gelenlerin ardındaki hazır renkler. */
private val PALETTE = listOf(
    0xFFF27400, 0xFFFFFFFF, 0xFF1D1D1F, 0xFFF6F1E7, 0xFFE4305A, 0xFFFF6F91, 0xFFB3123E, 0xFFFFB020, 0xFFFFE066, 0xFF1FA971, 0xFF0F5C4A, 0xFFB8F0C8, 0xFF16B5C9, 0xFF2F6BFF, 0xFF16275C, 0xFFA9C8FF, 0xFF7B4DFF, 0xFF3B1E78, 0xFFD9C2FF, 0xFF8A4B2A,
    0xFFD8B48A, 0xFF8E8E96,
).map { it.toInt() }
