package com.eren.muzik.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "downloads",
    foreignKeys = [ForeignKey(SongEntity::class, ["id"], ["song_id"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("state", "created_at"), Index("song_id"), Index("video_id", unique = true)],
)
data class DownloadEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "video_id") val videoId: String,
    val url: String,
    val title: String,
    @ColumnInfo(name = "channel_title") val channelTitle: String?,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String?,
    val state: String,
    @ColumnInfo(defaultValue = "0") val progress: Double = 0.0,
    @ColumnInfo(name = "client_mode", defaultValue = "'fast'") val clientMode: String = "fast",
    @ColumnInfo(defaultValue = "0") val attempt: Int = 0,
    @ColumnInfo(name = "retry_at") val retryAt: Long?,
    @ColumnInfo(name = "error_code") val errorCode: String?,
    @ColumnInfo(name = "error_log") val errorLog: String?,
    @ColumnInfo(name = "song_id") val songId: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "search_cache", primaryKeys = ["query_key", "page_token"])
data class SearchCacheEntity(
    @ColumnInfo(name = "query_key") val queryKey: String,
    @ColumnInfo(name = "page_token", defaultValue = "''") val pageToken: String = "",
    val json: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

@Entity(tableName = "api_usage")
data class ApiUsageEntity(
    @PrimaryKey @ColumnInfo(name = "day_pt") val dayPt: String,
    @ColumnInfo(defaultValue = "0") val searches: Int = 0,
    @ColumnInfo(defaultValue = "0") val units: Int = 0,
)
