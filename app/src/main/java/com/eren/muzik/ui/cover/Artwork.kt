package com.eren.muzik.ui.cover

import androidx.annotation.StringRes
import com.eren.muzik.R
import java.net.URLDecoder
import java.net.URLEncoder

enum class LayerKind(@param:StringRes val label: Int) {
    GROUND(R.string.studio_ground), IMAGE(R.string.studio_image), TEXT(R.string.studio_text), LABEL(R.string.studio_label), STICKER(R.string.studio_sticker),
}

enum class CoverPattern(@param:StringRes val label: Int) {
    PLAIN(R.string.pattern_plain), READY(R.string.pattern_ready), BLEND(R.string.pattern_blend), GLOW(R.string.pattern_glow), RECORD(R.string.pattern_record), ARCS(R.string.pattern_arcs), BARS(R.string.pattern_bars),
    RAYS(R.string.pattern_rays), DOTS(R.string.pattern_dots), WAVE(R.string.pattern_wave), COVERS(R.string.pattern_covers),
}

enum class Face(@param:StringRes val label: Int) { BOLD(R.string.face_bold), THIN(R.string.face_thin), SERIF(R.string.face_serif), HAND(R.string.face_hand), MONO(R.string.face_mono) }

enum class ImageShape(@param:StringRes val label: Int) { PLAIN(R.string.shape_plain), ROUND(R.string.shape_round), CIRCLE(R.string.shape_circle) }

enum class LabelStyle(@param:StringRes val label: Int) { FILLED(R.string.label_filled), OUTLINE(R.string.label_outline), TICKET(R.string.label_ticket) }

/**
 * Kapağın bir katmanı. Yer ve boy kapağın kenarına göredir: [x] ve [y] katmanın ortası, 0-1. [turn] derece.
 * [style] türe göre desenin, yazı biçiminin, resim biçiminin ya da çıkartmanın adı; [text] yazı ya da resmin anahtarı.
 * Hazır zeminde [text] kapağın tarifi. [second] yalnız zeminde: desenin rengi. [extra] yazıda ve resimde gölge, çıkartmada beyaz kenar.
 */
data class Layer(
    val id: Int, val kind: LayerKind, val style: String, val text: String = "", val color: Int = WHITE_INK, val second: Int = WHITE_INK, val x: Float = 0.5f, val y: Float = 0.5f,
    val size: Float = 0.4f, val turn: Float = 0f, val alpha: Float = 1f, val hidden: Boolean = false, val extra: Boolean = false,
) {
    fun save(): String = listOf(id, kind.name, style, URLEncoder.encode(text, "UTF-8"), color, second, x, y, size, turn, alpha, hidden, extra).joinToString("|")

    companion object {
        fun restore(line: String): Layer? {
            val p = line.split('|').takeIf { it.size == 13 } ?: return null
            fun number(i: Int, range: ClosedFloatingPointRange<Float>) = p[i].toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(range)
            return Layer(
                p[0].toIntOrNull() ?: return null, LayerKind.entries.find { it.name == p[1] } ?: return null, p[2],
                try { URLDecoder.decode(p[3], "UTF-8") } catch (_: IllegalArgumentException) { return null },
                p[4].toIntOrNull() ?: return null, p[5].toIntOrNull() ?: return null, number(6, 0f..1f) ?: return null, number(7, 0f..1f) ?: return null,
                number(8, 0f..1f) ?: return null, number(9, -180f..180f) ?: return null, number(10, 0f..1f) ?: return null, p[11] == "true", p[12] == "true",
            )
        }
    }
}

/** Listenin tasarlanan kapağı: alttan üste katmanlar. İlki her zaman zemindir; gizlenir ama silinmez, yeri değişmez. */
data class Artwork(val layers: List<Layer>) {
    val ground: Layer get() = layers.first()

    fun find(id: Int?): Layer? = layers.find { it.id == id }

    /** Yeni katman en üste gelir; [MOST] katmandan sonra eklenmez. */
    fun add(layer: Layer): Artwork = if (layers.size >= MOST) this else Artwork(layers + layer.copy(id = nextId))

    val nextId: Int get() = layers.maxOf { it.id } + 1

    fun change(layer: Layer): Artwork = Artwork(layers.map { if (it.id == layer.id) layer else it })

    fun remove(id: Int): Artwork = Artwork(layers.filter { it.id != id || it.kind == LayerKind.GROUND })

