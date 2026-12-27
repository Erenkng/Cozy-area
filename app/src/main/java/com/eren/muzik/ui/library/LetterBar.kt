package com.eren.muzik.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.launch

/** Satırların sağında harf çubuğuna ayrılan yer. */
val LetterBarWidth = 22.dp

/**
 * Uzun listede hızlı gezinme: parmağı harflerin üstünde kaydırınca liste o harfe atlar, yanında harf büyür.
 * Ekran okuyucuya gösterilmez; aynı iş için arama var. [headerItems] listenin başındaki şarkı olmayan satırlar.
 */
@Composable
fun LetterBar(letters: List<Pair<String, Int>>, list: LazyListState, headerItems: Int, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val current by rememberUpdatedState(letters)
    var touched by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf("") }
    var touchY by remember { mutableFloatStateOf(0f) }
    // Parmak yokken ekranda görünen ilk şarkının harfi parlar.
    val visible by remember {
        derivedStateOf { current.lastOrNull { it.second <= list.firstVisibleItemIndex - headerItems + 1 }?.first }
    }
    Box(modifier.fillMaxHeight().clearAndSetSemantics {}, contentAlignment = Alignment.TopEnd) {
        Column(
            Modifier
                .fillMaxHeight()
                .width(LetterBarWidth + 6.dp)
                .pointerInput(headerItems) {
                    awaitEachGesture {
                        fun at(y: Float) {
                            touchY = y
                            val index = (y / size.height * current.size).toInt().coerceIn(0, current.lastIndex.coerceAtLeast(0))
                            val (letter, first) = current.getOrNull(index) ?: return
                            if (letter == touched) return
                            touched = letter
                            shown = letter
                            haptics.tick()
                            scope.launch { list.scrollToItem(first + headerItems) }
                        }
                        val down = awaitFirstDown()
                        down.consume()
                        try {
                            at(down.position.y)
                            drag(down.id) { change ->
                                change.consume()
                                at(change.position.y)
                            }
                        } finally {
                            touched = null
                        }
                    }
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEach { (letter, _) ->
                val active = letter == (touched ?: visible)
                Text(
                    letter,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                    textAlign = TextAlign.Center,
                )
            }
        }
        AnimatedVisibility(
            touched != null,
            Modifier.offset { IntOffset(-(LetterBarWidth + 22.dp).roundToPx(), (touchY - 32.dp.toPx()).toInt().coerceAtLeast(0)) },
            enter = fadeIn(Motion.fade()) + scaleIn(Motion.fastSpatial(), 0.6f),
            exit = fadeOut(Motion.fade()) + scaleOut(Motion.fade(), 0.8f),
        ) {
            Box(
                // Harfe doğru sivrilen damla.
                Modifier.size(64.dp).background(MaterialTheme.colorScheme.primary, CircleShape.copy(bottomEnd = RoundedCornerShape(10.dp).bottomEnd)),
                contentAlignment = Alignment.Center,
            ) {
                Text(shown, Modifier.padding(2.dp), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}
