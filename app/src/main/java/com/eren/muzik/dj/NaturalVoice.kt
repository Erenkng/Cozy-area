package com.eren.muzik.dj

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.eren.muzik.net.Http
import java.io.File
import java.io.IOException
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Ses paketinin hali. [part] iniyorsa ne kadarı indi, 0-1. */
data class VoiceState(val ready: Boolean = false, val part: Float? = null, val failed: Boolean = false)

/**
 * Jessica: Supertonic 3'ün F3 sesi. Bir kez iner, sonra internetsiz çalışır; söylenen hiçbir şey dışarı gitmez.
 * Dosyaların sürümü ve parmak izi bellidir, tutmayan dosya kullanılmaz.
 */
class VoicePack(private val folder: File, private val http: Http, private val scope: CoroutineScope) {
    private class Part(val path: String, val size: Long, val sha256: String, val from: String = SMALL) { val name get() = path.substringAfterLast('/') }

    private val _state = MutableStateFlow(VoiceState(ready = PARTS.all { File(folder, it.name).length() == it.size }))
    val state: StateFlow<VoiceState> = _state
    private var job: Job? = null
    val directory: File get() = folder

    fun fetch() {
        if (_state.value.ready || job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            _state.value = VoiceState(part = 0f)
            _state.value = try {
                folder.mkdirs()
                var before = 0L
                for (part in PARTS) {
                    val file = File(folder, part.name)
                    // Yarıda kalan indirme, biten dosyaları yeniden indirmez.
                    if (file.length() != part.size) {
                        val temp = File(folder, part.name + ".yarim")
                        val print = http.download("${part.from}/${part.path}", temp, part.size) { done -> _state.value = VoiceState(part = (before + done).toFloat() / WHOLE) }
                        if (!print.equals(part.sha256, ignoreCase = true) || !temp.renameTo(file)) throw IOException("Ses dosyası tutmadı").also { temp.delete() }
                    }
                    before += part.size
                }
                VoiceState(ready = true)
            } catch (_: IOException) {
                VoiceState(failed = true)
            }
        }
    }

    /** Dosyaları siler; DJ telefonun kendi sesine döner. */
    fun remove() {
        job?.cancel()
        PARTS.forEach { File(folder, it.name).delete() }
        _state.value = VoiceState()
    }

    companion object {
        const val VOICE = "F3"
        /** Supertone'un kendi yayını. Ses ağı buradan: küçültülmüş paketlerdeki, konuşmayı anlaşılmaz hale getiriyor. */
        private const val OWN = "https://huggingface.co/Supertone/supertonic-3/resolve/3cadd1ee6394adea1bd021217a0e650ede09a323"

        /** Aynı modelin küçültülmüşü; öteki üç ağ burada da doğru çalışıyor. */
        private const val SMALL = "https://huggingface.co/soniqo/Supertonic-3-ONNX-INT8/resolve/11f5965fd0bc7dfb191a16d83772fc658a3c03d8"
        private val PARTS = listOf(
            Part("voice_styles/F3.json", 290_794, "12f6ef2573baa2defa1128069cb59f203e3ab67c92af77b42df8a0e3a2f7c6ab"),
            Part("onnx/unicode_indexer.json", 277_676, "9bf7346e43883a81f8645c81224f786d43c5b57f3641f6e7671a7d6c493cb24f"),
            Part("onnx/duration_predictor.onnx", 1_281_963, "e83ca3cadfcd91a3919c4dc62280cbfbe28c57a71319e7539e792a8d756bfe9e"),
            Part("onnx/text_encoder.onnx", 9_805_085, "40cec03cc9944f1718a24b46089e4c56af7ada8972bf0f54b6e145ed6eeb595d"),
            Part("onnx/vocoder.onnx", 101_424_195, "085de76dd8e8d5836d6ca66826601f615939218f90e519f70ee8a36ed2a4c4ba", OWN),
            Part("onnx/vector_estimator.onnx", 65_360_765, "23a2100f2984e0af8705a99664eded73979b6ef2398e8b28f3f65afe5b856846"),
        )
        private val WHOLE = PARTS.sumOf { it.size }

        /** Ayarlarda yazan boy. */
        val MEGABYTES = (WHOLE / 1_000_000).toInt()
    }
}

