package com.akita.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Bump when the MV selection rules change so older cached matches are ignored. */
const val MUSIC_VIDEO_CACHE_VERSION = 2

@Entity(tableName = "music_video_cache")
data class MusicVideoCacheEntity(
    @PrimaryKey val songId: String,
    val videoId: String?,
    @ColumnInfo(defaultValue = "0") val version: Int = MUSIC_VIDEO_CACHE_VERSION,
)
