package com.akita.app.data.local

import androidx.room.TypeConverter
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.DownloadStatus

class Converters {
    @TypeConverter
    fun downloadStatusToString(status: DownloadStatus): String = status.name

    @TypeConverter
    fun stringToDownloadStatus(value: String?): DownloadStatus =
        DownloadStatus.entries.firstOrNull { it.name == value } ?: DownloadStatus.QUEUED

    @TypeConverter
    fun audioQualityToString(quality: AudioQuality): String = quality.name

    @TypeConverter
    fun stringToAudioQuality(value: String?): AudioQuality = AudioQuality.fromName(value)
}
