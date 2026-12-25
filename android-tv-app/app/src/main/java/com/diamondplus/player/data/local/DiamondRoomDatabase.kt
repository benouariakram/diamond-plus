package com.diamondplus.player.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories", indices = [Index("type")])
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // "live", "vod", "series"
    val isAdultLocked: Boolean = false
)

@Entity(
    tableName = "channels",
    indices = [
        Index("categoryId"),
        Index("isFavorite"),
        Index("epgChannelId"),
        Index(value = ["categoryId", "isFavorite"])
    ]
)
data class ChannelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val logoUrl: String,
    val streamUrl: String,
    val epgChannelId: String,
    val currentProgramTitle: String = "",
    val nextProgramTitle: String = "",
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "vod_items",
    indices = [
        Index("categoryId"),
        Index("mediaType"),
        Index("isFavorite"),
        Index(value = ["mediaType", "categoryId"]),
        Index(value = ["mediaType", "isFavorite"])
    ]
)
data class VodEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mediaType: String, // "movie" or "series"
    val categoryId: String,
    val posterUrl: String,
    val backdropUrl: String = "",
    val synopsis: String = "",
    val rating: String = "",
    val releaseYear: String = "",
    val duration: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val trailerUrl: String = "",
    val streamUrl: String,
    val streamId: String = "",
    val containerExtension: String = "mp4",
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "epg_programs",
    indices = [Index(value = ["channelId", "startUtcMillis", "endUtcMillis"])]
)
data class EpgProgramEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val title: String,
    val description: String = "",
    val startUtcMillis: Long,
    val endUtcMillis: Long
)

@Entity(
    tableName = "watch_progress",
    indices = [Index("lastUpdated"), Index("seriesId"), Index("isCompleted")]
)
data class WatchProgressEntity(
    @PrimaryKey val contentId: String,
    val contentType: String, // "MOVIE" or "EPISODE"
    val seriesId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val posterUrl: String = "",
    val streamUrl: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val lastUpdated: Long = System.currentTimeMillis()
)

fun computeIsWatchCompleted(positionMs: Long, durationMs: Long): Boolean {
    if (durationMs <= 0L || positionMs <= 0L) return false
    val ratio = positionMs.toDouble() / durationMs.toDouble()
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
    return ratio >= 0.90 || (durationMs >= 180_000L && remainingMs <= 120_000L)
}

@Entity(tableName = "downloads", indices = [Index("status"), Index("createdAt")])
data class DownloadItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String,
    val mediaType: String, // "movie" or "episode"
    val posterUrl: String = "",
    val streamUrl: String,
    val localFilePath: String,
    val status: String, // "QUEUED", "DOWNLOADING", "PAUSED", "COMPLETED", "FAILED"
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

data class CategoryCountRow(
    val categoryId: String,
    val count: Int
)

