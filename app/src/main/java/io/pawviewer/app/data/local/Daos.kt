package io.pawviewer.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteCreatorDao {
    @Query("SELECT * FROM favorite_creators ORDER BY favedAtMs DESC")
    fun observeAll(): Flow<List<FavoriteCreatorEntity>>

    @Query("SELECT * FROM favorite_creators ORDER BY favedAtMs DESC")
    suspend fun getAll(): List<FavoriteCreatorEntity>

    @Query("SELECT key FROM favorite_creators")
    fun observeAllKeys(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_creators WHERE key = :key)")
    fun observeIsFavorite(key: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_creators WHERE key = :key)")
    suspend fun exists(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteCreatorEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FavoriteCreatorEntity>)

    @Query("DELETE FROM favorite_creators WHERE key = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface FavoritePostDao {
    @Query("SELECT * FROM favorite_posts ORDER BY favedAtMs DESC")
    fun observeAll(): Flow<List<FavoritePostEntity>>

    @Query("SELECT * FROM favorite_posts ORDER BY favedAtMs DESC")
    suspend fun getAll(): List<FavoritePostEntity>

    @Query("SELECT key FROM favorite_posts")
    fun observeAllKeys(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_posts WHERE key = :key)")
    fun observeIsFavorite(key: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_posts WHERE key = :key)")
    suspend fun exists(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoritePostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FavoritePostEntity>)

    @Query("DELETE FROM favorite_posts WHERE key = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_items ORDER BY visitedAtMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HistoryEntity)

    @Query("DELETE FROM history_items WHERE key = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM history_items")
    suspend fun clearAll()
}
