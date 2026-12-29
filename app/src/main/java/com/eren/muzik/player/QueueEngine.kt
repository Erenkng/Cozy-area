package com.eren.muzik.player

import com.eren.muzik.data.ShuffleMode
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random

enum class Origin(val dbName: String) {
    /** "Sıraya ekle" ile kullanıcının koyduğu. */
    USER("user"),

    /** Çalınan listeden gelen. */
    CONTEXT("context"),
}

enum class RepeatMode { OFF, ALL, ONE }

/** Sıranın geldiği liste: 'all', 'album', 'artist', 'playlist', 'folder', 'liked', 'search', 'recent', 'played', 'forgotten'. */
data class PlayContext(val type: String, val id: String? = null)

/** DJ'in sırası. */
val DJ = PlayContext("dj")

/** Sıra kurmak için şarkının bilinmesi gerekenleri. */
data class QueueSong(
    val id: Long,
    val artistId: Long?,
    val neverPlay: Boolean = false,
    val missing: Boolean = false,
    val liked: Boolean = false,
    val playCount: Int = 0,
    /** Son birkaç saatte dinlendi mi? */
    val justPlayed: Boolean = false,
    val addedAt: Long = 0,
)

data class QueueItem(
    val id: Long,
    val songId: Long,
    val position: Double,
    val origin: Origin,
    /** Listedeki asıl yeri; karıştırma kapanınca buna dönülür. */
    val sourceIndex: Int? = null,
)

/** [items] çalma sırasındadır; ekranda görünen de çalan da budur. */
data class QueueState(
    val items: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val context: PlayContext? = null,
) {
    val current: QueueItem? get() = items.getOrNull(currentIndex)
}

/** Sıranın bütün kuralları (mimari bölüm 3). Android'e bağlı değil; durum alır, yeni durum verir. */
class QueueEngine(private val random: Random = Random.Default) {

    /**
     * Sırayı bu listeyle baştan kurar. [tapped] hemen çalar: karıştırma açık, hatta şarkı "bir daha çalma"
     * olsa bile. [tapped] null ise (Karışık çal) ilk şarkıyı karıştırma belirler.
     */
    fun playList(
        previous: QueueState,
        songs: List<QueueSong>,
        tapped: Long?,
        context: PlayContext,
        shuffle: Boolean,
        mode: ShuffleMode = ShuffleMode.SMART,
    ): QueueState {
        // Kimlikler hiç tekrar etmesin ki oynatıcıdan geç gelen eski olay yeni sırayla karışmasın.
        val firstId = (previous.items.maxOfOrNull { it.id } ?: 0) + 1
        val items = songs.withIndex()
            .filter { (_, song) -> song.id == tapped || (!song.neverPlay && !song.missing) }
            .map { (index, song) -> QueueItem(firstId + index, song.id, 0.0, Origin.CONTEXT, index) }
        val start = items.indexOfFirst { it.songId == tapped }.coerceAtLeast(0)
        if (items.isEmpty()) return previous
        val order = when {
            !shuffle -> items
            tapped == null -> shuffled(items, null, songs, mode)
            else -> listOf(items[start]) + shuffled(items - items[start], items[start], songs, mode)
        }
        return previous.copy(
            items = order.renumbered(),
            currentIndex = if (shuffle) 0 else start,
            shuffle = shuffle,
            context = context,
        )
    }

    /** Çalan şarkıdan ve daha önce elle eklenenlerden sonra, listeden gelenlerden önce. */
    fun addToQueue(state: QueueState, songId: Long): QueueState {
        var index = state.currentIndex + 1
        while (state.items.getOrNull(index)?.origin == Origin.USER) index++
        val item = QueueItem((state.items.maxOfOrNull { it.id } ?: 0) + 1, songId, 0.0, Origin.USER)
        return state.copy(
            items = state.items.toMutableList().apply { add(index, item) }.positioned(index),
            currentIndex = state.currentIndex.coerceAtLeast(0),
        )
    }

