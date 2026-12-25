package com.eren.muzik.pc.audio

import com.eren.muzik.core.Clock
import com.eren.muzik.mix.Mix
import com.eren.muzik.mix.Mixing
import com.eren.muzik.mix.ReadyMix
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.player.EqualizerFlow
import com.eren.muzik.player.SoundTuning
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Çalınacak sıra öğesi. */
data class Track(val item: Long, val uri: String)

/** O anda duyulan. [positionMs] [at] anına ait. */
data class Heard(val item: Long?, val positionMs: Long = 0, val at: Long = 0, val playing: Boolean = false, val buffering: Boolean = false)

interface EngineListener {
    /** Duyulan şarkı kendiliğinden [item] oldu; önceki sonuna dek çaldı. */
    fun moved(item: Long)

    /** Son şarkı bitti. */
    fun ended()

    /** [item] çalınamadı. */
    fun failed(item: Long, problem: Throwable?)
}

/**
 * Bilgisayarın ses motoru. Tek iş parçacığı on milisaniyelik parçalar hazırlar: çalan şarkı, hazırsa iki şarkının
 * karışımı, sonra sıradaki. Şarkılar arasında boşluk olmaz. Eşit ses, eşitleyici ve ses düzeyi burada uygulanır. Ses
 * hoparlöre biraz önden yazıldığı için ekrana söylenen yer hep duyulandır, yazılan değil.
 */
class Engine(private val out: SoundOut, private val clock: Clock, private val meter: BeatMeter, private val listener: EngineListener, private val open: (Track, Long) -> PcmStream) {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    private class Deck(val track: Track, val stream: PcmStream) {
        var at = stream.from
    }

    private var deck: Deck? = null
    private var next: Track? = null
    private var ahead: Deck? = null
    private var mix: ReadyMix? = null

    /** Süren karışım ve neresinde olunduğu; [coming] arkasından gelecek şarkı. */
    private class Blend(val ready: ReadyMix, val going: Track, val coming: Deck) {
        var at = 0
    }

    private var blend: Blend? = null

    /** Kol elle itilirken iki şarkı birden çalar. */
    private class Hand(val coming: Deck) {
        /** Şu an uygulanan yer; [fader]'a yumuşakça yaklaşır. */
        var place = 0f
    }

    private var hand: Hand? = null

    /** Geçiş kolu: 0 çalan şarkı, 1 sıradaki. */
    @Volatile private var fader = 0f
    private val _byHand = MutableStateFlow<Float?>(null)

    /** Kol elle tutuluyorsa yeri, değilse null. */
    val byHand: StateFlow<Float?> = _byHand
    @Volatile private var playing = false
    private var opened = false
    private var finished = false
    private var closed = false

    /** Hoparlöre yazılan her parçanın kimin neresi olduğu. */
    private class Mark(val out: Long, val item: Long, val frame: Long)

    private val marks = ArrayDeque<Mark>()
    private var written = 0L
    private var told: Long? = null
    private var toldFrame = 0L

    private val _heard = MutableStateFlow(Heard(null))
    val heard: StateFlow<Heard> = _heard

    /** Süren karışım; duyulduğu sürece. */
    private val _mixing = MutableStateFlow<Mixing?>(null)
    val mixing: StateFlow<Mixing?> = _mixing

    @Volatile var volume = 1f
    @Volatile var tuning = SoundTuning()

    /** Sıra öğelerinin kazancı, desibel. */
    @Volatile var gains: Map<Long, Double> = emptyMap()

    private val block = FloatArray(BLOCK * 2)
    private val spare = FloatArray(BLOCK * 2)
    private val mono = FloatArray(BLOCK)
    private val equalizer = EqualizerFlow(BufferedPcm.RATE, 2)
    private var loud = 0f
    private var gain = 0.0
    private var gainOf: Long? = null

    init {
        thread(name = "ses", isDaemon = true, priority = Thread.MAX_PRIORITY) { run() }
    }

