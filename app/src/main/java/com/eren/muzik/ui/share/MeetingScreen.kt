package com.eren.muzik.ui.share

import com.eren.muzik.ui.motion.segment
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.share.Meeting
import com.eren.muzik.share.ShareProblem
import com.eren.muzik.share.ShareStep
import com.eren.muzik.share.WifiDirectLink
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.theme.Brand
import kotlinx.coroutines.delay

/** Telefonlar buluşunca her şeyin üstüne gelen ekran: iki plak, altında o anki adım. Düğmeler başparmağın yerinde. */
@Composable
fun MeetingScreen(meeting: Meeting, leaving: Boolean, playing: PlayableSong?, viewModel: ShareViewModel) {
    val share = viewModel.meeting
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val view = LocalView.current
    val step = meeting.step
    var shown by remember(meeting.invite) { mutableStateOf(!Motion.enabled) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        if (answers.values.all { it }) share.connect() else share.fail(ShareProblem.PERMISSION)
    }
    fun connect() {
        val missing = WifiDirectLink.PERMISSIONS.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) share.connect() else ask.launch(missing.toTypedArray())
    }
    LaunchedEffect(meeting.invite) {
        haptics.click()
        // İzin varsa bağlantı animasyonu beklemeden kurulur.
        val allowed = WifiDirectLink.PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (allowed) connect()
        // Ekran çekilip bırakılır, dalga inmeye başlar; zemin onun ardından açılır. İzin sorusu animasyonu kesmesin.
        if (Motion.enabled) {
            delay(RELEASE_MS)
            haptics.confirm()
            delay(420)
        }
        shown = true
        delay(if (Motion.enabled) 2_600 else 0)
        if (!allowed) connect()
    }
    LaunchedEffect(meeting.linked) { if (meeting.linked) haptics.confirm() }
    LaunchedEffect(step is ShareStep.Finished) { if (step is ShareStep.Finished) haptics.confirm() }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(!leaving) { if (step is ShareStep.Picking) share.back() else if (step !is ShareStep.Moving) share.end() }
    val cover = remember(meeting.invite) { Animatable(0f) }
    val open = remember(meeting.invite) { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(shown, leaving) {
        if (!shown || !Motion.enabled) return@LaunchedEffect
        if (leaving) {
            // Kapanış açılışın tersidir: yazılar söner, plaklar geldikleri yere döner, zemin yukarı çekilir.
            delay(260)
            open.animateTo(0f, tween(LEAVE_MS, easing = FastOutSlowInEasing))
        } else open.animateTo(1f, tween(2_700, easing = LinearOutSlowInEasing))
    }
    LaunchedEffect(shown, leaving) {
        if (!shown) return@LaunchedEffect
        if (leaving) return@LaunchedEffect cover.animateTo(0f, tween(420)).let { }
        if (Motion.enabled) delay(1_700)
        cover.animateTo(1f, tween(if (Motion.enabled) 1_700 else 120, easing = LinearEasing))
    }
    if (!shown) return

    val mine = discColors(playing?.coverColor, Brand)
    val theirs = discColors(meeting.peer.color, Color(0xFFB9B2A6))
    Box(
        // Arkadaki ekrana dokunulmaz.
        Modifier.fillMaxSize().then(if (leaving) Modifier else Modifier.pointerInput(Unit) { detectTapGestures {} })
            .meetingAura(mine[0], theirs[0], BrandInk, cheer = if (step is ShareStep.Finished) step else if (meeting.linked) meeting.invite else null) { open.value },
        Alignment.BottomCenter,
    ) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 16.dp)) {
            MeetingDiscs(
                DiscLook(
                    mine[0], theirs[0], BrandInk, meeting.linked,
                    flow = if (step is ShareStep.Moving) (if (step.sending) 1 else -1) else 0,
                    progress = if (step is ShareStep.Moving) (step.done.toFloat() / step.total.coerceAtLeast(1)).coerceIn(0f, 1f) else 0f,
                    cheer = if (step is ShareStep.Finished) step else null, leaving = leaving,
                ),
                Modifier.fillMaxWidth().weight(1f),
            )
            val code = meeting.code?.takeIf { !meeting.linked && step !is ShareStep.Failed }
            // Yazılar sırayla, bulanıktan netleşerek yükselir.
            fun words(turn: Int) = Modifier.graphicsLayer {
                val come = segment(cover.value, 0.17f * turn, 0.17f * turn + 0.62f).let { it * it * (3 - 2 * it) }
                alpha = come
                translationY = (1f - come) * 36.dp.toPx()
                val blur = (1f - come) * 14.dp.toPx()
                renderEffect = if (blur > 0.5f && come > 0f) BlurEffect(blur, blur, TileMode.Decal) else null
            }
            Text(code?.chunked(4)?.joinToString(" ") ?: meeting.peer.name, words(0).fillMaxWidth().padding(horizontal = 24.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 27.sp, lineHeight = 33.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(if (meeting.linked) R.string.share_linked else if (code != null) R.string.share_code_wait else R.string.share_linking).takeIf { step !is ShareStep.Failed && step !is ShareStep.Finished }.orEmpty(),
                words(1).fillMaxWidth().padding(top = 2.dp, bottom = 18.dp).semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f),
            )
            AnimatedContent(
                step, words(2),
                // Panelin boyu değişirken plaklar da onunla birlikte küçülüp büyür.
                transitionSpec = {
                    (fadeIn(tween(700, 220)) + slideInVertically(tween(900, 160, FastOutSlowInEasing)) { it / 6 } + scaleIn(tween(900, 160, FastOutSlowInEasing), 0.94f)) togetherWith
                        (fadeOut(tween(420)) + scaleOut(tween(520), 0.96f)) using SizeTransform(clip = false) { _, _ -> tween(900, easing = FastOutSlowInEasing) }
                },
                contentKey = { it::class }, label = "adım",
            ) { now -> Step(now, meeting, playing, viewModel, ::connect) }
        }
    }
}

