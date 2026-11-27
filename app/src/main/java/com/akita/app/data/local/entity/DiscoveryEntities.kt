package com.akita.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row per completed play. Recently played only keeps the latest state per song, which is not
 * enough to answer "what did I listen to in the last 30 days".
 */
@Entity(
    tableName = "play_events",
    indices = [Index("songId"), Index("playedAt")],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val songId: String,
    val playedAt: Long = System.currentTimeMillis(),
)

/** Cached genre row for the Home screen. Songs are stored as JSON to keep the schema small. */
@Entity(tableName = "genre_recommendations")
data class GenreRecommendationEntity(
    @PrimaryKey val genre: String,
    val position: Int,
    val songsJson: String,
    val playCount: Int,
    val updatedAt: Long,
)

data class SongPlayCount(
    val songId: String,
    val playCount: Int,
)
