package com.eren.muzik.player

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

/** Sıra kurmak için şarkının bilinmesi gerekenleri. */
data class QueueSong(val id: Long, val artistId: Long?, val neverPlay: Boolean = false, val missing: Boolean = false)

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
            tapped == null -> shuffled(items, null, songs.artists())
            else -> listOf(items[start]) + shuffled(items - items[start], items[start], songs.artists())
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

    /** Çalan şarkı yerinde kalır. Açınca kalanlar karılır, kapatınca listenin asıl sırasına dönülür. */
    fun setShuffle(state: QueueState, on: Boolean, songs: List<QueueSong>): QueueState {
        val current = state.current ?: return state.copy(shuffle = on)
        val before = state.items.take(state.currentIndex)
        val after = state.items.drop(state.currentIndex + 1)
        val (waitingUser, waitingContext) = after.partition { it.origin == Origin.USER }
        val head: List<QueueItem>
        val tail: List<QueueItem>
        if (on) {
            head = before
            tail = shuffled(waitingContext, waitingUser.lastOrNull() ?: current, songs.artists())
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

    /** Karıştırır, sonra aynı sanatçı arka arkaya gelmesin diye bir kez düzeltir; olmuyorsa zorlamaz. */
    private fun shuffled(items: List<QueueItem>, before: QueueItem?, artists: Map<Long, Long?>): List<QueueItem> {
        val order = items.shuffled(random).toMutableList()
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

    private fun List<QueueSong>.artists() = associate { it.id to it.artistId }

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
    }
}