    fun load(track: Track, positionMs: Long, play: Boolean) = lock.withLock {
        drop()
        deck = deck(track, open(track, positionMs * BufferedPcm.RATE / 1_000))
        playing = play
        clear()
        tell(track.item, positionMs)
        changed.signalAll()
    }

    /** Bittiğinde çalacak olan; değiştiyse hazırlanmış olan bırakılır. */
    fun setNext(track: Track?) = lock.withLock {
        if (track == next) return@withLock
        next = track
        ahead?.stream?.close()
        ahead = null
    }

    /**
     * Geçiş kolunu [to]'ya iter (0-1). İlk itişte sıradaki şarkı baştan başlar ve altına girer; sona dayanınca çalan o
     * olur, başa dönünce susar. Sırada şarkı yoksa ya da hazır karışım sürüyorsa hiçbir şey yapmaz.
     */
    fun slide(to: Float) = lock.withLock {
        fader = to.coerceIn(0f, 1f)
        if (hand == null && fader > 0f && deck != null) {
            val track = next ?: return@withLock
            hand = Hand(ahead?.takeIf { it.track == track && it.at == 0L }?.let { deck(track, it.stream) } ?: deck(track, open(track, 0)))
            ahead = null
        }
        if (hand != null) _byHand.value = fader
    }

    fun setMix(ready: ReadyMix?) = lock.withLock { mix = ready }

    fun play() = lock.withLock {
        if (deck == null && blend == null || playing) return@withLock
        playing = true
        // Uzun durulduysa kulaklık takılmış ya da çıkarılmış olabilir; ses o anki aygıttan sürer.
        if (opened && clock.elapsedMs() - pausedAt > REOPEN_MS) {
            opened = out.open()
            running = true
            seek(position())
        }
        changed.signalAll()
    }

    fun pause() = lock.withLock {
        if (!playing) return@withLock
        playing = false
        pausedAt = clock.elapsedMs()
        if (opened) out.pause()
        running = false
        tell(_heard.value.item, position())
    }

    fun seek(positionMs: Long) = lock.withLock {
        val item = _heard.value.item ?: return@withLock
        // Duyulan şarkı bitmek üzereyken sıradaki yazılmaya başlanmıştır; geri dönülen onun önündedir.
        val track = recent.find { it.item == item } ?: return@withLock
        val after = (deck ?: blend?.coming)?.track?.takeIf { it != track } ?: next
        val again = blend?.ready ?: mix
        load(track, positionMs.coerceAtLeast(0), playing)
        next = after
        mix = again
    }

    fun stop() = lock.withLock {
        drop()
        playing = false
        clear()
        _heard.value = Heard(null)
    }

    fun close() = lock.withLock {
        closed = true
        drop()
        changed.signalAll()
    }

    /** Çalacak bir şey yüklü değil: hiç yüklenmedi, bitti ya da açılamadı. */
    val idle: Boolean get() = lock.withLock { finished || deck == null && blend == null }

    /** Şu an duyulan yer. */
    fun position(): Long = _heard.value.let { if (it.playing && !it.buffering) it.positionMs + clock.elapsedMs() - it.at else it.positionMs }

    /** Son çalanlar; duyulmakta olan hep buradadır. */
    private val recent = ArrayDeque<Track>()
    private var pausedAt = 0L
    private var running = false

    /** Yazılamadan kalan parça hangi yüklemeye ait. */
    private var epoch = 0

    private fun deck(track: Track, stream: PcmStream): Deck {
        recent.remove(track)
        recent.addLast(track)
        if (recent.size > 4) recent.removeFirst()
        return Deck(track, stream)
    }

    private fun drop() {
        deck?.stream?.close()
        ahead?.stream?.close()
        blend?.coming?.stream?.close()
        hand?.coming?.stream?.close()
        hand = null
        fader = 0f
        _byHand.value = null
        deck = null
        ahead = null
        blend = null
        finished = false
        gainOf = null
    }

