package com.eren.muzik.share

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.HostApduService
import android.nfc.tech.IsoDep
import android.os.Bundle
import com.eren.muzik.MuzikApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.random.Random

/**
 * Uygulama ekrandayken yanına gelen telefonu NFC ile bulur. Okuyan taraf ağı kuracak olandır; öteki kart gibi cevap
 * verir. Her zaman telefonun kendi okuma düzeni kullanılır: temassız ödeme etkilenmez. Paylaşma sayfası açıkken okuma
 * ve kart olma sırayla değişir ki iki telefon birbirini çabuk bulsun; süreler rastgele, yoksa ikisi hep aynı anda okur.
 */
class ShareRadar(context: Context, private val scope: CoroutineScope, private val meeting: ShareMeeting, private val me: () -> Peer) {
    private val nfc: NfcAdapter? = NfcAdapter.getDefaultAdapter(context)
    private val searching = MutableStateFlow(false)
    private val _open = MutableStateFlow(false)
    private var job: Job? = null

    val supported: Boolean get() = nfc != null
    val nfcOn: Boolean get() = nfc?.isEnabled == true

    /** Ekranda ve dinliyor. */
    val open: StateFlow<Boolean> = _open

    /** Paylaşma sayfası açık. */
    fun search(on: Boolean) {
        searching.value = on
    }

    fun start(activity: Activity) {
        val nfc = nfc ?: return
        if (_open.value || !nfc.isEnabled) return
        _open.value = true
        val found = PendingIntent.getActivity(
            activity, 7, Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        job = scope.launch {
            combine(searching, meeting.state) { search, now -> search to (now != null && now.step !is ShareStep.Failed) }.distinctUntilChanged().collectLatest { (search, busy) ->
                // Buluşma sürerken telefonlar bitişik durabilir; yeniden bulunup durmasın.
                if (busy) return@collectLatest quietly { nfc.disableForegroundDispatch(activity) }
                quietly { nfc.enableForegroundDispatch(activity, found, null, arrayOf(arrayOf(IsoDep::class.java.name))) }
                if (!search) return@collectLatest
                try {
                    while (true) {
                        quietly { nfc.enableReaderMode(activity, ::found, READER, Bundle().apply { putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 2_000) }) }
                        delay(Random.nextLong(450, 950))
                        quietly { nfc.disableReaderMode(activity) }
                        delay(Random.nextLong(600, 1_200))
                    }
                } finally {
                    if (_open.value) quietly { nfc.disableReaderMode(activity) }
                }
            }
        }
    }

    fun stop(activity: Activity) {
        if (!_open.value) return
        job?.cancel()
        quietly { nfc?.disableForegroundDispatch(activity) }
        quietly { nfc?.disableReaderMode(activity) }
        _open.value = false
    }

    /** Ekran tam o anda kapandıysa Android çağrıyı reddeder; zaten kendisi de kapatır. */
    private inline fun quietly(call: () -> Unit) {
        try {
            call()
        } catch (_: IllegalStateException) {
            // Ekran önde değil.
        }
    }

    fun found(tag: Tag) {
        val card = IsoDep.get(tag) ?: return
        scope.launch {
            val invite = Invite.random()
            val peer = try {
                withContext(Dispatchers.IO) {
                    card.use {
                        it.connect()
                        it.timeout = 1_500
                        if (ShareCard.isHello(it.transceive(ShareCard.select))) ShareCard.readAnswer(it.transceive(ShareCard.invite(invite, me()))) else null
                    }
                }
            } catch (_: IOException) {
                // Telefon çabuk çekildi ya da başka bir kart.
                null
            } catch (_: SecurityException) {
                // Etiket okunurken uzaklaştı.
                null
            }
            if (peer != null) meeting.meet(invite, host = true, peer)
        }
    }

    /** Karşıdaki okuyor. */
    fun card(command: ByteArray): ByteArray {
        if (!_open.value) return ShareCard.UNKNOWN
        if (ShareCard.isSelect(command)) return ShareCard.hello
        val (invite, peer) = ShareCard.readInvite(command) ?: return ShareCard.UNKNOWN
        return if (meeting.meet(invite, host = false, peer)) ShareCard.answer(me()) else ShareCard.BUSY
    }

    private companion object {
        const val READER = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
    }
}

/** Öteki telefonun gördüğü kart. Uygulama ekranda değilken cevap vermez. */
class ShareCardService : HostApduService() {
    override fun processCommandApdu(command: ByteArray, extras: Bundle?): ByteArray = (application as MuzikApp).container.shareRadar.card(command)

    override fun onDeactivated(reason: Int) = Unit
}
