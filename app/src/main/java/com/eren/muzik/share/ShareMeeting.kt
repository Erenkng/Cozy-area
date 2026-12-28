package com.eren.muzik.share

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Kurulmuş bağlantı; kapanınca ağ da kapanır. */
interface Wire : Closeable {
    val input: InputStream
    val output: OutputStream
}

/** İki telefonun arasındaki ağ. [host] kuran taraf; [patient] karşıdaki kodu yazana dek bekler. Kurulamazsa IOException. */
fun interface ShareLink {
    suspend fun open(invite: Invite, host: Boolean, patient: Boolean): Wire
}

/** Gönderilecek liste; [songIds] listedeki sırasıyla. */
data class ShareChoice(val name: String, val songIds: List<Long>)

/** [song] teklifteki sıra numarası. */
class ShareFile(val size: Long, val open: () -> InputStream, val cover: ByteArray?)

interface ShareLibrary {
    /** Telefondaki boş yer, bayt. */
    suspend fun free(): Long

    /** Teklif ve teklifteki her şarkının buradaki kimliği. */
    suspend fun offer(choices: List<ShareChoice>): Pair<ShareOffer, List<Long>>

    /** Gönderilemiyorsa null. */
    suspend fun file(songId: Long): ShareFile?

    /** Teklifteki şarkıların buradaki karşılığı; dosyası gelmesi gerekenler null. */
    suspend fun owned(offer: ShareOffer): List<Long?>

    /** Gelen dosyayı kitaplığa ekler. Müzik değilse null. */
    suspend fun save(song: ShareSong, audio: File, cover: ByteArray?): Long?

    /** Listeleri kurar. */
    suspend fun finish(offer: ShareOffer, ids: List<Long?>, peer: Peer)
}

/** Bağlanan iki telefonun birlikte dinlediği yer. Çağrılar aynı iş parçacığındandır. */
interface ListenRoom {
    /** [version] karşıdakinin dili; daha söylemediyse null. */
    fun open(leads: Boolean, peer: Peer, talk: ShareTalk, version: StateFlow<Int?>)

    /** Dinleme sürerken gelen her ileti. */
    suspend fun hear(message: ShareMessage, talk: ShareTalk)
    fun close()
}

enum class ShareProblem { PERMISSION, WIFI_OFF, NO_LINK, LOST, REFUSED, NO_SPACE, OLD_APP }

class ShareException(val problem: ShareProblem) : IOException(problem.name)

sealed interface ShareStep {
    /** Al ya da Gönder. [bothWant]: ikisi de Al dedi. */
    data class Choosing(val bothWant: Boolean = false) : ShareStep

    /** Gönderilecek listeler seçiliyor. [asked]: karşıdaki istedi. */
    data class Picking(val asked: Boolean = false) : ShareStep

    /** Al dendi, karşıdaki seçiyor. */
    data object Waiting : ShareStep

    /** Teklif gitti ya da bağlantı kurulunca gidecek. */
    data class Asking(val songs: Int) : ShareStep
    data class Incoming(val offer: ShareOffer) : ShareStep
    data class Moving(val sending: Boolean, val done: Long = 0, val total: Long = 0, val title: String = "", val song: Int = 0, val songs: Int = 0) : ShareStep
    data class Finished(val sending: Boolean, val saved: Int, val owned: Int, val failed: Int) : ShareStep
    data class Failed(val problem: ShareProblem) : ShareStep

    /** "Birlikte dinle" dendi, karşıdakinin kabulü bekleniyor. */
    data object Calling : ShareStep

    /** Karşıdaki birlikte dinlemek istiyor. */
    data object Called : ShareStep

    /** Birlikte dinleniyor; [leads] ise müziği bu telefon seçiyor. */
    data class Listening(val leads: Boolean) : ShareStep
}

