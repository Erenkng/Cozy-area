package com.eren.muzik.ui.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.library.ScanProgress
import com.eren.muzik.ui.components.LOGO_ASPECT
import com.eren.muzik.ui.components.LogoBars
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.library.ScanState
import com.eren.muzik.ui.motion.Motion

private const val STEPS = 3

/**
 * İlk açılış: selam, müzik izni, isteğe bağlı YouTube anahtarı. Her adım atlanabilir; hepsi sonradan da yapılır.
 * İzin verilince tarama hemen başlar ki uygulama dolu açılsın. [onDone] true alırsa anahtar sayfası açılır.
 */
@Composable
fun WelcomeScreen(onDone: (addKey: Boolean) -> Unit, library: LibraryViewModel = viewModel()) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    val scan by library.scan.collectAsStateWithLifecycle()
    val background = MaterialTheme.colorScheme.background

    Column(
        Modifier.fillMaxSize().drawBehind { drawRect(background); drawLogoGlow(1f) }.statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            step,
            Modifier.weight(1f),
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally(Motion.defaultSpatial()) { side * it / 4 } + fadeIn(Motion.fade())) togetherWith
                    (slideOutHorizontally(Motion.defaultSpatial()) { -side * it / 4 } + fadeOut(Motion.fade()))
            },
            label = "karşılama",
        ) { shown ->
            when (shown) {
                0 -> Step(
                    stringResource(R.string.welcome_title), stringResource(R.string.welcome_text),
                    stringResource(R.string.welcome_start), { step = 1 },
                )
                1 -> PermissionStep(onAllowed = { library.startScan(); step = 2 }, onSkip = { step = 2 })
                else -> Step(
                    stringResource(R.string.welcome_key_title), stringResource(R.string.welcome_key_text),
                    stringResource(R.string.welcome_finish), { onDone(false) },
                    stringResource(R.string.add_key), { onDone(true) },
                    note = scanNote(scan),
                )
            }
        }
        Dots(step)
    }
}

@Composable
private fun PermissionStep(onAllowed: () -> Unit, onSkip: () -> Unit) {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { allowed -> if (allowed) onAllowed() else refused = true }
    val ask = {
        val permission = Manifest.permission.READ_MEDIA_AUDIO
        if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) onAllowed() else request.launch(permission)
    }
    Step(
        stringResource(R.string.welcome_music_title),
        stringResource(if (refused) R.string.permission_refused else R.string.permission_why),
        stringResource(R.string.permission_grant),
        ask,
        stringResource(if (refused) R.string.open_settings else R.string.not_now),
        {
            // İki kez reddedilince Android pencereyi bir daha göstermez; tek yol ayarlar.
            if (refused) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            } else {
                onSkip()
            }
        },
        third = if (refused) stringResource(R.string.not_now) else null,
        onThird = onSkip,
    )
}

@Composable
private fun Step(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    second: String? = null,
    onSecond: () -> Unit = {},
    third: String? = null,
    onThird: () -> Unit = {},
    note: String? = null,
) = Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        PlayingLogo()
        Text(
            title,
            Modifier.padding(top = 28.dp),
            color = Color.White,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 40.sp),
            textAlign = TextAlign.Center,
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (note != null) Text(note, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    Button(
        onAction,
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(Color.White, Color.Black),
    ) { Text(action, style = MaterialTheme.typography.titleMedium) }
    // Yer hep ayrılır ki adım değişince ana düğme oynamasın.
    Row(Modifier.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        if (second != null) TextButton(onSecond) { Text(second, color = Color.White) }
        if (third != null) TextButton(onThird) { Text(third, color = Color.White) }
    }
}

/** Yavaşça çalan logo; sistem animasyonları kapalıysa durur. */
@Composable
private fun PlayingLogo() {
    val modifier = Modifier.size(LOGO_WIDTH, LOGO_WIDTH / LOGO_ASPECT)
    if (!Motion.enabled) return LogoBars(Color.White, modifier)
    val time by rememberInfiniteTransition("logo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(4_000, easing = LinearEasing)), label = "logo",
    )
    // Dalga saniyede 1,15 döner; bir turda tam iki dalga ki başa sarınca atlamasın.
    LogoBars(Color.White, modifier, dance = { 0.32f }, time = { time * 2f / 1.15f })
}

@Composable
private fun Dots(step: Int) = Row(Modifier.padding(bottom = 18.dp), Arrangement.spacedBy(8.dp)) {
    repeat(STEPS) { i ->
        val width by animateDpAsState(if (i == step) 24.dp else 8.dp, Motion.fastSpatial(), label = "nokta")
        val color by animateColorAsState(Color.White.copy(alpha = if (i == step) 1f else 0.35f), Motion.defaultEffects(), label = "nokta rengi")
        Box(Modifier.width(width.coerceAtLeast(0.dp)).height(8.dp).background(color, CircleShape))
    }
}

@Composable
private fun scanNote(scan: ScanState): String? = when (val progress = scan.progress) {
    is ScanProgress.Listing -> stringResource(R.string.scan_listing)
    is ScanProgress.Songs -> stringResource(R.string.scan_songs, progress.done, progress.total)
    is ScanProgress.Covers -> stringResource(R.string.scan_covers, progress.done, progress.total)
    is ScanProgress.Done -> stringResource(R.string.welcome_ready)
    null -> null
}
