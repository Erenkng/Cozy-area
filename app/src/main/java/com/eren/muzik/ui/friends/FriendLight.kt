package com.eren.muzik.ui.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.share.Meeting
import com.eren.muzik.together.TogetherState
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.theme.Brand
import com.eren.muzik.ui.theme.BrandInk
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.delay

internal val PcLight = Color(0xFF7FB2FF)

@Composable
internal fun PcBadge(size: Dp) = Box(Modifier.size(size).background(PcLight, CircleShape), Alignment.Center) { Icon(painterResource(R.drawable.ic_computer), null, Modifier.size(size * 0.55f), BrandInk) }

/** Kameranın ışığında ne yazacağı: çağıran arkadaş, bağlanılan telefon, yeni başlayan dinleme ya da yakına gelen arkadaş. */
@Composable
internal fun rememberFriendLight(viewModel: FriendsViewModel, meeting: Meeting?, ours: Boolean, together: TogetherState?, onOpen: () -> Unit): LightLook? {
    val near by viewModel.nearby.near.collectAsStateWithLifecycle()
    val caller by viewModel.nearby.caller.collectAsStateWithLifecycle()
    val pc by viewModel.pc.view.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val listening = together != null
    // Başlayınca bir süre kim olduğu yazar, sonra ışık söner.
    var greeted by remember(listening) { mutableStateOf(false) }
    LaunchedEffect(listening) {
        if (!listening) return@LaunchedEffect
        haptics.confirm()
        delay(5_000)
        greeted = true
    }
    val key = caller?.friend?.id ?: if (listening) null else near?.friend?.id
    LaunchedEffect(key) { if (key != null) haptics.click() }
    LaunchedEffect(pc.ask?.id, pc.fresh) { if (pc.ask != null) haptics.click() else if (pc.fresh) haptics.confirm() }
    val plain = Brand.toArgb()
    return when {
        // Bilgisayar sorarken başka ışık beklemeli: rakamlar iki ekranda aynı anda okunur.
        pc.ask != null -> pc.ask!!.let { ask ->
            LightLook(
                "bilgisayar${ask.id}${ask.code}", ask.name, stringResource(R.string.pc_asks_same), PcLight, stringResource(R.string.pc_approve), onAction = viewModel.pc::approve,
                dismiss = stringResource(R.string.pc_reject), onDismiss = viewModel.pc::reject, reject = true, code = ask.code, wash = true,
            ) { PcBadge(LightAvatar) }
        }
        pc.fresh -> LightLook("bilgisayar bağlandı", pc.paired?.name.orEmpty(), stringResource(R.string.pc_linked), PcLight, null, wash = true) { PcBadge(LightAvatar) }
        caller != null -> caller!!.friend.let { friend ->
            LightLook(
                "çağrı${friend.id}", friend.name, stringResource(R.string.light_calls), Color(friend.color), stringResource(R.string.together_join),
                onAction = { haptics.confirm(); viewModel.nearby.join() }, dismiss = stringResource(R.string.light_later), onDismiss = viewModel.nearby::ignore,
            ) { Avatar(friend, viewModel, LightAvatar) }
        }
        together != null -> if (greeted) null else {
            val friend = together.friend
            LightLook("birlikte", friend?.name ?: together.peer.name, stringResource(R.string.light_listening), Color(friend?.color ?: together.peer.color ?: plain), null) {
                if (friend != null) Avatar(friend, viewModel, LightAvatar) else Avatar(together.peer.name, together.peer.color ?: plain, null, 0, LightAvatar)
            }
        }
        ours && meeting != null -> LightLook(
            "bağ${meeting.invite.secret}", meeting.peer.name, stringResource(if (meeting.linked) R.string.light_linked else if (meeting.patient) R.string.light_calling else R.string.light_linking), Color(meeting.peer.color ?: plain), null,
            dismiss = stringResource(R.string.share_cancel), onDismiss = viewModel.meeting::end,
        ) { Avatar(meeting.peer.name, meeting.peer.color ?: plain, null, 0, LightAvatar) }
        meeting == null && near != null -> near!!.let { (friend, close) ->
            LightLook(
                "yakın${friend.id}", friend.name, stringResource(R.string.light_near), Color(friend.color), stringResource(R.string.light_listen), glow = 0.35f + 0.65f * close, stays = false,
                onAction = { haptics.confirm(); viewModel.call(friend); onOpen() },
            ) { Avatar(friend, viewModel, LightAvatar) }
        }
        else -> null
    }
}
