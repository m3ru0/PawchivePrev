package io.pawviewer.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_creators")
data class FavoriteCreatorEntity(
    @PrimaryKey val key: String, // "$service:$creatorId"
    val service: String,
    val creatorId: String,
    val name: String,
    val publicId: String?,
    val iconPath: String, // Relative path like "/icons/$service/$id" (domain-agnostic)
    val favedAtMs: Long,
    val syncedFromAccount: Boolean = false,
)

@Entity(tableName = "favorite_posts")
data class FavoritePostEntity(
    @PrimaryKey val key: String, // "$service:$userId:$postId"
    val service: String,
    val userId: String,
    val postId: String,
    val title: String,
    val creatorName: String?,
    val thumbnailPath: String, // Relative path like "/thumbnail/data/..." or "/icons/..."
    val publishedAtMs: Long,
    val favedAtMs: Long,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val linkCount: Int = 0,
    val syncedFromAccount: Boolean = false,
)

@Entity(tableName = "history_items")
data class HistoryEntity(
    @PrimaryKey val key: String, // "creator:$service:$id" or "post:$service:$user:$postId"
    val type: String, // "creator" or "post"
    val service: String,
    val userId: String,
    val postId: String?,
    val title: String,
    val subtitle: String,
    val thumbnailPath: String,
    val visitedAtMs: Long,
)
