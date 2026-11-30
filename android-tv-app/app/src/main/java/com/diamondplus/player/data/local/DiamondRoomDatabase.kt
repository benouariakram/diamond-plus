package com.diamondplus.player.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "categories", indices = [Index("type")])
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val isAdultLocked: Boolean = false
)

@Entity(tableName = "channels", indices = [Index("categoryId"), Index("isFavorite")])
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

@Entity(tableName = "vod_items", indices = [Index("categoryId"), Index("mediaType")])
data class VodEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mediaType: String,
    val categoryId: String,
    val posterUrl: String,
    val synopsis: String,
    val rating: String,
    val cast: String,
    val streamUrl: String,
    val isFavorite: Boolean = false
)

@Dao
interface DiamondMediaDao {
    @Query("SELECT * FROM categories WHERE type = :type ORDER BY name ASC")
    fun observeCategories(type: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM channels WHERE (:categoryId = 'ALL' OR categoryId = :categoryId) AND name LIKE '%' || :query || '%' ORDER BY name ASC")
    fun observeChannels(categoryId: String, query: String): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name ASC")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("UPDATE channels SET isFavorite = :favorite WHERE id = :channelId")
    suspend fun setChannelFavorite(channelId: String, favorite: Boolean)

    @Query("SELECT * FROM vod_items WHERE mediaType = :mediaType AND (:categoryId = 'ALL' OR categoryId = :categoryId) AND title LIKE '%' || :query || '%' ORDER BY title ASC")
    fun observeVodItems(mediaType: String, categoryId: String, query: String): Flow<List<VodEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<ChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVodItems(items: List<VodEntity>)

    @Query("DELETE FROM channels")
    suspend fun clearChannels()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()
}

@Database(
    entities = [CategoryEntity::class, ChannelEntity::class, VodEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DiamondRoomDatabase : RoomDatabase() {
    abstract fun mediaDao(): DiamondMediaDao
}
