package com.akita.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String?,
    val url: String,
    val isLive: Boolean = false,
    val cachedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "liked_songs")
data class LikedSongEntity(
    @PrimaryKey val songId: String,
    val likedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val coverUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "songId"],
    indices = [Index("songId"), Index("playlistId", "position")],
)
data class PlaylistItemEntity(
    val playlistId: Long,
    val songId: String,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recently_played")
data class RecentPlayEntity(
    @PrimaryKey val songId: String,
    val playedAt: Long,
    val playCount: Int = 1,
)

/** A recent query or selected catalog item; [query] is the stable history-record key. */
@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'QUERY'") val type: String = "QUERY",
    @ColumnInfo(defaultValue = "''") val title: String = "",
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val targetUrl: String? = null,
    val videoId: String? = null,
    val durationMs: Long? = null,
)