@Composable
private fun Step(step: ShareStep, meeting: Meeting, playing: PlayableSong?, viewModel: ShareViewModel, connect: () -> Unit) {
    val share = viewModel.meeting
    val context = LocalContext.current
    when (step) {
        is ShareStep.Choosing -> Panel(stringResource(if (step.bothWant) R.string.share_both_want else R.string.share_choose)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Main(R.string.share_receive, Modifier.weight(1f), filled = false, onClick = share::receive)
                Main(R.string.share_send, Modifier.weight(1f), onClick = share::pick)
            }
            Main(R.string.together_title, filled = false, onClick = share::listenTogether)
            Quiet(R.string.share_cancel, share::end)
        }
        ShareStep.Calling -> Panel(stringResource(R.string.together_calling, meeting.peer.name), stringResource(R.string.together_calling_note)) { Quiet(R.string.share_cancel, share::end) }
        ShareStep.Called -> Panel(stringResource(R.string.together_called, meeting.peer.name), stringResource(R.string.together_called_note)) {
            Main(R.string.together_join) { share.join(true) }
            Quiet(R.string.share_refuse) { share.join(false) }
        }
        // Birlikte dinlemenin kendi sayfası var.
        is ShareStep.Listening -> Unit
        is ShareStep.Picking -> Picker(step, meeting, playing, viewModel)
        ShareStep.Waiting -> Panel(stringResource(R.string.share_waiting, meeting.peer.name), stringResource(R.string.share_waiting_note)) { Quiet(R.string.share_cancel, share::end) }
        is ShareStep.Asking -> Panel(stringResource(R.string.share_asking, meeting.peer.name), stringResource(R.string.share_asking_note, step.songs)) { Quiet(R.string.share_cancel, share::end) }
        is ShareStep.Incoming -> Panel(
            stringResource(R.string.share_incoming, meeting.peer.name),
            stringResource(R.string.share_incoming_note, step.offer.songs.size, Formatter.formatShortFileSize(context, step.offer.bytes)) + "\n" + step.offer.lists.joinToString { it.name },
        ) {
            Main(R.string.share_receive) { share.answer(true) }
            Quiet(R.string.share_refuse) { share.answer(false) }
        }
        is ShareStep.Moving -> Panel(
            step.title.ifEmpty { stringResource(if (step.sending) R.string.share_sending else R.string.share_receiving) },
            stringResource(R.string.share_progress, step.song, step.songs, Formatter.formatShortFileSize(context, step.done), Formatter.formatShortFileSize(context, step.total)) + "\n" + stringResource(R.string.share_keep_open),
        ) { Quiet(R.string.share_cancel, share::end) }
        is ShareStep.Finished -> Panel(
            stringResource(if (step.sending) R.string.share_sent else R.string.share_got, step.saved),
            listOfNotNull(
                if (step.owned > 0) stringResource(R.string.share_owned, step.owned) else null,
                if (step.failed > 0) stringResource(R.string.share_missed, step.failed) else null,
            ).joinToString("\n").ifEmpty { null },
        ) {
            Main(R.string.share_done, onClick = share::end)
            if (meeting.linked) Quiet(R.string.share_more, share::back)
        }
        is ShareStep.Failed -> Panel(stringResource(if (meeting.byCode && step.problem == ShareProblem.NO_LINK) R.string.share_problem_code else step.problem.message)) {
            when {
                step.problem == ShareProblem.PERMISSION -> Main(R.string.share_open_settings) {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }
                step.problem == ShareProblem.WIFI_OFF -> Main(R.string.share_open_settings) { context.startActivity(Intent(Settings.Panel.ACTION_WIFI)) }
                meeting.linked -> Main(R.string.share_more, onClick = share::back)
            }
            if (!meeting.linked && step.problem in setOf(ShareProblem.PERMISSION, ShareProblem.WIFI_OFF, ShareProblem.NO_LINK)) Main(R.string.share_retry, filled = false, onClick = connect)
            Quiet(R.string.share_cancel, share::end)
        }
    }
}

