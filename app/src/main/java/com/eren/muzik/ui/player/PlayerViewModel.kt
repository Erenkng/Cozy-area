package com.eren.muzik.ui.player

import com.eren.muzik.data.OnlineUri
import com.eren.muzik.catalog.Places
import com.eren.muzik.dj.DjState
import kotlinx.coroutines.flow.flowOn
import com.eren.muzik.radio.Radio
import com.eren.muzik.mix.Mixing
import com.eren.muzik.ui.dj.DjSaying
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.net.Uri
import com.eren.muzik.translate.DeepLException
import com.eren.muzik.translate.DeepLProblem
import com.eren.muzik.translate.TranslationModel
import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.PastDay
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.pastDays
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.QueueState
import com.eren.muzik.translate.LyricsTranslation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** Çeviri düğmesinin ve dil sorusunun hali. */
data class TranslationView(
    val on: Boolean = false,
    /** Dil inmemiş; [asking] ise soru ekranda. */
    val missing: List<String> = emptyList(),
    val asking: Boolean = false,
    val downloading: Boolean = false,
    val working: Boolean = false,
    val failed: Boolean = false,
    /** false: söz zaten Türkçe. */
    val needed: Boolean = true,
    val justAsked: Boolean = false,
    /** Büyük yazılan çeviri, altındaki özgün söz. */
    val first: Boolean = false,
    /** DeepL anahtarı girilmiş. */
    val cloud: Boolean = false,
)

/** Ekrandaki sözde çeviri: [shown] görünsün mü, [asked] kullanıcı bu şarkı için istedi mi, [done] daha önce yapılmış mı? */
internal data class TranslationTurn(val songId: Long?, val words: Lyrics?, val done: Boolean, val shown: Boolean, val asked: Boolean) {
    /** Çevirmene ancak kullanıcı istediyse ve çevirisi yoksa gidilir. */
    val work get() = songId != null && words != null && asked && !done

    companion object {
        /** [on] düğmenin son hali, [wanted] düğmesine basılan şarkı. */
        fun of(view: LyricsView, on: Boolean, wanted: Long?): TranslationTurn {
            val mine = view.songId != null && wanted == view.songId
            // Yarım çeviri görünür ama düğmeye basılınca kalan satırları da yapılır.
            val done = view.saved?.translation != null && view.saved.translatedBy != LyricsTranslation.HALF
            val some = view.saved?.translation != null
            return TranslationTurn(view.songId, view.saved?.lyrics, done, on && (mine || some), on && mine)
        }
    }
}

