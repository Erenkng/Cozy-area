package com.eren.muzik.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    version = 12,
    // 2: artist_info, 3: lyrics, 4: lyrics.translation ve songs.tagged_at, 5: lyrics.translation_edited, 6: lyrics.translation_source, 7: followed_artists ve playlists.cover_key, cover_color, cover_design, 8: song_shapes, 9: onun ölçü başı güveni ve yöntemi eklendi; var olan satırlara dokunulmaz., 10: mix_choices ve playlists.mix, 11: play_events.signals ve device, song_shapes.sound, 12: song_shapes.hook ve song_stories
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12)],
    entities = [
        ArtistEntity::class,
        AlbumEntity::class,
        SongEntity::class,
        SongFtsEntity::class,
        SongShapeEntity::class,
        SongStoryEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        MixChoiceEntity::class,
        QueueItemEntity::class,
        PlayerStateEntity::class,
        PlayEventEntity::class,
        DownloadEntity::class,
        SearchCacheEntity::class,
        ApiUsageEntity::class,
        ArtistInfoEntity::class,
        LyricsEntity::class,
        FollowedArtistEntity::class,
    ],
)
abstract class MuzikDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playbackDao(): PlaybackDao
    abstract fun collectionDao(): CollectionDao
    abstract fun artistInfoDao(): ArtistInfoDao
    abstract fun youTubeDao(): YouTubeDao
    abstract fun followedArtistDao(): FollowedArtistDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun downloadDao(): DownloadDao
    abstract fun songStoryDao(): SongStoryDao
    abstract fun careDao(): CareDao
}