@Composable
private fun Panel(title: String, note: String? = null, buttons: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 25.sp), color = Color.White, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
        Column(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { buttons() }
    }

@Composable
private fun Main(text: Int, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) = Main(stringResource(text), modifier, filled, enabled, onClick)

@Composable
private fun Main(text: String, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.fillMaxWidth().heightIn(min = 64.dp), enabled, CircleShape,
    ButtonDefaults.buttonColors(if (filled) Color.White else Color.White.copy(alpha = 0.16f), if (filled) BrandInk else Color.White),
) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
private fun Quiet(text: Int, onClick: () -> Unit) = TextButton(onClick, Modifier.heightIn(min = 48.dp)) { Text(stringResource(text), color = Color.White.copy(alpha = 0.8f)) }

/** Beğenilenler, listeler ve çalan şarkı; birden çoğu seçilebilir. */
@Composable
private fun Picker(step: ShareStep.Picking, meeting: Meeting, playing: PlayableSong?, viewModel: ShareViewModel) {
    val liked = stringResource(R.string.liked_songs)
    val rows by produceState<List<ShareRow>?>(null) { value = viewModel.rows(liked) }
    var chosen by remember { mutableStateOf(setOf<Int>()) }
    var single by remember { mutableStateOf(false) }
    val list = rows ?: return
    val count = (list.filterIndexed { at, _ -> at in chosen }.flatMap { row -> row.songs.map { it.id } } + listOfNotNull(playing?.id?.takeIf { single })).distinct().size
    val tall = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column(Modifier.fillMaxWidth().height(tall * 0.56f).padding(horizontal = 16.dp)) {
        Text(
            if (step.asked) stringResource(R.string.share_asked, meeting.peer.name) else stringResource(R.string.share_pick),
            Modifier.padding(8.dp, 0.dp, 8.dp, 10.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 25.sp), color = Color.White,
        )
        LazyColumn(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (playing != null) item("single") {
                PickRow(playing.title, stringResource(R.string.share_playing), playing.coverKey, playing.coverColor, null, single) { single = !single }
            }
            items(list.size) { at ->
                val row = list[at]
                val cover = row.playlist?.covers?.firstOrNull()
                PickRow(
                    row.name, pluralStringResource(R.plurals.song_count, row.songs.size, row.songs.size), cover?.coverKey, cover?.coverColor, if (row.playlist == null) R.drawable.ic_heart_filled else null, at in chosen,
                ) { chosen = if (at in chosen) chosen - at else chosen + at }
            }
            if (list.isEmpty() && playing == null) item { Text(stringResource(R.string.share_nothing), Modifier.padding(16.dp), color = Color.White.copy(alpha = 0.72f)) }
        }
        Column(Modifier.fillMaxWidth().padding(8.dp, 12.dp, 8.dp, 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Main(if (count == 0) stringResource(R.string.share_send) else stringResource(R.string.share_send_count, count), enabled = count > 0) {
                viewModel.send(list.filterIndexed { at, _ -> at in chosen }, playing?.takeIf { single }?.let { it.title to it.id })
            }
            Quiet(R.string.share_cancel, viewModel.meeting::back)
        }
    }
}

@Composable
private fun PickRow(name: String, detail: String, coverKey: String?, coverColor: Int?, icon: Int?, checked: Boolean, onToggle: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Color.White.copy(alpha = if (checked) 0.2f else 0.08f)).toggleable(checked, role = Role.Checkbox) { onToggle() }.padding(12.dp, 9.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    if (icon == null) Cover(coverKey, coverColor, Modifier.size(52.dp), shape = RoundedCornerShape(12.dp))
    else Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.12f)), Alignment.Center) { Icon(painterResource(icon), null, tint = Color.White) }
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
    }
    Box(Modifier.size(28.dp).clip(CircleShape).background(if (checked) Color.White else Color.White.copy(alpha = 0.14f)), Alignment.Center) {
        if (checked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = BrandInk)
    }
}

private val ShareProblem.message: Int
    get() = when (this) {
        ShareProblem.PERMISSION -> R.string.share_problem_permission
        ShareProblem.WIFI_OFF -> R.string.share_problem_wifi
        ShareProblem.NO_LINK -> R.string.share_problem_link
        ShareProblem.LOST -> R.string.share_problem_lost
        ShareProblem.REFUSED -> R.string.share_problem_refused
        ShareProblem.NO_SPACE -> R.string.share_problem_space
        ShareProblem.OLD_APP -> R.string.together_problem_old
    }
