package com.eren.muzik.ui.tablet.looks

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.tablet.LargeLook
import com.eren.muzik.ui.tablet.TabletShape

/** Açık katlanabilir ve tablet: seçilen düzen. Masada yarı açıkken hepsi [Desk]'tir. [dj] DJ sayfası açıkken alt yarısı. */
@Composable
internal fun LargeScreen(look: LargeLook, parts: LookParts, dj: (@Composable (Modifier) -> Unit)?) {
    if (parts.shape == TabletShape.TABLETOP) return Desk(parts, dj, if (look == LargeLook.RULER) ({ place -> Ruler(parts, place.height(70.dp)) }) else null)
    when (look) {
        LargeLook.PAGES -> PagesLook(parts)
        LargeLook.SLEEVE -> SleeveLook(parts)
        LargeLook.ROW -> RowLook(parts)
        LargeLook.EVENING -> EveningLook(parts)
        LargeLook.RULER -> RulerLook(parts)
    }
}

/** Sayfanın altında düzenin örttüğü yer; listeler bu kadar boşlukla biter. */
internal val LargeLook.bottomSpace: Dp get() = when (this) {
    LargeLook.PAGES -> 8.dp
    // Sayfa kapağın üstünde biter; geniş tablette sekmelerin altında kalır.
    LargeLook.SLEEVE -> 90.dp
    LargeLook.ROW -> 16.dp
    LargeLook.EVENING -> 96.dp
    LargeLook.RULER -> 16.dp
}
