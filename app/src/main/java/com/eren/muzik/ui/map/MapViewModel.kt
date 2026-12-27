package com.eren.muzik.ui.map

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.SongListItem
import com.eren.muzik.map.MapSong
import com.eren.muzik.map.SongMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [songs] yıldızlarla aynı sırada. [unmeasured] sesi daha ölçülmemiş şarkı sayısı: yerleri sanatçısından tahmin edilir. */
class MapScene(val map: SongMap, val songs: List<SongListItem>, val unmeasured: Int)

class MapViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val library = container.libraryRepo

    /** Ölçüm sürerken harita her şarkıda oynamasın: yirmi beş ölçümde bir yenilenir. */
    private val measured = container.soundScan.counts.map { if (it.done == it.total) -1 else it.done / 25 }.distinctUntilChanged()

    val scene: StateFlow<MapScene?> = combine(library.songs("").distinctUntilChangedBy { all -> all.map { it.id to it.missing } }, measured) { all, _ -> all.filter { !it.missing } }
        .map { songs ->
            val moods = library.moods()
            val minors = library.minors()
            val years = library.years()
            val traits = container.artistTraits().associate { TextKey.norm(it.name) to it.genres?.lines().orEmpty().filter(String::isNotBlank).toSet() }
            val plays = container.queueRepo.plays(365).first()
            // Yarım saatten uzun ara verilmişse art arda sayılmaz.
            val together = plays.zipWithNext().filter { (a, b) -> b.startedAt - a.startedAt < 30 * 60_000 && a.artist != null && b.artist != null && a.artist != b.artist }
                .groupingBy { (a, b) -> if (a.artist!! < b.artist!!) a.artist to b.artist else b.artist to a.artist }.eachCount()
            val map = SongMap.of(songs.map { MapSong(it.id, it.artist, moods[it.id], minors[it.id], years[it.id], it.playCount, it.artist?.let { name -> traits[TextKey.norm(name)] }.orEmpty()) }, together)
            MapScene(map, songs, songs.count { it.id !in moods })
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(60_000), null)

    val touch: StateFlow<Boolean> = container.settings.mapTouch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun keep(name: String, songs: List<Long>, onDone: (Long) -> Unit) {
        viewModelScope.launch { onDone(container.collectionRepo.create(name).also { container.collectionRepo.add(it, songs) }) }
    }
}
