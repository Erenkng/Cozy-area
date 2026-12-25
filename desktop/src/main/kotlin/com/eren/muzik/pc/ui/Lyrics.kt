package com.eren.muzik.pc.ui

import com.eren.muzik.data.SongLyrics
import com.eren.muzik.pc.PcContainer
import com.eren.muzik.translate.DeepLException
import com.eren.muzik.translate.LyricsTranslation
import com.eren.muzik.translate.TranslationModel
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class LyricsWait { NONE, SEARCHING, OFFLINE }

/** Çalan şarkının sözü. Yalnız sahne açıkken aranır; bir kez bulunan hep yerindedir. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class Lyrics(private val app: PcContainer) {
    private val songId = app.player.state.map { it.current?.songId }.distinctUntilChanged()
    val saved: Flow<SongLyrics?> = songId.flatMapLatest { id -> if (id == null) flowOf(null) else app.lyrics.lyrics(id) }
    private val _wait = MutableStateFlow(LyricsWait.NONE)
    val wait: StateFlow<LyricsWait> = _wait
    private val _translating = MutableStateFlow(false)
    val translating: StateFlow<Boolean> = _translating

    /** Sahne açıkken çalışır. */
    suspend fun watch() = songId.collectLatest { id -> if (id != null && app.lyrics.lyrics(id).first() == null) find(id, false) else _wait.value = LyricsWait.NONE }

    private suspend fun find(id: Long, force: Boolean) {
        _wait.value = LyricsWait.SEARCHING
        _wait.value = try {
            app.lyrics.fetch(id, force)
            LyricsWait.NONE
        } catch (_: IOException) {
            LyricsWait.OFFLINE
        }
    }

    private fun onSong(action: suspend (Long) -> Unit) {
        app.scope.launch { songId.first()?.let { action(it) } }
    }

    fun search() = onSong { find(it, true) }
    fun other(onNone: () -> Unit) = onSong { if (!app.lyrics.nextVersion(it)) onNone() }
    fun shift(by: Long) = onSong { id -> app.lyrics.lyrics(id).first()?.let { app.lyrics.setOffset(id, it.offsetMs + by) } }
    fun hide() = onSong { app.lyrics.hide(it) }

    /** Çeviriyi açar kapatır; açılınca bu şarkınınki yoksa DeepL'e sorar. */
    fun translate(onNoKey: () -> Unit, onFailed: () -> Unit) = onSong { id ->
        val saved = app.lyrics.lyrics(id).first() ?: return@onSong
        val on = !app.settings.translateLyrics.first() || saved.translation == null
        if (!on) return@onSong app.settings.setTranslateLyrics(false)
        val words = saved.lyrics ?: return@onSong
        if (saved.translation == null) {
            if (!app.deepLKeys.hasKey.first()) return@onSong onNoKey()
            _translating.value = true
            try {
                if (app.translation.redo(id, words, app.settings.translationModel.first().takeIf { it != TranslationModel.PHONE } ?: TranslationModel.QUALITY) !is LyricsTranslation.Result.Done) return@onSong
            } catch (_: DeepLException) {
                return@onSong onFailed()
            } catch (_: IOException) {
                return@onSong onFailed()
            } finally {
                _translating.value = false
            }
        }
        app.settings.setTranslateLyrics(true)
    }
}