    /** Kopya, aslının biraz sağ altında ve en üstte durur. */
    fun copy(id: Int): Artwork = find(id)?.takeIf { it.kind != LayerKind.GROUND }?.let { add(it.copy(x = (it.x + 0.06f).coerceAtMost(1f), y = (it.y + 0.06f).coerceAtMost(1f))) } ?: this

    fun canMove(id: Int, up: Boolean): Boolean {
        val at = layers.indexOfFirst { it.id == id }
        return at > 0 && if (up) at < layers.lastIndex else at > 1
    }

    fun move(id: Int, up: Boolean): Artwork {
        if (!canMove(id, up)) return this
        val at = layers.indexOfFirst { it.id == id }
        return Artwork(layers.toMutableList().apply { add(if (up) at + 1 else at - 1, removeAt(at)) })
    }

    fun save(): String = "2\n" + layers.joinToString("\n") { it.save() }

    companion object {
        const val MOST = 20

        fun plain(ground: Int, name: String, second: Int = inkOn(ground)): Artwork = Artwork(listOf(Layer(0, LayerKind.GROUND, CoverPattern.PLAIN.name, color = ground, second = second))).let { if (name.isBlank()) it else it.add(words(name, inkOn(ground))) }

        fun words(text: String, ink: Int) = Layer(0, LayerKind.TEXT, Face.BOLD.name, text, ink, size = if (text.length > 14) 0.26f else 0.42f)

        /** [name] yalnız eski tasarımda gerekir: orada ad ayrıca saklanmıyordu. Okunamazsa null. */
        fun restore(text: String?, name: String): Artwork? {
            if (text == null) return null
            if (text.startsWith("1|")) return old(text, name)
            val lines = text.split('\n')
            if (lines.first() != "2") return null
            val layers = lines.drop(1).mapNotNull(Layer::restore).distinctBy { it.id }.take(MOST)
            return if (layers.firstOrNull()?.kind == LayerKind.GROUND && layers.count { it.kind == LayerKind.GROUND } == 1) Artwork(layers) else null
        }

        /** Katmansız dönemin kaydı: desen, iki renk, ad, fotoğraf. */
        private fun old(text: String, name: String): Artwork? {
            val p = text.split('|').takeIf { it.size == 6 } ?: return null
            val ground = p[2].toIntOrNull() ?: return null
            val pictured = p[1] == "PHOTO" || p[1] == CoverPattern.COVERS.name
            val pattern = if (p[1] == "PHOTO") CoverPattern.PLAIN else CoverPattern.entries.find { it.name == p[1] } ?: return null
            var art = Artwork(listOf(Layer(0, LayerKind.GROUND, pattern.name, color = ground, second = p[3].toIntOrNull() ?: return null)))
            if (p[1] == "PHOTO" && p[5].isNotEmpty()) art = art.add(Layer(0, LayerKind.IMAGE, ImageShape.PLAIN.name, p[5], size = FULL))
            if (p[4] == "true" && name.isNotBlank()) art = art.add(words(name, if (pictured) WHITE_INK else inkOn(ground)).copy(y = 0.8f, extra = pictured))
            return art
        }
    }
}

/** Geri alma ve yineleme. Bir sürükleme ya da kaydırma tek adımdır: aynı [change] adı bırakılana dek ([settle]) tek değişiklik sayılır. */
class ArtHistory(first: Artwork) {
    private val past = ArrayDeque<Artwork>()
    private val future = ArrayDeque<Artwork>()
    private var running: String? = null

    var now: Artwork = first
        private set
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun change(next: Artwork, step: String? = null) {
        if (next == now) return
        if (step == null || step != running) {
            past.addLast(now)
            if (past.size > 60) past.removeFirst()
        }
        future.clear()
        running = step
        now = next
    }

    fun settle() {
        running = null
    }

    fun undo() {
        val last = past.removeLastOrNull() ?: return
        future.addLast(now)
        now = last
        settle()
    }

    fun redo() {
        val next = future.removeLastOrNull() ?: return
        past.addLast(now)
        now = next
        settle()
    }
}

/** Kare resmin kapağı tam doldurduğu boy. */
internal const val FULL = 0.625f

internal val WHITE_INK = 0xFFFFFFFF.toInt()
internal val DARK_INK = 0xFF1D1D1F.toInt()

/** [ground] üstünde okunan yazı rengi. */
internal fun inkOn(ground: Int): Int {
    fun part(shift: Int) = Math.pow((ground shr shift and 0xFF) / 255.0, 2.2)
    return if (0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0) < 0.36) WHITE_INK else DARK_INK
}