/** Kaydırıcının yüzdesinden sesin gücüne: kulak yüksekliği düz değil, eğri duyar. */
internal fun voiceGain(percent: Int): Float = (percent.coerceIn(0, 100) / 100f).pow(1.7f)

/** Hangi sözcüğün ne zaman başladığı: süre harflere bölünür, noktalama kısa bir nefestir. Pay, 0-1. */
internal fun wordStarts(text: String): List<Float> {
    val words = text.trim().split(Regex("\\s+"))
    val weights = words.map { word -> TurkishNumbers.spell(word).length + 1f + if (word.last() in ".!?") 6f else if (word.last() in ",:;") 3f else 0f }
    val whole = weights.sum()
    var at = 0f
    return weights.map { weight -> (at / whole).also { at += weight } }
}

/** Paketteki sesle konuşur. Söz önceden üretilir ([ahead]); model bir süre kullanılmayınca bellekten çıkar. */
internal class NaturalVoice(private val pack: VoicePack, private val volume: Flow<Int>, private val word: MutableStateFlow<Int>, private val scope: CoroutineScope) {
    private val turn = Mutex()
    private var engine: Supertonic? = null
    private var rest: Job? = null
    private val made = LinkedHashMap<String, Deferred<FloatArray?>>()

    val ready get() = pack.state.value.ready

    @Synchronized
    fun ahead(text: String): Deferred<FloatArray?> = made[text] ?: scope.async(Dispatchers.Default) { make(text) }.also { job ->
        made[text] = job
        while (made.size > 2) made.remove(made.keys.first())
    }

    private suspend fun make(text: String): FloatArray? = turn.withLock {
        rest?.cancel()
        try {
            (engine ?: Supertonic(pack.directory, VoicePack.VOICE).also { engine = it }).speak(text)
        } catch (_: Exception) {
            // Bozuk dosya ya da yetmeyen bellek: DJ telefonun kendi sesiyle sürdürür.
            null
        }.also {
            rest = scope.launch {
                delay(IDLE_MS)
                turn.withLock { engine?.close(); engine = null }
            }
        }
    }

    /** Söylenemediyse false. */
    suspend fun say(text: String): Boolean {
        val sound = ahead(text).await() ?: return false
        synchronized(this) { made.remove(text) }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(Supertonic.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(Supertonic.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT), Supertonic.RATE))
            .build()
        try {
            track.setVolume(voiceGain(volume.first()))
            word.value = 0
            track.play()
            coroutineScope {
                // Ayar konuşurken de değişebilir.
                val live = launch { volume.collect { track.setVolume(voiceGain(it)) } }
                val writer = launch(Dispatchers.IO) {
                    var at = 0
                    while (isActive && at < sound.size) at += track.write(sound, at, minOf(4_096, sound.size - at), AudioTrack.WRITE_BLOCKING).also { if (it < 0) return@launch }
                }
                val starts = wordStarts(text)
                while (writer.isActive || track.playbackHeadPosition < sound.size) {
                    val part = track.playbackHeadPosition / sound.size.toFloat()
                    word.value = starts.count { it <= part + 0.01f }
                    val before = track.playbackHeadPosition
                    delay(45)
                    // Ses çıkışı kapandıysa sonsuza dek beklenmez.
                    if (!writer.isActive && track.playbackHeadPosition == before) break
                }
                live.cancel()
            }
        } finally {
            track.release()
        }
        return true
    }

    private companion object {
        const val IDLE_MS = 90_000L
    }
}
