package com.eren.muzik.together

import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.channels.BufferOverflow
import com.eren.muzik.player.Origin
import com.eren.muzik.share.NextSong
import kotlinx.coroutines.CompletableDeferred
import com.eren.muzik.friends.Friend
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.player.QueueItem
import com.eren.muzik.player.QueueState
import com.eren.muzik.share.ListenRoom
import com.eren.muzik.share.Peer
import com.eren.muzik.share.ShareFile
import com.eren.muzik.share.ShareMessage
import com.eren.muzik.share.ShareSong
import com.eren.muzik.share.ShareTalk
import com.eren.muzik.share.TogetherKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.abs

/** Önderin çaldığı yer; [item] sıradaki öğenin kimliği. */
data class Head(val item: Long, val positionMs: Long, val playing: Boolean, val speed: Float)

/** Önder telefonun her zamanki oynatıcısı. */
interface TogetherDeck {
    val queue: StateFlow<QueueState>
    val playing: StateFlow<Boolean>
    fun head(): Head?
    fun press(key: TogetherKey)

    /** Konuğun istediği şarkıyı bulup sıraya ekler; bulunan şarkının kimliği, yoksa null. */
    suspend fun add(song: ShareSong): Long? = null

    /** Konuğun zevki; boş: verilmedi, geri alındı ya da birlikte dinleme bitti. */
    fun taste(artists: Map<String, Int>) = Unit

    /** Bu telefonun sahibinin en sevdiği sanatçılar; ancak istenince gönderilir. */
    suspend fun mine(): Map<String, Int> = emptyMap()
}

class SpeakerTrack(val number: Int, val uri: String, val song: ShareSong, val cover: ByteArray?)

/** Konuk telefonun kendi çaları; kitaplığa ve sıraya dokunmaz. */
interface TogetherSpeaker {
    /** Çalabilecekleri, sırasıyla. Çalan listede kalıyorsa kesilmez. */
    fun line(tracks: List<SpeakerTrack>)
    val track: Int?
    val positionMs: Long

    /** Ses gerçekten akıyor mu? */
    val running: Boolean

    /** Çalması istendi mi? */
    val wanted: Boolean

    /** Kulaklık çıktı ya da başka uygulama sesi aldı; kullanıcı istemeden yeniden başlamaz. */
    val held: StateFlow<Boolean>
    fun seek(track: Int, positionMs: Long)
    fun play()
    fun pause()
    fun speed(value: Float)
    fun resume()
    fun close()
}

interface TogetherShelf {
    /** Şarkının bilgisi ve gönderilebiliyorsa dosyası. */
    suspend fun song(id: Long): Pair<ShareSong, ShareFile?>?

    /** Aynı dosya bu telefonda da varsa adresi. Başka kopyası sayılmaz: başındaki boşluk farklı olabilir. */
    suspend fun mine(song: ShareSong): String?

    /** Telefondaki boş yer, bayt. */
    suspend fun free(): Long

    /** Sırada gösterilecek ad ve küçük kapak. */
    suspend fun brief(ids: List<Long>): Map<Long, NextSong> = emptyMap()
}

/** Birlikte dinleyenlerin birbirini tanıması. */
interface TogetherFriends {
    suspend fun card(): ShareMessage.Card
    suspend fun meet(theirs: ShareMessage.Card, mine: ShareMessage.Card): Friend?
}

enum class Sync { WAITING, TUNING, TOGETHER }

