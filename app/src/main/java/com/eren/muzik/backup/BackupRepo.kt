package com.eren.muzik.backup

import com.eren.muzik.data.db.MixChoiceEntity
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineSong
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.db.CareDao
import com.eren.muzik.data.db.CareSong
import com.eren.muzik.data.db.FollowedArtistDao
import com.eren.muzik.data.db.FollowedArtistEntity
import com.eren.muzik.data.db.PlayEventEntity
import com.eren.muzik.settings.SettingsStore
import kotlinx.coroutines.flow.first

/** [missing] bu telefonda dosyası bulunamayan şarkı sayısı. */
data class RestoreResult(val songs: Int, val lists: Int, val missing: Int)

class BackupRepo(
    private val care: CareDao,
    private val library: LibraryRepo,
    private val collections: CollectionRepo,
    private val follows: FollowedArtistDao,
    private val settings: SettingsStore,
    private val now: () -> Long,
) {
    private val CareSong.key: String? get() = OnlineUri.key(mediaUri) ?: videoId

    suspend fun make(): Backup {
        val listed = care.listed()
        val events = care.events()
        val used = listed.mapTo(HashSet()) { it.songId } + events.map { it.songId }
        // Hiçbir izi olmayan şarkının yedeğe girmesi gereksiz.
        val songs = care.songs().filter { it.liked || it.neverPlay || it.userEdited || it.playCount > 0 || it.id in used }
        val places = songs.withIndex().associate { (at, song) -> song.id to at }
        val byList = listed.groupBy { it.playlistId }
        return Backup(
            now(),
            songs.map { BackupSong(it.title, it.titleRaw, it.artist, it.album, it.durationMs, it.key, it.liked, it.neverPlay, it.playCount, it.lastPlayedAt, it.userEdited) },
            care.playlists().map { list -> BackupList(list.name, list.createdAt, byList[list.id].orEmpty().mapNotNull { places[it.songId] }, list.mix, choices(list.id, places)) },
            events.mapNotNull { event -> places[event.songId]?.let { BackupPlay(it, event.startedAt, event.listenedMs, event.endReason, event.signals, event.device) } },
            follows.observe().first().map { BackupFollow(it.name, it.number, it.followedAt) },
            settings.export(),
        )
    }

    private suspend fun choices(list: Long, places: Map<Long, Int>) = collections.mix(list).first().choices.mapNotNull { (pair, choice) ->
        val row = MixChoiceEntity.of(list, pair.first, pair.second, choice)
        BackupMix(places[pair.first] ?: return@mapNotNull null, places[pair.second] ?: return@mapNotNull null, row.style, row.length, row.leave, row.enter)
    }

    /** Var olan hiçbir şeyi silmez: beğeniler ve listeler eklenir, aynı adlı liste eksikleriyle tamamlanır. */
    suspend fun restore(backup: Backup): RestoreResult {
        val matcher = BackupMatcher(care.songs().map { HaveSong(it.id, it.title, it.titleRaw, it.artist, it.durationMs, it.key) })
        val ids = backup.songs.map(matcher::find).toTypedArray<Long?>()
        // Telefonda olmayıp internetten çalınabilenler.
        val online = backup.songs.indices.filter { ids[it] == null && backup.songs[it].key != null }
        library.saveOnline(online.map { at -> backup.songs[at].let { OnlineSong(it.key!!, it.title, it.rawTitle, it.artist, null, it.durationMs, it.album) } }, now()).forEachIndexed { i, id -> ids[online[i]] = id }
        backup.songs.forEachIndexed { at, song ->
            val id = ids[at] ?: return@forEachIndexed
            care.mark(id, song.liked, song.neverPlay, song.plays, song.lastPlayedAt)
            if (song.edited) library.edit(id, song.title, song.artist, song.album)
        }
        val existing = collections.playlists.first().associate { it.name to it.id }
        backup.lists.forEach { list ->
            val songs = list.songs.mapNotNull { ids[it] }
            val id = existing[list.name] ?: collections.create(list.name)
            collections.add(id, songs)
            if (list.mix) collections.setMix(id, true)
            val made = collections.mix(id).first().choices
            list.choices.forEach { one ->
                val pair = (ids[one.from] ?: return@forEach) to (ids[one.to] ?: return@forEach)
                if (pair !in made) MixChoiceEntity(id, pair.first, pair.second, one.style, one.length, one.leave, one.enter).choice()?.let { collections.setMixChoice(id, pair.first, pair.second, it) }
            }
        }
        care.addEvents(backup.plays.mapNotNull { play -> ids[play.song]?.let { PlayEventEntity(songId = it, startedAt = play.startedAt, listenedMs = play.listenedMs, endReason = play.reason, signals = play.signals, device = play.device) } })
        val followed = follows.observe().first().mapTo(HashSet()) { it.nameKey }
        backup.follows.forEach { follow -> TextKey.norm(follow.name).takeIf { it !in followed }?.let { follows.add(FollowedArtistEntity(it, follow.name, follow.number, follow.at)) } }
        settings.import(backup.settings)
        return RestoreResult(ids.count { it != null }, backup.lists.size, ids.count { it == null })
    }
}
