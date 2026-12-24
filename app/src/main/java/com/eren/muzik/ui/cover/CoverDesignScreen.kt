package com.eren.muzik.ui.cover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.components.CoverPalette
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.settings.PageColumn

import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Çalma listesinin kapağı: desen, iki renk, ad, istenirse fotoğraf. Renkler listedeki şarkıların kapaklarından gelir. */
@Composable
fun CoverDesignScreen(playlistId: Long, viewModel: CollectionViewModel, onBack: () -> Unit) = PageColumn(stringResource(R.string.design_cover), onBack) {
    val ref = CollectionRef(CollectionType.PLAYLIST, playlistId.toString())
    val name by remember(playlistId) { viewModel.name(ref) }.collectAsStateWithLifecycle(null)
    val songs by remember(playlistId) { viewModel.songs(ref) }.collectAsStateWithLifecycle(emptyList())
    val files = LocalCovers.current
    val keys = remember(songs) { songs.mapNotNull { it.coverKey }.distinct().take(4) }
    val images by produceState(emptyList<ImageBitmap>(), keys) { value = keys.mapNotNull { read(files.large(it)) } }
    val colors by produceState(NEUTRAL, keys) {
        val own = withContext(Dispatchers.IO) { keys.flatMap { key -> CoverPalette.read(files.small(key)).orEmpty() } }
        // Birbirine çok benzeyenler bir kez.
        value = (own + NEUTRAL).fold(emptyList<Int>()) { kept, color -> if (kept.any { near(it, color) }) kept else kept + color }.take(14)
    }
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    val design = CoverDesign.restore(saved) ?: CoverDesign(CoverPattern.RECORD, colors.first(), colors.first { !near(it, colors.first()) }, text = true)
    fun change(next: CoverDesign) {
        saved = next.save()
    }
    LaunchedEffect(playlistId) { if (saved == null) saved = viewModel.design(playlistId) }
    val photo by produceState<ImageBitmap?>(null, design.photo) { value = design.photo?.let { read(files.large(it)) } }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { viewModel.keepPhoto(uri)?.let { change(design.copy(pattern = CoverPattern.PHOTO, photo = it)) } }
    }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
    val title = remember(name, design.text) {
        val text = name.orEmpty()
        if (!design.text || text.isEmpty()) null
        // Uzun ad küçülür; en çok üç satır.
        else measurer.measure(text, if (text.length > 18) style.copy(fontSize = 34.sp, lineHeight = 36.sp) else style, TextOverflow.Ellipsis, maxLines = 3, constraints = Constraints(maxWidth = 308), density = Density(1f))
    }
    val patterns = CoverPattern.entries.filter { it != CoverPattern.COVERS || images.isNotEmpty() }

    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp)) {
        Design(design, images, photo, title, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp).widthIn(max = 300.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)))
        Heading(R.string.design_pattern)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(patterns, key = { it.name }) { pattern ->
                val isOn = pattern == design.pattern
                Column(
                    Modifier.selectable(isOn, role = Role.RadioButton) {
                        if (pattern == CoverPattern.PHOTO && design.photo == null) pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) else change(design.copy(pattern = pattern))
                    },
                    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                ) {
                    Design(
                        design.copy(pattern = pattern), images, photo, null,
                        Modifier.size(76.dp).then(if (isOn) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(20.dp)) else Modifier).padding(5.dp).clip(RoundedCornerShape(15.dp)),
                    )
                    Text(stringResource(pattern.label), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (design.pattern == CoverPattern.PHOTO) {
            TextButton({ pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.design_photo)) }
        } else {
            Heading(R.string.design_ground)
            Swatches(colors, design.ground, R.string.design_ground) { change(design.copy(ground = it)) }
            if (design.pattern != CoverPattern.COVERS && design.pattern != CoverPattern.PLAIN) {
                Heading(R.string.design_accent)
                Swatches(colors, design.accent, R.string.design_accent) { change(design.copy(accent = it)) }
            }
        }
        Row(
            Modifier.fillMaxWidth().toggleable(design.text, role = Role.Switch) { change(design.copy(text = it)) }.heightIn(min = 56.dp).padding(horizontal = 16.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.design_text), style = MaterialTheme.typography.titleMedium)
            Switch(design.text, null)
        }
        Button(
            {
                scope.launch {
                    val png = withContext(Dispatchers.Default) { render(design, images, photo, title) }
                    viewModel.saveCover(playlistId, png, design.save(), onBack)
                }
            },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 54.dp), design.pattern != CoverPattern.PHOTO || photo != null, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk),
        ) { Text(stringResource(R.string.design_save), style = MaterialTheme.typography.titleMedium) }
        TextButton({ viewModel.saveCover(playlistId, null, null, onBack) }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.design_reset)) }
    }
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Design(design: CoverDesign, covers: List<ImageBitmap>, photo: ImageBitmap?, title: TextLayoutResult?, modifier: Modifier) =
    Canvas(modifier.aspectRatio(1f)) { drawDesign(design, covers, photo, title) }

@Composable
private fun Swatches(colors: List<Int>, chosen: Int, label: Int, onPick: (Int) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(4.dp)) {
    val name = stringResource(label)
    colors.forEachIndexed { i, color ->
        val isOn = color == chosen
        Box(Modifier.size(48.dp).selectable(isOn, role = Role.RadioButton) { onPick(color) }.semantics { contentDescription = "$name ${i + 1}" }, Alignment.Center) {
            Box(
                Modifier.size(42.dp).then(if (isOn) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier).padding(5.dp)
                    .background(Color(color), CircleShape).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
            )
        }
    }
}

private fun render(design: CoverDesign, covers: List<ImageBitmap>, photo: ImageBitmap?, title: TextLayoutResult?): ByteArray {
    val image = ImageBitmap(OUTPUT, OUTPUT)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(OUTPUT.toFloat(), OUTPUT.toFloat())) { drawDesign(design, covers, photo, title) }
    return ByteArrayOutputStream().also { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

private suspend fun read(file: File): ImageBitmap? = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }

private fun near(a: Int, b: Int): Boolean = listOf(16, 8, 0).sumOf { shift -> ((a shr shift and 0xFF) - (b shr shift and 0xFF)).let { it * it } } < 34 * 34

private const val OUTPUT = 1080

/** Listede kapak yokken de seçilecek renk olsun: logonunkiler ve dört düz renk. */
private val NEUTRAL = listOf(0xFF1D1D1F, 0xFFF6F1E7, 0xFFD9432F, 0xFF1F5B4A, 0xFFE9A21C, 0xFF24407A).map { it.toInt() }