@Dao
interface DiamondMediaDao {
    // Categories
    @Query("SELECT * FROM categories WHERE type = :type")
    fun observeCategories(type: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type")
    suspend fun getCategories(type: String): List<CategoryEntity>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    // Live Channels
    @Query("SELECT COUNT(*) FROM channels")
    fun observeChannelsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun getChannelsCount(): Int

    @Query("SELECT categoryId, COUNT(*) as count FROM channels GROUP BY categoryId")
    fun observeChannelCategoryCounts(): Flow<List<CategoryCountRow>>

    @Query("SELECT * FROM channels")
    suspend fun getAllChannels(): List<ChannelEntity>

    @Query(
        """
        SELECT * FROM channels
        WHERE (
            :query != ''
            OR :categoryId = 'ALL'
            OR (:categoryId = 'FAV' AND isFavorite = 1)
            OR categoryId = :categoryId
        )
        AND (:query = '' OR name LIKE '%' || :query || '%' OR currentProgramTitle LIKE '%' || :query || '%')
        LIMIT :limit
        """
    )
    fun observeChannels(categoryId: String, query: String, limit: Int = 2500): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels LIMIT :limit")
    fun observeAllChannels(limit: Int = 2500): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE categoryId = :categoryId LIMIT :limit")
    fun observeChannelsByCategory(categoryId: String, limit: Int = 2500): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE name LIKE '%' || :query || '%' OR currentProgramTitle LIKE '%' || :query || '%'
        LIMIT :limit
        """
    )
    fun searchChannelsGlobal(query: String, limit: Int = 250): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id = :id LIMIT 1")
    suspend fun getChannelById(id: String): ChannelEntity?

    @Query("SELECT * FROM channels WHERE id IN (:ids)")
    suspend fun getChannelsByIds(ids: List<String>): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name ASC")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name ASC LIMIT :limit")
    suspend fun getFavoriteChannelsOnce(limit: Int = 200): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE categoryId = :categoryId LIMIT :limit")
    suspend fun getChannelsByCategoryOnce(categoryId: String, limit: Int = 250): List<ChannelEntity>

    @Query(
        """
        SELECT * FROM channels
        WHERE name LIKE '%' || :query || '%' OR currentProgramTitle LIKE '%' || :query || '%'
        LIMIT :limit
        """
    )
    suspend fun searchChannelsOnce(query: String, limit: Int = 60): List<ChannelEntity>

    @Query("SELECT * FROM channels LIMIT :limit")
    suspend fun getSampleChannels(limit: Int): List<ChannelEntity>

    @Query("UPDATE channels SET isFavorite = :favorite WHERE id = :channelId")
    suspend fun setChannelFavorite(channelId: String, favorite: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<ChannelEntity>)

    // VOD (Movies & Series)
    @Query("SELECT COUNT(*) FROM vod_items WHERE mediaType = :mediaType")
    fun observeVodCount(mediaType: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM vod_items WHERE mediaType = :mediaType")
    suspend fun getVodCount(mediaType: String): Int

    @Query("SELECT categoryId, COUNT(*) as count FROM vod_items WHERE mediaType = :mediaType GROUP BY categoryId")
    fun observeVodCategoryCounts(mediaType: String): Flow<List<CategoryCountRow>>

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType")
    suspend fun getAllVodByType(mediaType: String): List<VodEntity>

    @Query("SELECT * FROM vod_items WHERE id = :id LIMIT 1")
    suspend fun getVodById(id: String): VodEntity?

    @Query("SELECT * FROM vod_items WHERE id IN (:ids)")
    suspend fun getVodItemsByIds(ids: List<String>): List<VodEntity>

    @Query(
        """
        SELECT * FROM vod_items
        WHERE mediaType = :mediaType
        AND (
            :query != ''
            OR :categoryId = 'ALL'
            OR :categoryId = 'VOD_ALL'
            OR :categoryId = 'SER_ALL'
            OR ((:categoryId = 'FAV' OR :categoryId = 'FAVORITES' OR :categoryId = 'VOD_FAV' OR :categoryId = 'SER_FAV') AND isFavorite = 1)
            OR categoryId = :categoryId
        )
        AND (:query = '' OR title LIKE '%' || :query || '%')
        LIMIT :limit
        """
    )
    fun observeVodItems(mediaType: String, categoryId: String, query: String, limit: Int = 2500): Flow<List<VodEntity>>

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType LIMIT :limit")
    fun observeAllVodByType(mediaType: String, limit: Int = 1500): Flow<List<VodEntity>>

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType AND categoryId = :categoryId LIMIT :limit")
    fun observeVodByCategory(mediaType: String, categoryId: String, limit: Int = 1500): Flow<List<VodEntity>>

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType AND isFavorite = 1 LIMIT :limit")
    fun observeFavoriteVodByType(mediaType: String, limit: Int = 1500): Flow<List<VodEntity>>

    @Query(
        """
        SELECT * FROM vod_items
        WHERE mediaType = :mediaType
        AND title LIKE '%' || :query || '%'
        LIMIT :limit
        """
    )
    fun searchVodGlobal(mediaType: String, query: String, limit: Int = 250): Flow<List<VodEntity>>

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType AND categoryId = :categoryId LIMIT :limit")
    suspend fun getVodByCategoryOnce(mediaType: String, categoryId: String, limit: Int = 200): List<VodEntity>

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType LIMIT :limit")
    suspend fun getSampleVodByType(mediaType: String, limit: Int = 100): List<VodEntity>

    @Query(
        """
        SELECT * FROM vod_items
        WHERE mediaType = :mediaType
        AND (
            title LIKE 'EN %' OR title LIKE 'EN-%' OR title LIKE 'EN|%' OR title LIKE 'EN:%'
            OR title LIKE '[EN]%' OR title LIKE '(EN)%'
            OR title LIKE 'ENG %' OR title LIKE 'ENG-%' OR title LIKE 'ENG|%'
            OR title LIKE 'US %' OR title LIKE 'US-%' OR title LIKE 'US|%'
            OR title LIKE 'UK %' OR title LIKE 'UK-%' OR title LIKE 'UK|%'
            OR title LIKE '%| EN |%' OR title LIKE '%- EN -%' OR title LIKE '%[EN]%'
            OR categoryId IN (:englishCategoryIds)
        )
        LIMIT :limit
        """
    )
    suspend fun getEnglishVodForHome(
        mediaType: String,
        englishCategoryIds: List<String>,
        limit: Int = 120
    ): List<VodEntity>

    @Query("SELECT * FROM vod_items WHERE isFavorite = 1 LIMIT :limit")
    suspend fun getFavoriteVodOnce(limit: Int = 100): List<VodEntity>

    @Query("SELECT * FROM vod_items WHERE title LIKE '%' || :query || '%' LIMIT :limit")
    suspend fun searchVodOnce(query: String, limit: Int = 60): List<VodEntity>

    @Query("UPDATE vod_items SET isFavorite = :favorite WHERE id = :vodId")
    suspend fun setVodFavorite(vodId: String, favorite: Boolean)

    @Query("UPDATE channels SET isFavorite = 1 WHERE id IN (:ids)")
    suspend fun setChannelsFavoriteByIds(ids: List<String>)

    @Query("UPDATE vod_items SET isFavorite = 1 WHERE id IN (:ids)")
    suspend fun setVodsFavoriteByIds(ids: List<String>)

    @Query("UPDATE channels SET isFavorite = 0 WHERE isFavorite = 1")
    suspend fun clearAllChannelFavorites()

    @Query("UPDATE vod_items SET isFavorite = 0 WHERE isFavorite = 1")
    suspend fun clearAllVodFavorites()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVodItems(items: List<VodEntity>)

    @Update
    suspend fun updateVodItem(item: VodEntity)

    // EPG Programs
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpgPrograms(programs: List<EpgProgramEntity>)

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE channelId = :channelId AND endUtcMillis > :nowUtcMillis
        ORDER BY startUtcMillis ASC
        LIMIT :limit
        """
    )
    suspend fun getUpcomingEpgForChannel(
        channelId: String,
        nowUtcMillis: Long,
        limit: Int = 11
    ): List<EpgProgramEntity>

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE endUtcMillis >= :windowStartMs AND startUtcMillis <= :windowEndMs
        ORDER BY startUtcMillis ASC
        LIMIT :limit
        """
    )
    suspend fun getActiveEpgPrograms(
        windowStartMs: Long,
        windowEndMs: Long,
        limit: Int = 5000
    ): List<EpgProgramEntity>

    @Query("SELECT COUNT(*) FROM epg_programs")
    suspend fun getEpgCount(): Int

    @Query("DELETE FROM epg_programs")
    suspend fun clearEpg()

    // Watch Progress (Continue Watching, Resume Dialog & Watched Badges)
    @Query("SELECT * FROM watch_progress WHERE isCompleted = 0 AND positionMs > 15000 ORDER BY lastUpdated DESC LIMIT 20")
    fun observeContinueWatching(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress ORDER BY lastUpdated DESC")
    fun observeAllWatchProgress(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress ORDER BY lastUpdated DESC")
    suspend fun getAllWatchProgress(): List<WatchProgressEntity>

    @Query("SELECT * FROM watch_progress WHERE seriesId = :seriesId ORDER BY lastUpdated DESC")
    fun observeSeriesWatchProgress(seriesId: String): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE contentId = :contentId LIMIT 1")
    suspend fun getWatchProgress(contentId: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchProgress(progress: WatchProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchProgressList(items: List<WatchProgressEntity>)

    @Query("DELETE FROM watch_progress")
    suspend fun clearWatchProgress()

    // Offline Downloads
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeDownloads(): Flow<List<DownloadItemEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getDownloadById(id: String): DownloadItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(item: DownloadItemEntity)

    @Query(
        """
        UPDATE downloads
        SET status = :status,
            progressPercent = :progressPercent,
            downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            speedBytesPerSec = :speedBytesPerSec
        WHERE id = :id
        """
    )
    suspend fun updateDownloadProgress(
        id: String,
        status: String,
        progressPercent: Int,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long
    )

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0 WHERE id = :id")
    suspend fun updateDownloadStatus(id: String, status: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: String)

    // Catalog Clear Helpers
    @Query("DELETE FROM channels")
    suspend fun clearChannels()

    @Query("DELETE FROM vod_items")
    suspend fun clearVodItems()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Transaction
    suspend fun clearCatalogTables() {
        clearChannels()
        clearVodItems()
        clearCategories()
    }
}

@Database(
    entities = [
        CategoryEntity::class,
        ChannelEntity::class,
        VodEntity::class,
        EpgProgramEntity::class,
        WatchProgressEntity::class,
        DownloadItemEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class DiamondRoomDatabase : RoomDatabase() {
    abstract fun mediaDao(): DiamondMediaDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_categoryId_isFavorite ON channels(categoryId, isFavorite)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_vod_items_mediaType_categoryId ON vod_items(mediaType, categoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_vod_items_mediaType_isFavorite ON vod_items(mediaType, isFavorite)")
            }
        }
    }
}