/** [code] kodla buluşmada, gösteren telefonda dolu; [byCode] ikisinde de. */
data class Meeting(
    val invite: Invite, val host: Boolean, val peer: Peer, val linked: Boolean = false, val step: ShareStep = ShareStep.Choosing(), val byCode: Boolean = false, val code: String? = null,
    /** Birlikte dinlemek için buluşuldu: "al mı gönder mi" ekranı açılmaz, kameranın ışığı yeter. */
    val quiet: Boolean = false,
    /** Karşıdaki daha kabul etmedi; uzun beklenir. */
    val patient: Boolean = false,
)

/**
 * Yan yana gelen iki telefonun buluşması. İkisinde de aynı kod çalışır: bağlantı kurulurken kullanıcı seçimini yapar,
 * seçim bağlantı kurulunca gider. Karşıdan bir şey ancak bu telefonda "Al" denmişse ya da sorulup onaylanmışsa kaydedilir.
 */
class ShareMeeting(
    private val scope: CoroutineScope,
    private val link: ShareLink,
    private val library: ShareLibrary,
    private val temp: File,
    private val room: ListenRoom? = null,
    private val me: () -> Peer = { Peer("Telefon", null) },
) {
    private val _state = MutableStateFlow<Meeting?>(null)
    val state: StateFlow<Meeting?> = _state

    private var job: Job? = null
    private var sending: Job? = null
    private var wire: Wire? = null
    private var talk: ShareTalk? = null

    /** Bağlanmadan önce seçilen gönderildi; bundan sonrası [later] ile gider. Ayrı tutulmasa tam o anda basılan iki kez giderdi. */
    private var greeted = false

    /** Karşıdakinin sürümü; daha söylemediyse null. */
    private val version = MutableStateFlow<Int?>(null)

    /** Birlikte dinle sayfasından buluşulursa sorulmadan oraya geçilir. */
    var wantsTogether = false
    private var offered: Pair<ShareOffer, List<Long>>? = null

    /** Başka buluşma sürüyorsa false. Henüz bağlanmamış buluşma, telefonlar yeniden dokununca baştan başlar. */
    fun meet(invite: Invite, host: Boolean, peer: Peer): Boolean {
        if (leaving) return false
        val now = _state.value
        if (now != null && (now.linked || now.step !is ShareStep.Choosing && now.step !is ShareStep.Failed)) return false
        clear()
        _state.value = Meeting(invite, host, peer, quiet = wantsTogether)
        return true
    }

    /** Yakındaki arkadaşla, kodsuz. */
    fun meetFriend(invite: Invite, host: Boolean, peer: Peer): Boolean {
        if (!meet(invite, host, peer)) return false
        _state.update { it?.copy(quiet = true, patient = host) }
        return true
    }

    /** Kod gösterir ve ağı kurar; öteki telefon kodu yazınca bağlanır. */
    fun showCode(unknown: String) = byCode(Invite.newCode(), host = true, unknown)

    fun enterCode(code: String, unknown: String) = byCode(code, host = false, unknown)

    private fun byCode(code: String, host: Boolean, unknown: String) {
        scope.launch {
            val invite = withContext(Dispatchers.Default) { Invite.ofCode(code) }
            if (!meet(invite, host, Peer(unknown, null))) return@launch
            _state.update { it?.copy(byCode = true, code = code.takeIf { host }) }
        }
    }

    /** İzinler verilince çağrılır; sürüyorsa bir şey yapmaz. */
    fun connect() {
        val now = _state.value ?: return
        if (job?.isActive == true || now.linked) return
        if (now.step is ShareStep.Failed) step(ShareStep.Choosing())
        job = scope.launch {
            try {
                val opened = link.open(now.invite, now.host, patient = now.code != null || now.patient).also { wire = it }
                val talk = ShareTalk(opened.input, opened.output, now.invite.secret, now.host)
                io { talk.greet() }
                this@ShareMeeting.talk = talk
                _state.update { it?.copy(linked = true) }
                me().let { say(ShareMessage.Me(it.name, it.color, ShareTalk.VERSION)) }
                if ((now.quiet || wantsTogether) && _state.value?.step is ShareStep.Choosing) step(ShareStep.Calling)
                greeted = true
                when (_state.value?.step) {
                    ShareStep.Calling -> call()
                    ShareStep.Waiting -> say(ShareMessage.Want)
                    is ShareStep.Asking -> offered?.let { say(ShareMessage.Offer(it.first)) }
                    else -> Unit
                }
                listen(talk)
            } catch (e: IOException) {
                lost((e as? ShareException)?.problem ?: if (_state.value?.linked == true) ShareProblem.LOST else ShareProblem.NO_LINK)
            } finally {
                release()
            }
        }
    }

    fun fail(problem: ShareProblem) = step(ShareStep.Failed(problem))

    fun receive() {
        step(ShareStep.Waiting)
        later(ShareMessage.Want)
    }

    fun pick() = step(ShareStep.Picking())

    fun back() = step(ShareStep.Choosing())

    fun listenTogether() {
        step(ShareStep.Calling)
        if (greeted) call()
    }

    /** Eski sürüm bu iletiyi bilmez, bağlantıyı koparırdı; önce sürümü beklenir. */
    private fun call() {
        asking = null
        scope.launch {
            val known = withTimeoutOrNull(VERSION_MS) { version.first { it != null } } ?: 1
            if (_state.value?.step != ShareStep.Calling) return@launch
            if (known < 2) step(ShareStep.Failed(ShareProblem.OLD_APP)) else ask()
        }
    }

    private var asking: Job? = null

    /** İsteği bir kez gönderir. */
    private fun ask(): Job? = asking ?: later(ShareMessage.Together).also { asking = it }

    fun join(accept: Boolean) {
        if (_state.value?.step != ShareStep.Called) return
        if (accept) listen(leads = false) else step(ShareStep.Choosing())
        later(if (accept) ShareMessage.Join else ShareMessage.Refuse)
    }

    private fun listen(leads: Boolean) {
        val now = _state.value ?: return
        val talk = talk ?: return
        room?.open(leads, now.peer, talk, version)
        step(ShareStep.Listening(leads))
    }

    fun send(choices: List<ShareChoice>) {
        scope.launch {
            val prepared = library.offer(choices)
            if (prepared.first.songs.isEmpty() || _state.value?.step !is ShareStep.Picking) return@launch
            offered = prepared
            step(ShareStep.Asking(prepared.first.songs.size))
            later(ShareMessage.Offer(prepared.first))
        }
    }

    fun answer(accept: Boolean) {
        val offer = (_state.value?.step as? ShareStep.Incoming)?.offer ?: return
        if (accept) scope.launch { accept(offer) } else {
            step(ShareStep.Choosing())
            later(ShareMessage.Refuse)
        }
    }

    fun end() {
        val talk = talk
        val listening = _state.value?.step is ShareStep.Listening
        _state.value = null
        if (!listening || talk == null) return clear()
        room?.close()
        leaving = true
        scope.launch {
            // Karşıdaki bağlantı koptu sanmasın.
            withTimeoutOrNull(LEAVE_MS) {
                try {
                    io { talk.send(ShareMessage.Leave) }
                } catch (_: IOException) {
                    // Zaten gitmiş.
                }
            }
            leaving = false
            if (this@ShareMeeting.talk === talk) clear()
        }
    }

    /** Veda yolda; o arada gelenler okunup atılır. Okuma bırakılsa bağlantı vedadan önce kapanırdı. */
    private var leaving = false

    private val _left = MutableSharedFlow<Peer>(extraBufferCapacity = 1)

    /** Birlikte dinlerken karşıdaki ayrıldı. */
    val left: SharedFlow<Peer> = _left

    private var incoming: ShareOffer? = null
    private var ids = arrayOfNulls<Long>(0)
    private var needed = emptyList<Int>()
    private var got = 0

    private suspend fun accept(offer: ShareOffer) {
        val owned = library.owned(offer)
        ids = owned.toTypedArray()
        needed = owned.indices.filter { owned[it] == null }
        got = 0
        incoming = offer
        step(ShareStep.Moving(false, 0, needed.sumOf { offer.songs[it].size }, offer.songs.firstOrNull()?.title.orEmpty(), 0, needed.size))
        say(ShareMessage.Need(needed))
    }

    private suspend fun listen(talk: ShareTalk) {
        while (true) {
            val message = io { talk.read() }
            if (leaving) {
                if (message is ShareMessage.Chunk) io { talk.readChunk(message) }
                if (message == ShareMessage.Leave) return
                continue
            }
            val step = _state.value?.step ?: return
            if (step is ShareStep.Listening && message !is ShareMessage.Me) {
                if (message != ShareMessage.Leave) {
                    room?.hear(message, talk)
                    continue
                }
                _state.value?.peer?.let(_left::tryEmit)
                room?.close()
                _state.value = null
                return
            }
            when (message) {
                is ShareMessage.Me -> {
                    _state.update { it?.copy(peer = Peer(message.name, message.color)) }
                    version.value = message.version
                }
                ShareMessage.Together -> when (step) {
                    // İkisi birden istedi: ağı kuran önder olur, sorulmaz.
                    // Kendi isteğimiz ilk iletiden önce gitmiş olmalı: gitmeseydi karşıdaki çağrıda kalır, sırayı da atardı.
                    ShareStep.Calling -> {
                        ask()?.join()
                        if (_state.value?.step == ShareStep.Calling) listen(leads = _state.value?.host == true)
                    }
                    is ShareStep.Moving -> throw IOException("Sırasız istek")
                    else -> step(ShareStep.Called)
                }
                ShareMessage.Join -> if (step == ShareStep.Calling) listen(leads = true)
                ShareMessage.Want -> when (step) {
                    ShareStep.Waiting -> step(ShareStep.Choosing(bothWant = true))
                    is ShareStep.Choosing, is ShareStep.Finished, is ShareStep.Failed -> step(ShareStep.Picking(asked = true))
                    is ShareStep.Picking -> step(ShareStep.Picking(asked = true))
                    else -> Unit
                }
                is ShareMessage.Offer -> when (step) {
                    ShareStep.Waiting -> accept(message.offer)
                    is ShareStep.Moving -> throw IOException("Sırasız teklif")
                    // İkisi aynı anda gönderdi: ağı kuranınki geçer, öteki sorar.
                    is ShareStep.Asking -> if (_state.value?.host == false) step(ShareStep.Incoming(message.offer))
                    else -> step(ShareStep.Incoming(message.offer))
                }
                is ShareMessage.Need -> if (step is ShareStep.Asking) sending = scope.launch { deliver(talk, message.songs) }
                ShareMessage.Refuse -> if (step is ShareStep.Asking || step == ShareStep.Calling) step(ShareStep.Failed(ShareProblem.REFUSED))
                is ShareMessage.File -> store(talk, message)
                ShareMessage.Done -> settle()
                is ShareMessage.Got -> if (step is ShareStep.Moving && step.sending) step(ShareStep.Finished(true, message.saved, message.owned, message.failed))
                // Dinleme az önce bitti, yoldaki iletiler geldi. Parçanın baytları yine de okunmalı.
                is ShareMessage.Chunk -> io { talk.readChunk(message) }
                else -> Unit
            }
        }
    }

    private suspend fun deliver(talk: ShareTalk, wanted: List<Int>) {
        val (offer, songs) = offered ?: return
        val list = wanted.filter { it in songs.indices }.distinct()
        val total = list.sumOf { offer.songs[it].size }
        var done = 0L
        try {
            list.forEachIndexed { at, index ->
                step(ShareStep.Moving(true, done, total, offer.songs[index].title, at + 1, list.size))
                val file = library.file(songs[index]) ?: return@forEachIndexed
                val pace = Pace { step(ShareStep.Moving(true, done, total, offer.songs[index].title, at + 1, list.size)) }
                io {
                    file.open().use { audio ->
                        talk.sendFile(ShareMessage.File(index, file.size, file.cover?.size ?: 0), audio, file.cover) { done += it; pace.tick() }
                    }
                }
            }
            say(ShareMessage.Done)
        } catch (_: IOException) {
            // Bağlantı koptu ya da dosya yarıda bitti; ileti sırası bozuldu, baştan bağlanmalı.
            wire?.close()
        }
    }

    private suspend fun store(talk: ShareTalk, file: ShareMessage.File) {
        val offer = incoming ?: throw IOException("Sırasız dosya")
        val moving = _state.value?.step as? ShareStep.Moving
        val song = offer.songs.getOrNull(file.song)
        if (moving == null || moving.sending || song == null || file.song !in needed || ids[file.song] != null) throw IOException("İstenmeyen dosya")
        if (library.free() < file.size * 2 + SPARE_BYTES) throw ShareException(ShareProblem.NO_SPACE)
        val part = File(temp.apply { mkdirs() }, "gelen.${song.extension.filter(Char::isLetterOrDigit).take(5)}")
        var done = moving.done
        fun show() = step(moving.copy(done = done, title = song.title, song = (moving.song + 1).coerceAtMost(moving.songs)))
        show()
        val pace = Pace(::show)
        try {
            val cover = io { part.outputStream().use { out -> talk.readFile(file, out) { done += it; pace.tick() } } }
            show()
            // Kaydederken bağlantı koparsa dosya yarıda kalmasın.
            withContext(NonCancellable) { library.save(song, part, cover) }?.let { ids[file.song] = it; got++ }
        } finally {
            part.delete()
        }
    }

    /** Hepsi geldi ya da bağlantı koptu: gelenlerle listeler kurulur. */
    private suspend fun settle(): Boolean {
        val offer = incoming ?: return false
        val peer = _state.value?.peer ?: return false
        incoming = null
        val failed = needed.size - got
        withContext(NonCancellable) { if (ids.any { it != null }) library.finish(offer, ids.toList(), peer) }
        step(ShareStep.Finished(false, got, offer.songs.size - needed.size, failed))
        try {
            say(ShareMessage.Got(got, offer.songs.size - needed.size, failed))
        } catch (_: IOException) {
            // Karşıdaki gitti; burada her şey kayıtlı.
        }
        return true
    }

    private suspend fun lost(problem: ShareProblem) {
        _state.update { it?.copy(linked = false) }
        val step = _state.value?.step ?: return
        // Yarıda kalan alışta gelenler boşa gitmesin.
        if (got > 0 && settle()) return
        incoming = null
        if (step !is ShareStep.Finished) step(ShareStep.Failed(problem))
    }

    private fun step(step: ShareStep) = _state.update { it?.copy(step = step) }

    /** Bağlantı daha kurulmadıysa [connect] kurulunca gönderir. */
    private fun later(message: ShareMessage): Job? {
        if (!greeted) return null
        return scope.launch {
            try {
                say(message)
            } catch (_: IOException) {
                wire?.close()
            }
        }
    }

    private suspend fun say(message: ShareMessage) {
        val talk = talk ?: return
        io { talk.send(message) }
    }

    private suspend fun <T> io(block: () -> T): T = runInterruptible(Dispatchers.IO, block)

    private fun release() {
        sending?.cancel()
        room?.close()
        talk = null
        asking = null
        greeted = false
        try {
            wire?.close()
        } catch (_: IOException) {
            // Zaten kapalı.
        }
        wire = null
    }

    private fun clear() {
        // Okuma bekleyen iş, bağlantı kapanınca uyanır.
        val old = job
        release()
        old?.cancel(CancellationException("Buluşma bitti"))
        job = null
        incoming = null
        offered = null
        version.value = null
        got = 0
    }

    /** Ekran saniyede en çok on kez yenilensin. */
    private class Pace(private val show: () -> Unit) {
        private var last = System.nanoTime()

        fun tick() {
            val now = System.nanoTime()
            if (now - last < 100_000_000) return
            last = now
            show()
        }
    }

    private companion object {
        const val SPARE_BYTES = 50_000_000L
        const val VERSION_MS = 2_500L
        const val LEAVE_MS = 600L
    }
}