    private fun clear() {
        if (opened) out.flush()
        marks.clear()
        written = 0
        epoch++
        loud = 0f
        told = null
        _mixing.value = null
        meter.reset()
    }

    private fun tell(item: Long?, positionMs: Long, buffering: Boolean = false) {
        _heard.value = Heard(item, positionMs, clock.elapsedMs(), playing, buffering)
    }

    private fun run() {
        var stuck = 0L
        var stuckAt = 0L
        var left = 0
        var leftOf = 0
        while (true) {
            var frames = 0
            var of = 0
            lock.withLock {
                while (!closed && !playing) changed.await()
                if (closed) {
                    if (opened) out.close()
                    return
                }
                if (!opened) opened = out.open()
                else if (!running) out.resume()
                running = opened
                of = epoch
                if (opened) {
                    // Duraklatınca yarım kalan parça önce tamamlanır.
                    frames = if (left > 0 && leftOf == epoch) left else make()
                    follow()
                }
            }
            if (!opened) {
                // Ses aygıtı yok; takılınca sürer.
                Thread.sleep(500)
                continue
            }
            left = 0
            if (frames > 0) {
                val done = out.write(block, frames)
                if (done < frames) {
                    block.copyInto(block, 0, done * 2, frames * 2)
                    left = frames - done
                    leftOf = of
                }
            } else Thread.sleep(5)
            // Kulaklık çıkarılınca eski aygıt susar: ses ilerlemiyorsa yenisi açılır.
            val now = out.heard
            if (now != stuck || frames == 0 || !playing) {
                stuck = now
                stuckAt = clock.elapsedMs()
            } else if (clock.elapsedMs() - stuckAt > 1_500) lock.withLock {
                opened = out.open()
                stuckAt = clock.elapsedMs()
                seek(position())
            }
        }
    }

    /** Sıradaki parçayı [block]'a koyar. */
    private fun make(): Int {
        if (finished) return 0
        val current = blend
        val frames = if (current != null) blended(current) else plain()
        if (frames <= 0) return 0
        if (!equalizer.idle(tuning)) for (n in 0 until frames) {
            block[2 * n] = equalizer.one(0, block[2 * n].toDouble()).toFloat()
            block[2 * n + 1] = equalizer.one(1, block[2 * n + 1].toDouble()).toFloat()
            equalizer.endFrame()
        }
        val wanted = volume
        for (n in 0 until frames) {
            // Beş yüzde bir saniyede yerine oturur; çıtlamaz.
            loud += (wanted - loud) * 0.01f
            block[2 * n] *= loud
            block[2 * n + 1] *= loud
        }
        if (meter.active) {
            for (n in 0 until frames) mono[n] = (block[2 * n] + block[2 * n + 1]) / 2 / loud.coerceAtLeast(0.05f)
            meter.feed(mono, frames, BufferedPcm.RATE, written * 1_000_000 / BufferedPcm.RATE)
        }
        written += frames
        return frames
    }

    private fun plain(): Int {
        val now = deck ?: return 0
        hand?.let { return both(now, it) }
        prepareNext(now)
        val ready = mix?.takeIf { it.from == now.track.item.toString() && it.to == next?.item.toString() && now.at <= it.mix.from }
        val most = if (ready != null) minOf(BLOCK.toLong(), ready.mix.from - now.at).toInt() else BLOCK
        if (ready != null && most == 0) {
            startBlend(now, ready)
            return blend?.let(::blended) ?: 0
        }
        val frames = now.stream.read(block, 0, most)
        if (frames > 0) {
            level(now.track.item, frames)
            mark(now.track.item, now.at)
            now.at += frames
            return frames
        }
        if (frames < 0) advance(now)
        return 0
    }

