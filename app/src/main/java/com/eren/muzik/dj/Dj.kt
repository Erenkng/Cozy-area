package com.eren.muzik.dj

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import com.eren.muzik.player.QueueState
import kotlinx.coroutines.withTimeoutOrNull
import com.eren.muzik.core.Clock
import com.eren.muzik.player.DJ
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/** Konuşan. Testte sahtesi kullanılır. */
interface DjSpeaker {
    /** Türkçe ses var mı? İlk çağrıda motor açılır. */
    suspend fun ready(): Boolean

    /** Söylenen sözcük sayısı; ekrandaki plak bununla kıpırdar. */
    val word: StateFlow<Int>

    /** Söz birazdan söylenecek: üretilmesi zaman alan ses şimdiden hazırlanır. */
    fun ahead(text: String) = Unit

    /** [ahead] ile başlayan hazırlık bitince döner. */
    suspend fun prepare(text: String) = Unit

    /** Cümle bitince ya da iptal edilince döner. */
    suspend fun say(text: String)
}

/** DJ'in oynatıcıdan istedikleri. Testte sahtesi kullanılır. */
interface DjDeck {
    val queue: StateFlow<QueueState>

    /** İlk bölüm; sıranın yerine geçer. */
    fun start(songs: List<Long>)

    /** Sıradaki bölüm. [now] ise bekleyenlerin yerine geçer ve hemen çalar. */
    fun extend(songs: List<Long>, now: Boolean)

    /** Çalan kesilmeden, listeden gelip bekleyenlerin yerine bunlar geçer. */
    fun swap(songs: List<Long>) = Unit
}

/** DJ'in ayarları. */
interface DjPrefs {
    /** Yılbaşı sözleri; karla aynı ayar. */
    val djFestive: Flow<Boolean> get() = flowOf(false)
    val djVoice: Flow<Boolean>
    val djTaste: Flow<DjTaste>
    val djRest: Flow<Int>
    val djMemory: Flow<DjMemory>

    /** Seçilen duygular. */
    val djBlend: Flow<DjBlend> get() = flowOf(DjBlend())
    suspend fun setDjBlend(blend: DjBlend) = Unit
    suspend fun setDjMemory(memory: DjMemory)

    /** Kendini sınayan tahmin. */
    val djGuess: Flow<DjGuess> get() = flowOf(DjGuess())
    suspend fun setDjGuess(guess: DjGuess) = Unit

    /** Son oturumun saati; hiç olmadıysa 0. */
    val djSeen: Flow<Long> get() = flowOf(0)
    suspend fun setDjSeen(at: Long) = Unit
}

enum class DjProblem {
    /** Çalacak yeterli şarkı yok. */
    EMPTY,

    /** İstek için bir şey bulunamadı. */
    NOT_FOUND,

    /** İstek için internet gerekiyor. */
    OFFLINE,
}

/** [line] DJ'in son sözü, [title] bölümün kısa adı. */
data class DjState(val title: String? = null, val line: String? = null, val songs: List<Long> = emptyList(), val working: Boolean = false, val problem: DjProblem? = null)

/**
 * DJ'in oturumu. Şarkıları dörder dörder seçer; son şarkıya gelince sıradaki bölümü ekler, bölüm başında kısa bir söz
 * söyler. İki şarkı üst üste atlanırsa bölümü kendisi değiştirir. Başka bir liste açılınca oturum biter.
 */
