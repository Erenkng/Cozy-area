package com.eren.muzik.ui.wallpaper

import kotlin.math.exp
import kotlin.random.Random

enum class WallStyle {
    /** Sözlerin arkasındaki sıvı; şarkı değişince yeni renk patlar. */
    LIQUID,

    /** Üst üste kayan dalgalar. */
    SILK,

    /** Gökte dalgalanan perde. */
    AURORA,

    /** Ortadan yayılan halkalar. */
    PULSE,

    /** Dönen plak; ortasında çalan şarkının kapağı. */
    RECORD,
}

/** Canlı duvar kâğıdının ayarı. [shade] 0-100: simgeler okunsun diye ne kadar koyu. */
data class WallTuning(
    val style: WallStyle = WallStyle.LIQUID,
    val shade: Int = USUAL,
    /** Müzik dururken de ağır ağır akar. */
    val always: Boolean = false,
    /** Boş yere çift dokununca çalar ya da durur. */
    val tapPlays: Boolean = false,
) {
    fun save(): String = "${style.name};$shade;${if (always) 1 else 0};${if (tapPlays) 1 else 0}"

    companion object {
        const val USUAL = 25

        fun restore(text: String?): WallTuning {
            val parts = text?.split(';')?.takeIf { it.size == 4 } ?: return WallTuning()
            val style = WallStyle.entries.find { it.name == parts[0] } ?: return WallTuning()
            return WallTuning(style, parts[1].toIntOrNull()?.coerceIn(0, 100) ?: USUAL, parts[2] == "1", parts[3] == "1")
        }
    }
}

/** Ekrandaki anın kendisi; çizimden ve Android'den bağımsız. Yalnız çizen iş parçacığında kullanılır. */
class WallScene(first: List<Int>, private val random: Random = Random.Default) {
    /** Dokunulan yerden yayılan halka. [age] saniye. */
    class Ripple(val x: Float, val y: Float) {
        var age = 0f
            internal set
    }

    var before = first
        private set
    var now = first
        private set

    /** Eski renklerden yenisine, 0-1; 1 iken geçiş yoktur. */
    var go = 1f
        private set
    var fromX = 0.5f
        private set
    var fromY = 0.5f
        private set
    var way = 1f
        private set
    var time = random.nextFloat() * 90
        private set
    var pulse = 0f
        private set

    /** Plağın açısı, derece. */
    var turn = 0f
        private set

    /** Akışın hızı: çalarken 1, dururken yavaşça 0. */
    var pace = 0f
        private set
    val ripples = ArrayDeque<Ripple>()

    /** Yeni şarkının renkleri. [soft] değilse hemen. */
    fun recolor(colors: List<Int>, soft: Boolean) {
        if (colors == now) return
        if (!soft) {
            now = colors
            before = colors
            go = 1f
            return
        }
        // Geçiş yarıdaysa o an çoğunlukta olan renkten başlanır.
        before = if (go < 0.5f) before else now
        now = colors
        go = 0f
        fromX = 0.22f + 0.56f * random.nextFloat()
        fromY = 0.25f + 0.45f * random.nextFloat()
        way = if (random.nextBoolean()) 1f else -1f
    }

    fun touch(x: Float, y: Float) {
        if (ripples.size >= MOST_RIPPLES) ripples.removeFirst()
        ripples.addLast(Ripple(x, y))
    }

    /** [flow] istenen hız 0-1, [beat] o an duyulan vuruşun gücü 0-1. */
    fun step(seconds: Float, flow: Float, beat: Float) {
        // Uzun aradan sonra sahne sıçramasın.
        val dt = seconds.coerceIn(0f, 0.1f)
        pace += (flow - pace) * (1 - exp(-dt * 2.2f))
        if (flow == 0f && pace < 0.01f) pace = 0f
        // Vuruşta hızla kabarır, yavaşça iner.
        val rate = if (beat > pulse) 48f else 10f
        pulse += (beat - pulse) * (1 - exp(-dt * rate))
        if (beat == 0f && pulse < 0.003f) pulse = 0f
        time += dt * (pace + pulse * 5f)
        turn = (turn + dt * pace * 32f) % 360f
        if (go < 1f) go = (go + dt / CHANGE_SECONDS).coerceAtMost(1f)
        ripples.forEach { it.age += dt }
        while (ripples.isNotEmpty() && ripples.first().age > RIPPLE_SECONDS) ripples.removeFirst()
    }

    /** Hiçbir şey kıpırdamıyor: yeni kare çizmeye gerek yok. */
    val still: Boolean get() = pace == 0f && pulse == 0f && go >= 1f && ripples.isEmpty()

    companion object {
        const val CHANGE_SECONDS = 2.8f
        const val RIPPLE_SECONDS = 1.3f
        private const val MOST_RIPPLES = 4
    }
}

/** Kareler arası süre ve hareketin sınırı; pil ayarlarına göre. */
object WallPace {
    /** [light] görsel efektler hafif. Uzaktan bakılan ağır akış için saniyede 30 kare yeter. */
    fun gapMs(playing: Boolean, light: Boolean): Long = if (light) 50 else if (playing) 33 else 50

    /** Akış hızı. Pil tasarrufu akışları durdurduysa ya da telefonun animasyonları kapalıysa hiç akmaz. */
    fun flow(playing: Boolean, always: Boolean, flows: Boolean): Float = if (!flows) 0f else if (playing) 1f else if (always) 0.35f else 0f
}

/** Boş yere art arda iki dokunuş. */
class DoubleTap {
    private var lastAt = Long.MIN_VALUE / 2
    private var lastX = 0f
    private var lastY = 0f

    fun hit(x: Float, y: Float, atMs: Long, reach: Float): Boolean {
        val twice = atMs - lastAt in 40..380 && kotlin.math.hypot(x - lastX, y - lastY) < reach
        lastAt = if (twice) Long.MIN_VALUE / 2 else atMs
        lastX = x
        lastY = y
        return twice
    }
}
