package com.eren.muzik.dj

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxValue
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.eren.muzik.net.Json
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Sayıların okunuşu; model rakamları bazen İngilizce ya da tek tek okur. */
internal object TurkishNumbers {
    private val ONES = listOf("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    private val TENS = listOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")

    fun words(number: Long): String {
        if (number == 0L) return "sıfır"
        val parts = ArrayList<String>()
        var left = number
        for ((size, name) in listOf(1_000_000_000L to "milyar", 1_000_000L to "milyon", 1_000L to "bin")) {
            val many = left / size
            if (many > 0) {
                // "Bir bin" denmez.
                if (!(size == 1_000L && many == 1L)) parts += hundreds(many.toInt())
                parts += name
            }
            left %= size
        }
        if (left > 0) parts += hundreds(left.toInt())
        return parts.joinToString(" ")
    }

    private fun hundreds(n: Int): String = listOfNotNull(
        (n / 100).takeIf { it > 0 }?.let { if (it == 1) "yüz" else ONES[it] + " yüz" }, TENS[n / 10 % 10].ifEmpty { null }, ONES[n % 10].ifEmpty { null },
    ).joinToString(" ")

    /** Metindeki sayılar yazıya döner; "2010'larda" gibi eklerde kesme işareti kalkar ki ek ayrı okunmasın. */
    fun spell(text: String): String = Regex("(\\d{1,12})(['’](?=\\p{L}))?").replace(text) { words(it.groupValues[1].toLong()) }
}

/**
 * Supertonic 3 ile seslendirme, bütünüyle telefonda: süre, metin, ses taslağı ve sesin kendisi dört ayrı ağda üretilir.
 * Biçim ve girdiler Supertone'un MIT lisanslı örneğine göre; kod bizim. [folder] modelin dosyaları. Açılması bir iki
 * saniye sürer ve bellekte yer tutar; işi bitince [close].
 */
