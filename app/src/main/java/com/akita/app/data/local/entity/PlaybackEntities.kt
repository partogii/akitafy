package com.akita.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.DownloadStatus

@Entity(
    tableName = "downloads",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("songId"), Index("status")],
)
data class DownloadEntity(
    @PrimaryKey val songId: String,
    val status: DownloadStatus,
    val progress: Int = 0,
    val bytes: Long = 0L,
    val audioPath: String? = null,
    val coverPath: String? = null,
    val customCoverPath: String? = null,
    val lyricsPath: String? = null,
    val quality: AudioQuality = AudioQuality.HIGH,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
)

data class DownloadWithSong(
    @Embedded val download: DownloadEntity,
    @Relation(parentColumn = "songId", entityColumn = "id")
    val song: SongEntity?,
)

@Entity(
    tableName = "lyrics",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LyricsEntity(
    @PrimaryKey val songId: String,
    val syncedLrc: String? = null,
    val translatedLrc: String? = null,
    val translationLanguage: String? = null,
    val plainText: String? = null,
    val instrumental: Boolean = false,
    val offsetMs: Long = 0L,
    val matchedTitle: String? = null,
    val matchedArtist: String? = null,
    val source: String? = null,
    val fetchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "queue_state")
data class QueueStateEntity(
    @PrimaryKey val id: Int = 1,
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "queue_items", primaryKeys = ["position"])
data class QueueItemEntity(
    val position: Int,
    val songId: String,
)
