package com.eren.muzik.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    version = 2,
    // 2: artist_info eklendi; var olan satırlara dokunulmaz.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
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
        ArtistInfoEntity::class,
    ],
)
abstract class MuzikDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playbackDao(): PlaybackDao
    abstract fun collectionDao(): CollectionDao
    abstract fun artistInfoDao(): ArtistInfoDao
    abstract fun youTubeDao(): YouTubeDao
}