    /** Şarkıyı çalanın hemen ardına koyar; oraya atlanınca sıranın kalanı olduğu gibi sürer. */
    fun insertNext(state: QueueState, songId: Long): QueueState {
        val index = state.currentIndex + 1
        val item = QueueItem((state.items.maxOfOrNull { it.id } ?: 0) + 1, songId, 0.0, Origin.USER)
        return state.copy(items = state.items.toMutableList().apply { add(index, item) }.positioned(index), currentIndex = state.currentIndex.coerceAtLeast(0))
    }

    /** Süren listenin (DJ) devamı sona eklenir. [replace] ise listeden gelip henüz çalmayanlar atılır; elle eklenenler kalır. Geride en çok [KEPT] şarkı tutulur. */
    fun extend(state: QueueState, songIds: List<Long>, replace: Boolean): QueueState {
        val before = state.items.take(state.currentIndex + 1).takeLast(KEPT + 1)
        val after = state.items.drop(state.currentIndex + 1).filter { !replace || it.origin == Origin.USER }
        val firstId = (state.items.maxOfOrNull { it.id } ?: 0) + 1
        val firstIndex = (state.items.maxOfOrNull { it.sourceIndex ?: -1 } ?: -1) + 1
        val added = songIds.mapIndexed { i, id -> QueueItem(firstId + i, id, 0.0, Origin.CONTEXT, firstIndex + i) }
        return state.copy(items = (before + after + added).renumbered(), currentIndex = before.lastIndex.coerceAtLeast(0))
    }

    /** Çalan şarkı yerinde kalır. Açınca kalanlar karılır, kapatınca listenin asıl sırasına dönülür. */
    fun setShuffle(state: QueueState, on: Boolean, songs: List<QueueSong>, mode: ShuffleMode = ShuffleMode.SMART): QueueState {
        val current = state.current ?: return state.copy(shuffle = on)
        val before = state.items.take(state.currentIndex)
        val after = state.items.drop(state.currentIndex + 1)
        val (waitingUser, waitingContext) = after.partition { it.origin == Origin.USER }
        val head: List<QueueItem>
        val tail: List<QueueItem>
        if (on) {
            head = before
            tail = shuffled(waitingContext, waitingUser.lastOrNull() ?: current, songs, mode)
        } else {
            // Elle eklenen bir şarkı çalıyorsa listede kalınan yer, ondan önce çalan liste şarkısıdır.
            val anchor = current.sourceIndex ?: before.lastOrNull { it.origin == Origin.CONTEXT }?.sourceIndex ?: -1
            val list = (before + waitingContext).filter { it.origin == Origin.CONTEXT }.sortedBy { it.sourceIndex }
            head = list.filter { it.sourceIndex!! <= anchor } + before.filter { it.origin == Origin.USER }
            tail = list.filter { it.sourceIndex!! > anchor }
        }
        return state.copy(
            items = (head + current + waitingUser + tail).renumbered(),
            currentIndex = head.size,
            shuffle = on,
        )
    }

    /** Sürükleme: taşınan öğenin yeri iki komşusunun ortasıdır, ötekilere dokunulmaz. */
    fun move(state: QueueState, from: Int, to: Int): QueueState {
        if (from == to || from !in state.items.indices || to !in state.items.indices) return state
        val currentId = state.current?.id
        val items = state.items.toMutableList().apply { add(to, removeAt(from)) }.positioned(to)
        return state.copy(items = items, currentIndex = items.indexOfFirst { it.id == currentId })
    }

    /** Çalan şarkı çıkarılırsa sıradaki çalar; sondaysa bir önceki. */
    fun remove(state: QueueState, itemId: Long): QueueState {
        val index = state.items.indexOfFirst { it.id == itemId }
        if (index < 0) return state
        val items = state.items - state.items[index]
        val current = if (index < state.currentIndex) state.currentIndex - 1 else state.currentIndex
        return state.copy(items = items, currentIndex = current.coerceAtMost(items.lastIndex))
    }