    /** İki şarkı birden; güçleri kolun yerinden. */
    private fun both(now: Deck, hand: Hand): Int {
        if (hand.coming.stream.ready < BLOCK && hand.coming.stream.problem == null && hand.coming.at == 0L) {
            // Sıradaki daha açılmadı: çalan tek başına sürer.
            val alone = now.stream.read(block, 0, BLOCK).coerceAtLeast(0)
            if (alone > 0) {
                level(now.track.item, alone)
                mark(now.track.item, now.at)
                now.at += alone
            } else finishHand(now, hand, toComing = true)
            return alone
        }
        val going = now.stream.read(block, 0, BLOCK)
        if (going > 0) level(now.track.item, going)
        val from = going.coerceAtLeast(0)
        for (i in from * 2 until BLOCK * 2) block[i] = 0f
        val got = hand.coming.stream.read(spare, 0, BLOCK).coerceAtLeast(0)
        val factor = 10.0.pow((gains[hand.coming.track.item] ?: 0.0) / 20).toFloat()
        // Çalan bittiyse kol kendiliğinden sona gider.
        val wanted = if (going < 0) 1f else fader
        for (n in 0 until BLOCK) {
            hand.place += (wanted - hand.place) * 0.0009f
            val angle = hand.place * (Math.PI / 2).toFloat()
            val out = cos(angle)
            val into = sin(angle) * factor
            for (c in 0..1) block[2 * n + c] = block[2 * n + c] * out + if (n < got) spare[2 * n + c] * into else 0f
        }
        val half = hand.place >= 0.5f
        mark(if (half) hand.coming.track.item else now.track.item, if (half) hand.coming.at else now.at)
        now.at += from
        hand.coming.at += got
        if (hand.place > 0.985f) finishHand(now, hand, toComing = true)
        else if (hand.place < 0.015f && fader == 0f) finishHand(now, hand, toComing = false)
        return BLOCK
    }

    private fun finishHand(now: Deck, hand: Hand, toComing: Boolean) {
        if (toComing) {
            now.stream.close()
            deck = hand.coming
            next = null
            mix = null
            gainOf = hand.coming.track.item
            gain = gains[hand.coming.track.item] ?: 0.0
        } else hand.coming.stream.close()
        this.hand = null
        fader = 0f
        _byHand.value = null
    }

    private fun startBlend(now: Deck, ready: ReadyMix) {
        val track = next ?: return
        ahead?.stream?.close()
        ahead = null
        now.stream.close()
        blend = Blend(ready, now.track, deck(track, open(track, ready.mix.join)))
        deck = null
        mix = null
        next = null
        val mix = ready.mix
        _mixing.value = Mixing(now.track.item, track.item, mix.from.toMs(), mix.length.toLong().toMs(), mix.join.toMs())
    }

    private fun blended(now: Blend): Int {
        val mix = now.ready.mix
        val total = mix.length + Mix.BLEND
        val frames = minOf(BLOCK, total - now.at)
        for (i in 0 until frames * 2) block[i] = mix.sound[now.at * 2 + i] / 32_768f
        // Son kısımda karışımdan canlı sese geçilir. İkisi aynı ses; hazır değilse birazcık beklenir.
        val skip = (mix.length - now.at).coerceIn(0, frames)
        val live = frames - skip
        if (live > 0) {
            if (now.coming.stream.ready < live && now.coming.stream.problem == null) return 0
            val got = now.coming.stream.read(spare, 0, live).coerceAtLeast(0)
            val factor = 10.0.pow((gains[now.coming.track.item] ?: 0.0) / 20).toFloat()
            for (n in 0 until got) {
                val x = (now.at + skip + n - mix.length + 1f) / Mix.BLEND
                for (c in 0..1) block[(skip + n) * 2 + c] = block[(skip + n) * 2 + c] * (1 - x) + spare[n * 2 + c] * factor * x
            }
            now.coming.at += got
        }
        val half = now.at >= mix.length / 2
        mark(if (half) now.coming.track.item else now.going.item, if (half) mix.join - mix.length + now.at else mix.from + now.at)
        now.at += frames
        if (now.at >= total) {
            deck = now.coming
            blend = null
            gainOf = now.coming.track.item
            gain = gains[now.coming.track.item] ?: 0.0
        }
        return frames
    }

