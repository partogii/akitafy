package com.akita.app.domain.repository

import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.Song
import kotlinx.coroutines.flow.Flow

/**
 * Offline downloads. Work is executed by WorkManager so it survives app restarts and can be
 * paused, retried and cancelled per song.
 */
interface DownloadRepository {
    fun observeDownloads(): Flow<List<DownloadItem>>
    fun observeCompleted(): Flow<List<DownloadItem>>
    fun observeDownload(songId: String): Flow<DownloadItem?>
    fun observeTotalBytes(): Flow<Long>

    suspend fun download(song: Song)
    suspend fun downloadAll(songs: List<Song>)
    suspend fun pause(songId: String)
    suspend fun resume(songId: String)
    suspend fun retry(songId: String)
    suspend fun cancel(songId: String)
    suspend fun remove(songId: String)
    suspend fun setCustomCover(songId: String, uri: String?)

    /** Absolute path of the downloaded audio file, or null when this song is not offline. */
    suspend fun localAudioPath(songId: String): String?

    suspend fun defaultQuality(): AudioQuality
}
