package com.eren.muzik.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface YouTubeDao {
    @Query("SELECT searches FROM api_usage WHERE day_pt = :day")
    fun observeSearches(day: String): Flow<Int?>

    @Query(
        """INSERT INTO api_usage(day_pt, searches, units) VALUES(:day, :searches, :units)
        ON CONFLICT(day_pt) DO UPDATE SET searches = searches + :searches, units = units + :units""",
    )
    suspend fun count(day: String, searches: Int, units: Int)

    @Query("INSERT INTO api_usage(day_pt, searches) VALUES(:day, :limit) ON CONFLICT(day_pt) DO UPDATE SET searches = MAX(searches, :limit)")
    suspend fun exhaust(day: String, limit: Int)

    @Query("SELECT * FROM search_cache WHERE query_key = :key AND page_token = :page")
    suspend fun cached(key: String, page: String): SearchCacheEntity?

    @Upsert
    suspend fun cache(entry: SearchCacheEntity)

    @Query("DELETE FROM search_cache WHERE fetched_at < :before")
    suspend fun deleteCacheBefore(before: Long)
}