class Dj(
    private val library: DjSource,
    private val settings: DjPrefs,
    private val deck: DjDeck,
    private val voice: DjSpeaker,
    /** Söz ve başlık. */
    private val lines: (DjBlock, DjCue) -> Pair<String, String>,
    private val playing: StateFlow<Boolean>,
    private val clock: Clock,
    /** Şarkılar karışıyorsa bitmesini bekler; DJ geçişin üstüne konuşmaz. */
    private val mixed: suspend () -> Unit = {},
    /** Bölümün şarkılarını birbirine iyi karışacak sıraya dizer; ilki yerinde kalır. */
    private val order: suspend (List<Long>) -> List<Long> = { it },
    private val settled: () -> Unit,
) {
    private class Planned(val block: DjBlock, val line: String, val title: String)

    private val _state = MutableStateFlow(DjState())
    val state: StateFlow<DjState> = _state
    private val _talking = MutableStateFlow(false)

    /** Konuşuyor: müzik kısılır. */
    val talking: StateFlow<Boolean> = _talking
    val active: Flow<Boolean> = deck.queue.map { it.context == DJ && it.items.isNotEmpty() }.distinctUntilChanged()

    private val turn = Mutex()
    private val planned = ArrayDeque<Planned>()
    private var current: Planned? = null
    private val used = LinkedHashSet<Long>()
    private val usedKeys = HashSet<String>()
    private val kinds = ArrayList<DjKind>()

    /** İstek sürüyor: sonraki bölümler de ona uyar. */
    private var wish: DjWish? = null
    private var wishLeft = 0
    private var skips = 0

    /** Bu oturumda dinlenenler ve değerleri. */
    private val tonight = ArrayList<Pair<Long, Double>>()
    private var brain: DjBrain? = null

    /** Çalan şarkı başlarken bilinenler; bitince tahminin doğruluğu ölçülür. */
    private var expected: Pair<Long, DjSigns>? = null
    private var previous: Long? = null

    /** Duygu yeni seçildi; ilk bölümde söylenir. */
    private var freshMood = false
    private val mind = DjMind()

    suspend fun start() = turn.withLock {
        planned.clear()
        used.clear()
        usedKeys.clear()
        kinds.clear()
        current = null
        wish = null
        skips = 0
        tonight.clear()
        expected = null
        previous = null
        mind.open(settings.djSeen.first(), clock.wallMs(), ZoneId.systemDefault(), settings.djFestive.first())
        settings.setDjSeen(clock.wallMs())
        begin(first = true)
    }

    /** "Havayı değiştir": bekleyenler atılır, başka türden bir bölüm hemen başlar. */
    suspend fun change() = turn.withLock {
        wish = null
        mind.changed()
        current?.let { remember(it.block.kind, good = false, weight = 0.5) }
        jump(apology = false)
    }

    /** Bu türden daha az. */
    suspend fun less() = turn.withLock {
        wish = null
        mind.refused()
        current?.let { remember(it.block.kind, good = false, weight = 4.0) }
        jump(apology = false)
    }

    /** Duyguyu değiştirir; DJ çalıyorsa yeni havaya hemen geçer. */
    suspend fun feel(blend: DjBlend) = turn.withLock {
        if (blend == settings.djBlend.first()) return@withLock
        settings.setDjBlend(blend)
        wish = null
        freshMood = blend.parts.isNotEmpty()
        if (deck.queue.value.context == DJ && deck.queue.value.items.isNotEmpty()) jump(apology = false)
    }

    suspend fun ask(text: String) = turn.withLock {
        if (text.isBlank()) return@withLock
        working {
            _state.update { it.copy(working = true, problem = null) }
            val brain = think()
            val asked = DjWish.of(text, brain.artists)
            val found = within(ASK_MS) { wanted(asked, brain) }
            if (found == null) {
                _state.update { it.copy(problem = if (library.online()) DjProblem.NOT_FOUND else DjProblem.OFFLINE) }
                return@working
            }
            wish = asked
            wishLeft = 2
            play(plan(found, brain, hour = null, apology = false), first = deck.queue.value.context != DJ)
        }
    }

    private suspend fun begin(first: Boolean) = working {
        _state.update { DjState(working = true) }
        val brain = think()
        // Alışkanlığı ya da dönemi söyleyen DJ, ilk bölümde de onu çalar.
        val known = if (first && settings.djBlend.first().parts.isEmpty()) mind.knows(brain.know.habit?.artist, brain.know.period.artist) { if (it.kind == DjRemark.Kind.HABIT) brain.block(DjKind.NOW, used) else brain.block(DjKind.ARTIST, used, it.name) } else null
        val block = known ?: choose(brain, WAIT_MS)
        if (block == null) {
            _state.value = DjState(problem = DjProblem.EMPTY)
        } else {
            play(plan(block, brain, hour = Instant.ofEpochMilli(clock.wallMs()).atZone(ZoneId.systemDefault()).hour, apology = false), first)
        }
    }

    /** Yarıda kesilirse "hazırlanıyor" takılı kalmasın. */
    private suspend fun working(run: suspend () -> Unit) = try {
        run()
    } finally {
        _state.update { it.copy(working = false) }
    }

    private suspend fun jump(apology: Boolean) = working {
        if (deck.queue.value.context != DJ) return@working begin(first = true)
        _state.update { it.copy(working = true, problem = null) }
        val brain = think()
        planned.clear()
        val block = choose(brain, WAIT_MS)
        if (block == null) _state.update { it.copy(working = false, problem = DjProblem.EMPTY) } else play(plan(block, brain, null, apology), first = false)
    }

    private fun play(next: Planned, first: Boolean) {
        planned.clear()
        planned += next
        skips = 0
        if (first) deck.start(next.block.songs) else deck.extend(next.block.songs, now = true)
    }

    /** [patience]: internetten arama hepsi bir arada en çok bu kadar sürer; sonra telefondaki şarkılar çalar. */
    private suspend fun choose(brain: DjBrain, patience: Long): DjBlock? {
        val until = clock.elapsedMs() + patience
        wish?.let { asked ->
            if (wishLeft-- > 0) within(patience) { wanted(asked, brain) }?.let { return it }
            wish = null
        }
        val online = library.online()
        val taste = settings.djTaste.first()
        val memory = settings.djMemory.first()
        val blend = settings.djBlend.first()
        for (kind in brain.order(memory, kinds, taste, online)) {
            val block = if (kind.online) within(until - clock.elapsedMs()) {
                if (blend.parts.isEmpty()) library.discover(kind, brain.artists, brain.knownKeys + usedKeys) else library.feeling(blend, brain.knownKeys + usedKeys)
            } else brain.block(kind, used)
            if (block != null) return block
        }
        // Hepsi tükendi: baştan başlansın, müzik susmasın.
        if (used.isEmpty()) return null
        used.clear()
        return DjKind.entries.firstNotNullOfOrNull { brain.block(it, used) }
    }

    /** Süre dolunca hemen döner: yanıt vermeyen sunucunun bağlantısı kapanana dek beklenmez, arkada kendi biter. */
    private suspend fun <T : Any> within(ms: Long, search: suspend () -> T?): T? {
        if (ms <= 0) return null
        val alone = CoroutineScope(currentCoroutineContext().minusKey(Job) + SupervisorJob())
        return try {
            withTimeoutOrNull(ms) { alone.async { search() }.await() }
        } finally {
            alone.cancel()
        }
    }

    private suspend fun wanted(asked: DjWish, brain: DjBrain): DjBlock? = when (asked) {
        is DjWish.Kind -> if (asked.kind.online) library.discover(asked.kind, brain.artists, brain.knownKeys + usedKeys)
        else brain.block(asked.kind, used, asked.wanted, asked = true) ?: asked.wanted?.let { library.search(it, usedKeys) }
        is DjWish.Search -> library.search(asked.text, usedKeys)
    }

    private suspend fun plan(chosen: DjBlock, brain: DjBrain, hour: Int?, apology: Boolean): Planned {
        val block = chosen.copy(songs = order(chosen.songs))
        used += block.songs
        usedKeys += brain.keysOf(block.songs)
        kinds += block.kind
        val about = block.facts.name?.takeIf { block.kind == DjKind.ARTIST }?.let { library.about(it) }
        val (line, title) = lines(block, DjCue(hour, apology, about, mind.remark(opening = hour != null, apology), if (wish == null) settings.djBlend.first().moods else emptyList(), freshMood))
        freshMood = false
        if (settings.djVoice.first()) voice.ahead(line)
        return Planned(block, line, title)
    }

    private suspend fun remember(kind: DjKind, good: Boolean, weight: Double = 1.0) = settings.setDjMemory(settings.djMemory.first().heard(kind, good, weight))

    /** Oynatma servisi yaşadıkça çalışır; ekran kapalıyken de. */
    suspend fun watch() = coroutineScope {
        var before: Long? = null
        // Şarkının gerçekten çaldığı süre: duraklatılan sayılmaz, hiç açılamayan şarkı da "beğenilmedi" olmaz.
        var listened = 0L
        var since: Long? = null
        launch {
            playing.collect { on ->
                since?.let { listened += clock.elapsedMs() - it }
                since = if (on) clock.elapsedMs() else null
            }
        }
        launch {
            deck.queue.map { state -> if (state.context == DJ) state.current?.let { it.id to it.songId } else null }.distinctUntilChanged().collectLatest { now ->
                val old = before
                before = now?.second
                val played = listened + (since?.let { clock.elapsedMs() - it } ?: 0)
                listened = 0
                if (since != null) since = clock.elapsedMs()
                // Servis açılırken sıra bir an boştur; o an DJ bitmiş sayılmaz.
                if (now == null) return@collectLatest if (old != null) leave() else Unit
                if (old != null && played > 0) judge(old, played, now.second)
                val opened = enter(now.second)
                expect(now.second)
                if (fill()) this@coroutineScope.launch {
                    delay(SETTLE_MS)
                    settled()
                }
                if (opened != null) talk(opened)
            }
        }
    }

    private suspend fun leave() = turn.withLock {
        planned.clear()
        current = null
        brain = null
        expected = null
        _state.value = DjState()
    }

    /** Biten şarkı tuttu mu? Geçiş sırasında hazırlanan yeni bölümün kendisi sayılmaz. */
    private suspend fun judge(songId: Long, playedMs: Long, next: Long) = turn.withLock {
        val block = current?.block?.takeIf { songId in it.songs } ?: return@withLock
        val song = brain?.song(songId)
        val length = song?.durationMs ?: 0
        val value = DjPlay(songId, clock.wallMs(), playedMs, completed = length > 0 && playedMs >= length - END_MS, signals = DjSignal.KNOWN or DjSignal.NEXT).value(length) ?: 0.0
        tonight += songId to value
        expected?.takeIf { it.first == songId }?.let { (_, signs) -> settings.setDjGuess(settings.djGuess.first().learn(signs, value)) }
        previous = songId
        if (planned.firstOrNull()?.block?.songs?.firstOrNull() == deck.queue.value.current?.songId && songId != block.songs.last()) return@withLock
        val good = playedMs >= SKIP_MS
        skips = if (good) 0 else skips + 1
        mind.heard(good)
        remember(block.kind, good)
        if (deck.queue.value.context != DJ) return@withLock
        // Denenen yeni şarkı tutmadıysa ikincisi beklenmez: hemen tanıdık bir bölüme geçilir.
        if (skips >= 2 || skips == 1 && block.kind.daring && songId != block.songs.last()) {
            wish = null
            if (skips < 2) mind.tried()
            jump(apology = true)
        } else if (value < -0.4) adjust(block, next)
    }

    /** Bir şarkı geçildi: bölümün kalanı az önce olanlara göre yeniden tartılır. İstenen bölüme dokunulmaz. */
    private suspend fun adjust(block: DjBlock, playing: Long) {
        if (block.kind == DjKind.REQUEST || wish != null || planned.isNotEmpty()) return
        val left = block.songs.dropWhile { it != playing }.drop(1).ifEmpty { return }
        val fresh = think()
        val better = fresh.better(left, used) ?: return
        val songs = block.songs - left.toSet() + better
        used += better
        usedKeys += fresh.keysOf(better)
        current = current?.let { Planned(it.block.copy(songs = songs), it.line, it.title) }
        _state.update { it.copy(songs = songs) }
        deck.swap(better)
    }

    private suspend fun think(): DjBrain = library.brain(DjAsk(settings.djRest.first(), settings.djBlend.first(), settings.djGuess.first(), tonight.toList())).also { brain = it }

    /** Çalan ya da sıradaki şarkının seçilme nedenleri; DJ'in değilse boş. */
    suspend fun why(songId: Long): List<DjWhy> = turn.withLock {
        val block = (listOfNotNull(current) + planned).map { it.block }.firstOrNull { songId in it.songs } ?: return@withLock emptyList()
        val before = deck.queue.value.items.let { items -> items.getOrNull(items.indexOfLast { it.songId == songId } - 1)?.songId }
        (brain ?: think()).why(songId, before, block.kind, block.facts)
    }

    /** DJ'in kullanıcı hakkında öğrendikleri. Çalmıyorken de bakılır. */
    suspend fun portrait(): DjPortrait {
        val guess = settings.djGuess.first()
        return library.brain(DjAsk(settings.djRest.first(), DjBlend(), guess)).know.portrait(guess)
    }

    /** Yeni bölümün ilk şarkısı mı? */
    private suspend fun enter(songId: Long): Planned? = turn.withLock {
        val next = planned.firstOrNull()?.takeIf { it.block.songs.firstOrNull() == songId } ?: return@withLock null
        planned.removeFirst()
        current = next
        _state.value = DjState(next.title, next.line, next.block.songs)
        next
    }

    /** Şarkı başlarken ne umulduğu yazılır; bitince karşılaştırılır. */
    private suspend fun expect(songId: Long) = turn.withLock {
        expected = brain?.let { known -> known.song(songId)?.let { songId to known.signs(it, previous) } }
    }

    /** Çalandan sonra en çok bir şarkı kaldıysa sıradaki bölüm eklenir. */
    private suspend fun fill(): Boolean = turn.withLock {
        val state = deck.queue.value
        if (state.context != DJ || planned.isNotEmpty() || state.items.lastIndex - state.currentIndex > 1) return@withLock false
        val brain = think()
        val next = plan(choose(brain, ONLINE_MS) ?: return@withLock false, brain, hour = null, apology = false)
        planned += next
        deck.extend(next.block.songs, now = false)
        true
    }

    private suspend fun talk(next: Planned) {
        if (!settings.djVoice.first() || !voice.ready()) return
        // Çevrimiçi şarkı gecikebilir; müzik başlasın, sonra konuşsun.
        playing.first { it }
        // Ses hazır olmadan müzik kısılıp beklenmez.
        voice.prepare(next.line)
        mixed()
        delay(INTRO_MS)
        _talking.value = true
        try {
            delay(DUCK_MS)
            voice.say(next.line)
        } finally {
            _talking.value = false
        }
    }

    private companion object {
        const val SKIP_MS = 30_000L

        /** Sonuna bu kadar kala biten şarkı bitmiş sayılır: karışım sonunu yer. */
        const val END_MS = 25_000L
        const val INTRO_MS = 900L
        const val DUCK_MS = 380L
        const val SETTLE_MS = 2_500L

        /** Sıradaki bölüm şarkı çalarken hazırlanır; acelesi yok. */
        const val ONLINE_MS = 12_000L

        /** Kullanıcı ekrana bakıp bekliyor: en çok bu kadar, sonra telefondakiler çalar. */
        const val WAIT_MS = 5_000L

        /** Yazılan istek yalnız internette bulunabilir. */
        const val ASK_MS = 10_000L
    }
}