    /** Bitmesine az kala sıradaki açılır. */
    private fun prepareNext(now: Deck) {
        val track = next ?: return
        // Akış bitince [ready] son kalanı verir; altı saniyelik önbellek dolu değilse şarkının sonu gelmiştir.
        if (ahead == null && now.stream.ready < AHEAD && now.at - now.stream.from > BufferedPcm.RATE) ahead = Deck(track, open(track, 0))
    }

    private fun advance(now: Deck) {
        val failed = now.stream.problem != null && now.at == now.stream.from
        if (failed) {
            finished = true
            playing = false
            tell(now.track.item, now.at.toMs())
            listener.failed(now.track.item, now.stream.problem)
            return
        }
        val track = next
        now.stream.close()
        if (track == null) {
            finished = true
            return
        }
        deck = ahead?.let { deck(track, it.stream) } ?: deck(track, open(track, 0))
        ahead = null
        next = null
    }

    /** Şarkının kazancı ilk örnekte değişir; çalarken öğrenilirse yavaşça geçilir. */
    private fun level(item: Long, frames: Int) {
        val target = gains[item] ?: 0.0
        if (gainOf != item) gain = target
        gainOf = item
        if (gain == 0.0 && target == 0.0) return
        var factor = 10.0.pow(gain / 20).toFloat()
        val step = 4.0 / BufferedPcm.RATE
        for (n in 0 until frames) {
            if (gain != target) {
                gain = if (abs(target - gain) <= step) target else gain + if (target > gain) step else -step
                factor = 10.0.pow(gain / 20).toFloat()
            }
            block[2 * n] *= factor
            block[2 * n + 1] *= factor
        }
    }

    private fun mark(item: Long, frame: Long) {
        marks.addLast(Mark(written, item, frame))
    }

    /** Duyulan yeri bulur, söyler. */
    private fun follow() {
        val now = out.heard
        meter.heard(now * 1_000_000 / BufferedPcm.RATE, clock.elapsedMs())
        while (marks.size > 1 && marks[1].out <= now) marks.removeFirst()
        val mark = marks.firstOrNull()
        if (mark == null) {
            // Daha hiçbir şey duyulmadı: ağdan ya da diskten bekleniyor.
            val at = deck ?: blend?.coming ?: return
            if (_heard.value.item == at.track.item) _heard.value = _heard.value.copy(playing = playing, buffering = true, at = clock.elapsedMs())
            return
        }
        val frame = mark.frame + (now - mark.out).coerceIn(0, BLOCK.toLong())
        val before = _heard.value
        val waiting = !finished && now >= written && written > 0
        tell(mark.item, frame.toMs().coerceAtLeast(0), waiting)
        // Tek şarkı yinelenince öğe aynı kalır, yer başa döner.
        if (told != null && (told != mark.item || frame < toldFrame - BufferedPcm.RATE)) listener.moved(mark.item)
        told = mark.item
        toldFrame = frame
        _mixing.value?.let { if (it.progress(mark.item, frame.toMs()) == null && before.item == mark.item && (mark.item == it.to || frame.toMs() < it.fromMs - 1_000)) _mixing.value = null }
        if (now != lastHeard) {
            lastHeard = now
            movedAt = clock.elapsedMs()
        }
        // Bazı aygıtların sayacı son birkaç kareyi hiç göstermez.
        if (finished && (now >= written || clock.elapsedMs() - movedAt > 400)) {
            playing = false
            tell(mark.item, frame.toMs())
            listener.ended()
        }
    }

    private var lastHeard = 0L
    private var movedAt = 0L

    private fun Long.toMs() = this * 1_000 / BufferedPcm.RATE

    private companion object {
        const val BLOCK = 480
        const val REOPEN_MS = 5_000L
        const val AHEAD = 5 * BufferedPcm.RATE
    }
}