internal class Supertonic(private val folder: File, voice: String, private val threads: Int = 4) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opened = ArrayList<AutoCloseable>()
    private fun open(name: String): OrtSession = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(threads)
        options.setInterOpNumThreads(1)
        env.createSession(File(folder, name).path, options).also(opened::add)
    }

    private val letters: IntArray
    private val length: OrtSession
    private val reader: OrtSession
    private val drafter: OrtSession
    private val speaker: OrtSession
    private val style: OnnxTensor
    private val pace: OnnxTensor

    init {
        try {
            letters = File(folder, "unicode_indexer.json").readText().trim().removeSurrounding("[", "]").split(',').let { list -> IntArray(list.size) { list[it].trim().toInt() } }
            val face = Json.parse(File(folder, "$voice.json").readText())
            fun tone(name: String): OnnxTensor {
                val own = requireNotNull(face.obj(name))
                val shape = own.list("dims").map { (it as Double).toLong() }.toLongArray()
                val values = ArrayList<Float>()
                fun flat(part: Any?) { if (part is List<*>) part.forEach(::flat) else values += (part as Double).toFloat() }
                flat(own.list("data"))
                require(values.size.toLong() == shape.reduce(Long::times)) { "Ses dosyası bozuk" }
                return OnnxTensor.createTensor(env, FloatBuffer.wrap(values.toFloatArray()), shape).also(opened::add)
            }
            style = tone("style_ttl")
            pace = tone("style_dp")
            length = open("duration_predictor.onnx")
            reader = open("text_encoder.onnx")
            drafter = open("vector_estimator.onnx")
            speaker = open("vocoder.onnx")
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    /** 44,1 kHz, tek kanal. [steps] arttıkça ses temizlenir, süre uzar. [seed] aynıysa ses de aynıdır. */
    fun speak(text: String, speed: Float = 1.05f, steps: Int = 8, seed: Int = 7): FloatArray {
        val pieces = sentences(text).map { one(it, speed, steps, seed) }
        val rest = (RATE * 0.22f).toInt()
        val out = FloatArray(pieces.sumOf { it.size } + rest * (pieces.size - 1).coerceAtLeast(0))
        var at = 0
        for (piece in pieces) {
            piece.copyInto(out, at)
            at += piece.size + rest
        }
        return level(soften(out))
    }

    private fun one(text: String, speed: Float, steps: Int, seed: Int): FloatArray {
        val ids = prepare(text).codePoints().toArray().map { letters.getOrElse(it) { -1 } }.filter { it >= 0 }.map(Int::toLong).toLongArray()
        val used = ArrayList<AutoCloseable>()
        fun <T : AutoCloseable> T.kept(): T = also(used::add)
        fun floats(values: FloatArray, vararg shape: Long) = OnnxTensor.createTensor(env, FloatBuffer.wrap(values), shape).kept()
        try {
            val count = ids.size.toLong()
            val chars = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, count)).kept()
            val mask = floats(FloatArray(ids.size) { 1f }, 1, 1, count)
            val seconds = length.run(mapOf("text_ids" to chars, "style_dp" to pace, "text_mask" to mask)).kept().first().floats()[0] / speed
            val meaning = reader.run(mapOf("text_ids" to chars, "style_ttl" to style, "text_mask" to mask)).kept().first() as OnnxTensor
            val samples = (seconds * RATE).toInt()
            val frames = ceil(samples / FRAME.toDouble()).toInt().coerceAtLeast(1)
            val random = Random(seed + text.hashCode())
            // Gürültüden başlar, her adımda konuşmaya yaklaşır.
            var draft = FloatArray(DEPTH * frames) { (sqrt(-2 * ln(random.nextDouble().coerceAtLeast(1e-10))) * cos(2 * Math.PI * random.nextDouble())).toFloat() }
            val room = floats(FloatArray(frames) { 1f }, 1, 1, frames.toLong())
            val total = floats(floatArrayOf(steps.toFloat()), 1)
            for (step in 0 until steps) {
                draft = drafter.run(
                    mapOf(
                        "noisy_latent" to floats(draft, 1, DEPTH.toLong(), frames.toLong()), "text_emb" to meaning, "style_ttl" to style, "latent_mask" to room,
                        "text_mask" to mask, "current_step" to floats(floatArrayOf(step.toFloat()), 1), "total_step" to total,
                    ),
                ).kept().first().floats()
            }
            val sound = speaker.run(mapOf("latent" to floats(draft, 1, DEPTH.toLong(), frames.toLong()))).kept().first().floats()
            return sound.copyOf(minOf(samples, sound.size))
        } finally {
            used.asReversed().forEach(AutoCloseable::close)
        }
    }

    private fun OrtSession.Result.first(): OnnxValue = get(0)
    private fun OnnxValue.floats(): FloatArray = (this as OnnxTensor).floatBuffer.let { buffer -> FloatArray(buffer.remaining()).also(buffer::get) }

    override fun close() {
        opened.asReversed().forEach(AutoCloseable::close)
        opened.clear()
    }

    companion object {
        const val RATE = 44_100
        private const val FRAME = 512 * 6
        private const val DEPTH = 24 * 6

        /** Modelin beklediği yazı: harfler işaretlerinden ayrılır, dil başta ve sonda yazar. */
        internal fun prepare(text: String): String {
            var line = TurkishNumbers.spell(text).replace('’', '\'').replace('‘', '\'').replace('“', '"').replace('”', '"').replace('–', '-').replace('—', '-').replace(Regex("[_/|\\[\\]#]"), " ").replace("&", " ve ")
            line = Normalizer.normalize(line, Normalizer.Form.NFKD).replace(Regex("\\s+([,.!?;:])"), "$1").replace(Regex("\\s+"), " ").trim()
            if (line.isEmpty() || line.last() !in ".!?;:,'\")") line += "."
            return "<tr>$line</tr>"
        }

        /** Uzun söz cümlelerinden bölünür; kısa cümleler bir arada okunur ki tonlama kopmasın. */
        internal fun sentences(text: String, most: Int = 220): List<String> {
            val out = ArrayList<String>()
            for (part in text.trim().split(Regex("(?<=[.!?])\\s+"))) if (out.isNotEmpty() && out.last().length + part.length < most) out[out.lastIndex] += " $part" else out += part
            return out
        }

        /**
         * "S" patlamaları: model tıslayan sesleri ünlülerden altı desibel yüksek üretiyor, olması gereken alçak olmaları.
         * Ses 4,2 kHz'ten ikiye ayrılır; üst yarı yalnız taştığı anda kısılır, ünlülerin parlaklığı kalır. Alttaki
         * patlamalar (p, b) da 85 Hz'in altıyla birlikte gider.
         */
        internal fun soften(sound: FloatArray): FloatArray {
            if (sound.size < 2_000) return sound
            val clean = Bell(85.0, high = true).let { one -> FloatArray(sound.size) { one.run(sound[it]) } }
            val under = Bell(4_200.0)
            val again = Bell(4_200.0)
            // İki kez geçince ayrım dikleşir; üstü kalandır, ikisi toplanınca sesin kendisi çıkar.
            val low = FloatArray(clean.size) { again.run(under.run(clean[it])) }
            val delay = Bell(4_200.0, through = true)
            val whole = FloatArray(clean.size) { delay.run(clean[it]) }
            fun loudness(at: (Int) -> Float, fast: Float, slow: Float): FloatArray {
                var now = 0f
                return FloatArray(clean.size) { i -> val x = abs(at(i)); now += (x - now) * (if (x > now) fast else slow); now }
            }
            val vowels = loudness({ low[it] }, 0.02f, 0.002f)
            val spoken = vowels.filter { it > 0.01f }.sorted()
            if (spoken.isEmpty()) return clean
            val limit = spoken[(spoken.size * 0.8).toInt()] * 0.34f
            val hiss = loudness({ whole[it] - low[it] }, 0.05f, 0.0011f)
            val ahead = (RATE * 0.0015f).toInt()
            var gain = 1f
            return FloatArray(clean.size) { i ->
                val now = hiss[minOf(i + ahead, hiss.lastIndex)]
                val wanted = if (now > limit) (limit / now).toDouble().pow(0.88).toFloat() else 1f
                gain += (wanted - gain) * (if (wanted < gain) 0.035f else 0.0016f)
                low[i] + (whole[i] - low[i]) * gain
            }
        }

        /** İkinci derece Butterworth. [through]: alçak ve yüksek geçirenin toplamının evresi, yüksekliği değiştirmez. */
        private class Bell(hz: Double, high: Boolean = false, through: Boolean = false) {
            private val k = tan(Math.PI * hz / RATE)
            private val a0 = 1 + k * sqrt(2.0) + k * k
            private val b0 = if (through) (1 - k * sqrt(2.0) + k * k) / a0 else if (high) 1 / a0 else k * k / a0
            private val b1 = if (through) 2 * (k * k - 1) / a0 else if (high) -2 / a0 else 2 * k * k / a0
            private val b2 = if (through) 1.0 else b0
            private val a1 = 2 * (k * k - 1) / a0
            private val a2 = (1 - k * sqrt(2.0) + k * k) / a0
            private var z1 = 0.0
            private var z2 = 0.0
            fun run(x: Float): Float {
                val y = b0 * x + z1
                z1 = b1 * x - a1 * y + z2
                z2 = b2 * x - a2 * y
                return y.toFloat()
            }
        }

        /** Konuşma hep aynı yükseklikte duyulsun; sessiz yerler hesaba katılmaz, tepeler taşmaz. */
        internal fun level(sound: FloatArray): FloatArray {
            val loud = sound.filter { abs(it) > 0.02f }
            if (loud.size < 1_000) return sound
            val power = sqrt(loud.sumOf { (it * it).toDouble() } / loud.size).toFloat()
            val gain = minOf(0.16f / power, 0.95f / sound.maxOf { abs(it) })
            return FloatArray(sound.size) { sound[it] * gain }
        }
    }
}
