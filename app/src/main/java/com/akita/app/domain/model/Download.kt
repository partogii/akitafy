package com.akita.app.domain.model

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean get() = this == QUEUED || this == DOWNLOADING || this == PAUSED
}

data class DownloadItem(
    val songId: String,
    val song: Song?,
    val status: DownloadStatus,
    val progress: Int = 0,
    val bytes: Long = 0L,
    val audioPath: String? = null,
    val coverPath: String? = null,
    val customCoverPath: String? = null,
    val lyricsPath: String? = null,
    val quality: AudioQuality = AudioQuality.HIGH,
    val error: String? = null,
    val createdAt: Long = 0L,
    val completedAt: Long? = null,
) {
    val isPlayableOffline: Boolean
        get() = status == DownloadStatus.COMPLETED && audioPath != null

    val effectiveCoverPath: String?
        get() = customCoverPath ?: coverPath
}