data class TogetherState(
    val leads: Boolean,
    val peer: Peer,
    /** Kartı gelince dolar. */
    val friend: Friend? = null,
    val song: ShareSong? = null,
    val cover: ByteArray? = null,
    val playing: Boolean = false,
    val sync: Sync = Sync.WAITING,
    /** Şarkının ne kadarı geldi, 0-1. */
    val arriving: Float? = null,
    /** Şarkı karşıdan alınamıyor. */
    val missing: Boolean = false,
    val held: Boolean = false,
    /** Konuğun elle verdiği kayma: kulaklığın gecikmesi için. */
    val delayMs: Int = 0,
    /** Karşıdaki ortak sırayı ve tepkileri biliyor. */
    val rich: Boolean = false,
    /** Ortak sıra: sıradakiler, kimin eklediğiyle. */
    val next: List<NextSong> = emptyList(),
    /** Konuk çalma düğmelerini kullanabilir. */
    val guestKeys: Boolean = true,
    /** Karşıdaki ortak DJ'i biliyor. */
    val blends: Boolean = false,
    /** Konuk zevkini verdi: DJ ikisine göre çalar. */
    val tasted: Boolean = false,
) {
    val mayPress get() = leads || guestKeys
}

/** [mine] bu telefonda basıldı. */
class Reaction(val kind: Int, val mine: Boolean)

/**
 * Birlikte dinleme. Önder her zamanki gibi çalar; çalanı ve sıradakini konuğa gönderir, saniyede birkaç kez nerede
 * olduğunu söyler. Konuk iki telefonun saat farkını bulur ([ClockMatch]) ve kendi çalarını önderinkine denk getirir
 * ([SyncBrain]). Gelen dosyalar geçicidir, kitaplığa eklenmez. Bütün çağrılar [scope]'un iş parçacığındandır.
 */