    fun setCurrent(state: QueueState, itemId: Long): QueueState {
        val index = state.items.indexOfFirst { it.id == itemId }
        return if (index < 0) state else state.copy(currentIndex = index)
    }

    private fun shuffled(items: List<QueueItem>, before: QueueItem?, songs: List<QueueSong>, mode: ShuffleMode): List<QueueItem> {
        val known = songs.associateBy { it.id }
        val artists = songs.associate { it.id to it.artistId }
        val order = when (mode) {
            ShuffleMode.PURE -> return items.shuffled(random)
            ShuffleMode.SMART -> spread(items, known)
            ShuffleMode.DISCOVER -> weighted(items) { 1.0 / (1 + (known[it.songId]?.playCount ?: 0)) }
            ShuffleMode.FAVORITES -> weighted(items) { item -> known[item.songId]?.let { (if (it.liked) 6.0 else 1.0) + minOf(it.playCount, 40) / 5.0 } ?: 1.0 }
            ShuffleMode.FRESH -> {
                val newest = items.sortedByDescending { known[it.songId]?.addedAt ?: 0 }.withIndex().associate { it.value.id to it.index }
                weighted(items) { exp(-4.0 * newest.getValue(it.id) / items.size) }
            }
        }
        return apart(order, before, artists)
    }

    /**
     * Her sanatçının şarkılarını listeye eşit aralıklarla serper; saf rastgelede olan "hep aynı sanatçı geldi"
     * yığılmaları olmaz. Az önce dinlenenler ikinci yarıya kalır.
     */
    private fun spread(items: List<QueueItem>, known: Map<Long, QueueSong>): List<QueueItem> {
        val places = HashMap<Long, Double>()
        items.groupBy { known[it.songId]?.artistId ?: -it.songId }.values.forEach { group ->
            val gap = 1.0 / group.size
            val start = random.nextDouble() * gap
            group.shuffled(random).forEachIndexed { i, item ->
                val place = start + i * gap + (random.nextDouble() - 0.5) * gap * 0.4
                places[item.id] = if (known[item.songId]?.justPlayed == true) 0.5 + place / 2 else place
            }
        }
        return items.sortedBy { places.getValue(it.id) }
    }

    /** Ağırlıklı rastgele sıra: ağırlığı büyük olan öne düşmeye yatkındır ama her seferinde sıra değişir. */
    private fun weighted(items: List<QueueItem>, weight: (QueueItem) -> Double): List<QueueItem> {
        val keys = items.associate { it.id to ln(random.nextDouble().coerceAtLeast(1e-12)) / weight(it) }
        return items.sortedByDescending { keys.getValue(it.id) }
    }

    /** Aynı sanatçı arka arkaya gelmesin diye bir kez düzeltir; olmuyorsa zorlamaz. */
    private fun apart(items: List<QueueItem>, before: QueueItem?, artists: Map<Long, Long?>): List<QueueItem> {
        val order = items.toMutableList()
        var last = before?.let { artists[it.songId] }
        for (i in order.indices) {
            if (last != null && artists[order[i].songId] == last) {
                val other = (i + 1..order.lastIndex).firstOrNull { artists[order[it].songId] != last }
                if (other != null) order[i] = order.set(other, order[i])
            }
            last = artists[order[i].songId]
        }
        return order
    }

    private fun List<QueueItem>.renumbered() = mapIndexed { index, item -> item.copy(position = index + 1.0) }

    private fun List<QueueItem>.positioned(index: Int): List<QueueItem> {
        val before = getOrNull(index - 1)?.position
        val after = getOrNull(index + 1)?.position
        val position = when {
            before == null && after == null -> 1.0
            before == null -> after!! - 1
            after == null -> before + 1
            after - before < MIN_GAP * 2 -> return renumbered()
            else -> (before + after) / 2
        }
        return toMutableList().also { it[index] = it[index].copy(position = position) }
    }

    private companion object {
        const val MIN_GAP = 0.0001
        const val KEPT = 60
    }
}
