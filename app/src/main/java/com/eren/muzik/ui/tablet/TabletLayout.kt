package com.eren.muzik.ui.tablet

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalMediaQueryApi
import androidx.compose.ui.UiMediaScope
import androidx.compose.ui.mediaQuery
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R

/** Büyük ekran düzeni; telefonda ve kapalı katlanabilirde null. */
internal enum class TabletShape {
    /** Tablet: yanda sekmeler, sonra katlanabilirdeki gibi yan yana iki eşit sayfa. */
    WIDE,

    /** Dar ve dik tablet: iki sayfa sığmaz, oynatıcı altta bant. */
    PORTRAIT,

    /** Açık katlanabilir: kıvrımın iki yanında telefon genişliğinde iki sayfa. */
    BOOK,

    /** Yarı açık, masada duran katlanabilir: üst yarı bakmak, alt yarı dokunmak için. */
    TABLETOP;

    companion object {
        /**
         * Ölçüler dp. [tabletop] kıvrım yatay ve yarı açık, [book] kıvrım dikey ve yarı açık. [upright] ortadan dikey bir kıvrım
         * geçiyor, düz dursa da: 4:3 açılan geniş katlanabilir tablet sanılırsa sayfalar kıvrımdan bölünmez.
         */
        fun of(width: Float, height: Float, tabletop: Boolean, book: Boolean, upright: Boolean = false): TabletShape? = when {
            upright && width >= 660 && height >= 520 -> BOOK
            minOf(width, height) < 600 -> null
            tabletop -> TABLETOP
            // Kareye yakın geniş ekran yalnız katlanabilirlerde vardır; ikiye bölününce iki yan da telefon eninde kalır.
            book || width >= 660 && width / height in 0.76f..1.22f -> BOOK
            // Sekmelerden kalan yer ikiye bölününce iki yan da telefon eninde kalmalı.
            width >= 780 -> WIDE
            else -> PORTRAIT
        }
    }
}

/** Ekranın düzeni; telefonda null. */
internal val LocalTabletShape = staticCompositionLocalOf<TabletShape?> { null }

@Composable
internal fun rememberTabletShape(): TabletShape? {
    val size = LocalWindowInfo.current.containerSize
    val tabletop = rememberTabletop()
    val book = rememberBook()
    val upright = rememberUpright()
    return with(LocalDensity.current) { TabletShape.of(size.width.toDp().value, size.height.toDp().value, tabletop, book, upright) }
}

/** Pencerenin ortasından dikey kıvrım geçiyor mu? Sistem kıvrımı bildirmezse menteşesi olan geniş ekranda öyle sayılır. */
@OptIn(ExperimentalMediaQueryApi::class)
@Composable
private fun rememberUpright(): Boolean {
    val context = LocalContext.current
    val hinge = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE) }
    val size = LocalWindowInfo.current.containerSize
    val folds = mediaQuery { windowPosture.folds.isNotEmpty() }
    val vertical = mediaQuery { windowPosture.folds.any { it.orientation == UiMediaScope.FoldOrientation.Vertical } }
    return vertical || hinge && !folds && size.width > size.height * 1.22f
}

/** Kıvrım yatay ve ekran yarı açık mı? */
@OptIn(ExperimentalMediaQueryApi::class)
@Composable
internal fun rememberTabletop(): Boolean = mediaQuery { windowPosture.isTabletop }

@OptIn(ExperimentalMediaQueryApi::class)
@Composable
private fun rememberBook(): Boolean = mediaQuery { windowPosture.folds.any { it.state == UiMediaScope.FoldState.HalfOpened && it.orientation == UiMediaScope.FoldOrientation.Vertical } }

/** Oynatıcının yanında ne açık. [COVER] yalnız masada: öteki düzenlerde kapak zaten oynatıcıdadır. */
internal enum class StageView(val label: Int) {
    COVER(R.string.stage_cover), LYRICS(R.string.stage_lyrics), QUEUE(R.string.queue);

    companion object {
        fun on(shape: TabletShape?): List<StageView> = if (shape == TabletShape.TABLETOP) entries else listOf(LYRICS, QUEUE)

        /** Masadan kalkınca kapak kendi yarısına döner, yeri söze kalır. */
        fun shown(view: StageView, shape: TabletShape?): StageView = if (view in on(shape)) view else LYRICS
    }
}

/** Sistemin çubuğu ya da tabletin görev çubuğu; paneller ve sekmeler hep üstünde, aynı çizgide biter. */
@Composable
internal fun bottomInset(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Paneller saatin altında başlar; yazı ve kapak onunla üst üste binmez. */
@Composable
internal fun topInset(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().coerceAtLeast(Gap)

internal val Gap = 12.dp
