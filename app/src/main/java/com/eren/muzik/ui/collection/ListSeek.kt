package com.eren.muzik.ui.collection

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.components.HERO_BAR
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.motion.Motion

/**
 * Liste sayfasının tepesinde gizli duran arama. En üstteyken aşağı çekince [shown] kadar açılır; yarıyı geçince bırakılırsa
 * açık kalır, geçmezse kapanır. Liste yukarı kayarken önce arama kapanır. [full] açıkken kapladığı yer, piksel.
 */
@Stable
class SeekPull(private val full: Float, private val haptics: Haptics?, open: Boolean = false) : NestedScrollConnection {
    var shown by mutableFloatStateOf(if (open) full else 0f)
        private set

    /** Yazılırken çekerek kapanmaz. */
    var held by mutableStateOf(open)
    var enabled by mutableStateOf(true)
    val part: Float get() = (shown / full).coerceIn(0f, 1f)

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (held || shown <= 0f || available.y >= 0f) return Offset.Zero
        val before = shown
        shown = (shown + available.y).coerceAtLeast(0f)
        return Offset(0f, shown - before)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Yalnız parmak açar: hızla tepeye kayan liste aramayı da açmasın.
        if (held || !enabled || available.y <= 0f || source != NestedScrollSource.UserInput || shown >= full) return Offset.Zero
        val before = shown
        shown = (shown + available.y * FEEL).coerceAtMost(full)
        if (before < full / 2 && shown >= full / 2) haptics?.tick()
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (held || shown <= 0f || shown >= full) return Velocity.Zero
        slide(rest(available.y))
        return Velocity(0f, available.y)
    }

    /** Bırakılınca varacağı yer; [speed] aşağı artı, piksel/saniye. */
    internal fun rest(speed: Float): Float = if (shown >= full / 2 && speed > -FLING) full else 0f

    suspend fun open() = slide(full)
    suspend fun close() = slide(0f)

    private suspend fun slide(to: Float) {
        if (Motion.enabled) Animatable(shown).animateTo(to, Motion.defaultSpatial()) { shown = value.coerceIn(0f, full) }
        shown = to
    }

    private companion object {
        /** Çekerken hafif direnç. */
        const val FEEL = 0.62f
        const val FLING = 900f
    }
}

/** [text] null ise daha dokunulmamıştır. Dokununca ya da [onOpen] ile yazmaya geçer; "Vazgeç" listeyi geri getirir. */
@Composable
fun SeekField(pull: SeekPull, text: String?, onText: (String) -> Unit, onOpen: () -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val writing = text != null
    LaunchedEffect(writing) { if (writing) focus.requestFocus() else manager.clearFocus() }
    val hidden by remember(pull) { derivedStateOf { pull.part <= 0.02f } }
    if (hidden && !writing) return
    // Yazmaya geçince geri düğmesinin yerine çıkar.
    val lift = animateFloatAsState(if (writing) 1f else 0f, Motion.defaultSpatial(), label = "arama yeri")
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().graphicsLayer {
            val part = if (writing) 1f else pull.part
            alpha = ((part - 0.25f) / 0.75f).coerceIn(0f, 1f)
            // Kapalıyken düğmelerin tam arkasında durur, çekildikçe altlarından iner.
            translationY = (HERO_BAR.toPx() - 8.dp.toPx()) * (1 - lift.value) - (1 - part) * size.height
        }.padding(16.dp, 8.dp, if (writing) 6.dp else 16.dp, 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.30f)).background(Color.White.copy(alpha = 0.17f)).heightIn(min = 48.dp).padding(start = 16.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(19.dp), tint = Color.White.copy(alpha = 0.8f))
            BasicTextField(
                text.orEmpty(), { onText(it.take(60)) }, Modifier.weight(1f).focusRequester(focus).onFocusChanged { if (it.isFocused && !writing) onOpen() },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White), singleLine = true, cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { manager.clearFocus() },
            ) { field ->
                Box(Modifier.heightIn(min = 48.dp), Alignment.CenterStart) {
                    if (text.isNullOrEmpty()) Text(stringResource(R.string.list_seek), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    field()
                }
            }
            if (!text.isNullOrEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { onText("") }, iconSize = 19.dp, tint = Color.White)
        }
        if (writing) TextButton(onClose) { Text(stringResource(R.string.cancel), color = Color.White) }
    }
}
