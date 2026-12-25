package com.eren.muzik.pc.player

import com.eren.muzik.data.db.SongDao
import com.eren.muzik.library.SoundScan
import com.eren.muzik.library.SongSound
import com.eren.muzik.mix.MixDirector
import com.eren.muzik.pc.audio.OnlineFiles
import com.eren.muzik.player.LevelTarget
import com.eren.muzik.player.Leveling
import com.eren.muzik.player.Loudness
import com.eren.muzik.player.Origin
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.SleepPlan
import com.eren.muzik.player.SleepTimer
import com.eren.muzik.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Sıradaki şarkıların ses yüksekliği ve birbirine karışması; telefondaki oynatma servisinin yaptıkları. */
@OptIn(ExperimentalCoroutinesApi::class)
class SoundCare(
    private val player: PcPlayer,
    sleep: SleepTimer,
    private val songs: SongDao,
    settings: SettingsStore,
    scan: SoundScan,
    sound: SongSound,
    online: OnlineFiles,
    director: MixDirector,
    scope: CoroutineScope,
) {
    private val gains = MutableStateFlow(emptyMap<Long, Double>())

    init {
        scope.launch {
            combine(settings.levelTarget, player.state) { target, state -> target to state }.distinctUntilChanged().flatMapLatest { (target, state) ->
                val near = state.items.drop((state.currentIndex - 2).coerceAtLeast(0)).take(NEAR)
                songs.loudness(near.map { it.songId }.distinct()).distinctUntilChanged().map { rows ->
                    val known = rows.mapNotNull { row -> row.lufs?.let { row.id to Loudness(it, row.peakDb ?: 0.0) } }.toMap()
                    // Albüm sırayla çalınıyorsa bütün şarkıları birlikte.
                    val album = if (state.context?.type == "album" && !state.shuffle) wholeAlbum(state) else null
                    val usual = Leveling.usual(songs.allLoudness())
                    if (target == LevelTarget.OFF) emptyMap() else near.associate { item -> item.id to Leveling.gain(album?.takeIf { item.origin == Origin.CONTEXT } ?: known[item.songId] ?: usual, target) }
                }
            }.collect {
                player.engine.gains = it
                gains.value = it
            }
        }
        scope.launch {
            combine(settings.levelTarget, player.state) { target, state -> if (target == LevelTarget.OFF) emptyList() else state.items.drop(state.currentIndex.coerceAtLeast(0)).take(3).map { it.songId } }
                .distinctUntilChanged().collectLatest { delay(1_000); scan.measure(it) }
        }
        scope.launch {
            // Sıradaki çevrimiçi şarkı önden iner; atlayınca beklenmez, karışım da hazırlanabilir.
            player.state.map { state -> state.items.drop(state.currentIndex + 1).take(2).map { it.songId } }.distinctUntilChanged().collectLatest { next ->
                delay(1_500)
                val files = songs.files(next).sortedBy { next.indexOf(it.id) }
                files.firstOrNull()?.let { online.fetch(it.mediaUri) }
                files.drop(1).forEach { online.ahead(it.mediaUri) }
            }
        }
        val pairs = combine(settings.mixMode, player.state, sleep.plan) { mode, state, plan ->
            // Şarkı bitince uyunacaksa sıradaki başlamaz.
            MixDirector.next(mode, state).takeIf { plan != SleepPlan.EndOfSong }
        }.distinctUntilChanged()
        scope.launch {
            combine(pairs, gains) { pair, gains -> pair?.let { Triple(it, gains[it.from.toLong()] ?: 0.0, gains[it.to.toLong()] ?: 0.0) } }.distinctUntilChanged().collectLatest { wanted ->
                player.engine.setMix(null)
                val (pair, from, to) = wanted ?: return@collectLatest
                // Art arda atlanırken boşuna hazırlanmasın.
                delay(1_500)
                val uris = songs.files(listOf(pair.toSong, pair.fromSong)).map { it.mediaUri }
                uris.forEach { uri -> while (!sound.ready(uri)) delay(1_000) }
                scan.measure(listOf(pair.fromSong, pair.toSong))
                songs.shapes(listOf(pair.fromSong, pair.toSong)).first { it.size == 2 }
                player.engine.setMix(director.prepare(pair) { if (it == pair.from) from else to })
            }
        }
    }

    private suspend fun wholeAlbum(state: QueueState): Loudness? = songs.loudness(state.items.filter { it.origin == Origin.CONTEXT }.map { it.songId }).first()
        .mapNotNull { row -> row.lufs?.let { Loudness(it, row.peakDb ?: 0.0) to row.durationMs } }.let(Leveling::album)

    private companion object {
        const val NEAR = 6
    }
}