class Together(
    private val scope: CoroutineScope,
    private val deck: TogetherDeck,
    private val shelf: TogetherShelf,
    private val temp: File,
    private val nowUs: () -> Long,
    private val friends: TogetherFriends? = null,
    private val makeSpeaker: (onKey: (TogetherKey) -> Unit) -> TogetherSpeaker,
) : ListenRoom {
    private val _state = MutableStateFlow<TogetherState?>(null)
    val state: StateFlow<TogetherState?> = _state

    private var life: CoroutineScope? = null
    private var talk: ShareTalk? = null

    private val _reactions = MutableSharedFlow<Reaction>(extraBufferCapacity = 12, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val reactions: SharedFlow<Reaction> = _reactions

    /** Konuğun eklediği bulundu mu; konukta kendi isteğinin cevabı, önderde konuğun eklediği. */
    private val _added = MutableSharedFlow<ShareMessage.Added>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val added: SharedFlow<ShareMessage.Added> = _added

    override fun open(leads: Boolean, peer: Peer, talk: ShareTalk, version: StateFlow<Int?>) {
        close()
        this.talk = talk
        _state.value = TogetherState(leads, peer)
        val life = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext.job)).also { life = it }
        life.launch { version.collect { v -> _state.update { it?.copy(rich = (v ?: 1) >= RICH, blends = (v ?: 1) >= BLENDS) } } }
        if (leads) lead(life) else follow(life)
        if (friends != null) life.launch {
            val mine = friends.card()
            say(mine)
            card.complete(mine)
        }
    }

    private var card = CompletableDeferred<ShareMessage.Card>()

    override fun close() {
        if (_state.value?.tasted == true && _state.value?.leads == true) deck.taste(emptyMap())
        life?.cancel()
        life = null
        talk = null
        _state.value = null
        card = CompletableDeferred()
        numbers.clear()
        sent.clear()
        marks.value = emptySet()
        near = emptySet()
        speaker?.close()
        speaker = null
        tracks.clear()
        beat = null
        pings.clear()
        if (temp.exists()) temp.deleteRecursively()
    }

    /** İki telefonda da çalar: önderde doğrudan, konukta öndere söylenir. */
    fun press(key: TogetherKey) {
        val now = _state.value ?: return
        if (!now.mayPress && !now.held) return
        if (now.leads) deck.press(key) else if (now.held) speaker?.resume() else tell(ShareMessage.Press(key))
    }

    fun react(kind: Int) {
        if (_state.value == null) return
        _reactions.tryEmit(Reaction(kind, mine = true))
        if (_state.value?.rich == true) tell(ShareMessage.React(kind))
    }

    /** Konukta: önderin sırasına şarkı ekletir. */
    fun ask(song: ShareSong) {
        if (_state.value?.let { !it.leads && it.rich } == true) tell(ShareMessage.Add(song))
    }

    /** Konukta: DJ iki kişiye göre çalsın ya da artık çalmasın. Yalnız kullanıcı isteyince. */
    fun shareTaste(on: Boolean) {
        if (_state.value?.let { !it.leads && it.blends } != true) return
        _state.update { it?.copy(tasted = on) }
        life?.launch { turn.withLock { say(ShareMessage.Taste(if (on) deck.mine() else emptyMap(), on)) } }
    }

    private val turn = Mutex()

    /** Art arda basılanlar basıldığı sırayla gider. */
    private fun tell(message: ShareMessage) {
        life?.launch { turn.withLock { say(message) } }
    }

    /** Önderde: konuk düğmeleri kullanabilsin mi? Şarkı eklemek hep serbesttir. */
    fun allowKeys(on: Boolean) {
        if (_state.value?.leads != true) return
        _state.update { it?.copy(guestKeys = on) }
    }

    /** Konukta: başka uygulamanın aldığı ses geri istenir. */
    fun resume() {
        speaker?.resume()
    }

    fun setDelay(ms: Int) {
        val now = _state.value ?: return
        if (now.leads || now.delayMs == ms) return
        _state.value = now.copy(delayMs = ms.coerceIn(-MOST_DELAY_MS, MOST_DELAY_MS))
    }

    /** Konuğun çalarındaki yer. */
    val positionMs: Long get() = speaker?.positionMs ?: deck.head()?.positionMs ?: 0

    override suspend fun hear(message: ShareMessage, talk: ShareTalk) {
        // Parçanın baytları ne olursa olsun okunur, yoksa sonraki ileti bozulur.
        val bytes = if (message is ShareMessage.Chunk) io { talk.readChunk(message) } else null
        if (message is ShareMessage.Card) {
            val card = card
            life?.launch { friends?.meet(message, card.await())?.let { friend -> _state.update { it?.copy(friend = friend) } } }
        } else if (message is ShareMessage.React) _reactions.tryEmit(Reaction(message.kind, mine = false))
        else if (_state.value?.leads == true) hearGuest(message) else hearLeader(message, bytes)
    }

    // Önder

    private val numbers = LinkedHashMap<Long, Int>()
    private val sent = HashMap<Int, Pair<ShareSong, ShareFile?>>()

    /** Çalan ve sıradaki; başkasının gönderilmesi yarıda bırakılır. */
    private var near = emptySet<Int>()
    private var wanted = Channel<Int>(Channel.UNLIMITED)
    private var asked = Channel<ShareSong>(MOST_ASKED, BufferOverflow.DROP_LATEST)

    /** Konuğun ekledikleri, şarkı kimliğiyle. */
    private val marks = MutableStateFlow<Set<Long>>(emptySet())

    private fun number(item: Long) = numbers.getOrPut(item) { numbers.size + 1 }

    private fun lead(life: CoroutineScope) {
        wanted = Channel(Channel.UNLIMITED)
        asked = Channel(MOST_ASKED, BufferOverflow.DROP_LATEST)
        life.launch {
            deck.queue.map { listOfNotNull(it.current, it.items.getOrNull(it.currentIndex + 1)).map(QueueItem::id) to it }.distinctUntilChanged { a, b -> a.first == b.first }.collectLatest { (ids, queue) ->
                near = ids.mapTo(HashSet(), ::number)
                beat()
                ids.forEach { id ->
                    val number = number(id)
                    if (number in sent) return@forEach
                    val found = shelf.song(queue.items.first { it.id == id }.songId) ?: return@forEach
                    // Tam bu sırada şarkı değişirse duyuru yarıda kalmasın; konuk o şarkıyı hiç öğrenemezdi.
                    withContext(NonCancellable) {
                        sent[number] = found
                        say(ShareMessage.Track(number, found.first, found.second != null))
                    }
                }
            }
        }
        life.launch { combine(deck.playing, deck.queue.map { it.current?.id }.distinctUntilChanged(), ::Pair).collect { beat() } }
        life.launch {
            while (true) {
                beat()
                delay(BEAT_MS)
            }
        }
        life.launch { for (number in wanted) deliver(number) }
        // Ortak sıra: değiştikçe iki ekranda da yenilenir.
        life.launch {
            combine(deck.queue.map { it.items.drop(it.currentIndex + 1).take(NextSong.MOST) }.distinctUntilChanged(), marks, ::Pair).collectLatest { (items, marked) ->
                val known = shelf.brief(items.map { it.songId }.distinct())
                val next = items.mapNotNull { item -> known[item.songId]?.let { NextSong(it.title, it.artist, it.durationMs, item.origin == Origin.USER && item.songId in marked, it.art) } }
                _state.update { it?.copy(next = next) }
            }
        }
        life.launch { state.filterNotNull().filter { it.rich }.map { it.next }.distinctUntilChanged { a, b -> a === b }.collectLatest { say(ShareMessage.Line(it)) } }
        life.launch { state.filterNotNull().filter { it.rich }.map { it.guestKeys }.distinctUntilChanged().collect { say(ShareMessage.Rules(it)) } }
        life.launch {
            for (song in asked) {
                val id = deck.add(song)
                if (id != null) marks.update { it + id }
                ShareMessage.Added(song.title, id != null).let { say(it); _added.tryEmit(it) }
            }
        }
    }

    private suspend fun beat() {
        val head = deck.head()
        _state.update { it?.copy(playing = head?.playing == true) }
        // Saat, yer okunduğu anda alınmalı.
        if (head != null) say(ShareMessage.Beat(number(head.item), head.positionMs.coerceAtLeast(0), head.playing, head.speed, nowUs()))
    }

    private suspend fun hearGuest(message: ShareMessage) {
        when (message) {
            is ShareMessage.Ping -> say(ShareMessage.Pong(message.id, nowUs()))
            is ShareMessage.Fetch -> wanted.trySend(message.number)
            is ShareMessage.Press -> if (_state.value?.guestKeys == true) deck.press(message.key)
            is ShareMessage.Add -> asked.trySend(message.song)
            is ShareMessage.Taste -> {
                deck.taste(if (message.on) message.artists else emptyMap())
                _state.update { it?.copy(tasted = message.on && message.artists.isNotEmpty()) }
            }
            is ShareMessage.Tuned -> _state.update { it?.copy(sync = if (message.on) Sync.TOGETHER else Sync.TUNING) }
            else -> Unit
        }
    }

    private suspend fun deliver(number: Int) {
        val file = sent[number]?.second ?: return
        val talk = talk ?: return
        try {
            val buffer = ByteArray(ShareTalk.CHUNK)
            file.cover?.takeIf { it.size <= ShareTalk.MOST_COVER }?.let { cover ->
                cover.indices.step(buffer.size).forEach { from ->
                    val size = minOf(buffer.size, cover.size - from)
                    cover.copyInto(buffer, 0, from, from + size)
                    io { talk.sendChunk(ShareMessage.Chunk(number, size, cover.size.toLong(), cover = true), buffer) }
                }
            }
            withContext(Dispatchers.IO) { file.open() }.use { audio ->
                var left = file.size
                while (left > 0 && number in near) {
                    val size = io { audio.readNBytes(buffer, 0, minOf(left, buffer.size.toLong()).toInt()) }
                    if (size <= 0) return
                    io { talk.sendChunk(ShareMessage.Chunk(number, size, file.size, cover = false), buffer) }
                    left -= size
                }
            }
        } catch (_: IOException) {
            // Dosya okunamadı ya da bağlantı koptu; kopmayı okuyan taraf bildirir.
        }
    }

    // Konuk

    private class Coming(val song: ShareSong, val file: File) {
        var uri: String? = null
        var got = 0L
        var total = 0L
        var failed = false
        val cover = java.io.ByteArrayOutputStream()
    }

    private val tracks = LinkedHashMap<Int, Coming>()
    private var speaker: TogetherSpeaker? = null
    private var beat: ShareMessage.Beat? = null
    private var clocks = ClockMatch()
    private var brain = SyncBrain()
    private val pings = HashMap<Int, Long>()
    private var pinged = 0

    private fun follow(life: CoroutineScope) {
        clocks = ClockMatch()
        brain = SyncBrain()
        pinged = 0
        val speaker = makeSpeaker(::press).also { speaker = it }
        life.launch { speaker.held.collect { held -> _state.update { it?.copy(held = held) } } }
        life.launch {
            while (true) {
                pings[++pinged] = nowUs()
                say(ShareMessage.Ping(pinged))
                pings.remove(pinged - 20)
                delay(if (pinged < 10) 120 else 2_000)
            }
        }
        life.launch {
            var told: Boolean? = null
            while (true) {
                tune(speaker)
                val on = _state.value?.sync == Sync.TOGETHER
                if (on != told) say(ShareMessage.Tuned(on))
                told = on
                delay(TUNE_MS)
            }
        }
    }

    private suspend fun hearLeader(message: ShareMessage, bytes: ByteArray?) {
        when (message) {
            is ShareMessage.Pong -> pings.remove(message.id)?.let { clocks.add(it, message.atUs, nowUs()) }
            is ShareMessage.Beat -> {
                val before = beat
                val changed = before?.number != message.number
                beat = message
                // Eski eşlik yeni şarkı ya da yeniden başlama için geçerli değildir.
                _state.update { it?.copy(playing = message.playing, sync = if (changed || message.playing && !before.playing) Sync.TUNING else it.sync) }
                if (changed) turn()
            }
            is ShareMessage.Track -> meet(message)
            is ShareMessage.Line -> _state.update { it?.copy(next = message.songs) }
            is ShareMessage.Rules -> _state.update { it?.copy(guestKeys = message.keys) }
            is ShareMessage.Added -> _added.tryEmit(message)
            is ShareMessage.Chunk -> bytes?.let { store(message, it) }
            else -> Unit
        }
    }

    /** Önder başka şarkıya geçti: ekrana o gelir, geride kalan dosyalar silinir. */
    private suspend fun turn() {
        val number = beat?.number ?: return
        // Önder geri de dönebilir; son birkaçı durur.
        val old = tracks.keys.toList().dropLast(KEPT).filter { it != number }
        val files = old.mapNotNull { tracks.remove(it)?.file }
        withContext(Dispatchers.IO) { files.forEach(File::delete) }
        show()
        line()
    }

    private fun show() {
        val now = beat?.let { tracks[it.number] }
        _state.update {
            it?.copy(
                song = now?.song, cover = now?.cover?.takeIf { cover -> cover.size() > 0 }?.toByteArray(),
                arriving = if (now == null || now.uri != null || now.failed) null else if (now.total > 0) (now.got.toFloat() / now.total).coerceIn(0f, 1f) else 0f,
                missing = now?.failed == true,
            )
        }
    }

    private suspend fun meet(message: ShareMessage.Track) {
        val coming = Coming(message.song, File(temp, "${message.number}.${message.song.extension.filter(Char::isLetterOrDigit).take(5)}"))
        tracks[message.number] = coming
        show()
        withContext(Dispatchers.IO) { temp.mkdirs() }
        val here = shelf.mine(message.song)
        when {
            here != null -> ready(coming, here)
            message.file && message.song.size + SPARE_BYTES < shelf.free() -> say(ShareMessage.Fetch(message.number))
            message.song.onlineKey != null -> ready(coming, OnlineUri.of(message.song.onlineKey))
            else -> {
                coming.failed = true
                show()
            }
        }
    }

    private suspend fun store(chunk: ShareMessage.Chunk, bytes: ByteArray) {
        val coming = tracks[chunk.number]?.takeIf { it.uri == null } ?: return
        if (chunk.cover) {
            if (coming.cover.size() + bytes.size <= ShareTalk.MOST_COVER) coming.cover.write(bytes)
            if (coming.cover.size() >= chunk.total) show()
            return
        }
        if (chunk.total != coming.song.size || coming.got + bytes.size > chunk.total) throw IOException("İstenmeyen dosya")
        withContext(Dispatchers.IO) { FileOutputStream(coming.file, coming.got > 0).use { it.write(bytes) } }
        val before = coming.got * 50 / chunk.total
        coming.got += bytes.size
        coming.total = chunk.total
        if (coming.got == chunk.total) ready(coming, coming.file.toURI().toString()) else if (coming.got * 50 / chunk.total != before) show()
    }

    private fun ready(coming: Coming, uri: String) {
        coming.uri = uri
        show()
        line()
    }

    private fun line() {
        val from = beat?.number
        val ready = tracks.filter { (_, coming) -> coming.uri != null }.map { (number, coming) -> SpeakerTrack(number, coming.uri!!, coming.song, coming.cover.toByteArray().takeIf { it.isNotEmpty() }) }
        // Çalan ve ondan sonra gelen; geri dönülen şarkı da tek başına çalınabilsin.
        val current = ready.filter { it.number == from }
        speaker?.line(current + tracks.keys.lastOrNull()?.takeIf { it != from }?.let { last -> ready.filter { it.number == last } }.orEmpty())
    }

    private fun tune(speaker: TogetherSpeaker) {
        val beat = beat ?: return
        val now = _state.value ?: return
        fun sync(value: Sync) {
            if (now.sync != value) _state.update { it?.copy(sync = value) }
        }
        val coming = tracks[beat.number]
        if (coming?.uri == null || !clocks.ready) {
            // Gelene dek eskisi çalmayı sürdürmez.
            if (speaker.wanted) speaker.pause()
            return sync(Sync.WAITING)
        }
        if (now.held) return sync(Sync.WAITING)
        val at = nowUs()
        val passed = if (beat.playing) ((clocks.theirs(at) - beat.atUs) / 1_000 * beat.speed).toLong() else 0
        val target = beat.positionMs + passed + now.delayMs
        val here = speaker.track
        // Konuk sıradakine bir an önce geçti; önder de geçmek üzere.
        if (here != null && here != beat.number && beat.playing && coming.song.durationMs > 0 && target > coming.song.durationMs - SOON_MS) return
        if (!beat.playing) {
            if (speaker.wanted) speaker.pause()
            if (here != beat.number || abs(speaker.positionMs - beat.positionMs) > 40) speaker.seek(beat.number, beat.positionMs)
            return sync(Sync.TOGETHER)
        }
        fun jump() {
            speaker.speed(beat.speed)
            speaker.seek(beat.number, (target + (brain.leadMs * beat.speed).toLong()).coerceAtLeast(0))
            speaker.play()
            brain.jumped(at / 1_000)
            sync(Sync.TUNING)
        }
        if (here != beat.number || !speaker.wanted) return jump()
        if (!speaker.running) return
        when (val act = brain.step(speaker.positionMs - target, at / 1_000)) {
            SyncBrain.Act.Stay -> Unit
            is SyncBrain.Act.Rate -> speaker.speed(beat.speed * act.value)
            SyncBrain.Act.Jump -> return jump()
        }
        sync(if (brain.tuned) Sync.TOGETHER else Sync.TUNING)
    }

    private suspend fun say(message: ShareMessage) {
        val talk = talk ?: return
        try {
            io { talk.send(message) }
        } catch (_: IOException) {
            // Bağlantının koptuğunu okuyan taraf bildirir.
        }
    }

    private suspend fun <T> io(block: () -> T): T = runInterruptible(Dispatchers.IO, block)

    private companion object {
        const val BEAT_MS = 400L
        const val TUNE_MS = 150L
        const val SOON_MS = 1_500L
        const val KEPT = 3
        const val RICH = 3
        const val BLENDS = 4
        const val MOST_ASKED = 10
        const val MOST_DELAY_MS = 500
        const val SPARE_BYTES = 80_000_000L
    }
}
