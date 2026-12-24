package com.eren.muzik.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    version = 1,
    entities = [
        ArtistEntity::class,
        AlbumEntity::class,
        SongEntity::class,
        SongFtsEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        QueueItemEntity::class,
        PlayerStateEntity::class,
        PlayEventEntity::class,
        DownloadEntity::class,
        SearchCacheEntity::class,
        ApiUsageEntity::class,
    ],
)
abstract class MuzikDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playbackDao(): PlaybackDao
    abstract fun collectionDao(): CollectionDao
}