data class QueueView(val current: QueueEntry? = null, val upcoming: List<QueueEntry> = emptyList())

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val connection = container.playerConnection
    fun signal(signal: Int) { container.signals.tryEmit(signal) }

    val now: StateFlow<NowPlaying> =
        connection.nowPlaying.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NowPlaying())

    val sleepTimer = container.sleepTimer

    /** Hazırlanmakta olan mix'in adı. */
    val making: StateFlow<String?> = container.radio.state.map { it.working }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playContext: StateFlow<PlayContext?> = connection.queueState.map { it.context }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** DJ konuşurken söylediği; susunca null. */
    val djSaying: StateFlow<DjSaying?> = combine(container.dj.talking, container.dj.state, container.djVoice.word) { talking, state, word ->
        state.line?.takeIf { talking }?.let { DjSaying(it, word) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** DJ yeni bölüm arıyor ya da konuşuyor: sahne buna göre döner. */
    val dj: StateFlow<DjState> = container.dj.state
    val djTalking: StateFlow<Boolean> = container.dj.talking

    val mixing: StateFlow<Mixing?> = container.mixing

    fun changeDj() {
        viewModelScope.launch { container.dj.change() }
    }

    /** Çalma listesi, albüm, sanatçı ya da klasörün adı; ötekilerin adı ekranda yazılı, null. */
    val contextTitle: StateFlow<String?> = playContext.flatMapLatest { from ->
        // Mix'in adı şarkının ya da türün adıdır.
        if (from?.type == Radio.TYPE) flowOf(from.id)
        else CollectionType.of(from?.type)?.let { container.collectionRepo.name(it, from?.id) } ?: flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val lyricsStatus = MutableStateFlow(LyricsView())

    /** Çalan şarkının sözü; kayıtlı değilse ekran açıkken bir kez aranır. */
    val lyrics: StateFlow<LyricsView> = now.map { it.song?.id }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null) flowOf(LyricsView())
        else combine(container.lyricsRepo.lyrics(id), lyricsStatus) { saved, status -> if (status.songId == id) status.copy(saved = saved) else LyricsView(id, saved) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsView())

    /** Çalan ve sıradaki şarkının sözünü hazırlar; ekran görünürken çağrılır. */
    suspend fun prepareLyrics() = queueState.map { state -> state.items.drop(state.currentIndex.coerceAtLeast(0)).take(2).map { it.songId } }
        .distinctUntilChanged()
        .combine(container.online) { songs, online -> songs to online }
        .collectLatest { (songs, online) ->
            songs.forEachIndexed { i, id -> search(id, online, force = false, shown = i == 0) }
        }

    fun searchLyrics() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { search(id, online = true, force = true, shown = true) }
    }

    /** [onNone] başka sürüm yoksa ya da bağlantı kurulamazsa. */
    fun nextLyrics(onNone: () -> Unit) {
        val id = now.value.song?.id ?: return
        viewModelScope.launch {
            val changed = try {
                container.lyricsRepo.nextVersion(id)
            } catch (_: IOException) {
                false
            }
            if (!changed) onNone()
        }
    }

    fun shiftLyrics(deltaMs: Long) {
        val view = lyrics.value
        val id = view.songId ?: return
        val offset = ((view.saved?.offsetMs ?: 0) + deltaMs).coerceIn(-30_000, 30_000)
        viewModelScope.launch { container.lyricsRepo.setOffset(id, offset) }
    }

    /** Karıştırma kapalıysa null. */
    val shuffle: StateFlow<ShuffleMode?> = combine(connection.queueState.map { it.shuffle }, container.settings.shuffleMode) { on, mode -> mode.takeIf { on } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val beatMeter = container.beatMeter
    val beatPercent: StateFlow<Int> = container.settings.beatPercent.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 25)

    fun setBeatPercent(value: Int) {
        viewModelScope.launch { container.settings.setBeatPercent(value) }
    }

    /** Elle yazılan çeviri satırı; boş metin satırın çevirisini kaldırır. */
    fun editTranslation(line: Int, text: String) {
        val id = lyrics.value.songId ?: return
        viewModelScope.launch { container.lyricsTranslation.edit(id, line, text) }
    }


    private val _translation = MutableStateFlow(TranslationView())
    val translation: StateFlow<TranslationView> = _translation

    init {
        viewModelScope.launch { container.settings.translationFirst.collect { first -> _translation.update { it.copy(first = first) } } }
        viewModelScope.launch { container.deepLKeys.hasKey.collect { has -> _translation.update { it.copy(cloud = has) } } }
    }

    fun setTranslationFirst(value: Boolean) {
        viewModelScope.launch { container.settings.setTranslationFirst(value) }
    }

    /** Kullanıcının bu açılışta çevrilmesini istediği şarkı. */
    private val wanted = MutableStateFlow<Long?>(null)

    /**
     * Çeviri açıkken yalnız daha önce çevrilmiş söz çevirisiyle görünür. Yeni çeviri ancak düğmesine basılan şarkıda
     * yapılır: kendiliğinden çevirmek DeepL hakkını boşa harcar.
     */
    suspend fun keepTranslated() {
        container.settings.onNewTranslationMethod { container.lyricsTranslation.clear() }
        combine(lyrics, container.settings.translateLyrics, wanted, TranslationTurn::of)
            // Çeviri bitip kaydedilince yeniden başlamaz.
            .distinctUntilChanged { a, b -> a.copy(done = b.done) == b }
            .collectLatest { turn ->
                if (turn.songId != wanted.value) wanted.value = null
                _translation.update { it.copy(on = turn.shown, missing = emptyList(), asking = false, failed = false, needed = true) }
                if (turn.work) translate(turn.songId!!, turn.words!!)
            }
    }

    /** Düğme: kapalıysa açar, dil eksikse sorar, açıksa kapatır. */
    fun tapTranslate() {
        val now = _translation.value
        viewModelScope.launch {
            when {
                now.missing.isNotEmpty() -> _translation.update { it.copy(asking = true) }
                else -> {
                    _translation.update { it.copy(justAsked = !now.on) }
                    wanted.value = if (now.on) null else lyrics.value.songId
                    container.settings.setTranslateLyrics(!now.on)
                }
            }
        }
    }

    fun dismissLanguages() {
        // Yenileme için sorulduysa eski çeviri yerindedir; eksik dil diye işaretlenmez.
        val redoing = redoAfterDownload != null
        redoAfterDownload = null
        _translation.update { it.copy(asking = false, missing = if (redoing) emptyList() else it.missing) }
    }

    fun downloadLanguages() {
        val languages = _translation.value.missing
        val id = lyrics.value.songId ?: return
        val words = lyrics.value.saved?.lyrics ?: return
        viewModelScope.launch {
            _translation.update { it.copy(downloading = true, failed = false) }
            try {
                languages.forEach { container.translator.download(it) }
                _translation.update { it.copy(downloading = false, asking = false, missing = emptyList()) }
                val redo = redoAfterDownload
                redoAfterDownload = null
                if (redo == null) translate(id, words) else redoTranslation(TranslationModel.PHONE, redo)
            } catch (_: IOException) {
                _translation.update { it.copy(downloading = false, failed = true) }
            }
        }
    }

    private suspend fun translate(id: Long, words: Lyrics) {
        _translation.update { it.copy(working = true) }
        try {
            val result = container.lyricsTranslation.ensure(id, words)
            _translation.update {
                val missing = (result as? LyricsTranslation.Result.Missing)?.languages.orEmpty()
                // Kullanıcı düğmeye yeni bastıysa soru kendiliğinden açılır; sonraki şarkılarda yalnız düğme işaretlenir.
                it.copy(missing = missing, asking = missing.isNotEmpty() && it.justAsked, needed = result != LyricsTranslation.Result.NotNeeded)
            }
        } catch (_: IOException) {
            _translation.update { it.copy(failed = true) }
        } finally {
            _translation.update { it.copy(working = false, justAsked = false) }
        }
    }

    /** Telefonda yenilenecek ama önce dili inecek. */
    private var redoAfterDownload: ((DeepLProblem?) -> Unit)? = null

    /** Çeviriyi [model] ile yeniler; sonraki şarkılar da onunla çevrilir. [onDone] olmadıysa nedeniyle çağrılır. */
    fun redoTranslation(model: TranslationModel, onDone: (DeepLProblem?) -> Unit) {
        val id = lyrics.value.songId ?: return
        val words = lyrics.value.saved?.lyrics ?: return
        if (_translation.value.working) return
        viewModelScope.launch {
            _translation.update { it.copy(working = true, failed = false) }
            try {
                container.settings.setTranslationModel(model)
                when (val result = container.lyricsTranslation.redo(id, words, model)) {
                    is LyricsTranslation.Result.Missing -> {
                        redoAfterDownload = onDone
                        _translation.update { it.copy(missing = result.languages, asking = true) }
                    }
                    else -> onDone(null)
                }
            } catch (e: DeepLException) {
                onDone(e.problem)
            } catch (_: IOException) {
                onDone(DeepLProblem.OFFLINE)
            } finally {
                _translation.update { it.copy(working = false) }
            }
        }
    }

    /** Sözü okunacak dosya; [onDone] söz bulunup bulunmadığını alır. */
    fun loadLyrics(uri: Uri, onDone: (Boolean) -> Unit) {
        val id = now.value.song?.id ?: return
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readNBytes(500_000).decodeToString() }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            onDone(text != null && container.lyricsRepo.load(id, text.removePrefix("\uFEFF")))
        }
    }

    /** Çevirisi değil, özgün söz; kaydırılmış zamanıyla. */
    fun saveLyrics(uri: Uri, onDone: (Boolean) -> Unit) {
        val song = now.value.song ?: return
        val saved = lyrics.value.saved ?: return
        val words = saved.lyrics ?: return
        val text = words.toFile(song.title, song.artist, saved.offsetMs)
        viewModelScope.launch {
            onDone(
                withContext(Dispatchers.IO) {
                    try {
                        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) } != null
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                },
            )
        }
    }

    fun hideLyrics() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { container.lyricsRepo.hide(id) }
    }

    private suspend fun search(id: Long, online: Boolean, force: Boolean, shown: Boolean) {
        if (!online) {
            if (shown) lyricsStatus.value = LyricsView(id, offline = true)
            return
        }
        // Süresi bilinmeyen şarkıda zamanlı söz seçilemez; çalmaya başlayınca öğrenilir.
        if (shown) {
            lyricsStatus.value = LyricsView(id, searching = true)
            container.libraryRepo.song(id).first { it == null || it.durationMs > 0 }
        }
        val failed = try {
            container.lyricsRepo.fetch(id, force)
            false
        } catch (_: IOException) {
            true
        }
        if (shown) lyricsStatus.value = LyricsView(id, offline = failed)
    }

    /** Yalnız oynatıcı ya da sıra ekranı açıkken hesaplanır. */
    val queue: StateFlow<QueueView> = connection.queueState.mapLatest(::view).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QueueView())

    val queueState: StateFlow<QueueState> = connection.queueState

    /** Sıra sayfasındaki geçmiş; okunana dek null. */
    val past: StateFlow<List<PastDay>?> = container.queueRepo.recent().map { pastDays(it) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun song(id: Long): Flow<PlayableSong?> = container.libraryRepo.song(id)

    /** Şarkının dalgası, hazır olunca. */
    @Composable
    fun peaks(song: PlayableSong?): FloatArray? = key(song?.id) {
        produceState<FloatArray?>(null, song?.mediaUri) { value = song?.let { container.songPeaks.of(it.id, it.mediaUri, it.durationMs) } }.value
    }

    /** Çevrimiçi şarkının katalogdaki sayfaları; bulunamazsa ya da internet yoksa null. */
    fun places(song: PlayableSong, onFound: (Places?) -> Unit) {
        val key = OnlineUri.key(song.mediaUri) ?: return
        viewModelScope.launch {
            onFound(try { container.catalogRepo.places(key, song.title, song.artist) } catch (_: IOException) { null })
        }
    }

    /** Yerler sıradakiler içinde; çalan şarkı sayılmaz. */
    fun moveUpcoming(from: Int, to: Int) {
        val first = queueState.value.currentIndex + 1
        connection.moveInQueue(first + from, first + to)
    }

    fun toggleLiked() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { container.libraryRepo.toggleLiked(id) }
    }

    fun toggleNeverPlay() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { container.libraryRepo.toggleNeverPlay(id) }
    }

    private suspend fun view(state: QueueState): QueueView {
        val shown = state.items.drop(state.currentIndex.coerceAtLeast(0))
        val songs: Map<Long, PlayableSong> = container.libraryRepo.playable(shown.map { it.songId }).associateBy { it.id }
        val entries = shown.mapNotNull { item -> songs[item.songId]?.let { QueueEntry(item, it) } }
        return QueueView(entries.firstOrNull(), entries.drop(1))
    }
}
